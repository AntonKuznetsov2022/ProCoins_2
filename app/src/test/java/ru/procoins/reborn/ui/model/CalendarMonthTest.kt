package ru.procoins.reborn.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.ui.format.calendarAmount
import java.time.LocalDate

/** Календарь месяца: сетка пн–вс, суммы дня и сравнение для рамки клетки. */
class CalendarMonthTest {

    @Test
    fun `сетка начинается с понедельника и добивается пустыми клетками`() {
        // 1 декабря 2026 — вторник: одна пустая клетка в начале, 31 день, 5 недель.
        val calendar = calendarMonth(MonthKey("2026-12"), emptyList(), LocalDate.of(2026, 12, 14))

        assertEquals(5, calendar.weeks.size)
        assertTrue(calendar.weeks.all { it.days.size == 7 })
        assertNull(calendar.weeks.first().days.first())
        assertNull(calendar.weeks.last().days.last())
        val days = calendar.weeks.flatMap { it.days }.filterNotNull()
        assertEquals((1..31).toList(), days.map(CalendarDayUi::dayOfMonth))
        assertEquals("2026-12-01", days.first().date)
        assertEquals("2026-12-31", days.last().date)

        // 1 февраля 2027 — понедельник, 28 дней: ровно четыре недели без пустых клеток.
        val february = calendarMonth(MonthKey("2027-02"), emptyList(), LocalDate.of(2027, 2, 1))
        assertEquals(4, february.weeks.size)
        assertTrue(february.weeks.flatMap { it.days }.all { it != null })
    }

    @Test
    fun `итоги дня, рамка по сравнению и отметка сегодня`() {
        val groups = listOf(
            group("2026-12-08", income = 500.0, expense = 0.0),
            group("2026-12-09", income = 0.0, expense = 147.0),
            group("2026-12-11", income = 62.0, expense = 62.0),
            group("2026-11-30", income = 10.0, expense = 0.0),
        )
        val calendar = calendarMonth(MonthKey("2026-12"), groups, LocalDate.of(2026, 12, 14))
        val days = calendar.weeks.flatMap { it.days }.filterNotNull().associateBy(CalendarDayUi::dayOfMonth)

        assertEquals(500.0, days.getValue(8).income, DELTA)
        assertEquals(CalendarDayBalance.Income, days.getValue(8).balance)
        assertEquals(147.0, days.getValue(9).expense, DELTA)
        assertEquals(CalendarDayBalance.Expense, days.getValue(9).balance)
        assertEquals(CalendarDayBalance.Even, days.getValue(11).balance)
        assertEquals(0.0, days.getValue(10).income, DELTA)
        assertEquals(0.0, days.getValue(10).expense, DELTA)
        assertEquals(CalendarDayBalance.Even, days.getValue(10).balance)
        assertFalse(days.getValue(10).hasAmounts)
        assertTrue(days.getValue(8).hasAmounts)
        assertTrue(days.getValue(9).hasAmounts)
        assertEquals("2026-12-14", days.values.single(CalendarDayUi::isToday).date)
    }

    @Test
    fun `дневная группа находится по выбранной дате`() {
        val groups = listOf(
            group("2026-12-08", income = 500.0, expense = 0.0),
            group("2026-12-09", income = 0.0, expense = 147.0),
        )

        assertEquals(groups[1], calendarDayGroup(groups, "2026-12-09"))
        assertNull(calendarDayGroup(groups, "2026-12-10"))
        assertNull(calendarDayGroup(groups, null))
    }

    @Test
    fun `сумма клетки округляется и сокращается, не упираясь в рамку`() {
        assertEquals("0 ₽", calendarAmount(0.0, "тыс", "млн"))
        assertEquals("187 ₽", calendarAmount(186.93, "тыс", "млн"))
        assertEquals("8\u00A0999 ₽", calendarAmount(8_999.0, "тыс", "млн"))
        assertEquals("9\u200Aтыс₽", calendarAmount(9_000.0, "тыс", "млн"))
        assertEquals("10,3\u200Aтыс₽", calendarAmount(10_300.0, "тыс", "млн"))
        assertEquals("99,9\u200Aтыс₽", calendarAmount(99_949.0, "тыс", "млн"))
        assertEquals("100\u200Aтыс₽", calendarAmount(99_950.0, "тыс", "млн"))
        assertEquals("195\u200Aтыс₽", calendarAmount(194_911.4, "тыс", "млн"))
        assertEquals("999\u200Aтыс₽", calendarAmount(999_499.0, "тыс", "млн"))
        assertEquals("1\u200Aмлн₽", calendarAmount(999_500.0, "тыс", "млн"))
        assertEquals("1,2\u200Aмлн₽", calendarAmount(1_200_000.0, "тыс", "млн"))
    }

    @Test
    fun `неделя календаря требует ровно семь клеток`() {
        assertThrows(IllegalArgumentException::class.java) {
            CalendarWeekUi(listOf(null, null))
        }
    }

    private fun group(date: String, income: Double, expense: Double) =
        DayGroupUi(date, income, expense, emptyList())

    private companion object {
        const val DELTA = 0.0001
    }
}
