package com.itexpert120.yomu.feature.dictionaries

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuDialog
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.data.dictionary.DictionaryEdition
import com.itexpert120.yomu.data.dictionary.OfflineDictionaries
import com.itexpert120.yomu.data.dictionary.OfflineDictionary
import com.itexpert120.yomu.data.dictionary.OfflineDictionaryState
import com.itexpert120.yomu.feature.settings.SettingsCaptionStyle
import com.itexpert120.yomu.feature.settings.SettingsCard
import com.itexpert120.yomu.feature.settings.SettingsParagraph
import com.itexpert120.yomu.feature.settings.SettingsRow
import com.itexpert120.yomu.feature.settings.SettingsSubpage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import javax.inject.Inject

/** The dictionaries on this device. A download belongs to the app, not to this page: it goes on after it. */
@HiltViewModel
class DictionariesViewModel @Inject constructor(private val offline: OfflineDictionaries) : ViewModel() {
    val dictionaries: StateFlow<List<OfflineDictionary>> = offline.dictionaries

    fun onDownload(language: String) = offline.download(language)

    fun onCancel(language: String) = offline.cancel(language)

    fun onRemove(language: String) = offline.remove(language)
}

@Composable
fun DictionariesRoute(onBack: (() -> Unit)?) {
    val viewModel: DictionariesViewModel = hiltViewModel()
    val dictionaries by viewModel.dictionaries.collectAsStateWithLifecycle()
    DictionariesScreen(
        dictionaries = dictionaries,
        onBack = onBack,
        onDownload = viewModel::onDownload,
        onCancel = viewModel::onCancel,
        onRemove = viewModel::onRemove,
    )
}

/** The value of the Settings row: which dictionaries work without a connection. */
internal fun List<OfflineDictionary>.downloadedSummary(): String {
    val downloaded = filter { it.state == OfflineDictionaryState.Downloaded }
    return when (downloaded.size) {
        0 -> "Online"
        1 -> downloaded.single().edition.name
        else -> "${downloaded.size} downloaded"
    }
}

/** The dictionaries that can be kept on the device, each with its size. A tap downloads, stops or removes one. */
@Composable
internal fun DictionariesScreen(
    dictionaries: List<OfflineDictionary>,
    onBack: (() -> Unit)?,
    onDownload: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    SettingsSubpage(title = "Dictionaries", onBack = onBack) {
        SettingsParagraph(
            text = "Download a language to look words up without a connection. Definitions are in English.",
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        SettingsCard {
            dictionaries.forEach { dictionary ->
                val language = dictionary.edition.language
                DictionaryRow(
                    dictionary = dictionary,
                    onClick = {
                        when (dictionary.state) {
                            is OfflineDictionaryState.Downloading -> onCancel(language)
                            OfflineDictionaryState.Downloaded -> removing = language
                            OfflineDictionaryState.Available, is OfflineDictionaryState.Failed -> onDownload(language)
                        }
                    },
                )
            }
        }
        Text(
            text = "From Wiktionary, under CC BY-SA 4.0. A word that isn’t in a downloaded dictionary is looked up online.",
            style = SettingsCaptionStyle,
            color = YomuTheme.stack.muted,
        )
    }
    dictionaries.find { it.edition.language == removing }?.let { dictionary ->
        YomuDialog(
            title = "Remove ${dictionary.edition.name}?",
            text = "This frees ${megabytes(dictionary.edition.bytes)} MB. ${dictionary.edition.name} words are looked up online again.",
            confirmLabel = "Remove",
            destructive = true,
            onConfirm = {
                onRemove(dictionary.edition.language)
                removing = null
            },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun DictionaryRow(dictionary: OfflineDictionary, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    val state = dictionary.state
    val size = megabytes(dictionary.edition.bytes)
    SettingsRow(
        title = dictionary.edition.name,
        subtitle = when (state) {
            OfflineDictionaryState.Available -> "$size MB"

            is OfflineDictionaryState.Downloading -> "${megabytes(state.bytes)} of $size MB"

            OfflineDictionaryState.Downloaded -> "$size MB, on this device"

            is OfflineDictionaryState.Failed -> when (state.reason) {
                OfflineDictionaryState.Reason.Connection -> "The download stopped. Tap to go on."
                OfflineDictionaryState.Reason.Space -> "Not enough space for $size MB"
            }
        },
        onClick = onClick,
        modifier = Modifier.semantics(mergeDescendants = true) {
            stateDescription = when (state) {
                is OfflineDictionaryState.Downloading -> "Downloading. Tap to stop"
                OfflineDictionaryState.Downloaded -> "Downloaded. Tap to remove"
                OfflineDictionaryState.Available, is OfflineDictionaryState.Failed -> "Tap to download"
            }
        },
    ) {
        Box(Modifier.size(28.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            when (state) {
                is OfflineDictionaryState.Downloading -> {
                    CircularProgressIndicator(
                        progress = { (state.bytes.toFloat() / dictionary.edition.bytes).coerceIn(0f, 1f) },
                        modifier = Modifier.size(28.dp),
                        color = stack.ink,
                        trackColor = stack.track,
                        strokeWidth = 2.dp,
                        gapSize = 0.dp,
                    )
                    Icon(StackIcons.Close, contentDescription = null, tint = stack.ink, modifier = Modifier.size(16.dp))
                }

                OfflineDictionaryState.Downloaded -> Icon(StackIcons.Check, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp))

                else -> Icon(StackIcons.Download, contentDescription = null, tint = stack.muted, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** "4.2", or "41" from ten up. */
internal fun megabytes(bytes: Long): String {
    val size = bytes / 1_000_000.0
    return if (size < 9.95) String.format(Locale.ENGLISH, "%.1f", size) else String.format(Locale.ENGLISH, "%.0f", size)
}

@Composable
private fun DictionariesPreview(mode: YomuThemeMode) {
    fun edition(language: String, bytes: Long) = DictionaryEdition(language, bytes, "")
    YomuDesignTheme(themeMode = mode) {
        DictionariesScreen(
            dictionaries = listOf(
                OfflineDictionary(edition("en", 41_300_000), OfflineDictionaryState.Downloaded),
                OfflineDictionary(edition("fr", 9_800_000), OfflineDictionaryState.Downloading(6_100_000)),
                OfflineDictionary(edition("de", 14_200_000), OfflineDictionaryState.Failed(OfflineDictionaryState.Reason.Connection)),
                OfflineDictionary(edition("es", 12_900_000), OfflineDictionaryState.Failed(OfflineDictionaryState.Reason.Space)),
                OfflineDictionary(edition("la", 15_600_000), OfflineDictionaryState.Available),
            ),
            onBack = {},
            onDownload = {},
            onCancel = {},
            onRemove = {},
        )
    }
}

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun DictionariesLightPreview() = DictionariesPreview(YomuThemeMode.Light)

@Preview(widthDp = 360, heightDp = 780, fontScale = 1.3f)
@Composable
private fun DictionariesDarkLargeTextPreview() = DictionariesPreview(YomuThemeMode.Dark)
