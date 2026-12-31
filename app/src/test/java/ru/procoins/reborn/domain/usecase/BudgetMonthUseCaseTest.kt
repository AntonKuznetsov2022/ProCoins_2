package ru.procoins.reborn.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.Transaction
import java.time.LocalDate

class BudgetMonthUseCaseTest {

    private val useCase = BuildBudgetMonthUseCase()

    @Test
    fun `месячный обзор считает итоги, лимиты свыше 75 процентов и тревоги`() {
        val overview = useCase(
            transactions = demoTransactions(),
            categories = demoCategories(),
            budgets = emptyList(),
            month = MonthKey("2026-12"),
            today = LocalDate.of(2026, 12, 16),
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
        )

        assertEquals(100_000.0, overview.limit, DELTA)
        assertEquals(69_480.0, overview.spent, DELTA)
        assertEquals(30_520.0, overview.left, DELTA)
        assertEquals(69, overview.spentPercent)
        assertEquals(16, overview.daysLeft)
        assertEquals(1_908.0, overview.daily, DELTA)
        assertEquals(8, overview.limitCount)
        assertTrue(overview.hasBudget)

        assertEquals(listOf("c3", "c2", "c1"), overview.topLimits.map { it.categoryId })
        val clothes = overview.topLimits.first()
        assertEquals("Одежда", clothes.name)
        assertEquals("checkroom", clothes.icon)
        assertEquals(8_000.0, clothes.plan, DELTA)
        assertEquals(8_600.0, clothes.fact, DELTA)
        assertEquals(-600.0, clothes.remaining, DELTA)
        assertEquals(108, clothes.percent)
        assertTrue(clothes.overspent)

        val products = overview.topLimits.first { it.categoryId == "c1" }
        assertEquals("Продукты", products.name)
        assertEquals("local_grocery_store", products.icon)
        assertEquals(32_000.0, products.plan, DELTA)
        assertEquals(24_560.0, products.fact, DELTA)
        assertEquals(7_440.0, products.remaining, DELTA)
        assertEquals(77, products.percent)
        assertFalse(products.overspent)

        assertEquals(listOf("c3", "c2"), overview.alerts.map { it.categoryId })
        assertTrue(overview.alerts[0].overspent)
        assertEquals(600.0, overview.alerts[0].overrun, DELTA)
        assertEquals(108, overview.alerts[0].percent)
        assertFalse(overview.alerts[1].overspent)
        assertEquals(82, overview.alerts[1].percent)
    }

    @Test
    fun `лимиты идут от самого просроченного вниз по проценту`() {
        val categories = (1..4).map {
            Fixtures.expenseCategory("s$it", name = "Категория $it", value = 1_000.0, position = it)
        }
        val facts = listOf(1_200.0, 1_500.0, 800.0, 760.0)
        val transactions = facts.mapIndexed { index, amount ->
            Fixtures.tx(
                id = "s${index + 1}",
                categoryId = "s${index + 1}",
                accountId = "a1",
                amount = amount,
                date = "2026-12-10",
            )
        }

        val overview = useCase(
            transactions = transactions,
            categories = categories,
            budgets = emptyList(),
            month = MonthKey("2026-12"),
            today = LocalDate.of(2026, 12, 16),
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
        )

        assertEquals(listOf("s2", "s1", "s3", "s4"), overview.topLimits.map { it.categoryId })
    }

    @Test
    fun `в список лимитов попадают все категории с выполнением свыше 75 процентов`() {
        val categories = (1..5).map {
            Fixtures.expenseCategory("h$it", name = "Категория $it", value = 1_000.0, position = it)
        } + listOf(
            Fixtures.expenseCategory("low", name = "Ровно 75", value = 1_000.0, position = 6),
            Fixtures.expenseCategory("round", name = "Округлится до 75", value = 1_000.0, position = 7),
        )
        val transactions = (1..5).map {
            Fixtures.tx(
                id = "h$it",
                categoryId = "h$it",
                accountId = "a1",
                amount = 800.0,
                date = "2026-12-10",
            )
        } + listOf(
            Fixtures.tx(
                id = "low",
                categoryId = "low",
                accountId = "a1",
                amount = 750.0,
                date = "2026-12-10",
            ),
            Fixtures.tx(
                id = "round",
                categoryId = "round",
                accountId = "a1",
                amount = 754.0,
                date = "2026-12-10",
            ),
        )

        val overview = useCase(
            transactions = transactions,
            categories = categories,
            budgets = emptyList(),
            month = MonthKey("2026-12"),
            today = LocalDate.of(2026, 12, 16),
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
        )

        assertEquals(listOf("h1", "h2", "h3", "h4", "h5"), overview.topLimits.map { it.categoryId })
    }

    @Test
    fun `месяц без лимитов остается пустым, даже если есть расходы`() {
        val categories = listOf(Fixtures.expenseCategory("e1", name = "Без лимита"))
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 900.0, date = "2026-12-10"),
        )

        val overview = useCase(
            transactions = transactions,
            categories = categories,
            budgets = emptyList(),
            month = MonthKey("2026-12"),
            today = LocalDate.of(2026, 12, 16),
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
        )

        assertFalse(overview.hasBudget)
        assertEquals(0, overview.limitCount)
        assertEquals(0.0, overview.limit, DELTA)
        assertEquals(0.0, overview.spent, DELTA)
        assertEquals(0.0, overview.left, DELTA)
        assertEquals(0, overview.spentPercent)
        assertEquals(16, overview.daysLeft)
        assertEquals(0.0, overview.daily, DELTA)
        assertTrue(overview.topLimits.isEmpty())
        assertTrue(overview.alerts.isEmpty())
    }

    @Test
    fun `прошлый месяц берет операции до конца месяца, будущий не берет операции`() {
        val categories = listOf(Fixtures.expenseCategory("e1", value = 1_000.0))
        val transactions = listOf(
            Fixtures.tx(id = "nov", categoryId = "e1", accountId = "a1", amount = 100.0, date = "2026-11-05"),
            Fixtures.tx(id = "dec", categoryId = "e1", accountId = "a1", amount = 200.0, date = "2026-12-10"),
        )
        val today = LocalDate.of(2026, 12, 16)

        val past = useCase(
            transactions = transactions,
            categories = categories,
            budgets = emptyList(),
            month = MonthKey("2026-11"),
            today = today,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
        )
        assertEquals(100.0, past.spent, DELTA)
        assertEquals(900.0, past.left, DELTA)
        assertEquals(0, past.daysLeft)
        assertEquals(0.0, past.daily, DELTA)

        val future = useCase(
            transactions = transactions,
            categories = categories,
            budgets = emptyList(),
            month = MonthKey("2027-01"),
            today = today,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
        )
        assertEquals(0.0, future.spent, DELTA)
        assertEquals(1_000.0, future.left, DELTA)
        assertEquals(31, future.daysLeft)
        assertEquals(32.0, future.daily, DELTA)
    }

    @Test
    fun `порог 80 процентов включает тревогу, 79 — нет`() {
        val categories = listOf(
            Fixtures.expenseCategory("e1", name = "Восемьдесят", value = 1_000.0, position = 1),
            Fixtures.expenseCategory("e2", name = "Семьдесят девять", value = 1_000.0, position = 2),
        )
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 800.0, date = "2026-12-10"),
            Fixtures.tx(id = "2", categoryId = "e2", accountId = "a1", amount = 790.0, date = "2026-12-10"),
        )

        val overview = useCase(
            transactions = transactions,
            categories = categories,
            budgets = emptyList(),
            month = MonthKey("2026-12"),
            today = LocalDate.of(2026, 12, 16),
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
        )

        assertEquals(listOf("e1"), overview.alerts.map { it.categoryId })
        assertFalse(overview.alerts.single().overspent)
        assertEquals(80, overview.alerts.single().percent)
    }

    private fun demoCategories(): List<Category> = listOf(
        Fixtures.expenseCategory("c1", "Продукты", value = 32_000.0, position = 1).copy(icon = "local_grocery_store"),
        Fixtures.expenseCategory("c2", "Кафе", value = 12_000.0, position = 2).copy(icon = "local_cafe"),
        Fixtures.expenseCategory("c3", "Одежда", value = 8_000.0, position = 3).copy(icon = "checkroom"),
        Fixtures.expenseCategory("c4", "Дом", value = 15_000.0, position = 4),
        Fixtures.expenseCategory("c5", "Транспорт", value = 10_000.0, position = 5),
        Fixtures.expenseCategory("c6", "Здоровье", value = 8_000.0, position = 6),
        Fixtures.expenseCategory("c7", "Связь", value = 3_000.0, position = 7),
        Fixtures.expenseCategory("c8", "Развлечения", value = 12_000.0, position = 8),
    )

    private fun demoTransactions(): List<Transaction> {
        val facts = listOf(
            "c1" to 24_560.0,
            "c2" to 9_840.0,
            "c3" to 8_600.0,
            "c4" to 6_400.0,
            "c5" to 7_200.0,
            "c6" to 5_200.0,
            "c7" to 1_800.0,
            "c8" to 5_880.0,
        )
        return facts.mapIndexed { index, (categoryId, amount) ->
            Fixtures.tx(
                id = "tx-$index",
                categoryId = categoryId,
                accountId = "a1",
                amount = amount,
                date = "2026-12-10",
            )
        }
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
