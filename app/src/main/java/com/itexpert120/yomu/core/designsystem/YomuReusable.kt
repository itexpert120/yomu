package com.itexpert120.yomu.core.designsystem

import android.view.WindowManager
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

/** Material 3 drag handle compatibility wrapper for [YomuBottomSheet]s. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YomuSheetDragHandle() {
    BottomSheetDefaults.DragHandle(
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

/**
 * The scroll state of the [YomuBottomSheet] around this content, while the sheet scrolls its
 * content itself; the sheet's [YomuSheetHeader] uses it to stay pinned at the sheet's top.
 */
internal val LocalYomuSheetScroll = staticCompositionLocalOf<ScrollState?> { null }

/**
 * Stack's modal sheet. On phones it runs the full width of the window, flush to its bottom edge
 * and drawn behind the gesture bar (its content is padded clear of it): sheet-coloured, top radius
 * 32, no drag handle (the [YomuSheetHeader] title row carries the close ×). It rises on the default
 * spatial spring while the screen behind dims by 28% (no blur). From medium widths it
 * is a floating panel by the end edge instead (≤[wideMaxWidth], corners 32).
 *
 * Every way out — the ×, back, a tap on the dim, a drag toward its edge (from the title row, or a
 * pull past the top of its content), the `dismiss` its content is handed — slides it off its edge
 * on the same spring before [onDismiss] runs. The system back gesture moves it with the finger
 * toward its edge, then completes or springs back ([YomuSheetMotion]). Turning [visible] off
 * removes it at once (its content may already be gone). Content taller than 60% of the window
 * scrolls ([scrollable]; pass false when the content has its own scroll container), under a
 * pinned header with Stack's scroll-edge rule. Previews draw it in place.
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
                LocalYomuSheetPresentation provides when {
                    floating -> YomuSheetPresentation.Floating
                    side -> YomuSheetPresentation.Side
                    else -> YomuSheetPresentation.Sheet
                },
            ) {
                if (floating) {
                    FloatingSheetPanel(motion, scrollable, scrollState, gutter) { content(dismiss) }
                } else if (side) {
                    SideSheetPanel(motion, scrollable, scrollState, wideMaxWidth, sideGutter, fill = dim) { content(dismiss) }
                } else {
                    BottomSheetPanel(motion, scrollable, scrollState, minHeight, gutter, outlined = !dim) { content(dismiss) }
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

/** The phone sheet: full width, flush to the bottom edge, rising from below. */
@Composable
private fun BoxScope.BottomSheetPanel(
    motion: YomuSheetMotion,
    scrollable: Boolean,
    scrollState: ScrollState,
    minHeight: Dp,
    gutter: Dp,
    outlined: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    // Tall content is capped at 60% of the window and scrolls inside the sheet.
    val maxHeight = windowHeight * 0.6f
    // The sheet's top corners echo the display's bottom corners (32dp where it reports none).
    val corner = yomuSheetCorner()
    val sheetShape = remember(corner) { RoundedCornerShape(topStart = corner, topEnd = corner) }
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            // Never under the status bar or a cutout, even while the reader hides the bars.
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))
            .padding(top = SheetTopClearance)
            .onSizeChanged { motion.extentPx = it.height.toFloat() }
            .graphicsLayer { translationY = size.height * motion.travel }
            .then(if (outlined) Modifier.yomuStretchShadow(corner, UndimmedSheetShadow) else Modifier)
            .clip(sheetShape)
            .background(MaterialTheme.colorScheme.surface)
            // Pure black: the sheet is as black as the dimmed page, so a hairline marks its edge.
            .then(if (outlined || YomuTheme.stack.flat) Modifier.border(1.dp, YomuTheme.stack.rule, sheetShape) else Modifier)
            .nestedScroll(motion.connection)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { motion.dragBy(it) },
                onDragStopped = { velocity -> motion.release(velocity) },
            )
            // Keep taps on empty sheet space from reaching the dim behind it.
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            // Above the keyboard; the sheet's surface still runs down behind it.
            .windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))
            .then(
                if (scrollable) {
                    Modifier
                        .heightIn(min = minHeight.coerceAtMost(maxHeight), max = maxHeight)
                        .verticalScroll(scrollState)
                } else {
                    Modifier.heightIn(min = minHeight.coerceAtMost(maxHeight))
                },
            )
            .padding(horizontal = gutter)
            .padding(top = YomuTheme.space.xs)
            // Clear of the gesture bar (the IME padding above already covers it while typing). A sheet
            // with its own scroll container gets this as LocalYomuSheetBottomInset instead.
            .then(
                if (scrollable) {
                    Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                        .padding(bottom = YomuTheme.space.md)
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xxs),
    ) {
        val inset = if (scrollable) 0.dp else navigationBarBottom() + YomuTheme.space.md
        CompositionLocalProvider(LocalYomuSheetBottomInset provides inset, LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content() }
    }
}

@Composable
private fun navigationBarBottom(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Over a wide page that stays in view: a card floating at the bottom, in the middle, rising from below. */
@Composable
private fun BoxScope.FloatingSheetPanel(
    motion: YomuSheetMotion,
    scrollable: Boolean,
    scrollState: ScrollState,
    gutter: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val maxHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.6f
    val margin = maxOf(navigationBarBottom(), YomuFloatingPanelMargin)
    val marginPx = with(density) { margin.toPx() }
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))
            .windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))
            .padding(horizontal = YomuFloatingPanelMargin)
            .padding(top = SheetTopClearance, bottom = margin)
            .widthIn(max = FloatingSheetMaxWidth)
            .fillMaxWidth()
            .onSizeChanged { motion.extentPx = it.height + marginPx }
            .graphicsLayer { translationY = (size.height + marginPx) * motion.travel }
            .yomuFloatingPanel(YomuTheme.stack)
            .nestedScroll(motion.connection)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { motion.dragBy(it) },
                onDragStopped = { velocity -> motion.release(velocity) },
            )
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            .then(if (scrollable) Modifier.heightIn(max = maxHeight).verticalScroll(scrollState) else Modifier)
            .padding(horizontal = gutter)
            .padding(top = YomuTheme.space.xs, bottom = if (scrollable) YomuTheme.space.md else 0.dp),
        verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xxs),
    ) {
        val inset = if (scrollable) 0.dp else YomuTheme.space.md
        CompositionLocalProvider(LocalYomuSheetBottomInset provides inset, LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content() }
    }
}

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
    val marginPx = with(LocalDensity.current) { YomuFloatingPanelMargin.toPx() }
    Column(
        modifier = Modifier
            .align(if (fill) Alignment.CenterEnd else Alignment.BottomEnd)
            .yomuFloatingPanelInsets()
            .then(if (fill) Modifier.fillMaxHeight() else Modifier)
            .widthIn(max = maxWidth.coerceAtMost(SideSheetMaxWidth))
            .fillMaxWidth()
            .onSizeChanged { motion.extentPx = it.width + marginPx }
            .graphicsLayer { translationX = (size.width + marginPx) * motion.travel * towardEdge }
            // No dim behind it: a soft shadow and a hairline set it off the page.
            .yomuFloatingPanel(YomuTheme.stack)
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

private val UndimmedSheetShadow = Shadow(radius = 40.dp, offset = DpOffset(0.dp, (-6).dp), color = Color.Black.copy(alpha = 0.12f))

/** How far below the status bar a sheet at its tallest still leaves the screen showing. */
private val SheetTopClearance = 24.dp

private val FloatingSheetMaxWidth = 600.dp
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
