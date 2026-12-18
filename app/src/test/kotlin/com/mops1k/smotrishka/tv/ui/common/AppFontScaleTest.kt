package com.mops1k.smotrishka.tv.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class AppFontScaleTest {

    @Test
    fun `пользовательский масштаб умножается на системный`() {
        assertEquals(1.3f * 1.15f, effectiveFontScale(systemScale = 1.3f, appScale = 1.15f), 0.0001f)
    }

    @Test
    fun `без пользовательского масштаба остаётся системный`() {
        assertEquals(1.3f, effectiveFontScale(systemScale = 1.3f, appScale = 1f), 0.0001f)
    }
}
