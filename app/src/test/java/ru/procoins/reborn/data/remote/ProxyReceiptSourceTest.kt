package ru.procoins.reborn.data.remote

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository

/** Проверка чека через наш сервер на фейковом OkHttp-interceptor: запросы, ответы и ошибки без сети. */
class ProxyReceiptSourceTest {

    private val resetAt = Instant.parse("2026-11-13T21:00:00Z")

    private val qr = ReceiptQr(
        date = "2026-11-13",
        time = "14:00",
        total = 1234.56,
        fiscalNumber = "9282440300682838",
        fiscalDocument = "46534",
        fiscalSign = "1273019065",
        operationType = "1",
        raw = "t=20261113T1400&s=1234.56&fn=9282440300682838&i=46534&fp=1273019065&n=1",
    )

    @Test
    fun `200 отправляет QR с токеном сессии и возвращает чек`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ ->
            ResponseData(
                200,
                """
                {
                  "shop": "Пятёрочка",
                  "total": 1234.56,
                  "items": [
                    {"name":"Молоко 3,2%","price":89.90,"quantity":1.0,"sum":89.90},
                    {"name":"Сыр","price":450.00,"quantity":0.5,"sum":225.00}
                  ],
                  "quota": {"limit":15,"used":3,"resets_at":"2026-11-13T21:00:00Z"}
                }
                """.trimIndent(),
            )
        }
        val quota = FakeQuotaRepository(initialQuota())
        val source = source(http, quota)

        val result = source.fetch(qr)

        val receipt = when (result) {
            is ApiResult.Ok -> result.value
            is ApiResult.Failure -> error("ожидался успех, пришло ${result.error}")
        }
        assertEquals("Пятёрочка", receipt.shop)
        assertEquals(1234.56, receipt.total, DELTA)
        assertEquals(2, receipt.items.size)
        assertEquals("Молоко 3,2%", receipt.items[0].name)
        assertEquals(89.90, receipt.items[0].sum, DELTA)
        assertEquals(0.5, receipt.items[1].quantity, DELTA)
        assertEquals(225.00, receipt.items[1].sum, DELTA)

        val request = http.request!!
        assertEquals("https://gopinkmoney.ru/v2/receipts/check", request.url.toString())
        assertEquals("test-token", request.header("Authorization"))
        assertEquals("POST", request.method)
        val body = JSONObject(http.requestBody!!)
        assertEquals(qr.raw, body.getString("qr_raw"))
        // Квота из ответа проверки больше не сохраняется: её отдаёт отдельный запрос.
        assertNull(quota.saved)
    }

    @Test
    fun `200 без quota в ответе проверки принимается`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ ->
            ResponseData(
                200,
                """{"shop":"Пятёрочка","total":100.0,"items":[{"name":"Хлеб","price":100.0,"quantity":1.0,"sum":100.0}]}""",
            )
        }
        val quota = FakeQuotaRepository(initialQuota())
        val source = source(http, quota)

        val result = source.fetch(qr)

        assertTrue(result is ApiResult.Ok)
        assertNull(quota.saved)
    }

    @Test
    fun `исчерпанная локальная подсказка не блокирует запрос`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ ->
            ResponseData(
                200,
                """{"shop":"Пятёрочка","total":100.0,"items":[{"name":"Хлеб","price":100.0,"quantity":1.0,"sum":100.0}],"quota":{"limit":15,"used":4,"resets_at":"2026-11-13T21:00:00Z"}}""",
            )
        }
        val quota = FakeQuotaRepository(initialQuota().copy(used = 15))
        val source = source(http, quota)

        val result = source.fetch(qr)

        assertTrue(result is ApiResult.Ok)
        assertEquals(1, http.calls)
        assertNull(quota.saved)
    }

    @Test
    fun `404 возвращает NotFound`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ -> ResponseData(404, """{"error":"not_found"}""") }
        val source = source(http)

        assertEquals(AppError.NotFound, failureOf(source))
        assertEquals(1, http.calls)
    }

    @Test
    fun `401 и 403 возвращают SessionExpired`() = runBlocking {
        for (code in listOf(401, 403)) {
            val http = FakeHttp()
            http.responder = { _, _ -> ResponseData(code, """{"error":"unauthorized"}""") }
            val source = source(http)

            assertEquals(AppError.SessionExpired, failureOf(source))
            assertEquals(1, http.calls)
        }
    }

    @Test
    fun `429 возвращает исчерпанную квоту и не меняет кэш`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ ->
            ResponseData(
                429,
                """{"error":"quota_exceeded","scope":"user","resets_at":"2026-11-13T21:00:00Z"}""",
            )
        }
        val quota = FakeQuotaRepository(initialQuota())
        val source = source(http, quota)

        val error = failureOf(source) as AppError.ReceiptQuotaExceeded

        assertEquals(15, error.limit)
        assertEquals(resetAt.toEpochMilli(), error.resetsAt)
        assertEquals(1, http.calls)
        assertNull(quota.saved)
    }

    @Test
    fun `429 берёт лимит из тела, если сервер его прислал`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ ->
            ResponseData(
                429,
                """{"error":"quota_exceeded","scope":"user","resets_at":"2026-11-13T21:00:00Z","quota":{"limit":10,"used":10,"resets_at":"2026-11-13T21:00:00Z"}}""",
            )
        }
        val quota = FakeQuotaRepository(initialQuota())
        val source = source(http, quota)

        val error = failureOf(source) as AppError.ReceiptQuotaExceeded

        assertEquals(10, error.limit)
        assertEquals(resetAt.toEpochMilli(), error.resetsAt)
        assertNull(quota.saved)
    }

    @Test
    fun `5xx возвращает Server, битый ответ — MalformedResponse`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ -> ResponseData(500, "{}") }
        assertEquals(AppError.Server("HTTP 500"), failureOf(source(http)))

        http.responder = { _, _ -> ResponseData(200, "not-json") }
        val quota = FakeQuotaRepository(initialQuota())
        assertTrue(failureOf(source(http, quota)) is AppError.MalformedResponse)
        assertNull(quota.saved)

        http.responder = { _, _ -> ResponseData(200, """{"shop":"x","items":[]}""") }
        assertTrue(failureOf(source(http, quota)) is AppError.MalformedResponse)
        assertNull(quota.saved)
    }

    @Test
    fun `нет сессии — SessionExpired без сетевого запроса`() = runBlocking {
        val http = FakeHttp()
        val source = ProxyReceiptSource(
            sessions = FakeSessionRepository(initial = null),
            quota = FakeQuotaRepository(initialQuota()),
            baseUrl = "https://gopinkmoney.ru",
            client = http.client,
        )

        assertEquals(AppError.SessionExpired, failureOf(source))
        assertEquals(0, http.calls)
    }

    @Test
    fun `обрыв сети возвращает Network`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ -> throw IOException("offline") }

        assertEquals(AppError.Network, failureOf(source(http)))
    }

    @Test
    fun `разбор пропускает строку без названия и добирает отсутствующие суммы`() {
        val parsed = parseProxyReceipt(
            """
            {
              "shop": " Магнит ",
              "items": [
                {"name":"","price":1.0,"quantity":1.0,"sum":1.0},
                {"name":"Хлеб","price":50.0,"quantity":2.0}
              ],
              "quota": {"limit":2,"used":1,"resets_at":"2026-11-13T21:00:00Z"}
            }
            """.trimIndent(),
        )

        assertNotNull(parsed)
        val parsedReceipt = parsed ?: error("ожидался разобранный чек")
        assertEquals("Магнит", parsedReceipt.shop)
        assertEquals(100.0, parsedReceipt.total, DELTA)
        assertEquals(1, parsedReceipt.items.size)
        assertEquals(100.0, parsedReceipt.items.single().sum, DELTA)
        assertNull(parseProxyReceipt("""{"items":[]}"""))
        val withoutTotals = parseProxyReceipt(
            """{"items":[{"name":"Хлеб","price":10.0,"sum":10.0}]}"""
        )
        assertNotNull(withoutTotals)
        assertEquals("", withoutTotals!!.shop)
        assertEquals(10.0, withoutTotals.total, DELTA)
    }

    private suspend fun failureOf(source: ProxyReceiptSource): AppError {
        return when (val result = source.fetch(qr)) {
            is ApiResult.Failure -> result.error
            is ApiResult.Ok -> error("ожидалась ошибка, пришёл чек")
        }
    }

    private fun source(
        http: FakeHttp,
        quota: FakeQuotaRepository = FakeQuotaRepository(initialQuota()),
    ) = ProxyReceiptSource(
        sessions = FakeSessionRepository(
            Session(
                userId = "u1",
                email = "user@example.com",
                token = "test-token",
                expiresAt = Long.MAX_VALUE,
            )
        ),
        quota = quota,
        baseUrl = "https://gopinkmoney.ru",
        client = http.client,
    )

    private fun initialQuota() = ReceiptQuota(
        limit = 15,
        used = 1,
        resetsAt = resetAt,
        checkedAt = null,
    )

    private class FakeQuotaRepository(initial: ReceiptQuota) : ReceiptQuotaRepository {
        private val state = MutableStateFlow(initial)
        var saved: ReceiptQuota? = null

        override fun observe(): Flow<ReceiptQuota> = state
        override suspend fun current(): ReceiptQuota = state.value
        override suspend fun save(quota: ReceiptQuota) {
            saved = quota
            state.value = quota
        }
    }

    private data class ResponseData(val code: Int, val body: String)

    private class FakeHttp {
        var responder: (Request, String?) -> ResponseData = { _, _ -> ResponseData(200, "{}") }
        var request: Request? = null
        var requestBody: String? = null
        var calls: Int = 0
            private set

        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val body = req.body?.let { body ->
                    val buffer = Buffer()
                    body.writeTo(buffer)
                    buffer.readUtf8()
                }
                request = req
                requestBody = body
                calls++
                val data = responder(req, body)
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

    private companion object {
        const val DELTA = 0.0001
    }
}
