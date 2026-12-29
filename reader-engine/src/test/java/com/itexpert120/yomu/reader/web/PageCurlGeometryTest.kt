package com.itexpert120.yomu.reader.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class PageCurlGeometryTest {
    private val w = 1000f
    private val h = 1400f

    @Test
    fun flatAndLandedPagesHaveNoCurl() {
        val flat = CurlShape(0f, w, h, w, h, w, h)
        assertEquals(0f, flat.radius, 0.001f)
        assertEquals(0f, flat.progress, 0.001f)
        val landed = CurlShape(0f, w, h, w, h, -w, h)
        assertEquals(0f, landed.radius, 0.001f)
        assertEquals(1f, landed.progress, 0.001f)
        val midway = CurlShape(0f, w, h, w, h, 0f, h)
        assertTrue(midway.radius > 0f)
    }

    @Test
    fun theCornerLandsUnderThePoint() {
        // A page curled from its bottom corner: the corner, after its half turn round the cylinder
        // and the flat stretch back, is where the point is.
        val s = CurlShape(0f, w, h, w, h, 300f, 1200f)
        val cornerD = (s.cornerX - s.axisX) * s.normalX + (s.cornerY - s.axisY) * s.normalY
        val pointD = (s.pointX - s.axisX) * s.normalX + (s.pointY - s.axisY) * s.normalY
        assertEquals(Math.PI.toFloat() * s.radius - cornerD, pointD, 0.01f)
    }

    @Test
    fun aDragFromTheEdgeTurnsTheWholePageByTheFarEdge() {
        val grip = CurlGrip(0f, w, h, startX = 900f, startY = 1300f, fromTurned = false)
        assertEquals(h, grip.cornerY)
        val (x0, _) = grip.point(900f, 1300f)
        assertEquals(w, x0, 0.5f)
        val (x1, _) = grip.point(0f, 1300f)
        assertEquals(-w, x1, w * 0.06f)
    }

    @Test
    fun theLeafNeverRacesAheadOfTheFinger() {
        // A spread swiped from its far page, and a single page from near its spine or its free edge.
        val spread = CurlGrip(w, w, h, startX = 200f, startY = h / 2, fromTurned = false)
        assertTrue(2 * w - spread.point(100f, h / 2).first <= 150f)
        val single = CurlGrip(0f, w, h, startX = 100f, startY = h / 2, fromTurned = false)
        assertTrue(w - single.point(0f, h / 2).first <= 250f)
        val back = CurlGrip(0f, w, h, startX = 900f, startY = h / 2, fromTurned = true)
        assertTrue(back.point(1000f, h / 2).first + w <= 250f)
    }

    @Test
    fun aSmallPullNeverSwingsTheFoldRound() {
        for (startY in listOf(0f, h / 2, h)) {
            val grip = CurlGrip(w, w, h, startX = 1.8f * w, startY = startY, fromTurned = false)
            for (dy in listOf(-300f, 300f)) {
                val (x, y) = grip.point(1.8f * w - 20f, startY + dy)
                val s = CurlShape(w, w, h, grip.cornerX, grip.cornerY, x, y)
                assertTrue("normal ${s.normalX}", s.normalX > 0.8f)
            }
        }
    }

    @Test
    fun aCornerPulledSteeplyLiftsInsteadOfLyingFlat() {
        for (hinge in listOf(0f, w)) {
            for ((startY, dy) in listOf(h * 0.95f to -300f, h * 0.05f to 300f)) {
                val from = hinge + 0.9f * w
                val grip = CurlGrip(hinge, w, h, startX = from, startY = startY, fromTurned = false)
                // Straight up, and even a little back past where it was taken.
                for (dx in listOf(-20f, 0f, 20f)) {
                    val (x, y) = grip.point(from + dx, startY + dy)
                    val s = CurlShape(hinge, w, h, grip.cornerX, grip.cornerY, x, y)
                    assertTrue("flat at $dx: ${s.distance}", s.distance > 80f)
                    assertTrue("creased at $dx: ${s.radius}", s.radius > 10f)
                }
            }
        }
    }

    @Test
    fun theFarEndNeverFoldsOverWithoutARoll() {
        // Wherever the page is held and the finger goes: paper lifted well off the page has a roll.
        for (hinge in listOf(0f, w)) {
            for (grab in listOf(0.02f, 0.2f, 0.35f, 0.5f, 0.65f, 0.8f, 0.98f)) {
                val from = hinge + 0.9f * w
                val grip = CurlGrip(hinge, w, h, startX = from, startY = h * grab, fromTurned = false)
                val full = CurlShape(hinge, w, h, hinge + w, h, hinge, h).radius
                for (dx in -100..600 step 10) {
                    for (dy in -700..700 step 20) {
                        val (x, y) = grip.point(from - dx, h * grab + dy)
                        val s = CurlShape(hinge, w, h, grip.cornerX, grip.cornerY, x, y)
                        val lifted = listOf(0f, h).maxOf { (s.cornerX - s.axisX) * s.normalX + (it - s.axisY) * s.normalY }
                        if (lifted > 0.15f * w) {
                            assertTrue("$lifted px folded over a ${s.radius} px roll at $grab, $dx, $dy", s.radius > full * 0.25f)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aHeldPageNeverJumpsHoweverTheFingerWanders() {
        for (fromTurned in listOf(false, true)) {
            for (startY in listOf(h * 0.05f, h / 2, h * 0.95f)) {
                val startX = if (fromTurned) 0.1f * w else 0.9f * w
                val grip = CurlGrip(0f, w, h, startX, startY, fromTurned)
                for (radius in listOf(30f, 150f, 400f)) {
                    var last: Pair<Float, Float>? = null
                    for (step in 0..720) {
                        val a = Math.toRadians(step / 2.0)
                        val here = grip.point(startX + radius * Math.cos(a).toFloat(), startY + radius * Math.sin(a).toFloat())
                        last?.let { (x, y) ->
                            val moved = hypot(here.first - x, here.second - y)
                            val finger = radius * Math.toRadians(0.5).toFloat()
                            assertTrue("jumped $moved for $finger", moved <= finger * 5f + 0.5f)
                        }
                        last = here
                    }
                }
            }
        }
    }

    @Test
    fun aPageAboutToLandIsAlreadyNearlyStraight() {
        val grip = CurlGrip(0f, w, h, startX = 0.9f * w, startY = h, fromTurned = false)
        val (_, y) = grip.constrain(-0.95f * w, 0f)
        assertTrue(h - y <= 0.05f * w)
    }

    @Test
    fun theFoldKeepsPaceWithASmallPull() {
        for (hinge in listOf(0f, w)) {
            var last = 0f
            for (px in 5..400 step 5) {
                val s = CurlShape(hinge, w, h, hinge + w, h / 2, hinge + w - px, h / 2)
                assertTrue("fold leapt at $px", s.axisOffset - last <= 5f * 2f)
                assertTrue("fold went back at $px", s.axisOffset >= last)
                last = s.axisOffset
            }
        }
    }

    @Test
    fun aHeldLeafFollowsAlikeAtEveryRefreshRate() {
        fun left(hz: Int): Float {
            var gap = 1f
            repeat(hz / 20) { gap -= gap * followShare(1f / hz, 0.014f) }
            return gap
        }
        assertEquals(left(60), left(120), 0.001f)
        assertTrue(left(60) < 0.05f)
    }

    @Test
    fun aLeafCaughtInTheAirStaysWhereItIs() {
        for (fromTurned in listOf(false, true)) {
            val grip = CurlGrip(w, w, h, startX = 1500f, startY = 300f, fromTurned = fromTurned, startAlong = 0.4f, heldY = h)
            val (x, y) = grip.point(1500f, 300f)
            assertEquals(2 * w - 0.4f * 2 * w, x, 0.5f)
            assertEquals(h, y, 0.5f)
        }
    }

    @Test
    fun aTurnLetGoKeepsThePointsOwnSpeed() {
        val grip = CurlGrip(0f, w, h, startX = 900f, startY = h / 2, fromTurned = false)
        val (vx, _) = grip.pointVelocity(500f, h / 2, -1000f, 0f)
        assertEquals(-1000f * 2 * w / 900f, vx, 10f)
    }

    @Test
    fun thePaperNeverTears() {
        val grip = CurlGrip(0f, w, h, startX = 900f, startY = 50f, fromTurned = false)
        val (x, y) = grip.point(-400f, 1400f)
        assertTrue(hypot(x - 0f, y - grip.cornerY) <= w + 0.5f)
        assertTrue(hypot(x - 0f, y - h) <= hypot(w, h) + 0.5f)
    }

    @Test
    fun theFoldNeverCrossesTheSpine() {
        for ((leaf, tall) in listOf(2560f to 1600f, w to h, 1080f to 2340f)) {
            for (grab in listOf(0.05f, 0.5f, 0.6f, 0.95f)) {
                val grip = CurlGrip(0f, leaf, tall, startX = leaf * 0.9f, startY = tall * grab, fromTurned = false)
                for (i in 0..40) {
                    for (j in 0..40) {
                        val (x, y) = grip.point(leaf * i / 40, tall * (j / 30f - 0.15f))
                        val s = CurlShape(0f, leaf, tall, grip.cornerX, grip.cornerY, x, y)
                        for (spineY in listOf(0f, tall)) {
                            val past = -s.axisX * s.normalX + (spineY - s.axisY) * s.normalY
                            // A single page's spine is the screen's edge: the roll may pass it, no further.
                            assertTrue("spine lifted by $past px", past <= s.radius + 1f)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aSpreadsFoldStopsAtTheSpine() {
        val grip = CurlGrip(w, w, h, startX = 1.9f * w, startY = h / 2, fromTurned = false)
        for (i in 0..40) {
            val (x, y) = grip.point(2 * w * i / 40, h / 2)
            val s = CurlShape(w, w, h, grip.cornerX, grip.cornerY, x, y)
            assertTrue(s.axisX >= w - 1f)
        }
    }

    @Test
    fun aSinglePagesRollLeavesTheScreenBeforeTheTurnEnds() {
        for (share in listOf(0.93f, 0.96f, 0.99f)) {
            val s = CurlShape(0f, w, h, w, h / 2, w - 2 * w * share, h / 2)
            // At most a hair at the very landing, where the roll has all but flattened.
            assertTrue("roll still showing at $share", s.axisX + s.radius <= w * 0.006f)
        }
    }

    @Test
    fun aTapSweepsFromTheHeightTapped() {
        for (cornerY in listOf(0f, h / 2, h)) {
            assertEquals(w to cornerY, tapPath(0f, w, h, cornerY, 0f))
            assertEquals(cornerY, tapPath(0f, w, h, cornerY, 1f).second, 0.5f)
            assertTrue(tapPath(0f, w, h, cornerY, 0.5f).second in 0f..h)
        }
    }

    @Test
    fun releaseCommitsByDistanceOrFling() {
        val grip = CurlGrip(0f, w, h, startX = 900f, startY = 700f, fromTurned = false)
        assertFalse(grip.commits(pointX = 900f, velocityX = 0f, minFling = 100f))
        assertTrue(grip.commits(pointX = 200f, velocityX = 0f, minFling = 100f))
        assertTrue(grip.commits(pointX = 950f, velocityX = -2000f, minFling = 100f))
        assertFalse(grip.commits(pointX = 200f, velocityX = 2000f, minFling = 100f))
        // Past a third, but on its way back: put back. A slow creep onward is no fling.
        assertFalse(grip.commits(pointX = 200f, velocityX = 250f, minFling = 100f))
        assertFalse(grip.commits(pointX = 950f, velocityX = -400f, minFling = 100f))
        val back = CurlGrip(0f, w, h, startX = 50f, startY = 700f, fromTurned = true)
        assertEquals(-w, back.rest(commit = false).first)
        assertEquals(w, back.rest(commit = true).first)
        assertTrue(back.commits(pointX = 400f, velocityX = 0f, minFling = 100f))
    }
}
