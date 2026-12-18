package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.receipt.DemoReceiptSource
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.CheckoutSaveResult
import ru.procoins.reborn.domain.model.ReceiptQr

/**
 * Весь сценарий целиком, без UI и сети: QR чека → позиции → разнесение по статьям → сохранение.
 * Демо-источник стоит на месте провайдера, поэтому тест проверяет именно стыковку слоёв.
 */
class CheckoutFromReceiptFlowTest {

    private val qrRaw =
        "t=20261025T1400&s=1357.42&fn=9960440301234567&i=12345&fp=3527837872&n=1"

    private val categories = listOf(
        Fixtures.account("a1"),
        Fixtures.expenseCategory("e1", name = "Продукты"),
        Fixtures.expenseCategory("e2", name = "Хозтовары"),
    )

    @Test
    fun `чек разносится по статьям и сохраняется одной покупкой`() = runBlocking {
        val qr = ReceiptQr.parse(qrRaw)!!
        val receipt = (DemoReceiptSource().fetch(qr) as ApiResult.Ok).value
        val lines = BuildCheckoutFromReceiptUseCase()(receipt, "e1")

        assertEquals(receipt.items.size, lines.size)
        assertEquals(receipt.total, lines.sumOf { it.amount }, DELTA)

        // Пользователь разложил позиции: вторая уходит в другую статью.
        val assigned = lines.mapIndexed { index, entry ->
            if (index == 1) entry.copy(categoryId = "e2") else entry
        }

        val ledger = FakeLedgerRepository(categories = categories)
        val result = SaveCheckoutUseCase(ledger)(
            accountId = "a1",
            date = qr.date,
            description = receipt.shop,
            currency = "RUB",
            entries = assigned,
            rates = Fixtures.rates,
        )

        assertTrue(result is CheckoutSaveResult.Saved)
        // Каждая строка чека — своя операция, даже когда две строки попали в «Продукты».
        assertEquals(lines.size, ledger.saved.size)
        assertEquals(1357.42, ledger.saved.sumOf { it.amount }, DELTA)
        val splits = ledger.saved.map { it.idSplit }.distinct()
        assertEquals(1, splits.size)
        assertNotEquals("0", splits.single())
        assertEquals(splits.single(), (result as CheckoutSaveResult.Saved).groupId)
        assertEquals(setOf("e1", "e2"), ledger.saved.map { it.categoryId }.toSet())
        // Название позиции чека остаётся в форме и не уходит в комментарий операции.
        assertTrue(ledger.saved.all { it.description == receipt.shop })
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
