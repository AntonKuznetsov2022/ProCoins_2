package ru.procoins.reborn.data.receipt

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.ReceiptQr

/** Демо-позиции: работают без сети, но складываются ровно в итог чека из QR. */
class DemoReceiptSourceTest {

    private val source = DemoReceiptSource()

    private fun qr(total: Double?) = ReceiptQr(
        date = "2026-10-25",
        time = "14:00",
        total = total,
        fiscalNumber = "9960440301234567",
        fiscalDocument = "12345",
        fiscalSign = "3527837872",
        operationType = "1",
        raw = "",
    )

    @Test
    fun `позиции складываются в итог чека`() = runBlocking {
        val result = source.fetch(qr(1357.42)) as ApiResult.Ok

        assertEquals(1357.42, result.value.total, DELTA)
        assertEquals(1357.42, result.value.items.sumOf { it.sum }, DELTA)
        assertEquals(4, result.value.items.size)
        assertTrue(result.value.demo)
    }

    @Test
    fun `копейки не теряются при разбивке`() = runBlocking {
        val result = source.fetch(qr(0.99)) as ApiResult.Ok

        assertEquals(0.99, result.value.items.sumOf { it.sum }, DELTA)
    }

    @Test
    fun `крошечный итог даёт одну позицию`() = runBlocking {
        val result = source.fetch(qr(0.02)) as ApiResult.Ok

        assertEquals(1, result.value.items.size)
        assertEquals(0.02, result.value.items.single().sum, DELTA)
    }

    @Test
    fun `чек без итога в QR получает демо-сумму`() = runBlocking {
        val result = source.fetch(qr(null)) as ApiResult.Ok

        assertTrue(result.value.total > 0.0)
        assertEquals(result.value.total, result.value.items.sumOf { it.sum }, DELTA)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
