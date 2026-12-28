package com.itexpert120.yomu.core.designsystem

import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlin.math.roundToInt

/**
 * The scroll state of the [YomuBottomSheet] around this content, while the sheet scrolls its
 * content itself; the sheet's [YomuSheetHeader] uses it to stay pinned at the sheet's top.
 */
internal val LocalYomuSheetScroll = staticCompositionLocalOf<ScrollState?> { null }

/**
 * The app's sheet. On phones it floats 8dp off the sides and bottom, with a handle, rounded to suit
 * the display; the screen behind dims by 28% (no blur). From medium widths it is a panel floating
 * by the end edge (≤[wideMaxWidth], no handle), or with [dim] off a card low in the middle.
 *
 * It opens at a resting height (at most 62% of the window) and, when that can't show everything,
 * goes to a tall one: by its handle (drag or tap), growing until it touches the display's edges.
 * [tall] opens it tall, its only height (search, with the keyboard up).
 *
 * Every way out (the ×, a tap on the dim, a drag, the `dismiss` its content is handed) slides it off
 * its edge before [onDismiss] runs; the back gesture shrinks it towards that edge first
 * ([YomuSheetMotion]). Turning [visible] off removes it at once (its content may already be gone).
 * Content scrolls under a pinned header and dissolves there ([scrollable]; pass false when the
 * content has its own scroll container). Previews draw it in place.
 */
@Composable
fun YomuBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    // Sheets with their own scroll container (e.g. a LazyColumn) should pass false.
    scrollable: Boolean = true,
    // Optional lower bound for focused sheets such as in-book search.
    minHeight: Dp = 0.dp,
    // The side sheet's width from medium widths; at most the book panel's 392.
    wideMaxWidth: Dp = SideSheetMaxWidth,
    // Override the standard 24 dp horizontal gutter for full-width list surfaces.
    horizontalContentPadding: Dp? = null,
    // Whether the pinned header shows Stack's scroll-edge rule while content is scrolled under it.
    showScrollEdgeShadow: Boolean = true,
    // Off for a sheet whose changes show on the screen behind it (the reader's display menu): nothing
    // is dimmed, a hairline and shadow set the sheet off, and over a wide page it is a card floating
    // at the bottom, as tall as its content.
    dim: Boolean = true,
    tall: Boolean = false,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    if (!visible || LocalYomuSheetsHeld.current) return
    val windowSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val wide = YomuWidthClass.fromWidth(with(density) { windowSize.width.toDp() }).isWide
    // What changes the page behind it floats low over a wide page, which stays in view around it. A
    // landscape phone hasn't the height for that.
    val floating = wide && !dim && with(density) { windowSize.height.toDp() } >= FloatingSheetMinWindowHeight
    val side = wide && !floating
    val motion = rememberYomuSheetMotion(onGone = onDismiss)
    val dismiss: () -> Unit = remember(motion) { { motion.dismiss() } }
    val scrollState = rememberScrollState()
    val gutter = horizontalContentPadding ?: YomuTheme.space.lg
    val sideGutter = horizontalContentPadding ?: SideSheetGutter
    SheetWindow(motion, dim = dim && !wide) {
        // In the dark the sheet is a step lighter than the screen's sheets (StackColors.elevated).
        YomuFloatingSurface {
            CompositionLocalProvider(
                LocalYomuSheetScroll provides scrollState.takeIf { scrollable },
                LocalYomuSheetRule provides showScrollEdgeShadow,
                LocalYomuInSheet provides true,
                LocalYomuSheetMotion provides motion,
                LocalYomuSheetPresentation provides when {
                    floating -> YomuSheetPresentation.Floating
                    side -> YomuSheetPresentation.Side
                    else -> YomuSheetPresentation.Sheet
                },
            ) {
                if (side) {
                    SideSheetPanel(motion, scrollable, scrollState, wideMaxWidth, sideGutter, fill = dim) { content(dismiss) }
                } else {
                    BottomSheetPanel(motion, scrollable, scrollState, minHeight, gutter, floating, tall, outlined = !dim) { content(dismiss) }
                }
            }
        }
    }
}

/**
 * True while the screen that owns these sheets is covered by another page (e.g. the reader while
 * the font library it opened is on top): its sheets stay open in its state but aren't shown —
 * a sheet is its own window and would otherwise sit over the page in front, taking its back
 * presses. They rise again when the screen is back in front.
 */
val LocalYomuSheetsHeld = staticCompositionLocalOf { false }

/** The motion of the sheet around this content, for content that changes the sheet's height itself. */
val LocalYomuSheetMotion = staticCompositionLocalOf<YomuSheetMotion?> { null }

/** Whether a sheet's pinned header draws the scroll-edge rule. */
internal val LocalYomuSheetRule = staticCompositionLocalOf { true }

/**
 * The space a sheet keeps clear at its bottom (the gesture bar plus breathing room). A sheet that
 * scrolls its own content (`scrollable = false`) runs that content down to its very edge, so its
 * scroll container adds this as bottom content padding: rows scroll behind the gesture bar instead
 * of stopping at a hard edge above it.
 */
val LocalYomuSheetBottomInset = compositionLocalOf { 0.dp }

/**
 * The window a sheet lives in: a full-screen, edge-to-edge dialog window with no platform dim or
 * window animation of its own. The dim ([dim]: bottom sheets; a side sheet leaves the page
 * undimmed, as on Stack's tablet board) is drawn here, following the sheet
 * ([YomuSheetMotion.travel]); a tap outside the sheet dismisses it. Back (button or gesture) goes
 * to the sheet.
 */
@Composable
private fun SheetWindow(
    motion: YomuSheetMotion,
    dim: Boolean,
    panel: @Composable BoxScope.() -> Unit,
) {
    val frame: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { if (dim) drawRect(Color.Black.copy(alpha = YomuScrim.alpha * (1f - motion.travel).coerceIn(0f, 1f))) }
                    .pointerInput(motion) { detectTapGestures(onTap = { motion.dismiss() }) }
                    .semantics {
                        contentDescription = "Close sheet"
                        onClick {
                            motion.dismiss()
                            true
                        }
                    },
            )
            panel()
        }
    }
    if (LocalInspectionMode.current) {
        // Previews can't show a Dialog window: draw the dim and the sheet in place.
        frame()
        return
    }
    Dialog(
        onDismissRequest = { motion.dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val darkPage = YomuTheme.stack.isDark
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.apply {
                // An undimmed page (the reader's) keeps status icons that show on it, whatever the app's theme.
                if (!dim) WindowCompat.getInsetsController(this, view).isAppearanceLightStatusBars = !darkPage
                // The sheet draws its own dim and moves itself; the window only hosts it.
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setDimAmount(0f)
                setWindowAnimations(0)
                // The window is edge-to-edge, so the keyboard arrives as IME insets (resize mode makes
                // sure they are dispatched); the sheet pads itself above it.
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }
        YomuSheetBackHandler(motion)
        frame()
    }
}

/**
 * The sheet that rises from the bottom: a phone's, or ([floating]) a card low in the middle of a wide
 * page. Laid out against the whole window, so its height and its gaps can follow a finger without
 * composing anything; its content keeps one width, and only its height changes with the sheet's.
 */
@Composable
private fun BoxScope.BottomSheetPanel(
    motion: YomuSheetMotion,
    scrollable: Boolean,
    scrollState: ScrollState,
    minHeight: Dp,
    gutter: Dp,
    floating: Boolean,
    onlyTall: Boolean,
    outlined: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val stack = YomuTheme.stack
    val status = WindowInsets.statusBarsIgnoringVisibility
    val ime = WindowInsets.ime
    val gap = if (floating) FloatingSheetGap else PhoneSheetGap
    val display = rememberDisplayCornerRadii()?.bottom?.takeIf { it > 0.dp }
    val shape = remember(motion, floating, display) {
        if (floating) {
            SheetShape(motion, SheetWideCorner, SheetWideCorner, SheetWideCorner)
        } else {
            // Concentric with the display at rest, its very corners once the sheet reaches the edges.
            val bottom = ((display ?: SheetDisplayCornerFallback) - PhoneSheetGap).coerceAtLeast(MinSheetCorner)
            SheetShape(motion, minOf(PhoneSheetCorner, bottom), bottom, display ?: SheetDisplayCornerFallback)
        }
    }
    val rule = stack.rule
    val lined = outlined || floating || stack.flat
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .layout { measurable, constraints ->
                val room = constraints.maxHeight
                val gapPx = gap.toPx()
                val keyboard = ime.getBottom(this)
                val top = maxOf(status.getTop(this) + SheetTopClearance.roundToPx(), if (floating) FloatingSheetTop.roundToPx() else PhoneSheetTop.roundToPx())
                // A wide card keeps its gap at every height.
                val tallHeight = room - top - if (floating) gapPx.roundToInt() else 0
                val cap = if (onlyTall) tallHeight else minOf((room * RestingShare).roundToInt(), RestingMaxHeight.roundToPx()) + keyboard
                val rest = cap.coerceIn(0, tallHeight.coerceAtLeast(0))
                val rise = motion.rise
                val side = if (floating) gapPx else gapPx * (1f - rise.coerceAtMost(1f))
                val width = if (floating) {
                    minOf(constraints.maxWidth - gapPx.roundToInt() * 2, FloatingSheetMaxWidth.roundToPx())
                } else {
                    constraints.maxWidth - (side * 2).roundToInt()
                }
                val placeable = if (rise > 0f) {
                    val base = (motion.extentPx - gapPx).roundToInt()
                    val height = (base + motion.risePx * rise).roundToInt().coerceIn(0, room)
                    measurable.measure(Constraints.fixed(width, height))
                } else {
                    measurable.measure(Constraints(minWidth = width, maxWidth = width, maxHeight = rest)).also {
                        motion.extentPx = it.height + gapPx
                        val more = tallHeight - it.height
                        motion.canRise = !onlyTall && it.height >= rest - 1 && more > MinSheetRise.toPx()
                        motion.risePx = if (motion.canRise) more.toFloat() else it.height.toFloat()
                    }
                }
                layout(constraints.maxWidth, room) {
                    placeable.place((constraints.maxWidth - placeable.width) / 2, room - side.roundToInt() - placeable.height)
                }
            }
            .graphicsLayer {
                translationY = (size.height + gap.toPx()) * motion.travel
                val pulled = 1f - SheetPullShrink * motion.pull
                scaleX = pulled
                scaleY = pulled
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .yomuStretchShadow(PhoneSheetCorner, SheetShadow)
            .graphicsLayer {
                clip = true
                this.shape = shape.current()
                // Scaled by a back gesture as a picture: text set anew at every size shimmers.
                if (motion.pull > 0f) compositingStrategy = CompositingStrategy.Offscreen
            }
            .background(MaterialTheme.colorScheme.surface)
            // Undimmed, or pure black on a dimmed black page: a hairline marks its edge.
            .drawWithContent {
                drawContent()
                if (lined) drawOutline(shape.current().createOutline(size, layoutDirection, this), rule, style = Stroke(2.dp.toPx()))
            }
            .nestedScroll(motion.connection)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { motion.dragBy(it) },
                onDragStarted = { motion.held = true },
                onDragStopped = { velocity -> motion.release(velocity) },
            )
            // Keep taps on empty sheet space from reaching the dim behind it.
            .pointerInput(Unit) { detectTapGestures(onTap = {}) },
    ) {
        Column(
            modifier = Modifier
                // One width at every height, so growing never sets the text again.
                .layout { measurable, constraints ->
                    val spread = if (floating) 0 else (gap.toPx() * 2 * motion.rise.coerceAtMost(1f)).roundToInt()
                    val placeable = measurable.measure(constraints.offset(horizontal = -spread))
                    layout(constraints.constrainWidth(placeable.width + spread), placeable.height) { placeable.place(spread / 2, 0) }
                }
                // Above the keyboard; the sheet's surface still runs down behind it.
                .windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))
                .heightIn(min = minHeight)
                .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
                .padding(horizontal = gutter)
                .padding(top = SheetHeaderTop)
                // Clear of the gesture bar (the IME padding above already covers it while typing). A sheet
                // with its own scroll container gets this as LocalYomuSheetBottomInset instead.
                .then(
                    if (scrollable) {
                        Modifier
                            .then(if (floating) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)))
                            .padding(bottom = YomuTheme.space.md)
                    } else {
                        Modifier
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xxs),
        ) {
            val inset = if (scrollable) 0.dp else (if (floating) 0.dp else navigationBarBottom()) + YomuTheme.space.md
            CompositionLocalProvider(LocalYomuSheetBottomInset provides inset, LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content() }
        }
        SheetHandle(motion, Modifier.align(Alignment.TopCenter))
    }
}

/** The bar at a sheet's top: drag it to size the sheet, tap it to switch between the two heights. */
@Composable
private fun SheetHandle(motion: YomuSheetMotion, modifier: Modifier) {
    val quiet = YomuTheme.stack.muted
    val held = animateFloatAsState(
        if (motion.held) 1f else 0f,
        if (yomuAnimationsEnabled()) MaterialTheme.motionScheme.fastEffectsSpec() else snap(),
        label = "sheetHandle",
    )
    Box(
        modifier
            .size(96.dp, 32.dp)
            .semantics {
                contentDescription = "Sheet handle"
                role = Role.Button
                if (motion.canRise && !motion.tall) expand { motion.toggle().let { true } }
                if (motion.tall) collapse { motion.settle().let { true } }
                dismiss { motion.dismiss().let { true } }
                onClick(
                    label = if (motion.tall) {
                        "Make smaller"
                    } else if (motion.canRise) {
                        "Make taller"
                    } else {
                        "Close"
                    },
                ) {
                    if (motion.canRise) motion.toggle() else motion.dismiss()
                    true
                }
            }
            .pointerInput(motion) { detectTapGestures(onTap = { motion.toggle() }) }
            .drawBehind {
                val w = 36.dp.toPx() * (1f + 0.4f * held.value)
                val h = 5.dp.toPx()
                drawRoundRect(
                    quiet.copy(alpha = 0.55f + 0.45f * held.value),
                    topLeft = Offset((size.width - w) / 2, 10.dp.toPx()),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(h / 2),
                )
            },
    )
}

/** The sheet's outline: its bottom corners grow into the display's as it reaches the edges. Read while drawing. */
private class SheetShape(private val motion: YomuSheetMotion, private val top: Dp, private val bottom: Dp, private val bottomTall: Dp) {
    private val rest = shape(bottom)

    fun current(): RoundedCornerShape {
        val rise = motion.rise.coerceAtMost(1f)
        return if (rise == 0f || bottom == bottomTall) rest else shape(lerp(bottom, bottomTall, rise))
    }

    private fun shape(bottom: Dp) = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
private fun navigationBarBottom(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** From medium widths: a panel floating by the end edge, sliding in from it. */
@Composable
private fun BoxScope.SideSheetPanel(
    motion: YomuSheetMotion,
    scrollable: Boolean,
    scrollState: ScrollState,
    maxWidth: Dp,
    sideGutter: Dp,
    fill: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    // +1 when "toward the end edge" is +x.
    val towardEdge = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val marginPx = with(LocalDensity.current) { SideSheetMargin.toPx() }
    Column(
        modifier = Modifier
            .align(if (fill) Alignment.CenterEnd else Alignment.BottomEnd)
            .yomuFloatingPanelInsets(SideSheetMargin)
            .then(if (fill) Modifier.fillMaxHeight() else Modifier)
            .widthIn(max = maxWidth.coerceAtMost(SideSheetMaxWidth))
            .fillMaxWidth()
            .onSizeChanged { motion.extentPx = it.width + marginPx }
            .graphicsLayer {
                translationX = (size.width + marginPx) * motion.travel * towardEdge
                val pulled = 1f - SheetPullShrink * motion.pull
                scaleX = pulled
                scaleY = pulled
                transformOrigin = TransformOrigin(if (towardEdge > 0f) 1f else 0f, 0.5f)
            }
            // No dim behind it: a soft shadow and a hairline set it off the page.
            .yomuFloatingPanel(YomuTheme.stack)
            .graphicsLayer { if (motion.pull > 0f) compositingStrategy = CompositingStrategy.Offscreen }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta -> motion.dragBy(delta * towardEdge) },
                onDragStopped = { velocity -> motion.release(velocity * towardEdge) },
            )
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            .windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))
            .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
            .padding(start = sideGutter, end = sideGutter, top = SideSheetTop)
            .then(
                if (scrollable) {
                    Modifier.padding(bottom = YomuTheme.space.lg)
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xxs),
    ) {
        val inset = if (scrollable) 0.dp else YomuTheme.space.lg
        CompositionLocalProvider(LocalYomuSheetBottomInset provides inset, LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content() }
    }
}

private val SheetShadow = Shadow(radius = 40.dp, offset = DpOffset(0.dp, 12.dp), color = Color.Black.copy(alpha = 0.2f))

/** How much a back gesture shrinks a sheet. */
private const val SheetPullShrink = 0.07f

private const val RestingShare = 0.62f
private val RestingMaxHeight = 556.dp

/** A tall sheet's top, below the window's (and never closer than [SheetTopClearance] to the status bar). */
private val PhoneSheetTop = 80.dp
private val FloatingSheetTop = 80.dp
private val SheetTopClearance = 16.dp

/** Less than this isn't worth a second height. */
private val MinSheetRise = 48.dp

private val PhoneSheetGap = 8.dp
private val FloatingSheetGap = 24.dp
private val PhoneSheetCorner = 34.dp
private val SheetDisplayCornerFallback = 46.dp
private val MinSheetCorner = 24.dp
private val SheetWideCorner = 32.dp

/** Where a sheet's header row starts, under its handle. */
private val SheetHeaderTop = 24.dp

private val FloatingSheetMaxWidth = 560.dp
private val SideSheetMargin = 12.dp
private val FloatingSheetMinWindowHeight = 480.dp

/** The side panel is as wide as the book's. */
private val SideSheetMaxWidth = YomuFloatingPanelWidth
private val SideSheetGutter = 24.dp
private val SideSheetTop = 14.dp

/** The one softening: behind a sheet or dialog the screen dims by 28%, never blurs. */
val YomuScrim: Color = Color.Black.copy(alpha = 0.28f)

/** Sets the enclosing dialog window's dim to [YomuScrim] (call inside a `Dialog`'s content). */
@Composable
fun YomuDialogWindowDim() {
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.setDimAmount(YomuScrim.alpha)
    }
}
