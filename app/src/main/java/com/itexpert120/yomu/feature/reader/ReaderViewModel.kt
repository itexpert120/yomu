package com.itexpert120.yomu.feature.reader

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.core.model.CustomReaderTheme
import com.itexpert120.yomu.core.model.ReaderThemeMode
import com.itexpert120.yomu.core.reader.PageTurn
import com.itexpert120.yomu.data.books.ChapterReadState
import com.itexpert120.yomu.data.books.ChapterReading
import com.itexpert120.yomu.data.fonts.FontRepository
import com.itexpert120.yomu.data.reader.RecentBookSearches
import com.itexpert120.yomu.data.settings.ReaderSettingsRepository
import com.itexpert120.yomu.feature.annotations.AnnotationTransfer
import com.itexpert120.yomu.feature.annotations.AnnotationTransferState
import com.itexpert120.yomu.feature.annotations.BookAnnotationsTransferPort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class ReaderUiState(
    val experience: ReadingExperienceState = ReadingExperienceState(),
    val chrome: ReaderChromeState = ReaderChromeState(),
    val customThemes: List<CustomReaderTheme> = emptyList(),
    val installedFonts: List<CustomFontRef> = emptyList(),
    /** Which chapters are read, for the Browse sheet's contents. */
    val chapterReads: ChapterReadState = ChapterReadState.Empty,
    /** Export / import of the book's highlights and notes (Browse → Highlights). */
    val annotationTransfer: AnnotationTransferState = AnnotationTransferState(),
    val recentSearches: List<String> = emptyList(),
) {
    /** Whether hardware keys reach the page: nothing is open over it. */
    val pageTakesKeys: Boolean
        get() = with(experience) { !loading && !failed && lookup == null && footnoteHtml == null && editingHighlight == null && viewedImage == null } &&
            with(chrome) { !menuOpen && !displaySheetVisible && !customThemeSheetVisible && browseTab == null && !searchSheetVisible } &&
            with(annotationTransfer) { !choosingFormat && importing == null }
}

@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    experienceFactory: ReadingExperienceFactory,
    private val settingsRepository: ReaderSettingsRepository,
    fonts: FontRepository,
    chapterReading: ChapterReading,
    annotationPort: BookAnnotationsTransferPort,
    private val recentSearches: RecentBookSearches,
) : ViewModel() {
    private val bookId = BookId(requireNotNull(savedStateHandle["bookId"]))
    private val readingExperience = experienceFactory.create(
        bookId = bookId,
        initialLocatorJson = savedStateHandle["locator"],
        ownerScope = viewModelScope,
    )

    private val _state = MutableStateFlow(ReaderUiState())
    val state: StateFlow<ReaderUiState> = _state.asStateFlow()

    /** The book's highlights as files; its share sheets are started by the route. */
    val annotations = AnnotationTransfer(bookId, annotationPort, viewModelScope)

    init {
        viewModelScope.launch {
            fonts.installed.collect { list -> _state.update { it.copy(installedFonts = list) } }
        }
        viewModelScope.launch {
            chapterReading.observe(bookId).collect { reads -> _state.update { it.copy(chapterReads = reads) } }
        }
        viewModelScope.launch {
            settingsRepository.customThemes.collect { themes ->
                _state.update { it.copy(customThemes = themes) }
            }
        }
        viewModelScope.launch {
            recentSearches.terms.collect { terms -> _state.update { it.copy(recentSearches = terms) } }
        }
        viewModelScope.launch {
            annotations.state.collect { transfer -> _state.update { it.copy(annotationTransfer = transfer) } }
        }
        viewModelScope.launch {
            readingExperience.state.collect { experience ->
                _state.update { it.copy(experience = experience) }
            }
        }
        viewModelScope.launch {
            readingExperience.events.collect { event ->
                when (event) {
                    ReadingExperienceEvent.ToggleChrome -> onAction(ReaderAction.ToggleChrome)
                    ReadingExperienceEvent.HideControls -> onAction(ReaderAction.HideControls)
                    is ReadingExperienceEvent.SearchInBook -> onAction(ReaderAction.SearchInBook(event.text))
                }
            }
        }
        readingExperience.start()
    }

    fun onAction(action: ReaderAction) {
        val before = _state.value.chrome.controlsVisible
        _state.update { it.copy(chrome = reduceChrome(it.chrome, action)) }
        val after = _state.value.chrome.controlsVisible
        if (after != before) readingExperience.setControlsShown(after)
        when (action) {
            ReaderAction.SubmitSearch -> recentSearches.add(_state.value.experience.searchQuery)
            is ReaderAction.SearchInBook -> recentSearches.add(action.text)
            else -> Unit
        }
        when (action) {
            is ReaderAction.ApplyCustomTheme -> applyCustomTheme(action.theme)
            is ReaderAction.SaveCustomTheme -> saveCustomTheme(action.name)
            is ReaderAction.DeleteCustomTheme -> viewModelScope.launch { settingsRepository.deleteCustomTheme(action.id) }
            is ReaderAction.Annotations -> annotations.onAction(action.action)
            else -> action.toExperienceAction()?.let(readingExperience::dispatch)
        }
    }

    /**
     * A page turn by a hardware key. Answers at once, as the key goes elsewhere when it isn't taken.
     * With the controls over the page it only puts them away, as a tap or a swipe does.
     */
    fun turnPage(turn: PageTurn): Boolean {
        val now = _state.value
        if (!now.pageTakesKeys) return false
        if (!now.chrome.controlsVisible) return readingExperience.turnPage(turn)
        onAction(ReaderAction.HideControls)
        return true
    }

    /** The reader is in the foreground: reading time may accrue (once the page is ready). */
    fun onReadingResumed() = readingExperience.dispatch(ReadingExperienceAction.Resume)

    /** The reader left the foreground: bank the reading session and save the position. */
    fun onReadingPaused() = readingExperience.dispatch(ReadingExperienceAction.Pause)

    private fun applyCustomTheme(theme: CustomReaderTheme) {
        onAction(
            ReaderAction.UpdateSettings(
                state.value.experience.settings.copy(
                    theme = ReaderThemeMode.Custom,
                    customBackground = theme.background,
                    customText = theme.text,
                ),
            ),
        )
    }

    private fun saveCustomTheme(name: String) {
        val settings = state.value.experience.settings
        val theme = CustomReaderTheme(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Custom" },
            background = settings.backgroundArgb,
            text = settings.textArgb,
        )
        viewModelScope.launch { settingsRepository.saveCustomTheme(theme) }
    }

    override fun onCleared() {
        readingExperience.close()
    }
}
