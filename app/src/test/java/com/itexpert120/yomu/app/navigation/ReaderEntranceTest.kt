package com.itexpert120.yomu.app.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderEntranceTest {
    @Test
    fun `a book opens from its cover on Home and on its own page`() {
        assertTrue(opensFromCover(toReader = true, fromLibrary = true, fromBook = false))
        assertTrue(opensFromCover(toReader = true, fromLibrary = false, fromBook = true))
    }

    @Test
    fun `other moves keep the push`() {
        assertFalse(opensFromCover(toReader = false, fromLibrary = true, fromBook = false))
        assertFalse(opensFromCover(toReader = false, fromLibrary = false, fromBook = true))
        assertFalse(opensFromCover(toReader = true, fromLibrary = false, fromBook = false))
    }
}
