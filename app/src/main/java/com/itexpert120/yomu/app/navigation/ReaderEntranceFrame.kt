package com.itexpert120.yomu.app.navigation

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.YomuBookCoverAspectRatio
import com.itexpert120.yomu.core.designsystem.YomuBookOpening
import com.itexpert120.yomu.core.designsystem.YomuLoadingIndicator
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuOpeningCoverWidth
import com.itexpert120.yomu.feature.reader.LocalReaderWindowReady
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Whether opening the reader plays the book opening: from Home or from the book's own page. */
internal fun opensFromCover(toReader: Boolean, fromLibrary: Boolean, fromBook: Boolean): Boolean = toReader && (fromLibrary || fromBook)

/** Navigation keeps the page underneath this long: until the page's colour has covered it. */
private const val EntranceHoldMillis = 500

/** The page's colour is known almost at once; a very slow read of it doesn't hold the opening. */
private const val PageColorGraceMillis = 200L

/** A book still not open after this shows that it is being worked on, under its cover. */
private const val SlowBookMillis = 1500L

/** The cover is where it is going, to the eye: the page may come in. */
private const val Landed = 0.985f

/** The cover goes first and the text follows, so the two are barely seen through each other. */
private fun coverShare(pageIn: Float): Float = (1f - pageIn / 0.55f).coerceIn(0f, 1f)

private fun textShare(pageIn: Float): Float = ((pageIn - 0.35f) / 0.65f).coerceIn(0f, 1f)

/**
 * A book opening. The page's colour fades in over the page underneath while the book's cover
 * ([flight]) moves from where it stood to the middle, growing as it goes. There it waits until the
 * reader has laid out its first page (or failed), and the page fades in as the cover fades away.
 * Without a cover to move (it was scrolled out of sight) the reader comes in at once and shows the
 * cover itself while it loads. The reader's opening is never held up; only what is drawn waits.
 *
 * Nothing moves when [opens] is false, animations are off (navigation crossfades instead), or the
 * page is not opening (a restored reader, a pop): the frame then just draws the reader. Every
 * animated value is read while drawing.
 */
@Composable
internal fun AnimatedContentScope.ReaderEntranceFrame(
    opens: Boolean,
    flight: YomuBookOpening.Flight?,
    opening: YomuBookOpening,
    pageReady: Flow<Boolean>,
    // Null until the reader knows its settings.
    pageColor: Color?,
    space: ReaderEntranceSpace,
    content: @Composable () -> Unit,
) {
    val motionEnabled = yomuAnimationsEnabled()
    // A page restored after a configuration change doesn't replay its opening.
    val firstShown = rememberSaveable { mutableStateOf(true) }
    val active = remember { opens && motionEnabled && firstShown.value }
    LaunchedEffect(Unit) { firstShown.value = false }
    val scheme = MaterialTheme.motionScheme
    val travel = rememberSheetSpring()

    // Only keeps navigation's transition, and with it the page underneath, going while the colour
    // comes in. Every other move snaps, so a pop gains no length here.
    transition.animateFloat(
        transitionSpec = { if (active && initialState == EnterExitState.PreEnter) tween(EntranceHoldMillis, easing = LinearEasing) else snap() },
        label = "readerEntranceHold",
    ) { state -> if (active && state == EnterExitState.PreEnter) 0f else 1f }

    val ground = remember { Animatable(if (active) 0f else 1f) }
    val move = remember { Animatable(0f) }
    val waiting = remember { Animatable(0f) }
    val pageIn = remember { Animatable(if (active) 0f else 1f) }
    // The entrance has finished: the page is fully in and its move has settled. Until then the
    // reader leaves the window (system bars) alone, and the library stays drawn under it.
    var arrived by remember { mutableStateOf(!active && transition.currentState != EnterExitState.PreEnter) }
    val token = remember { Any() }
    if (active && !arrived) {
        DisposableEffect(token) {
            space.libraryUnder(token, true)
            onDispose {
                space.libraryUnder(token, false)
                flight?.let(opening::land)
            }
        }
    }
    val knownColor by rememberUpdatedState(pageColor)
    LaunchedEffect(Unit) {
        if (active) {
            // The page's first frame is its heaviest; the motion starts after it, from its very start.
            withFrameNanos { }
            withFrameNanos { }
            launch {
                withTimeoutOrNull(PageColorGraceMillis) { snapshotFlow { knownColor }.first { it != null } }
                ground.animateTo(1f, scheme.defaultEffectsSpec())
            }
            if (flight != null) {
                opening.lift(flight)
                launch { move.animateTo(1f, travel) }
                val slow = launch {
                    delay(SlowBookMillis)
                    waiting.animateTo(1f, scheme.slowEffectsSpec())
                }
                pageReady.first { it }
                slow.cancel()
                snapshotFlow { move.value }.first { it >= Landed }
            }
            snapshotFlow { ground.value }.first { it >= Landed }
            pageIn.animateTo(1f, scheme.slowEffectsSpec())
        }
        if (!arrived) {
            snapshotFlow { transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible }.first { it }
            arrived = true
        }
    }

    val groundColor = pageColor ?: YomuTheme.stack.desk
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { if (active && !arrived) drawRect(groundColor, alpha = ground.value.coerceIn(0f, 1f)) },
    ) {
        CompositionLocalProvider(LocalReaderWindowReady provides arrived) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (flight == null) pageIn.value.coerceIn(0f, 1f) else textShare(pageIn.value) }) { content() }
        }
        if (active && flight != null && !arrived) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = coverShare(pageIn.value) }
                    .clearAndSetSemantics { contentDescription = "Opening book" },
                contentAlignment = Alignment.Center,
            ) {
                val windowWidth = constraints.maxWidth
                val windowHeight = constraints.maxHeight
                val coverWidth = yomuOpeningCoverWidth(maxWidth, maxHeight)
                flight.cover(
                    Modifier
                        .width(coverWidth)
                        // Laid out where it lands, and drawn back toward where it came from.
                        .graphicsLayer {
                            val left = 1f - move.value
                            val shrink = 1f - (1f - flight.from.width / size.width) * left
                            scaleX = shrink
                            scaleY = shrink
                            translationX = (flight.from.center.x - windowWidth / 2f) * left
                            translationY = (flight.from.center.y - windowHeight / 2f) * left
                        },
                )
                Box(
                    Modifier
                        .offset(y = coverWidth / YomuBookCoverAspectRatio / 2 + 40.dp)
                        .graphicsLayer { alpha = waiting.value },
                ) {
                    val ink = if (groundColor.luminance() > 0.5f) Color.Black else Color.White
                    CompositionLocalProvider(LocalContentColor provides ink.copy(alpha = 0.6f)) { YomuLoadingIndicator() }
                }
            }
        }
    }
}

/**
 * Whether an opening reader still needs the library drawn under it. The reader's entrance sets it
 * while its page comes in; the library layer reads it. Only the setter clears it.
 */
@Stable
internal class ReaderEntranceSpace {
    var libraryUnder by mutableStateOf(false)
        private set
    private var owner: Any? = null

    fun libraryUnder(by: Any, under: Boolean) {
        if (under) {
            owner = by
            libraryUnder = true
        } else if (owner === by) {
            owner = null
            libraryUnder = false
        }
    }
}
