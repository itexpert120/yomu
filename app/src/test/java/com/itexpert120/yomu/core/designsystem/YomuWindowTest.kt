package com.itexpert120.yomu.core.designsystem

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class YomuWindowTest {
    @Test
    fun widthClassesMatchMaterialBreakpoints() {
        assertEquals(YomuWidthClass.Compact, YomuWidthClass.fromWidth(599.dp))
        assertEquals(YomuWidthClass.Medium, YomuWidthClass.fromWidth(600.dp))
        assertEquals(YomuWidthClass.Expanded, YomuWidthClass.fromWidth(840.dp))
        assertEquals(YomuWidthClass.Large, YomuWidthClass.fromWidth(1200.dp))
        assertEquals(16.dp, YomuWidthClass.Compact.margin)
        assertEquals(24.dp, YomuWidthClass.Medium.margin)
    }
}
