package ru.procoins.reborn.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test

/** Доля категории в процентах для экрана аналитики: округление, а не отбрасывание. */
class SharePercentTest {

    @Test
    fun `доля округляется до ближайшего целого`() {
        assertEquals(41, sharePercent(0.4088f))
        assertEquals(28, sharePercent(0.2836f))
        assertEquals(21, sharePercent(0.2127f))
    }

    @Test
    fun `почти целая доля не превращается в девяносто девять`() {
        assertEquals(100, sharePercent(0.999f))
        assertEquals(1, sharePercent(0.005f))
    }

    @Test
    fun `нулевая и мизерная доли дают ноль`() {
        assertEquals(0, sharePercent(0f))
        assertEquals(0, sharePercent(0.004f))
    }
}
