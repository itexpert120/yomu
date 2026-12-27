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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuReadableMaxWidth
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuTogglePill
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable

/*
 * The settings list, shared by Settings, Sync, About and Diagnostics: 17sp rows under a serif heading,
 * what each is set to written under its name. A row that opens a place of its own leads with its icon,
 * so a long list can be scanned; rows that only flip something don't.
 */

/** The value / supporting-line style of a settings row. */
internal val SettingsCaptionStyle: TextStyle = StackType.Caption.copy(fontSize = 12.5.sp, lineHeight = 17.sp)

/** Title of a pushed settings page and of its sheets (17/600). */
internal val SettingsPageTitleStyle: TextStyle get() = StackType.PageBar

/** Rows that belong together, straight on the page under their name. */
@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .padding(bottom = 28.dp)
            .fillMaxWidth(),
    ) {
        if (title != null) {
            Text(
                text = title,
                style = StackType.Section,
                color = YomuTheme.stack.ink,
                modifier = Modifier.padding(bottom = 6.dp).semantics { heading() },
            )
        }
        content()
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
    role: Role = Role.Button,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .then(if (onClick != null) Modifier.yomuPressable(onClick = onClick, enabled = enabled, role = role, pressOutset = 12.dp, pressedScale = 1f, shape = RoundedCornerShape(12.dp)) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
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
            Text(text = value, style = StackType.Body, color = stack.muted, textAlign = TextAlign.End, modifier = dim)
        }
        trailing?.invoke(this)
        if (onClick != null && trailing == null && !destructive) {
            Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.faint, modifier = Modifier.size(20.dp).then(dim))
        }
    }
}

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
    contentPadding: Dp = 24.dp,
    scrollable: Boolean = true,
    maxWidth: Dp = YomuReadableMaxWidth,
    // Off for content that scrolls itself down behind the gesture bar.
    bottomPadding: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
    ) {
        if (onBack != null || title != null) {
            SettingsTopRow(title = title, onBack = onBack)
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            contentAlignment = Alignment.TopCenter,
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
                content = content,
            )
        }
    }
}

/** Back button + page title, as on every pushed settings page. */
@Composable
internal fun SettingsTopRow(title: String?, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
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
                modifier = Modifier
                    .padding(start = if (onBack != null) 4.dp else 12.dp)
                    .semantics { heading() },
            )
        }
    }
}

private const val DisabledAlpha = 0.45f
