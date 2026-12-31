package ru.procoins.reborn.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.model.MonthKey

/**
 * Лента месяцев «Операций»: индекс и месяц взаимно обратны, края диапазона прижимаются, год
 * подписан только у месяцев другого года, свайп по карточке перелистывает месяц и игнорирует
 * короткое касание.
 */
class MonthStripTest {

    @Test
    fun `крайние месяцы ленты`() {
        assertEquals(0, monthStripIndex(MonthKey("1800-01")))
        assertEquals(MonthKey("1800-01"), monthStripMonth(0))
        assertEquals(MONTH_STRIP_COUNT - 1, monthStripIndex(MonthKey("2299-12")))
        assertEquals(MonthKey("2299-12"), monthStripMonth(MONTH_STRIP_COUNT - 1))
    }

    @Test
    fun `индекс и месяц взаимно обратны`() {
        listOf("1999-03", "2026-12", "2027-01", "2100-06").forEach { raw ->
            val month = MonthKey(raw)
            assertEquals(month, monthStripMonth(monthStripIndex(month)))
        }
    }

    @Test
    fun `месяц вне диапазона прижимается к краю`() {
        assertEquals(0, monthStripIndex(MonthKey("1799-12")))
        assertEquals(MONTH_STRIP_COUNT - 1, monthStripIndex(MonthKey("2300-01")))
    }

    @Test
    fun `год подписан только у месяцев другого года`() {
        val centered = MonthKey("2026-12")
        assertFalse(monthStripShowsYear(MonthKey("2026-11"), centered))
        assertFalse(monthStripShowsYear(centered, centered))
        assertTrue(monthStripShowsYear(MonthKey("2027-01"), centered))
        assertTrue(monthStripShowsYear(MonthKey("2025-12"), centered))
    }

    @Test
    fun `свайп перелистывает месяц по направлению`() {
        assertEquals(HorizontalSwipeDirection.Previous, horizontalSwipeDirection(80f, 48f))
        assertEquals(HorizontalSwipeDirection.Next, horizontalSwipeDirection(-80f, 48f))
    }

    @Test
    fun `короткий сдвиг месяц не меняет`() {
        assertNull(horizontalSwipeDirection(47f, 48f))
        assertNull(horizontalSwipeDirection(-47f, 48f))
        assertNull(horizontalSwipeDirection(0f, 48f))
    }

    @Test
    fun `направление перелистывания месяца по порядку`() {
        assertTrue(monthSlideForward(MonthKey("2026-12"), MonthKey("2027-01")))
        assertFalse(monthSlideForward(MonthKey("2027-01"), MonthKey("2026-12")))
        assertFalse(monthSlideForward(MonthKey("2026-12"), MonthKey("2026-12")))
    }

    @Test
    fun `порог включительно перелистывает`() {
        assertEquals(HorizontalSwipeDirection.Previous, horizontalSwipeDirection(48f, 48f))
        assertEquals(HorizontalSwipeDirection.Next, horizontalSwipeDirection(-48f, 48f))
    }
}
