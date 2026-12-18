package ru.procoins.reborn.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.MonthKey
import java.time.LocalDate

class AnalyticsUseCasesTest {

    private val buildStructure = BuildCategoryStructureUseCase()
    private val buildAnalytics = BuildAnalyticsUseCase(buildStructure)
    private val categories = listOf(
        Fixtures.account("a1"),
        Fixtures.expenseCategory("e1"),
        Fixtures.expenseCategory("e2", showInReport = false),
        Fixtures.incomeCategory("i1"),
    )

    @Test
    fun `окно месяцев всегда возвращает точку на каждый месяц`() {
        val months = listOf(MonthKey("2026-08"), MonthKey("2026-09"), MonthKey("2026-10"))

        val actual = buildAnalytics(emptyList(), categories, "RUB", Fixtures.rates, months)

        assertEquals(3, actual.months.size)
        assertTrue(actual.months.all { it.income == 0.0 && it.expense == 0.0 })
        assertEquals(0.0, actual.totalIncome, DELTA)
        assertEquals(0.0, actual.totalExpense, DELTA)
        assertEquals(0, actual.operationCount)
        assertEquals(0.0, actual.averageExpensePerDay, DELTA)
    }

    @Test
    fun `скрытая категория не попадает в структуру и суммы`() {
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 500.0, date = "2026-10-02"),
            Fixtures.tx(id = "2", categoryId = "e2", accountId = "a1", amount = 900.0, date = "2026-10-03"),
        )

        val actual = buildAnalytics(
            transactions,
            categories,
            "RUB",
            Fixtures.rates,
            listOf(MonthKey("2026-10")),
        )

        assertEquals(500.0, actual.totalExpense, DELTA)
        assertEquals(listOf("e1"), actual.structure.map { it.categoryId })
        assertEquals(1, actual.operationCount)
    }

    @Test
    fun `перевод не меняет доходы и расходы за окно`() {
        val transactions = listOf(
            Fixtures.tx(
                id = "1",
                rawType = "transfer",
                categoryId = "a1",
                accountId = "a2",
                amount = 1000.0,
                date = "2026-10-02",
            ),
            Fixtures.tx(id = "2", rawType = "profit", categoryId = "a1", accountId = "i1", amount = 300.0, date = "2026-10-03"),
        )

        val actual = buildAnalytics(
            transactions,
            categories,
            "RUB",
            Fixtures.rates,
            listOf(MonthKey("2026-10")),
        )

        assertEquals(300.0, actual.totalIncome, DELTA)
        assertEquals(0.0, actual.totalExpense, DELTA)
        assertEquals(1, actual.operationCount)
    }

    @Test
    fun `валютные операции пересчитываются в валюту отображения`() {
        val transactions = listOf(
            Fixtures.tx(
                id = "1",
                categoryId = "e1",
                accountId = "a2",
                amount = 10.0,
                amountRub = 900.0,
                currency = "RUB",
                date = "2026-10-02",
            ),
        )

        val actual = buildAnalytics(
            transactions,
            categories,
            "RUB",
            Fixtures.rates,
            listOf(MonthKey("2026-10")),
        )

        assertEquals(900.0, actual.totalExpense, DELTA)
        assertEquals(900.0, actual.months.single().expense, DELTA)
    }

    @Test
    fun `произвольный диапазон отсекает операции за своими границами`() {
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 1_000.0, date = "2026-03-05"),
            Fixtures.tx(id = "2", categoryId = "e1", accountId = "a1", amount = 300.0, date = "2026-03-10"),
            Fixtures.tx(id = "3", categoryId = "e1", accountId = "a1", amount = 500.0, date = "2026-03-20"),
        )

        val actual = buildAnalytics(
            transactions,
            categories,
            "RUB",
            Fixtures.rates,
            listOf(MonthKey("2026-03")),
            from = LocalDate.of(2026, 3, 6),
            to = LocalDate.of(2026, 3, 15),
        )

        assertEquals(300.0, actual.totalExpense, DELTA)
        assertEquals(1, actual.operationCount)
        // 10 дней в диапазоне, а не полный март: среднее считается по фактическим дням.
        assertEquals(30.0, actual.averageExpensePerDay, DELTA)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
