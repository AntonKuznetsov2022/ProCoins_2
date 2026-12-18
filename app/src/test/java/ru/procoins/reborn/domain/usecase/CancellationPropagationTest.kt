package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.CheckoutEntry
import ru.procoins.reborn.domain.model.NewTransaction
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.CsvExporter
import ru.procoins.reborn.domain.repository.LedgerRepository

/**
 * Отмена корутины — управляющий сигнал, а не сбой: use case'ы обязаны пробрасывать
 * `CancellationException`, иначе отменённая операция превратится в ложный результат.
 */
class CancellationPropagationTest {

    private val categories = listOf(
        Fixtures.account("a1", name = "Карта"),
        Fixtures.account("a2", name = "Доллары", currency = "USD"),
        Fixtures.expenseCategory("e1", name = "Продукты"),
        Fixtures.expenseCategory("e2", name = "Хозтовары"),
    )

    @Test
    fun `ExportCsvUseCase пробрасывает отмену`() = assertCancellation {
        val exporter = object : CsvExporter {
            override suspend fun export(): String = cancelled()
        }
        ExportCsvUseCase(exporter)()
    }

    @Test
    fun `SaveCheckoutUseCase пробрасывает отмену`() = assertCancellation {
        val ledger = CancellingLedger(FakeLedgerRepository(categories = categories))
        SaveCheckoutUseCase(ledger)(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(CheckoutEntry("e1", "", 100.0)),
            rates = Fixtures.rates,
        )
    }

    @Test
    fun `SaveSplitPurchaseUseCase пробрасывает отмену`() = assertCancellation {
        val ledger = CancellingLedger(FakeLedgerRepository(categories = categories))
        SaveSplitPurchaseUseCase(ledger)(
            groupId = "g1",
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(CheckoutEntry("e1", "", 100.0)),
            rates = Fixtures.rates,
        )
    }

    @Test
    fun `DeleteSplitPurchaseUseCase пробрасывает отмену`() = assertCancellation {
        val ledger = CancellingLedger(
            FakeLedgerRepository(
                categories = categories,
                transactions = listOf(Fixtures.tx(id = "t1", amount = 100.0, idSplit = "g1")),
            )
        )
        DeleteSplitPurchaseUseCase(ledger)("g1")
    }

    @Test
    fun `SaveTransactionUseCase пробрасывает отмену`() = assertCancellation {
        val ledger = CancellingLedger(FakeLedgerRepository(categories = categories))
        SaveTransactionUseCase(ledger)(
            existing = null,
            draft = NewTransaction(
                kind = TransactionKind.Expense,
                amount = 100.0,
                currency = "RUB",
                categoryId = "e1",
                accountId = "a1",
                destinationId = "",
                subcategoryId = "",
                description = "",
                date = "2026-10-24",
                time = "",
            ),
            rates = Fixtures.rates,
        )
    }

    @Test
    fun `DeleteTransactionUseCase пробрасывает отмену`() = assertCancellation {
        val ledger = CancellingLedger(FakeLedgerRepository(categories = categories))
        DeleteTransactionUseCase(ledger)("t1")
    }

    @Test
    fun `CopyTransactionUseCase пробрасывает отмену`() = assertCancellation {
        val ledger = CancellingLedger(
            FakeLedgerRepository(
                categories = categories,
                transactions = listOf(Fixtures.tx(id = "t1", amount = 100.0)),
            )
        )
        CopyTransactionUseCase(ledger)("t1")
    }

    private fun assertCancellation(block: suspend () -> Unit) = runBlocking {
        try {
            block()
            fail("Ожидалась CancellationException")
        } catch (e: CancellationException) {
            assertEquals(CANCELLED, e.message)
        }
    }

    private class CancellingLedger(delegate: LedgerRepository) : LedgerRepository by delegate {
        override suspend fun create(transaction: Transaction): String = cancelled()

        override suspend fun createAll(transactions: List<Transaction>): List<String> = cancelled()

        override suspend fun save(transaction: Transaction) = cancelled()

        override suspend fun softDelete(id: String) = cancelled()
    }

    private companion object {
        const val CANCELLED = "cancelled"

        fun cancelled(): Nothing = throw CancellationException(CANCELLED)
    }
}
