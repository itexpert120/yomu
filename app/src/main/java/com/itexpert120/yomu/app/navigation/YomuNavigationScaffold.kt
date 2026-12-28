package com.itexpert120.yomu.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.LocalFloatingTabsClearance
import com.itexpert120.yomu.core.designsystem.LocalStackPlacesHeight
import com.itexpert120.yomu.core.designsystem.LocalYomuWidthMove
import com.itexpert120.yomu.core.designsystem.StackPlaces
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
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
 * Called by the start screen once its first frame shows real content (not a loading placeholder),
 * so the platform splash can hand over straight to it. A no-op outside the app shell.
 */
val LocalYomuContentReady = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * The top-level navigation: on a phone a capsule of three icons and a search button floating over the
 * page ([FloatingTabs]), and from medium widths three words along the top ([StackPlaces]), with the
 * gear at the end. Either stays put while the content scrolls or changes; picking books in the
 * library replaces it ([barVisible]).
 */
@Composable
internal fun YomuTopLevelNavigation(
    selected: YomuTopLevelDestination,
    onSelected: (YomuTopLevelDestination) -> Unit,
    onOpenSettings: () -> Unit,
    onSearch: () -> Unit,
    motion: TabMotion,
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
            val inset = LocalYomuBottomChromeInset.current
            val gestureArea = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
            // Clear of three buttons; the gesture handle is well below it anyway.
            val under = maxOf(TabsBottom, if (gestureArea > ButtonsFrom) gestureArea + 8.dp else 0.dp)
            val clearance = under + FloatingTabsHeight
            SideEffect { inset.height = if (barVisible) clearance else 0.dp }
            DisposableEffect(inset) { onDispose { inset.height = 0.dp } }
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalFloatingTabsClearance provides clearance) { content(Modifier.fillMaxSize()) }
                val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedVisibility(
                    visible = barVisible,
                    enter = fadeIn(fade),
                    exit = fadeOut(fade),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    // Room around it, or the fade's layer would clip the shadow and the tab's name.
                    FloatingTabs(
                        selected = selected,
                        motion = motion,
                        onSelected = onSelected,
                        onSearch = onSearch,
                        modifier = Modifier.padding(top = 64.dp, bottom = under),
                    )
                }
            }
        }
    }
}

private val TabsBottom = 26.dp

/** A gesture area taller than this holds three buttons. */
private val ButtonsFrom = 40.dp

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
            YomuTopLevelNavigation(selected = YomuTopLevelDestination.Library, onSelected = {}, onOpenSettings = {}, onSearch = {}, motion = remember { TabMotion(1) }) { modifier ->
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

@Preview(name = "Bar", widthDp = 360, heightDp = 300)
@Composable
private fun BarPreview() = ShellPreview(YomuThemeMode.Light)
