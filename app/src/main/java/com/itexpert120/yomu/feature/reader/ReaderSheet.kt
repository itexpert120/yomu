package com.itexpert120.yomu.feature.reader

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.itexpert120.yomu.core.designsystem.BackFinger
import com.itexpert120.yomu.core.designsystem.BackInnerScale
import com.itexpert120.yomu.core.designsystem.BackSpring
import com.itexpert120.yomu.core.designsystem.LocalYomuSheetBottomInset
import com.itexpert120.yomu.core.designsystem.LocalYomuSheetMotion
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBackPreviewState
import com.itexpert120.yomu.core.designsystem.YomuBottomSheet
import com.itexpert120.yomu.core.designsystem.YomuColorPicker
import com.itexpert120.yomu.core.designsystem.YomuConnectedChoiceGroup
import com.itexpert120.yomu.core.designsystem.YomuSheetDisc
import com.itexpert120.yomu.core.designsystem.YomuSheetHeader
import com.itexpert120.yomu.core.designsystem.YomuTextField
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.backReleaseVelocity
import com.itexpert120.yomu.core.designsystem.backShade
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.leaveByBack
import com.itexpert120.yomu.core.designsystem.rememberYomuBackPreviewState
import com.itexpert120.yomu.core.designsystem.returnByBack
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.designsystem.yomuScrollEdgeRule
import com.itexpert120.yomu.core.designsystem.yomuSheetHeight
import com.itexpert120.yomu.core.model.CustomReaderTheme
import com.itexpert120.yomu.core.model.ReaderSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Display sheet: the shared [ReaderDisplayMenu] with the reader's own light controls. Its first
 * level is text size, page layout, brightness and the page theme; "Customise" is a second page of the
 * same sheet, with a way back, for fonts, spacing, page turns and the screen. The title row stays put
 * while the page scrolls under it.
 */
@Composable
internal fun ReaderControlsSheet(
    visible: Boolean,
    state: ReaderUiState,
    onDismiss: () -> Unit,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onResetSettings: () -> Unit,
    onOpenCustomTheme: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    onOpenFontLibrary: () -> Unit,
    onPreviewBrightness: (Float) -> Unit,
    onCommitBrightness: (Float) -> Unit,
    onPreviewDim: (Float) -> Unit,
    onCommitDim: (Float) -> Unit,
) {
    YomuBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        scrollable = false,
        showScrollEdgeShadow = false,
        horizontalContentPadding = 0.dp,
        // The page isn't dimmed, so every change shows on it as it is made.
        dim = false,
    ) { dismiss ->
        ReaderControlsSheetContent(
            state = state,
            dismiss = dismiss,
            onUpdateSettings = onUpdateSettings,
            onResetSettings = onResetSettings,
            onOpenCustomTheme = onOpenCustomTheme,
            onApplyCustomTheme = onApplyCustomTheme,
            onOpenFontLibrary = onOpenFontLibrary,
            onPreviewBrightness = onPreviewBrightness,
            onCommitBrightness = onCommitBrightness,
            onPreviewDim = onPreviewDim,
            onCommitDim = onCommitDim,
        )
    }
}

/** The reading settings sheet's body, separate from its sheet so it can be previewed. */
@Composable
internal fun ReaderControlsSheetContent(
    state: ReaderUiState,
    dismiss: () -> Unit,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onResetSettings: () -> Unit,
    onOpenCustomTheme: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    onOpenFontLibrary: () -> Unit,
    onPreviewBrightness: (Float) -> Unit,
    onCommitBrightness: (Float) -> Unit,
    onPreviewDim: (Float) -> Unit,
    onCommitDim: (Float) -> Unit,
    // Previews open a second-level page.
    initialPage: ReaderDisplayPage = ReaderDisplayPage.Main,
) {
    val s = state.experience.settings
    val gutter = YomuTheme.space.lg
    var page by rememberSaveable { mutableStateOf(initialPage) }
    val parent = page.parent
    val back = rememberYomuBackPreviewState()
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = parent != null) { events ->
        val finger = BackFinger(density)
        try {
            events.collect {
                finger.add(it)
                back.pullTo(finger.pull)
            }
            if (parent != null) page = parent
        } catch (e: CancellationException) {
            scope.launch { back.settle() }
            throw e
        }
    }
    // The first page fits its resting height; the second may have been drawn taller.
    val sheet = LocalYomuSheetMotion.current
    LaunchedEffect(page) { if (page == ReaderDisplayPage.Main) sheet?.takeIf { it.tall }?.settle() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .yomuSheetHeight(fill = false),
    ) {
        YomuSheetHeader(
            title = page.title,
            onClose = dismiss,
            leading = if (parent == null) {
                null
            } else {
                {
                    YomuSheetDisc(StackIcons.ArrowBack, "Back", onClick = { page = parent })
                }
            },
            modifier = Modifier.padding(horizontal = gutter),
        )
        ReaderDisplayPages(page = page, back = back, modifier = Modifier.weight(1f, fill = false)) { shown, scroll ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .yomuScrollEdgeRule(top = scroll.canScrollBackward)
                    .verticalScroll(scroll)
                    // Custom theme's palettes come and go; the sheet's height follows on the spring.
                    .animateContentSize(if (yomuAnimationsEnabled()) MaterialTheme.motionScheme.defaultSpatialSpec() else snap())
                    .padding(top = YomuTheme.space.sm, bottom = YomuTheme.space.xs + LocalYomuSheetBottomInset.current),
            ) {
                ReaderDisplayMenu(
                    page = shown,
                    onOpenPage = { page = it },
                    settings = s,
                    onUpdateSettings = onUpdateSettings,
                    customThemes = state.customThemes,
                    customFonts = state.installedFonts,
                    onOpenCustomTheme = onOpenCustomTheme,
                    onApplyCustomTheme = onApplyCustomTheme,
                    onGetFonts = onOpenFontLibrary,
                    gutter = gutter,
                    brightness = { BrightnessControl(s, onUpdateSettings, onPreviewBrightness, onCommitBrightness) },
                    brightnessAuto = { BrightnessAutoButton(s, onUpdateSettings) },
                    extraDim = { ExtraDimControl(s.dimLevel, onPreviewDim, onCommitDim) },
                    onReset = onResetSettings,
                )
            }
        }
    }
}

/**
 * The sheet's two pages, one over the other. The second is composed and measured while the first
 * rests, so going there only moves what is ready: it comes in from the end side while it fades in, and
 * a back shrinks it with the finger, then lets it drift off and fade. One value moves both and the
 * sheet's height, read in layout and drawing. The page out of sight isn't placed: nothing can touch or
 * read it.
 */
@Composable
private fun ReaderDisplayPages(
    page: ReaderDisplayPage,
    back: YomuBackPreviewState,
    modifier: Modifier = Modifier,
    content: @Composable (ReaderDisplayPage, ScrollState) -> Unit,
) {
    val at = remember { Animatable(page.ordinal.toFloat()) }
    var ready by remember { mutableStateOf(page != ReaderDisplayPage.Main) }
    val scrolls = ReaderDisplayPage.entries.map { rememberScrollState() }
    LaunchedEffect(page) {
        if (page != ReaderDisplayPage.Main && !ready) {
            ready = true
            // Built on the tap after all: let that frame pass before moving.
            withFrameNanos { }
        }
        val target = page.ordinal.toFloat()
        if (yomuAnimationsEnabled()) at.animateTo(target, BackSpring, if (target > at.value) 4f else -backReleaseVelocity(0f)) else at.snapTo(target)
        back.reset()
        // Each visit starts at the top.
        scrolls.forEachIndexed { index, scroll -> if (index != page.ordinal) scroll.scrollTo(0) }
    }
    LaunchedEffect(Unit) {
        // Once the sheet has come to rest.
        delay(PrepareCustomiseMillis)
        ready = true
    }
    val sheet = MaterialTheme.colorScheme.surface
    val dark = YomuTheme.stack.isDark
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val opening = page != ReaderDisplayPage.Main
    Layout(
        modifier = modifier.fillMaxWidth().clipToBounds(),
        content = {
            Box(
                Modifier
                    .drawWithContent {
                        drawContent()
                        if (back.pull > 0f) drawRect(Color.Black.copy(alpha = backShade(back.pull, 1f - at.value, dark)))
                    }
                    .graphicsLayer {
                        if (at.value <= 0f) return@graphicsLayer
                        if (opening && back.pull == 0f) {
                            translationX = -PageDrift.toPx() * at.value * if (rtl) -1f else 1f
                        } else {
                            returnByBack(back.pull, 1f - at.value)
                        }
                    },
            ) { content(ReaderDisplayPage.Main, scrolls[0]) }
            if (ready) {
                Box(
                    Modifier
                        .graphicsLayer {
                            if (opening && at.value < 1f && back.pull == 0f) {
                                translationX = PageDrift.toPx() * (1f - at.value) * if (rtl) -1f else 1f
                                alpha = (at.value / 0.7f).coerceIn(0f, 1f)
                            } else if (back.pull > 0f || at.value < 1f) {
                                leaveByBack(back.pull, 1f - at.value, PageDrift.toPx(), 28.dp, rtl, BackInnerScale)
                            }
                        }
                        // Opaque: it lies over the first page.
                        .drawBehind { drawRect(sheet) },
                ) { content(ReaderDisplayPage.Customise, scrolls[1]) }
            }
        },
    ) { measurables, constraints ->
        val pages = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val position = at.value.coerceIn(0f, 1f)
        val first = pages.first().height
        val height = lerp(first, pages.getOrNull(1)?.height ?: first, position)
        layout(constraints.maxWidth, height) {
            if (position < 1f || back.pull > 0f) pages[0].place(0, 0)
            if (position > 0f) pages.getOrNull(1)?.place(0, 0)
        }
    }
}

private val PageDrift = 36.dp
private const val PrepareCustomiseMillis = 700L

/** Brightness: a thick bar between a dim and a bright sun. Moving it takes over from the system. */
@Composable
private fun BrightnessControl(
    s: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onPreviewBrightness: (Float) -> Unit,
    onCommitBrightness: (Float) -> Unit,
) {
    val stack = YomuTheme.stack
    val auto = s.useSystemBrightness
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(StackIcons.LightMode, contentDescription = null, tint = stack.muted, modifier = Modifier.size(16.dp))
        ReaderChromeSlider(
            fraction = s.brightness,
            onSeek = {
                if (auto) {
                    onUpdateSettings(s.copy(useSystemBrightness = false, brightness = it))
                } else {
                    onCommitBrightness(it)
                }
            },
            onDrag = onPreviewBrightness,
            fill = if (auto) stack.faint.copy(alpha = 0.45f) else stack.ink,
            track = stack.track,
            look = ReaderSliderLook.Bar,
            contentDescription = "Brightness",
            stateDescription = if (auto) "Follows the system" else s.brightness.asPercent(),
            modifier = Modifier.weight(1f),
        )
        Icon(StackIcons.LightMode, contentDescription = null, tint = stack.muted, modifier = Modifier.size(24.dp))
    }
}

/** The button beside the text size: brightness follows the system while it is on. */
@Composable
private fun BrightnessAutoButton(s: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    ReaderRoundButton(
        icon = if (s.useSystemBrightness) StackIcons.BrightnessAuto else StackIcons.LightMode,
        description = "Automatic brightness",
        onClick = { onUpdateSettings(s.copy(useSystemBrightness = !s.useSystemBrightness)) },
        state = if (s.useSystemBrightness) "On" else "Off",
        role = Role.Switch,
    )
}

/** Extra dim below the device's lowest brightness; "Off" at none. */
@Composable
private fun ExtraDimControl(level: Float, onPreviewDim: (Float) -> Unit, onCommitDim: (Float) -> Unit) {
    ReaderSliderRow(
        label = "Extra dim",
        value = if (level > 0f) level.asPercent() else "Off",
        fraction = level,
        onSeek = onCommitDim,
        onDrag = onPreviewDim,
    )
}

/** A saved page theme: an "Aa" disc in its colours and its name, with an optional delete. */
@Composable
internal fun SavedThemeChip(
    theme: CustomReaderTheme,
    selected: Boolean,
    onApply: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    val serif = rememberReadingSerif()
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(stack.raised)
            .then(if (selected) Modifier.border(2.dp, stack.ink, CircleShape) else Modifier)
            .yomuPressable(onClick = onApply, role = Role.RadioButton, shape = CircleShape)
            .semantics { this.selected = selected }
            .padding(start = 6.dp, end = if (onDelete != null) 0.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(theme.background)),
            contentAlignment = Alignment.Center,
        ) {
            Text("Aa", color = Color(theme.text), style = StackType.Label.copy(fontFamily = serif))
        }
        Text(text = theme.name, color = stack.ink, style = StackType.Label, maxLines = 1)
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                colors = IconButtonDefaults.iconButtonColors(contentColor = stack.muted),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(StackIcons.Close, contentDescription = "Delete ${theme.name}", modifier = Modifier.size(18.dp))
            }
        }
    }
}

private enum class CustomColorTarget(val label: String) { Background("Background"), Text("Text") }

/**
 * The custom theme editor: a live preview of the page, one colour picker for the background or the
 * text (applied to the page as you edit), saving the pair as a named palette, and the saved list.
 */
@Composable
internal fun CustomThemeSheet(
    visible: Boolean,
    settings: ReaderSettings,
    customThemes: List<CustomReaderTheme>,
    onDismiss: () -> Unit,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onSave: (String) -> Unit,
    onApply: (CustomReaderTheme) -> Unit,
    onDelete: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(CustomColorTarget.Background) }
    val focusManager = LocalFocusManager.current
    fun save() {
        if (name.isBlank()) return
        onSave(name.trim())
        name = ""
        focusManager.clearFocus()
    }
    YomuBottomSheet(visible = visible, onDismiss = onDismiss) { dismiss ->
        val serif = rememberReadingSerif()
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(YomuTheme.space.sm),
        ) {
            YomuSheetHeader(title = "New theme", onClose = dismiss)
            // The page as it will look; the page behind the sheet changes along with it.
            Text(
                text = "Mole lay stretched on the bank, still panting from the stress of the fierce day…",
                color = Color(settings.textArgb),
                style = StackType.Body.copy(fontFamily = serif, lineHeight = 23.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(settings.backgroundArgb))
                    .border(1.dp, YomuTheme.stack.rule, RoundedCornerShape(16.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .semantics { contentDescription = "Preview" },
            )
            YomuConnectedChoiceGroup(
                options = CustomColorTarget.entries,
                selected = target,
                label = { it.label },
                onSelect = { target = it },
                height = ReaderControlHeight,
                modifier = Modifier.fillMaxWidth(),
            )
            when (target) {
                CustomColorTarget.Background -> YomuColorPicker(
                    color = Color(settings.backgroundArgb),
                    // customBackground is an ARGB Long; toArgb() yields an Int, mask to keep it unsigned.
                    onColorChange = { color ->
                        onUpdateSettings(settings.copy(customBackground = color.toArgb().toLong() and 0xFFFFFFFFL))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                CustomColorTarget.Text -> YomuColorPicker(
                    color = Color(settings.textArgb),
                    onColorChange = { color ->
                        onUpdateSettings(settings.copy(customText = color.toArgb().toLong() and 0xFFFFFFFFL))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            ReaderSectionLabel("Save as a palette", Modifier.padding(top = YomuTheme.space.xs))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                YomuTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Theme name",
                    placeholder = "e.g. Harbour night",
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                    onImeAction = ::save,
                    modifier = Modifier.weight(1f),
                )
                ReaderPillButton(
                    text = "Save",
                    onClick = ::save,
                    enabled = name.isNotBlank(),
                    height = 52.dp,
                )
            }

            AnimatedVisibility(
                visible = customThemes.isNotEmpty(),
                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(YomuTheme.space.sm)) {
                    ReaderSectionLabel("Saved", Modifier.padding(top = YomuTheme.space.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
                        verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
                    ) {
                        customThemes.forEach { theme ->
                            SavedThemeChip(
                                theme = theme,
                                selected = settings.customBackground == theme.background && settings.customText == theme.text,
                                onApply = { onApply(theme) },
                                onDelete = { onDelete(theme.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}
