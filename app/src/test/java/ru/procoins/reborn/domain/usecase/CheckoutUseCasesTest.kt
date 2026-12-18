package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.CheckoutEntry
import ru.procoins.reborn.domain.model.CheckoutSaveResult
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.model.TransactionValidation

class CheckoutUseCasesTest {

    private val categories = listOf(
        Fixtures.account("a1", name = "Карта"),
        Fixtures.account("a2", name = "Доллары", currency = "USD"),
        Fixtures.expenseCategory("e1", name = "Продукты"),
        Fixtures.expenseCategory("e2", name = "Хозтовары"),
    )

    @Test
    fun `покупка из двух статей создаёт две операции с общим split`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "2026-10-24",
            description = "Магнит",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 1102.90),
                CheckoutEntry("e2", "", 254.52),
            ),
            rates = Fixtures.rates,
        )

        assertTrue(result is CheckoutSaveResult.Saved)
        val created = ledger.saved
        assertEquals(2, created.size)
        assertEquals(listOf(1102.90, 254.52), created.map { it.amount })
        assertEquals("purse", created.first().rawType)
        assertEquals("a1", created.first().accountId)
        assertNotEquals("0", created.first().idSplit)
        assertEquals(created[0].idSplit, created[1].idSplit)
        assertEquals(created[0].idSplit, (result as CheckoutSaveResult.Saved).groupId)
        assertEquals(2, result.ids.size)
    }

    @Test
    fun `одна статья остаётся обычной операцией без split`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(CheckoutEntry("e1", "", 300.0)),
            rates = Fixtures.rates,
        )

        assertTrue(result is CheckoutSaveResult.Saved)
        assertEquals("0", ledger.saved.single().idSplit)
        assertEquals("0", (result as CheckoutSaveResult.Saved).groupId)
    }

    @Test
    fun `дубли статьи пишутся отдельными операциями`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        save(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 100.10),
                CheckoutEntry("e1", "", 200.20),
            ),
            rates = Fixtures.rates,
        )

        // Каждая строка формы — своя операция: покупка остаётся разбитой, как её ввели.
        val created = ledger.saved
        assertEquals(listOf(100.10, 200.20), created.map { it.amount })
        assertNotEquals("0", created.first().idSplit)
        assertEquals(created[0].idSplit, created[1].idSplit)
    }

    @Test
    fun `нулевая строка отклоняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 100.0),
                CheckoutEntry("e2", "", 0.0),
            ),
            rates = Fixtures.rates,
        )

        assertEquals(
            CheckoutSaveResult.Invalid(TransactionValidation.AmountInvalid),
            result,
        )
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `пустой список отклоняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        val result = save("a1", "2026-10-24", "", "RUB", emptyList(), Fixtures.rates)

        assertEquals(
            CheckoutSaveResult.Invalid(TransactionValidation.AmountInvalid),
            result,
        )
    }

    @Test
    fun `неизвестный счёт отклоняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "missing",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(CheckoutEntry("e1", "", 100.0)),
            rates = Fixtures.rates,
        )

        assertEquals(
            CheckoutSaveResult.Invalid(TransactionValidation.AccountMissing),
            result,
        )
    }

    @Test
    fun `неизвестная статья отклоняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(CheckoutEntry("missing", "", 100.0)),
            rates = Fixtures.rates,
        )

        assertEquals(
            CheckoutSaveResult.Invalid(TransactionValidation.CategoryMissing),
            result,
        )
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `неверная дата отклоняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "24.10.2026",
            description = "",
            currency = "RUB",
            entries = listOf(CheckoutEntry("e1", "", 100.0)),
            rates = Fixtures.rates,
        )

        assertEquals(
            CheckoutSaveResult.Invalid(TransactionValidation.DateInvalid),
            result,
        )
    }

    @Test
    fun `валюта счёта задаёт сумму и рублёвый эквивалент`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        save(
            accountId = "a2",
            date = "2026-10-24",
            description = "",
            currency = "USD",
            entries = listOf(CheckoutEntry("e1", "", 10.0)),
            rates = Fixtures.rates,
        )

        val created = ledger.saved.single()
        assertEquals(10.0, created.amount, DELTA)
        assertEquals(900.0, created.amountRub, DELTA)
        assertEquals("RUB", created.currency)
    }

    @Test
    fun `название позиции не становится описанием операции`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        save(
            accountId = "a1",
            date = "2026-10-24",
            description = "Магнит",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 1102.90, title = "Молоко 3,2%"),
                CheckoutEntry("e2", "", 254.52),
            ),
            rates = Fixtures.rates,
        )

        // Название позиции чека без явного комментария по-прежнему не попадает в описание:
        // описание берётся из общего поля покупки.
        assertEquals(listOf("Магнит", "Магнит"), ledger.saved.map { it.description })
    }

    @Test
    fun `комментарий позиции переопределяет общее описание своей операции`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        save(
            accountId = "a1",
            date = "2026-10-24",
            description = "Магнит",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 1102.90, comment = "Молоко 3,2%"),
                CheckoutEntry("e2", "", 254.52, comment = ""),
            ),
            rates = Fixtures.rates,
        )

        // Явный комментарий (даже пустой) принадлежит только своей операции;
        // общее поле используется лишь там, где комментарий не задан.
        assertEquals(listOf("Молоко 3,2%", ""), ledger.saved.map { it.description })
    }

    @Test
    fun `слишком длинный комментарий позиции не сохраняется`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 100.0, comment = "я".repeat(DESCRIPTION_LIMIT + 1)),
            ),
            rates = Fixtures.rates,
        )

        assertEquals(CheckoutSaveResult.Invalid(TransactionValidation.DescriptionTooLong), result)
        assertTrue(ledger.saved.isEmpty())
    }

    @Test
    fun `позиции одной статьи сохраняются по отдельности без названий`() = runBlocking {
        val ledger = FakeLedgerRepository(categories = categories)
        val save = SaveCheckoutUseCase(ledger)

        save(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 60.0, title = "Молоко"),
                CheckoutEntry("e1", "", 40.0, title = "Хлеб"),
            ),
            rates = Fixtures.rates,
        )

        val created = ledger.saved
        assertEquals(listOf(60.0, 40.0), created.map { it.amount })
        assertEquals(listOf("", ""), created.map { it.description })
    }

    @Test
    fun `доход пишется счётом в CATEGORY и статьёй в FROMCATEGORY`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = categories + Fixtures.incomeCategory("i1", name = "Зарплата"),
        )
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "2026-10-24",
            description = "Аванс",
            currency = "RUB",
            entries = listOf(CheckoutEntry("i1", "", 50000.0)),
            rates = Fixtures.rates,
            kind = TransactionKind.Income,
        )

        assertTrue(result is CheckoutSaveResult.Saved)
        val created = ledger.saved.single()
        assertEquals("profit", created.rawType)
        // У дохода серверные поля перевёрнуты: счёт — в categoryId, статья — в accountId.
        assertEquals("a1", created.categoryId)
        assertEquals("i1", created.accountId)
        assertEquals(50000.0, created.amount, DELTA)
    }

    @Test
    fun `метки покупки ставятся на все её операции`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = categories,
            tags = listOf(Tag("t1", "Продукты"), Tag("t2", "Командировка")),
        )
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 1102.90),
                CheckoutEntry("e2", "", 254.52),
            ),
            rates = Fixtures.rates,
            tagIds = setOf("t1", "t2"),
        )

        val saved = result as CheckoutSaveResult.Saved
        assertEquals(2, saved.ids.size)
        saved.ids.forEach { id ->
            assertEquals(setOf("t1", "t2"), ledger.tagIdsForTransaction(id))
        }
    }

    @Test
    fun `метки одинаковых строк тоже ставятся на каждую`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = categories,
            tags = listOf(Tag("t1", "Продукты")),
        )
        val save = SaveCheckoutUseCase(ledger)

        val result = save(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 60.0),
                CheckoutEntry("e1", "", 40.0),
            ),
            rates = Fixtures.rates,
            tagIds = setOf("t1"),
        )

        val saved = result as CheckoutSaveResult.Saved
        assertEquals(2, saved.ids.size)
        saved.ids.forEach { id -> assertEquals(setOf("t1"), ledger.tagIdsForTransaction(id)) }
    }

    @Test
    fun `правка покупки обновляет позиции по id, создаёт новые и убирает лишние`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = categories,
            transactions = listOf(
                Fixtures.tx(id = "t1", categoryId = "e1", amount = 100.0, idSplit = "g1"),
                Fixtures.tx(id = "t2", categoryId = "e2", amount = 200.0, idSplit = "g1"),
            ),
        )

        val result = SaveSplitPurchaseUseCase(ledger)(
            groupId = "g1",
            accountId = "a1",
            date = "2026-10-25",
            description = "Магнит",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 150.0, id = "t1", comment = "Хлеб"),
                CheckoutEntry("e2", "", 300.0, comment = ""),
            ),
            rates = Fixtures.rates,
        )

        assertTrue(result is CheckoutSaveResult.Saved)
        assertEquals(150.0, ledger.saved.first { it.id == "t1" }.amount, DELTA)
        assertEquals("2026-10-25", ledger.saved.first { it.id == "t1" }.date)
        assertEquals(0, ledger.saved.first { it.id == "t2" }.status)
        val fresh = ledger.saved.filter { it.id != "t1" && it.id != "t2" && it.isActive }
        assertEquals(1, fresh.size)
        assertEquals(300.0, fresh.single().amount, DELTA)
        assertEquals("g1", fresh.single().idSplit)
        assertEquals("g1", ledger.saved.first { it.id == "t1" }.idSplit)
        assertEquals("Хлеб", ledger.saved.first { it.id == "t1" }.description)
        assertEquals("", fresh.single().description)
    }

    @Test
    fun `правка покупки до одной позиции убирает split`() = runBlocking {
        val ledger = FakeLedgerRepository(
            categories = categories,
            transactions = listOf(
                Fixtures.tx(id = "t1", categoryId = "e1", amount = 100.0, idSplit = "g1"),
                Fixtures.tx(id = "t2", categoryId = "e2", amount = 200.0, idSplit = "g1"),
            ),
        )

        SaveSplitPurchaseUseCase(ledger)(
            groupId = "g1",
            accountId = "a1",
            date = "2026-10-25",
            description = "",
            currency = "RUB",
            entries = listOf(CheckoutEntry("e1", "", 150.0, id = "t1")),
            rates = Fixtures.rates,
        )

        assertEquals("0", ledger.saved.first { it.id == "t1" }.idSplit)
        assertEquals(0, ledger.saved.first { it.id == "t2" }.status)
    }

    @Test
    fun `удаление покупки мягко удаляет все её позиции`() = runBlocking {
        val ledger = FakeLedgerRepository(
            transactions = listOf(
                Fixtures.tx(id = "t1", amount = 100.0, idSplit = "g1"),
                Fixtures.tx(id = "t2", amount = 200.0, idSplit = "g1"),
                Fixtures.tx(id = "t3", amount = 50.0),
            ),
        )

        DeleteSplitPurchaseUseCase(ledger)("g1")

        assertEquals(listOf(0, 0), ledger.saved.filter { it.idSplit == "g1" }.map { it.status })
        assertEquals(1, ledger.saved.first { it.id == "t3" }.status)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
