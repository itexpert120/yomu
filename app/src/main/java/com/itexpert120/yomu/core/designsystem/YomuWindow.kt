package com.itexpert120.yomu.core.designsystem

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Width-driven layout buckets matching the Material 3 breakpoints (formerly window size classes),
 * driven by a measured width via `BoxWithConstraints`:
 *  - [Compact]  (< 600dp)      phone portrait → one pane, navigation bar, 16dp margins.
 *  - [Medium]   (600–839dp)    tablet/foldable portrait → one pane (two only for light content),
 *                              navigation rail, 24dp margins.
 *  - [Expanded] (840–1199dp)   tablet landscape → two panes, fixed pane 360dp.
 *  - [Large]    (1200dp+)      large tablet/desktop → two panes, fixed pane 412dp.
 */
enum class YomuWidthClass {
    Compact,
    Medium,
    Expanded,
    Large,
    ;

    val isExpanded: Boolean get() = this == Expanded || this == Large

    /** Wide enough for a navigation rail and roomier layouts (M3 medium and up). */
    val isWide: Boolean get() = this != Compact

    /** Leading/trailing window margin for this breakpoint. */
    val margin: Dp get() = if (this == Compact) 16.dp else YomuPaneSpacer

    companion object {
        const val MEDIUM_MIN_DP = 600
        const val EXPANDED_MIN_DP = 840
        const val LARGE_MIN_DP = 1200

        fun fromWidth(width: Dp): YomuWidthClass = when {
            width >= LARGE_MIN_DP.dp -> Large
            width >= EXPANDED_MIN_DP.dp -> Expanded
            width >= MEDIUM_MIN_DP.dp -> Medium
            else -> Compact
        }
    }
}

/**
 * Comfortable maximum width for wide, visual surfaces (grids) so they don't stretch edge-to-edge on
 * desktops. Content is centred within this bound.
 */
val YomuContentMaxWidth: Dp = 1040.dp

/**
 * Maximum width for reading-oriented single panes (forms, prose, settings). Keeps body text near
 * Material's 40–60 characters per line instead of spanning a landscape tablet.
 */
val YomuReadableMaxWidth: Dp = 720.dp

/** Space between two panes (Material 3: 24dp from medium up). */
val YomuPaneSpacer: Dp = 24.dp
