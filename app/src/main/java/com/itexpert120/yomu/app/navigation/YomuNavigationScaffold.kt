package com.itexpert120.yomu.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.LocalStackPlacesHeight
import com.itexpert120.yomu.core.designsystem.LocalYomuWidthMove
import com.itexpert120.yomu.core.designsystem.StackPlaces
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.YomuNavigationBar
import com.itexpert120.yomu.core.designsystem.YomuNavigationBarItem
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.icons.StackIcons

internal enum class YomuTopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    Home("Home", StackIcons.Home, StackIcons.HomeFilled),
    Library("Library", StackIcons.LibraryBooks, StackIcons.LibraryBooksFilled),
    Statistics("Statistics", StackIcons.Monitoring, StackIcons.MonitoringFilled),
}

/**
 * How much of the window's bottom the top-level navigation bar currently covers, so app-wide notices
 * can float above it instead of over it. Written by [YomuTopLevelNavigation]; 0 while no bar shows.
 */
@Stable
class YomuBottomChromeInset {
    var height: Dp by mutableStateOf(0.dp)
        internal set
}

val LocalYomuBottomChromeInset = staticCompositionLocalOf { YomuBottomChromeInset() }

/**
 * Whether the bottom navigation bar is showing under this content: the content then ends above the
 * bar (which pads itself for the gesture area), so it doesn't pad for the gesture area again.
 * False on wide screens (the places are along the top) and while a contextual toolbar has replaced the bar.
 */
val LocalYomuNavigationBarShown = compositionLocalOf { false }

/**
 * Called by the start screen once its first frame shows real content (not a loading placeholder),
 * so the platform splash can hand over straight to it. A no-op outside the app shell.
 */
val LocalYomuContentReady = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * The top-level navigation: three words with icons along the bottom of a phone, and from medium
 * widths the same three along the top ([StackPlaces]), with the gear at the end. Either
 * stays put while the content scrolls or changes; picking books in the library replaces it
 * ([barVisible]).
 */
@Composable
internal fun YomuTopLevelNavigation(
    selected: YomuTopLevelDestination,
    onSelected: (YomuTopLevelDestination) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    barVisible: Boolean = true,
    content: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // By the full width: a book pane opening beside the library never swaps the navigation.
        val fullWidth = maxWidth + with(LocalDensity.current) { LocalYomuWidthMove.current.fullExtra().toDp() }
        if (YomuWidthClass.fromWidth(fullWidth).isWide) {
            val height = if (maxHeight < ShortWindowHeight) PlacesHeightShort else PlacesHeight
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.systemBarsIgnoringVisibility
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Horizontal),
                    ),
            ) {
                CompositionLocalProvider(LocalStackPlacesHeight provides height) { content(Modifier.fillMaxSize()) }
                val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedVisibility(visible = barVisible, enter = fadeIn(fade), exit = fadeOut(fade)) {
                    StackPlaces(
                        places = YomuTopLevelDestination.entries.map { it.label },
                        selected = selected.ordinal,
                        onSelect = { onSelected(YomuTopLevelDestination.entries[it]) },
                        onOpenSettings = onOpenSettings,
                        height = height,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
                    )
                }
            }
        } else {
            val density = LocalDensity.current
            val showBar = barVisible
            val inset = LocalYomuBottomChromeInset.current
            var barHeight by remember { mutableStateOf(0.dp) }
            // While the bar is away nothing covers the bottom but the system gesture area.
            val covered = if (showBar) barHeight else 0.dp
            SideEffect { inset.height = covered }
            DisposableEffect(inset) { onDispose { inset.height = 0.dp } }
            // The bar fades where it stands. The content takes the whole height as soon as the bar
            // starts to go and ends above it again only once it is fully back, so a contextual
            // toolbar (picking books) stands exactly in its place under both fades.
            val bar = remember { MutableTransitionState(showBar) }.apply { targetState = showBar }
            val barStands = bar.currentState && bar.isIdle
            NavigationBarLayout(
                barStands = barStands,
                content = {
                    CompositionLocalProvider(LocalYomuNavigationBarShown provides barStands) {
                        content(Modifier.fillMaxSize())
                    }
                },
            ) {
                val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedVisibility(visibleState = bar, enter = fadeIn(fade), exit = fadeOut(fade)) {
                    YomuNavigationBar(
                        modifier = Modifier.onSizeChanged { size ->
                            barHeight = with(density) { size.height.toDp() }
                        },
                    ) {
                        YomuTopLevelDestination.entries.forEach { destination ->
                            YomuNavigationBarItem(
                                selected = selected == destination,
                                onClick = { onSelected(destination) },
                                icon = destination.icon,
                                selectedIcon = destination.selectedIcon,
                                label = destination.label,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** [content] over the whole height, or down to the [bar] at the bottom while it stands there ([barStands]). */
@Composable
private fun NavigationBarLayout(barStands: Boolean, content: @Composable () -> Unit, bar: @Composable () -> Unit) {
    Layout(contents = listOf(content, bar), modifier = Modifier.fillMaxSize()) { (contents, bars), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val barPlaceables = bars.map { it.measure(Constraints(maxWidth = width, maxHeight = height)) }
        val barHeight = barPlaceables.maxOfOrNull { it.height } ?: 0
        val room = if (barStands) (height - barHeight).coerceAtLeast(0) else height
        val contentPlaceables = contents.map { it.measure(Constraints.fixed(width, room)) }
        layout(width, height) {
            contentPlaceables.forEach { it.place(0, 0) }
            barPlaceables.forEach { it.place(0, height - it.height) }
        }
    }
}

/** Below this height (a landscape phone) the row of places is lower. */
private val ShortWindowHeight = 480.dp
private val PlacesHeight = 64.dp
private val PlacesHeightShort = 52.dp

@Composable
private fun ShellPreview(mode: YomuThemeMode) {
    YomuDesignTheme(themeMode = mode) {
        Box(
            Modifier
                .fillMaxSize()
                .background(YomuTheme.stack.desk),
        ) {
            YomuTopLevelNavigation(selected = YomuTopLevelDestination.Library, onSelected = {}, onOpenSettings = {}) { modifier ->
                Box(modifier.background(YomuTheme.stack.desk))
            }
        }
    }
}

@Preview(name = "Places", widthDp = 1280, heightDp = 800)
@Composable
private fun PlacesPreview() = ShellPreview(YomuThemeMode.Light)

@Preview(name = "Places, landscape phone, dark", widthDp = 844, heightDp = 390)
@Composable
private fun ShortPlacesPreview() = ShellPreview(YomuThemeMode.Dark)

@Preview(name = "Bar", widthDp = 390, heightDp = 300)
@Composable
private fun BarPreview() = ShellPreview(YomuThemeMode.Light)
