package ru.procoins.reborn.ui.screens.budget

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.usecase.BuildBudgetMonthUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.keepCollected
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.testSnapshotCache
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 16)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `без подписчика база не читается, затем месяц считается из снимка`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)

        advanceUntilIdle()
        assertEquals(BudgetUiState.Loading, viewModel.uiState.value)
        assertEquals(0, loader.calls)

        keepCollected(viewModel.uiState)
        val content = awaitContent(viewModel)

        assertEquals(MonthKey("2026-12"), content.overview.month)
        assertEquals(10_000.0, content.overview.limit, DELTA)
        assertEquals(2_000.0, content.overview.spent, DELTA)
        assertEquals(8_000.0, content.overview.left, DELTA)
        assertEquals(20, content.overview.spentPercent)
        assertEquals(16, content.overview.daysLeft)
        assertEquals(500.0, content.overview.daily, DELTA)
        assertEquals(1, content.overview.limitCount)
        assertEquals(1, loader.calls)
    }

    @Test
    fun `свайп переключает месяц и возвращает его обратно`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(BudgetUiEvent.NextMonth)
        val future = awaitState(viewModel.uiState) {
            it is BudgetUiState.Content && it.overview.month == MonthKey("2027-01")
        } as BudgetUiState.Content
        assertEquals(10_000.0, future.overview.limit, DELTA)
        assertEquals(0.0, future.overview.spent, DELTA)
        assertEquals(31, future.overview.daysLeft)

        viewModel.handleEvent(BudgetUiEvent.PreviousMonth)
        val current = awaitState(viewModel.uiState) {
            it is BudgetUiState.Content && it.overview.month == MonthKey("2026-12")
        } as BudgetUiState.Content
        assertEquals(2_000.0, current.overview.spent, DELTA)
    }

    @Test
    fun `месяц из ленты становится выбранным`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(BudgetUiEvent.MonthSelected(MonthKey("2027-02")))
        val february = awaitState(viewModel.uiState) {
            it is BudgetUiState.Content && it.overview.month == MonthKey("2027-02")
        } as BudgetUiState.Content

        assertEquals(10_000.0, february.overview.limit, DELTA)
        assertEquals(0.0, february.overview.spent, DELTA)
        assertEquals(28, february.overview.daysLeft)
    }

    @Test
    fun `ошибка загрузки показывает текст и Retry повторяет чтение`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot(), fail = true)
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)

        val error = awaitState(viewModel.uiState) { it is BudgetUiState.Error } as BudgetUiState.Error
        assertEquals(UiText.Res(R.string.error_unexpected), error.message)

        loader.fail = false
        viewModel.handleEvent(BudgetUiEvent.Retry)
        val content = awaitContent(viewModel)
        assertEquals(10_000.0, content.overview.limit, DELTA)
        assertTrue(content.overview.hasBudget)
        assertEquals(2, loader.calls)
    }

    private fun TestScope.viewModel(loader: SnapshotLoader): BudgetViewModel {
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        return BudgetViewModel(
            snapshotCache = cache,
            buildBudgetMonth = BuildBudgetMonthUseCase(),
            today = { today },
        )
    }

    private fun TestScope.awaitContent(viewModel: BudgetViewModel): BudgetUiState.Content =
        awaitState(viewModel.uiState) { it is BudgetUiState.Content } as BudgetUiState.Content

    private fun snapshot(): LedgerSnapshot = LedgerSnapshot(
        transactions = listOf(
            Fixtures.tx(
                id = "tx-1",
                categoryId = "e1",
                accountId = "a1",
                amount = 2_000.0,
                date = "2026-12-10",
            ),
        ),
        categories = listOf(
            Fixtures.expenseCategory("e1", name = "Продукты", value = 10_000.0),
        ),
        subcategories = emptyList(),
        rates = Fixtures.rates,
    )

    private class SnapshotLoader(
        var snapshot: LedgerSnapshot,
        var fail: Boolean = false,
    ) {
        var calls = 0
        suspend fun load(): LedgerSnapshot {
            calls++
            if (fail) error("boom")
            return snapshot
        }
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
