package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatesTest {

    @Test
    fun `кнопка вчера уводит сегодня на день назад`() {
        assertEquals("2026-10-28", Dates.previousOrToday(date = "2026-10-29", today = "2026-10-29"))
    }

    @Test
    fun `кнопка сегодня возвращает любую другую дату к сегодня`() {
        assertEquals("2026-10-29", Dates.previousOrToday(date = "2026-10-20", today = "2026-10-29"))
    }

    @Test
    fun `сдвиг вчерашней даты снова даёт сегодня`() {
        val yesterday = Dates.previousOrToday(date = "2026-10-29", today = "2026-10-29")

        assertEquals("2026-10-29", Dates.previousOrToday(date = yesterday, today = "2026-10-29"))
    }

    @Test
    fun `сдвиг переходит через границу месяца и года`() {
        assertEquals("2026-10-31", Dates.plusDays("2026-11-01", -1))
        assertEquals("2027-01-01", Dates.plusDays("2026-12-31", 1))
        assertNull(Dates.plusDays("31.12.2026", 1))
    }

    @Test
    fun `календарь получает полдень UTC и возвращает ту же дату`() {
        val millis = Dates.toEpochMillis("2026-10-29")

        assertEquals("2026-10-29", Dates.fromEpochMillis(millis!!))
    }

    @Test
    fun `невалидная дата не превращается в миллисекунды`() {
        assertNull(Dates.toEpochMillis("2026-13-40"))
    }
}
