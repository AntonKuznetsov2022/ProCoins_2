package ru.procoins.reborn.ui.screens.accounts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.IconScope
import ru.procoins.reborn.domain.usecase.BuildAccountCardUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.domain.usecase.UpdateAccountUseCase
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.format.parseAmountInput
import ru.procoins.reborn.ui.icon.AccountIconImages
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.testSnapshotCache
import java.time.LocalDate

/** Правка счёта на отдельном экране: загрузка, поля, валидация и сохранение. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountEditViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val todayIso: String = Dates.format(LocalDate.now())

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `загружает счёт и только иконки счетов из снимка`() = runTest(dispatcher) {
        val snapshot = snapshot()
        val loader = SnapshotLoader(snapshot)
        val requested = mutableListOf<String>()
        val viewModel = viewModel(
            loader = loader,
            accountIconImages = AccountIconImages { icons ->
                requested += icons.map { it.id }
                emptyMap()
            },
        )

        val content = awaitContent(viewModel)

        assertEquals("Кошелёк", content.name)
        assertEquals(AccountType.Cash, content.kind)
        assertEquals("wallet", content.iconId)
        assertEquals("wallet", content.initialIconId)
        assertEquals("RUB", content.currency)
        assertEquals(48_500.0, parseAmountInput(content.balanceText) ?: -1.0, DELTA)
        assertTrue(content.includeInBalance)
        assertFalse(content.nameError)
        assertFalse(content.balanceError)
        assertEquals(listOf("wallet", "card"), content.icons.map { it.id })
        assertFalse(content.icons.any { it.id == "expense" })
        advanceUntilIdle()
        assertEquals(listOf("wallet", "card"), requested)
    }

    @Test
    fun `ошибка чтения показывает Error, Retry перечитывает снимок`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot(), fail = true)
        val viewModel = viewModel(loader)

        val error = awaitState(viewModel.uiState) { it is AccountEditUiState.Error }
            as AccountEditUiState.Error
        assertEquals(UiText.Res(R.string.error_unexpected), error.message)
        assertEquals(1, loader.calls)

        loader.fail = false
        viewModel.handleEvent(AccountEditUiEvent.Retry)
        awaitContent(viewModel)
        assertEquals(2, loader.calls)
    }

    @Test
    fun `неизвестный счёт показывает Error`() = runTest(dispatcher) {
        val viewModel = viewModel(SnapshotLoader(snapshot()), accountId = "missing")
        val error = awaitState(viewModel.uiState) { it is AccountEditUiState.Error }
        assertNotNull(error)
    }

    @Test
    fun `события меняют поля`() = runTest(dispatcher) {
        val viewModel = viewModel(SnapshotLoader(snapshot()))
        awaitContent(viewModel)

        viewModel.handleEvent(AccountEditUiEvent.NameChanged("Наличные"))
        viewModel.handleEvent(AccountEditUiEvent.KindChanged(AccountType.BankCard))
        viewModel.handleEvent(AccountEditUiEvent.IconSelected("card"))
        viewModel.handleEvent(AccountEditUiEvent.CurrencyChanged("USD"))
        viewModel.handleEvent(AccountEditUiEvent.BalanceChanged("2000"))
        viewModel.handleEvent(AccountEditUiEvent.IncludeInBalanceChanged(false))
        viewModel.handleEvent(AccountEditUiEvent.ShowInReportChanged(false))

        val content = viewModel.uiState.value as AccountEditUiState.Content
        assertEquals("Наличные", content.name)
        assertEquals(AccountType.BankCard, content.kind)
        assertEquals("card", content.iconId)
        assertEquals("USD", content.currency)
        assertEquals("2000", content.balanceText)
        assertFalse(content.includeInBalance)
        assertFalse(content.showInReport)
    }

    @Test
    fun `сохранение пишет поля, меняет снимок и отдаёт Saved`() = runTest(dispatcher) {
        val base = snapshot()
        val ledger = ledgerFor(base)
        val loader = SnapshotLoader(base)
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        val viewModel = viewModel(loader, ledger, cache = cache)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(AccountEditUiEvent.NameChanged("  Новый кошелёк  "))
        viewModel.handleEvent(AccountEditUiEvent.KindChanged(AccountType.BankCard))
        viewModel.handleEvent(AccountEditUiEvent.IconSelected("new"))
        viewModel.handleEvent(AccountEditUiEvent.BalanceChanged("60000"))
        viewModel.handleEvent(AccountEditUiEvent.IncludeInBalanceChanged(false))
        viewModel.handleEvent(AccountEditUiEvent.ShowInReportChanged(false))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()

        val updated = ledger.categoriesSnapshot().first { it.id == "a1" }
        assertEquals("Новый кошелёк", updated.name)
        assertEquals("card", updated.subtype)
        assertEquals("new", updated.icon)
        assertEquals("purse_done", updated.rawType)
        assertFalse(updated.showInReport)
        assertEquals(12_500.0, updated.value, DELTA)
        assertEquals(AccountEditUiEffect.Saved, effect.await())
        assertEquals(1L, cache.version.value)
    }

    @Test
    fun `правка без смены отчётности не перечитывает базу`() = runTest(dispatcher) {
        val base = snapshot()
        val ledger = ledgerFor(base)
        val loader = SnapshotLoader(base)
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        val viewModel = viewModel(loader, ledger, cache = cache)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()
        assertEquals(1, loader.calls)

        viewModel.handleEvent(AccountEditUiEvent.NameChanged("  Новый кошелёк  "))
        viewModel.handleEvent(AccountEditUiEvent.BalanceChanged("60000"))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()

        assertEquals(12_500.0, ledger.categoriesSnapshot().first { it.id == "a1" }.value, DELTA)
        assertEquals(AccountEditUiEffect.Saved, effect.await())
        // Точечная правка счёта не перечитала снимок базы.
        assertEquals(1, loader.calls)
    }

    @Test
    fun `пустое имя подсвечивает поле и не пишет счёт`() = runTest(dispatcher) {
        val base = snapshot()
        val ledger = ledgerFor(base)
        val viewModel = viewModel(SnapshotLoader(base), ledger)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(AccountEditUiEvent.NameChanged("   "))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()

        val content = viewModel.uiState.value as AccountEditUiState.Content
        assertTrue(content.nameError)
        assertFalse(content.balanceError)
        assertEquals("Кошелёк", ledger.categoriesSnapshot().first { it.id == "a1" }.name)
        assertFalse(effect.isCompleted)
    }

    @Test
    fun `нечисловой баланс подсвечивает поле`() = runTest(dispatcher) {
        val base = snapshot()
        val ledger = ledgerFor(base)
        val viewModel = viewModel(SnapshotLoader(base), ledger)
        awaitContent(viewModel)

        viewModel.handleEvent(AccountEditUiEvent.BalanceChanged("abc"))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()

        val content = viewModel.uiState.value as AccountEditUiState.Content
        assertFalse(content.nameError)
        assertTrue(content.balanceError)
        assertEquals(1_000.0, ledger.categoriesSnapshot().first { it.id == "a1" }.value, DELTA)
    }

    @Test
    fun `пустая валюта показывает ошибку сохранения`() = runTest(dispatcher) {
        val viewModel = viewModel(SnapshotLoader(snapshot()))
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(AccountEditUiEvent.CurrencyChanged(""))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()

        assertEquals(
            AccountEditUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
            effect.await(),
        )
    }

    @Test
    fun `сбой записи показывает сообщение и оставляет экран открытым`() = runTest(dispatcher) {
        val base = snapshot()
        val ledger = ledgerFor(base)
        ledger.updateAccountFails = true
        val viewModel = viewModel(SnapshotLoader(base), ledger)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()

        assertEquals(
            AccountEditUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
            effect.await(),
        )
        assertTrue(viewModel.uiState.value is AccountEditUiState.Content)
    }

    @Test
    fun `ввод снова разрешает сохранение после ошибки поля`() = runTest(dispatcher) {
        val viewModel = viewModel(SnapshotLoader(snapshot()))
        awaitContent(viewModel)
        viewModel.handleEvent(AccountEditUiEvent.NameChanged(" "))
        viewModel.handleEvent(AccountEditUiEvent.BalanceChanged("x"))
        viewModel.handleEvent(AccountEditUiEvent.Save)
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value as AccountEditUiState.Content).nameError)

        viewModel.handleEvent(AccountEditUiEvent.NameChanged("Ок"))
        viewModel.handleEvent(AccountEditUiEvent.BalanceChanged("100"))
        val content = viewModel.uiState.value as AccountEditUiState.Content
        assertFalse(content.nameError)
        assertFalse(content.balanceError)
    }

    private fun ledgerFor(snapshot: LedgerSnapshot) = FakeLedgerRepository(
        categories = snapshot.categories,
        transactions = snapshot.transactions,
        budgets = snapshot.budgets,
        subcategories = snapshot.subcategories,
        icons = snapshot.icons,
    )

    private fun TestScope.viewModel(
        loader: SnapshotLoader,
        ledger: FakeLedgerRepository = ledgerFor(loader.value),
        cache: LedgerSnapshotCache? = null,
        accountIconImages: AccountIconImages = AccountIconImages { emptyMap() },
        accountId: String = "a1",
    ): AccountEditViewModel = AccountEditViewModel(
        accountId = accountId,
        snapshotCache = cache ?: testSnapshotCache(load = { loader.load() }, scope = backgroundScope),
        buildAccountCard = BuildAccountCardUseCase(),
        updateAccount = UpdateAccountUseCase(ledger),
        accountIconImages = accountIconImages,
    )

    private suspend fun TestScope.awaitContent(viewModel: AccountEditViewModel) =
        awaitState(viewModel.uiState) { it is AccountEditUiState.Content } as AccountEditUiState.Content

    private fun snapshot(): LedgerSnapshot = LedgerSnapshot(
        transactions = listOf(
            Fixtures.tx(
                id = "tx-food",
                categoryId = "e1",
                accountId = "a1",
                amount = 2_500.0,
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-salary",
                rawType = "profit",
                categoryId = "a1",
                accountId = "i1",
                amount = 50_000.0,
                date = todayIso,
            ),
        ),
        categories = listOf(
            Fixtures.account(
                id = "a1",
                name = "Кошелёк",
                currency = "RUB",
                value = 1_000.0,
                position = 0,
                subtype = "cash",
                icon = "wallet",
            ),
            Fixtures.account(id = "a2", name = "Доллары", currency = "USD", position = 1),
            Fixtures.expenseCategory("e1", "Продукты", value = 10_000.0, position = 0),
            Fixtures.incomeCategory("i1", "Зарплата"),
        ),
        subcategories = emptyList(),
        rates = Fixtures.rates,
        icons = listOf(
            Fixtures.icon(id = "wallet", iconName = "CreditCard", labelRu = "Кошелёк"),
            Fixtures.icon(id = "card", iconName = "CreditCard", labelRu = "Банковская карта", position = 1),
            Fixtures.icon(
                id = "expense",
                iconName = "ShoppingCart",
                labelRu = "Продукты",
                scopes = setOf(IconScope.Expense),
                position = 2,
            ),
        ),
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
        const val DELTA = 0.001
    }
}
