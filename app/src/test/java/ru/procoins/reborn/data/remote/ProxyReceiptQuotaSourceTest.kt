package ru.procoins.reborn.data.remote

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.Session

/** Отдельный API квоты на фейковом OkHttp: запрос, разбор ответа и ошибки без сети. */
class ProxyReceiptQuotaSourceTest {

    private val now = Instant.parse("2026-11-13T12:00:00Z").toEpochMilli()
    private val resetAt = Instant.parse("2026-12-29T21:00:00Z")

    @Test
    fun `200 запрашивает GET квоты с токеном сессии`() = runBlocking {
        val http = FakeHttp()
        http.responder = {
            ResponseData(
                200,
                """{"quota":{"limit":15,"used":3,"resets_at":"2026-12-30T00:00:00+03:00"}}""",
            )
        }
        val source = source(http)

        val quota = when (val result = source.fetch()) {
            is ApiResult.Ok -> result.value
            is ApiResult.Failure -> error("ожидался успех, пришло ${result.error}")
        }

        assertEquals(15, quota.limit)
        assertEquals(3, quota.used)
        assertEquals(12, quota.remaining)
        assertEquals(resetAt, quota.resetsAt)
        assertEquals(Instant.ofEpochMilli(now), quota.checkedAt)
        val request = http.request!!
        assertEquals("https://gopinkmoney.ru/v2/receipts/quota", request.url.toString())
        assertEquals("test-token", request.header("Authorization"))
        assertEquals("GET", request.method)
        assertEquals(1, http.calls)
    }

    @Test
    fun `401 и 403 возвращают SessionExpired`() = runBlocking {
        for (code in listOf(401, 403)) {
            val http = FakeHttp()
            http.responder = { ResponseData(code, """{"error":"unauthorized"}""") }
            assertEquals(AppError.SessionExpired, failureOf(source(http)))
            assertEquals(1, http.calls)
        }
    }

    @Test
    fun `503 — Server, 429 — RateLimited, 5xx — Server`() = runBlocking {
        val http = FakeHttp()
        http.responder = { ResponseData(503, """{"error":"provider_not_configured"}""") }
        assertEquals(AppError.Server("HTTP 503"), failureOf(source(http)))

        http.responder = { ResponseData(429, "{}") }
        assertEquals(AppError.RateLimited, failureOf(source(http)))

        http.responder = { ResponseData(500, "{}") }
        assertEquals(AppError.Server("HTTP 500"), failureOf(source(http)))
    }

    @Test
    fun `битый 200 — MalformedResponse`() = runBlocking {
        val http = FakeHttp()
        for (body in listOf(
            "not-json",
            "{}",
            """{"quota":{"limit":15}}""",
            """{"quota":{"used":3,"resets_at":"2026-12-29T21:00:00Z"}}""",
        )) {
            http.responder = { ResponseData(200, body) }
            assertTrue(failureOf(source(http)) is AppError.MalformedResponse)
        }
    }

    @Test
    fun `нет сессии — SessionExpired без сетевого запроса`() = runBlocking {
        val http = FakeHttp()
        val source = ProxyReceiptQuotaSource(
            sessions = FakeSessionRepository(initial = null),
            baseUrl = "https://gopinkmoney.ru",
            client = http.client,
            clock = { now },
        )

        assertEquals(AppError.SessionExpired, failureOf(source))
        assertEquals(0, http.calls)
    }

    @Test
    fun `обрыв сети возвращает Network`() = runBlocking {
        val http = FakeHttp()
        http.responder = { throw IOException("offline") }

        assertEquals(AppError.Network, failureOf(source(http)))
    }

    @Test
    fun `без resets_at берётся ближайшая полночь по Москве`() {
        val quota = parseProxyQuotaResponse(
            """{"quota":{"limit":15,"used":3}}""",
            now,
        )

        assertNotNull(quota)
        assertEquals(Instant.parse("2026-11-13T21:00:00Z"), quota!!.resetsAt)
    }

    private suspend fun failureOf(source: ProxyReceiptQuotaSource): AppError {
        return when (val result = source.fetch()) {
            is ApiResult.Failure -> result.error
            is ApiResult.Ok -> error("ожидалась ошибка, пришла квота")
        }
    }

    private fun source(http: FakeHttp) = ProxyReceiptQuotaSource(
        sessions = FakeSessionRepository(
            Session(
                userId = "u1",
                email = "user@example.com",
                token = "test-token",
                expiresAt = Long.MAX_VALUE,
            )
        ),
        baseUrl = "https://gopinkmoney.ru",
        client = http.client,
        clock = { now },
    )

    private data class ResponseData(val code: Int, val body: String)

    private class FakeHttp {
        var responder: (Request) -> ResponseData = { ResponseData(200, "{}") }
        var request: Request? = null
        var calls: Int = 0
            private set

        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                request = req
                calls++
                val data = responder(req)
                Response.Builder()
                    .request(req)
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(data.code)
                    .message("test")
                    .body(data.body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
    }
}
