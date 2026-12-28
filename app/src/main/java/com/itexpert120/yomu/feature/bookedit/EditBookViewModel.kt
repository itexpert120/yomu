package com.itexpert120.yomu.feature.bookedit

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itexpert120.yomu.app.di.ApplicationScope
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.BookSeries
import com.itexpert120.yomu.core.storage.BookFiles
import com.itexpert120.yomu.data.books.BookRepository
import com.itexpert120.yomu.data.books.SeriesEdit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import javax.inject.Inject

data class EditBookUiState(
    val loaded: Boolean = false,
    val available: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
    val title: String = "",
    val subtitle: String = "",
    val author: String = "",
    val series: String = "",
    val seriesNumber: String = "",
    // As it was when the page opened.
    val savedSeries: BookSeries? = null,
    val description: String = "",
    val coverImagePath: String? = null,
    // The fields as they were when the page opened, or last saved.
    val opened: List<String?> = emptyList(),
) {
    val fields: List<String?> get() = listOf(title, subtitle, author, series, seriesNumber, description, coverImagePath)

    /** Leaving now would lose something. */
    val unsaved: Boolean get() = editable && opened != fields

    val editable: Boolean get() = loaded && available && !busy && !saved

    /** Something is in the number field that isn't a number. */
    val numberInvalid: Boolean get() = series.isNotBlank() && seriesNumber.isNotBlank() && BookSeries.parseNumber(seriesNumber) == null

    val canSave: Boolean get() = editable && title.isNotBlank() && !numberInvalid

    /** What to store as the series, or null when it wasn't touched. */
    val seriesEdit: SeriesEdit?
        get() {
            val edited = series.trim().takeIf { it.isNotEmpty() }?.let { BookSeries(it, BookSeries.parseNumber(seriesNumber)) }
            return SeriesEdit(edited).takeIf { edited != savedSeries }
        }
}

@HiltViewModel
class EditBookViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    repository: BookRepository,
    private val bookFiles: BookFiles,
    @ApplicationScope applicationScope: CoroutineScope,
) : ViewModel() {
    private val bookId: String = requireNotNull(savedStateHandle["bookId"])
    private val editor = BookEditor(
        viewModelScope,
        applicationScope,
        load = { repository.observeBook(BookId(bookId)).first() },
        commit = { s ->
            repository.updateMetadata(
                BookId(bookId),
                s.title.ifBlank { "Untitled" },
                s.subtitle.ifBlank { null },
                s.author.ifBlank { "Unknown author" },
                s.description.ifBlank { null },
                s.coverImagePath,
                s.seriesEdit,
            )
        },
        deleteCover = bookFiles::deleteCover,
    )
    val state = editor.state
    fun onTitleChange(value: String) = editor.edit { it.copy(title = value) }
    fun onSubtitleChange(value: String) = editor.edit { it.copy(subtitle = value) }
    fun onAuthorChange(value: String) = editor.edit { it.copy(author = value) }
    fun onSeriesChange(value: String) = editor.edit { it.copy(series = value) }
    fun onSeriesNumberChange(value: String) = editor.edit { it.copy(seriesNumber = value) }
    fun onDescriptionChange(value: String) = editor.edit { it.copy(description = value) }
    fun onCoverPicked(uri: Uri, stamp: Long) {
        editor.pickCover { bookFiles.stageCover(bookId, uri, stamp).path }
    }
    fun save() {
        editor.save()
    }
    override fun onCleared() {
        editor.close()
    }
}
