package com.itexpert120.yomu.feature.reader

import android.content.res.AssetManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.bleedHorizontally
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.core.model.ReaderFont
import com.itexpert120.yomu.core.model.ReaderSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import java.io.File

/** How many installed fonts the list shows before "All fonts". */
private const val InstalledShown = 2

/**
 * The [installed] fonts (latest first) the list shows: all of them while there are at most two or
 * the list is [expanded], otherwise the latest two, the second giving way to the one in use
 * ([chosen]) when that is an older one.
 */
internal fun visibleInstalledFonts(installed: List<CustomFontRef>, chosen: String?, expanded: Boolean): List<CustomFontRef> {
    if (expanded || installed.size <= InstalledShown) return installed
    val latest = installed.take(InstalledShown)
    val inUse = installed.firstOrNull { it.family == chosen }
    return if (inUse == null || inUse in latest) latest else latest.dropLast(1) + inUse
}

/** A bundled reading font at the weight its text is set in. */
@OptIn(ExperimentalTextApi::class)
internal fun bundledReadingFamily(font: ReaderFont, weight: Int, assets: AssetManager): FontFamily = FontFamily(
    Font(
        path = "fonts/${font.name}-Regular.ttf",
        assetManager = assets,
        variationSettings = if (font.weights == null) FontVariation.Settings() else FontVariation.Settings(FontVariation.weight(weight)),
    ),
)

/**
 * The reading fonts, a row each: the name in its own face as the page sets it, and what it is good
 * for, or a tick on the one in use, which sits on a pill that glides to the next choice. The
 * installed ones follow, the latest two until "All fonts"; then the way to get more.
 */
@Composable
internal fun ReaderFontList(
    settings: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    customFonts: List<CustomFontRef>,
    onGetFonts: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val chosen = settings.customFont?.family
    var expanded by rememberSaveable { mutableStateOf(false) }
    // An earlier version's font stays in the list while it is open, so choosing another one can be undone.
    val opened = rememberSaveable { settings.font }
    val builtIn = ReaderFont.choices(opened)
    val installed = remember(customFonts) { customFonts.asReversed() }
    val shown = visibleInstalledFonts(installed, chosen, expanded)
    ReaderGroup("Font") {
        row {
            FontRows(selected = chosen ?: settings.font) {
                builtIn.forEach { font ->
                    val on = settings.copy(font = font, customFont = null)
                    val weight = on.textWeight
                    FontRow(
                        key = font,
                        name = font.displayName,
                        family = remember(font, weight) { bundledReadingFamily(font, weight, assets) },
                        scale = font.sizeAdjust,
                        purpose = font.purpose,
                    ) { onUpdateSettings(on) }
                }
                shown.forEach { custom ->
                    FontRow(
                        key = custom.family,
                        name = custom.family,
                        family = remember(custom.regularPath) { runCatching { FontFamily(Font(file = File(custom.regularPath))) }.getOrNull() },
                    ) { onUpdateSettings(settings.copy(customFont = custom)) }
                }
            }
        }
        if (shown.size < installed.size) {
            row { ReaderActionRow("All fonts", StackIcons.KeyboardArrowDown, value = "${builtIn.size + installed.size}") { expanded = true } }
        }
        row { ReaderActionRow("Get more fonts", StackIcons.KeyboardArrowRight, onClick = onGetFonts) }
    }
}

private val RowInset = 12.dp
private val RowMinHeight = 48.dp
private val RowShape = RoundedCornerShape(16.dp)
private val NameSize = 21.sp

/** Wide enough for two columns of names: a tablet's floating panel or page. */
private val TwoColumnsMinWidth = 480.dp
private val ColumnGap = 8.dp

private class FontRowsScope(val pill: FontPill, val selected: Any, val scope: CoroutineScope)

/** The rows, one or two to a line, over the pill of the [selected] one. */
@Composable
private fun FontRows(selected: Any, content: @Composable FontRowsScope.() -> Unit) {
    val pill = remember { FontPill() }
    val scope = rememberCoroutineScope()
    val raised = YomuTheme.stack.raised
    Layout(
        content = { FontRowsScope(pill, selected, scope).content() },
        modifier = Modifier
            .bleedHorizontally(RowInset)
            .selectableGroup()
            .drawBehind {
                val bounds = pill.bounds ?: return@drawBehind
                drawRoundRect(raised, pill.topLeft, bounds.size, CornerRadius(16.dp.toPx()))
            },
    ) { measurables, constraints ->
        val columns = if (constraints.maxWidth >= TwoColumnsMinWidth.roundToPx()) 2 else 1
        val gap = ColumnGap.roundToPx()
        val width = (constraints.maxWidth - gap * (columns - 1)) / columns
        // Rows on one line are as tall as the taller.
        val lines = measurables.map { it.measure(Constraints.fixedWidth(width)) }.chunked(columns)
        val heights = lines.map { line -> line.maxOf { it.height } }
        layout(constraints.maxWidth, heights.sum()) {
            var y = 0
            lines.forEachIndexed { index, line ->
                line.forEachIndexed { column, row -> row.placeRelative(column * (width + gap), y + (heights[index] - row.height) / 2) }
                y += heights[index]
            }
        }
    }
}

/** Where the chosen row's pill is. It glides when the choice moves, and stays on its row when the list does. */
private class FontPill {
    var bounds by mutableStateOf<Rect?>(null)
        private set
    private val offset = Animatable(Offset.Zero, Offset.VectorConverter)
    private var key: Any? = null
    private var gliding by mutableStateOf(false)

    /** Read while drawing. */
    val topLeft: Offset get() = if (gliding) offset.value else bounds?.topLeft ?: Offset.Zero

    fun placed(rowKey: Any, row: Rect, scope: CoroutineScope) {
        val from = topLeft
        val moved = key != null && key != rowKey
        val settling = !moved && gliding && row == bounds
        if (settling) return
        key = rowKey
        bounds = row
        if (!moved) {
            gliding = false
            return
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (!gliding) offset.snapTo(from)
            gliding = true
            offset.animateTo(row.topLeft, YomuMotion.glide(PillStiffness))
            gliding = false
        }
    }

    private companion object {
        const val PillStiffness = 900f
    }
}

@Composable
private fun FontRowsScope.FontRow(
    key: Any,
    name: String,
    family: FontFamily?,
    scale: Float = 1f,
    purpose: String? = null,
    onClick: () -> Unit,
) {
    val stack = YomuTheme.stack
    val chosen = key == selected
    val tick = animateFloatAsState(if (chosen) 1f else 0f, YomuMotion.scheme.fastEffectsSpec(), label = "fontTick")
    val modifier = Modifier
        .fillMaxWidth()
        .then(if (chosen) Modifier.onPlaced { pill.placed(key, it.boundsInParent(), scope) } else Modifier)
        .yomuPressable(onClick = onClick, role = Role.RadioButton, pressedScale = 0.98f, shape = RowShape, pressOutset = 0.dp)
        .semantics(mergeDescendants = true) { this.selected = chosen }
        .heightIn(min = RowMinHeight)
        .padding(horizontal = RowInset)
    val title = @Composable { m: Modifier ->
        Text(
            text = name,
            color = stack.ink,
            style = StackType.Body.copy(fontFamily = family ?: StackType.Body.fontFamily, fontSize = NameSize * scale, lineHeight = 28.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = m,
        )
    }
    val use = @Composable {
        if (purpose != null) {
            Text(purpose, color = stack.muted, style = StackType.Value, maxLines = 1, modifier = Modifier.graphicsLayer { alpha = 1f - tick.value })
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // At the largest text sizes the two don't fit side by side.
        val stacked = LocalDensity.current.fontScale >= 1.6f
        if (stacked) {
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                title(Modifier)
                use()
            }
        } else {
            title(Modifier.weight(1f))
        }
        Box(contentAlignment = Alignment.CenterEnd) {
            if (!stacked) use()
            Icon(StackIcons.Check, contentDescription = null, tint = stack.ink, modifier = Modifier.size(22.dp).graphicsLayer { alpha = tick.value })
        }
    }
}
