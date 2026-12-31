package ru.procoins.reborn.data

import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.remote.QuoteDto
import ru.procoins.reborn.data.remote.SecurityDto
import ru.procoins.reborn.data.repository.MarketRepositoryImpl
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError

/** Публичный рынок: активные бумаги, связка по SECID и сохранность кэша при ошибке. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MarketRepositoryTest {

    @Test
    fun `в списке только активные бумаги и котировка склеена по SECID`() = runBlocking {
        val db = roomDatabase()
        try {
            val remote = FakeGopinkRemote().apply {
                rates = mapOf("USD" to 82.0458)
                securities = listOf(
                    securityDto("SBER", "stock", 1),
                    securityDto("DEAD", "stock", 0),
                    securityDto("GAZP", "stock", 1),
                )
                quotes = listOf(quoteDto("SBER", 277.98), quoteDto("DEAD", 1.0))
            }
            val session = FakeSessionRepository()
            val repository = MarketRepositoryImpl(db, remote, session)

            val result = repository.refresh()
            assertTrue(result is ApiResult.Ok)

            val list = repository.observeSecurities().first()
            assertEquals(listOf("GAZP", "SBER"), list.map { it.security.secid })
            val sber = list.first { it.security.secid == "SBER" }
            assertEquals(277.98, sber.quote?.value ?: 0.0, 0.0001)
            assertNull(list.first { it.security.secid == "GAZP" }.quote)
            assertNull(list.firstOrNull { it.security.secid == "DEAD" })
            assertEquals(mapOf("USD" to 82.0458), session.savedRates)
            assertEquals(listOf("rates", "securities", "quotes"), remote.calls)
        } finally {
            db.close()
        }
    }

    @Test
    fun `ошибка сети не стирает уже сохранённый кэш`() = runBlocking {
        val db = roomDatabase()
        try {
            val remote = FakeGopinkRemote().apply {
                rates = mapOf("USD" to 82.0)
                securities = listOf(securityDto("SBER", "stock", 1))
                quotes = listOf(quoteDto("SBER", 277.98))
            }
            val session = FakeSessionRepository()
            val repository = MarketRepositoryImpl(db, remote, session)
            assertTrue(repository.refresh() is ApiResult.Ok)

            remote.fetchQuotesError = IOException("offline")
            val result = repository.refresh()

            assertTrue(result is ApiResult.Failure)
            assertEquals(AppError.Network, (result as ApiResult.Failure).error)
            val list = repository.observeSecurities().first()
            assertEquals(1, list.size)
            assertEquals(277.98, list.single().quote?.value ?: 0.0, 0.0001)
        } finally {
            db.close()
        }
    }

    private fun securityDto(secid: String, type: String, status: Int): SecurityDto = SecurityDto(
        secid = secid,
        shortName = "Бумага $secid",
        secName = "Бумага $secid",
        type = type,
        board = "TQBR",
        instrId = "",
        faceUnit = "",
        bondType = "",
        status = status,
        updated = "2026-12-25 11:13:46.110Z",
    )

    private fun quoteDto(secid: String, value: Double): QuoteDto = QuoteDto(
        secid = secid,
        type = "stock",
        value = value,
        change = 3.2,
        changePct = 1.1646,
        last = value,
        marketPrice = value,
        accruedInt = 0.0,
        currentValue = 0.0,
        lastChangePrc = 0.0,
        lastChange = 0.0,
        updatedAt = "2026-12-25 11:36:50.691Z",
    )
}
