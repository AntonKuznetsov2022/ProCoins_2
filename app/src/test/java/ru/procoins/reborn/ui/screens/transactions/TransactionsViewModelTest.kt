package ru.procoins.reborn.ui.screens.transactions

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.repository.SessionRepository
import ru.procoins.reborn.domain.usecase.CopyTransactionUseCase
import ru.procoins.reborn.domain.usecase.DeleteSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.DeleteTransactionUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.LoadOperationTagsUseCase
import ru.procoins.reborn.domain.usecase.ObserveCategoriesUseCase
import ru.procoins.reborn.domain.usecase.ObserveMonthTransactionsUseCase
import ru.procoins.reborn.domain.usecase.ObserveSubcategoriesUseCase

/**
 * Состояние вкладки «Операции» в SavedStateHandle: месяц и вид переключаются событиями,
 * а вход на вкладку сбрасывает их к списку текущего месяца и чистит выбранный день.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `вход на вкладку сбрасывает месяц календарь и выбранный день`() = runTest(dispatcher) {
        val handle = SavedStateHandle(
            mapOf(
                TRANSACTIONS_MONTH to "2025-03",
                TRANSACTIONS_VIEW_MODE to TransactionsViewMode.Calendar.name,
                TRANSACTIONS_SELECTED_DATE to "2025-03-10",
            )
        )
        val viewModel = viewModel(handle)
        advanceUntilIdle()
        val restored = viewModel.awaitContent {
            it.month == MonthKey("2025-03") && it.viewMode == TransactionsViewMode.Calendar
        }
        assertEquals("2025-03-10", restored.selectedDate)

        resetTransactionsTabToDefaults(handle, MonthKey("2026-12"))
        advanceUntilIdle()
        val reset = viewModel.awaitContent {
            it.month == MonthKey("2026-12") && it.viewMode == TransactionsViewMode.List
        }
        assertNull(reset.selectedDate)
        assertEquals("2026-12", handle.get<String>(TRANSACTIONS_MONTH))
        assertEquals(TransactionsViewMode.List.name, handle.get<String>(TRANSACTIONS_VIEW_MODE))
        assertNull(handle.get<String>(TRANSACTIONS_SELECTED_DATE))
    }

    @Test
    fun `смена месяца и вида переключает экран и сохраняется в SavedStateHandle`() =
        runTest(dispatcher) {
            val handle = SavedStateHandle()
            val viewModel = viewModel(handle)
            advanceUntilIdle()
            val initial = viewModel.awaitContent { it.viewMode == TransactionsViewMode.List }
            assertEquals(MonthKey.current(), initial.month)
            assertEquals(TransactionsFilter.All, initial.filter)

            viewModel.handleEvent(TransactionsUiEvent.NextMonth)
            advanceUntilIdle()
            val next = viewModel.awaitContent { it.month == initial.month.next() }
            assertEquals(next.month.value, handle.get<String>(TRANSACTIONS_MONTH))

            viewModel.handleEvent(TransactionsUiEvent.ToggleViewMode)
            advanceUntilIdle()
            val calendar = viewModel.awaitContent { it.viewMode == TransactionsViewMode.Calendar }
            assertEquals(TransactionsViewMode.Calendar.name, handle.get<String>(TRANSACTIONS_VIEW_MODE))
            assertNull(calendar.selectedDate)
        }

    private fun viewModel(handle: SavedStateHandle): TransactionsViewModel {
        val ledger = FakeLedgerRepository()
        val session = StubSession()
        return TransactionsViewModel(
            savedStateHandle = handle,
            observeMonth = ObserveMonthTransactionsUseCase(ledger),
            observeCategories = ObserveCategoriesUseCase(ledger),
            observeSubcategories = ObserveSubcategoriesUseCase(ledger),
            loadOperationTags = LoadOperationTagsUseCase(ledger),
            getRates = GetRatesUseCase(session),
            deleteTransaction = DeleteTransactionUseCase(ledger),
            deleteSplitPurchase = DeleteSplitPurchaseUseCase(ledger),
            copyTransaction = CopyTransactionUseCase(ledger),
        )
    }

    private suspend fun TransactionsViewModel.awaitContent(
        predicate: (TransactionsUiState.Content) -> Boolean,
    ): TransactionsUiState.Content = uiState
        .filterIsInstance<TransactionsUiState.Content>()
        .first(predicate)

    private class StubSession : SessionRepository {
        override val session: Flow<Session?> = MutableStateFlow(null)
        override val lastSyncAt: Flow<Long?> = MutableStateFlow(null)
        override val autoSync: Flow<Boolean> = MutableStateFlow(true)
        override val themeMode: Flow<ThemeMode> = MutableStateFlow(ThemeMode.System)

        override suspend fun currentSession(): Session? = null
        override suspend fun saveSession(session: Session) = Unit
        override suspend fun clearSession() = Unit
        override suspend fun markSynced(at: Long) = Unit
        override suspend fun setAutoSync(enabled: Boolean) = Unit
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun cachedRates(): Map<String, Double>? = null
        override suspend fun saveRates(rates: Map<String, Double>) = Unit
    }
}
