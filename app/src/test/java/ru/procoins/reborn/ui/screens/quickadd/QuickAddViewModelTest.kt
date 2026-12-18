package ru.procoins.reborn.ui.screens.quickadd

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.AccountCard
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.usecase.AccountEdit
import ru.procoins.reborn.domain.usecase.BuildAccountCardUseCase
import ru.procoins.reborn.domain.usecase.BuildAccountsUseCase
import ru.procoins.reborn.domain.usecase.BuildBudgetsUseCase
import ru.procoins.reborn.domain.usecase.BuildPeriodRangeUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddCellsUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddIncomesUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.QuickAddPrefill
import ru.procoins.reborn.domain.usecase.UpdateAccountUseCase
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.keepCollected
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.testSnapshotCache
import java.time.LocalDate

/** Быстрый ввод: доска из снимка, жесты, шторка счета, сохранение и ошибки. */
@OptIn(ExperimentalCoroutinesApi::class)
class QuickAddViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val today: LocalDate = LocalDate.now()
    private val todayIso: String = Dates.format(today)
    private val previousMonthIso: String = Dates.format(today.minusMonths(1))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `доска собирает счета, источники дохода и ячейки за текущий месяц`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)

        val board = awaitContent(viewModel)

        assertEquals(listOf("a1", "a2"), board.accounts.map { it.id })
        assertEquals(49_200.0, board.accounts[0].balance, DELTA)
        assertEquals("RUB", board.accounts[0].currency)
        assertEquals("wallet", board.accounts[0].icon)
        assertEquals(0.0, board.accounts[1].balance, DELTA)
        assertEquals("USD", board.accounts[1].currency)

        assertEquals(listOf("i1"), board.incomes.map { it.id })
        assertEquals(50_000.0, board.incomes.single().amount, DELTA)
        assertEquals("cash", board.incomes.single().icon)

        assertEquals(listOf("e1", "e2"), board.cells.map { it.categoryId })
        assertEquals("food", board.cells[0].icon)
        assertEquals(10_000.0, board.cells[0].plan, DELTA)
        assertEquals(2_500.0, board.cells[0].fact, DELTA)
        assertEquals(25, board.cells[0].percent)
        assertTrue(board.cells[0].hasLimit)
        assertEquals(0.0, board.cells[1].plan, DELTA)
        assertEquals(300.0, board.cells[1].fact, DELTA)
        assertFalse(board.cells[1].hasLimit)
        assertEquals(0, board.cells[1].percent)
        assertFalse(board.isEmpty)
    }

    @Test
    fun `пустой снимок дает пустую доску`() = runTest(dispatcher) {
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

        val board = awaitContent(viewModel)

        assertTrue(board.isEmpty)
    }

    @Test
    fun `без подписчика база не читается`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)

        advanceUntilIdle()

        assertEquals(QuickAddUiState.Loading, viewModel.uiState.value)
        assertEquals(0, loader.calls)

        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        assertEquals(1, loader.calls)
    }

    @Test
    fun `инвалидация снимка обновляет доску и не закрывает шторку счета`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        val viewModel = QuickAddViewModel(
            snapshotCache = cache,
            buildAccounts = BuildAccountsUseCase(),
            buildCells = BuildQuickAddCellsUseCase(BuildBudgetsUseCase()),
            buildIncomes = BuildQuickAddIncomesUseCase(),
            buildPeriodRange = BuildPeriodRangeUseCase(),
            buildAccountCard = BuildAccountCardUseCase(),
            updateAccount = UpdateAccountUseCase(ledgerFor(loader.value)),
        )
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
        val card = awaitCard(viewModel)
        assertNotNull(card)

        loader.value = snapshot(accountBalance = 2_000.0)
        cache.invalidate()
        val updated = awaitState(viewModel.uiState) {
            it is QuickAddUiState.Content && it.board.accounts.first().balance == 50_200.0
        } as QuickAddUiState.Content
        assertEquals(50_200.0, updated.board.accounts.first().balance, DELTA)
        assertSame(card, viewModel.accountCard.value)
        assertEquals(2, loader.calls)
    }

    @Test
    fun `ошибка загрузки показывает текст и Retry повторяет чтение`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot(), fail = true)
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)

        val error = awaitState(viewModel.uiState) { it is QuickAddUiState.Error } as QuickAddUiState.Error
        assertEquals(UiText.Res(R.string.error_unexpected), error.message)

        loader.fail = false
        viewModel.handleEvent(QuickAddUiEvent.Retry)
        awaitContent(viewModel)
        assertEquals(2, loader.calls)
    }

    @Test
    fun `валидные пары жеста открывают форму с предзаполнением`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        val effects = backgroundScope.async {
            viewModel.uiEffect.take(3).toList()
        }
        runCurrent()

        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("a1", "e1"))
        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("a1", "a2"))
        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("i1", "a1"))
        advanceUntilIdle()

        assertEquals(
            listOf(
                QuickAddUiEffect.OpenForm(
                    QuickAddPrefill(
                        kind = TransactionKind.Expense,
                        categoryId = "e1",
                        accountId = "a1",
                        destinationId = "",
                    ),
                ),
                QuickAddUiEffect.OpenForm(
                    QuickAddPrefill(
                        kind = TransactionKind.Transfer,
                        categoryId = "",
                        accountId = "a1",
                        destinationId = "a2",
                    ),
                ),
                QuickAddUiEffect.OpenForm(
                    QuickAddPrefill(
                        kind = TransactionKind.Income,
                        categoryId = "i1",
                        accountId = "",
                        destinationId = "a1",
                    ),
                ),
            ),
            effects.await(),
        )
    }

    @Test
    fun `невалидные пары и неизвестные id не открывают форму`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("a1", "a1"))
        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("a1", "missing"))
        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("missing", "a1"))
        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("e1", "a1"))
        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("i1", "e1"))
        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("e1", "e2"))
        advanceUntilIdle()

        assertFalse(effect.isCompleted)
    }

    @Test
    fun `жест до загрузки доски не падает`() = runTest(dispatcher) {
        val viewModel = viewModel(SnapshotLoader(snapshot()))

        viewModel.handleEvent(QuickAddUiEvent.QuickAdd("a1", "e1"))
        advanceUntilIdle()

        assertEquals(QuickAddUiState.Loading, viewModel.uiState.value)
    }

    @Test
    fun `шторка счета строится из снимка и закрывается`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
        val card = awaitCard(viewModel)
        assertEquals("a1", card.account.id)
        assertEquals(49_200.0, card.balance, DELTA)
        assertTrue(card.hasOperations)
        assertEquals(1, card.days.size)
        assertEquals(47_200.0, card.days.single().total, DELTA)

        viewModel.handleEvent(QuickAddUiEvent.CloseAccount)

        assertNull(viewModel.accountCard.value)
    }

    @Test
    fun `не счет и неизвестный id не открывают шторку`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("e1"))
        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("missing"))
        advanceUntilIdle()

        assertNull(viewModel.accountCard.value)
    }

    @Test
    fun `успешное сохранение счета обновляет базу, закрывает шторку и показывает сообщение`() =
        runTest(dispatcher) {
            val snapshot = snapshot()
            val loader = SnapshotLoader(snapshot)
            val ledger = ledgerFor(snapshot)
            val viewModel = viewModel(loader, ledger)
            keepCollected(viewModel.uiState)
            awaitContent(viewModel)
            val effect = backgroundScope.async { viewModel.uiEffect.first() }
            runCurrent()
            viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
            val card = awaitCard(viewModel)
            assertEquals("a1", card.account.id)

            viewModel.handleEvent(
                QuickAddUiEvent.SaveAccount(
                    AccountEdit(
                        name = "Новый кошелек",
                        color = "#112233",
                        icon = "new",
                        currency = "RUB",
                        balance = 60_000.0,
                        includeInBalance = false,
                    ),
                ),
            )
            advanceUntilIdle()

            assertNull(viewModel.accountCard.value)
            val updated = ledger.categoriesSnapshot().first { it.id == "a1" }
            assertEquals("Новый кошелек", updated.name)
            assertEquals("#112233", updated.color)
            assertEquals("new", updated.icon)
            assertEquals("purse_done", updated.rawType)
            assertEquals(11_800.0, updated.value, DELTA)
            assertEquals(
                listOf<QuickAddUiEffect>(
                    QuickAddUiEffect.ShowMessage(UiText.Res(R.string.account_sheet_saved)),
                ),
                listOf(effect.await()),
            )
        }

    @Test
    fun `неверная правка счета оставляет шторку открытой`() = runTest(dispatcher) {
        val snapshot = snapshot()
        val loader = SnapshotLoader(snapshot)
        val viewModel = viewModel(loader, ledgerFor(snapshot))
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()
        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
        awaitCard(viewModel)
        val edit = AccountEdit(
            name = "Ок",
            color = "",
            icon = "",
            currency = "RUB",
            balance = 1_000.0,
            includeInBalance = true,
        )

        viewModel.handleEvent(QuickAddUiEvent.SaveAccount(edit.copy(name = " ")))
        viewModel.handleEvent(QuickAddUiEvent.SaveAccount(edit.copy(balance = Double.NaN)))
        viewModel.handleEvent(QuickAddUiEvent.SaveAccount(edit.copy(currency = "")))
        advanceUntilIdle()

        assertNotNull(viewModel.accountCard.value)
        assertFalse(effect.isCompleted)
    }

    @Test
    fun `сбой сохранения счета закрывает шторку и показывает ошибку`() = runTest(dispatcher) {
        val snapshot = snapshot()
        val loader = SnapshotLoader(snapshot)
        val ledger = ledgerFor(snapshot)
        ledger.updateAccountFails = true
        val viewModel = viewModel(loader, ledger)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()
        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
        awaitCard(viewModel)

        viewModel.handleEvent(
            QuickAddUiEvent.SaveAccount(
                AccountEdit(
                    name = "Ок",
                    color = "",
                    icon = "",
                    currency = "RUB",
                    balance = 1_000.0,
                    includeInBalance = true,
                ),
            ),
        )
        advanceUntilIdle()

        assertNull(viewModel.accountCard.value)
        assertEquals(
            listOf<QuickAddUiEffect>(
                QuickAddUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
            ),
            listOf(effect.await()),
        )
    }

    @Test
    fun `сохранение без открытой шторки ничего не делает`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val viewModel = viewModel(loader)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(
            QuickAddUiEvent.SaveAccount(
                AccountEdit(
                    name = "Ок",
                    color = "",
                    icon = "",
                    currency = "RUB",
                    balance = 1_000.0,
                    includeInBalance = true,
                ),
            ),
        )
        advanceUntilIdle()

        assertNull(viewModel.accountCard.value)
        assertFalse(effect.isCompleted)
    }

    @Test
    fun `тап по счету выбирает его и открывает шторку, Отмена снимает выбор`() = runTest(dispatcher) {
        val viewModel = viewModel(SnapshotLoader(snapshot()))
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
        val card = awaitCard(viewModel)
        assertEquals("a1", card.account.id)
        val selected = awaitState(viewModel.uiState) {
            it is QuickAddUiState.Content && it.board.selectedAccountId == "a1"
        } as QuickAddUiState.Content
        assertEquals("Кошелек", selected.board.selectedAccount?.name)

        viewModel.handleEvent(QuickAddUiEvent.CloseAccount)
        assertNull(viewModel.accountCard.value)
        assertEquals(
            "a1",
            (viewModel.uiState.value as QuickAddUiState.Content).board.selectedAccountId,
        )

        viewModel.handleEvent(QuickAddUiEvent.CancelSelection)
        assertNull((viewModel.uiState.value as QuickAddUiState.Content).board.selectedAccountId)
    }

    @Test
    fun `тап по статье без выбранного счета открывает расход с пустым счетом`() =
        runTest(dispatcher) {
            val viewModel = viewModel(SnapshotLoader(snapshot()))
            keepCollected(viewModel.uiState)
            awaitContent(viewModel)
            val effect = backgroundScope.async { viewModel.uiEffect.first() }
            runCurrent()

            viewModel.handleEvent(QuickAddUiEvent.TapExpense("e1"))
            advanceUntilIdle()

            assertEquals(
                QuickAddUiEffect.OpenForm(
                    QuickAddPrefill(
                        kind = TransactionKind.Expense,
                        categoryId = "e1",
                        accountId = "",
                        destinationId = "",
                    ),
                ),
                effect.await(),
            )
            assertNull((viewModel.uiState.value as QuickAddUiState.Content).board.selectedAccountId)
        }

    @Test
    fun `тап по статье с выбранным счетом переносит счет в форму и снимает выбор`() =
        runTest(dispatcher) {
            val viewModel = viewModel(SnapshotLoader(snapshot()))
            keepCollected(viewModel.uiState)
            awaitContent(viewModel)
            viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
            awaitCard(viewModel)
            viewModel.handleEvent(QuickAddUiEvent.CloseAccount)
            val effect = backgroundScope.async { viewModel.uiEffect.first() }
            runCurrent()

            viewModel.handleEvent(QuickAddUiEvent.TapExpense("e1"))
            advanceUntilIdle()

            assertEquals(
                QuickAddUiEffect.OpenForm(
                    QuickAddPrefill(
                        kind = TransactionKind.Expense,
                        categoryId = "e1",
                        accountId = "a1",
                        destinationId = "",
                    ),
                ),
                effect.await(),
            )
            assertNull((viewModel.uiState.value as QuickAddUiState.Content).board.selectedAccountId)
        }

    @Test
    fun `тап по поступлению без выбранного счета открывает доход с категорией`() =
        runTest(dispatcher) {
            val viewModel = viewModel(SnapshotLoader(snapshot()))
            keepCollected(viewModel.uiState)
            awaitContent(viewModel)
            val effect = backgroundScope.async { viewModel.uiEffect.first() }
            runCurrent()

            viewModel.handleEvent(QuickAddUiEvent.TapIncome("i1"))
            advanceUntilIdle()

            assertEquals(
                QuickAddUiEffect.OpenForm(
                    QuickAddPrefill(
                        kind = TransactionKind.Income,
                        categoryId = "i1",
                        accountId = "",
                        destinationId = "",
                    ),
                ),
                effect.await(),
            )
        }

    @Test
    fun `тап по поступлению с выбранным счетом зачисляет доход на него`() =
        runTest(dispatcher) {
            val viewModel = viewModel(SnapshotLoader(snapshot()))
            keepCollected(viewModel.uiState)
            awaitContent(viewModel)
            viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
            awaitCard(viewModel)
            viewModel.handleEvent(QuickAddUiEvent.CloseAccount)
            val effect = backgroundScope.async { viewModel.uiEffect.first() }
            runCurrent()

            viewModel.handleEvent(QuickAddUiEvent.TapIncome("i1"))
            advanceUntilIdle()

            assertEquals(
                QuickAddUiEffect.OpenForm(
                    QuickAddPrefill(
                        kind = TransactionKind.Income,
                        categoryId = "i1",
                        accountId = "",
                        destinationId = "a1",
                    ),
                ),
                effect.await(),
            )
            assertNull((viewModel.uiState.value as QuickAddUiState.Content).board.selectedAccountId)
        }

    @Test
    fun `тап не по своему виду и неизвестные id не открывают форму`() = runTest(dispatcher) {
        val viewModel = viewModel(SnapshotLoader(snapshot()))
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(QuickAddUiEvent.TapExpense("i1"))
        viewModel.handleEvent(QuickAddUiEvent.TapExpense("missing"))
        viewModel.handleEvent(QuickAddUiEvent.TapIncome("e1"))
        viewModel.handleEvent(QuickAddUiEvent.TapIncome("missing"))
        advanceUntilIdle()

        assertFalse(effect.isCompleted)
    }

    private fun TestScope.viewModel(
        loader: SnapshotLoader,
        ledger: FakeLedgerRepository = ledgerFor(loader.value),
    ): QuickAddViewModel {
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        return QuickAddViewModel(
            snapshotCache = cache,
            buildAccounts = BuildAccountsUseCase(),
            buildCells = BuildQuickAddCellsUseCase(BuildBudgetsUseCase()),
            buildIncomes = BuildQuickAddIncomesUseCase(),
            buildPeriodRange = BuildPeriodRangeUseCase(),
            buildAccountCard = BuildAccountCardUseCase(),
            updateAccount = UpdateAccountUseCase(ledger),
        )
    }

    private suspend fun TestScope.awaitContent(viewModel: QuickAddViewModel) =
        awaitState(viewModel.uiState) { it is QuickAddUiState.Content }
            .let { (it as QuickAddUiState.Content).board }

    private suspend fun TestScope.awaitCard(viewModel: QuickAddViewModel): AccountCard =
        awaitState(viewModel.accountCard) { it != null } as AccountCard

    private fun ledgerFor(snapshot: LedgerSnapshot) = FakeLedgerRepository(
        categories = snapshot.categories,
        transactions = snapshot.transactions,
        budgets = snapshot.budgets,
        subcategories = snapshot.subcategories,
    )

    private fun snapshot(accountBalance: Double = 1_000.0): LedgerSnapshot = LedgerSnapshot(
        transactions = listOf(
            Fixtures.tx(
                id = "tx-food",
                categoryId = "e1",
                accountId = "a1",
                amount = 2_500.0,
                date = todayIso,
            ),
            Fixtures.tx(
                id = "tx-cafe",
                categoryId = "e2",
                accountId = "a1",
                amount = 300.0,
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
            Fixtures.tx(
                id = "tx-old-salary",
                rawType = "profit",
                categoryId = "a1",
                accountId = "i1",
                amount = 1_000.0,
                date = previousMonthIso,
            ),
        ),
        categories = listOf(
            Fixtures.account(
                id = "a1",
                name = "Кошелек",
                currency = "RUB",
                value = accountBalance,
                position = 0,
                subtype = "cash",
                icon = "wallet",
            ),
            Fixtures.account(
                id = "a2",
                name = "Доллары",
                currency = "USD",
                position = 1,
            ),
            Fixtures.expenseCategory("e1", "Продукты", value = 10_000.0, position = 0)
                .copy(icon = "food"),
            Fixtures.expenseCategory("e2", "Кафе", value = 0.0, position = 1),
            Fixtures.incomeCategory("i1", "Зарплата").copy(position = 0, icon = "cash"),
            Fixtures.incomeCategory("i2", "Проценты").copy(position = 1, status = 0),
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
