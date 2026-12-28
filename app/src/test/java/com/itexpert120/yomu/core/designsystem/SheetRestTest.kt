package com.itexpert120.yomu.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

class SheetRestTest {
    @Test
    fun `a sheet let go rests at the nearer height`() {
        assertEquals(SheetRest.Rest, sheetRest(500f, 0f, 480f, 700f))
        assertEquals(SheetRest.Tall, sheetRest(600f, 0f, 480f, 700f))
        assertEquals(SheetRest.Tall, sheetRest(500f, 800f, 480f, 700f))
    }

    @Test
    fun `under 62 percent of its resting height it goes away`() {
        assertEquals(SheetRest.Rest, sheetRest(300f, 0f, 480f, 700f))
        assertEquals(SheetRest.Away, sheetRest(290f, 0f, 480f, 700f))
        assertEquals(SheetRest.Away, sheetRest(480f, -1200f, 480f, null))
    }

    @Test
    fun `a sheet of one height never goes tall`() {
        assertEquals(SheetRest.Rest, sheetRest(600f, 2000f, 480f, null))
    }
}
