package com.itexpert120.yomu.feature.reader

import com.itexpert120.yomu.core.model.ReaderPageTurn
import com.itexpert120.yomu.core.model.ReaderSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SpacingPresetTest {
    @Test
    fun `each ready spacing is recognised once applied`() {
        listOf(SpacingPreset.Tight, SpacingPreset.Normal, SpacingPreset.Open).forEach {
            assertEquals(it, SpacingPreset.of(it.applyTo(ReaderSettings(lineHeight = 2f))))
        }
    }

    @Test
    fun `any other spacing is custom`() {
        assertEquals(SpacingPreset.Custom, SpacingPreset.of(ReaderSettings(lineHeight = 2f)))
    }

    @Test
    fun `the page turn goes by the old curl switch until one is chosen`() {
        assertEquals(ReaderPageTurn.Curl, ReaderSettings().turn)
        assertEquals(ReaderPageTurn.Slide, ReaderSettings(pageCurl = false).turn)
        assertEquals(ReaderPageTurn.None, ReaderSettings(pageCurl = false, pageTurn = ReaderPageTurn.None).turn)
    }
}
