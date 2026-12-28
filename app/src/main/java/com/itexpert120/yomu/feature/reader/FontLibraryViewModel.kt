package com.itexpert120.yomu.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itexpert120.yomu.core.model.CuratedFont
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.data.fonts.FontRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class FontLibraryUiState(
    val installedFonts: List<CustomFontRef> = emptyList(),
    // Families currently downloading, so the screen can show per-font progress.
    val downloadingFonts: Set<String> = emptySet(),
    val error: String? = null,
    // The full searchable Google Fonts catalog (bundled).
    val catalog: List<CuratedFont> = emptyList(),
)

/** Add/remove reading fonts from the bundled Google Fonts catalog. A dedicated screen (not a
 *  bottom sheet) — Material3's ModalBottomSheet resizes its own Dialog window under the keyboard,
 *  which fought the search field here badly enough to warrant a real destination instead. */
@HiltViewModel
class FontLibraryViewModel @Inject constructor(
    private val fonts: FontRepository,
) : ViewModel() {

    private val downloadingFonts = MutableStateFlow<Set<String>>(emptySet())
    private val error = MutableStateFlow<String?>(null)
    private val catalog = MutableStateFlow<List<CuratedFont>>(emptyList())

    init {
        viewModelScope.launch { catalog.value = fonts.catalog() }
    }

    val state: StateFlow<FontLibraryUiState> = combine(
        fonts.installed,
        downloadingFonts,
        error,
        catalog,
    ) { installed, downloading, err, cat ->
        FontLibraryUiState(installed, downloading, err, cat)
        // Yours are there from the first frame: arriving later, they would land above what is on screen.
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FontLibraryUiState(installedFonts = fonts.installedNow.value))

    /** The few letters that show [family]'s name in its own face. */
    suspend fun preview(family: String): File? = fonts.preview(family)

    /** Downloads a Google Font family and registers it; surfaces an error on failure. */
    fun onInstallFont(family: String) {
        if (family in downloadingFonts.value) return
        viewModelScope.launch {
            error.value = null
            downloadingFonts.update { it + family }
            val result = fonts.install(family)
            downloadingFonts.update { it - family }
            if (result.isFailure) error.value = "Couldn’t download $family. Check your connection."
        }
    }

    /** Removes an installed custom font; if it was the selected default, reverts to the bundled font. */
    fun onRemoveFont(family: String) {
        viewModelScope.launch {
            try {
                fonts.remove(family)
                error.value = null
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error.value = "Couldn't finish removing $family. Retry removal to repair it."
            }
        }
    }
}
