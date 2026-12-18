package ru.procoins.reborn.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.Transaction

class SummaryUseCasesTest {

    private val buildSummary = BuildMonthSummaryUseCase()
    private val buildStructure = BuildCategoryStructureUseCase()
    private val buildAccounts = BuildAccountsUseCase()
    private val buildAnalytics = BuildAnalyticsUseCase(buildStructure)

    @Test
    fun `сводка месяца считает доходы расходы и общий остаток счетов`() {
        val inputMonth = listOf(
            Fixtures.tx(id = "1", rawType = "profit", categoryId = "a1", accountId = "i1", amount = 1000.0),
            Fixtures.tx(id = "2", categoryId = "e1", accountId = "a1", amount = 200.0),
            Fixtures.tx(id = "3", categoryId = "e1", accountId = "a1", amount = 300.0),
        )
        val inputAll = inputMonth + Fixtures.tx(
            id = "4",
            rawType = "profit",
            categoryId = "a1",
            accountId = "i1",
            amount = 500.0,
            date = "2026-09-10",
        )
        val categories = listOf(
            Fixtures.account("a1", value = 1000.0),
            Fixtures.expenseCategory("e1"),
            Fixtures.incomeCategory("i1"),
        )

        val actual = buildSummary(inputMonth, inputAll, categories, "RUB", Fixtures.rates)

        assertEquals(1000.0, actual.income, DELTA)
        assertEquals(500.0, actual.expense, DELTA)
        assertEquals(500.0, actual.balance, DELTA)
        assertEquals(2000.0, actual.totalBalance, DELTA)
    }

    @Test
    fun `общий остаток пересчитывает валютные счета в рубли`() {
        val transactions = listOf(
            Fixtures.tx(
                id = "1",
                rawType = "profit",
                categoryId = "a2",
                accountId = "i1",
                amount = 9000.0,
                amountRub = 100.0,
                currency = "USD",
            ),
            Fixtures.tx(id = "2", categoryId = "e1", accountId = "a1", amount = 500.0),
        )
        val categories = listOf(
            Fixtures.account("a1", value = 1000.0),
            Fixtures.account("a2", currency = "USD"),
            Fixtures.expenseCategory("e1"),
            Fixtures.incomeCategory("i1"),
        )

        val actual = buildSummary(transactions, transactions, categories, "RUB", Fixtures.rates)

        assertEquals(9500.0, actual.totalBalance, DELTA)
    }

    @Test
    fun `структура группирует расходы и сортирует по убыванию суммы`() {
        val inputTransactions = listOf(
            Fixtures.tx(id = "1", categoryId = "10", accountId = "a1", amount = 100.0),
            Fixtures.tx(id = "2", categoryId = "10", accountId = "a1", amount = 50.0),
            Fixtures.tx(id = "3", categoryId = "20", accountId = "a1", amount = 400.0),
            Fixtures.tx(
                id = "4",
                rawType = "profit",
                categoryId = "a1",
                accountId = "30",
                amount = 900.0,
            ),
        )
        val inputCategories = listOf(
            Fixtures.account("a1"),
            category(id = "10", name = "Продукты"),
            category(id = "20", name = "Кафе"),
            Fixtures.incomeCategory("30", name = "Зарплата"),
        )

        val actual = buildStructure(inputTransactions, inputCategories, "RUB", Fixtures.rates)

        assertEquals(2, actual.size)
        assertEquals("20", actual[0].categoryId)
        assertEquals(400.0, actual[0].amount, DELTA)
        assertEquals("10", actual[1].categoryId)
        assertEquals(150.0, actual[1].amount, DELTA)
        assertEquals(0.727, actual[0].share.toDouble(), 0.001)
        assertEquals(0.273, actual[1].share.toDouble(), 0.001)
    }

    @Test
    fun `структура оставляет null для неизвестной категории`() {
        val inputTransactions = listOf(
            Fixtures.tx(id = "1", categoryId = "99", accountId = "a1", amount = 10.0),
        )

        val actual = buildStructure(inputTransactions, emptyList(), "RUB", Fixtures.rates)

        assertEquals(1, actual.size)
        assertNull(actual[0].name)
    }

    @Test
    fun `структура игнорирует нулевые и неизвестные типы`() {
        val inputTransactions = listOf(
            Fixtures.tx(id = "1", categoryId = "10", accountId = "a1", amount = 0.0),
            Fixtures.tx(
                id = "2",
                rawType = "transfer",
                categoryId = "20",
                accountId = "a1",
                amount = 100.0,
            ),
        )

        val actual = buildStructure(inputTransactions, emptyList(), "RUB", Fixtures.rates)

        assertEquals(0, actual.size)
    }

    @Test
    fun `остатки счетов сортируются по позиции и пересчитываются в рубли`() {
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a2", amount = 20.0),
            Fixtures.tx(
                id = "2",
                rawType = "profit",
                categoryId = "a2",
                accountId = "i1",
                amount = 9000.0,
                amountRub = 100.0,
                currency = "USD",
            ),
        )
        val categories = listOf(
            Fixtures.account("a2", name = "USD", currency = "USD", position = 2),
            Fixtures.account("a1", name = "RUB", value = 1000.0, position = 1),
            Fixtures.expenseCategory("e1"),
            Fixtures.incomeCategory("i1"),
        )

        val actual = buildAccounts(transactions, categories, "RUB", Fixtures.rates)

        assertEquals(2, actual.size)
        assertEquals("a1", actual[0].account.id)
        assertEquals(1000.0, actual[0].balance, DELTA)
        assertEquals(1000.0, actual[0].balanceDisplay, DELTA)
        assertEquals(0, actual[0].operationCount)
        assertEquals("a2", actual[1].account.id)
        assertEquals(80.0, actual[1].balance, DELTA)
        assertEquals(7200.0, actual[1].balanceDisplay, DELTA)
    }

    @Test
    fun `аналитика строит точки по месяцам и сравнивает расходы`() {
        val transactions = listOf(
            Fixtures.tx(id = "1", rawType = "profit", categoryId = "a1", accountId = "i1", amount = 1000.0, date = "2026-09-05"),
            Fixtures.tx(id = "2", categoryId = "e1", accountId = "a1", amount = 300.0, date = "2026-09-06"),
            Fixtures.tx(id = "3", rawType = "profit", categoryId = "a1", accountId = "i1", amount = 2000.0, date = "2026-10-05"),
            Fixtures.tx(id = "4", categoryId = "e1", accountId = "a1", amount = 700.0, date = "2026-10-06"),
        )
        val categories = listOf(
            Fixtures.account("a1"),
            Fixtures.expenseCategory("e1"),
            Fixtures.incomeCategory("i1"),
        )

        val actual = buildAnalytics(
            transactions = transactions,
            categories = categories,
            displayCurrency = "RUB",
            rates = Fixtures.rates,
            months = listOf(MonthKey("2026-09"), MonthKey("2026-10")),
        )

        assertEquals(2, actual.months.size)
        assertEquals(1000.0, actual.months[0].income, DELTA)
        assertEquals(300.0, actual.months[0].expense, DELTA)
        assertEquals(2000.0, actual.months[1].income, DELTA)
        assertEquals(700.0, actual.months[1].expense, DELTA)
        assertEquals(3000.0, actual.totalIncome, DELTA)
        assertEquals(1000.0, actual.totalExpense, DELTA)
        assertEquals(1000.0 / 61.0, actual.averageExpensePerDay, DELTA)
        assertEquals(4, actual.operationCount)
        assertEquals(1000.0, actual.structure.sumOf { it.amount }, DELTA)
    }

    private fun category(id: String, name: String): Category = Fixtures.expenseCategory(id, name)

    private companion object {
        const val DELTA = 0.0001
    }
}
