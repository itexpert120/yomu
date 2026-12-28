package com.itexpert120.yomu.feature.reader

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.itexpert120.yomu.core.designsystem.LocalYomuSheetBottomInset
import com.itexpert120.yomu.core.designsystem.SheetCloseButton
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBottomSheet
import com.itexpert120.yomu.core.designsystem.YomuMenu
import com.itexpert120.yomu.core.designsystem.YomuMenuItem
import com.itexpert120.yomu.core.designsystem.YomuSheetDisc
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.designsystem.yomuScrollEdgeRule
import com.itexpert120.yomu.core.designsystem.yomuSheetHeight
import com.itexpert120.yomu.core.web.openWebSearchSheet
import com.itexpert120.yomu.data.dictionary.DictionaryResult
import com.itexpert120.yomu.data.dictionary.DictionarySense
import com.itexpert120.yomu.data.dictionary.OfflineAvailability
import com.itexpert120.yomu.data.dictionary.OfflineDictionary
import com.itexpert120.yomu.data.dictionary.OfflineDictionaryState
import com.itexpert120.yomu.data.encyclopedia.WikipediaResult
import com.itexpert120.yomu.feature.dictionaries.megabytes
import java.util.Locale

/** One rendered block in the definitions list. */
private sealed interface LookupBlock {
    data class PartOfSpeech(val group: PosGroup) : LookupBlock
    data class Footer(val sourceUrl: String?, val license: String?) : LookupBlock
}

/** Wiktionary splits a word into one entry per etymology; the sheet merges them per part of speech. */
private data class PosGroup(
    val partOfSpeech: String,
    val senses: List<DictionarySense>,
    val forms: List<String>,
    val synonyms: List<String>,
    val antonyms: List<String>,
)

/** One accent's IPA, e.g. "/skɒf/" + "UK". */
private data class PronunciationLabel(val ipa: String, val accent: String?)

/** What the look-up sheet can ask for besides closing. */
internal class WordLookupActions(
    val onPronounce: (String) -> Unit = {},
    val onLookUpWord: (String) -> Unit = {},
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSelectTab: (LookupTab) -> Unit = {},
    val onLookUpInEnglish: () -> Unit = {},
    val onRetryWikipedia: () -> Unit = {},
    val onTranslate: (String) -> Unit = {},
    val onSearchInBook: (String) -> Unit = {},
    val onOpenDictionaries: () -> Unit = {},
    val onDownloadDictionary: (language: String) -> Unit = {},
    val onDismissDictionaryOffer: () -> Unit = {},
)

/**
 * The look-up sheet: a word's dictionary definition (or loading / not-found / error states) and,
 * on its own tab, the Wikipedia summary for the selection; a short phrase shows Wikipedia only.
 */
@Composable
internal fun WordLookupSheet(
    state: WordLookupUiState?,
    onDismiss: () -> Unit,
    actions: WordLookupActions,
    offer: OfflineDictionary? = null,
) {
    YomuBottomSheet(visible = state != null, onDismiss = onDismiss, scrollable = false, horizontalContentPadding = 0.dp, dim = false) { dismiss ->
        if (state == null) return@YomuBottomSheet
        WordLookupSheetContent(state, dismiss, actions, offer)
    }
}

/** The word lookup sheet's body, separate from its sheet so it can be previewed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordLookupSheetContent(
    state: WordLookupUiState,
    dismiss: () -> Unit,
    actions: WordLookupActions,
    // The dictionary that could be kept on the device, under a definition that came from elsewhere.
    offer: OfflineDictionary? = null,
) {
    run {
        val found = state.result as? DictionaryResult.Found
        val pronunciations = remember(found) { found?.pronunciationLabels().orEmpty() }
        // An inflection ("muttered") resolves to its base word ("mutter"), which is what's shown.
        val headword = when {
            state.phrase -> state.query

            // A look-up has lost its capitals; the entry has them back ("haus" → "Haus").
            else -> found?.response?.word?.takeIf { it.isNotBlank() && (found.inflectionOf != null || it.equals(state.word, ignoreCase = true)) } ?: state.word
        }
        val language = remember(state.language) { lookupLanguageName(state.language) }

        val lookupMotion = MaterialTheme.motionScheme
        val bottomInset = LocalYomuSheetBottomInset.current
        val stack = YomuTheme.stack
        val gutter = YomuTheme.space.lg
        // The word before, before the sheet goes.
        BackHandler(enabled = state.canGoBack) { actions.onBack() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // The meaning takes the height the word and the last row leave, and scrolls in it.
                .yomuSheetHeight(fill = false)
                .animateContentSize(lookupMotion.defaultSpatialSpec())
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(YomuTheme.space.sm),
        ) {
            // The one-line header: Back through earlier look-ups, the looked-up word as the title,
            // hearing it and where else it can go at the end.
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = gutter, end = gutter - 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.canGoBack) {
                    YomuSheetDisc(StackIcons.ArrowBack, "Back", onClick = actions.onBack, modifier = Modifier.offset(x = (-8).dp))
                }
                // Under the word: the language (when it isn't English), the inflection note and IPA.
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = headword,
                        color = stack.ink,
                        style = StackType.Title.copy(fontSize = 26.sp, lineHeight = 31.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (language != null) {
                        Text(text = language, color = stack.muted, style = StackType.Label)
                    }
                    found?.inflectionOf?.let { note ->
                        Text(
                            text = "${note.word} · ${note.description}",
                            color = stack.muted,
                            style = StackType.BodySmall,
                        )
                    }
                    if (pronunciations.isNotEmpty()) {
                        PronunciationLine(pronunciations, onClick = { actions.onPronounce(headword) })
                    }
                }
                if (!state.phrase) {
                    // No audio clips in this API — the device voice speaks the word.
                    LookupIconButton(StackIcons.VolumeUp, "Pronounce $headword", onClick = { actions.onPronounce(headword) })
                }
                LookupMenu(state, headword, actions)
                SheetCloseButton(dismiss)
            }
            if (!state.phrase) {
                LookupTabs(selected = state.tab, onSelect = actions.onSelectTab, modifier = Modifier.padding(horizontal = gutter))
            }

            // Cross-fade loading → result (or error) while the column's height springs to fit, so
            // the sheet grows smoothly instead of jumping when the definition arrives.
            AnimatedContent(
                targetState = state,
                contentKey = {
                    if (it.tab == LookupTab.Wikipedia) {
                        listOf(it.tab, it.query, it.wikipedia?.loading, it.wikipedia?.result?.let { r -> r::class })
                    } else {
                        listOf(it.tab, it.word, it.language, it.loading, it.result?.let { r -> r::class })
                    }
                },
                transitionSpec = {
                    // The column's own spring moves the height.
                    (fadeIn(lookupMotion.defaultEffectsSpec()) togetherWith fadeOut(lookupMotion.fastEffectsSpec())).using(null)
                },
                modifier = Modifier.weight(1f, fill = false),
                label = "wordLookupBody",
            ) { target ->
                // Up to the sheet's sides and floor; the words keep clear of both.
                val body = PaddingValues(start = gutter, end = gutter, bottom = bottomInset + YomuTheme.space.xs)
                if (target.tab == LookupTab.Wikipedia) {
                    WikipediaBody(target, actions.onRetryWikipedia, body)
                    return@AnimatedContent
                }
                val targetBlocks = remember(target.result) {
                    (target.result as? DictionaryResult.Found)?.toBlocks().orEmpty()
                }
                val list = rememberLazyListState()
                when {
                    target.loading -> Box(Modifier.padding(body)) { ReaderLoadingBlock("Looking up…", horizontalPadding = 0.dp) }

                    targetBlocks.isNotEmpty() -> LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxWidth().yomuScrollEdgeRule(top = list.canScrollBackward, bottom = list.canScrollForward),
                        contentPadding = body,
                        verticalArrangement = Arrangement.spacedBy(YomuTheme.space.lg),
                    ) {
                        items(targetBlocks) { block ->
                            when (block) {
                                is LookupBlock.PartOfSpeech -> PartOfSpeechSection(block.group, actions.onLookUpWord)

                                is LookupBlock.Footer -> Column {
                                    if (offer != null) DictionaryOffer(offer, actions)
                                    LookupFooter(block.sourceUrl, block.license)
                                }
                            }
                        }
                    }

                    target.result is DictionaryResult.Error -> LookupMessage(
                        padding = body,
                        icon = StackIcons.CloudOff,
                        title = "Couldn't reach the dictionary",
                        text = target.offlineExplanation(),
                        webQuery = "define ${target.word}",
                        primaryLabel = "Try again",
                        onPrimary = actions.onRetry,
                    )

                    // Nothing in the book's language: offer the English dictionary, then the web.
                    target.language != "en" -> LookupMessage(
                        padding = body,
                        icon = null,
                        title = null,
                        text = "No ${lookupLanguageName(target.language) ?: "entry"} entry for “${target.word}”.",
                        webQuery = "${target.word} meaning",
                        primaryLabel = "Look up in English",
                        onPrimary = actions.onLookUpInEnglish,
                    )

                    else -> LookupMessage(
                        padding = body,
                        icon = null,
                        title = null,
                        text = "No definition found. It may be a name or a rare spelling.",
                        webQuery = "define ${target.word}",
                    )
                }
            }
        }
    }
}

/** Why there is no definition without a connection. */
private fun WordLookupUiState.offlineExplanation(): String {
    // The download isn't mentioned: it can't be had without a connection either.
    return if (offline == OfflineAvailability.Downloaded) {
        "“$word” isn’t in the downloaded dictionary, and you seem to be offline."
    } else {
        "You seem to be offline. Definitions need a connection."
    }
}

/** Where else the selection can go: the rest of this book, the device's translator, the web. */
@Composable
private fun LookupMenu(state: WordLookupUiState, headword: String, actions: WordLookupActions) {
    val activity = LocalActivity.current
    var open by remember { mutableStateOf(false) }
    fun act(action: () -> Unit) {
        open = false
        action()
    }
    Box {
        LookupIconButton(StackIcons.MoreHoriz, "More for $headword", onClick = { open = true })
        YomuMenu(expanded = open, onDismiss = { open = false }) {
            YomuMenuItem("Search in book", onClick = { act { actions.onSearchInBook(state.query) } })
            if (state.canTranslate) YomuMenuItem("Translate", onClick = { act { actions.onTranslate(state.query) } })
            if (!state.phrase && state.offline == OfflineAvailability.Offered) {
                YomuMenuItem("Offline dictionaries", onClick = { act { actions.onOpenDictionaries() } })
            }
            if (activity != null) {
                YomuMenuItem("Search the web", onClick = { act { activity.openWebSearchSheet(if (state.phrase) headword else "define $headword") } })
            }
        }
    }
}

/** Dictionary · Wikipedia, as Stack's word tabs: the selected one in ink 600 over a 2dp ink line. */
@Composable
private fun LookupTabs(selected: LookupTab, onSelect: (LookupTab) -> Unit, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        LookupTab.entries.forEach { tab ->
            val active = tab == selected
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) })
                    .drawBehind {
                        if (active) {
                            val line = 2.dp.toPx()
                            drawRoundRect(
                                color = stack.ink,
                                topLeft = Offset(0f, size.height - line),
                                size = Size(size.width, line),
                                cornerRadius = CornerRadius(line / 2),
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tab.label,
                    color = if (active) stack.ink else stack.faint,
                    style = StackType.Body.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The Wikipedia tab: the article's title, description and summary (thumbnail beside it when it
 * has one), "Read on Wikipedia", and the CC BY-SA attribution the text requires.
 */
@Composable
private fun WikipediaBody(state: WordLookupUiState, onRetry: () -> Unit, padding: PaddingValues) {
    val wiki = state.wikipedia
    val stack = YomuTheme.stack
    when (val result = wiki?.result) {
        null -> Box(Modifier.padding(padding)) { ReaderLoadingBlock("Looking up on Wikipedia…", horizontalPadding = 0.dp) }

        WikipediaResult.Error -> LookupMessage(
            padding = padding,
            icon = StackIcons.CloudOff,
            title = "Couldn't reach Wikipedia",
            text = "You seem to be offline. Wikipedia needs a connection.",
            webQuery = state.query,
            primaryLabel = "Try again",
            onPrimary = onRetry,
        )

        WikipediaResult.NotFound -> LookupMessage(
            padding = padding,
            icon = null,
            title = null,
            text = "No Wikipedia article for “${state.query}”.",
            webQuery = state.query,
        )

        is WikipediaResult.Found -> {
            val summary = result.summary
            val uriHandler = LocalUriHandler.current
            val scroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .yomuScrollEdgeRule(top = scroll.canScrollBackward, bottom = scroll.canScrollForward)
                    .verticalScroll(scroll)
                    .padding(padding),
                verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.sm)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(text = summary.title, color = stack.ink, style = StackType.Heading)
                        summary.description?.let { Text(text = it, color = stack.muted, style = StackType.BodySmall) }
                    }
                    summary.thumbnail?.let { thumbnail ->
                        AsyncImage(
                            model = thumbnail.bytes,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(stack.raised),
                        )
                    }
                }
                Text(text = summary.extract, color = stack.body, style = StackType.Body)
                Row(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .yomuPressable(onClick = { runCatching { uriHandler.openUri(summary.pageUrl) } }, pressedScale = 1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(StackIcons.TravelExplore, contentDescription = null, tint = stack.ink, modifier = Modifier.size(20.dp))
                    Text(text = "Read on Wikipedia", color = stack.ink, style = StackType.Label.copy(fontSize = 14.sp))
                }
                Text(
                    text = "From Wikipedia, the free encyclopedia · Text under CC BY-SA 4.0",
                    color = stack.faint,
                    style = StackType.Caption,
                    modifier = Modifier.padding(bottom = YomuTheme.space.xs),
                )
            }
        }
    }
}

@Composable
private fun LookupIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color = YomuTheme.stack.ink,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
        modifier = modifier.size(48.dp),
    ) {
        Icon(icon, contentDescription = description)
    }
}

/** Offline or nothing found: what happened, then the one action that can help, and the web. */
@Composable
private fun LookupMessage(
    padding: PaddingValues,
    icon: ImageVector?,
    title: String?,
    text: String,
    webQuery: String,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    val activity = LocalActivity.current
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(padding).padding(vertical = YomuTheme.space.xxs),
        verticalArrangement = Arrangement.spacedBy(YomuTheme.space.md),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.sm)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = stack.muted)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (title != null) Text(text = title, color = stack.ink, style = StackType.Heading)
                Text(
                    text = text,
                    color = if (title != null) stack.muted else stack.body,
                    style = if (title != null) StackType.BodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp) else StackType.Body,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
            verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
        ) {
            if (primaryLabel != null && onPrimary != null) {
                ReaderPillButton(text = primaryLabel, onClick = onPrimary)
            }
            if (activity != null) {
                ReaderPillButton(
                    text = "Search the web",
                    onClick = { activity.openWebSearchSheet(webQuery) },
                    style = ReaderPillStyle.Secondary,
                    icon = if (onPrimary == null) StackIcons.TravelExplore else null,
                )
            }
        }
    }
}

/** "French" for "fr", in English like the rest of the app; null for English or an unknown code. */
internal fun lookupLanguageName(code: String): String? {
    if (code.equals("en", ignoreCase = true)) return null
    val name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
    return name.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
}

/** IPA in Cardo: device monospace/UI fonts (e.g. Xiaomi's) often lack IPA glyphs and render tofu. */
@Composable
private fun rememberIpaFontFamily(): FontFamily {
    val assets = LocalContext.current.assets
    return remember(assets) { FontFamily(Font("fonts/Cardo-Regular.ttf", assets)) }
}

@Composable
private fun PronunciationLine(items: List<PronunciationLabel>, onClick: () -> Unit) {
    val ipaFont = rememberIpaFontFamily()
    val accentStyle = MaterialTheme.typography.labelMedium.toSpanStyle()
    val text = remember(items, ipaFont, accentStyle) {
        buildAnnotatedString {
            items.forEachIndexed { index, item ->
                if (index > 0) append("   ")
                withStyle(SpanStyle(fontFamily = ipaFont)) { append(item.ipa) }
                item.accent?.let { accent ->
                    withStyle(accentStyle) { append("  $accent") }
                }
            }
        }
    }
    Text(
        text = text,
        color = YomuTheme.stack.muted,
        style = StackType.Body,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.yomuPressable(onClick = onClick, pressedScale = 1f),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartOfSpeechSection(group: PosGroup, onLookUpWord: (String) -> Unit) {
    var expanded by remember(group) { mutableStateOf(false) }
    val visible = if (expanded) group.senses else group.senses.take(COLLAPSED_SENSES)
    val stack = YomuTheme.stack
    Column(verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
        ) {
            if (group.partOfSpeech.isNotBlank()) {
                ReaderSectionLabel(group.partOfSpeech.replaceFirstChar { it.titlecase() })
            }
            if (group.forms.isNotEmpty()) {
                Text(
                    text = group.forms.joinToString(" · "),
                    color = stack.faint,
                    style = StackType.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        visible.forEachIndexed { index, sense ->
            SenseItem(number = index + 1, sense = sense, onLookUpWord = onLookUpWord)
        }
        val hidden = group.senses.size - COLLAPSED_SENSES
        if (hidden > 0) {
            ReaderPillButton(
                text = if (expanded) "Show fewer" else "Show $hidden more",
                onClick = { expanded = !expanded },
                style = ReaderPillStyle.Secondary,
                height = 40.dp,
            )
        }
        if (group.synonyms.isNotEmpty() || group.antonyms.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
                verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xxs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (group.synonyms.isNotEmpty()) {
                    RelatedLabel("Similar")
                    group.synonyms.take(MAX_RELATED).forEach { WordChip(it, onLookUpWord) }
                }
                if (group.antonyms.isNotEmpty()) {
                    RelatedLabel("Opposite")
                    group.antonyms.take(MAX_RELATED).forEach { WordChip(it, onLookUpWord) }
                }
            }
        }
    }
}

@Composable
private fun RelatedLabel(text: String) {
    ReaderSectionLabel(text)
}

@Composable
private fun SenseItem(number: Int, sense: DictionarySense, onLookUpWord: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.sm)) {
        Text(
            text = "$number",
            color = YomuTheme.stack.faint,
            style = StackType.Body.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.width(16.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xxs)) {
            // Wiktionary often repeats the tags inline as a "(transitive, …)" prefix already.
            if (sense.tags.isNotEmpty() && !sense.definition.startsWith("(")) {
                Text(
                    text = sense.tags.joinToString(" · "),
                    color = YomuTheme.stack.muted,
                    style = StackType.Caption.copy(fontStyle = FontStyle.Italic),
                )
            }
            TappableText(
                prefix = "",
                text = sense.definition,
                color = YomuTheme.stack.body,
                italic = false,
                onWord = onLookUpWord,
            )
            // One short example reads well; Wiktionary's long dated citations (quotes) are omitted.
            sense.examples.firstOrNull()?.let { example ->
                TappableText(
                    prefix = "",
                    text = "“$example”",
                    color = YomuTheme.stack.muted,
                    italic = true,
                    onWord = onLookUpWord,
                )
            }
            sense.subsenses.take(MAX_SUBSENSES).forEach { sub ->
                TappableText(
                    prefix = "• ",
                    text = sub.definition,
                    color = YomuTheme.stack.muted,
                    italic = false,
                    onWord = onLookUpWord,
                )
            }
        }
    }
}

@Composable
private fun WordChip(word: String, onLookUpWord: (String) -> Unit) {
    val stack = YomuTheme.stack
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(stack.raised)
            .yomuPressable(onClick = { onLookUpWord(word) }, shape = CircleShape)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = word, color = stack.body, style = StackType.Label)
    }
}

/**
 * Renders [text] with content words tappable + underlined (each looks itself up). Common function
 * words (articles, prepositions, pronouns, helping verbs — see [STOPWORDS]) stay plain text so the
 * passage isn't a wall of underlines. The underline keeps the theme text colour.
 */
@Composable
private fun TappableText(
    prefix: String,
    text: String,
    color: Color,
    italic: Boolean,
    onWord: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // No underline: a definition full of underlines reads as noise. The footer hint covers discovery.
    val linkStyles = remember(color) { TextLinkStyles(style = SpanStyle(color = color)) }
    val annotated = remember(prefix, text, linkStyles) {
        buildAnnotatedString {
            if (prefix.isNotEmpty()) append(prefix)
            // Split into word / non-word runs so punctuation and spacing are preserved verbatim.
            Regex("[\\p{L}][\\p{L}'-]*|[^\\p{L}]+").findAll(text).forEach { match ->
                val token = match.value
                val isWord = token.firstOrNull()?.isLetter() == true
                if (isWord && token.lowercase() !in STOPWORDS) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = token,
                            styles = linkStyles,
                            linkInteractionListener = LinkInteractionListener { onWord(token) },
                        ),
                    ) { append(token) }
                } else {
                    append(token)
                }
            }
        }
    }
    Text(
        text = annotated,
        color = color,
        style = StackType.Body.copy(
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        ),
        modifier = modifier,
    )
}

/** Common function words left un-underlined / not looked up (articles, prepositions, pronouns,
 *  helping verbs, conjunctions, and a few high-frequency adverbs/determiners). */
private val STOPWORDS: Set<String> = setOf(
    "a", "an", "the",
    "and", "or", "but", "nor", "so", "yet", "if", "then", "than", "as", "because",
    "although", "though", "while", "whereas", "since", "until", "unless", "whether",
    "of", "to", "from", "in", "on", "at", "by", "with", "about", "into", "onto", "upon",
    "for", "over", "under", "above", "below", "between", "among", "through", "during",
    "before", "after", "without", "within", "against", "around", "off", "out", "up", "down",
    "is", "am", "are", "was", "were", "be", "been", "being",
    "do", "does", "did", "have", "has", "had",
    "will", "would", "shall", "should", "can", "could", "may", "might", "must", "ought",
    "i", "you", "he", "she", "it", "we", "they",
    "me", "him", "her", "us", "them",
    "my", "your", "his", "its", "our", "their",
    "mine", "yours", "hers", "ours", "theirs",
    "this", "that", "these", "those",
    "who", "whom", "whose", "which", "what",
    "not", "no", "nor", "yes",
    "there", "here", "very", "too", "also", "just", "only", "even", "more", "most",
    "some", "any", "all", "each", "every", "both", "few", "many", "much", "such",
    "own", "same", "other", "another", "when", "where", "why", "how",
)

/** One quiet line: keeps this language's dictionary on the device, says how that goes, or is put away for good. */
@Composable
private fun DictionaryOffer(offer: OfflineDictionary, actions: WordLookupActions) {
    val stack = YomuTheme.stack
    val edition = offer.edition
    val size = megabytes(edition.bytes)
    val downloading = offer.state as? OfflineDictionaryState.Downloading
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .then(
                    if (downloading == null) {
                        Modifier.yomuPressable(onClick = { actions.onDownloadDictionary(edition.language) }, shape = RoundedCornerShape(12.dp), pressedScale = 1f)
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
        ) {
            Icon(StackIcons.Download, contentDescription = null, tint = stack.muted, modifier = Modifier.size(20.dp))
            Text(
                text = when (val state = offer.state) {
                    is OfflineDictionaryState.Downloading -> "Downloading ${edition.name} · ${megabytes(state.bytes)} of $size\u00A0MB"

                    is OfflineDictionaryState.Failed -> when (state.reason) {
                        OfflineDictionaryState.Reason.Connection -> "The ${edition.name} download stopped. Tap to go on."
                        OfflineDictionaryState.Reason.Space -> "Not enough space to keep ${edition.name} · $size\u00A0MB"
                    }

                    else -> "Keep ${edition.name} on this device · $size\u00A0MB"
                },
                color = if (downloading == null) stack.ink else stack.muted,
                style = StackType.Label,
            )
        }
        // A download under way is stopped on the Dictionaries page.
        if (downloading == null) {
            LookupIconButton(StackIcons.Close, "Don’t offer dictionaries again", tint = stack.muted, onClick = actions.onDismissDictionaryOffer)
        }
    }
}

@Composable
private fun LookupFooter(url: String?, license: String?) {
    val handler = androidx.compose.ui.platform.LocalUriHandler.current
    val safeUrl = remember(url) { url?.let(::trustedSourceUrl) }
    // Show the host (e.g. "en.wiktionary.org") as the tappable link, plus the licence.
    val host = remember(url) {
        url?.substringAfter("://", url)?.substringBefore("/")?.ifBlank { url }
    }
    Column(
        modifier = Modifier.padding(top = YomuTheme.space.xxs, bottom = YomuTheme.space.xs),
        verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xxs),
    ) {
        Text(
            text = "Tap any word in a definition to look it up.",
            color = YomuTheme.stack.faint,
            style = StackType.Caption,
        )
        if (host != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xxs)) {
                Text(
                    text = host,
                    color = if (safeUrl != null) {
                        YomuTheme.stack.ink
                    } else {
                        YomuTheme.stack.faint
                    },
                    style = StackType.Caption,
                    modifier = if (safeUrl != null) {
                        Modifier.yomuPressable(
                            onClick = { runCatching { handler.openUri(safeUrl) } },
                            pressedScale = 1f,
                        )
                    } else {
                        Modifier
                    },
                )
                if (!license.isNullOrBlank()) {
                    Text(
                        text = "· $license",
                        color = YomuTheme.stack.faint,
                        style = StackType.Caption,
                    )
                }
            }
        }
    }
}

private fun trustedSourceUrl(raw: String): String? {
    val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull() ?: return null
    if (uri.scheme != "https") return null
    val host = uri.host?.lowercase() ?: return null
    return raw.takeIf {
        host == "dictionaryapi.dev" || host == "wiktionary.org" || host.endsWith(".wiktionary.org")
    }
}

private fun DictionaryResult.Found.toBlocks(): List<LookupBlock> = buildList {
    response.entries
        .groupBy { it.partOfSpeech.trim().lowercase() }
        .map { (pos, entries) ->
            PosGroup(
                partOfSpeech = pos,
                senses = entries.flatMap { it.senses }.filter { it.definition.isNotBlank() },
                forms = entries.flatMap { e -> e.forms.map { it.word } }
                    .filter { !it.equals(response.word, ignoreCase = true) }
                    .distinct()
                    .take(MAX_FORMS),
                synonyms = entries.flatMap { e -> e.synonyms + e.senses.flatMap { it.synonyms } }.distinct(),
                antonyms = entries.flatMap { e -> e.antonyms + e.senses.flatMap { it.antonyms } }.distinct(),
            )
        }
        .filter { it.senses.isNotEmpty() }
        // The inflected word's own part of speech ("muttered" → verb) leads; letter/symbol entries
        // ("a" the character) are rarely what a reader means, so they go last.
        .sortedBy {
            when {
                it.partOfSpeech == inflectionOf?.partOfSpeech?.lowercase() -> 0
                it.partOfSpeech in LOW_PRIORITY_POS -> 2
                else -> 1
            }
        }
        .forEach { add(LookupBlock.PartOfSpeech(it)) }
    add(LookupBlock.Footer(response.source?.url?.takeIf { it.isNotBlank() }, response.source?.license?.name))
}

/** Up to one UK and one US IPA (falling back to the first one listed), deduped. */
private fun DictionaryResult.Found.pronunciationLabels(): List<PronunciationLabel> {
    fun accentOf(tags: List<String>): String? = when {
        tags.any { "American" in it || it == "US" } -> "US"
        tags.any { "Received" in it || "British" in it || it == "UK" } -> "UK"
        else -> null
    }
    val labelled = response.entries
        .flatMap { it.pronunciations }
        .filter { it.text.isNotBlank() }
        .map { PronunciationLabel(it.text, accentOf(it.tags)) }
    val picks = listOfNotNull(
        labelled.firstOrNull { it.accent == "UK" },
        labelled.firstOrNull { it.accent == "US" },
    ).ifEmpty { labelled.take(1) }
    return picks.distinctBy { it.ipa }
}

private const val COLLAPSED_SENSES = 3
private const val MAX_SUBSENSES = 2
private const val MAX_FORMS = 4
private const val MAX_RELATED = 6
private val LOW_PRIORITY_POS = setOf("character", "symbol", "letter", "number", "punctuation")
