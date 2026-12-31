package ru.procoins.reborn.ui.screens.quickadd

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.AccountCard
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.usecase.BuildAccountCardUseCase
import ru.procoins.reborn.domain.usecase.BuildAccountsUseCase
import ru.procoins.reborn.domain.usecase.BuildBudgetsUseCase
import ru.procoins.reborn.domain.usecase.BuildPeriodRangeUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddCellsUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddIncomesUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.domain.usecase.ObserveDefaultAccountUseCase
import ru.procoins.reborn.ui.icon.AccountIconImages
import ru.procoins.reborn.domain.usecase.QuickAddPrefill
import ru.procoins.reborn.domain.usecase.SetDefaultAccountUseCase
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
        assertEquals("wallet", board.accounts[0].icon?.id)
        assertEquals("CreditCard", board.accounts[0].icon?.iconName)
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
    }

    @Test
    fun `иконки статей из tb_icon попадают на плитки доски`() = runTest(dispatcher) {
        val customSnapshot = snapshot().copy(
            icons = listOf(
                Fixtures.icon(id = "wallet", iconName = "CreditCard", labelRu = "Кошелёк"),
                Fixtures.icon(id = "food", iconName = "Restaurant", labelRu = "Продукты"),
                Fixtures.icon(id = "cash", iconName = "Payments", labelRu = "Зарплата"),
            ),
        )
        val viewModel = viewModel(SnapshotLoader(customSnapshot))
        keepCollected(viewModel.uiState)

        val board = awaitContent(viewModel)

        assertEquals("Restaurant", board.cells.first { it.categoryId == "e1" }.iconUi?.iconName)
        assertEquals("Payments", board.incomes.single().iconUi?.iconName)
        assertEquals("CreditCard", board.accounts.first().icon?.iconName)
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

        assertTrue(board.accounts.isEmpty())
        assertTrue(board.incomes.isEmpty())
        assertTrue(board.cells.isEmpty())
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
        val session = FakeSessionRepository()
        val viewModel = QuickAddViewModel(
            snapshotCache = cache,
            buildAccounts = BuildAccountsUseCase(),
            buildCells = BuildQuickAddCellsUseCase(BuildBudgetsUseCase()),
            buildIncomes = BuildQuickAddIncomesUseCase(),
            buildPeriodRange = BuildPeriodRangeUseCase(),
            buildAccountCard = BuildAccountCardUseCase(),
            observeDefaultAccount = ObserveDefaultAccountUseCase(session),
            setDefaultAccount = SetDefaultAccountUseCase(session),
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
    fun `правка счёта обновляет плитку без перечитки базы`() = runTest(dispatcher) {
        val loader = SnapshotLoader(snapshot())
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        val viewModel = viewModel(loader, snapshotCache = cache)
        val subscription = backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        awaitContent(viewModel)
        assertEquals(1, loader.calls)

        subscription.cancel()
        runCurrent()
        val edited = snapshot(accountBalance = 2_000.0).categories
            .first { it.id == "a1" }
            .copy(name = "Наличные")
        cache.publishAccountEdit(edited)

        val content = viewModel.uiState.value as QuickAddUiState.Content
        val row = content.board.accounts.first { it.id == "a1" }
        assertEquals("Наличные", row.name)
        assertEquals(50_200.0, row.balance, DELTA)
        // Точечная правка не перечитала базу и не пересобрала всю доску.
        assertEquals(1, loader.calls)

        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
        val card = awaitCard(viewModel)
        assertEquals("Наличные", card.account.name)
        assertEquals(50_200.0, card.balance, DELTA)
    }

    @Test
    fun `правка иконки счёта обновляет плитку без перечитки базы`() = runTest(dispatcher) {
        val base = snapshot().copy(
            icons = listOf(
                Fixtures.icon(id = "wallet", iconName = "CreditCard", labelRu = "Кошелёк"),
                Fixtures.icon(id = "card", iconName = "Savings", labelRu = "Карта"),
            ),
        )
        val loader = SnapshotLoader(base)
        val cache = testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        val viewModel = viewModel(loader, snapshotCache = cache)
        val subscription = backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        awaitContent(viewModel)
        assertEquals("wallet", (viewModel.uiState.value as QuickAddUiState.Content).board.accounts.first { it.id == "a1" }.icon?.id)

        subscription.cancel()
        runCurrent()
        cache.publishAccountEdit(base.categories.first { it.id == "a1" }.copy(icon = "card"))

        val row = (viewModel.uiState.value as QuickAddUiState.Content).board.accounts.first { it.id == "a1" }
        assertEquals("card", row.icon?.id)
        assertEquals(1, loader.calls)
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
    fun `сигналы снимка во время пересчёта не отменяют его и дают последнюю версию`() =
        runTest(dispatcher) {
            val firstGate = CompletableDeferred<Unit>()
            val secondGate = CompletableDeferred<Unit>()
            var loads = 0
            val cache = testSnapshotCache(
                load = {
                    loads++
                    when (loads) {
                        1 -> snapshot()
                        2 -> {
                            firstGate.await()
                            snapshot(accountBalance = 2_000.0)
                        }
                        else -> {
                            secondGate.await()
                            snapshot(accountBalance = 3_000.0)
                        }
                    }
                },
                scope = backgroundScope,
            )
            val session = FakeSessionRepository()
            val viewModel = QuickAddViewModel(
                snapshotCache = cache,
                buildAccounts = BuildAccountsUseCase(),
                buildCells = BuildQuickAddCellsUseCase(BuildBudgetsUseCase()),
                buildIncomes = BuildQuickAddIncomesUseCase(),
                buildPeriodRange = BuildPeriodRangeUseCase(),
                buildAccountCard = BuildAccountCardUseCase(),
                observeDefaultAccount = ObserveDefaultAccountUseCase(session),
                setDefaultAccount = SetDefaultAccountUseCase(session),
            )
            keepCollected(viewModel.uiState)
            awaitContent(viewModel)

            cache.invalidate()
            runCurrent()
            cache.invalidate()
            runCurrent()
            firstGate.complete(Unit)
            val intermediate = awaitState(viewModel.uiState) {
                it is QuickAddUiState.Content && it.board.accounts.first().balance == 50_200.0
            } as QuickAddUiState.Content
            assertEquals(50_200.0, intermediate.board.accounts.first().balance, DELTA)

            secondGate.complete(Unit)
            val latest = awaitState(viewModel.uiState) {
                it is QuickAddUiState.Content && it.board.accounts.first().balance == 51_200.0
            } as QuickAddUiState.Content
            assertEquals(51_200.0, latest.board.accounts.first().balance, DELTA)
        }

    @Test
    fun `иконки счетов приходят из снимка и грузятся логотипами`() = runTest(dispatcher) {
        var requested: List<LedgerIcon> = emptyList()
        val viewModel = viewModel(
            SnapshotLoader(snapshot()),
            accountIconImages = AccountIconImages { icons ->
                requested = icons
                emptyMap()
            },
        )
        keepCollected(viewModel.uiState)
        keepCollected(viewModel.accountIcons)
        awaitContent(viewModel)
        advanceUntilIdle()

        val icons = viewModel.accountIcons.value
        assertEquals(listOf("wallet"), icons.map { it.id })
        assertEquals("CreditCard", icons.single().iconName)
        assertEquals("Кошелёк", icons.single().labelRu)
        assertEquals(listOf("wallet"), requested.map { it.id })
    }

    @Test
    fun `тап по счету открывает шторку и не выбирает счет`() = runTest(dispatcher) {
        val viewModel = viewModel(SnapshotLoader(snapshot()))
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        viewModel.handleEvent(QuickAddUiEvent.OpenAccount("a1"))
        val card = awaitCard(viewModel)
        assertEquals("a1", card.account.id)

        viewModel.handleEvent(QuickAddUiEvent.CloseAccount)
        assertNull(viewModel.accountCard.value)
        assertTrue((viewModel.uiState.value as QuickAddUiState.Content).board.accounts.isNotEmpty())
    }

    @Test
    fun `тап по статье открывает расход с пустым счетом`() = runTest(dispatcher) {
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
    }

    @Test
    fun `тап по счету не подставляет счет в следующую статью расхода`() = runTest(dispatcher) {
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
                    accountId = "",
                    destinationId = "",
                ),
            ),
            effect.await(),
        )
    }

    @Test
    fun `тап по поступлению открывает доход с категорией`() = runTest(dispatcher) {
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

    @Test
    fun `звезда счета включает и снимает счет по умолчанию с сообщениями`() =
        runTest(dispatcher) {
            val session = FakeSessionRepository()
            val viewModel = viewModel(SnapshotLoader(snapshot()), session = session)
            keepCollected(viewModel.uiState)
            awaitContent(viewModel)
            val effects = backgroundScope.async { viewModel.uiEffect.take(2).toList() }
            runCurrent()

            viewModel.handleEvent(QuickAddUiEvent.ToggleDefaultAccount("a2"))
            advanceUntilIdle()
            assertEquals(
                "a2",
                (viewModel.uiState.value as QuickAddUiState.Content).defaultAccountId,
            )
            assertEquals("a2", session.defaultAccountId.first())

            viewModel.handleEvent(QuickAddUiEvent.ToggleDefaultAccount("a2"))
            advanceUntilIdle()
            assertEquals(
                "",
                (viewModel.uiState.value as QuickAddUiState.Content).defaultAccountId,
            )
            assertNull(session.defaultAccountId.first())
            assertEquals(
                listOf(
                    QuickAddUiEffect.ShowMessage(
                        UiText.Res(R.string.account_default_selected, listOf("Доллары")),
                    ),
                    QuickAddUiEffect.ShowMessage(
                        UiText.Res(R.string.account_default_cleared, listOf("Доллары")),
                    ),
                ),
                effects.await(),
            )
        }

    @Test
    fun `звезда не для счета и неизвестный id ничего не меняют`() = runTest(dispatcher) {
        val session = FakeSessionRepository()
        val viewModel = viewModel(SnapshotLoader(snapshot()), session = session)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(QuickAddUiEvent.ToggleDefaultAccount("e1"))
        viewModel.handleEvent(QuickAddUiEvent.ToggleDefaultAccount("missing"))
        advanceUntilIdle()

        assertNull(session.defaultAccountId.first())
        assertFalse(effect.isCompleted)
    }

    @Test
    fun `стартовый счет по умолчанию приходит с доски`() = runTest(dispatcher) {
        val session = FakeSessionRepository()
        session.setDefaultAccountId("a2")
        val viewModel = viewModel(SnapshotLoader(snapshot()), session = session)
        keepCollected(viewModel.uiState)
        awaitContent(viewModel)

        assertEquals(
            "a2",
            (viewModel.uiState.value as QuickAddUiState.Content).defaultAccountId,
        )
    }

    private fun TestScope.viewModel(
        loader: SnapshotLoader,
        session: FakeSessionRepository = FakeSessionRepository(),
        accountIconImages: AccountIconImages = AccountIconImages { emptyMap() },
        snapshotCache: LedgerSnapshotCache? = null,
    ): QuickAddViewModel {
        val cache = snapshotCache ?: testSnapshotCache(load = { loader.load() }, scope = backgroundScope)
        return QuickAddViewModel(
            snapshotCache = cache,
            buildAccounts = BuildAccountsUseCase(),
            buildCells = BuildQuickAddCellsUseCase(BuildBudgetsUseCase()),
            buildIncomes = BuildQuickAddIncomesUseCase(),
            buildPeriodRange = BuildPeriodRangeUseCase(),
            buildAccountCard = BuildAccountCardUseCase(),
            observeDefaultAccount = ObserveDefaultAccountUseCase(session),
            setDefaultAccount = SetDefaultAccountUseCase(session),
            accountIconImages = accountIconImages,
        )
    }

    private suspend fun TestScope.awaitContent(viewModel: QuickAddViewModel) =
        awaitState(viewModel.uiState) { it is QuickAddUiState.Content }
            .let { (it as QuickAddUiState.Content).board }

    private suspend fun TestScope.awaitCard(viewModel: QuickAddViewModel): AccountCard =
        awaitState(viewModel.accountCard) { it != null } as AccountCard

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
        icons = listOf(
            Fixtures.icon(id = "wallet", iconName = "CreditCard", labelRu = "Кошелёк"),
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
        const val DELTA = 0.0001
    }
}
