package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.repository.ReceiptSource

class FetchReceiptUseCaseTest {

    private val qr = requireNotNull(
        ReceiptQr.parse("t=20261025T1400&s=200.00&fn=9960440301234567&i=12345&fp=3527837872&n=1")
    )
    private val receipt = Receipt(shop = "Магнит", total = 200.0, items = emptyList())

    @Test
    fun `успешная загрузка возвращает чек`() = runBlocking {
        val source = RecordingSource(ApiResult.Ok(receipt))

        val result = FetchReceiptUseCase(source)(qr)

        assertEquals(ApiResult.Ok(receipt), result)
        assertEquals(qr, source.seen)
    }

    @Test
    fun `ошибка источника возвращается без изменений`() = runBlocking {
        val failure = ApiResult.Failure(AppError.Network)
        val source = RecordingSource(failure)

        val result = FetchReceiptUseCase(source)(qr)

        assertEquals(failure, result)
        assertEquals(qr, source.seen)
    }

    private class RecordingSource(
        private val result: ApiResult<Receipt>,
    ) : ReceiptSource {
        var seen: ReceiptQr? = null
            private set

        override suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt> {
            seen = qr
            return result
        }
    }
}
