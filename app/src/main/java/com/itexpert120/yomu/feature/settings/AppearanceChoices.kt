package com.itexpert120.yomu.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackColors
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.bleedHorizontally
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.rememberHeadingFace
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.HeadingFont
import com.itexpert120.yomu.core.model.ThemePreference

/** Light, Dark, Auto: the order the choices read in. */
private val ThemeOrder = listOf(ThemePreference.Light, ThemePreference.Dark, ThemePreference.System)

private val ThemePreference.choice: String
    get() = when (this) {
        ThemePreference.System -> "Auto"
        ThemePreference.Light -> "Light"
        ThemePreference.Dark -> "Dark"
    }

/** Light, Dark and Auto: a sun, a moon, or both, each on that theme's own page. */
@Composable
internal fun ThemeChoices(selected: ThemePreference, pureBlack: Boolean, onSelect: (ThemePreference) -> Unit, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    val dark = if (pureBlack) StackColors.Black else StackColors.Dark
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemeOrder.forEach { theme ->
            val chosen = theme == selected
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier
                    .weight(1f)
                    .yomuPressable(onClick = { onSelect(theme) }, role = Role.RadioButton, shape = shape)
                    .semantics { this.selected = chosen },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .choiceRing(chosen, shape)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(15.dp)),
                ) {
                    if (theme != ThemePreference.Dark) ThemeSymbol(StackIcons.LightMode, StackColors.Light)
                    if (theme != ThemePreference.Light) ThemeSymbol(StackIcons.DarkMode, dark)
                }
                Text(
                    text = theme.choice,
                    style = if (chosen) StackType.Label else StackType.Value,
                    color = if (chosen) stack.ink else stack.muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun RowScope.ThemeSymbol(icon: ImageVector, colors: StackColors) {
    val page by animateColorAsState(colors.desk, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "page")
    Box(Modifier.weight(1f).fillMaxHeight().background(page), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = colors.ink, modifier = Modifier.size(26.dp))
    }
}

/** The outline of something to choose: fine at rest, a ring in the app's colour once chosen. */
@Composable
internal fun Modifier.choiceRing(chosen: Boolean, shape: RoundedCornerShape): Modifier {
    val stack = YomuTheme.stack
    val width by animateDpAsState(if (chosen) 2.5.dp else 1.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "ring")
    val color by animateColorAsState(if (chosen) stack.accentInk else stack.track, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "ringColor")
    return border(width.coerceAtLeast(0.dp), color, shape)
}

/** The face of the app's titles: each name set in the face it names. */
@Composable
internal fun HeadingFonts(selected: HeadingFont, onSelect: (HeadingFont) -> Unit, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    Column(modifier.fillMaxWidth()) {
        Text("Title font", style = StackType.Row, color = stack.ink)
        Text("For the names of pages and books", style = StackType.Value, color = stack.muted)
        Row(
            Modifier
                .padding(top = 12.dp)
                .bleedHorizontally(24.dp)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HeadingFont.entries.forEach { font ->
                val face = rememberHeadingFace(font)
                val chosen = font == selected
                val shape = RoundedCornerShape(percent = 50)
                Box(
                    Modifier
                        .height(48.dp)
                        .yomuPressable(onClick = { onSelect(font) }, role = Role.RadioButton, shape = shape)
                        .semantics { this.selected = chosen }
                        .choiceRing(chosen, shape)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val style = StackType.PageBar
                    Text(font.displayName, style = style.copy(fontFamily = face.family, fontSize = style.fontSize / StackType.headingFace.scale * face.scale), color = stack.ink)
                }
            }
        }
    }
}
