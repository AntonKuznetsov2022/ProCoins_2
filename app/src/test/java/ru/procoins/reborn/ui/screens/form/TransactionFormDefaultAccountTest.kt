package ru.procoins.reborn.ui.screens.form

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.ReceiptSource
import ru.procoins.reborn.domain.usecase.BuildCheckoutFromReceiptUseCase
import ru.procoins.reborn.domain.usecase.CreateTagUseCase
import ru.procoins.reborn.domain.usecase.DeleteSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.DeleteTransactionUseCase
import ru.procoins.reborn.domain.usecase.FetchReceiptUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.LoadAllSubcategoriesUseCase
import ru.procoins.reborn.domain.usecase.LoadTransactionFormUseCase
import ru.procoins.reborn.domain.usecase.SaveCheckoutUseCase
import ru.procoins.reborn.domain.usecase.SaveSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.SaveTransactionUseCase

/** Новая операция берёт счёт из звезды по умолчанию; предзаполнение важнее неё. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionFormDefaultAccountTest {

    private val dispatcher = StandardTestDispatcher()
    private val ledger = FakeLedgerRepository(
        categories = listOf(
            Fixtures.account("a1", "Карта", position = 0),
            Fixtures.account("a2", "Наличные", position = 1),
            Fixtures.expenseCategory("e1", "Продукты"),
            Fixtures.incomeCategory("i1", "Зарплата"),
        ),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `расход и доход подставляют счет по умолчанию`() = runTest(dispatcher) {
        val expense = viewModel(TransactionKind.Expense, defaultAccountId = "a2")
        advanceUntilIdle()
        assertEquals("a2", content(expense).accountId)

        val income = viewModel(TransactionKind.Income, defaultAccountId = "a2")
        advanceUntilIdle()
        assertEquals("a2", content(income).accountId)
    }

    @Test
    fun `предзаполнение жеста важнее счета по умолчанию`() = runTest(dispatcher) {
        val viewModel = viewModel(
            TransactionKind.Expense,
            defaultAccountId = "a2",
            prefillAccountId = "a1",
        )
        advanceUntilIdle()

        assertEquals("a1", content(viewModel).accountId)
    }

    private fun content(viewModel: TransactionFormViewModel): FormUiState.Content =
        viewModel.uiState.value as? FormUiState.Content ?: error("форма не загружена")

    private fun viewModel(
        kind: TransactionKind,
        defaultAccountId: String? = null,
        prefillAccountId: String? = null,
    ): TransactionFormViewModel = TransactionFormViewModel(
        transactionId = null,
        initialKind = kind,
        splitId = null,
        prefillAccountId = prefillAccountId,
        prefillCategoryId = null,
        prefillDestinationId = null,
        loadForm = LoadTransactionFormUseCase(ledger) { defaultAccountId },
        loadAllSubcategories = LoadAllSubcategoriesUseCase(ledger),
        saveCheckout = SaveCheckoutUseCase(ledger),
        saveSplitPurchase = SaveSplitPurchaseUseCase(ledger),
        saveTransaction = SaveTransactionUseCase(ledger),
        deleteTransaction = DeleteTransactionUseCase(ledger),
        deleteSplitPurchase = DeleteSplitPurchaseUseCase(ledger),
        createTag = CreateTagUseCase(ledger),
        getRates = GetRatesUseCase(FakeSessionRepository()),
        fetchReceipt = FetchReceiptUseCase(NoReceipt),
        buildFromReceipt = BuildCheckoutFromReceiptUseCase(),
    )

    private object NoReceipt : ReceiptSource {
        override suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt> =
            ApiResult.Failure(AppError.Unexpected("не используется"))
    }
}
