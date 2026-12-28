package com.itexpert120.yomu.feature.reader

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.itexpert120.yomu.R
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBookCoverAspectRatio
import com.itexpert120.yomu.core.designsystem.YomuBottomSheet
import com.itexpert120.yomu.core.designsystem.YomuConnectedChoiceGroup
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuSheetHeader
import com.itexpert120.yomu.core.designsystem.YomuSlider
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuChromeEnter
import com.itexpert120.yomu.core.designsystem.yomuChromeExit
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.data.readaloud.ReadAloudError
import com.itexpert120.yomu.data.readaloud.ReadAloudSettings
import com.itexpert120.yomu.data.readaloud.canInstallVoiceData
import com.itexpert120.yomu.data.readaloud.messageRes
import com.itexpert120.yomu.data.readaloud.readAloudInstallVoiceDataIntent
import com.itexpert120.yomu.data.readaloud.readAloudTtsSettingsIntent
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/** How far notices move up to stand over the controls. */
internal val ReadAloudControlsLift = 64.dp

/** The cover, which opens the player, a sentence back, play, a sentence on, stop: one capsule over the progress bar. */
@Composable
internal fun BoxScope.ReadAloudControls(visible: Boolean, state: ReadAloudUi, coverPath: String?, margins: ReaderMargins, onCommand: (ReadAloudCommand) -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = yomuChromeEnter(),
        exit = yomuChromeExit(),
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = margins.numberBottom - 16.dp + ProgressBarLift),
    ) {
        ReadAloudCapsule(state, coverPath, onCommand)
    }
}

@Composable
internal fun ReadAloudCapsule(state: ReadAloudUi, coverPath: String?, onCommand: (ReadAloudCommand) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.readerFloatingCard(CircleShape).pointerInput(Unit) { detectTapGestures { } }.padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CapsuleButton("Open player", { onCommand(ReadAloudCommand.OpenPlayer) }) {
            if (coverPath != null) {
                AsyncImage(
                    model = File(coverPath),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.height(38.dp).aspectRatio(YomuBookCoverAspectRatio).clip(YomuShapeTokens.cover),
                )
            } else {
                Icon(StackIcons.KeyboardArrowUp, contentDescription = null, tint = YomuTheme.stack.ink, modifier = Modifier.size(26.dp))
            }
        }
        CapsuleButton("Previous sentence", { onCommand(ReadAloudCommand.Previous) }, StackIcons.FastRewindFilled)
        CapsuleButton(
            if (state.playing) "Pause" else "Play",
            { onCommand(ReadAloudCommand.PlayPause) },
            if (state.playing) StackIcons.PauseFilled else StackIcons.PlayArrowFilled,
            iconSize = 32.dp,
        )
        CapsuleButton("Next sentence", { onCommand(ReadAloudCommand.Next) }, StackIcons.FastForwardFilled)
        CapsuleButton("Stop reading aloud", { onCommand(ReadAloudCommand.Stop) }, StackIcons.Close, iconSize = 21.dp)
    }
}

@Composable
private fun CapsuleButton(description: String, onClick: () -> Unit, icon: ImageVector, iconSize: Dp = 26.dp) = CapsuleButton(description, onClick) {
    Icon(icon, contentDescription = null, tint = YomuTheme.stack.ink, modifier = Modifier.size(iconSize))
}

@Composable
private fun CapsuleButton(description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 48.dp)
            .clip(CircleShape)
            .yomuPressable(onClick = onClick, shape = CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** "1×", "1.2×". */
internal fun rateLabel(rate: Float): String {
    val tenths = (rate * 10).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}×" else String.format(Locale.getDefault(), "%.1f×", tenths / 10f)
}

/** Speed, the sleep timer and the voice; what is chosen is heard at once. */
@Composable
internal fun ReadAloudSheet(visible: Boolean, state: ReadAloudUi, onCommand: (ReadAloudCommand) -> Unit) {
    YomuBottomSheet(visible = visible, onDismiss = { onCommand(ReadAloudCommand.CloseOptions) }, dim = false) { dismiss ->
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            YomuSheetHeader(title = "Read aloud", onClose = dismiss)
            ReadAloudOptions(state, onCommand)
        }
    }
}

@Composable
internal fun ReadAloudOptions(state: ReadAloudUi, onCommand: (ReadAloudCommand) -> Unit) {
    var rate by remember(state.rate) { mutableFloatStateOf(state.rate) }
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column {
            OptionTitle("Speed") { Text(rateLabel(rate), color = YomuTheme.stack.muted, style = StackType.Value) }
            YomuSlider(
                value = rate,
                onValueChange = { rate = (it * 10).roundToInt() / 10f },
                onValueChangeFinished = { onCommand(ReadAloudCommand.SetRate(rate)) },
                valueRange = ReadAloudSettings.MIN_RATE..ReadAloudSettings.MAX_RATE,
                modifier = Modifier.semantics {
                    contentDescription = "Speed"
                    stateDescription = rateLabel(rate)
                },
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionTitle("Stop after")
            YomuConnectedChoiceGroup(
                options = SleepOption.entries,
                selected = state.sleep,
                label = { it.label },
                onSelect = { onCommand(ReadAloudCommand.SetSleep(it)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Column(Modifier.selectableGroup()) {
            OptionTitle("Voice")
            VoiceRow("Automatic", chosen = state.voices.none { it.name == state.voice }) { onCommand(ReadAloudCommand.SetVoice(null)) }
            state.voices.forEach { voice ->
                VoiceRow(voice.label, chosen = voice.name == state.voice, detail = if (voice.online) "Online" else null) {
                    onCommand(ReadAloudCommand.SetVoice(voice.name))
                }
            }
        }
    }
}

@Composable
private fun OptionTitle(text: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = YomuTheme.stack.ink, style = StackType.Heading, modifier = Modifier.weight(1f).semantics { heading() })
        trailing()
    }
}

@Composable
private fun VoiceRow(label: String, chosen: Boolean, detail: String? = null, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .yomuPressable(onClick = onClick, role = Role.RadioButton, pressedScale = 1f, shape = RoundedCornerShape(12.dp), pressOutset = 10.dp)
            .semantics(mergeDescendants = true) { selected = chosen },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = stack.ink, style = StackType.Row, modifier = Modifier.weight(1f))
        if (detail != null) Text(detail, color = stack.muted, style = StackType.Value, modifier = Modifier.padding(end = 12.dp))
        Box(Modifier.size(24.dp)) { if (chosen) Icon(StackIcons.Check, contentDescription = null, tint = stack.ink) }
    }
}

/** Why it stopped; a voice that is missing can be fetched. */
@Composable
internal fun ReadAloudErrorNotice(error: ReadAloudError?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ReaderFloatingNotice(value = error, onSwipeAway = onDismiss) { shown ->
        ReaderNotice(
            text = stringResource(shown.messageRes),
            action = if (shown.canInstallVoiceData) stringResource(R.string.read_aloud_install_voice) else null,
            onAction = {
                onDismiss()
                context.openVoiceData()
            },
            onDismiss = onDismiss,
        )
    }
}

private fun Context.openVoiceData() {
    runCatching { startActivity(readAloudInstallVoiceDataIntent()) }.onFailure { runCatching { startActivity(readAloudTtsSettingsIntent()) } }
}
