package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.NewTransaction
import ru.procoins.reborn.domain.model.SaveTransactionResult
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.model.TransactionValidation

class SaveTransactionUseCaseTest {

    private val categories = listOf(
        Fixtures.account("a1", name = "Карта", currency = "RUB"),
        Fixtures.account("a2", name = "Доллары", currency = "USD"),
        Fixtures.expenseCategory("e1", name = "Кафе"),
        Fixtures.incomeCategory("i1", name = "Зарплата"),
    )

    @Test
    fun `расход сохраняется в валюте счёта и статьи`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveTransactionUseCase(ledger)

        val result = save(
            existing = null,
            draft = draft(
                kind = TransactionKind.Expense,
                amount = 1500.0,
                categoryId = "e1",
                accountId = "a1",
            ),
            rates = Fixtures.rates,
        )

        assertTrue(result is SaveTransactionResult.Saved)
        val created = ledger.saved.single()
        assertEquals("purse", created.rawType)
        assertEquals("e1", created.categoryId)
        assertEquals("a1", created.accountId)
        assertEquals(1500.0, created.amount, DELTA)
        assertEquals(1500.0, created.amountRub, DELTA)
        assertEquals("RUB", created.currency)
        assertEquals("u1", created.uid)
        assertEquals(1, created.status)
        assertEquals("2026-10-24", created.date)
    }

    @Test
    fun `доход в долларовый счёт пересчитывается в валюту статьи`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveTransactionUseCase(ledger)

        save(
            existing = null,
            draft = draft(
                kind = TransactionKind.Income,
                amount = 9000.0,
                categoryId = "i1",
                accountId = "",
                destinationId = "a2",
            ),
            rates = Fixtures.rates,
        )

        val created = ledger.saved.single()
        assertEquals("profit", created.rawType)
        assertEquals("a2", created.categoryId)
        assertEquals("i1", created.accountId)
        assertEquals(9000.0, created.amount, DELTA)
        assertEquals(100.0, created.amountRub, DELTA)
        assertEquals("USD", created.currency)
    }

    @Test
    fun `перевод между валютами сохраняет обе суммы`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveTransactionUseCase(ledger)

        save(
            existing = null,
            draft = draft(
                kind = TransactionKind.Transfer,
                amount = 900.0,
                categoryId = "",
                accountId = "a1",
                destinationId = "a2",
            ),
            rates = Fixtures.rates,
        )

        val created = ledger.saved.single()
        assertEquals("transfer", created.rawType)
        assertEquals("a2", created.categoryId)
        assertEquals("a1", created.accountId)
        assertEquals(900.0, created.amount, DELTA)
        assertEquals(10.0, created.amountRub, DELTA)
        assertEquals("USD", created.currency)
    }

    @Test
    fun `нельзя сохранить нулевую сумму`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveTransactionUseCase(ledger)

        val result = save(null, draft(amount = 0.0), Fixtures.rates)

        assertEquals(
            SaveTransactionResult.Invalid(TransactionValidation.AmountInvalid),
            result,
        )
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `расход без категории отклоняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveTransactionUseCase(ledger)

        val result = save(null, draft(categoryId = ""), Fixtures.rates)

        assertEquals(
            SaveTransactionResult.Invalid(TransactionValidation.CategoryMissing),
            result,
        )
    }

    @Test
    fun `перевод на тот же счёт отклоняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveTransactionUseCase(ledger)

        val result = save(
            null,
            draft(
                kind = TransactionKind.Transfer,
                categoryId = "",
                accountId = "a1",
                destinationId = "a1",
            ),
            Fixtures.rates,
        )

        assertEquals(
            SaveTransactionResult.Invalid(TransactionValidation.SameAccount),
            result,
        )
    }

    @Test
    fun `некорректная дата отклоняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveTransactionUseCase(ledger)

        val result = save(null, draft(date = "24.10.2026"), Fixtures.rates)

        assertEquals(
            SaveTransactionResult.Invalid(TransactionValidation.DateInvalid),
            result,
        )
    }

    @Test
    fun `правка сохраняет идентификаторы и скрытые поля`() = runBlocking {
        val existing = Fixtures.tx(
            id = "x1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            uid = "u7",
            description = "старое",
        ).copy(period = 42, iteration = "5")
        val ledger = FakeLedgerRepository(categories = categories, transactions = listOf(existing))
        val save = SaveTransactionUseCase(ledger)

        val result = save(
            existing = existing,
            draft = draft(amount = 200.0, description = "новое", categoryId = "e1", accountId = "a1"),
            rates = Fixtures.rates,
        )

        assertTrue(result is SaveTransactionResult.Saved)
        val updated = ledger.saved.single()
        assertEquals("x1", updated.id)
        assertEquals("u7", updated.uid)
        assertEquals(42, updated.period)
        assertEquals("5", updated.iteration)
        assertEquals(200.0, updated.amount, DELTA)
        assertEquals("новое", updated.description)
    }

    @Test
    fun `удаление переводит операцию в неактивные`() = runBlocking {
        val existing = Fixtures.tx(id = "x1", amount = 100.0)
        val ledger = FakeLedgerRepository(transactions = listOf(existing))
        val delete = DeleteTransactionUseCase(ledger)

        delete("x1")

        assertEquals(0, ledger.saved.single().status)
    }

    @Test
    fun `форма перевода показывает счета и валюту источника`() = runBlocking {
        val existing = Fixtures.tx(
            id = "t1",
            rawType = "transfer",
            categoryId = "a2",
            accountId = "a1",
            amount = 900.0,
        )
        val ledger = FakeLedgerRepository(categories = categories, transactions = listOf(existing))
        val loadForm = LoadTransactionFormUseCase(ledger)

        val form = loadForm("t1")

        assertEquals(TransactionKind.Transfer, form.kind)
        assertEquals("a1", form.transaction?.accountId)
        assertEquals("a2", form.transaction?.categoryId)
        assertTrue(form.categories.isEmpty())
        assertEquals(2, form.destinations.size)
        assertEquals("RUB", form.currency)
    }

    @Test
    fun `новая форма расхода по умолчанию открывает расход`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val loadForm = LoadTransactionFormUseCase(ledger)

        val form = loadForm(null)

        assertEquals(TransactionKind.Expense, form.kind)
        assertEquals("e1", form.categories.first().id)
        assertEquals("RUB", form.currency)
    }

    @Test
    fun `статьи и подкатегории сортируются по алфавиту`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = listOf(
                Fixtures.expenseCategory("e1", name = "Ягоды", position = 1),
                Fixtures.expenseCategory("e2", name = "Арбузы", position = 2),
            ),
            subcategories = listOf(
                Subcategory("s1", "Яблоки", "e2"),
                Subcategory("s2", "Абрикосы", "e2"),
            ),
        )

        val form = LoadTransactionFormUseCase(ledger)(null)

        assertEquals(listOf("Арбузы", "Ягоды"), form.categories.map { it.name })
        assertEquals("e2", form.categories.first().id)
        assertEquals(listOf("Абрикосы", "Яблоки"), form.subcategories.map { it.name })
    }

    @Test
    fun `метки загружаются по алфавиту и сохраняются вместе с операцией`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = categories,
            tags = listOf(Tag("t1", "Яблоки"), Tag("t2", "Абрикосы")),
        )
        val loadForm = LoadTransactionFormUseCase(ledger)
        val save = SaveTransactionUseCase(ledger)

        val form = loadForm(null)
        assertEquals(listOf("Абрикосы", "Яблоки"), form.tags.map { it.name })

        val result = save(
            existing = null,
            draft = draft(tagIds = setOf("t1", "t2")),
            rates = Fixtures.rates,
        )

        assertTrue(result is SaveTransactionResult.Saved)
        assertEquals(setOf("t1", "t2"), ledger.tagIds[(result as SaveTransactionResult.Saved).id])
    }

    @Test
    fun `правка заменяет метки операции`() = runBlocking {
        val existing = Fixtures.tx(id = "x1", amount = 100.0)
        val ledger = FakeLedgerRepository(categories = categories, transactions = listOf(existing))
        ledger.tagIds["x1"] = setOf("t1")

        val form = LoadTransactionFormUseCase(ledger)("x1")
        assertEquals(setOf("t1"), form.selectedTagIds)

        SaveTransactionUseCase(ledger)(
            existing = existing,
            draft = draft(tagIds = setOf("t2")),
            rates = Fixtures.rates,
        )

        assertEquals(setOf("t2"), ledger.tagIds["x1"])
    }

    @Test
    fun `все подкатегории доступны сразу и по алфавиту`() = runBlocking {
        val ledger = FakeLedgerRepository(
            subcategories = listOf(
                Subcategory("s1", "Яблоки", "e2"),
                Subcategory("s2", "Абрикосы", "e1"),
            ),
        )

        val all = LoadAllSubcategoriesUseCase(ledger)()

        assertEquals(listOf("Абрикосы", "Яблоки"), all.map { it.name })
        assertEquals(listOf("e1", "e2"), all.map { it.categoryId })
    }

    @Test
    fun `копия операции создаётся на сегодня и без связи с покупкой`() = runBlocking {
        val source = Fixtures.tx(id = "t1", amount = 320.0, description = "Кофе", idSplit = "split-1")
        val ledger = FakeLedgerRepository(categories = categories, transactions = listOf(source))
        ledger.tagIds["t1"] = setOf("tag-1")

        val result = CopyTransactionUseCase(ledger)("t1")

        assertTrue(result is ApiResult.Ok)
        val copy = ledger.saved.single { it.id != "t1" }
        assertEquals(source.amount, copy.amount, DELTA)
        assertEquals(source.description, copy.description)
        assertEquals(Dates.today(), copy.date)
        assertEquals("0", copy.idSplit)
        assertEquals(setOf("tag-1"), ledger.tagIds[copy.id])
    }

    private fun draft(
        kind: TransactionKind = TransactionKind.Expense,
        amount: Double = 100.0,
        currency: String = "RUB",
        categoryId: String = "e1",
        accountId: String = "a1",
        destinationId: String = "",
        description: String = "",
        date: String = "2026-10-24",
        tagIds: Set<String> = emptySet(),
    ) = NewTransaction(
        kind = kind,
        amount = amount,
        currency = currency,
        categoryId = categoryId,
        accountId = accountId,
        destinationId = destinationId,
        subcategoryId = "",
        description = description,
        date = date,
        time = "",
        tagIds = tagIds,
    )

    private companion object {
        const val DELTA = 0.0001
    }
}
