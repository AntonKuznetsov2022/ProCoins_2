package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {

    @Test
    fun `рублёвая операция не пересчитывается по курсу`() {
        val inputTransaction = transaction(amount = 1500.0, currency = "RUB", amountRub = 0.0)
        val inputRates = mapOf("RUB" to 1.0, "USD" to 90.0)

        val actual = Money.rubAmount(inputTransaction, inputRates)

        assertEquals(1500.0, actual, DELTA)
    }

    @Test
    fun `сохранённая сервером рублёвая сумма приоритетнее курса`() {
        val inputTransaction = transaction(amount = 10.0, currency = "USD", amountRub = 950.0)
        val inputRates = mapOf("USD" to 100.0)

        val actual = Money.rubAmount(inputTransaction, inputRates)

        assertEquals(950.0, actual, DELTA)
    }

    @Test
    fun `без сохранённой рублёвой суммы применяется курс из кэша`() {
        val inputTransaction = transaction(amount = 10.0, currency = "USD", amountRub = 0.0)
        val inputRates = mapOf("USD" to 100.0)

        val actual = Money.rubAmount(inputTransaction, inputRates)

        assertEquals(1000.0, actual, DELTA)
    }

    @Test
    fun `курсы для расчётов дополняются базой`() {
        val actual = Money.completeRates(mapOf("USD" to 90.0))

        assertEquals(mapOf("USD" to 90.0, "RUB" to 1.0), actual)
    }

    @Test
    fun `курсы для расчётов без кэша содержат только базу`() {
        val actual = Money.completeRates(null)

        assertEquals(mapOf(Money.BASE_CURRENCY to 1.0), actual)
    }

    @Test
    fun `курсы для расчётов перезаписывают базу кэша`() {
        val actual = Money.completeRates(mapOf("RUB" to 7.0, "USD" to 90.0))

        assertEquals(mapOf("RUB" to 1.0, "USD" to 90.0), actual)
    }

    @Test
    fun `формат группирует тысячи и печатает копейки`() {
        val actual = Money.format(1234.5)

        assertEquals("1\u00A0234,50 ₽", actual)
    }

    @Test
    fun `формат без копеек не добавляет запятую`() {
        val actual = Money.format(700.0)

        assertEquals("700 ₽", actual)
    }

    @Test
    fun `отрицательная погрешность double печатается как ноль без минуса`() {
        val actual = Money.format(-1e-14)

        assertEquals("0 ₽", actual)
    }

    @Test
    fun `отрицательный ноль печатается без минуса`() {
        val actual = Money.format(-0.0)

        assertEquals("0 ₽", actual)
    }

    @Test
    fun `отрицательная сумма сохраняет минус`() {
        val actual = Money.format(-1234.5)

        assertEquals("\u22121\u00A0234,50 ₽", actual)
    }

    @Test
    fun `неизвестная валюта печатается кодом`() {
        val actual = Money.symbol("CHF")

        assertEquals("CHF", actual)
    }

    private companion object {
        const val DELTA = 0.0001

        fun transaction(
            amount: Double,
            currency: String = "RUB",
            amountRub: Double = 0.0,
            rawType: String = "purse",
        ) = Transaction(
            id = "1",
            rawType = rawType,
            categoryId = "10",
            accountId = "2",
            subcategoryId = "",
            amount = amount,
            amountRub = amountRub,
            currency = currency,
            description = "",
            date = "2026-10-24",
            time = "",
            status = 1,
        )
    }
}
