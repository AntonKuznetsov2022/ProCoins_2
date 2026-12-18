package ru.procoins.reborn.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.DebtDirection

class PlanningUseCasesTest {

    private val buildBudgets = BuildBudgetsUseCase()
    private val buildTargets = BuildTargetsUseCase()
    private val buildDebts = BuildDebtsUseCase()

    @Test
    fun `бюджет берет последний план не позже сегодня и считает факт за период`() {
        val categories = listOf(
            Fixtures.expenseCategory("e2", value = 2000.0, position = 2),
            Fixtures.expenseCategory("e1", position = 1),
            Fixtures.expenseCategory("e3", position = 3),
            Fixtures.incomeCategory("i1"),
        )
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 4000.0, date = "2026-10-05"),
            Fixtures.tx(id = "2", categoryId = "e1", accountId = "a1", amount = 1000.0, date = "2026-09-30"),
            Fixtures.tx(id = "3", categoryId = "e1", accountId = "a1", amount = 500.0, date = "2026-11-01"),
            Fixtures.tx(id = "4", categoryId = "e1", accountId = "a1", amount = 700.0, status = 0),
            Fixtures.tx(
                id = "5",
                rawType = "transfer",
                categoryId = "e1",
                accountId = "a1",
                amount = 1000.0,
                date = "2026-10-06",
            ),
        )
        val budgets = listOf(
            Budget(id = "b1", categoryId = "e1", value = 5000.0, date = "2026-09-01"),
            Budget(id = "b2", categoryId = "e1", value = 10000.0, date = "2026-10-01"),
            Budget(id = "b3", categoryId = "e1", value = 20000.0, date = "2026-11-01"),
            Budget(id = "b4", categoryId = "e1", value = 99999.0, date = "2026-10-02", status = 0),
        )

        val actual = buildBudgets(
            transactions = transactions,
            categories = categories,
            budgets = budgets,
            periodStart = "2026-10-01",
            today = "2026-10-31",
            displayCurrency = "RUB",
            rates = Fixtures.rates,
        )

        assertEquals(2, actual.size)
        assertEquals("e1", actual[0].categoryId)
        assertEquals(10000.0, actual[0].plan, DELTA)
        assertEquals(4000.0, actual[0].fact, DELTA)
        assertEquals(6000.0, actual[0].remaining, DELTA)
        assertEquals(0.4, actual[0].progress.toDouble(), 0.001)
        assertFalse(actual[0].overspent)
        assertEquals("e2", actual[1].categoryId)
        assertEquals(2000.0, actual[1].plan, DELTA)
    }

    @Test
    fun `бюджет без плана не считается перерасходом`() {
        val categories = listOf(Fixtures.expenseCategory("e1"))
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 900.0),
        )

        val actual = buildBudgets(
            transactions = transactions,
            categories = categories,
            budgets = emptyList(),
            periodStart = "2026-10-01",
            today = "2026-10-31",
            displayCurrency = "RUB",
            rates = Fixtures.rates,
        )

        // Строка нужна быстрому вводу ради факта, но лимита у неё нет: это не бюджет.
        assertEquals(1, actual.size)
        assertEquals(0.0, actual[0].plan, DELTA)
        assertEquals(900.0, actual[0].fact, DELTA)
        assertEquals(-900.0, actual[0].remaining, DELTA)
        assertEquals(0f, actual[0].progress)
        assertFalse(actual[0].hasLimit)
        assertFalse(actual[0].overspent)
    }

    @Test
    fun `план бюджета пересчитывается из валюты статьи`() {
        val categories = listOf(
            Fixtures.expenseCategory("e1").copy(currency = "USD", value = 100.0),
        )

        val actual = buildBudgets(
            transactions = emptyList(),
            categories = categories,
            budgets = emptyList(),
            periodStart = "2026-10-01",
            today = "2026-10-31",
            displayCurrency = "RUB",
            rates = Fixtures.rates,
        )

        assertEquals(9000.0, actual.single().plan, DELTA)
        assertEquals(9000.0, actual.single().remaining, DELTA)
    }

    @Test
    fun `цели считают накопления и отмечают закрытые`() {
        val categories = listOf(
            Fixtures.target("t1", name = "Отпуск", goal = 50000.0),
            Fixtures.target("t2", name = "Ноутбук", goal = 100000.0, rawType = "target_done"),
        ).mapIndexed { index, category -> category.copy(position = index) }
        val transactions = listOf(
            Fixtures.tx(
                id = "1",
                rawType = "profit",
                categoryId = "t1",
                accountId = "i1",
                amount = 30000.0,
            ),
            Fixtures.tx(
                id = "2",
                rawType = "transfer",
                categoryId = "a1",
                accountId = "t1",
                amount = 5000.0,
            ),
        )

        val actual = buildTargets(transactions, categories, "RUB", Fixtures.rates)

        assertEquals(2, actual.size)
        assertEquals(25000.0, actual[0].accumulated, DELTA)
        assertEquals(25000.0, actual[0].remaining, DELTA)
        assertEquals(0.5, actual[0].progress.toDouble(), 0.001)
        assertFalse(actual[0].done)
        assertTrue(actual[1].done)
    }

    @Test
    fun `долги агрегируют родителей и погашения`() {
        val categories = listOf(
            Fixtures.debt("d1", name = "Банк"),
            Fixtures.debt("d2", name = "Друг"),
        )
        val transactions = listOf(
            Fixtures.tx(
                id = "1",
                rawType = "debt_purse",
                categoryId = "d1",
                accountId = "a1",
                amount = 5000.0,
                uid = "p1",
            ),
            Fixtures.tx(
                id = "2",
                rawType = "debt_child_purse",
                categoryId = "d1",
                accountId = "a1",
                amount = 1000.0,
                uid = "p2",
                child = "p1",
            ),
            Fixtures.tx(
                id = "3",
                rawType = "debt_profit",
                categoryId = "d2",
                accountId = "a1",
                amount = 7000.0,
                uid = "p3",
            ),
        )

        val actual = buildDebts(transactions, categories, "RUB", Fixtures.rates)

        assertEquals(2, actual.size)
        assertEquals(DebtDirection.IOwe, actual[0].direction)
        assertEquals(4000.0, actual[0].remaining, DELTA)
        assertEquals(DebtDirection.OwedToMe, actual[1].direction)
        assertEquals(7000.0, actual[1].remaining, DELTA)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
