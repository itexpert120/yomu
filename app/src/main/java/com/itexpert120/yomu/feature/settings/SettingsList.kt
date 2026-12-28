@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.StackHeaderFadeDistance
import com.itexpert120.yomu.core.designsystem.StackHeaderSnap
import com.itexpert120.yomu.core.designsystem.StackTitleRow
import com.itexpert120.yomu.core.designsystem.StackTopHeader
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuReadableMaxWidth
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuTogglePill
import com.itexpert120.yomu.core.designsystem.bleedHorizontally
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.rememberStackHeaderFling
import com.itexpert120.yomu.core.designsystem.yomuPressable

/*
 * The settings list, shared by Settings, Sync, About and Diagnostics: short groups of rows on cards,
 * with no icons, and what each is set to at the end of its row.
 */

/** The value / supporting-line style of a settings row. */
internal val SettingsCaptionStyle: TextStyle = StackType.Caption.copy(fontSize = 12.5.sp, lineHeight = 17.sp)

/** Title of a pushed settings page and of its sheets (17/600). */
internal val SettingsPageTitleStyle: TextStyle get() = StackType.PageBar

/** Rows that belong together, on one card with a hairline between them. */
@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val rule = YomuTheme.stack.rule
    val rows = remember { RuledRows() }
    Column(
        modifier = modifier
            .padding(bottom = 16.dp)
            .fillMaxWidth()
            .background(YomuTheme.stack.sheet, YomuShapeTokens.hero)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .drawBehind {
                rows.tops.drop(1).forEach { y ->
                    drawRect(rule, topLeft = Offset(0f, y.toFloat()), size = Size(size.width, 1.dp.toPx()))
                }
            },
        verticalArrangement = rows,
        content = content,
    )
}

/** Stacks rows as usual and remembers where each begins, so the card can rule between them. */
private class RuledRows : Arrangement.Vertical {
    var tops by mutableStateOf(emptyList<Int>())
        private set

    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var y = 0
        sizes.forEachIndexed { index, height ->
            outPositions[index] = y
            y += height
        }
        tops = outPositions.toList()
    }
}

/** A group's name above its rows: 13/600 muted, sentence case. */
@Composable
internal fun SettingsSectionLabel(text: String, modifier: Modifier = Modifier, top: Dp = 20.dp) {
    Text(
        text = text,
        style = StackType.Label,
        color = YomuTheme.stack.muted,
        modifier = modifier
            .padding(top = top, bottom = 8.dp)
            .semantics { heading() },
    )
}

/**
 * One row of a [SettingsCard]. [onClick] makes the whole row a button; [value] says how it stands
 * now, [trailing] holds a control.
 */
@Composable
internal fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    // The page this row opens is the one showing beside the list.
    selected: Boolean = false,
    role: Role = Role.Button,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .bleedHorizontally(SettingsRowBleed)
            .settingsSelection(selected)
            .then(if (onClick != null) Modifier.yomuPressable(onClick = onClick, enabled = enabled, role = role, pressOutset = 0.dp, pressedScale = 1f, shape = SettingsRowShape) else Modifier)
            .padding(horizontal = SettingsRowBleed),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val dim = if (enabled) Modifier else Modifier.alpha(DisabledAlpha)
        if (icon != null) Icon(icon, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp).then(dim))
        Column(modifier = Modifier.weight(1f).then(dim).padding(vertical = 8.dp)) {
            Text(text = title, style = StackType.Row, color = if (destructive) stack.danger else stack.ink)
            if (subtitle != null) {
                Text(text = subtitle, style = StackType.Value, color = stack.muted)
            }
        }
        if (value != null) {
            Text(text = value, style = StackType.Body, color = stack.muted, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = dim.widthIn(max = 180.dp))
        }
        trailing?.invoke(this)
        if (onClick != null && trailing == null && !destructive) {
            Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.faint, modifier = Modifier.size(20.dp).then(dim))
        }
    }
}

/** Marks the row whose page is showing: a filled strip reaching toward the card's edges, as a press does. */
@Composable
internal fun Modifier.settingsSelection(selected: Boolean): Modifier {
    if (!selected) return this
    val fill = YomuTheme.stack.track
    return semantics { this.selected = true }.drawBehind {
        drawRoundRect(fill, alpha = 0.4f, cornerRadius = CornerRadius(20.dp.toPx()))
    }
}

/** How far a row's surface (pressed or selected) reaches past its words, to 4dp from the card's sides. */
internal val SettingsRowBleed = 12.dp

/** 4dp inside the card's own corners, all the way round. */
internal val SettingsRowShape = RoundedCornerShape(20.dp)

/** A row whose whole surface flips a switch. */
@Composable
internal fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    SettingsRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        enabled = enabled,
        role = Role.Switch,
        onClick = { onCheckedChange(!checked) },
    ) {
        YomuTogglePill(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** A short explanatory paragraph on a settings page (14.5 body colour). */
@Composable
internal fun SettingsParagraph(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = StackType.BodySmall,
        color = YomuTheme.stack.body,
        modifier = modifier,
    )
}

/** A raised, rounded inset carrying an icon and a short message (status or summary). */
@Composable
internal fun SettingsInset(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(stack.raised, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = stack.muted, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), content = content)
    }
}

/**
 * A page pushed from Settings or About: a back button and 17/600 title on [background], then
 * [content] in a scrolling column with the 24dp gutter, capped to a readable width.
 */
@Composable
internal fun SettingsSubpage(
    title: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    background: Color = YomuTheme.stack.desk,
    // Beside the settings list the page has a wider margin of its own.
    contentPadding: Dp = if (onBack == null) 32.dp else 24.dp,
    scrollable: Boolean = true,
    maxWidth: Dp = YomuReadableMaxWidth,
    // Off for content that scrolls itself down behind the gesture bar.
    bottomPadding: Boolean = true,
    // Sets the title large at the top of the page; it shrinks as the page scrolls.
    largeTitle: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    if (largeTitle && title != null && onBack != null) {
        val fade = with(LocalDensity.current) { StackHeaderFadeDistance.toPx() }
        StackHeaderSnap(scroll)
        Box(modifier.fillMaxSize().background(background).clearOfCutout()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll, flingBehavior = rememberStackHeaderFling(scroll))
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StackTitleRow(title, pinned = true)
                Column(
                    Modifier
                        .widthIn(max = maxWidth + contentPadding * 2)
                        .fillMaxWidth()
                        .padding(horizontal = contentPadding)
                        .padding(top = 12.dp)
                        .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Bottom))
                        .padding(bottom = 24.dp),
                    content = content,
                )
            }
            StackTopHeader(
                title = title,
                progress = remember(scroll, fade) { { scroll.value / fade } },
                background = background,
                navigation = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(StackIcons.ArrowBack, contentDescription = "Back", tint = YomuTheme.stack.ink)
                    }
                },
            )
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .clearOfCutout()
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
    ) {
        if (onBack == null && title != null) {
            SettingsPaneTitle(title, Modifier.padding(horizontal = 32.dp))
        } else if (onBack != null) {
            SettingsTopRow(title = title, onBack = onBack)
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .then(if (scrollable) Modifier.verticalScroll(scroll) else Modifier),
            contentAlignment = if (onBack == null) Alignment.TopStart else Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = maxWidth + contentPadding * 2)
                    .fillMaxWidth()
                    .padding(horizontal = contentPadding)
                    .then(
                        if (bottomPadding) {
                            Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Bottom)).padding(bottom = 24.dp)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                content()
            }
        }
    }
}

/** Beside a landscape phone's camera; nothing inside a page that has made room already. */
@Composable
internal fun Modifier.clearOfCutout(): Modifier = windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))

/** Back button + page title, as on every pushed settings page. */
@Composable
internal fun SettingsTopRow(title: String?, onBack: (() -> Unit)?, modifier: Modifier = Modifier, titleModifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(StackIcons.ArrowBack, contentDescription = "Back", tint = YomuTheme.stack.ink)
            }
        }
        if (title != null) {
            Text(
                text = title,
                style = SettingsPageTitleStyle,
                color = YomuTheme.stack.ink,
                modifier = titleModifier
                    .padding(start = if (onBack != null) 4.dp else 12.dp)
                    .semantics { heading() },
            )
        }
    }
}

/** The name of a page shown beside the settings list, where there is nothing to go back to. */
@Composable
internal fun SettingsPaneTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = StackType.Title,
        color = YomuTheme.stack.ink,
        modifier = modifier.padding(top = 28.dp, bottom = 8.dp).semantics { heading() },
    )
}

private const val DisabledAlpha = 0.45f
