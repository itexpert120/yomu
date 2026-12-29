package com.itexpert120.yomu.reader.web

import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.Window
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The page curl over the foliate page: turns drawn natively, like a paper book's.
 *
 * A turn starts from a snapshot of the page on screen (taken on every touch-down, so it's fresh)
 * drawn by the curl overlay ([PageCurlSurface]); under it foliate jumps straight to the page the
 * turn goes to (no web animation), and once that page is laid out it is snapshotted too, for what
 * the curl reveals of it (the back of a spread's page, a page coming back in). The leaf follows the
 * finger 1:1; let go, it carries on to the nearer rest — turned over, or back flat — on a spring
 * from the finger's own speed. A tap in an outer third turns with a shallow arc from the tapped height
 * corner. When the overlay comes off, the live page under it is already the page it showed.
 *
 * The app owns horizontal drags while the curl is on: the page gets a cancel and never sees the
 * rest of the gesture (foliate's own swipe is off: `no-swipe`). A press held still is text
 * selection and stays the page's.
 */
@RequiresApi(33)
internal class FoliatePageCurl(
    private val container: FrameLayout,
    private val webView: WebView,
    private val jump: (dir: Int, id: Int) -> Unit,
    /** The curl can't be drawn on this device after all: the page should turn its own way. */
    onUnavailable: () -> Unit,
    /** A turn is about to cover the page (the app's controls should step aside). */
    private val onTurnStart: () -> Unit,
    private val log: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val surface = PageCurlSurface(container.context)

    // From the page (`turn-mode`): whether turns are the curl's, and how the page is laid out.
    private var active = false
    private var spread = false
    private var rtl = false
    private var paper = Color.WHITE
    private var dark = false

    // The latest snapshot of the page on screen (an immutable GPU bitmap), and the capture under way.
    private var current: Bitmap? = null
    private var currentAt = 0L
    private var staging: Bitmap? = null
    private var capturing = false
    private var capturingAt = 0L
    private var captureAgain = false
    private val captureWaiters = ArrayList<(Bitmap?) -> Unit>()

    /** The app's controls are over the page: the first touch only asks them away. */
    var controlsShown = false

    // Read by a settling turn on the curl's render thread.
    @Volatile
    private var turn: Turn? = null
    private var queuedTap = 0
    private val jumpWaiters = HashMap<Int, (Boolean) -> Unit>()
    private var nextJumpId = 1

    private val config = ViewConfiguration.get(container.context)
    private val touchSlop = config.scaledTouchSlop
    private val minFling = config.scaledMinimumFlingVelocity.toFloat()
    private val longPress = ViewConfiguration.getLongPressTimeout().toLong()

    init {
        surface.onUnavailable = {
            active = false
            onUnavailable()
        }
        // The curl covers the whole window, not just the page's view: the reader paints its page
        // colour (and the footer) beyond the WebView, and a curl cut off at the view's edges showed it.
        webView.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.context.applicationContext.registerComponentCallbacks(memoryCallbacks)
                    if (surface.parent != null) return
                    (webView.rootView as? ViewGroup)?.addView(surface, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }

                override fun onViewDetachedFromWindow(v: View) {
                    v.context.applicationContext.unregisterComponentCallbacks(memoryCallbacks)
                    cancelAll()
                    (surface.parent as? ViewGroup)?.removeView(surface)
                }
            },
        )
        webView.setOnTouchListener { _, event -> onTouch(event) }
    }

    /** The area the curl covers (the window), and where the page's view sits in it. */
    private val area: View get() = webView.rootView

    private fun pageOffset(): Pair<Float, Float> {
        val location = IntArray(2).also(webView::getLocationInWindow)
        return location[0].toFloat() to location[1].toFloat()
    }

    /** `turn-mode` from the page. */
    fun onTurnMode(json: JSONObject) {
        active = json.optBoolean("curl")
        spread = json.optInt("columns", 1) >= 2
        rtl = json.optBoolean("rtl")
        paper = runCatching { Color.parseColor(json.optString("page", "#ffffff")) }.getOrDefault(Color.WHITE)
        dark = json.optBoolean("dark")
        if (!active) cancelAll()
    }

    /** A new page has been laid out and painted (`settled`). */
    fun onSettled() {
        val t = turn ?: return
        // The page a turn goes to can settle again after the jump (a chapter finishing its load
        // under the preview): snapshot it again. The jump's own page settles at the same moment
        // as `jumped`, already snapshotted for it; each snapshot is a full-screen GPU upload.
        if (t.jumped == true && SystemClock.uptimeMillis() - t.jumpedAt > SETTLE_AFTER_JUMP_MS) t.captureTarget()
    }

    /** foliate finished a jump asked for with [id]. */
    fun onJumped(id: Int, moved: Boolean) {
        jumpWaiters.remove(id)?.invoke(moved)
    }

    /** A tap in an outer third, or a key: [dir] 1 turns forward, -1 back (reading order). */
    fun tap(dir: Int, byKey: Boolean = false) {
        if (!active) return
        if (controlsShown) return onTurnStart()
        val startY = if (byKey) area.height * KEY_TURN_HEIGHT else downY + offY
        val running = turn
        if (running != null) {
            val waits = running.whenLanded {
                val next = running.handOver()
                if (next == null) {
                    queuedTap = dir
                } else {
                    Turn(dir, next.shot, byTap = true, startX = 0f, startY = startY, ready = next.ready).also { turn = it }.start()
                }
            }
            // It can't end yet (still jumping): the tap follows it.
            if (!waits) queuedTap = dir
            return
        }
        withSnapshot(freshFor = TAP_SNAPSHOT_MAX_AGE_MS) { shot ->
            if (shot == null || turn != null || !active) return@withSnapshot
            Turn(dir, shot, byTap = true, startX = 0f, startY = startY).also { turn = it }.start()
        }
    }

    /**
     * What a turn cut short leaves the next one: the page then on screen, and [ready], which runs
     * its block once foliate has been asked back to that page (so the next jump starts from it).
     */
    private class HandOver(val shot: Bitmap, val ready: (() -> Unit) -> Unit)

    // region Snapshots

    private fun withSnapshot(freshFor: Long, then: (Bitmap?) -> Unit) {
        val shot = current
        val now = SystemClock.uptimeMillis()
        if (shot != null && !capturing && now - currentAt <= freshFor) return then(shot)
        captureWaiters += then
        // A snapshot already under way is fresh enough (a drag starting just after its touch-down
        // asked for one): wait for it instead of taking and uploading the whole window again.
        if (capturing && now - capturingAt <= freshFor) return
        capture()
    }

    /** Snapshots the page on screen (the overlay is its own surface, never in it). */
    private fun capture() {
        val stale = rejected
        if (capturing) {
            captureAgain = true
            return
        }
        val window = container.context.findActivity()?.window
        val width = area.width
        val height = area.height
        if (window == null || width == 0 || height == 0 || !webView.isAttachedToWindow) return finishCapture(null)
        val target = staging?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { staging = it }
        val location = IntArray(2).also(area::getLocationInWindow)
        capturing = true
        val asked = SystemClock.uptimeMillis()
        capturingAt = asked
        val from = Rect(location[0], location[1], location[0] + width, location[1] + height)

        fun done(shot: Bitmap?) {
            capturing = false
            if (captureAgain) {
                captureAgain = false
                capture()
            } else {
                finishCapture(shot)
            }
        }
        // First a small copy, to see whether this page is already here. A full one is read back and
        // uploaded whole, and the GPU's one thread draws nothing meanwhile: taken only for a new page.
        val glance = glanceBitmap?.takeIf { it.width == width / GLANCE && it.height == height / GLANCE }
            ?: Bitmap.createBitmap((width / GLANCE).coerceAtLeast(1), (height / GLANCE).coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { glanceBitmap = it }
        copy(window, from, glance) { seen ->
            if (!seen) return@copy done(null)
            val print = Print(glance)
            // Still the page the turn is leaving.
            if (stale != null && samePage(print, stale)) return@copy done(null)
            val known = listOfNotNull(current, turn?.shot).firstOrNull { prints[it]?.sameAs(print) == true }
            if (known != null) {
                if (known !== current) adopt(known)
                currentAt = asked
                return@copy done(known)
            }
            copy(window, from, target) { copied ->
                if (!copied) return@copy done(null)
                surface.upload(target) { hw ->
                    if (hw != null) {
                        prints[hw] = print
                        adopt(hw)
                        currentAt = asked
                    }
                    done(hw)
                }
            }
        }
    }

    private fun copy(window: Window, from: Rect, to: Bitmap, then: (Boolean) -> Unit) {
        runCatching { PixelCopy.request(window, from, to, { then(it == PixelCopy.SUCCESS) }, main) }.onFailure { then(false) }
    }

    private fun finishCapture(shot: Bitmap?) {
        val waiting = captureWaiters.toList()
        captureWaiters.clear()
        waiting.forEach { it(shot) }
    }

    /** A snapshot's page at a fraction of its size, to tell whether two show the same one. */
    private class Print(glance: Bitmap) {
        val width = glance.width
        val height = glance.height
        val pixels = IntArray(width * height).also { glance.getPixels(it, 0, width, 0, 0, width, height) }

        fun sameAs(other: Print) = width == other.width && pixels.contentEquals(other.pixels)

        /** The same but for a pixel or two between the rows [top] and [bottom]. */
        fun sameAs(other: Print, top: Int, bottom: Int): Boolean {
            if (width != other.width || height != other.height) return false
            var differing = 0
            for (i in top.coerceIn(0, height) * width until bottom.coerceIn(0, height) * width) {
                if (pixels[i] != other.pixels[i] && ++differing > PRINT_TOLERANCE) return false
            }
            return true
        }
    }

    private val prints = java.util.WeakHashMap<Bitmap, Print>()
    private var glanceBitmap: Bitmap? = null

    // A page a snapshot is of no use for: the one the running turn is leaving.
    private var rejected: Print? = null

    /** Whether [a] and [b] show the same page of the book, whatever the app's margins round it say. */
    private fun samePage(a: Bitmap, b: Bitmap): Boolean = a === b || samePage(prints[a] ?: return false, prints[b] ?: return false)

    private fun samePage(a: Print, b: Print): Boolean {
        val top = (pageOffset().second / GLANCE).toInt() + 1
        return a.sameAs(b, top, top + webView.height / GLANCE - 2)
    }

    // endregion

    // region Turns

    /** Makes [shot] the page on screen's snapshot, taken now. */
    private fun adopt(shot: Bitmap?) {
        val old = current
        current = shot
        currentAt = if (shot != null) SystemClock.uptimeMillis() else 0L
        if (old != null && old !== shot && turn?.uses(old) != true) surface.releaseAfterDrawing(listOf(old))
    }

    /**
     * Runs [block] on the first frame that shows the page as it is now. If the WebView never says
     * so (it's being torn down, or its renderer hangs), after [VISUAL_UPDATE_LIMIT_MS] regardless.
     */
    private fun afterVisualUpdate(block: () -> Unit) {
        var done = false
        fun once() {
            if (done) return
            done = true
            block()
        }
        webView.postVisualStateCallback(
            0L,
            object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    // The very next frame has the page; it can be copied once it is committed.
                    if (!webView.isAttachedToWindow) return once()
                    webView.viewTreeObserver.registerFrameCommitCallback { main.post(::once) }
                    webView.invalidate()
                }
            },
        )
        webView.invalidate()
        main.postDelayed(::once, VISUAL_UPDATE_LIMIT_MS)
    }

    private inner class Turn(
        /** 1 forward, -1 back, in reading order. */
        val dir: Int,
        /** The page on screen when the turn began. */
        val shot: Bitmap,
        val byTap: Boolean,
        startX: Float,
        startY: Float,
        /** Runs its block once foliate is on (or on its way to) the page this turn starts from. */
        private val ready: (() -> Unit) -> Unit = { it() },
    ) {
        val width = area.width.toFloat()
        val height = area.height.toFloat()
        private val single = !spread

        // Canonical coordinates (see CurlShape): the leaf hinged on the left and turning leftward.
        // A single page is hinged at the reading-start edge and a page going back comes in turned
        // over; in a spread every turn is the same picture, mirrored when it goes rightward.
        val mirror = if (single) rtl else (dir > 0) == rtl
        private val fromTurned = single && dir < 0
        private val hinge = if (single) 0f else width / 2
        private val leafWidth = if (single) width else width / 2
        private fun canonX(x: Float) = if (mirror) width - x else x

        var grip = CurlGrip(hinge, leafWidth, height, canonX(startX), startY, fromTurned)
            private set

        // No two taps sweep quite alike.
        private val tapArc = 0.7f + 0.6f * Random.nextFloat()

        /** The page the turn goes to, once laid out under the overlay. */
        @Volatile
        var target: Bitmap? = null
            private set

        @Volatile
        var jumped: Boolean? = null
            private set
        private val onJump = ArrayList<(Boolean) -> Unit>()

        // foliate has been asked for the jump.
        private var asked = false

        // Where the free-edge point is, and its speed (canonical px, px/s).
        @Volatile
        private var px: Float

        @Volatile
        private var py: Float
        private var vx = 0f
        private var vy = 0f

        // The settle animation, ticked on the curl's render thread: toward (tx, ty), or along the
        // tap path by [tapT]. Set up here before it starts; from then the render thread owns it.
        @Volatile
        private var animating = false
        private var commit = false
        private var tx = 0f
        private var ty = 0f
        private var tapT = 0f
        private var tapV = 0f
        private var stiffness = DRAG_STIFFNESS
        private var lastFrameNanos = 0L

        // How loosely the paper rolls: a page swept fast bellies out, one eased over rolls tight.
        // Follows the point's speed (smoothed), written by drags on the main thread and by the
        // settle on the render thread, never both at once.
        @Volatile
        private var looseness = if (byTap) TAP_LOOSENESS else 1f
        private var dragSpeed = 0f

        // Where the finger has the free-edge point. While it is held the leaf eases after it on the
        // render thread's own vsync ([follow]), so a busy main thread never shows as a jerk.
        private var goalX = 0f
        private var goalY = 0f
        private var following = false

        // The leaf has come to rest; the main thread may not have heard yet.
        @Volatile
        private var rested = false

        /** The page the turn goes to is not here yet, and still worth waiting for. */
        private val awaitsTarget
            get() = targetSince == 0L && jumped != false && caughtAt == 0L && SystemClock.uptimeMillis() - startedAt < TARGET_PATIENCE_MS
        private var peeledAt = 0L

        // The next turn is waiting for this one's leaf to land.
        private var hurried = false
        private var onLanded: (() -> Unit)? = null
        private var finished = false

        // Counts settles: one caught by the finger must not finish the turn. Guarded, with the
        // point and [animating], by this turn's lock where a settle may be running.
        private var settles = 0

        // How far off the finger's height a leaf caught in the air was, and when: it eases away.
        private var carryY = 0f
        private var caughtAt = 0L

        // Put back: the page is on its way back under the overlay.
        private var returning = false
        private val startedAt = SystemClock.uptimeMillis()

        init {
            val (x, y) = grip.rest(commit = false)
            px = x
            py = y
            if (byTap && fromTurned) tapT = 1f
        }

        /** The tap's sweep from the height that was tapped, kept within what the bound paper allows. */
        private fun tapPoint(t: Float): Pair<Float, Float> {
            val (x, y) = tapPath(hinge, leafWidth, height, grip.cornerY, t, tapArc)
            return grip.constrain(x, y)
        }

        fun uses(bitmap: Bitmap) = bitmap === shot || bitmap === target

        /** Puts the snapshot over the page, then has foliate jump underneath it. */
        fun start() {
            onTurnStart()
            surface.show(frame()) {
                ready {
                    if (turn !== this) return@ready
                    asked = true
                    val id = nextJumpId++
                    jumpWaiters[id] = { moved -> onJumped(moved) }
                    jump(dir, id)
                }
            }
            if (byTap) {
                whenJumped { moved ->
                    if (!moved) return@whenJumped finish(committed = false)
                    // The page is usually a frame or two away: worth the wait, so it is there under
                    // the leaf from the start.
                    whenTargetComes(TARGET_PATIENCE_MS) { settle(true, 0f, 0f) }
                }
            }
        }

        /** When the jump was reported done. */
        var jumpedAt = 0L
            private set

        private fun onJumped(moved: Boolean) {
            jumped = moved
            jumpedAt = SystemClock.uptimeMillis()
            if (moved) {
                captureTarget()
                // The first snapshot is taken as soon as the page is there, which can be before the
                // app's own margins have its number: once more for those.
                main.postDelayed({ if (turn === this && !returning) captureTarget() }, MARGINS_AFTER_MS)
            }
            redraw()
            val waiting = onJump.toList()
            onJump.clear()
            waiting.forEach { it(moved) }
        }

        fun whenJumped(block: (Boolean) -> Unit) {
            val done = jumped
            if (done != null) block(done) else onJump += block
        }

        /**
         * Snapshots the page the turn goes to once the window really shows it. The page has moved by
         * now, but a slow device can take seconds to put that on screen; the WebView says when its
         * next frame holds it ([afterVisualUpdate]). Until then the curl shows blank paper.
         */
        fun captureTarget(since: Long = SystemClock.uptimeMillis()) = afterVisualUpdate {
            if (turn === this && !returning) snapshotTarget(since)
        }

        /** Tries again shortly, less and less often: two pages can simply look alike. */
        private fun retryTarget(since: Long) {
            main.postDelayed({ snapshotTarget(since) }, (SystemClock.uptimeMillis() - since).coerceIn(16L, 250L))
        }

        private fun snapshotTarget(since: Long) {
            if (turn !== this || returning) return
            // Two pages can look alike (blank ones): past the limit it is taken as it is.
            val patient = SystemClock.uptimeMillis() - since < STALE_TARGET_MS
            rejected = if (patient) prints[this.shot] else null
            withSnapshot(freshFor = 0L) { shot ->
                rejected = null
                if (turn !== this || returning) return@withSnapshot
                if (shot == null) {
                    if (patient) retryTarget(since) else targetArrived()
                    return@withSnapshot
                }
                val replaced = target
                target = shot
                redraw()
                targetArrived()
                // A retake (the section settled later) frees the one it replaces.
                if (replaced != null && replaced !== shot && replaced !== this.shot && replaced !== current) {
                    surface.releaseAfterDrawing(listOf(replaced))
                }
            }
        }

        // When the page the turn goes to arrived (0: not here yet). It is simply there, unless blank
        // paper has been on show in its place for a noticeable time (since [blankSince]): only then
        // does it fade in, so a slow device doesn't pop from one to the other.
        @Volatile
        private var targetSince = 0L

        @Volatile
        private var blankSince = 0L

        @Volatile
        private var fades = false
        private val onTarget = ArrayList<() -> Unit>()

        private fun targetMix(): Float {
            if (targetSince == 0L || target == null) return 0f
            if (!fades) return 1f
            return smoothstep((SystemClock.uptimeMillis() - targetSince) / TARGET_FADE_MS)
        }

        private fun targetArrived() {
            if (targetSince != 0L) return
            fades = blankSince != 0L && SystemClock.uptimeMillis() - blankSince > UNNOTICED_MS
            targetSince = SystemClock.uptimeMillis()
            fadeTarget()
        }

        /** Redraws until the page has faded in (a settling turn redraws by itself), then lets go on. */
        private fun fadeTarget() {
            if (turn !== this) return
            if (targetMix() < 1f && target != null) {
                if (!animating) redraw()
                webView.postOnAnimation(::fadeTarget)
                return
            }
            if (!animating) redraw()
            val waiting = onTarget.toList()
            onTarget.clear()
            waiting.forEach { it() }
        }

        /** Runs [block] once the page the turn goes to is fully shown. */
        private fun whenTargetShown(block: () -> Unit) {
            if (targetSince != 0L && (target == null || targetMix() >= 1f)) block() else onTarget += block
        }

        /** The finger is at ([x], [y]), view coordinates. */
        fun drag(x: Float, y: Float) = synchronized(this) {
            val (nx, ny) = grip.point(canonX(x), y)
            // No page that way (the book's end): the leaf only gives a little.
            if (jumped == false) {
                val (rx, ry) = grip.rest(commit = false)
                goalX = rx + (nx - rx) * 0.15f
                goalY = ry + (ny - ry) * 0.15f
            } else {
                val carried = if (carryY != 0f) carryY * exp((caughtAt - SystemClock.uptimeMillis()) / CARRY_FADE_MS) else 0f
                val (cx, cy) = grip.constrain(nx, ny + carried)
                goalX = cx
                goalY = cy
            }
            if (!following) {
                following = true
                lastFrameNanos = 0L
                surface.animate(::follow)
            }
        }

        /** One vsync of a held leaf, on the render thread; null once it is where the finger has it. */
        private fun follow(frameNanos: Long): CurlFrame? = synchronized(this) {
            if (!following || turn !== this) return null
            // Until the page under it is there (a few frames) the leaf only begins to peel, no
            // further than its blank margin, then catches up with the finger.
            val peeling = awaitsTarget
            if (peeling) peeledAt = SystemClock.uptimeMillis()
            val (restX, _) = grip.rest(commit = false)
            val peel = 2 * leafWidth * PEEL_SHARE
            val (toX, toY) = if (peeling) grip.constrain(goalX.coerceIn(restX - peel, restX + peel), goalY) else goalX to goalY
            val catchingUp = 1f - smoothstep((SystemClock.uptimeMillis() - peeledAt) / CATCH_UP_MS)
            val dt = if (lastFrameNanos == 0L) 1f / 120f else ((frameNanos - lastFrameNanos) / 1e9f).coerceIn(1f / 240f, 1f / 30f)
            lastFrameNanos = frameNanos
            // No page that way after all: the leaf sinks back rather than dropping.
            val share = followShare(dt, if (jumped == false) SINK_SECONDS else FOLLOW_SECONDS + (CATCH_UP_SECONDS - FOLLOW_SECONDS) * catchingUp)
            val dx = (toX - px) * share
            val dy = (toY - py) * share
            dragSpeed += (hypot(dx, dy) / dt - dragSpeed) * min(1f, dt * DRAG_SPEED_RESPONSE)
            // Eased, or the roll would swell and shrink with every unevenness of the finger.
            val roll = loosenessFor(dragSpeed)
            looseness += (roll - looseness) * min(1f, dt * LOOSENESS_RESPONSE)
            if (!peeling && abs(goalX - px) < 0.2f && abs(goalY - py) < 0.2f && abs(roll - looseness) < 0.002f) {
                following = false
                return null
            }
            val (cx, cy) = grip.constrain(px + dx, py + dy)
            px = cx
            py = cy
            frame()
        }

        private fun loosenessFor(speed: Float): Float {
            val pagesPerSecond = speed / leafWidth
            return MIN_LOOSENESS + (MAX_LOOSENESS - MIN_LOOSENESS) * smoothstep((pagesPerSecond - 0.3f) / 2.2f)
        }

        /** Let go at ([x], [y]) with the finger's velocity (view px/s). */
        fun release(x: Float, y: Float, velocityX: Float, velocityY: Float) {
            val cvx = if (mirror) -velocityX else velocityX
            val commits = jumped != false && grip.commits(goalX, cvx, minFling)
            val (pvx, pvy) = grip.pointVelocity(canonX(x), y, cvx, velocityY)
            val give = if (jumped == false) 0.15f else 1f
            if (!commits || !awaitsTarget) return settle(commits, pvx * give, pvy * give)
            // A flick over before the page under it was there: it goes on the moment it is.
            whenTargetComes(startedAt + TARGET_PATIENCE_MS - SystemClock.uptimeMillis()) { settle(jumped != false, pvx, pvy) }
        }

        /** Runs [block] once the page the turn goes to is here, or after [patience] ms without it. */
        private fun whenTargetComes(patience: Long, block: () -> Unit) {
            var started = false
            val go = {
                if (!started && !finished && turn === this) {
                    started = true
                    block()
                }
            }
            onTarget += go
            main.postDelayed(go, patience)
        }

        /** Let go and not (yet) turned: the leaf is on its way back, or back and waiting for the page. */
        private val goingBack get() = !commit && (animating || rested || finished)

        /**
         * The finger takes hold of the leaf again on its way back, wherever it is, instead of having
         * to wait for it to land. False when there is nothing to take hold of: it isn't going back,
         * foliate is already returning, or it has landed and the finger goes the other way.
         */
        fun catchAt(towards: Int, x: Float, y: Float): Boolean {
            synchronized(this) {
                if (byTap || !goingBack || returning || jumped == false) return false
                val (restX, _) = grip.rest(commit = false)
                val inAir = abs(px - restX) > leafWidth * IN_AIR_SHARE
                if (!inAir && towards != dir) return false
                animating = false
                rested = false
                finished = false
                settles++
                grip = CurlGrip(hinge, leafWidth, height, canonX(x), y, fromTurned, startAlong = grip.along(px), heldY = if (inAir) grip.cornerY else null)
                carryY = if (inAir) py - grip.point(canonX(x), y).second else 0f
                caughtAt = SystemClock.uptimeMillis()
                dragSpeed = hypot(vx, vy)
            }
            log("curl-catch dir=$dir")
            return true
        }

        /**
         * Runs [then] once the leaf has landed, for the next turn to start: at once if it already
         * has, else it lands quickly first, never cut off in the air. False when this turn can't
         * make way yet: it is still held, or foliate still jumping.
         */
        fun whenLanded(then: () -> Unit): Boolean {
            if (!goingBack && !canComplete) return false
            val landed = synchronized(this) {
                if (animating) {
                    hurried = true
                    stiffness = HURRY_STIFFNESS
                    onLanded = then
                }
                !animating
            }
            if (landed) {
                // The render thread may have landed it with its own word of that still on the way.
                finished = true
                settles++
                then()
                if (turn === this) {
                    finished = false
                    finish(commit)
                }
            }
            return true
        }

        /** The leaf came to rest (main thread). */
        private fun landed(committed: Boolean) {
            val next = onLanded
            onLanded = null
            if (next != null) {
                finished = true
                next()
                if (turn !== this) return
                finished = false
            }
            finish(committed)
        }

        /**
         * Ends this turn at once for another to start, if it can: one let go toward the page it
         * jumped to leaves that page, one going back leaves the page it began on.
         */
        fun handOver(): HandOver? {
            if (completeNow()) return target?.let { page -> HandOver(page) { it() } }
            if (!goingBack) return null
            synchronized(this) { animating = false }
            finished = true
            turn = null
            adopt(shot)
            surface.releaseAfterDrawing(listOfNotNull(target).filter { it !== shot })
            log("curl-back-cut dir=$dir ${SystemClock.uptimeMillis() - startedAt} ms")
            return HandOver(shot, ::undoJump)
        }

        /** Has foliate undo this turn's jump, if it made one and hasn't been asked to, then runs [then]. */
        private fun undoJump(then: () -> Unit) {
            // Cut short before it asked for its jump: only what came before it is left to undo.
            if (!asked) return ready(then)
            whenJumped { moved ->
                if (moved && !returning) {
                    returning = true
                    // foliate takes jumps in order: the next turn's follows this one.
                    jump(-dir, nextJumpId++)
                }
                then()
            }
        }

        fun settle(commits: Boolean, velocityX: Float, velocityY: Float) = synchronized(this) {
            commit = commits
            following = false
            rested = false
            hurried = false
            onLanded = null
            settles++
            if (byTap) {
                tapV = 0f
                stiffness = TAP_STIFFNESS
            } else {
                val (x, y) = grip.rest(commits)
                tx = x
                ty = y
                vx = velocityX
                vy = velocityY
                // A flick lands quickly; a page let go gently settles gently.
                val pagesPerSecond = hypot(velocityX, velocityY) / leafWidth
                stiffness = DRAG_STIFFNESS * (1f + FLICK_STIFFENING * smoothstep((pagesPerSecond - 0.5f) / 2.5f))
            }
            animating = true
            lastFrameNanos = 0L
            surface.animate(::tick)
            log("curl dir=$dir tap=$byTap commit=$commits")
        }

        /** Only a turn already let go toward the page it jumped to. */
        private val canComplete get() = (animating || rested || finished) && commit && jumped == true && target != null

        /**
         * Ends a turn that is settling onto the page it went to at once, for the next turn to start
         * from that page (quick taps or swipes in a row). False when it can't: the jump isn't done,
         * or the turn is going back.
         */
        private fun completeNow(): Boolean {
            if (!canComplete) return false
            synchronized(this) { animating = false }
            finished = true
            turn = null
            adopt(target)
            // The next turn's first frame replaces this one's last.
            surface.releaseAfterDrawing(listOf(shot).filter { it !== current })
            log("curl-cut dir=$dir ${SystemClock.uptimeMillis() - startedAt} ms")
            return true
        }

        /** One vsync of the settle, on the render thread: the frame to draw, or null once it's over. */
        private fun tick(frameNanos: Long): CurlFrame? = synchronized(this) { advance(frameNanos) }

        private fun advance(frameNanos: Long): CurlFrame? {
            if (!animating || turn !== this) return null
            val dt = if (lastFrameNanos == 0L) 1f / 120f else ((frameNanos - lastFrameNanos) / 1e9f).coerceIn(1f / 240f, 1f / 30f)
            lastFrameNanos = frameNanos
            val damping = 2f * DAMPING_RATIO * sqrt(stiffness)
            val done = if (byTap) {
                val goal = if (commit != fromTurned) 1f else 0f
                // Semi-implicit Euler, in small steps for stability at high stiffness.
                var left = dt
                while (left > 0f) {
                    val h = minOf(left, 1f / 480f)
                    tapV += (-stiffness * (tapT - goal) - damping * tapV) * h
                    tapT += tapV * h
                    left -= h
                }
                val (x, y) = tapPoint(tapT.coerceIn(0f, 1f))
                px = x
                py = y
                abs(tapT - goal) < 0.002f && abs(tapV) < 0.02f
            } else {
                var left = dt
                while (left > 0f) {
                    val h = minOf(left, 1f / 480f)
                    vx += (-stiffness * (px - tx) - damping * vx) * h
                    vy += (-stiffness * (py - ty) - damping * vy) * h
                    px += vx * h
                    py += vy * h
                    left -= h
                }
                // The leaf may not pass its rests, or the paper would tear.
                val (cx, cy) = grip.constrain(px, py)
                // Held at a rest, it has arrived: speed left over would only keep the turn busy.
                if (cx != px) vx = 0f
                if (cy != py) vy = 0f
                px = cx
                py = cy
                // The roll eases toward what its speed now asks for (it never jumps).
                looseness += (loosenessFor(hypot(vx, vy)) - looseness) * min(1f, dt * LOOSENESS_RESPONSE)
                if (hurried) {
                    abs(px - tx) < 3f && abs(py - ty) < 3f
                } else {
                    abs(px - tx) < 0.5f && abs(py - ty) < 0.5f && abs(vx) < 30f && abs(vy) < 30f
                }
            }
            if (done) {
                rested = true
                animating = false
                if (byTap) {
                    val (x, y) = tapPoint(if (commit != fromTurned) 1f else 0f)
                    px = x
                    py = y
                } else {
                    px = tx
                    py = ty
                }
                val committed = commit
                val settle = settles
                main.post { if (settle == settles) landed(committed) }
            }
            return frame()
        }

        /** Takes the overlay off once the live page shows what it shows. */
        fun finish(committed: Boolean) {
            if (finished) return
            finished = true
            val settle = settles
            whenJumped { moved ->
                // Caught again, or cut short by the next turn, while foliate was still jumping.
                if (settle != settles || turn !== this) return@whenJumped
                if (!moved) return@whenJumped reveal(false)
                // The leaf is over: the overlay stays (blank, then the page fading in) until the live
                // page under it is that page.
                if (committed) return@whenJumped whenTargetShown { if (turn === this) reveal(true) }
                // Back where the turn began: undo the jump under the overlay first.
                if (returning) return@whenJumped
                returning = true
                val id = nextJumpId++
                jumpWaiters[id] = { revealWhenBack(SystemClock.uptimeMillis()) }
                jump(-dir, id)
            }
        }

        /**
         * Takes the overlay off once the window shows the page the turn began on again. The WebView
         * puts it there some frames after the jump reports done, and until then the page the turn
         * had gone to would flash.
         */
        private fun revealWhenBack(since: Long) {
            if (!webView.isAttachedToWindow) return reveal(false)
            afterVisualUpdate {
                if (turn !== this) return@afterVisualUpdate
                withSnapshot(freshFor = 0L) { now ->
                    if (turn !== this) return@withSnapshot
                    if (now != null && !samePage(now, shot) && SystemClock.uptimeMillis() - since < STALE_TARGET_MS) {
                        revealWhenBack(since)
                    } else {
                        reveal(false)
                    }
                }
            }
        }

        private fun reveal(turned: Boolean) {
            surface.show(null) {
                if (turn !== this) return@show
                turn = null
                // What the overlay showed is the page on screen now.
                val keep = if (turned) target else shot
                adopt(keep)
                surface.releaseAfterDrawing(listOfNotNull(shot, target).filter { it !== keep })
                log("curl-done dir=$dir turned=$turned ${SystemClock.uptimeMillis() - startedAt} ms")
                val queued = queuedTap
                queuedTap = 0
                if (queued != 0) main.post { tap(queued) }
            }
        }

        fun cancelNow() {
            synchronized(this) {
                animating = false
                following = false
            }
            finish(committed = false)
        }

        fun redraw() {
            if (turn !== this) return
            surface.show(frame())
        }

        private fun frame(): CurlFrame {
            val shape = CurlShape(hinge, leafWidth, height, grip.cornerX, grip.cornerY, px, py, looseness)
            if (targetSince == 0L && blankSince == 0L && (if (fromTurned) shape.progress < 1f - SEEN_SHARE else shape.progress > SEEN_SHARE)) blankSince = SystemClock.uptimeMillis()
            val mix = targetMix()
            return when {
                single && !fromTurned -> CurlFrame(width, height, shape, mirror, front = shot, frontIsTarget = false, back = null, backIsNextPage = false, still = null, stillEverywhere = false, under = target, targetMix = mix, paper = paper, dark = dark)
                single -> CurlFrame(width, height, shape, mirror, front = target, frontIsTarget = true, back = null, backIsNextPage = false, still = shot, stillEverywhere = true, under = null, targetMix = mix, paper = paper, dark = dark)
                else -> CurlFrame(width, height, shape, mirror, front = shot, frontIsTarget = false, back = target, backIsNextPage = true, still = shot, stillEverywhere = false, under = target, targetMix = mix, paper = paper, dark = dark)
            }
        }
    }

    private fun cancelAll() {
        dragging = false
        turn?.cancelNow()
        queuedTap = 0
    }

    // endregion

    // region Gesture

    private var downX = 0f

    // Where the page's view sits in the window (touches are in the view's terms, the curl in the window's).
    private var offX = 0f
    private var offY = 0f
    private var downY = 0f
    private var downAt = 0L
    private var dragging = false
    private var selecting = false
    private var ignoring = false

    // The finger that began the gesture: a second one, or a palm, neither moves nor ends the drag.
    private var pointer = 0

    // The drag came while a turn could not be cut short: it turns the page after it, as a tap would.
    private var late = false
    private var dragTurn: Turn? = null
    private var lastX = 0f
    private var lastY = 0f
    private var velocity: VelocityTracker? = null

    private fun onTouch(event: MotionEvent): Boolean {
        if (!active && !dragging) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                pageOffset().let { (x, y) ->
                    offX = x
                    offY = y
                }
                downAt = event.eventTime
                dragging = false
                selecting = false
                ignoring = false
                late = false
                pointer = event.getPointerId(0)
                lastX = event.x
                lastY = event.y
                dragTurn = null
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(event) }
                // Fresh for a turn this touch may start.
                if (turn == null) capture()
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(event)
                val index = event.findPointerIndex(pointer)
                if (index < 0) return dragging || ignoring
                lastX = event.getX(index)
                lastY = event.getY(index)
                if (!dragging) {
                    if (selecting || ignoring) return ignoring
                    val dx = lastX - downX
                    val dy = lastY - downY
                    if (abs(dx) < touchSlop && abs(dy) < touchSlop) return false
                    if (event.eventTime - downAt >= longPress) {
                        selecting = true
                        return false
                    }
                    if (abs(dx) < abs(dy) || event.pointerCount > 1) return false
                    // The page never sees the rest of this gesture.
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    webView.onTouchEvent(cancel)
                    cancel.recycle()
                    if (controlsShown) {
                        // The controls are over the page: this swipe puts them away.
                        onTurnStart()
                        ignoring = true
                        return true
                    }
                    val dir = if ((dx < 0) != rtl) 1 else -1
                    log("curl-drag dx=$dx downX=$downX x=$lastX rtl=$rtl spread=$spread dir=$dir")
                    val running = turn
                    if (running == null) {
                        dragging = true
                        withSnapshot(freshFor = DRAG_SNAPSHOT_MAX_AGE_MS) { shot ->
                            if (dragging && shot != null && turn == null && active) beginDrag(dir, shot)
                        }
                    } else if (running.catchAt(dir, lastX + offX, lastY + offY)) {
                        dragging = true
                        dragTurn = running
                    } else {
                        dragging = true
                        val waits = running.whenLanded {
                            if (!dragging || dragTurn != null || !active) return@whenLanded
                            val next = running.handOver()
                            if (next == null) tooLate() else beginDrag(dir, next.shot, next.ready)
                        }
                        if (!waits) tooLate()
                    }
                }
                dragTurn?.drag(lastX + offX, lastY + offY)
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                // The finger holding the page lifts while another stays down: it is let go here.
                if (dragging && event.getPointerId(event.actionIndex) == pointer) {
                    endDrag(event, lifted = true)
                    ignoring = true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val lifted = event.actionMasked == MotionEvent.ACTION_UP
                if (ignoring) {
                    ignoring = false
                    if (late && lifted) turnBySwipe()
                    late = false
                    return true
                }
                if (!dragging) return false
                endDrag(event, lifted)
                return true
            }
        }
        return dragging || ignoring
    }

    /** The turn before is still jumping: this drag can't lift a page. */
    private fun tooLate() {
        dragging = false
        late = true
        ignoring = true
    }

    /** Lifts [shot]'s page for the finger, held from where it is now, so it starts flat. */
    private fun beginDrag(dir: Int, shot: Bitmap, ready: (() -> Unit) -> Unit = { it() }) {
        val t = Turn(dir, shot, byTap = false, startX = lastX + offX, startY = lastY + offY, ready = ready)
        turn = t
        dragTurn = t
        t.start()
        t.drag(lastX + offX, lastY + offY)
    }

    /** The finger let the page go ([lifted]), or the gesture was taken away. */
    private fun endDrag(event: MotionEvent, lifted: Boolean) {
        dragging = false
        val t = dragTurn
        dragTurn = null
        if (t == null) {
            // The snapshot wasn't there before the finger lifted: a quick flick still turns.
            if (turn == null) captureWaiters.clear()
            if (lifted) turnBySwipe()
            return
        }
        if (!lifted) return t.settle(false, 0f, 0f)
        val tracker = velocity
        tracker?.addMovement(event)
        tracker?.computeCurrentVelocity(1000)
        t.release(lastX + offX, lastY + offY, tracker?.getXVelocity(pointer) ?: 0f, tracker?.getYVelocity(pointer) ?: 0f)
    }

    /** Turns the way the finger went, for a swipe over before a page could be lifted. */
    private fun turnBySwipe() {
        val dx = lastX - downX
        if (abs(dx) > touchSlop * 2) tap(if ((dx < 0) != rtl) 1 else -1)
    }

    // endregion

    /** Frees the full-screen snapshots; the next touch takes a new one. */
    private fun dropSnapshots() {
        if (turn != null || capturing) return
        adopt(null)
        staging?.recycle()
        staging = null
    }

    private val memoryCallbacks = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) dropSnapshots()
        }

        override fun onConfigurationChanged(newConfig: Configuration) = Unit

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = dropSnapshots()
    }

    fun release() {
        cancelAll()
        velocity?.recycle()
        velocity = null
        surface.release()
        current?.let { surface.releaseAfterDrawing(listOf(it)) }
        current = null
        // A capture under way still writes to or reads from it: the collector takes it then.
        if (!capturing) staging?.recycle()
        staging = null
    }

    private fun Context.findActivity(): Activity? {
        var context: Context? = this
        while (context is ContextWrapper) {
            if (context is Activity) return context
            context = context.baseContext
        }
        return null
    }

    private companion object {
        /** A snapshot older than this is retaken before a drag's turn (it's taken on every touch-down). */
        const val DRAG_SNAPSHOT_MAX_AGE_MS = 1_500L

        /** A `settled` this soon after `jumped` is the jump's own page, already snapshotted. */
        const val SETTLE_AFTER_JUMP_MS = 400L

        /** Where on the leaf's edge a turn by key takes hold, as a share of the height. */
        const val KEY_TURN_HEIGHT = 0.8f
        const val TAP_SNAPSHOT_MAX_AGE_MS = 1_500L

        /** How long the page it went to may still look like the page a turn left before it's taken as is. */
        const val STALE_TARGET_MS = 2_500L
        const val VISUAL_UPDATE_LIMIT_MS = 4_000L

        /** How long the page a turn goes to takes to fade in over blank paper. */
        const val TARGET_FADE_MS = 180f

        /** Blank paper shown no longer than this is not noticed: the page just appears. */
        const val UNNOTICED_MS = 24L

        /** How far a leaf lifts before what is under it can be seen, as a share of its turn. */
        const val SEEN_SHARE = 0.045f

        /** How far a leaf peels while the page under it is on its way: less than [SEEN_SHARE]. */
        const val PEEL_SHARE = 0.04f

        /** How long a turn waits for the page it goes to before it goes on without it. */
        const val TARGET_PATIENCE_MS = 200L

        /** How a leaf that waited comes up to the finger. */
        const val CATCH_UP_SECONDS = 0.05f
        const val CATCH_UP_MS = 180f

        /** When, after a jump, the app's margins have the new page's number. */
        const val MARGINS_AFTER_MS = 100L

        /** A snapshot's print is this many times smaller, and may differ in this many pixels. */
        const val GLANCE = 8
        const val PRINT_TOLERANCE = 2

        // Springs (stiffness in 1/s²): a drag's settle carries the finger's speed; a tap's sweep is
        // a little softer, so it reads as a page turned, not snapped.
        const val DRAG_STIFFNESS = 260f
        const val TAP_STIFFNESS = 190f
        const val DAMPING_RATIO = 0.96f

        /** How much stiffer the settle gets for a flick (a fling of 3 page widths a second or more). */
        const val FLICK_STIFFENING = 1.4f

        // The roll's looseness (a share of its usual radius): eased over slowly, swept fast.
        const val MIN_LOOSENESS = 0.82f
        const val MAX_LOOSENESS = 1.5f
        const val TAP_LOOSENESS = 1.1f

        // How quickly (1/s) the smoothed drag speed, and the settle's roll, follow the speed now.
        const val DRAG_SPEED_RESPONSE = 14f

        /** How closely a held leaf follows the finger, and sinks back where there is no page. */
        const val FOLLOW_SECONDS = 0.014f
        const val SINK_SECONDS = 0.09f

        /** A leaf lands in about a tenth of a second when the next turn is waiting for it. */
        const val HURRY_STIFFNESS = 2500f

        /** How far from its rest a leaf counts as in the air, as a share of its width. */
        const val IN_AIR_SHARE = 0.04f

        /** How quickly a leaf caught in the air comes to the finger's height. */
        const val CARRY_FADE_MS = 90f
        const val LOOSENESS_RESPONSE = 10f

        fun smoothstep(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return x * x * (3 - 2 * x)
        }
    }
}
