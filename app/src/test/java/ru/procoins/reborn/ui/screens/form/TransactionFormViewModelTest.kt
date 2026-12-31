package ru.procoins.reborn.ui.screens.form

import kotlinx.coroutines.CompletableDeferred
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
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptItem
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.LedgerRepository
import ru.procoins.reborn.domain.repository.ReceiptSource
import ru.procoins.reborn.domain.usecase.FetchReceiptUseCase
import ru.procoins.reborn.domain.usecase.BuildCheckoutFromReceiptUseCase
import ru.procoins.reborn.domain.usecase.DESCRIPTION_LIMIT
import ru.procoins.reborn.domain.usecase.CreateTagUseCase
import ru.procoins.reborn.domain.usecase.DeleteSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.DeleteTransactionUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.LoadAllSubcategoriesUseCase
import ru.procoins.reborn.domain.usecase.LoadTransactionFormUseCase
import ru.procoins.reborn.domain.usecase.SaveCheckoutUseCase
import ru.procoins.reborn.domain.usecase.SaveSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.SaveTransactionUseCase
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText
import java.time.Instant

/** Форма операции: загрузка и выбор полей, строки, валюта, метки, сохранение и удаление. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionFormViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val session = FakeSessionRepository().apply {
        rates = mapOf("USD" to 90.0)
    }
    private val account = Fixtures.account("a1", "Карта", currency = "RUB", position = 0)
    private val usdAccount = Fixtures.account("a2", "Доллары", currency = "USD", position = 1)
    private val products = Fixtures.expenseCategory("e1", "Продукты", position = 0)
    private val transport = Fixtures.expenseCategory("e2", "Транспорт", position = 1)
    private val salary = Fixtures.incomeCategory("i1", "Зарплата")
    private val sub1 = Subcategory("s1", "Молочные", "e1")
    private val sub2 = Subcategory("s2", "Такси", "e2")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `до загрузки состояние Loading и события игнорируются`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(ledger)

        assertEquals(FormUiState.Loading, viewModel.uiState.value)
        viewModel.handleEvent(FormUiEvent.Save)
        viewModel.handleEvent(FormUiEvent.LineAdded)
        viewModel.handleEvent(FormUiEvent.Delete)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is FormUiState.Content)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `новая форма расхода берет значения по умолчанию и сортирует метки`() = runTest(dispatcher) {
        val ledger = ledger(tags = listOf(Tag("tag-b", "Бета"), Tag("tag-a", "Альфа")))
        val state = loaded(viewModel(ledger))

        assertEquals(TransactionKind.Expense, state.kind)
        assertFalse(state.isEditing)
        assertEquals(listOf("a1", "a2"), state.accounts.map { it.id })
        assertEquals(listOf("e1", "e2"), state.categories.map { it.id })
        assertEquals("a1", state.accountId)
        assertEquals("e1", state.categoryId)
        assertEquals("", state.destinationId)
        assertEquals("", state.amount)
        assertEquals("RUB", state.currency)
        assertNull(state.exchangeRate)
        assertEquals(Dates.today(), state.date)
        assertEquals("", state.description)
        assertEquals(1, state.lines.size)
        assertEquals(FormLineUi(key = "line-1", subcategoryId = "", amount = ""), state.lines.single())
        assertEquals(listOf("tag-a", "tag-b"), state.tags.map { it.id })
        assertTrue(state.selectedTagIds.isEmpty())
        assertFalse(state.saving)
        assertNull(state.error)
        assertNull(state.receipt)
        assertFalse(state.receiptLoading)
        assertNull(state.fetchedReceipt)
        assertNull(state.receiptFailure)
        assertTrue(state.receiptRetryable)
        assertFalse(state.splitPurchase)
        assertTrue(state.hasReceipt)
        assertTrue(state.hasLines)
        assertTrue(state.canEditLines)
        assertEquals(0.0, state.total, DELTA)
        assertEquals(state.lines.single(), state.editableAmountLine)
    }

    @Test
    fun `предзаполнение формы задает счет, статью, валюту и приёмник`() = runTest(dispatcher) {
        val expense = loaded(
            viewModel(
                prefillAccountId = "a2",
                prefillCategoryId = "e2",
            ),
        )
        assertEquals(TransactionKind.Expense, expense.kind)
        assertEquals("a2", expense.accountId)
        assertEquals("e2", expense.categoryId)
        assertEquals("USD", expense.currency)
        assertEquals(90.0, expense.exchangeRate ?: 0.0, DELTA)

        val transfer = loaded(
            viewModel(
                initialKind = TransactionKind.Transfer,
                prefillAccountId = "a1",
                prefillDestinationId = "a2",
            ),
        )
        assertEquals(TransactionKind.Transfer, transfer.kind)
        assertEquals("a1", transfer.accountId)
        assertEquals("a2", transfer.destinationId)
        assertTrue(transfer.categories.isEmpty())
        assertFalse(transfer.hasLines)
        assertNull(transfer.editableAmountLine)
        assertFalse(transfer.hasReceipt)
        assertFalse(transfer.canEditLines)

        val income = loaded(
            viewModel(
                initialKind = TransactionKind.Income,
                prefillCategoryId = "i1",
                prefillDestinationId = "a2",
            ),
        )
        assertEquals(TransactionKind.Income, income.kind)
        assertEquals("i1", income.categoryId)
        assertEquals("a2", income.accountId)
        assertEquals("", income.destinationId)
        assertEquals("RUB", income.currency)
        assertNull(income.exchangeRate)
        assertTrue(income.hasLines)
    }

    @Test
    fun `правка расхода сохраняет статью, счет, сумму, дату и метки`() = runTest(dispatcher) {
        val transaction = Fixtures.tx(
            id = "t1",
            categoryId = "e1",
            accountId = "a2",
            amount = 1234.56,
            amountRub = 9000.0,
            currency = "USD",
            date = "2026-10-05",
            description = "Обед",
            subcategoryId = "s1",
        )
        val ledger = ledger(transactions = listOf(transaction), tags = listOf(Tag("tag-a", "Альфа")))
        ledger.tagIds["t1"] = setOf("tag-a")
        val state = loaded(viewModel(ledger, transactionId = "t1", initialKind = null))

        assertTrue(state.isEditing)
        assertEquals(TransactionKind.Expense, state.kind)
        assertEquals("a2", state.accountId)
        assertEquals("e1", state.categoryId)
        assertEquals("USD", state.currency)
        assertEquals(90.0, state.exchangeRate ?: 0.0, DELTA)
        assertEquals("2026-10-05", state.date)
        assertEquals("Обед", state.description)
        assertEquals(1, state.lines.size)
        assertEquals("1234,56", state.lines.single().amount)
        assertEquals("Обед", state.lines.single().comment)
        assertEquals("s1", state.lines.single().subcategoryId)
        assertEquals("", state.lines.single().categoryId)
        assertEquals(setOf("tag-a"), state.selectedTagIds)
        assertEquals(1234.56, state.total, DELTA)
        assertEquals(111_110.4, state.rubTotal ?: 0.0, DELTA)
        assertFalse(state.hasReceipt)
        assertFalse(state.canEditLines)
        assertNotNull(state.editableAmountLine)
        assertEquals(listOf("s1"), state.allSubcategories.filter { it.categoryId == "e1" }.map { it.id })
        assertEquals("e1", state.categoryOf(state.lines.single()))
    }

    @Test
    fun `правка дохода и перевода разбирает поля операции`() = runTest(dispatcher) {
        val incomeTx = Fixtures.tx(
            id = "income",
            rawType = "profit",
            categoryId = "a2",
            accountId = "i1",
            amount = 50_000.0,
            amountRub = 50_000.0,
            currency = "RUB",
            date = "2026-10-01",
            description = "Зарплата",
        )
        val transferTx = Fixtures.tx(
            id = "transfer",
            rawType = "transfer",
            categoryId = "a2",
            accountId = "a1",
            amount = 500.0,
            date = "2026-10-02",
            description = "Перевод",
        )
        val ledger = ledger(transactions = listOf(incomeTx, transferTx))

        val income = loaded(viewModel(ledger, transactionId = "income", initialKind = null))
        assertEquals(TransactionKind.Income, income.kind)
        assertEquals("i1", income.categoryId)
        assertEquals("a2", income.accountId)
        assertEquals("RUB", income.currency)
        assertNull(income.exchangeRate)
        assertEquals("50000", income.lines.single().amount)
        assertEquals("Зарплата", income.description)
        assertEquals("2026-10-01", income.date)
        assertFalse(income.hasReceipt)
        assertFalse(income.canEditLines)
        assertNotNull(income.editableAmountLine)

        val transfer = loaded(viewModel(ledger, transactionId = "transfer", initialKind = null))
        assertEquals(TransactionKind.Transfer, transfer.kind)
        assertEquals("a1", transfer.accountId)
        assertEquals("a2", transfer.destinationId)
        assertEquals("", transfer.categoryId)
        assertEquals("500", transfer.amount)
        assertEquals("RUB", transfer.currency)
        assertNull(transfer.exchangeRate)
        assertEquals(500.0, transfer.total, DELTA)
        assertFalse(transfer.hasLines)
        assertNull(transfer.editableAmountLine)
        assertEquals("Перевод", transfer.description)
        assertFalse(transfer.hasReceipt)
    }

    @Test
    fun `правка покупки показывает позиции с id и разрешает редактирование`() =
        runTest(dispatcher) {
            val first = Fixtures.tx(
                id = "p1",
                categoryId = "e1",
                accountId = "a1",
                amount = 100.0,
                description = "Покупка",
                date = "2026-10-10",
                subcategoryId = "s1",
                idSplit = "g1",
            )
            val second = Fixtures.tx(
                id = "p2",
                categoryId = "e2",
                accountId = "a1",
                amount = 200.0,
                description = "Покупка",
                date = "2026-10-10",
                idSplit = "g1",
            )
            val ledger = ledger(transactions = listOf(first, second))
            ledger.tagIds["p1"] = setOf("tag-a")

            val state = loaded(viewModel(ledger, splitId = "g1", initialKind = null))

            assertTrue(state.isEditing)
            assertTrue(state.splitPurchase)
            assertEquals(TransactionKind.Expense, state.kind)
            assertTrue(state.canEditLines)
            assertEquals(2, state.lines.size)
            assertEquals(listOf("p1", "p2"), state.lines.map { it.transactionId })
            assertEquals(listOf("e1", "e2"), state.lines.map { it.categoryId })
            assertEquals(listOf("s1", ""), state.lines.map { it.subcategoryId })
            assertEquals(listOf("100", "200"), state.lines.map { it.amount })
            assertEquals(listOf("Покупка", "Покупка"), state.lines.map { it.comment })
            assertEquals("Покупка", state.description)
            assertEquals("2026-10-10", state.date)
            assertEquals("a1", state.accountId)
            assertEquals("e1", state.categoryId)
            assertEquals(setOf("tag-a"), state.selectedTagIds)
            assertFalse(state.hasReceipt)
            assertNull(state.editableAmountLine)
            assertEquals(300.0, state.total, DELTA)
        }

    @Test
    fun `отсутствующая операция закрывает форму с сообщением`() = runTest(dispatcher) {
        val transactionVm = viewModel(ledger(), transactionId = "gone", initialKind = null)
        val transactionEffects = backgroundScope.async { transactionVm.uiEffect.take(2).toList() }
        runCurrent()
        advanceUntilIdle()
        assertEquals(
            listOf(
                FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
                FormUiEffect.Close,
            ),
            transactionEffects.await(),
        )
        assertEquals(FormUiState.Loading, transactionVm.uiState.value)

        val splitVm = viewModel(ledger(), splitId = "gone", initialKind = null)
        val splitEffects = backgroundScope.async { splitVm.uiEffect.take(2).toList() }
        runCurrent()
        advanceUntilIdle()
        assertEquals(
            listOf(
                FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
                FormUiEffect.Close,
            ),
            splitEffects.await(),
        )
        assertEquals(FormUiState.Loading, splitVm.uiState.value)
    }

    @Test
    fun `без статьи счета или при сбое загрузки форма закрывается`() = runTest(dispatcher) {
        val noCategories = ledger(categories = listOf(account, usdAccount))
        val noCategoriesVm = viewModel(noCategories)
        val noCategoriesEffects = backgroundScope.async { noCategoriesVm.uiEffect.take(2).toList() }
        runCurrent()
        advanceUntilIdle()
        assertEquals(
            listOf(
                FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
                FormUiEffect.Close,
            ),
            noCategoriesEffects.await(),
        )
        assertEquals(FormUiState.Loading, noCategoriesVm.uiState.value)

        val noAccounts = ledger(categories = listOf(products))
        val noAccountsVm = viewModel(noAccounts)
        val noAccountsEffects = backgroundScope.async { noAccountsVm.uiEffect.take(2).toList() }
        runCurrent()
        advanceUntilIdle()
        assertEquals(
            listOf(
                FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
                FormUiEffect.Close,
            ),
            noAccountsEffects.await(),
        )
        assertEquals(FormUiState.Loading, noAccountsVm.uiState.value)

        val failing = FailingLedger(ledger())
        failing.failCategories = true
        val failingVm = viewModel(failing)
        val failingEffects = backgroundScope.async { failingVm.uiEffect.take(2).toList() }
        runCurrent()
        advanceUntilIdle()
        assertEquals(
            listOf(
                FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
                FormUiEffect.Close,
            ),
            failingEffects.await(),
        )
        assertEquals(FormUiState.Loading, failingVm.uiState.value)
    }

    @Test
    fun `смена вида операции фильтрует статьи и сбрасывает привязки строк`() = runTest(dispatcher) {
        val viewModel = viewModel(prefillCategoryId = "e1")
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.LineAdded)
        viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "100"))
        viewModel.handleEvent(FormUiEvent.LineMoved("line-1", "e2", "s2"))
        viewModel.handleEvent(FormUiEvent.Save)
        assertNotNull(content(viewModel).error)

        viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Income))

        val income = content(viewModel)
        assertEquals(TransactionKind.Income, income.kind)
        assertEquals(listOf("i1"), income.categories.map { it.id })
        assertEquals("i1", income.categoryId)
        assertEquals(listOf("", ""), income.lines.map { it.categoryId })
        assertEquals(listOf("", ""), income.lines.map { it.subcategoryId })
        assertEquals("100", income.lines[0].amount)
        assertNull(income.error)
        assertFalse(income.hasReceipt)
        assertEquals("", income.destinationId)

        viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Expense))
        assertEquals(listOf("e1", "e2"), content(viewModel).categories.map { it.id })
        assertEquals("e1", content(viewModel).categoryId)
    }

    @Test
    fun `смена вида на перевод сбрасывает строки и выбирает другой счет`() = runTest(dispatcher) {
        val viewModel = viewModel(prefillCategoryId = "e1")
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.LineAdded)
        viewModel.handleEvent(FormUiEvent.LineMoved("line-1", "e2", "s2"))

        viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Transfer))

        val state = content(viewModel)
        assertEquals(TransactionKind.Transfer, state.kind)
        assertTrue(state.categories.isEmpty())
        assertEquals("a1", state.accountId)
        assertEquals("a2", state.destinationId)
        assertEquals(listOf("", ""), state.lines.map { it.categoryId })
        assertEquals(listOf("", ""), state.lines.map { it.subcategoryId })
        assertNull(state.error)
        assertFalse(state.hasLines)
        assertFalse(state.hasReceipt)
        assertFalse(state.canEditLines)
        val same = content(viewModel)
        viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Transfer))
        assertSame(same, viewModel.uiState.value)
    }

    @Test
    fun `смена вида переносит сумму перевода в строку и обратно`() = runTest(dispatcher) {
        val viewModel = viewModel(initialKind = TransactionKind.Transfer)
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.AmountChanged("500"))

        viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Expense))

        val expense = content(viewModel)
        assertEquals(listOf("500"), expense.lines.map { it.amount })
        assertEquals(500.0, expense.total, DELTA)
        assertEquals("", expense.amount)

        val lineKey = expense.lines.single().key
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(lineKey, "300"))
        viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Transfer))

        val transfer = content(viewModel)
        assertEquals("300", transfer.amount)
        assertTrue(transfer.lines.isNotEmpty())
    }

    @Test
    fun `комментарий переносится между полем сверху и позицией при смене вида`() =
        runTest(dispatcher) {
            val viewModel = viewModel(initialKind = TransactionKind.Transfer)
            loaded(viewModel)
            viewModel.handleEvent(FormUiEvent.DescriptionChanged("Поездка"))

            viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Expense))

            val expense = content(viewModel)
            assertEquals("", expense.description)
            assertEquals("Поездка", expense.lines.single().comment)
            viewModel.handleEvent(FormUiEvent.LineCommentChanged("line-1", "Такси"))

            viewModel.handleEvent(FormUiEvent.KindChanged(TransactionKind.Transfer))

            val transfer = content(viewModel)
            assertEquals("Такси", transfer.description)
            assertEquals(TransactionKind.Transfer, transfer.kind)
        }

    @Test
    fun `смена счета меняет валюту и курс, перевод не остается на том же счете`() =
        runTest(dispatcher) {
            val expenseVm = viewModel(prefillAccountId = "a1", prefillCategoryId = "e1")
            loaded(expenseVm)
            expenseVm.handleEvent(FormUiEvent.AccountSelected("a2"))
            val usd = content(expenseVm)
            assertEquals("a2", usd.accountId)
            assertEquals("USD", usd.currency)
            assertEquals(90.0, usd.exchangeRate ?: 0.0, DELTA)
            val unknown = content(expenseVm)
            expenseVm.handleEvent(FormUiEvent.AccountSelected("missing"))
            assertSame(unknown, expenseVm.uiState.value)

            val transferVm = viewModel(
                initialKind = TransactionKind.Transfer,
                prefillAccountId = "a1",
                prefillDestinationId = "a2",
            )
            loaded(transferVm)
            transferVm.handleEvent(FormUiEvent.AccountSelected("a2"))
            assertEquals("a2", content(transferVm).accountId)
            assertEquals("a1", content(transferVm).destinationId)
            transferVm.handleEvent(FormUiEvent.DestinationSelected("a2"))
            assertEquals("a2", content(transferVm).destinationId)
            transferVm.handleEvent(FormUiEvent.DestinationSelected("a1"))
            assertEquals("a1", content(transferVm).destinationId)
        }

    @Test
    fun `смена статьи сбрасывает подкатегории наследуемых строк и совпавший перенос`() =
        runTest(dispatcher) {
            val viewModel = viewModel(prefillCategoryId = "e1")
            loaded(viewModel)
            viewModel.handleEvent(FormUiEvent.LineAdded)
            viewModel.handleEvent(FormUiEvent.LineMoved("line-1", "e2", "s2"))
            viewModel.handleEvent(FormUiEvent.LineMoved("line-2", "e1", "s1"))
            viewModel.handleEvent(FormUiEvent.Save)
            assertNotNull(content(viewModel).error)

            viewModel.handleEvent(FormUiEvent.CategorySelected("e2"))

            val state = content(viewModel)
            assertEquals("e2", state.categoryId)
            assertNull(state.error)
            assertEquals("", state.lines[0].categoryId)
            assertEquals("s2", state.lines[0].subcategoryId)
            assertEquals("", state.lines[1].categoryId)
            assertEquals("", state.lines[1].subcategoryId)
            val same = content(viewModel)
            viewModel.handleEvent(FormUiEvent.CategorySelected("e2"))
            assertSame(same, viewModel.uiState.value)
            viewModel.handleEvent(FormUiEvent.CategorySelected("missing"))
            assertSame(same, viewModel.uiState.value)
        }

    @Test
    fun `ввод суммы оставляет одну запятую и не больше двух знаков после неё`() = runTest(dispatcher) {
        val viewModel = viewModel(prefillCategoryId = "e1")
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.AmountChanged("12,345"))
        assertEquals("12,34", content(viewModel).amount)

        viewModel.handleEvent(FormUiEvent.AmountChanged("1,2,3"))
        assertEquals("1,23", content(viewModel).amount)

        viewModel.handleEvent(FormUiEvent.AmountChanged("1.5"))
        assertEquals("1,5", content(viewModel).amount)

        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "100,999"))
        assertEquals("100,99", content(viewModel).lines.single().amount)
    }

    @Test
    fun `сумма, дата и описание обновляются и снимают ошибку`() = runTest(dispatcher) {
        val viewModel = viewModel(prefillCategoryId = "e1")
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.Save)
        assertNotNull(content(viewModel).error)

        viewModel.handleEvent(FormUiEvent.AmountChanged("1 234,5 руб"))
        val amountState = content(viewModel)
        assertEquals("1234,5", amountState.amount)
        assertNull(amountState.error)

        viewModel.handleEvent(FormUiEvent.DateChanged("2020-01-01"))
        assertEquals("2020-01-01", content(viewModel).date)
        viewModel.handleEvent(FormUiEvent.DateToggled)
        assertEquals(Dates.today(), content(viewModel).date)
        viewModel.handleEvent(FormUiEvent.DateToggled)
        assertEquals(Dates.plusDays(Dates.today(), -1), content(viewModel).date)

        viewModel.handleEvent(FormUiEvent.DescriptionChanged(" Обед "))
        assertEquals(" Обед ", content(viewModel).description)
    }

    @Test
    fun `строки формы добавляются, переносятся, правятся и удаляются`() = runTest(dispatcher) {
        val viewModel = viewModel(prefillCategoryId = "e1")
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.LineAdded)
        assertEquals(2, content(viewModel).lines.size)
        viewModel.handleEvent(FormUiEvent.LineMoved("line-1", "e2", "s2"))
        assertEquals("e2", content(viewModel).lines[0].categoryId)
        assertEquals("s2", content(viewModel).lines[0].subcategoryId)

        viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "1 00"))
        assertEquals("100", content(viewModel).lines[0].amount)
        val longTitle = "Я".repeat(DESCRIPTION_LIMIT + 10)
        viewModel.handleEvent(FormUiEvent.LineCommentChanged("line-1", longTitle))
        assertEquals(DESCRIPTION_LIMIT, content(viewModel).lines[0].comment.length)
        viewModel.handleEvent(FormUiEvent.LineCommentChanged("line-2", "Хлеб"))
        assertEquals("Хлеб", content(viewModel).lines[1].comment)

        viewModel.handleEvent(FormUiEvent.LineRemoved("line-1"))
        assertEquals(listOf("line-2"), content(viewModel).lines.map { it.key })
        viewModel.handleEvent(FormUiEvent.LineRemoved("line-2"))
        assertEquals(listOf("line-2"), content(viewModel).lines.map { it.key })
    }

    @Test
    fun `события строк у перевода и существующей операции заблокированы`() = runTest(dispatcher) {
        val transferVm = viewModel(
            initialKind = TransactionKind.Transfer,
            prefillAccountId = "a1",
            prefillDestinationId = "a2",
        )
        loaded(transferVm)
        val transferState = content(transferVm)
        transferVm.handleEvent(FormUiEvent.LineAdded)
        transferVm.handleEvent(FormUiEvent.LineMoved("line-1", "e2", "s2"))
        transferVm.handleEvent(FormUiEvent.LineAmountChanged("line-1", "100"))
        transferVm.handleEvent(FormUiEvent.LineCommentChanged("line-1", "Текст"))
        transferVm.handleEvent(FormUiEvent.LineRemoved("line-1"))
        assertSame(transferState, transferVm.uiState.value)

        val existing = Fixtures.tx(
            id = "t1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            date = "2026-10-05",
        )
        val editVm = viewModel(ledger(transactions = listOf(existing)), transactionId = "t1", initialKind = null)
        loaded(editVm)
        val editState = content(editVm)
        editVm.handleEvent(FormUiEvent.LineAdded)
        editVm.handleEvent(FormUiEvent.LineRemoved("line-1"))
        assertSame(editState, editVm.uiState.value)
        // Комментарий позиции у существующей операции редактируется: он не про добавление строк.
        editVm.handleEvent(FormUiEvent.LineCommentChanged("line-1", "Текст"))
        assertEquals("Текст", content(editVm).lines.single().comment)
    }

    @Test
    fun `метки переключаются, создаются заново и переиспользуются`() = runTest(dispatcher) {
        val ledger = ledger(tags = listOf(Tag("tag-a", "Альфа")))
        val viewModel = viewModel(ledger, prefillCategoryId = "e1")
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.TagToggled("tag-a"))
        assertEquals(setOf("tag-a"), content(viewModel).selectedTagIds)
        viewModel.handleEvent(FormUiEvent.TagToggled("tag-a"))
        assertTrue(content(viewModel).selectedTagIds.isEmpty())

        viewModel.handleEvent(FormUiEvent.TagCreated(" альфа "))
        advanceUntilIdle()
        assertEquals(listOf("tag-a"), content(viewModel).tags.map { it.id })
        assertEquals(setOf("tag-a"), content(viewModel).selectedTagIds)

        viewModel.handleEvent(FormUiEvent.TagCreated("Новая"))
        advanceUntilIdle()
        val state = content(viewModel)
        assertEquals(listOf("Альфа", "Новая"), state.tags.map { it.name })
        assertEquals(setOf("tag-a", "tag-2"), state.selectedTagIds)

        val beforeBlank = content(viewModel)
        viewModel.handleEvent(FormUiEvent.TagCreated("   "))
        advanceUntilIdle()
        assertSame(beforeBlank, viewModel.uiState.value)
    }

    @Test
    fun `ошибка создания метки показывает сообщение`() = runTest(dispatcher) {
        val ledger = FailingLedger(ledger())
        val viewModel = viewModel(ledger, prefillCategoryId = "e1")
        loaded(viewModel)
        ledger.failTags = true
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.TagCreated("Новая"))
        advanceUntilIdle()

        assertEquals(
            FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
            effect.await(),
        )
        assertTrue(content(viewModel).tags.isEmpty())
    }

    @Test
    fun `новая покупка из двух строк сохраняет переносы, подкатегории, комментарии и метки`() =
        runTest(dispatcher) {
            val ledger = ledger(tags = listOf(Tag("tag-a", "Альфа")))
            val viewModel = viewModel(ledger, prefillCategoryId = "e1")
            loaded(viewModel)
            viewModel.handleEvent(FormUiEvent.LineAdded)
            viewModel.handleEvent(FormUiEvent.LineMoved("line-1", "e2", "s2"))
            viewModel.handleEvent(FormUiEvent.LineCommentChanged("line-1", " Молоко "))
            viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "100"))
            viewModel.handleEvent(FormUiEvent.LineMoved("line-2", "e1", "s1"))
            viewModel.handleEvent(FormUiEvent.LineCommentChanged("line-2", "Хлеб"))
            viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-2", "200,5"))
            viewModel.handleEvent(FormUiEvent.DateChanged("2026-10-10"))
            viewModel.handleEvent(FormUiEvent.TagToggled("tag-a"))
            val effect = backgroundScope.async { viewModel.uiEffect.first() }
            runCurrent()

            viewModel.handleEvent(FormUiEvent.Save)
            advanceUntilIdle()

            assertEquals(FormUiEffect.Close, effect.await())
            val saved = ledger.saved.sortedBy { it.amount }
            assertEquals(2, saved.size)
            assertEquals(listOf("e2", "e1"), saved.map { it.categoryId })
            assertEquals(listOf("s2", "s1"), saved.map { it.subcategoryId })
            assertEquals(listOf(100.0, 200.5), saved.map { it.amount })
            assertEquals(listOf(100.0, 200.5), saved.map { it.amountRub })
            assertEquals(listOf("RUB", "RUB"), saved.map { it.currency })
            assertEquals(listOf("Молоко", "Хлеб"), saved.map { it.description })
            assertEquals(listOf("2026-10-10", "2026-10-10"), saved.map { it.date })
            assertEquals(listOf("a1", "a1"), saved.map { it.accountId })
            assertEquals(listOf("purse", "purse"), saved.map { it.rawType })
            assertTrue(saved.all { it.idSplit != "0" })
            assertEquals(1, saved.map { it.idSplit }.distinct().size)
            assertEquals(setOf("tag-a"), ledger.tagIds[saved[0].id])
            assertEquals(setOf("tag-a"), ledger.tagIds[saved[1].id])
        }

    @Test
    fun `валютный расход сохраняется с курсом счета`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(ledger, prefillAccountId = "a2", prefillCategoryId = "e1")
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "10"))
        viewModel.handleEvent(FormUiEvent.LineCommentChanged(line.key, "Кофе"))
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        assertEquals(FormUiEffect.Close, effect.await())
        val saved = ledger.saved.single()
        assertEquals("purse", saved.rawType)
        assertEquals("a2", saved.accountId)
        assertEquals("e1", saved.categoryId)
        assertEquals(10.0, saved.amount, DELTA)
        assertEquals(900.0, saved.amountRub, DELTA)
        assertEquals("RUB", saved.currency)
        assertEquals("Кофе", saved.description)
        assertEquals("0", saved.idSplit)
    }

    @Test
    fun `новая операция отклоняет пустую сумму и неверную дату`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(ledger, prefillCategoryId = "e1")
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.Save)
        assertEquals(UiText.Res(R.string.edit_error_amount), content(viewModel).error)
        assertFalse(content(viewModel).saving)
        assertTrue(ledger.saved.isEmpty())

        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "0"))
        viewModel.handleEvent(FormUiEvent.Save)
        assertEquals(UiText.Res(R.string.edit_error_amount), content(viewModel).error)
        assertTrue(ledger.saved.isEmpty())

        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "100"))
        viewModel.handleEvent(FormUiEvent.DateChanged("bad"))
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.edit_error_date), content(viewModel).error)
        assertFalse(content(viewModel).saving)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `ошибка сохранения новой операции показывается в форме`() = runTest(dispatcher) {
        val ledger = FailingLedger(ledger())
        val viewModel = viewModel(ledger, prefillCategoryId = "e1")
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "100"))
        ledger.failCreateAll = true

        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        val state = content(viewModel)
        assertEquals(UiText.Res(R.string.error_unexpected), state.error)
        assertFalse(state.saving)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `сохранение существующей операции обновляет ее и сохраняет скрытые поля`() =
        runTest(dispatcher) {
            val existing = Fixtures.tx(
                id = "t1",
                categoryId = "e1",
                accountId = "a2",
                amount = 100.0,
                amountRub = 9000.0,
                currency = "RUB",
                date = "2026-10-05",
                description = "Старое",
                subcategoryId = "s1",
                uid = "u1",
                child = "0",
                idSplit = "0",
            ).copy(period = 7, iteration = "it", imageUri = "img", data2 = "d2")
            val ledger = ledger(transactions = listOf(existing), tags = listOf(Tag("tag-a", "Альфа")))
            val viewModel = viewModel(ledger, transactionId = "t1", initialKind = null)
            loaded(viewModel)
            viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "150"))
            viewModel.handleEvent(FormUiEvent.LineCommentChanged("line-1", " Новое "))
            viewModel.handleEvent(FormUiEvent.DateChanged("2026-10-20"))
            viewModel.handleEvent(FormUiEvent.TagToggled("tag-a"))
            val effect = backgroundScope.async { viewModel.uiEffect.first() }
            runCurrent()

            viewModel.handleEvent(FormUiEvent.Save)
            advanceUntilIdle()

            assertEquals(FormUiEffect.Close, effect.await())
            val updated = ledger.saved.single()
            assertEquals("t1", updated.id)
            assertEquals("e1", updated.categoryId)
            assertEquals("a2", updated.accountId)
            assertEquals("s1", updated.subcategoryId)
            assertEquals(150.0, updated.amount, DELTA)
            assertEquals(13_500.0, updated.amountRub, DELTA)
            assertEquals("RUB", updated.currency)
            assertEquals("Новое", updated.description)
            assertEquals("2026-10-20", updated.date)
            assertEquals("u1", updated.uid)
            assertEquals(7, updated.period)
            assertEquals("it", updated.iteration)
            assertEquals("img", updated.imageUri)
            assertEquals("d2", updated.data2)
            assertEquals("0", updated.child)
            assertEquals("0", updated.idSplit)
            assertEquals(setOf("tag-a"), ledger.tagIds["t1"])
        }

    @Test
    fun `сохранение существующей операции отклоняет пустую сумму и неверную дату`() =
        runTest(dispatcher) {
            val existing = Fixtures.tx(
                id = "t1",
                categoryId = "e1",
                accountId = "a1",
                amount = 100.0,
                date = "2026-10-05",
            )
            val ledger = ledger(transactions = listOf(existing))
            val viewModel = viewModel(ledger, transactionId = "t1", initialKind = null)
            loaded(viewModel)

            viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", ""))
            viewModel.handleEvent(FormUiEvent.Save)
            assertEquals(UiText.Res(R.string.edit_error_amount), content(viewModel).error)
            assertFalse(content(viewModel).saving)

            viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "100"))
            viewModel.handleEvent(FormUiEvent.DateChanged("bad"))
            viewModel.handleEvent(FormUiEvent.Save)
            advanceUntilIdle()
            assertEquals(UiText.Res(R.string.edit_error_date), content(viewModel).error)
            assertFalse(content(viewModel).saving)
            assertEquals(100.0, ledger.saved.single().amount, DELTA)
        }

    @Test
    fun `новая операция дохода сохраняется как поступление на счет`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "10"))
        viewModel.handleEvent(FormUiEvent.DescriptionChanged("Зарплата"))
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        assertEquals(FormUiEffect.Close, effect.await())
        val saved = ledger.saved.single()
        assertEquals("profit", saved.rawType)
        assertEquals("a2", saved.categoryId)
        assertEquals("i1", saved.accountId)
        // Валюта ввода — валюта статьи (RUB): VALUE в рублях, VALUE_CURRENCY в валюте счёта (USD).
        assertEquals(10.0, saved.amount, DELTA)
        assertEquals(10.0 / 90.0, saved.amountRub, DELTA)
        assertEquals("USD", saved.currency)
        assertEquals("Зарплата", saved.description)
        assertEquals("0", saved.idSplit)
    }

    @Test
    fun `сохранение дохода не меняет бюджеты и расходы`() = runTest(dispatcher) {
        val ledger = ledger()
        val budget = Budget("b1", "i1", 100_000.0, "2026-12-01")
        ledger.budgets = listOf(budget)
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a1",
        )
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "10"))
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        assertEquals(listOf(budget), ledger.budgets)
        assertTrue(ledger.saved.isNotEmpty())
        assertTrue(ledger.saved.all { it.rawType == "profit" })
    }

    @Test
    fun `валюта дохода по умолчанию берется из статьи и переопределяется выбором`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)

        val initial = content(viewModel)
        assertEquals("RUB", initial.currency)
        assertNull(initial.exchangeRate)
        assertEquals("a2", initial.accountId)

        viewModel.handleEvent(FormUiEvent.CurrencySelected("USD"))
        val selected = content(viewModel)
        assertEquals("USD", selected.currency)
        assertEquals(90.0, selected.exchangeRate ?: 0.0, DELTA)
    }

    @Test
    fun `выбор валюты дохода сохраняет сумму по выбранной валюте`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "10"))
        viewModel.handleEvent(FormUiEvent.CurrencySelected("USD"))
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        val saved = ledger.saved.single()
        assertEquals(900.0, saved.amount, DELTA)
        assertEquals(10.0, saved.amountRub, DELTA)
        assertEquals("USD", saved.currency)
    }

    @Test
    fun `смена статьи дохода меняет валюту по умолчанию, смена счета — нет`() = runTest(dispatcher) {
        val usdSalary = Fixtures.incomeCategory("i2", "Валютная зарплата", currency = "USD")
        val ledger = ledger(categories = listOf(account, usdAccount, products, transport, salary, usdSalary))
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.CategorySelected("i2"))
        val usd = content(viewModel)
        assertEquals("USD", usd.currency)
        assertEquals(90.0, usd.exchangeRate ?: 0.0, DELTA)

        viewModel.handleEvent(FormUiEvent.AccountSelected("a1"))
        val afterAccount = content(viewModel)
        assertEquals("USD", afterAccount.currency)
        assertEquals(90.0, afterAccount.exchangeRate ?: 0.0, DELTA)
    }

    @Test
    fun `сумма дохода сохраняется как число`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a1",
        )
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "300"))
        assertEquals(300.0, content(viewModel).total, DELTA)

        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        val saved = ledger.saved.single()
        assertEquals(300.0, saved.amount, DELTA)
        assertEquals("profit", saved.rawType)
    }

    @Test
    fun `некорректная сумма дохода не сохраняется`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a1",
        )
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "abc"))
        viewModel.handleEvent(FormUiEvent.Save)

        assertEquals(UiText.Res(R.string.edit_error_amount), content(viewModel).error)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `длинный комментарий нового дохода не сохраняется`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a1",
        )
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "10"))
        viewModel.handleEvent(FormUiEvent.DescriptionChanged("я".repeat(DESCRIPTION_LIMIT + 1)))
        viewModel.handleEvent(FormUiEvent.Save)

        assertEquals(UiText.Res(R.string.edit_error_description), content(viewModel).error)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `новая операция перевода сохраняется как перевод между счетами`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Transfer,
            prefillAccountId = "a1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.AmountChanged("500"))
        viewModel.handleEvent(FormUiEvent.DescriptionChanged("Перевод"))
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        assertEquals(FormUiEffect.Close, effect.await())
        val saved = ledger.saved.single()
        assertEquals("transfer", saved.rawType)
        assertEquals("a2", saved.categoryId)
        assertEquals("a1", saved.accountId)
        assertEquals(500.0, saved.amount, DELTA)
        assertEquals(500.0 / 90.0, saved.amountRub, DELTA)
        assertEquals("USD", saved.currency)
        assertEquals("Перевод", saved.description)
        assertEquals("0", saved.idSplit)
    }

    @Test
    fun `сохранение перевода проверяет сумму и совпадение счетов`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Transfer,
            prefillAccountId = "a1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.Save)
        assertEquals(UiText.Res(R.string.edit_error_amount), content(viewModel).error)
        assertTrue(ledger.saved.isEmpty())

        viewModel.handleEvent(FormUiEvent.AmountChanged("500"))
        viewModel.handleEvent(FormUiEvent.DestinationSelected("a1"))
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.edit_error_same_account), content(viewModel).error)
        assertFalse(content(viewModel).saving)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `перевод сохраняет сумму`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Transfer,
            prefillAccountId = "a1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.AmountChanged("350"))
        assertEquals(350.0, content(viewModel).total, DELTA)
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        val saved = ledger.saved.single()
        assertEquals("transfer", saved.rawType)
        assertEquals(350.0, saved.amount, DELTA)
        assertEquals(350.0 / 90.0, saved.amountRub, DELTA)
        assertEquals("USD", saved.currency)
    }

    @Test
    fun `некорректная сумма перевода не сохраняется`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Transfer,
            prefillAccountId = "a1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.AmountChanged("abc"))
        assertEquals(0.0, content(viewModel).total, DELTA)
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        assertEquals(UiText.Res(R.string.edit_error_amount), content(viewModel).error)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `выбор валюты перевода меняет курс и валюту черновика`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(
            ledger,
            initialKind = TransactionKind.Transfer,
            prefillAccountId = "a1",
            prefillDestinationId = "a2",
        )
        loaded(viewModel)
        assertEquals("RUB", content(viewModel).currency)
        assertNull(content(viewModel).exchangeRate)

        viewModel.handleEvent(FormUiEvent.CurrencySelected("USD"))
        assertEquals("USD", content(viewModel).currency)
        assertEquals(90.0, content(viewModel).exchangeRate ?: 0.0, DELTA)

        viewModel.handleEvent(FormUiEvent.AmountChanged("10"))
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        val saved = ledger.saved.single()
        assertEquals(900.0, saved.amount, DELTA)
        assertEquals(10.0, saved.amountRub, DELTA)
        assertEquals("USD", saved.currency)
    }

    @Test
    fun `сохранение покупки обновляет, создает и удаляет позиции`() = runTest(dispatcher) {
        val first = Fixtures.tx(
            id = "p1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            description = "Покупка",
            date = "2026-10-10",
            subcategoryId = "s1",
            idSplit = "g1",
        )
        val second = Fixtures.tx(
            id = "p2",
            categoryId = "e2",
            accountId = "a1",
            amount = 200.0,
            description = "Покупка",
            date = "2026-10-10",
            idSplit = "g1",
        )
        val ledger = ledger(transactions = listOf(first, second))
        val viewModel = viewModel(ledger, splitId = "g1", initialKind = null)
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "150"))
        viewModel.handleEvent(FormUiEvent.LineRemoved("line-2"))
        viewModel.handleEvent(FormUiEvent.LineAdded)
        viewModel.handleEvent(FormUiEvent.LineMoved("line-3", "e2", "s2"))
        viewModel.handleEvent(FormUiEvent.LineCommentChanged("line-3", "Сок"))
        viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-3", "300"))
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        assertEquals(FormUiEffect.Close, effect.await())
        val saved = ledger.saved
        val updatedFirst = saved.first { it.id == "p1" }
        assertEquals(150.0, updatedFirst.amount, DELTA)
        assertEquals("g1", updatedFirst.idSplit)
        assertEquals(0, saved.first { it.id == "p2" }.status)
        val created = saved.first { it.id.startsWith("created-") }
        assertEquals("e2", created.categoryId)
        assertEquals("s2", created.subcategoryId)
        assertEquals(300.0, created.amount, DELTA)
        assertEquals("g1", created.idSplit)
        assertEquals("Сок", created.description)
    }

    @Test
    fun `сохранение покупки проверяет сумму, дату и сбой записи`() = runTest(dispatcher) {
        val first = Fixtures.tx(
            id = "p1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            date = "2026-10-10",
            idSplit = "g1",
        )
        val second = Fixtures.tx(
            id = "p2",
            categoryId = "e2",
            accountId = "a1",
            amount = 200.0,
            date = "2026-10-10",
            idSplit = "g1",
        )
        val ledger = FailingLedger(ledger(transactions = listOf(first, second)))
        val viewModel = viewModel(ledger, splitId = "g1", initialKind = null)
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "0"))
        viewModel.handleEvent(FormUiEvent.Save)
        assertEquals(UiText.Res(R.string.edit_error_amount), content(viewModel).error)

        viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "150"))
        viewModel.handleEvent(FormUiEvent.DateChanged("bad"))
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.edit_error_date), content(viewModel).error)
        assertFalse(content(viewModel).saving)

        viewModel.handleEvent(FormUiEvent.DateChanged("2026-10-10"))
        ledger.failSave = true
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.error_unexpected), content(viewModel).error)
        assertFalse(content(viewModel).saving)
    }

    @Test
    fun `удаление существующей операции и покупки закрывает форму`() = runTest(dispatcher) {
        val existing = Fixtures.tx(
            id = "t1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            date = "2026-10-05",
        )
        val ledger = ledger(transactions = listOf(existing))
        val transactionVm = viewModel(ledger, transactionId = "t1", initialKind = null)
        loaded(transactionVm)
        val transactionEffect = backgroundScope.async { transactionVm.uiEffect.first() }
        runCurrent()

        transactionVm.handleEvent(FormUiEvent.Delete)
        advanceUntilIdle()

        assertEquals(FormUiEffect.Close, transactionEffect.await())
        assertEquals(0, ledger.saved.single().status)

        val first = Fixtures.tx(
            id = "p1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            date = "2026-10-10",
            idSplit = "g1",
        )
        val second = Fixtures.tx(
            id = "p2",
            categoryId = "e2",
            accountId = "a1",
            amount = 200.0,
            date = "2026-10-10",
            idSplit = "g1",
        )
        val splitLedger = ledger(transactions = listOf(first, second))
        val splitVm = viewModel(splitLedger, splitId = "g1", initialKind = null)
        loaded(splitVm)
        val splitEffect = backgroundScope.async { splitVm.uiEffect.first() }
        runCurrent()

        splitVm.handleEvent(FormUiEvent.Delete)
        advanceUntilIdle()

        assertEquals(FormUiEffect.Close, splitEffect.await())
        assertTrue(splitLedger.saved.all { it.status == 0 })
    }

    @Test
    fun `ошибка удаления показывает сообщение`() = runTest(dispatcher) {
        val existing = Fixtures.tx(
            id = "t1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            date = "2026-10-05",
        )
        val ledger = FailingLedger(ledger(transactions = listOf(existing)))
        ledger.failSoftDelete = true
        val viewModel = viewModel(ledger, transactionId = "t1", initialKind = null)
        loaded(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.Delete)
        advanceUntilIdle()

        assertEquals(
            FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
            effect.await(),
        )

        val first = Fixtures.tx(
            id = "p1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            date = "2026-10-10",
            idSplit = "g1",
        )
        val second = Fixtures.tx(
            id = "p2",
            categoryId = "e2",
            accountId = "a1",
            amount = 200.0,
            date = "2026-10-10",
            idSplit = "g1",
        )
        val splitLedger = FailingLedger(ledger(transactions = listOf(first, second)))
        splitLedger.failSoftDelete = true
        val splitVm = viewModel(splitLedger, splitId = "g1", initialKind = null)
        loaded(splitVm)
        val splitEffect = backgroundScope.async { splitVm.uiEffect.first() }
        runCurrent()

        splitVm.handleEvent(FormUiEvent.Delete)
        advanceUntilIdle()

        assertEquals(
            FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)),
            splitEffect.await(),
        )
    }

    @Test
    fun `удаление новой операции игнорируется`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(ledger, prefillCategoryId = "e1")
        loaded(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.Delete)
        advanceUntilIdle()

        assertFalse(effect.isCompleted)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `повторное сохранение во время записи не создает дубль`() = runTest(dispatcher) {
        val ledger = ledger()
        val viewModel = viewModel(ledger, prefillCategoryId = "e1")
        loaded(viewModel)
        val line = content(viewModel).lines.single()
        viewModel.handleEvent(FormUiEvent.LineAmountChanged(line.key, "100"))
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.Save)
        viewModel.handleEvent(FormUiEvent.Save)
        advanceUntilIdle()

        assertEquals(1, ledger.saved.size)
        assertEquals(FormUiEffect.Close, effect.await())
    }

    @Test
    fun `isReceiptQrValid проверяет код чека`() = runTest(dispatcher) {
        val viewModel = viewModel()
        loaded(viewModel)

        assertTrue(
            viewModel.isReceiptQrValid(
                "t=20261025T1400&s=1234.56&fn=9960440301234567&i=12345&fp=3527837872&n=1",
            ),
        )
        assertFalse(viewModel.isReceiptQrValid("не чек"))
    }


    @Test
    fun `скан чека недоступен доходу, переводу и правке`() = runTest(dispatcher) {
        val source = FakeReceiptSource()
        val incomeVm = viewModel(
            initialKind = TransactionKind.Income,
            prefillCategoryId = "i1",
            prefillDestinationId = "a2",
            receiptSource = source,
        )
        loaded(incomeVm)
        val transferVm = viewModel(
            initialKind = TransactionKind.Transfer,
            prefillAccountId = "a1",
            prefillDestinationId = "a2",
            receiptSource = source,
        )
        loaded(transferVm)
        val existing = Fixtures.tx(
            id = "t1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            date = "2026-10-05",
        )
        val editVm = viewModel(
            ledger(transactions = listOf(existing)),
            transactionId = "t1",
            initialKind = null,
            receiptSource = source,
        )
        loaded(editVm)

        listOf(incomeVm, transferVm, editVm).forEach { vm ->
            vm.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))
        }
        advanceUntilIdle()

        assertEquals(0, source.calls)
        assertNull(content(incomeVm).receipt)
        assertNull(content(transferVm).receipt)
        assertNull(content(editVm).receipt)
    }

    @Test
    fun `неверный QR показывает ошибку и не запускает запрос`() = runTest(dispatcher) {
        val source = FakeReceiptSource()
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.ReceiptScanned("не чек"))
        advanceUntilIdle()

        val state = content(viewModel)
        assertEquals(UiText.Res(R.string.checkout_qr_invalid), state.error)
        assertNull(state.receipt)
        assertFalse(state.receiptLoading)
        assertEquals(0, source.calls)
    }

    @Test
    fun `скан чека показывает загрузку и подставляет позиции`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val source = FakeReceiptSource(
            result = ApiResult.Ok(
                Receipt(
                    shop = "Магнит",
                    total = 200.0,
                    items = listOf(
                        ReceiptItem("Молоко", 100.0, 1.0, 100.0),
                        ReceiptItem("Скидка", 10.0, 1.0, 0.0),
                        ReceiptItem("Хлеб", 50.0, 2.0, 100.0),
                    ),
                ),
            ),
        ).apply { this.gate = gate }
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)

        viewModel.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))

        val loading = content(viewModel)
        assertEquals("2026-10-25", loading.date)
        assertEquals(ReceiptQr.parse(VALID_QR), loading.receipt)
        assertTrue(loading.receiptLoading)
        assertNull(loading.fetchedReceipt)
        advanceUntilIdle()
        assertEquals(1, source.calls)
        viewModel.handleEvent(FormUiEvent.ReceiptScanned(OTHER_QR))
        assertEquals(ReceiptQr.parse(VALID_QR), content(viewModel).receipt)

        gate.complete(Unit)
        advanceUntilIdle()

        val state = content(viewModel)
        assertFalse(state.receiptLoading)
        assertEquals(200.0, state.fetchedReceipt?.total ?: 0.0, DELTA)
        // Общего комментария у расхода больше нет: магазин виден в карточке чека,
        // а названия товаров подставлены в комментарии позиций.
        assertEquals("", state.description)
        assertNull(state.error)
        assertNull(state.receiptFailure)
        assertTrue(state.receiptRetryable)
        assertEquals(2, state.lines.size)
        assertEquals(listOf("Молоко", "Хлеб"), state.lines.map { it.comment })
        assertEquals(listOf("100", "100"), state.lines.map { it.amount })
        assertTrue(state.lines.all { it.subcategoryId.isEmpty() })
    }

    @Test
    fun `скан не перетирает описание и сохраняет строки при пустом чеке`() = runTest(dispatcher) {
        val source = FakeReceiptSource(
            result = ApiResult.Ok(Receipt(shop = "Магнит", total = 50.0, items = emptyList())),
        )
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.DescriptionChanged("Моя покупка"))
        viewModel.handleEvent(FormUiEvent.LineAmountChanged("line-1", "50"))

        viewModel.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))
        advanceUntilIdle()

        val state = content(viewModel)
        assertEquals("Моя покупка", state.description)
        assertEquals(1, state.lines.size)
        assertEquals("50", state.lines.single().amount)
        assertEquals(50.0, state.fetchedReceipt?.total ?: 0.0, DELTA)
        assertFalse(state.receiptLoading)
    }

    @Test
    fun `ошибка проверки чека показывает текст и оставляет QR`() = runTest(dispatcher) {
        val source = FakeReceiptSource(result = ApiResult.Failure(AppError.Network))
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))
        advanceUntilIdle()

        val state = content(viewModel)
        assertFalse(state.receiptLoading)
        assertEquals(UiText.Res(R.string.error_network), state.receiptFailure)
        assertTrue(state.receiptRetryable)
        assertEquals(ReceiptQr.parse(VALID_QR), state.receipt)
        assertEquals(
            FormUiEffect.ShowMessage(UiText.Res(R.string.error_network)),
            effect.await(),
        )
    }

    @Test
    fun `исчерпанный лимит чека не предлагает повторить`() = runTest(dispatcher) {
        val error = AppError.ReceiptQuotaExceeded(
            limit = 15,
            resetsAt = Instant.parse("2026-10-26T21:00:00Z").toEpochMilli(),
        )
        val source = FakeReceiptSource(result = ApiResult.Failure(error))
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()

        viewModel.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))
        advanceUntilIdle()

        val state = content(viewModel)
        assertFalse(state.receiptRetryable)
        assertEquals(error.toUiText(), state.receiptFailure)
        assertEquals(FormUiEffect.ShowMessage(error.toUiText()), effect.await())
    }

    @Test
    fun `очистка чека удаляет позиции из чека и сохраняет дату`() = runTest(dispatcher) {
        val source = FakeReceiptSource(
            result = ApiResult.Ok(
                Receipt(
                    shop = "Магнит",
                    total = 200.0,
                    items = listOf(
                        ReceiptItem("Молоко", 100.0, 1.0, 100.0),
                        ReceiptItem("Хлеб", 100.0, 1.0, 100.0),
                    ),
                ),
            ),
        )
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))
        advanceUntilIdle()
        val scanned = content(viewModel)
        assertEquals(2, scanned.lines.size)

        viewModel.handleEvent(FormUiEvent.ReceiptCleared)

        val state = content(viewModel)
        assertNull(state.receipt)
        assertNull(state.fetchedReceipt)
        assertEquals(scanned.date, state.date)
        assertEquals(1, state.lines.size)
        assertEquals("", state.lines.single().amount)
        assertEquals("", state.lines.single().comment)
    }

    @Test
    fun `очистка чека оставляет позицию, добавленную вручную`() = runTest(dispatcher) {
        val source = FakeReceiptSource(
            result = ApiResult.Ok(
                Receipt(
                    shop = "Магнит",
                    total = 200.0,
                    items = listOf(
                        ReceiptItem("Молоко", 100.0, 1.0, 100.0),
                        ReceiptItem("Хлеб", 100.0, 1.0, 100.0),
                    ),
                ),
            ),
        )
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))
        advanceUntilIdle()
        viewModel.handleEvent(FormUiEvent.LineAdded)
        val manual = content(viewModel).lines.last()

        viewModel.handleEvent(FormUiEvent.ReceiptCleared)

        val state = content(viewModel)
        assertEquals(listOf(manual.key), state.lines.map { it.key })
        assertEquals("", state.lines.single().amount)
    }

    @Test
    fun `очистка чека отменяет незавершённый запрос позиций`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val source = FakeReceiptSource(
            result = ApiResult.Ok(
                Receipt(
                    shop = "Магнит",
                    total = 100.0,
                    items = listOf(ReceiptItem("Молоко", 100.0, 1.0, 100.0)),
                ),
            ),
        ).apply { this.gate = gate }
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))
        assertTrue(content(viewModel).receiptLoading)

        viewModel.handleEvent(FormUiEvent.ReceiptCleared)
        gate.complete(Unit)
        advanceUntilIdle()

        val state = content(viewModel)
        assertNull(state.receipt)
        assertNull(state.fetchedReceipt)
        assertFalse(state.receiptLoading)
        assertEquals(1, state.lines.size)
        assertEquals("", state.lines.single().amount)
    }

    @Test
    fun `очистка чека сбрасывает его поля и снова разрешает повтор`() = runTest(dispatcher) {
        val error = AppError.ReceiptQuotaExceeded(
            limit = 15,
            resetsAt = Instant.parse("2026-10-26T21:00:00Z").toEpochMilli(),
        )
        val source = FakeReceiptSource(result = ApiResult.Failure(error))
        val viewModel = viewModel(prefillCategoryId = "e1", receiptSource = source)
        loaded(viewModel)
        viewModel.handleEvent(FormUiEvent.ReceiptScanned(VALID_QR))
        advanceUntilIdle()
        assertFalse(content(viewModel).receiptRetryable)

        viewModel.handleEvent(FormUiEvent.ReceiptCleared)

        val state = content(viewModel)
        assertNull(state.receipt)
        assertNull(state.fetchedReceipt)
        assertFalse(state.receiptLoading)
        assertNull(state.receiptFailure)
        assertTrue(state.receiptRetryable)
        assertNull(state.error)
    }

    private fun TestScope.loaded(viewModel: TransactionFormViewModel): FormUiState.Content {
        advanceUntilIdle()
        return content(viewModel)
    }

    private fun content(viewModel: TransactionFormViewModel): FormUiState.Content =
        viewModel.uiState.value as? FormUiState.Content ?: error("форма не загружена")

    private fun viewModel(
        ledger: LedgerRepository = ledger(),
        transactionId: String? = null,
        initialKind: TransactionKind? = TransactionKind.Expense,
        splitId: String? = null,
        prefillAccountId: String? = null,
        prefillCategoryId: String? = null,
        prefillDestinationId: String? = null,
        receiptSource: ReceiptSource = NoReceiptSource,
    ): TransactionFormViewModel = TransactionFormViewModel(
        transactionId = transactionId,
        initialKind = initialKind,
        splitId = splitId,
        prefillAccountId = prefillAccountId,
        prefillCategoryId = prefillCategoryId,
        prefillDestinationId = prefillDestinationId,
        loadForm = LoadTransactionFormUseCase(ledger),
        loadAllSubcategories = LoadAllSubcategoriesUseCase(ledger),
        saveCheckout = SaveCheckoutUseCase(ledger),
        saveSplitPurchase = SaveSplitPurchaseUseCase(ledger),
        saveTransaction = SaveTransactionUseCase(ledger),
        deleteTransaction = DeleteTransactionUseCase(ledger),
        deleteSplitPurchase = DeleteSplitPurchaseUseCase(ledger),
        createTag = CreateTagUseCase(ledger),
        getRates = GetRatesUseCase(session),
        fetchReceipt = FetchReceiptUseCase(receiptSource),
        buildFromReceipt = BuildCheckoutFromReceiptUseCase(),
    )

    private fun ledger(
        categories: List<Category> = listOf(account, usdAccount, products, transport, salary),
        transactions: List<Transaction> = emptyList(),
        subcategories: List<Subcategory> = listOf(sub1, sub2),
        tags: List<Tag> = emptyList(),
    ) = FakeLedgerRepository(
        categories = categories,
        transactions = transactions,
        subcategories = subcategories,
        tags = tags,
    )

    private class FailingLedger(
        private val delegate: FakeLedgerRepository,
    ) : LedgerRepository by delegate {
        val saved: List<Transaction> get() = delegate.saved
        var failCategories = false
        var failTags = false
        var failCreateAll = false
        var failSave = false
        var failSoftDelete = false

        override suspend fun categoriesSnapshot(): List<Category> {
            if (failCategories) error("db is locked")
            return delegate.categoriesSnapshot()
        }

        override suspend fun tagsSnapshot(): List<Tag> {
            if (failTags) error("db is locked")
            return delegate.tagsSnapshot()
        }

        override suspend fun createAll(transactions: List<Transaction>): List<String> {
            if (failCreateAll) error("db is locked")
            return delegate.createAll(transactions)
        }

        override suspend fun save(transaction: Transaction) {
            if (failSave) error("db is locked")
            delegate.save(transaction)
        }

        override suspend fun softDelete(id: String) {
            if (failSoftDelete) error("db is locked")
            delegate.softDelete(id)
        }
    }

    private class FakeReceiptSource(
        var result: ApiResult<Receipt> = ApiResult.Failure(AppError.Unexpected("нет чека")),
    ) : ReceiptSource {
        var calls = 0
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt> {
            calls++
            gate?.await()
            return result
        }
    }

    private object NoReceiptSource : ReceiptSource {
        override suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt> =
            ApiResult.Failure(AppError.Unexpected("чек не нужен в этом тесте"))
    }

    private companion object {
        const val DELTA = 0.0001
        const val VALID_QR =
            "t=20261025T1400&s=200.00&fn=9960440301234567&i=12345&fp=3527837872&n=1"
        const val OTHER_QR =
            "t=20261026T1500&s=300.00&fn=9960440301234567&i=12345&fp=3527837872&n=1"
    }
}
