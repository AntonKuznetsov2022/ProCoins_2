package ru.procoins.reborn.data.remote

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.ReceiptQuotaDay
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository
import java.time.Instant

/**
 * 16-й чек за сутки не должен уходить в сеть: проверка стоит в клиенте провайдера,
 * поэтому блокировка работает независимо от того, какой экран её вызвал.
 */
class ProverkaChekaQuotaGateTest {

    private val resetAt = Instant.parse("2026-10-26T21:00:00Z")

    @Test
    fun `исчерпанный лимит не доходит до сети`() = runBlocking {
        val quota = FakeQuota(quota(used = 15, demo = false))
        val source = ProverkaChekaReceiptSource(
            token = "test",
            quota = quota,
            // Порт закрыт: если гейт пропустит запрос, тест упадёт с сетевой ошибкой.
            url = "http://127.0.0.1:1/api/v1/check/get",
        )

        val result = source.fetch(qr())

        val failure = result as ApiResult.Failure
        val error = failure.error as AppError.ReceiptQuotaExceeded
        assertEquals(15, error.limit)
        assertEquals(resetAt.toEpochMilli(), error.resetsAt)
        assertNull(quota.recorded)
    }

    private fun quota(used: Int, demo: Boolean) = ReceiptQuota(
        limit = 15,
        used = used,
        resetsAt = ReceiptQuotaDay.resetsAt(Instant.parse("2026-10-26T09:00:00Z")),
        checkedAt = null,
        demo = demo,
    )

    private class FakeQuota(private val state: ReceiptQuota) : ReceiptQuotaRepository {
        var recorded: Long? = null

        override fun observe(): Flow<ReceiptQuota> = flowOf(state)
        override suspend fun current(): ReceiptQuota = state
        override suspend fun recordFetch(serverTimeMillis: Long?) {
            recorded = serverTimeMillis
        }
    }

    private fun qr() = ReceiptQr(
        date = "2026-10-25",
        time = "14:00",
        total = 349.93,
        fiscalNumber = "9282440300682838",
        fiscalDocument = "46534",
        fiscalSign = "1273019065",
        operationType = "1",
        raw = "t=20200924T1837&s=349.93&fn=9282440300682838&i=46534&fp=1273019065&n=1",
    )
}
