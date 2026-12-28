package com.itexpert120.yomu.feature.reader

import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_PAGE_DOWN
import android.view.KeyEvent.KEYCODE_PAGE_UP
import android.view.KeyEvent.KEYCODE_SPACE
import android.view.KeyEvent.KEYCODE_VOLUME_DOWN
import android.view.KeyEvent.KEYCODE_VOLUME_UP
import com.itexpert120.yomu.core.reader.PageTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageKeysTest {
    private val turns = mutableListOf<PageTurn>()
    private var volume = false
    private var playing = false
    private var focused = false
    private var takes = true
    private val keys = PageKeys({ volume }, { playing }, { focused }) {
        if (takes) turns += it
        takes
    }

    private fun press(keyCode: Int, shift: Boolean = false): Boolean {
        val down = keys.onKey(keyCode, down = true, shift = shift)
        assertEquals("press and release go the same way", down, keys.onKey(keyCode, down = false, shift = shift))
        return down
    }

    @Test
    fun `each key asks for its turn`() {
        press(KEYCODE_PAGE_DOWN)
        press(KEYCODE_PAGE_UP)
        press(KEYCODE_DPAD_LEFT)
        press(KEYCODE_DPAD_RIGHT)
        press(KEYCODE_SPACE)
        press(KEYCODE_SPACE, shift = true)
        assertEquals(listOf(PageTurn.Next, PageTurn.Previous, PageTurn.Left, PageTurn.Right, PageTurn.Next, PageTurn.Previous), turns)
        assertFalse(press(KEYCODE_DPAD_DOWN))
    }

    @Test
    fun `volume keys turn pages only when switched on and nothing plays`() {
        assertFalse(press(KEYCODE_VOLUME_DOWN))
        volume = true
        assertTrue(press(KEYCODE_VOLUME_DOWN))
        assertTrue(press(KEYCODE_VOLUME_UP))
        playing = true
        assertFalse(press(KEYCODE_VOLUME_DOWN))
        assertEquals(listOf(PageTurn.Next, PageTurn.Previous), turns)
    }

    @Test
    fun `a held key turns one page and is used up whole`() {
        volume = true
        assertTrue(keys.onKey(KEYCODE_VOLUME_DOWN, down = true))
        // Audio starting mid-press doesn't hand the rest of the press to the volume.
        playing = true
        repeat(20) { assertTrue(keys.onKey(KEYCODE_VOLUME_DOWN, down = true, repeat = it + 1)) }
        assertTrue(keys.onKey(KEYCODE_VOLUME_DOWN, down = false))
        assertEquals(1, turns.size)
    }

    @Test
    fun `a page that can't turn leaves the key alone`() {
        takes = false
        volume = true
        assertFalse(press(KEYCODE_VOLUME_DOWN))
        assertFalse(press(KEYCODE_SPACE))
        assertFalse(keys.onKey(KEYCODE_SPACE, down = true, repeat = 1))
    }

    @Test
    fun `shortcuts and a focused control keep their keys`() {
        assertFalse(keys.onKey(KEYCODE_DPAD_LEFT, down = true, modified = true))
        focused = true
        assertFalse(press(KEYCODE_SPACE))
        assertFalse(press(KEYCODE_DPAD_RIGHT))
        assertTrue(press(KEYCODE_PAGE_DOWN))
    }
}
