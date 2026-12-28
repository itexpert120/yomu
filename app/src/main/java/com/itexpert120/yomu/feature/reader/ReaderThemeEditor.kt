package com.itexpert120.yomu.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuColorPicker
import com.itexpert120.yomu.core.designsystem.YomuConnectedChoiceGroup
import com.itexpert120.yomu.core.designsystem.YomuTextField
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.model.CustomReaderTheme
import com.itexpert120.yomu.core.model.ReaderSettings

private enum class ThemeColor(val label: String) { Page("Page"), Text("Text") }

/**
 * The display menu's Theme page: one picker for the page's colour or the text's, which the page
 * behind (or the preview above) takes as it is changed, and a name to keep the pair under. The theme
 * in use can be deleted here, saved ([onDelete]'s id) or not; the saved ones are cards with the other themes.
 */
@Composable
internal fun ReaderThemeEditor(
    settings: ReaderSettings,
    customThemes: List<CustomReaderTheme>,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onSave: (name: String) -> Unit,
    onDelete: (id: String?) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf(ThemeColor.Page) }
    val focusManager = LocalFocusManager.current
    fun save() {
        if (name.isBlank()) return
        focusManager.clearFocus()
        onSave(name.trim())
        name = ""
    }
    fun delete(id: String?) {
        focusManager.clearFocus()
        // Its colours go too, or they would stay as the Custom card.
        onUpdateSettings(settings.withoutCustomColors())
        onDelete(id)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        YomuConnectedChoiceGroup(
            options = ThemeColor.entries,
            selected = target,
            label = { it.label },
            onSelect = { target = it },
            modifier = Modifier.fillMaxWidth(),
        )
        // A picker of its own for each: it keeps the hue a grey has lost.
        key(target) {
            YomuColorPicker(
                color = Color(if (target == ThemeColor.Page) settings.backgroundArgb else settings.textArgb),
                onColorChange = { color ->
                    // An ARGB Long; toArgb() yields an Int, masked to keep it unsigned.
                    val argb = color.toArgb().toLong() and 0xFFFFFFFFL
                    onUpdateSettings(if (target == ThemeColor.Page) settings.copy(customBackground = argb) else settings.copy(customText = argb))
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!settings.hasReadableColors) {
            Text("These two colours are close, so the text may be hard to read.", style = StackType.Supporting, color = YomuTheme.stack.muted)
        }
        val saved = customThemes.inUse(settings)
        if (saved != null) {
            ReaderActionRow("Delete “${saved.name}”") { delete(saved.id) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YomuTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Theme name",
                    showLabel = false,
                    placeholder = "Name this theme",
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                    onImeAction = ::save,
                    modifier = Modifier.weight(1f),
                )
                ReaderPillButton(text = "Save", onClick = ::save, enabled = name.isNotBlank(), height = 52.dp)
            }
            ReaderActionRow("Delete this theme") { delete(null) }
        }
    }
}
