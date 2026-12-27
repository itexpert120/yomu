package com.itexpert120.yomu.feature.library

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortTitleTest {
    @Test
    fun `a subtitle is left off`() {
        assertEquals("Moby Dick", titleWithoutSubtitle("Moby Dick; Or, The Whale"))
        assertEquals("Frankenstein", titleWithoutSubtitle("Frankenstein; or, the modern prometheus"))
        assertEquals("Sapiens", titleWithoutSubtitle("Sapiens: A Brief History of Humankind"))
    }

    @Test
    fun `a colon inside a name stays`() {
        assertEquals("11:59", titleWithoutSubtitle("11:59"))
        assertEquals("Re:Zero", titleWithoutSubtitle("Re:Zero"))
        assertEquals("Emma", titleWithoutSubtitle("Emma"))
    }
}
