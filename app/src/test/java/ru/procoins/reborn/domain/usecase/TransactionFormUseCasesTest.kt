package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.TransactionKind

class TransactionFormUseCasesTest {

    private val categories = listOf(
        Fixtures.account("a1", name = "Карта"),
        Fixtures.expenseCategory("e1", name = "Продукты"),
        Fixtures.expenseCategory("e2", name = "Хозтовары"),
    )

    @Test
    fun `форма покупки собирается только из позиций её группы`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = categories,
            transactions = listOf(
                Fixtures.tx(id = "t1", categoryId = "e1", amount = 100.0, idSplit = "g1"),
                Fixtures.tx(id = "t2", categoryId = "e2", amount = 200.0, idSplit = "g1"),
                Fixtures.tx(id = "t3", categoryId = "e1", amount = 50.0),
                Fixtures.tx(id = "t4", categoryId = "e1", amount = 70.0, idSplit = "g2"),
                // Удалённая позиция группы не попадает в форму: она не активна.
                Fixtures.tx(id = "t5", categoryId = "e1", amount = 30.0, idSplit = "g1", status = 0),
            ),
        )

        val form = LoadTransactionFormUseCase(ledger)(transactionId = null, splitId = "g1")

        assertEquals(listOf("t1", "t2"), form.parts.map { it.id })
        assertEquals("t1", form.transaction?.id)
        assertEquals(TransactionKind.Expense, form.kind)
        assertEquals("a1", form.accounts.single().id)
    }

    @Test
    fun `форма покупки собирает метки всех её позиций`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = categories,
            transactions = listOf(
                Fixtures.tx(id = "t1", categoryId = "e1", amount = 100.0, idSplit = "g1"),
                Fixtures.tx(id = "t2", categoryId = "e2", amount = 200.0, idSplit = "g1"),
            ),
        )
        // Метка осталась только на второй позиции — так выглядели покупки, сохранённые
        // до исправления ID связей меток.
        ledger.tagIds["t2"] = setOf("tag-a")

        val form = LoadTransactionFormUseCase(ledger)(transactionId = null, splitId = "g1")

        assertEquals(setOf("tag-a"), form.selectedTagIds)
    }

    @Test
    fun `форма загружает остатки счетов для шторки выбора`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = listOf(
                Fixtures.account("a1", value = 1_000.0),
                Fixtures.expenseCategory("e1", name = "Продукты"),
            ),
            transactions = listOf(
                Fixtures.tx(id = "t1", accountId = "a1", categoryId = "e1", amount = 100.0),
            ),
        )

        val form = LoadTransactionFormUseCase(ledger)(transactionId = null, splitId = null)

        assertEquals(900.0, form.accountBalances.getValue("a1"), 0.001)
    }

    @Test
    fun `форма получает счет по умолчанию из настроек`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)

        val form = LoadTransactionFormUseCase(ledger, loadDefaultAccountId = { "a1" })(
            transactionId = null,
            splitId = null,
        )

        assertEquals("a1", form.defaultAccountId)
    }

    @Test
    fun `новая форма берёт первый счёт и первую статью расхода`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)

        val form = LoadTransactionFormUseCase(ledger)(transactionId = null, splitId = null)

        assertEquals(null, form.transaction)
        assertEquals(TransactionKind.Expense, form.kind)
        assertEquals(listOf("e1", "e2"), form.categories.map { it.id })
        assertEquals(listOf("a1", "e1", "e2"), form.allCategories.map { it.id })
        assertEquals("a1", form.accounts.single().id)
    }
}
