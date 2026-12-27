package com.itexpert120.yomu.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.LocalYomuWidthMove
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.YomuNavigationBar
import com.itexpert120.yomu.core.designsystem.YomuNavigationBarItem
import com.itexpert120.yomu.core.designsystem.YomuNavigationRailItem
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable

internal enum class YomuTopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    Home("Home", StackIcons.Home, StackIcons.HomeFilled),
    Library("Library", StackIcons.LibraryBooks, StackIcons.LibraryBooksFilled),
    Statistics("Statistics", StackIcons.Monitoring, StackIcons.MonitoringFilled),

    /** In the rail and the sidebar; on a phone it is a page behind the gear on Home. */
    Settings("Settings", StackIcons.Settings, StackIcons.SettingsFilled),
}

/** A collection in the sidebar. */
internal data class SidebarCollection(val key: String, val label: String, val count: Int)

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

/** Below this height (a landscape phone) the rail narrows and centres its items. */
private val ShortRailHeight = 480.dp

/**
 * Whether the bottom navigation bar is showing under this content: the content then ends above the
 * bar (which pads itself for the gesture area), so it doesn't pad for the gesture area again.
 * False on wide screens (the rail) and while a contextual toolbar has replaced the bar.
 */
val LocalYomuNavigationBarShown = compositionLocalOf { false }

/**
 * Called by the start screen once its first frame shows real content (not a loading placeholder),
 * so the platform splash can hand over straight to it. A no-op outside the app shell.
 */
val LocalYomuContentReady = staticCompositionLocalOf<() -> Unit> { {} }

/** Whether the wide sidebar, which lists the collections, stands beside this content. */
val LocalYomuSidebarShown = compositionLocalOf { false }

/** From this window width the rail opens up into the sidebar. */
private val SidebarMinWidth = 1100.dp
private val SidebarWidth = 248.dp

/**
 * The top-level navigation: three words with icons along the bottom of a phone, a rail from medium
 * widths, and a sidebar with the [collections] under the destinations on a wide window. The bar
 * stays put while the content scrolls; picking books in the library replaces it ([barVisible]).
 */
@Composable
internal fun YomuTopLevelNavigation(
    selected: YomuTopLevelDestination,
    onSelected: (YomuTopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    barVisible: Boolean = true,
    collections: List<SidebarCollection> = emptyList(),
    selectedCollection: String? = null,
    onCollection: (String) -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // By the full width: a book panel opening beside the library never swaps the navigation.
        val fullWidth = maxWidth + with(LocalDensity.current) { LocalYomuWidthMove.current.fullExtra().toDp() }
        val wide = YomuWidthClass.fromWidth(fullWidth).isWide
        if (fullWidth >= SidebarMinWidth) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(selected, onSelected, collections, selectedCollection, onCollection)
                CompositionLocalProvider(LocalYomuSidebarShown provides true) {
                    content(Modifier.weight(1f).fillMaxHeight())
                }
            }
        } else if (wide) {
            // The boards' rail lies on the desk (no surface of its own): 80dp wide with its items from
            // 20dp under the status bar on tablets, centred on a landscape phone (the board narrows it
            // to 72dp, but "Statistics" doesn't fit an item that narrow).
            val short = maxHeight < ShortRailHeight
            Row(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(
                            WindowInsets.systemBarsIgnoringVisibility
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                        )
                        .width(80.dp)
                        .padding(top = if (short) 0.dp else 20.dp)
                        .selectableGroup(),
                    verticalArrangement = if (short) {
                        Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                    } else {
                        Arrangement.spacedBy(6.dp)
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    YomuTopLevelDestination.entries.forEach { destination ->
                        YomuNavigationRailItem(
                            selected = selected == destination,
                            onClick = { onSelected(destination) },
                            icon = destination.icon,
                            selectedIcon = destination.selectedIcon,
                            label = destination.label,
                        )
                    }
                }
                content(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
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
            Column(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    CompositionLocalProvider(LocalYomuNavigationBarShown provides showBar) {
                        content(Modifier.fillMaxSize())
                    }
                }
                // Contextual toolbars (e.g. library selection) replace the bar rather than stack on it.
                AnimatedVisibility(
                    visible = showBar,
                    enter = expandVertically(YomuMotion.scheme.defaultSpatialSpec(), expandFrom = Alignment.Top),
                    exit = shrinkVertically(YomuMotion.scheme.defaultSpatialSpec(), shrinkTowards = Alignment.Top),
                ) {
                    YomuNavigationBar(
                        modifier = Modifier.onSizeChanged { size ->
                            barHeight = with(density) { size.height.toDp() }
                        },
                    ) {
                        PhoneDestinations.forEach { destination ->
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

internal val PhoneDestinations = YomuTopLevelDestination.entries - YomuTopLevelDestination.Settings

@Composable
private fun Sidebar(
    selected: YomuTopLevelDestination,
    onSelected: (YomuTopLevelDestination) -> Unit,
    collections: List<SidebarCollection>,
    selectedCollection: String?,
    onCollection: (String) -> Unit,
) {
    val stack = YomuTheme.stack
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .background(stack.sheet)
            .windowInsetsPadding(
                WindowInsets.systemBarsIgnoringVisibility
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
            )
            .width(SidebarWidth)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .selectableGroup(),
    ) {
        YomuTopLevelDestination.entries.forEach { destination ->
            val here = destination == selected && (destination != YomuTopLevelDestination.Library || selectedCollection == null)
            SidebarItem(
                label = destination.label,
                selected = here,
                onClick = { onSelected(destination) },
                icon = if (here) destination.selectedIcon else destination.icon,
            )
        }
        if (collections.isNotEmpty()) {
            Text(
                text = "Collections",
                style = StackType.Label,
                color = stack.muted,
                modifier = Modifier.padding(start = 14.dp, top = 22.dp, bottom = 6.dp).semantics { heading() },
            )
            collections.forEach { collection ->
                SidebarItem(
                    label = collection.label,
                    selected = selected == YomuTopLevelDestination.Library && collection.key == selectedCollection,
                    onClick = { onCollection(collection.key) },
                    count = collection.count,
                )
            }
        }
    }
}

@Composable
private fun SidebarItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    count: Int? = null,
) {
    val stack = YomuTheme.stack
    val shape = RoundedCornerShape(12.dp)
    val color = if (selected) stack.accentInk else stack.muted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .yomuPressable(onClick = onClick, role = Role.Tab, shape = shape, pressOutset = 0.dp)
            .background(if (selected) stack.raised else Color.Transparent, shape)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = color)
        Text(
            text = label,
            style = StackType.Body.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) Text("$count", style = StackType.Value, color = stack.muted)
    }
}

@Composable
private fun ShellPreview(mode: YomuThemeMode) {
    YomuDesignTheme(themeMode = mode) {
        Box(
            Modifier
                .fillMaxSize()
                .background(YomuTheme.stack.desk),
        ) {
            YomuTopLevelNavigation(selected = YomuTopLevelDestination.Library, onSelected = {}) { modifier ->
                Box(modifier.background(YomuTheme.stack.desk))
            }
        }
    }
}

@Preview(name = "Rail", widthDp = 1280, heightDp = 800)
@Composable
private fun RailPreview() = ShellPreview(YomuThemeMode.Light)

@Preview(name = "Rail, landscape phone, dark", widthDp = 844, heightDp = 390)
@Composable
private fun ShortRailPreview() = ShellPreview(YomuThemeMode.Dark)

@Preview(name = "Bar", widthDp = 390, heightDp = 300)
@Composable
private fun BarPreview() = ShellPreview(YomuThemeMode.Light)
