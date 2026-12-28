package com.itexpert120.yomu.feature.bookedit

import com.itexpert120.yomu.core.model.BookSeries
import com.itexpert120.yomu.data.books.SeriesEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesEditTest {
    private val stored = EditBookUiState(
        loaded = true,
        available = true,
        title = "Title",
        series = "Harbour Tales",
        seriesNumber = "2",
        savedSeries = BookSeries("Harbour Tales", 2.0),
    )

    @Test
    fun onlyAChangeIsAnEdit() {
        assertNull(stored.seriesEdit)
        assertNull(stored.copy(series = " Harbour Tales ", seriesNumber = "2.0").seriesEdit)
        assertNull(EditBookUiState().seriesEdit)
        assertEquals(SeriesEdit(BookSeries("Harbour Tales", 1.5)), stored.copy(seriesNumber = "1,5").seriesEdit)
        assertEquals(SeriesEdit(BookSeries("Harbour Tales")), stored.copy(seriesNumber = "").seriesEdit)
        // Without a name the number goes too.
        assertEquals(SeriesEdit(null), stored.copy(series = " ").seriesEdit)
    }

    @Test
    fun aNumberThatIsntOneBlocksSaving() {
        assertTrue(stored.canSave)
        assertFalse(stored.copy(seriesNumber = "two").canSave)
        assertTrue(stored.copy(series = "", seriesNumber = "two").canSave)
    }
}
