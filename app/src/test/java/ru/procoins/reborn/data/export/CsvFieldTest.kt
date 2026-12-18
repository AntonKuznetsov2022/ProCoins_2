package ru.procoins.reborn.data.export

import org.junit.Assert.assertEquals
import org.junit.Test

/** Поле CSV: точка с запятой, кавычка и перевод строки не должны рвать колонки. */
class CsvFieldTest {

    @Test
    fun `простой текст остаётся как есть`() {
        assertEquals("Продукты", "Продукты".toCsvField())
    }

    @Test
    fun `точка с запятой оборачивает поле в кавычки`() {
        assertEquals("\"хлеб; молоко\"", "хлеб; молоко".toCsvField())
    }

    @Test
    fun `кавычка удваивается и поле оборачивается`() {
        assertEquals("\"он сказал \"\"да\"\"\"", "он сказал \"да\"".toCsvField())
    }

    @Test
    fun `перевод строки остаётся внутри кавычек`() {
        assertEquals("\"первая\nвторая\"", "первая\nвторая".toCsvField())
    }
}
