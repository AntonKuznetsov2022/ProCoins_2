package ru.procoins.reborn.ui.screens.analytics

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
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.usecase.BuildAnalyticsUseCase
import ru.procoins.reborn.domain.usecase.BuildCategoryStructureUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.keepCollected
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.testSnapshotCache
import java.time.LocalDate

/** Аналитика: период и диапазон, пересчёт по снимку, видимость, инвалидация и ошибки. */
@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val year = LocalDate.now().year
    private val buildAnalytics = BuildAnalyticsUseCase(BuildCategoryStructureUseCase())

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `по умолчанию открыт полугодовой период и снимок считается один раз`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)

        assertEquals(AnalyticsUiState.Loading, viewModel.uiState.value)
        keepCollected(viewModel.uiState)
        val content = awaitContent(viewModel)

        assertEquals(AnalyticsPeriod.Half, content.period)
        assertEquals(AnalyticsPeriod.Half.rangeIn(year), content.range)
        assertEquals(6, content.snapshot.months.size)
        assertEquals(100.0, content.snapshot.totalExpense, DELTA)
        assertEquals(50_000.0, content.snapshot.totalIncome, DELTA)
        assertEquals(1, loader.calls)
    }

    @Test
    fun `без подписчика база не читается`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)

        advanceUntilIdle()

        assertEquals(AnalyticsUiState.Loading, viewModel.uiState.value)
        assertEquals(0, loader.calls)

        keepCollected(viewModel.uiState)
        val content = awaitContent(viewModel)
        assertEquals(1, loader.calls)
        assertEquals(6, content.snapshot.months.size)
    }

    @Test
    fun `выбор периода пересчитывает снимок без повторного чтения базы`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(AnalyticsUiEvent.PeriodSelected(AnalyticsPeriod.Quarter))
        val content = awaitContent(viewModel) { it.period == AnalyticsPeriod.Quarter }
        assertEquals(AnalyticsPeriod.Quarter.rangeIn(year), content.range)
        assertEquals(3, content.snapshot.months.size)
        assertEquals(100.0, content.snapshot.totalExpense, DELTA)
        assertEquals(1, loader.calls)

        val same = viewModel.uiState.value
        viewModel.handleEvent(AnalyticsUiEvent.PeriodSelected(AnalyticsPeriod.Quarter))
        advanceUntilIdle()
        assertSame(same, viewModel.uiState.value)
        assertEquals(1, loader.calls)
    }

    @Test
    fun `произвольный диапазон упорядочивает границы и отсекает операции`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(
            AnalyticsUiEvent.RangeSelected(
                from = LocalDate.of(year, 8, 20),
                to = LocalDate.of(year, 8, 15),
            ),
        )
        val content = awaitContent(viewModel) { it.period == null }
        assertEquals(LocalDate.of(year, 8, 15), content.range.from)
        assertEquals(LocalDate.of(year, 8, 20), content.range.to)
        assertEquals(listOf(MonthKey("$year-08")), content.snapshot.months.map { it.month })
        assertEquals(200.0, content.snapshot.totalExpense, DELTA)

        val same = viewModel.uiState.value
        viewModel.handleEvent(
            AnalyticsUiEvent.RangeSelected(
                from = LocalDate.of(year, 8, 20),
                to = LocalDate.of(year, 8, 15),
            ),
        )
        advanceUntilIdle()
        assertSame(same, viewModel.uiState.value)
    }

    @Test
    fun `выбор месяца на графике включает весь месяц`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        val month = MonthKey("$year-08")
        viewModel.handleEvent(AnalyticsUiEvent.MonthSelected(month))
        val content = awaitContent(viewModel) { it.period == null }
        assertEquals(monthRange(month), content.range)
        assertEquals(listOf(month), content.snapshot.months.map { it.month })
        assertEquals(200.0, content.snapshot.totalExpense, DELTA)

        val same = viewModel.uiState.value
        viewModel.handleEvent(AnalyticsUiEvent.MonthSelected(month))
        advanceUntilIdle()
        assertSame(same, viewModel.uiState.value)
    }

    @Test
    fun `инвалидация снимка пересчитывает видимый экран и не читает скрытый`() =
        runTest(dispatcher) {
            val loader = SnapshotLoader(snapshot(febExpense = 100.0))
            val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
            val viewModel = AnalyticsViewModel(cache, buildAnalytics)
            val subscription = backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()
            awaitContent(viewModel)
            assertEquals(1, loader.calls)

            loader.value = snapshot(febExpense = 700.0)
            cache.invalidate()
            val updated = awaitContent(viewModel) { it.snapshot.totalExpense == 700.0 }
            assertEquals(700.0, updated.snapshot.totalExpense, DELTA)
            assertEquals(2, loader.calls)

            subscription.cancel()
            advanceUntilIdle()
            cache.invalidate()
            advanceUntilIdle()
            assertEquals(2, loader.calls)

            keepCollected(viewModel.uiState)
            awaitContent(viewModel) { it.snapshot.totalExpense == 700.0 }
            assertEquals(3, loader.calls)
        }

    @Test
    fun `повторная подписка без изменений не перечитывает базу`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        val subscription = backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        awaitContent(viewModel)
        assertEquals(1, loader.calls)

        subscription.cancel()
        advanceUntilIdle()
        keepCollected(viewModel.uiState)
        advanceUntilIdle()

        assertEquals(1, loader.calls)
    }

    @Test
    fun `ошибка загрузки показывает текст и Retry повторяет чтение`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot(), fail = true)
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)

        val error = awaitState(viewModel.uiState) { it is AnalyticsUiState.Error } as AnalyticsUiState.Error
        assertEquals(UiText.Res(R.string.error_unexpected), error.message)

        loader.fail = false
        viewModel.handleEvent(AnalyticsUiEvent.Retry)
        awaitContent(viewModel)
        assertEquals(2, loader.calls)
    }

    @Test
    fun `после ошибки выбор периода сам запускает загрузку`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot(), fail = true)
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitState(viewModel.uiState) { it is AnalyticsUiState.Error }

        loader.fail = false
        viewModel.handleEvent(AnalyticsUiEvent.PeriodSelected(AnalyticsPeriod.Year))

        val content = awaitContent(viewModel) { it.period == AnalyticsPeriod.Year }
        assertEquals(AnalyticsPeriod.Year.rangeIn(year), content.range)
        assertEquals(12, content.snapshot.months.size)
        assertEquals(2, loader.calls)
    }

    private fun TestScope.viewModel(loader: SnapshotLoader): AnalyticsViewModel {
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        return AnalyticsViewModel(cache, buildAnalytics)
    }

    private fun TestScope.awaitContent(
        viewModel: AnalyticsViewModel,
        predicate: (AnalyticsUiState.Content) -> Boolean = { true },
    ): AnalyticsUiState.Content = awaitState(viewModel.uiState) {
        it is AnalyticsUiState.Content && predicate(it)
    } as AnalyticsUiState.Content

    private fun snapshot(
        febExpense: Double = 100.0,
        augExpense: Double = 200.0,
        decExpense: Double = 400.0,
    ): LedgerSnapshot = LedgerSnapshot(
        transactions = listOf(
            Fixtures.tx(
                id = "t-feb",
                categoryId = "e1",
                accountId = "a1",
                amount = febExpense,
                date = "$year-02-10",
            ),
            Fixtures.tx(
                id = "t-aug",
                categoryId = "e1",
                accountId = "a1",
                amount = augExpense,
                date = "$year-08-15",
            ),
            Fixtures.tx(
                id = "t-dec",
                categoryId = "e1",
                accountId = "a1",
                amount = decExpense,
                date = "$year-12-10",
            ),
            Fixtures.tx(
                id = "t-income",
                rawType = "profit",
                categoryId = "a1",
                accountId = "i1",
                amount = 50_000.0,
                date = "$year-02-15",
            ),
        ),
        categories = listOf(
            Fixtures.account("a1"),
            Fixtures.expenseCategory("e1", "Продукты"),
            Fixtures.incomeCategory("i1", "Зарплата"),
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
    }
}
