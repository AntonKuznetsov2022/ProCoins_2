package ru.procoins.reborn.ui.screens.analytics

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.procoins.reborn.domain.model.MonthKey
import java.time.LocalDate
import java.time.YearMonth

class AnalyticsPeriodTest {

    @Test
    fun `три месяца это первый квартал, а не последние три месяца`() {
        val range = AnalyticsPeriod.Quarter.rangeIn(2026)

        assertEquals(LocalDate.of(2026, 1, 1), range.from)
        assertEquals(LocalDate.of(2026, 3, 31), range.to)
        assertEquals(
            listOf(YearMonth.of(2026, 1), YearMonth.of(2026, 2), YearMonth.of(2026, 3)),
            range.months,
        )
    }

    @Test
    fun `все календарные периоды заканчиваются внутри своего отрезка года`() {
        assertEquals(LocalDate.of(2026, 6, 30), AnalyticsPeriod.Half.rangeIn(2026).to)
        assertEquals(LocalDate.of(2026, 9, 30), AnalyticsPeriod.NineMonths.rangeIn(2026).to)
        assertEquals(LocalDate.of(2026, 12, 31), AnalyticsPeriod.Year.rangeIn(2026).to)
    }

    @Test
    fun `произвольный диапазон даёт месяцы от начала до конца`() {
        val range = AnalyticsRange(
            from = LocalDate.of(2026, 3, 15),
            to = LocalDate.of(2026, 5, 10),
        )

        assertEquals(
            listOf(YearMonth.of(2026, 3), YearMonth.of(2026, 4), YearMonth.of(2026, 5)),
            range.months,
        )
    }

    @Test
    fun `тап по столбцу месяца выбирает месяц целиком`() {
        val range = monthRange(MonthKey("2026-02"))

        assertEquals(LocalDate.of(2026, 2, 1), range.from)
        assertEquals(LocalDate.of(2026, 2, 28), range.to)
        assertEquals(listOf(YearMonth.of(2026, 2)), range.months)
    }
}
