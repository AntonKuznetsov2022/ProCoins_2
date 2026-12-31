package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.CategorySyncRepository

/**
 * Правила пары «источник → цель» быстрого ввода: валидная пара даёт предзаполнение формы,
 * невалидная — `null` (жест такую цель не подсвечивает и дроп в неё не принимает).
 */
class QuickAddUseCasesTest {

    private val card = Fixtures.account("a1", "Карта")
    private val cash = Fixtures.account("a2", "Наличные")
    private val food = Fixtures.expenseCategory("e1", "Продукты")
    private val salary = Fixtures.incomeCategory("i1", "Зарплата")
    private val stash = Fixtures.target("t1", "Отпуск")

    @Test
    fun `счет на категорию расхода — расход`() {
        val prefill = resolveQuickAdd(card, food)

        assertEquals(TransactionKind.Expense, prefill?.kind)
        assertEquals("e1", prefill?.categoryId)
        assertEquals("a1", prefill?.accountId)
        assertEquals("", prefill?.destinationId)
    }

    @Test
    fun `счет на другой счет — перевод`() {
        val prefill = resolveQuickAdd(card, cash)

        assertEquals(TransactionKind.Transfer, prefill?.kind)
        assertEquals("a1", prefill?.accountId)
        assertEquals("a2", prefill?.destinationId)
        assertEquals("", prefill?.categoryId)
    }

    @Test
    fun `перевод на тот же счет не собирается`() {
        assertNull(resolveQuickAdd(card, card))
    }

    @Test
    fun `источник дохода на счет — поступление`() {
        // Слоты предзаполнения совпадают со слотами формы: у дохода статья — источник дохода,
        // приёмник — счёт зачисления.
        val prefill = resolveQuickAdd(salary, card)

        assertEquals(TransactionKind.Income, prefill?.kind)
        assertEquals("i1", prefill?.categoryId)
        assertEquals("", prefill?.accountId)
        assertEquals("a1", prefill?.destinationId)
    }

    @Test
    fun `доход на категорию — не операция`() {
        assertNull(resolveQuickAdd(salary, food))
    }

    @Test
    fun `категория расхода не источник жеста`() {
        assertNull(resolveQuickAdd(food, cash))
        assertNull(resolveQuickAdd(food, food))
    }

    @Test
    fun `цель накопления не приёмник`() {
        assertNull(resolveQuickAdd(card, stash))
        assertNull(resolveQuickAdd(salary, stash))
    }
}

/**
 * Ячейки доски: у категории без лимита план нулевой, но ячейка остаётся целью жеста;
 * неактивные категории на доску не попадают; порядок — `POSITION`, затем имя.
 */
class BuildQuickAddCellsUseCasesTest {

    private val buildCells = BuildQuickAddCellsUseCase(BuildBudgetsUseCase())

    private fun invoke(categories: List<Category>) = buildCells(
        transactions = emptyList(),
        categories = categories,
        budgets = emptyList(),
        periodStart = "2026-11-01",
        today = "2026-11-27",
        displayCurrency = "RUB",
        rates = Fixtures.rates,
    )

    @Test
    fun `лимит из category value попадает в план ячейки`() {
        val cells = invoke(listOf(Fixtures.expenseCategory("e1", "Продукты", value = 30000.0)))

        assertEquals(1, cells.size)
        assertEquals(30000.0, cells[0].plan, 0.001)
        assertEquals(0.0, cells[0].fact, 0.001)
    }

    @Test
    fun `категория без лимита остаётся целью с нулевым планом`() {
        val cells = invoke(
            listOf(
                Fixtures.expenseCategory("e1", "Продукты", value = 30000.0),
                Fixtures.expenseCategory("e2", "Хобби"),
            ),
        )

        assertEquals(2, cells.size)
        assertEquals(0.0, cells.first { it.categoryId == "e2" }.plan, 0.001)
    }

    @Test
    fun `категория без лимита сохраняет факт, но не считается перерасходом`() {
        val cells = buildCells(
            transactions = listOf(
                Fixtures.tx(
                    id = "1",
                    categoryId = "e2",
                    accountId = "a1",
                    amount = 900.0,
                    date = "2026-11-05",
                ),
            ),
            categories = listOf(Fixtures.expenseCategory("e2", "Хобби")),
            budgets = emptyList(),
            periodStart = "2026-11-01",
            today = "2026-11-27",
            displayCurrency = "RUB",
            rates = Fixtures.rates,
        )

        assertEquals(1, cells.size)
        assertEquals(900.0, cells[0].fact, 0.001)
        assertFalse(cells[0].hasLimit)
        assertFalse(cells[0].overspent)
        assertEquals(0f, cells[0].progress)
    }

    @Test
    fun `неактивная категория не попадает на доску`() {
        val cells = invoke(
            listOf(
                Fixtures.expenseCategory("e1", "Продукты").copy(status = 0),
                Fixtures.expenseCategory("e2", "Хобби"),
            ),
        )

        assertEquals(listOf("e2"), cells.map { it.categoryId })
    }

    @Test
    fun `порядок ячеек по позиции, затем по имени`() {
        val cells = invoke(
            listOf(
                Fixtures.expenseCategory("e3", "Транспорт", position = 1),
                Fixtures.expenseCategory("e2", "Продукты", position = 0),
                Fixtures.expenseCategory("e1", "Кафе", position = 0),
            ),
        )

        assertEquals(listOf("e1", "e2", "e3"), cells.map { it.categoryId })
    }
}

/** Поступления доски: факт за период, только активные источники, порядок плиток. */
class BuildQuickAddIncomesUseCasesTest {

    private val buildIncomes = BuildQuickAddIncomesUseCase()
    private val account = Fixtures.account("a1", "Кошелек", currency = "RUB")

    @Test
    fun `факт поступлений считается за период и без неактивных источников`() {
        val incomes = buildIncomes(
            transactions = listOf(
                Fixtures.tx(
                    id = "t1",
                    rawType = "profit",
                    categoryId = "a1",
                    accountId = "i1",
                    amount = 50_000.0,
                    date = "2026-11-05",
                ),
                Fixtures.tx(
                    id = "t2",
                    rawType = "profit",
                    categoryId = "a1",
                    accountId = "i1",
                    amount = 1_000.0,
                    date = "2026-10-05",
                ),
            ),
            categories = listOf(
                account,
                Fixtures.incomeCategory("i1", "Зарплата").copy(position = 0),
                Fixtures.incomeCategory("i2", "Проценты").copy(position = 1, status = 0),
            ),
            periodStart = "2026-11-01",
            today = "2026-11-27",
            displayCurrency = "RUB",
            rates = Fixtures.rates,
        )

        assertEquals(listOf("i1"), incomes.map { it.category.id })
        assertEquals(50_000.0, incomes.single().amount, 0.001)
    }

    @Test
    fun `поступления сортируются по позиции, затем по имени`() {
        val incomes = buildIncomes(
            transactions = emptyList(),
            categories = listOf(
                account,
                Fixtures.incomeCategory("i3", "Транспорт").copy(position = 1),
                Fixtures.incomeCategory("i2", "Продукты").copy(position = 0),
                Fixtures.incomeCategory("i1", "Кафе").copy(position = 0),
            ),
            periodStart = "2026-11-01",
            today = "2026-11-27",
            displayCurrency = "RUB",
            rates = Fixtures.rates,
        )

        assertEquals(listOf("i1", "i2", "i3"), incomes.map { it.category.id })
    }

    @Test
    fun `создание статьи нормализует имя и передаёт вид с иконкой`() = runTest {
        val repository = FakeCategorySyncRepository()
        val create = CreateCategoryUseCase(repository)

        assertEquals(CategoryCreateResult.Saved, create(CategoryKind.Expense, "  Продукты  ", " i1 "))

        assertEquals(Triple(CategoryKind.Expense, "Продукты", "i1"), repository.created.single())
    }

    @Test
    fun `создание статьи не уходит на сервер с пустым именем и чужим видом`() = runTest {
        val repository = FakeCategorySyncRepository()
        val create = CreateCategoryUseCase(repository)

        assertEquals(CategoryCreateResult.InvalidName, create(CategoryKind.Expense, "   ", "i1"))
        assertEquals(CategoryCreateResult.InvalidKind, create(CategoryKind.Account, "Продукты", "i1"))
        assertTrue(repository.created.isEmpty())
    }

    @Test
    fun `ошибка сервера при создании статьи возвращается как Failed`() = runTest {
        val repository = FakeCategorySyncRepository()
        repository.result = ApiResult.Failure(AppError.Network)
        val create = CreateCategoryUseCase(repository)

        assertEquals(
            CategoryCreateResult.Failed(AppError.Network),
            create(CategoryKind.Income, "Премия", "i1"),
        )
    }

    private class FakeCategorySyncRepository : CategorySyncRepository {
        val created = mutableListOf<Triple<CategoryKind, String, String>>()
        var result: ApiResult<Unit> = ApiResult.Ok(Unit)

        override suspend fun create(
            kind: CategoryKind,
            name: String,
            iconId: String,
        ): ApiResult<Unit> {
            created += Triple(kind, name, iconId)
            return result
        }

        override suspend fun pushPending(): ApiResult<Int> = ApiResult.Ok(0)
    }
}
