package ru.procoins.reborn.ui.screens.accounts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountSyncReport
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.IconScope
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.repository.AccountSyncRepository
import ru.procoins.reborn.domain.usecase.CreateAccountUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.testSnapshotCache

/** Новый счёт: значения по умолчанию, иконки, валидация, сервер и ошибки. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountCreateViewModelTest {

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
    fun `новый счёт открывается с дефолтами и иконкой «Кошелёк»`() = runTest(dispatcher) {
        val viewModel = viewModel(snapshot(), FakeAccountSyncRepository())

        val state = awaitState(viewModel.uiState) { it is AccountEditUiState.Content }
            as AccountEditUiState.Content

        assertEquals("", state.name)
        assertEquals(AccountType.BankCard, state.kind)
        assertEquals("RUB", state.currency)
        assertEquals("0", state.balanceText)
        assertTrue(state.includeInBalance)
        assertTrue(state.showInReport)
        assertEquals("icon-wallet", state.iconId)
        assertEquals("icon-wallet", state.initialIconId)
        assertEquals(listOf("icon-wallet", "icon-card"), state.icons.map { it.id })
    }

    @Test
    fun `пустое имя и нечисловой баланс не уходят на сервер`() = runTest(dispatcher) {
        val repo = FakeAccountSyncRepository()
        val viewModel = viewModel(snapshot(), repo)
        awaitState(viewModel.uiState) { it is AccountEditUiState.Content }

        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value as AccountEditUiState.Content).nameError)

        viewModel.handleEvent(AccountEditUiEvent.NameChanged("Новая карта"))
        viewModel.handleEvent(AccountEditUiEvent.BalanceChanged("abc"))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()
        val state = viewModel.uiState.value as AccountEditUiState.Content
        assertFalse(state.nameError)
        assertTrue(state.balanceError)
        assertEquals("abc", state.balanceText)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `сохранение создаёт счёт, сбрасывает снимок и закрывает экран`() = runTest(dispatcher) {
        val repo = FakeAccountSyncRepository()
        val cache = testSnapshotCache(load = { snapshot() }, scope = backgroundScope)
        val viewModel = AccountCreateViewModel(
            snapshotCache = cache,
            createAccount = CreateAccountUseCase(repo),
        )
        awaitState(viewModel.uiState) { it is AccountEditUiState.Content }
        val effect = async { viewModel.uiEffect.first() }

        viewModel.handleEvent(AccountEditUiEvent.NameChanged("Карта"))
        viewModel.handleEvent(AccountEditUiEvent.KindChanged(AccountType.Saving))
        viewModel.handleEvent(AccountEditUiEvent.IconSelected("icon-card"))
        viewModel.handleEvent(AccountEditUiEvent.BalanceChanged("1500"))
        viewModel.handleEvent(AccountEditUiEvent.ShowInReportChanged(false))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()

        val draft = repo.calls.single()
        assertEquals("Карта", draft.name)
        assertEquals(AccountType.Saving, draft.kind)
        assertEquals("icon-card", draft.iconId)
        assertEquals(1_500.0, draft.balance, 0.0001)
        assertFalse(draft.showInReport)
        assertEquals(AccountEditUiEffect.Saved, effect.await())
        assertEquals(1L, cache.version.value)
    }

    @Test
    fun `ошибка сети показывается сообщением, форма остаётся открытой`() = runTest(dispatcher) {
        val repo = FakeAccountSyncRepository()
        repo.result = ApiResult.Failure(AppError.Network)
        val viewModel = viewModel(snapshot(), repo)
        awaitState(viewModel.uiState) { it is AccountEditUiState.Content }
        val effect = async { viewModel.uiEffect.first() }

        viewModel.handleEvent(AccountEditUiEvent.NameChanged("Карта"))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()

        assertEquals(
            AccountEditUiEffect.ShowMessage(UiText.Res(R.string.error_network)),
            effect.await(),
        )
        assertEquals("Карта", (viewModel.uiState.value as AccountEditUiState.Content).name)
    }

    @Test
    fun `ошибка загрузки показывает Error и Retry перечитывает снимок`() = runTest(dispatcher) {
        var fails = true
        val cache = testSnapshotCache(
            load = {
                if (fails) error("db is locked")
                snapshot()
            },
            scope = backgroundScope,
        )
        val viewModel = AccountCreateViewModel(
            snapshotCache = cache,
            createAccount = CreateAccountUseCase(FakeAccountSyncRepository()),
        )

        awaitState(viewModel.uiState) { it is AccountEditUiState.Error }
        fails = false
        viewModel.handleEvent(AccountEditUiEvent.Retry)

        awaitState(viewModel.uiState) { it is AccountEditUiState.Content }
    }

    @Test
    fun `без «Кошелька» берётся первая иконка набора`() = runTest(dispatcher) {
        val icons = listOf(icon("icon-card", "CreditCard", 10))
        val viewModel = viewModel(snapshot(icons), FakeAccountSyncRepository())

        val state = awaitState(viewModel.uiState) { it is AccountEditUiState.Content }
            as AccountEditUiState.Content

        assertEquals("icon-card", state.iconId)
    }

    private fun TestScope.viewModel(
        snapshot: LedgerSnapshot,
        repo: AccountSyncRepository,
    ): AccountCreateViewModel = AccountCreateViewModel(
        snapshotCache = testSnapshotCache(load = { snapshot }, scope = backgroundScope),
        createAccount = CreateAccountUseCase(repo),
    )

    private fun snapshot(
        icons: List<LedgerIcon> = listOf(
            icon("icon-wallet", "AccountBalanceWallet", 10),
            icon("icon-card", "CreditCard", 20),
            icon("icon-income", "Payments", 30, IconScope.Income),
        ),
    ): LedgerSnapshot = LedgerSnapshot(
        transactions = emptyList(),
        categories = emptyList(),
        subcategories = emptyList(),
        rates = Fixtures.rates,
        icons = icons,
    )

    private fun icon(
        id: String,
        iconName: String,
        position: Int,
        scope: IconScope = IconScope.Account,
    ): LedgerIcon = LedgerIcon(
        id = id,
        code = id,
        iconName = iconName,
        style = IconStyle.Outlined,
        labelRu = iconName,
        scopes = setOf(scope),
        position = position,
    )

    private class FakeAccountSyncRepository : AccountSyncRepository {
        val calls = mutableListOf<AccountDraft>()
        var result: ApiResult<Unit> = ApiResult.Ok(Unit)

        override suspend fun sync(): ApiResult<AccountSyncReport> = ApiResult.Ok(AccountSyncReport())

        override suspend fun create(draft: AccountDraft): ApiResult<Unit> {
            calls += draft
            return result
        }
    }
}
