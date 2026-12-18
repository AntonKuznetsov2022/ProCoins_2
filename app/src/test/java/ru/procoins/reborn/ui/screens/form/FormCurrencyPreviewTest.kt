package ru.procoins.reborn.ui.screens.form

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.ReceiptSource
import ru.procoins.reborn.domain.repository.SessionRepository
import ru.procoins.reborn.domain.usecase.BuildCheckoutFromReceiptUseCase
import ru.procoins.reborn.domain.usecase.FetchReceiptUseCase
import ru.procoins.reborn.domain.usecase.CreateTagUseCase
import ru.procoins.reborn.domain.usecase.DeleteSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.DeleteTransactionUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.LoadAllSubcategoriesUseCase
import ru.procoins.reborn.domain.usecase.LoadTransactionFormUseCase
import ru.procoins.reborn.domain.usecase.SaveCheckoutUseCase
import ru.procoins.reborn.domain.usecase.SaveSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.SaveTransactionUseCase

/**
 * Валютный счёт в форме: под полем суммы виден курс валюты из того же кэша, по которому
 * операция сохраняется, и рублёвый эквивалент введённой суммы. Для рублёвого счёта
 * пересчёт не показывается.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FormCurrencyPreviewTest {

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
    fun `валютный счет показывает курс и рубли введенной суммы`() = runTest(dispatcher) {
        val viewModel = viewModel(accountId = "a2")
        advanceUntilIdle()

        val state = content(viewModel)
        assertEquals("USD", state.currency)
        assertEquals(RATE, state.exchangeRate ?: 0.0, DELTA)

        val line = state.editableAmountLine ?: error("у новой операции одна строка")
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "600"))
        advanceUntilIdle()

        val filled = content(viewModel)
        assertEquals(600.0, filled.total, DELTA)
        assertEquals(600.0 * RATE, filled.rubTotal ?: 0.0, DELTA)
    }

    @Test
    fun `рублевый счет не показывает курс и пересчет`() = runTest(dispatcher) {
        val viewModel = viewModel(accountId = "a1")
        advanceUntilIdle()

        val state = content(viewModel)
        assertEquals("RUB", state.currency)
        assertNull(state.exchangeRate)
        assertNull(state.rubTotal)
    }

    @Test
    fun `смена счета меняет курс и рублевый эквивалент`() = runTest(dispatcher) {
        val viewModel = viewModel(accountId = "a2")
        advanceUntilIdle()
        val line = content(viewModel).editableAmountLine ?: error("у новой операции одна строка")
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "600"))
        advanceUntilIdle()

        viewModel.handleEvent(FormUiEvent.AccountSelected("a1"))
        val rub = content(viewModel)
        assertNull(rub.exchangeRate)
        assertNull(rub.rubTotal)

        viewModel.handleEvent(FormUiEvent.AccountSelected("a2"))
        val usd = content(viewModel)
        assertEquals(RATE, usd.exchangeRate ?: 0.0, DELTA)
        assertEquals(600.0 * RATE, usd.rubTotal ?: 0.0, DELTA)
    }

    @Test
    fun `рублевый эквивалент считается по итогу нескольких строк`() = runTest(dispatcher) {
        val viewModel = viewModel(accountId = "a2")
        advanceUntilIdle()
        viewModel.handleEvent(FormUiEvent.LineAdded)
        advanceUntilIdle()

        val state = content(viewModel)
        assertEquals(2, state.lines.size)
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(state.lines[0].key, "100"))
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(state.lines[1].key, "200"))
        advanceUntilIdle()

        val filled = content(viewModel)
        assertEquals(300.0, filled.total, DELTA)
        assertEquals(300.0 * RATE, filled.rubTotal ?: 0.0, DELTA)
    }

    @Test
    fun `смена вида операции берет валюту статьи у дохода`() = runTest(dispatcher) {
        val viewModel = viewModel(accountId = "a2")
        advanceUntilIdle()

        viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Income))
        advanceUntilIdle()

        val state = content(viewModel)
        // У дохода валюта — из статьи (i1, RUB), а не из счёта зачисления (a2, USD).
        assertEquals("RUB", state.currency)
        assertNull(state.exchangeRate)
    }

    private fun content(viewModel: TransactionFormViewModel): FormUiState.Content =
        viewModel.uiState.value as? FormUiState.Content ?: error("форма не загружена")

    private fun viewModel(accountId: String): TransactionFormViewModel {
        val ledger = FakeLedgerRepository(
            categories = listOf(
                Fixtures.account("a1", "Рубли", currency = "RUB", position = 0),
                Fixtures.account("a2", "Доллары", currency = "USD", position = 1),
                Fixtures.expenseCategory("e1", "Продукты"),
                Fixtures.incomeCategory("i1", "Зарплата"),
            ),
        )
        return TransactionFormViewModel(
            transactionId = null,
            initialKind = TransactionKind.Expense,
            prefillAccountId = accountId,
            loadForm = LoadTransactionFormUseCase(ledger),
            loadAllSubcategories = LoadAllSubcategoriesUseCase(ledger),
            saveCheckout = SaveCheckoutUseCase(ledger),
            saveSplitPurchase = SaveSplitPurchaseUseCase(ledger),
            saveTransaction = SaveTransactionUseCase(ledger),
            deleteTransaction = DeleteTransactionUseCase(ledger),
            deleteSplitPurchase = DeleteSplitPurchaseUseCase(ledger),
            createTag = CreateTagUseCase(ledger),
            getRates = GetRatesUseCase(RatesSession()),
            fetchReceipt = FetchReceiptUseCase(NoReceiptSource),
            buildFromReceipt = BuildCheckoutFromReceiptUseCase(),
        )
    }

    private class RatesSession : SessionRepository {
        private val sessionFlow = MutableStateFlow<Session?>(Session("u1", "s1", "", "a@b.c"))
        override val session: Flow<Session?> = sessionFlow
        override val lastSyncAt: Flow<Long?> = MutableStateFlow(null)
        override val autoSync: Flow<Boolean> = MutableStateFlow(true)
        override val themeMode: Flow<ThemeMode> = MutableStateFlow(ThemeMode.System)

        override suspend fun currentSession(): Session? = sessionFlow.value
        override suspend fun saveSession(session: Session) {
            sessionFlow.value = session
        }

        override suspend fun clearSession() {
            sessionFlow.value = null
        }

        override suspend fun markSynced(at: Long) = Unit
        override suspend fun setAutoSync(enabled: Boolean) = Unit
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun cachedRates(): Map<String, Double> = mapOf("USD" to RATE)
        override suspend fun saveRates(rates: Map<String, Double>) = Unit
    }

    private object NoReceiptSource : ReceiptSource {
        override suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt> =
            ApiResult.Failure(AppError.Unexpected("не используется в тесте"))
    }

    private companion object {
        const val RATE = 90.0
        const val DELTA = 0.001
    }
}
