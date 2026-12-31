package ru.procoins.reborn.data

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol as OkProtocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.GopinkMoneyApi
import ru.procoins.reborn.data.remote.PocketBaseHttp
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.InvestmentSyncCursor

/** PocketBase-клиент: пагинация, фильтры, 401, 429 и вход. */
class GopinkMoneyApiTest {

    private val jsonMediaType = "application/json".toMediaType()

    private inner class FakeServer {
        var responder: (Request) -> ResponseData = { ResponseData(200, "{}") }
        val requests = mutableListOf<Request>()
        val delays = mutableListOf<Long>()
        private val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val request = chain.request()
                    synchronized(requests) { requests += request }
                    val data = responder(request)
                    val builder = Response.Builder()
                        .request(request)
                        .protocol(OkProtocol.HTTP_1_1)
                        .code(data.code)
                        .message("test")
                        .body(data.body.toResponseBody(jsonMediaType))
                    if (data.retryAfter != null) builder.header("Retry-After", data.retryAfter)
                    builder.build()
                }
            )
            .build()
        val api = GopinkMoneyApi(
            PocketBaseHttp(
                baseUrl = "https://gopinkmoney.test",
                client = client,
                retryDelay = { wait -> synchronized(delays) { delays += wait } },
            )
        )
    }

    private data class ResponseData(
        val code: Int,
        val body: String,
        val retryAfter: String? = null,
    )

    @Test
    fun `бумаги читаются страницами по 500, фильтр активных уходит на сервер`() = runBlocking {
        val server = FakeServer()
        server.responder = { request ->
            val page = request.url.queryParameter("page")
            val body = if (page == "1") {
                securitiesPage(count = 500, start = 0, totalPages = 2)
            } else {
                securitiesPage(count = 3, start = 500, totalPages = 2, inactiveIndex = 502)
            }
            ResponseData(200, body)
        }

        val result = server.api.fetchSecurities()

        assertEquals(502, result.size)
        assertEquals(2, server.requests.size)
        val first = server.requests.first().url
        assertEquals("500", first.queryParameter("perPage"))
        assertEquals("1", first.queryParameter("page"))
        assertEquals("STATUS=1", first.queryParameter("filter"))
        assertEquals("SECID", first.queryParameter("sort"))
        assertTrue(first.encodedQuery.orEmpty().contains("filter=STATUS%3D1"))
        assertEquals("2", server.requests[1].url.queryParameter("page"))
        assertTrue(result.all { it.status == 1 })
    }

    @Test
    fun `pull идёт по курсору updated,id и останавливается на короткой странице`() = runBlocking {
        val server = FakeServer()
        server.responder = { request ->
            val page = request.url.queryParameter("page")
            val count = if (page == "1") 500 else 2
            ResponseData(200, investmentsPage(count = count, start = if (page == "1") 0 else 500))
        }
        val cursor = InvestmentSyncCursor(
            updated = "2026-12-01 10:00:00.000Z",
            id = "rec-0",
        )

        val result = server.api.pullInvestments("token-1", "owner-1", cursor)

        assertEquals(502, result.size)
        assertEquals(2, server.requests.size)
        val request = server.requests.first()
        assertEquals("token-1", request.header("Authorization"))
        val url = request.url
        assertEquals("500", url.queryParameter("perPage"))
        assertEquals("updated,id", url.queryParameter("sort"))
        assertEquals("1", url.queryParameter("skipTotal"))
        assertEquals(
            "owner = \"owner-1\" && (updated > \"2026-12-01 10:00:00.000Z\" || " +
                "(updated = \"2026-12-01 10:00:00.000Z\" && id > \"rec-0\"))",
            url.queryParameter("filter"),
        )
        assertEquals("2", server.requests[1].url.queryParameter("page"))
    }

    @Test
    fun `401 превращается в SessionExpired`() = runBlocking {
        val server = FakeServer()
        server.responder = { ResponseData(401, "{}") }

        val error = errorOf { server.api.findInvestment("token", "owner-1", "cid-1") }

        assertEquals(AppError.SessionExpired, error)
    }

    @Test
    fun `429 повторяется с backoff и затем отдаёт данные`() = runBlocking {
        val server = FakeServer()
        var calls = 0
        server.responder = {
            calls++
            if (calls <= 2) {
                ResponseData(429, "{}")
            } else {
                ResponseData(200, ratesPage())
            }
        }

        val rates = server.api.fetchRates()

        assertEquals(mapOf("USD" to 82.0458), rates)
        assertEquals(listOf(1_000L, 2_000L), server.delays)
        assertEquals(3, server.requests.size)
    }

    @Test
    fun `429 с Retry-After уважает заголовок, а исчерпание даёт RateLimited`() = runBlocking {
        val server = FakeServer()
        var calls = 0
        server.responder = {
            calls++
            if (calls == 1) {
                ResponseData(429, "{}", retryAfter = "5")
            } else {
                ResponseData(200, ratesPage())
            }
        }
        assertEquals(mapOf("USD" to 82.0458), server.api.fetchRates())
        assertEquals(listOf(5_000L), server.delays)

        val exhausted = FakeServer()
        exhausted.responder = { ResponseData(429, "{}") }
        val error = errorOf { exhausted.api.fetchRates() }
        assertEquals(AppError.RateLimited, error)
        assertEquals(3, exhausted.requests.size)
    }

    @Test
    fun `неверный логин даёт InvalidCredentials, успешный auth разбирается`() = runBlocking {
        val server = FakeServer()
        server.responder = { ResponseData(400, """{"code":400,"message":"Failed to authenticate."}""") }
        assertEquals(
            AppError.InvalidCredentials,
            errorOf { server.api.authWithPassword("user@gopinkmoney.ru", "bad") },
        )

        server.responder = {
            ResponseData(
                200,
                """{"token":"token-1","record":{"id":"user-1","email":"user@gopinkmoney.ru"}}""",
            )
        }
        val auth = server.api.authWithPassword("user@gopinkmoney.ru", "secret")
        assertEquals("token-1", auth.token)
        assertEquals("user-1", auth.recordId)
        assertEquals("user@gopinkmoney.ru", auth.email)
        assertEquals("/api/collections/users/auth-with-password", server.requests.last().url.encodedPath)
    }


    @Test
    fun `регистрация передаёт поля и классифицирует ошибки валидации`() = runBlocking {
        val server = FakeServer()
        server.responder = { ResponseData(200, """{"id":"u1"}""") }
        server.api.register("user@example.com", "secret12", "secret12", "Антон")
        val request = server.requests.last()
        assertEquals("POST", request.method)
        assertEquals("/api/collections/users/records", request.url.encodedPath)
        val body = bodyOf(request)
        assertEquals("user@example.com", body.getString("email"))
        assertEquals("secret12", body.getString("password"))
        assertEquals("secret12", body.getString("passwordConfirm"))
        assertEquals("Антон", body.getString("name"))

        server.api.register("user@example.com", "secret12", "secret12", " ")
        assertTrue(!bodyOf(server.requests.last()).has("name"))

        suspend fun registerError(response: ResponseData): AppError {
            server.responder = { response }
            return errorOf {
                server.api.register("user@example.com", "secret12", "secret12", null)
            }
        }
        assertEquals(
            AppError.EmailTaken,
            registerError(ResponseData(400, """{"data":{"email":{"code":"validation_not_unique"}}}""")),
        )
        assertEquals(
            AppError.InvalidEmail,
            registerError(ResponseData(400, """{"data":{"email":{"code":"validation_is_email"}}}""")),
        )
        assertEquals(
            AppError.EmailRequired,
            registerError(ResponseData(400, """{"data":{"email":{"code":"validation_required"}}}""")),
        )
        assertEquals(
            AppError.PasswordTooShort,
            registerError(
                ResponseData(400, """{"data":{"password":{"code":"validation_min_text_constraint"}}}""")
            ),
        )
        assertEquals(
            AppError.PasswordsMismatch,
            registerError(
                ResponseData(
                    400,
                    """{"data":{"passwordConfirm":{"code":"validation_values_mismatch"}}}""",
                )
            ),
        )
        assertEquals(AppError.Server("HTTP 400"), registerError(ResponseData(400, """{"data":{}}""")))
        assertEquals(AppError.SessionExpired, registerError(ResponseData(401, "{}")))

        val limited = FakeServer()
        limited.responder = { ResponseData(429, "{}") }
        assertEquals(
            AppError.RateLimited,
            errorOf { limited.api.register("a@b.c", "12345678", "12345678", null) },
        )
        val broken = FakeServer()
        broken.responder = { ResponseData(500, "{}") }
        assertEquals(
            AppError.Server("HTTP 500"),
            errorOf { broken.api.register("a@b.c", "12345678", "12345678", null) },
        )
    }

    @Test
    fun `подписка читается с токеном, пустой список даёт null, 401 — SessionExpired`() =
        runBlocking {
            val server = FakeServer()
            server.responder = { ResponseData(200, """{"items":[],"totalItems":0}""") }
            assertNull(server.api.fetchSubscription("token-1"))
            val request = server.requests.last()
            assertEquals("GET", request.method)
            assertEquals("/api/collections/users_subscriptions/records", request.url.encodedPath)
            assertEquals("1", request.url.queryParameter("perPage"))
            assertEquals("token-1", request.header("Authorization"))

            server.responder = {
                ResponseData(
                    200,
                    """{"items":[{"tier":"family","status":"past_due","paid_until":"2026-12-31 23:59:59.000Z"}],"totalItems":1}""",
                )
            }
            val subscription = server.api.fetchSubscription("token-1")!!
            assertEquals("family", subscription.tier)
            assertEquals("past_due", subscription.status)
            assertEquals("2026-12-31 23:59:59.000Z", subscription.paidUntil)

            server.responder = { ResponseData(401, "{}") }
            assertEquals(
                AppError.SessionExpired,
                errorOf { server.api.fetchSubscription("bad") },
            )
            assertEquals(
                AppError.SessionExpired,
                errorOf { server.api.authRefresh("bad") },
            )
        }

    @Test
    fun `404 при чтении подписки — NotFound, старый путь не используется`() = runBlocking {
        val server = FakeServer()
        server.responder = { ResponseData(404, "{}") }

        val error = errorOf { server.api.fetchSubscription("token-1") }

        assertEquals(AppError.NotFound, error)
        assertEquals(1, server.requests.size)
        assertEquals(
            "/api/collections/users_subscriptions/records",
            server.requests.single().url.encodedPath,
        )
    }

    @Test
    fun `иконки читаются с токеном, фильтром ACTIVE и сортировкой POSITION`() = runBlocking {
        val server = FakeServer()
        server.responder = {
            ResponseData(
                200,
                """
                {"items":[
                  {"id":"i1","CODE":"credit_card","ICON_NAME":"CreditCard","STYLE":"outlined",
                   "LABEL_RU":"Банковская карта","SCOPES":["account","expense"],"LOGO":"",
                   "POSITION":30,"ACTIVE":true},
                  {"id":"i2","CODE":"bank_sberbank","ICON_NAME":"AccountBalance","STYLE":"outlined",
                   "LABEL_RU":"СберБанк","SCOPES":["account"],"LOGO":"sberbank.png",
                   "POSITION":1010,"ACTIVE":true}
                ],"page":1,"perPage":200,"totalItems":2,"totalPages":1}
                """.trimIndent(),
            )
        }

        val icons = server.api.fetchIcons("token-1")

        assertEquals(2, icons.size)
        val first = icons.first()
        assertEquals("i1", first.id)
        assertEquals("credit_card", first.code)
        assertEquals("CreditCard", first.iconName)
        assertEquals("outlined", first.style)
        assertEquals("Банковская карта", first.labelRu)
        assertEquals(listOf("account", "expense"), first.scopes)
        assertNull(first.logo)
        val second = icons.last()
        assertEquals("sberbank.png", second.logo)
        assertEquals(1010, second.position)
        val request = server.requests.single()
        assertEquals("GET", request.method)
        assertEquals("/api/collections/tb_icon/records", request.url.encodedPath)
        assertEquals("200", request.url.queryParameter("perPage"))
        assertEquals("1", request.url.queryParameter("page"))
        assertEquals("ACTIVE=true", request.url.queryParameter("filter"))
        assertEquals("POSITION", request.url.queryParameter("sort"))
        assertEquals("token-1", request.header("Authorization"))
    }

    @Test
    fun `счета читаются из tb_account с токеном и разбираются`() = runBlocking {
        val server = FakeServer()
        server.responder = {
            ResponseData(
                200,
                """
                {"items":[
                  {"id":"a1","NAME":"Карта","KIND":"card","CURRENCY":"RUB",
                   "OPENING_BALANCE_MINOR":4500000,"POSITION":10,"ARCHIVED":false,
                   "INCLUDE_IN_BALANCE":true,"SHOW_IN_REPORT":true,"ICON":"i1",
                   "version":3,"owner":"u1","deleted_at":""}
                ],"page":1,"perPage":500,"totalItems":1,"totalPages":1}
                """.trimIndent(),
            )
        }

        val accounts = server.api.fetchAccounts("token-1")

        assertEquals(1, accounts.size)
        val account = accounts.single()
        assertEquals("a1", account.id)
        assertEquals("Карта", account.name)
        assertEquals("card", account.kind)
        assertEquals(4_500_000L, account.openingBalanceMinor)
        assertEquals(3, account.version)
        assertEquals("u1", account.owner)
        assertEquals("i1", account.iconId)
        val request = server.requests.single()
        assertEquals("/api/collections/tb_account/records", request.url.encodedPath)
        assertEquals("POSITION", request.url.queryParameter("sort"))
        assertEquals("500", request.url.queryParameter("perPage"))
        assertEquals("token-1", request.header("Authorization"))
    }

    @Test
    fun `PATCH счёта шлёт version и 409 превращается в Conflict`() = runBlocking {
        val server = FakeServer()
        server.responder = { request ->
            val body = bodyOf(request)
            val response = JSONObject()
                .put("id", "a1")
                .put("NAME", "Новое")
                .put("KIND", "card")
                .put("CURRENCY", "RUB")
                .put("OPENING_BALANCE_MINOR", 1)
                .put("POSITION", 0)
                .put("ARCHIVED", false)
                .put("INCLUDE_IN_BALANCE", true)
                .put("SHOW_IN_REPORT", true)
                .put("ICON", "")
                .put("version", body.getInt("version"))
                .put("owner", "u1")
                .put("deleted_at", "")
            ResponseData(200, response.toString())
        }

        val result = server.api.patchAccount(
            token = "token-1",
            serverId = "a1",
            body = JSONObject().put("NAME", "Новое").put("version", 2),
        )

        assertEquals("Новое", result.name)
        assertEquals(2, result.version)
        val request = server.requests.single()
        assertEquals("PATCH", request.method)
        assertEquals("/api/collections/tb_account/records/a1", request.url.encodedPath)
        assertEquals("token-1", request.header("Authorization"))
        assertEquals("Новое", bodyOf(request).getString("NAME"))
        assertEquals(2, bodyOf(request).getInt("version"))

        server.responder = { ResponseData(409, """{"message":"Version_conflict"}""") }
        assertEquals(
            AppError.Conflict,
            errorOf { server.api.patchAccount("token-1", "a1", JSONObject().put("version", 2)) },
        )
    }

    @Test
    fun `POST статьи tb_category возвращает id, вид и позицию`() = runBlocking {
        val server = FakeServer()
        server.responder = { request ->
            val body = bodyOf(request)
            val response = JSONObject()
                .put("id", "c1")
                .put("NAME", body.getString("NAME"))
                .put("KIND", body.getString("KIND"))
                .put("ICON", body.getString("ICON"))
                .put("POSITION", body.getInt("POSITION"))
                .put("ARCHIVED", false)
                .put("owner", "u1")
                .put("updated", "2026-12-30 10:00:00.000Z")
            ResponseData(200, response.toString())
        }

        val result = server.api.createCategory(
            token = "token-1",
            body = JSONObject()
                .put("NAME", "Продукты")
                .put("KIND", "expense")
                .put("ICON", "i1")
                .put("POSITION", 4),
        )

        assertEquals("c1", result.id)
        assertEquals("Продукты", result.name)
        assertEquals("expense", result.kind)
        assertEquals("i1", result.iconId)
        assertEquals(4, result.position)
        assertEquals("u1", result.owner)
        assertEquals("2026-12-30 10:00:00.000Z", result.updated)
        val request = server.requests.single()
        assertEquals("POST", request.method)
        assertEquals("/api/collections/tb_category/records", request.url.encodedPath)
        assertEquals("token-1", request.header("Authorization"))
        assertEquals("Продукты", bodyOf(request).getString("NAME"))
    }

    @Test
    fun `поиск статьи по client_id отправляет фильтр и читает запись`() = runBlocking {
        val server = FakeServer()
        server.responder = {
            val record = JSONObject()
                .put("id", "c1")
                .put("NAME", "Продукты")
                .put("KIND", "expense")
                .put("ICON", "i1")
                .put("POSITION", 4)
                .put("ARCHIVED", false)
                .put("owner", "u1")
                .put("client_id", "local-1")
                .put("updated", "2026-12-30 10:00:00.000Z")
            ResponseData(200, JSONObject().put("items", JSONArray().put(record)).toString())
        }

        val result = server.api.findCategory("token-1", "u1", "local-1")

        assertNotNull(result)
        assertEquals("c1", result!!.id)
        assertEquals("Продукты", result.name)
        assertEquals("local-1", result.clientId)
        val request = server.requests.single()
        assertEquals("GET", request.method)
        assertEquals("/api/collections/tb_category/records", request.url.encodedPath)
        assertEquals("token-1", request.header("Authorization"))
        assertEquals("1", request.url.queryParameter("perPage"))
        assertEquals("owner = \"u1\" && client_id = \"local-1\"", request.url.queryParameter("filter"))
    }

    @Test
    fun `файловый токен и логотип tb_icon скачиваются по защищённому пути`() = runBlocking {
        val server = FakeServer()
        server.responder = { request ->
            if (request.url.encodedPath == "/api/files/token") {
                ResponseData(200, """{"token":"file-token-1"}""")
            } else {
                ResponseData(200, "PNG-BYTES")
            }
        }

        val fileToken = server.api.fetchFileToken("token-1")
        assertEquals("file-token-1", fileToken)
        val first = server.requests.single()
        assertEquals("POST", first.method)
        assertEquals("/api/files/token", first.url.encodedPath)
        assertEquals("token-1", first.header("Authorization"))

        val bytes = server.api.downloadIconLogo(fileToken, "icon-1", "sberbank.png")
        assertEquals("PNG-BYTES", String(bytes))
        val fileRequest = server.requests.last()
        assertEquals("GET", fileRequest.method)
        assertEquals("/api/files/tb_icon/icon-1/sberbank.png", fileRequest.url.encodedPath)
        assertEquals("file-token-1", fileRequest.url.queryParameter("token"))
    }

    private fun bodyOf(request: Request): JSONObject {
        val buffer = Buffer()
        request.body?.writeTo(buffer)
        return JSONObject(buffer.readUtf8())
    }

    private suspend fun errorOf(block: suspend () -> Unit): AppError {
        val result = apiCall(block)
        assertTrue(result is ApiResult.Failure)
        return (result as ApiResult.Failure).error
    }

    private fun securitiesPage(
        count: Int,
        start: Int,
        totalPages: Int,
        inactiveIndex: Int = -1,
    ): String {
        val items = JSONArray()
        for (i in 0 until count) {
            val index = start + i
            items.put(
                JSONObject()
                    .put("SECID", "S" + index.toString().padStart(4, '0'))
                    .put("TYPE", "stock")
                    .put("STATUS", if (index == inactiveIndex) 0 else 1)
            )
        }
        return JSONObject()
            .put("items", items)
            .put("page", if (start == 0) 1 else 2)
            .put("totalPages", totalPages)
            .toString()
    }

    private fun investmentsPage(count: Int, start: Int): String {
        val items = JSONArray()
        for (i in 0 until count) {
            val index = start + i
            items.put(
                JSONObject()
                    .put("id", "srv-" + index.toString().padStart(4, '0'))
                    .put("owner", "owner-1")
                    .put("client_id", "cid-" + index.toString().padStart(4, '0'))
                    .put("TYPE", "buy")
                    .put("SECURITY", "SBER")
                    .put("ACCOUNT", "Брокерский")
                    .put("QTY", 1)
                    .put("PRICE", 1)
                    .put("VALUE", 1)
                    .put("DATA", "2026-12-01")
                    .put("TIME", "10:00")
                    .put("STATUS", 1)
                    .put("updated", "2026-12-01 10:00:00.000Z")
            )
        }
        return JSONObject().put("items", items).toString()
    }

    private fun ratesPage(): String = JSONObject()
        .put(
            "items",
            JSONArray().put(JSONObject().put("NAME", "USD").put("VALUE", 82.0458)),
        )
        .put("totalPages", 1)
        .toString()
}
