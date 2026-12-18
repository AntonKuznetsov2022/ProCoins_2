package ru.procoins.reborn.ui.screens.planning

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.usecase.BuildBudgetsUseCase
import ru.procoins.reborn.domain.usecase.BuildDebtsUseCase
import ru.procoins.reborn.domain.usecase.BuildPeriodRangeUseCase
import ru.procoins.reborn.domain.usecase.BuildTargetsUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.keepCollected
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.testSnapshotCache
import java.time.LocalDate

/** Планы: бюджеты с лимитом, цели, долги, видимость, инвалидация и ошибки. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlanningViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val today: LocalDate = LocalDate.now()
    private val todayIso: String = Dates.format(today)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `собирает бюджеты с лимитом, цели и долги`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)

        val content = awaitContent(viewModel)

        assertEquals(listOf("e1", "e3"), content.budgets.map { it.categoryId })
        val budget = content.budgets.first()
        assertEquals("Продукты", budget.name)
        assertEquals(10_000.0, budget.plan, DELTA)
        assertEquals(2_500.0, budget.fact, DELTA)
        assertEquals(7_500.0, budget.remaining, DELTA)
        assertEquals(0.25f, budget.progress, DELTA_F)
        assertFalse(budget.overspent)
        assertTrue(budget.hasLimit)
        assertTrue(content.budgets[1].overspent)
        assertTrue(content.budgets[1].progress > 1f)

        val target = content.targets.first { it.targetId == "t1" }
        assertEquals("Отпуск", target.name)
        assertEquals(50_000.0, target.goal, DELTA)
        assertEquals(30_000.0, target.accumulated, DELTA)
        assertEquals(20_000.0, target.remaining, DELTA)
        assertFalse(target.done)
        assertTrue(content.targets.first { it.targetId == "t2" }.done)

        val debt = content.debts.first { it.debtId == "d1" }
        assertEquals("Банк", debt.name)
        assertEquals(5_000.0, debt.principal, DELTA)
        assertEquals(1_000.0, debt.repaid, DELTA)
        assertEquals(4_000.0, debt.remaining, DELTA)
        assertFalse(debt.owedToMe)
        assertTrue(content.debts.first { it.debtId == "d2" }.owedToMe)
    }

    @Test
    fun `пустой снимок дает пустые планы`() = runTest(dispatcher) {
        val loader = SnapshotLoader(
            LedgerSnapshot(
                transactions = emptyList(),
                categories = emptyList(),
                subcategories = emptyList(),
                rates = Fixtures.rates,
            ),
        )
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)

        val content = awaitContent(viewModel)

        assertTrue(content.budgets.isEmpty())
        assertTrue(content.targets.isEmpty())
        assertTrue(content.debts.isEmpty())
    }

    @Test
    fun `без подписчика база не читается`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)

        advanceUntilIdle()

        assertEquals(PlanningUiState.Loading, viewModel.uiState.value)
        assertEquals(0, loader.calls)

        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        assertEquals(1, loader.calls)
    }

    @Test
    fun `инвалидация снимка пересчитывает видимый экран`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot(productsPlan = 10_000.0))
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        val viewModel = PlanningViewModel(
            snapshotCache = cache,
            buildBudgets = BuildBudgetsUseCase(),
            buildTargets = BuildTargetsUseCase(),
            buildDebts = BuildDebtsUseCase(),
            buildPeriodRange = BuildPeriodRangeUseCase(),
        )
        val subscription = backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val first = awaitContent(viewModel)
        assertEquals(10_000.0, first.budgets.first().plan, DELTA)

        subscription.cancel()
        advanceUntilIdle()
        loader.value = snapshot(productsPlan = 20_000.0)
        cache.invalidate()
        advanceUntilIdle()
        assertEquals(1, loader.calls)

        keepCollected(viewModel.uiState)
        val updated = awaitState(viewModel.uiState) {
            it is PlanningUiState.Content && it.budgets.first().plan == 20_000.0
        } as PlanningUiState.Content
        assertEquals(20_000.0, updated.budgets.first().plan, DELTA)
        assertEquals(2, loader.calls)
    }

    @Test
    fun `ошибка загрузки показывает текст и Retry повторяет чтение`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot(), fail = true)
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)

        val error = awaitState(viewModel.uiState) { it is PlanningUiState.Error } as PlanningUiState.Error
        assertEquals(UiText.Res(R.string.error_unexpected), error.message)

        loader.fail = false
        viewModel.handleEvent(PlanningUiEvent.Retry)
        val content = awaitContent(viewModel)
        assertEquals("Продукты", content.budgets.first().name)
        assertEquals(2, loader.calls)
    }

    @Test
    fun `Retry на готовом экране не перечитывает кэш базы`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        val before = awaitContent(viewModel)
        val loadCalls = loader.calls

        viewModel.handleEvent(PlanningUiEvent.Retry)
        advanceUntilIdle()

        assertEquals(loadCalls, loader.calls)
        assertEquals(before, awaitContent(viewModel))
    }

    private fun TestScope.viewModel(loader: SnapshotLoader): PlanningViewModel {
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        return PlanningViewModel(
            snapshotCache = cache,
            buildBudgets = BuildBudgetsUseCase(),
            buildTargets = BuildTargetsUseCase(),
            buildDebts = BuildDebtsUseCase(),
            buildPeriodRange = BuildPeriodRangeUseCase(),
        )
    }

    private fun TestScope.awaitContent(
        viewModel: PlanningViewModel,
    ): PlanningUiState.Content = awaitState(viewModel.uiState) {
        it is PlanningUiState.Content
    } as PlanningUiState.Content

    private fun snapshot(productsPlan: Double = 10_000.0): LedgerSnapshot = LedgerSnapshot(
        transactions = listOf(
            Fixtures.tx(
                id = "tx-fact",
                categoryId = "e1",
                accountId = "a1",
                amount = 2_500.0,
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-no-limit",
                categoryId = "e2",
                accountId = "a1",
                amount = 900.0,
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-overspent",
                categoryId = "e3",
                accountId = "a1",
                amount = 2_000.0,
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-target",
                rawType = "profit",
                categoryId = "t1",
                accountId = "i1",
                amount = 30_000.0,
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-target-done",
                rawType = "profit",
                categoryId = "t2",
                accountId = "i1",
                amount = 100_000.0,
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-debt",
                rawType = "debt_purse",
                categoryId = "d1",
                accountId = "a1",
                amount = 5_000.0,
                uid = "p1",
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-debt-child",
                rawType = "debt_child_purse",
                categoryId = "d1",
                accountId = "a1",
                amount = 1_000.0,
                uid = "p2",
                child = "p1",
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-debt-owed",
                rawType = "debt_profit",
                categoryId = "d2",
                accountId = "a1",
                amount = 7_000.0,
                uid = "p3",
                date = todayIso,
            ),
        ),
        categories = listOf(
            Fixtures.account("a1", "Карта"),
            Fixtures.expenseCategory("e1", "Продукты", value = productsPlan, position = 0),
            Fixtures.expenseCategory("e2", "Хобби", position = 1),
            Fixtures.expenseCategory("e3", "Кафе", value = 1_000.0, position = 2),
            Fixtures.incomeCategory("i1", "Зарплата"),
            Fixtures.target("t1", "Отпуск", goal = 50_000.0),
            Fixtures.target("t2", "Подушка", goal = 100_000.0, rawType = "target_done"),
            Fixtures.debt("d1", "Банк"),
            Fixtures.debt("d2", "Друг"),
        ),
        subcategories = emptyList(),
        rates = Fixtures.rates,
    )

    private class SnapshotLoader(
        var value: LedgerSnapshot,
        var fail: Boolean = false,
    ) {
        var calls = 0

        suspend fun load(): LedgerSnapshot {
            calls++
            if (fail) error("db is locked")
            return value
        }
    }

    private companion object {
        const val DELTA = 0.0001
        const val DELTA_F = 0.0001f
    }
}
