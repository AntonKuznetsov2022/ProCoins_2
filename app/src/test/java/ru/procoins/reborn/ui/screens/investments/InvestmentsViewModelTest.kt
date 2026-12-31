package ru.procoins.reborn.ui.screens.investments

import java.time.LocalDateTime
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSyncReport
import ru.procoins.reborn.domain.model.Quote
import ru.procoins.reborn.domain.model.Security
import ru.procoins.reborn.domain.model.SecurityQuote
import ru.procoins.reborn.domain.model.SecurityType
import ru.procoins.reborn.domain.repository.InvestmentRepository
import ru.procoins.reborn.domain.repository.MarketRepository
import ru.procoins.reborn.domain.usecase.DeleteInvestmentUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.ObserveInvestmentsUseCase
import ru.procoins.reborn.domain.usecase.ObserveSecuritiesUseCase
import ru.procoins.reborn.domain.usecase.RefreshMarketDataUseCase
import ru.procoins.reborn.domain.usecase.SaveInvestmentUseCase
import ru.procoins.reborn.domain.usecase.RefreshInvestmentsUseCase
import ru.procoins.reborn.ui.model.UiText

/** Экран «Инвестиции» без отдельного входа: бумаги, курсы, операции и форма. */
@OptIn(ExperimentalCoroutinesApi::class)
class InvestmentsViewModelTest {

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
    fun `экран сразу открывает список и обновляет инвестиции без отправки`() = runTest(dispatcher) {
        val harness = Harness()
        advanceUntilIdle()

        val state = harness.content()
        assertEquals(InvestmentsMode.List, state.mode)
        assertEquals(listOf("RUB", "USD"), state.rates.map { it.code })
        assertTrue(harness.investments.refreshCalls >= 1)
        assertEquals(0, harness.investments.syncCalls)
    }

    @Test
    fun `бумаги фильтруются по типу и запросу, карточка открывается шторкой и закрывается`() = runTest(dispatcher) {
        val harness = Harness(
            securities = listOf(
                securityQuote("SBER", SecurityType.Stock, 277.98),
                securityQuote("SU26238", SecurityType.Bond, 92.95, bondType = "ОФЗ"),
            ),
        )
        advanceUntilIdle()
        val initial = harness.content()
        assertEquals(InvestmentsMode.List, initial.mode)
        assertEquals(2, initial.allSecurities.size)

        harness.viewModel.handleEvent(InvestmentsUiEvent.QueryChanged("sber"))
        advanceUntilIdle()
        assertEquals(listOf("SBER"), harness.content().securities.map { it.secid })

        harness.viewModel.handleEvent(InvestmentsUiEvent.QueryChanged(""))
        harness.viewModel.handleEvent(InvestmentsUiEvent.TypeFilterChanged(SecurityType.Bond))
        advanceUntilIdle()
        assertEquals(listOf("SU26238"), harness.content().securities.map { it.secid })

        harness.viewModel.handleEvent(InvestmentsUiEvent.SecurityOpen("SU26238"))
        advanceUntilIdle()
        assertEquals(InvestmentsMode.List, harness.content().mode)
        assertEquals("SU26238", harness.content().selectedSecurity?.secid)

        harness.viewModel.handleEvent(InvestmentsUiEvent.SecurityDismiss)
        advanceUntilIdle()
        assertEquals(InvestmentsMode.List, harness.content().mode)
        assertNull(harness.content().selectedSecurity)
    }

    @Test
    fun `форма проверяет поля, сохраняет черновик и закрывается`() = runTest(dispatcher) {
        val harness = Harness(securities = listOf(securityQuote("SBER", SecurityType.Stock, 277.98)))
        advanceUntilIdle()

        harness.viewModel.handleEvent(InvestmentsUiEvent.AddOperation)
        advanceUntilIdle()
        val emptyForm = harness.content()
        assertEquals(InvestmentsMode.Form, emptyForm.mode)
        assertEquals("2026-12-25", emptyForm.form?.data)
        assertEquals("15:00", emptyForm.form?.time)

        harness.viewModel.handleEvent(InvestmentsUiEvent.FormSave)
        advanceUntilIdle()
        assertTrue(harness.investments.savedDrafts.isEmpty())
        assertEquals(UiText.Res(R.string.invest_error_security), harness.content().form?.error)

        harness.viewModel.handleEvent(InvestmentsUiEvent.FormSecurityChanged("SBER"))
        harness.viewModel.handleEvent(InvestmentsUiEvent.FormAccountChanged("Брокерский"))
        harness.viewModel.handleEvent(InvestmentsUiEvent.FormQtyChanged("2"))
        harness.viewModel.handleEvent(InvestmentsUiEvent.FormPriceChanged("270"))
        harness.viewModel.handleEvent(InvestmentsUiEvent.FormValueChanged("540"))
        harness.viewModel.handleEvent(InvestmentsUiEvent.FormSave)
        advanceUntilIdle()

        val saved = harness.investments.savedDrafts.single()
        assertEquals("generated-id", saved.clientId)
        assertEquals("SBER", saved.security)
        assertEquals("Брокерский", saved.account)
        assertEquals(2.0, saved.qty, 0.0)
        assertEquals(270.0, saved.price, 0.0)
        assertEquals(540.0, saved.value, 0.0)

        val afterSave = harness.content()
        assertEquals(InvestmentsMode.List, afterSave.mode)
        assertEquals(InvestmentsTab.Operations, afterSave.tab)
        assertNull(afterSave.form)
        assertEquals(0, harness.investments.syncCalls)
    }

    @Test
    fun `редактирование и мягкое удаление операции`() = runTest(dispatcher) {
        val harness = Harness(operations = listOf(investment("cid-1")))
        advanceUntilIdle()
        assertEquals(1, harness.content().operations.size)

        harness.viewModel.handleEvent(InvestmentsUiEvent.OperationOpen("cid-1"))
        advanceUntilIdle()
        assertEquals(InvestmentsMode.Form, harness.content().mode)
        assertEquals("cid-1", harness.content().form?.clientId)

        harness.viewModel.handleEvent(InvestmentsUiEvent.FormDelete)
        advanceUntilIdle()
        assertEquals(listOf("cid-1"), harness.investments.deleteCalls)
        assertEquals(InvestmentsMode.List, harness.content().mode)
        assertEquals(InvestmentsTab.Operations, harness.content().tab)
        assertNull(harness.content().form)
        assertEquals(0, harness.investments.syncCalls)
    }

    private class Harness(
        securities: List<SecurityQuote> = emptyList(),
        operations: List<Investment> = emptyList(),
    ) {
        val market = FakeMarketRepository().apply { this.securities.value = securities }
        val investments = FakeInvestmentRepository().apply {
            this.operations.value = operations
        }
        private val session = FakeSessionRepository().apply { rates = mapOf("USD" to 82.0458) }

        val viewModel = InvestmentsViewModel(
            getRates = GetRatesUseCase(session),
            observeSecurities = ObserveSecuritiesUseCase(market),
            observeInvestments = ObserveInvestmentsUseCase(investments),
            refreshMarketData = RefreshMarketDataUseCase(market, clock = { 0L }, intervalMs = 0L),
            saveInvestment = SaveInvestmentUseCase(investments, newClientId = { "generated-id" }),
            deleteInvestment = DeleteInvestmentUseCase(investments),
            refreshInvestments = RefreshInvestmentsUseCase(investments),
            now = { LocalDateTime.of(2026, 12, 25, 15, 0) },
        )

        fun content(): InvestmentsUiState.Content = viewModel.uiState.value as InvestmentsUiState.Content
    }

    private class FakeMarketRepository : MarketRepository {
        val securities = MutableStateFlow<List<SecurityQuote>>(emptyList())
        var refreshCalls = 0

        override fun observeSecurities(): Flow<List<SecurityQuote>> = securities
        override suspend fun refresh(): ApiResult<Unit> {
            refreshCalls++
            return ApiResult.Ok(Unit)
        }
    }

    private class FakeInvestmentRepository : InvestmentRepository {
        val operations = MutableStateFlow<List<Investment>>(emptyList())
        val savedDrafts = mutableListOf<InvestmentDraft>()
        val deleteCalls = mutableListOf<String>()
        var syncCalls = 0
        var refreshCalls = 0

        override fun observeInvestments(): Flow<List<Investment>> = operations
        override suspend fun save(draft: InvestmentDraft): ApiResult<Unit> {
            savedDrafts += draft
            return ApiResult.Ok(Unit)
        }
        override suspend fun delete(clientId: String): ApiResult<Unit> {
            deleteCalls += clientId
            return ApiResult.Ok(Unit)
        }
        override suspend fun sync(): ApiResult<InvestmentSyncReport> {
            syncCalls++
            return ApiResult.Ok(InvestmentSyncReport())
        }
        override suspend fun pull(): ApiResult<Int> {
            refreshCalls++
            return ApiResult.Ok(0)
        }
    }

    private fun securityQuote(
        secid: String,
        type: SecurityType,
        value: Double,
        bondType: String = "",
    ): SecurityQuote = SecurityQuote(
        security = Security(
            secid = secid,
            shortName = "Бумага $secid",
            secName = "Полное имя $secid",
            type = type,
            board = "TQBR",
            instrId = "",
            faceUnit = "",
            bondType = bondType,
            status = 1,
            updated = "2026-12-25 11:13:46.110Z",
        ),
        quote = Quote(
            secid = secid,
            type = type,
            value = value,
            change = 1.0,
            changePct = 1.0,
            last = value,
            marketPrice = value,
            accruedInt = 0.0,
            currentValue = value,
            lastChangePrc = 0.0,
            lastChange = 0.0,
            updatedAt = "2026-12-25 11:36:50.691Z",
        ),
    )

    private fun investment(clientId: String): Investment = Investment(
        owner = "owner-A",
        clientId = clientId,
        serverId = "srv-$clientId",
        type = "buy",
        security = "SBER",
        account = "Брокерский",
        qty = 10.0,
        price = 270.0,
        value = 2700.0,
        data = "2026-12-12",
        time = "14:30",
        status = 1,
        serverUpdated = "2026-12-12 11:00:00.000Z",
        dirty = false,
    )
}
