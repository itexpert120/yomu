package com.itexpert120.yomu.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuMenu
import com.itexpert120.yomu.core.designsystem.YomuMenuItem
import com.itexpert120.yomu.core.designsystem.YomuSegmentedControl
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.rememberHeadingFace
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

/** Light, Dark or Auto, at the end of its row; under its name once the text is set large. */
@Composable
internal fun ThemeRow(selected: ThemePreference, onSelect: (ThemePreference) -> Unit) {
    val name = @Composable { Text("Theme", style = StackType.Row, color = YomuTheme.stack.ink) }
    val choices = @Composable { modifier: Modifier ->
        YomuSegmentedControl(
            options = ThemeOrder.map { it.choice },
            selectedIndex = ThemeOrder.indexOf(selected),
            onSelected = { onSelect(ThemeOrder[it]) },
            modifier = modifier,
        )
    }
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            name()
            choices(Modifier.padding(top = 8.dp).fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { name() }
            choices(Modifier.width(216.dp))
        }
    }
}

/** The face of the app's titles, by name in that face; opens the others, each set in its own. */
@Composable
internal fun TitleFontRow(selected: HeadingFont, onSelect: (HeadingFont) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsRow(title = "Title font", onClick = { open = true }) {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(selected.displayName, style = headingSample(selected), color = YomuTheme.stack.muted, modifier = Modifier.padding(end = 12.dp))
                Icon(StackIcons.KeyboardArrowDown, contentDescription = null, tint = YomuTheme.stack.faint, modifier = Modifier.size(20.dp))
            }
            YomuMenu(expanded = open, onDismiss = { open = false }) {
                HeadingFont.entries.forEach { font ->
                    YomuMenuItem(
                        text = font.displayName,
                        textStyle = headingSample(font),
                        selected = font == selected,
                        onClick = {
                            open = false
                            onSelect(font)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun headingSample(font: HeadingFont): TextStyle {
    val face = rememberHeadingFace(font)
    val style = StackType.PageBar
    return style.copy(fontFamily = face.family, fontSize = style.fontSize / StackType.headingFace.scale * face.scale)
}
