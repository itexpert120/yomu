package com.itexpert120.yomu.core.designsystem

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalTime
import java.util.Locale

class YomuClockTest {
    private val default = Locale.getDefault()

    @Before
    fun english() = Locale.setDefault(Locale.US)

    @After
    fun restore() = Locale.setDefault(default)

    private fun range(from: String, to: String, hours24: Boolean) = yomuClockRange(LocalTime.parse(from), LocalTime.parse(to), hours24)

    @Test
    fun `a range names its half of the day once`() {
        assertEquals("8:12 – 8:44 PM", range("20:12", "20:44", false))
        assertEquals("11:50 AM – 12:10 PM", range("11:50", "12:10", false))
        assertEquals("20:12 – 20:44", range("20:12", "20:44", true))
    }

    @Test
    fun `a range past midnight keeps both halves`() {
        assertEquals("11:50 PM – 12:10 AM", range("23:50", "00:10", false))
    }

    @Test
    fun `a session within one minute is one time`() {
        assertEquals("12:27 AM", range("00:27:05", "00:27:40", false))
        assertEquals("00:27", range("00:27:05", "00:27:40", true))
    }

    @Test
    fun `an hour follows the clock`() {
        assertEquals("9 PM", yomuClockHour(21, false))
        assertEquals("21:00", yomuClockHour(21, true))
    }
}
