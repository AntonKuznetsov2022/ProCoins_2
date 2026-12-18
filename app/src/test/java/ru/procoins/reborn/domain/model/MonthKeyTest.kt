package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthKeyTest {

    @Test
    fun `ключ месяца разбирает год и месяц`() {
        val actual = MonthKey("2026-10")

        assertEquals(2026, actual.year)
        assertEquals(10, actual.month)
    }

    @Test
    fun `of(date) берёт первые семь символов ISO-даты`() {
        val actual = MonthKey.of("2026-10-24")

        assertEquals(MonthKey("2026-10"), actual)
    }

    @Test
    fun `of(date) возвращает null для строки без месяца`() {
        val actual = MonthKey.of("24.10.2026")

        assertNull(actual)
    }

    @Test
    fun `previous переходит через границу года`() {
        val actual = MonthKey("2026-01").previous()

        assertEquals(MonthKey("2025-12"), actual)
    }

    @Test
    fun `next переходит через границу года`() {
        val actual = MonthKey("2026-12").next()

        assertEquals(MonthKey("2027-01"), actual)
    }

    @Test
    fun `of(YearMonth) и of(LocalDate) дают один ключ`() {
        val expected = MonthKey("2026-10")

        assertEquals(expected, MonthKey.of(YearMonth.of(2026, 10)))
        assertEquals(expected, MonthKey.of(LocalDate.of(2026, 10, 24)))
    }

    @Test
    fun `current возвращает текущий месяц`() {
        val actual = MonthKey.current()

        assertEquals(MonthKey.of(YearMonth.now()), actual)
    }

    @Test
    fun `некорректный формат падает при создании`() {
        assertThrows(IllegalArgumentException::class.java) { MonthKey("2026-13") }
        assertThrows(IllegalArgumentException::class.java) { MonthKey("октябрь") }
    }
}
