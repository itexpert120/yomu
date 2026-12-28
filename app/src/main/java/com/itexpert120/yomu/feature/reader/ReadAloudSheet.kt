package com.itexpert120.yomu.feature.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.LocalYomuSheetBottomInset
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBottomSheet
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuButtonSize
import com.itexpert120.yomu.core.designsystem.YomuConnectedChoiceGroup
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuProgressBar
import com.itexpert120.yomu.core.designsystem.YomuSectionLabel
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuSheetDisc
import com.itexpert120.yomu.core.designsystem.YomuSheetHeader
import com.itexpert120.yomu.core.designsystem.YomuSlider
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.designsystem.yomuScrollEdgeRule
import com.itexpert120.yomu.core.designsystem.yomuSheetHeight
import com.itexpert120.yomu.data.readaloud.ReadAloudSettings
import com.itexpert120.yomu.data.readaloud.natural.NATURAL_VOICES_MEGABYTES
import com.itexpert120.yomu.data.readaloud.natural.NaturalVoicesState
import com.itexpert120.yomu.data.readaloud.natural.PhononVoice
import com.itexpert120.yomu.data.readaloud.natural.PhononVoices
import kotlin.math.roundToInt

internal enum class ReadAloudPage(val title: String) { Main("Read aloud"), Voices("Voices") }

/** How it reads: speed and expression, then the voices on a page of their own. What is chosen is heard at once. */
@Composable
internal fun ReadAloudSheet(visible: Boolean, state: ReadAloudUi, onCommand: (ReadAloudCommand) -> Unit) {
    YomuBottomSheet(
        visible = visible,
        onDismiss = { onCommand(ReadAloudCommand.CloseOptions) },
        scrollable = false,
        showScrollEdgeShadow = false,
        horizontalContentPadding = 0.dp,
        dim = false,
    ) { dismiss -> ReadAloudSheetContent(state, dismiss, onCommand) }
}

@Composable
internal fun ReadAloudSheetContent(state: ReadAloudUi, dismiss: () -> Unit, onCommand: (ReadAloudCommand) -> Unit, first: ReadAloudPage = ReadAloudPage.Main) {
    var page by rememberSaveable { mutableStateOf(first) }
    val back = { page = ReadAloudPage.Main }
    Column(Modifier.fillMaxWidth().yomuSheetHeight(fill = false)) {
        ReaderSheetPages(
            path = ReadAloudPage.entries.take(page.ordinal + 1),
            likely = ReadAloudPage.entries,
            onBack = back,
            modifier = Modifier.weight(1f, fill = false),
        ) { shown, scroll ->
            YomuSheetHeader(
                title = shown.title,
                onClose = dismiss,
                leading = if (shown == ReadAloudPage.Main) null else ({ YomuSheetDisc(StackIcons.ArrowBack, "Back", onClick = back) }),
                modifier = Modifier.padding(horizontal = YomuTheme.space.lg),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .yomuScrollEdgeRule(top = scroll.canScrollBackward, bottom = scroll.canScrollForward)
                    .verticalScroll(scroll)
                    .padding(horizontal = YomuTheme.space.lg)
                    .padding(top = YomuTheme.space.sm, bottom = YomuTheme.space.sm + LocalYomuSheetBottomInset.current),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when (shown) {
                    ReadAloudPage.Main -> MainPage(state, onCommand) { page = ReadAloudPage.Voices }
                    ReadAloudPage.Voices -> VoicesPage(state, onCommand)
                }
            }
        }
    }
}

/** The natural voice in use; null while one of the device's reads. */
private val ReadAloudUi.naturalVoice: PhononVoice?
    get() = PhononVoice.of(voice).takeIf { natural == NaturalVoicesState.Ready }

@Composable
private fun MainPage(state: ReadAloudUi, onCommand: (ReadAloudCommand) -> Unit, onOpenVoices: () -> Unit) {
    SpeedOption(state.rate, onCommand)
    if (state.naturalVoice != null) ExpressionOption(state.temperature, onCommand)
    ReaderActionRow(
        title = "Voice",
        value = state.naturalVoice?.name ?: state.voices.firstOrNull { it.name == state.voice }?.label ?: "Automatic",
        icon = StackIcons.KeyboardArrowRight,
        onClick = onOpenVoices,
    )
    state.natural?.takeIf { it != NaturalVoicesState.Ready }?.let { NaturalVoicesOffer(it, onCommand) }
}

@Composable
private fun SpeedOption(rate: Float, onCommand: (ReadAloudCommand) -> Unit) {
    var value by remember(rate) { mutableFloatStateOf(rate) }
    Column {
        OptionTitle("Speed", rateLabel(value))
        YomuSlider(
            value = value,
            onValueChange = { value = (it * 10).roundToInt() / 10f },
            onValueChangeFinished = { onCommand(ReadAloudCommand.SetRate(value)) },
            valueRange = ReadAloudSettings.MIN_RATE..ReadAloudSettings.MAX_RATE,
            modifier = Modifier.semantics {
                contentDescription = "Speed"
                stateDescription = rateLabel(value)
            },
        )
    }
}

/** How much a natural voice varies from one sentence to the next. */
@Composable
private fun ExpressionOption(temperature: Float, onCommand: (ReadAloudCommand) -> Unit) {
    var value by remember(temperature) { mutableFloatStateOf(temperature) }
    val words = when {
        value < 0.2f -> "Steady"
        value < 0.5f -> "Natural"
        else -> "Lively"
    }
    Column {
        OptionTitle("Expression", words)
        YomuSlider(
            value = value,
            onValueChange = { value = (it * 20).roundToInt() / 20f },
            onValueChangeFinished = { onCommand(ReadAloudCommand.SetTemperature(value)) },
            modifier = Modifier.semantics {
                contentDescription = "Expression"
                stateDescription = words
            },
        )
    }
}

/** The offer to download the natural voices, or how far that is. */
@Composable
private fun NaturalVoicesOffer(state: NaturalVoicesState, onCommand: (ReadAloudCommand) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionTitle("Natural voices", if (state is NaturalVoicesState.Downloading) "${(state.progress * 100).roundToInt()}%" else null)
        if (state is NaturalVoicesState.Downloading) {
            YomuProgressBar(progress = state.progress, modifier = Modifier.fillMaxWidth())
            YomuButton("Cancel", { onCommand(ReadAloudCommand.CancelNaturalVoices) }, emphasis = YomuButtonEmphasis.Secondary, size = YomuButtonSize.Small)
        } else {
            val failed = state == NaturalVoicesState.Failed
            Text(
                if (failed) "Not downloaded. Check your connection." else "${PhononVoices.size} voices closer to a person’s. They work offline.",
                color = YomuTheme.stack.muted,
                style = StackType.BodySmall,
            )
            YomuButton(
                if (failed) "Try again" else "Download, $NATURAL_VOICES_MEGABYTES MB",
                { onCommand(ReadAloudCommand.GetNaturalVoices) },
                emphasis = YomuButtonEmphasis.Secondary,
                size = YomuButtonSize.Small,
            )
        }
    }
}

private enum class VoiceKind(val label: String, val group: PhononVoice.Group?) {
    British("British", PhononVoice.Group.British),
    American("American", PhononVoice.Group.American),
    Characters("Characters", PhononVoice.Group.Character),
    Device("Device", null),
}

/** The voices, a kind at a time; tapping one reads on in it, so they are picked by ear. */
@Composable
private fun VoicesPage(state: ReadAloudUi, onCommand: (ReadAloudCommand) -> Unit) {
    val natural = state.natural == NaturalVoicesState.Ready
    // Opens at the voice in use.
    var picked by rememberSaveable(natural) { mutableStateOf(VoiceKind.entries.first { it.group == state.naturalVoice?.group }) }
    val kind = if (natural) picked else VoiceKind.Device
    val choose = { name: String? ->
        onCommand(ReadAloudCommand.SetVoice(name))
        if (!state.playing) onCommand(ReadAloudCommand.PlayPause)
    }
    if (natural) {
        YomuConnectedChoiceGroup(
            options = VoiceKind.entries,
            selected = kind,
            label = { it.label },
            onSelect = { picked = it },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (kind) {
            VoiceKind.Device -> {
                val tiles = state.voices.map { it.tile() }
                VoiceTiles(listOf(VoiceTile(null, "Automatic", null)) + tiles, tiles.firstOrNull { it.key == state.voice }?.key.takeIf { state.naturalVoice == null }, state.naturalVoice == null, choose)
            }

            VoiceKind.Characters -> VoiceTiles(PhononVoices.filter { it.group == kind.group }.map { VoiceTile(it.key, it.name, it.detail) }, state.voice, true, choose)

            // "Woman, young": who under a heading, the age on the tile.
            else -> PhononVoices.filter { it.group == kind.group }.groupBy { it.detail.substringBefore(", ") }.forEach { (who, voices) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    YomuSectionLabel(if (who == "Woman") "Women" else "Men")
                    VoiceTiles(voices.map { VoiceTile(it.key, it.name, it.detail.substringAfter(", ").replaceFirstChar(Char::uppercase)) }, state.voice, true, choose)
                }
            }
        }
    }
    if (natural && kind != VoiceKind.Device) {
        YomuButton(
            "Remove natural voices",
            { onCommand(ReadAloudCommand.RemoveNaturalVoices) },
            emphasis = YomuButtonEmphasis.Danger,
            size = YomuButtonSize.Small,
        )
    }
}

private data class VoiceTile(val key: String?, val name: String, val detail: String?)

/** "United States 3" is a voice 3 from the United States. */
private fun VoiceChoice.tile(): VoiceTile {
    val number = label.substringAfterLast(' ').toIntOrNull()
    val place = if (number == null) label else label.substringBeforeLast(' ')
    return VoiceTile(name, "Voice ${number ?: 1}", if (online) "$place, online" else place)
}

/** Voices two to a row, the one in use in ink; [any] is false when none of these is. */
@Composable
private fun VoiceTiles(voices: List<VoiceTile>, chosen: String?, any: Boolean, onChoose: (String?) -> Unit) {
    val stack = YomuTheme.stack
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        voices.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { voice ->
                    val on = any && voice.key == chosen
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 60.dp)
                            .clip(YomuShapeTokens.tile)
                            .background(if (on) stack.ink else stack.raised)
                            .yomuPressable(
                                onClick = { onChoose(voice.key) },
                                role = Role.RadioButton,
                                shape = YomuShapeTokens.tile,
                                pressColor = if (on) stack.onInk else stack.ink,
                            )
                            .semantics(mergeDescendants = true) { selected = on }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(voice.name, color = if (on) stack.onInk else stack.ink, style = StackType.Heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (voice.detail != null) {
                            Text(voice.detail, color = if (on) stack.onInk.copy(alpha = 0.72f) else stack.muted, style = StackType.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OptionTitle(text: String, value: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = YomuTheme.stack.ink, style = StackType.Heading, modifier = Modifier.weight(1f).semantics { heading() })
        if (value != null) Text(value, color = YomuTheme.stack.muted, style = StackType.Value)
    }
}

@Preview(widthDp = 360, heightDp = 480)
@Composable
private fun ReadAloudSheetPreview() = SheetPreview(ReadAloudPage.Main)

@Preview(widthDp = 344, heightDp = 1000, fontScale = 1.3f)
@Composable
private fun ReadAloudVoicesPreview() = SheetPreview(ReadAloudPage.Voices)

@Composable
private fun SheetPreview(page: ReadAloudPage) = YomuDesignTheme {
    val state = ReadAloudUi(active = true, playing = true, voice = PhononVoices.first { it.group == PhononVoice.Group.Character }.key, natural = NaturalVoicesState.Ready)
    Column(Modifier.background(YomuTheme.stack.elevated)) { ReadAloudSheetContent(state, dismiss = {}, onCommand = {}, first = page) }
}
