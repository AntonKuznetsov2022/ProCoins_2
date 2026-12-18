package ru.procoins.reborn.data

import java.io.IOException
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
import ru.procoins.reborn.data.remote.ProCoinsApi
import ru.procoins.reborn.data.remote.ProCoinsRemote
import ru.procoins.reborn.data.remote.Protocol
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Session

/** HTTP-клиент procoins.ru на фейковом OkHttp-interceptor: запросы, ответы и ошибки без сети. */
class ProCoinsApiTest {

    @Test
    fun `login кодирует пароль и разбирает сессию`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ ->
            ResponseData(200, """{"user":{"ID":"42"},"ssid":"sid","sspc":"spc"}""")
        }

        val (session, payload) = http.api.login(" user@example.com ", "secret")

        assertEquals(Session(uid = "42", ssid = "sid", sspc = "spc", email = "user@example.com"), session)
        assertEquals("42", payload.getJSONObject("user").getString("ID"))
        val request = http.request!!
        assertEquals(Protocol.API_URL, request.url.toString())
        assertEquals("POST", request.method)
        assertTrue(request.body!!.contentType().toString().startsWith("application/json"))
        assertNull(request.header("KEY"))
        val body = JSONObject(http.requestBody!!)
        assertEquals(Protocol.TAG_LOGIN, body.getString("tag"))
        assertEquals("user@example.com", body.getString("email"))
        assertEquals("c2VjcmV0", body.getString("password"))
        assertEquals(Protocol.VERS, body.getString("VERS"))
        Protocol.LOGIN_DATE_FIELDS.forEach { field ->
            assertEquals(Protocol.FULL_DATE, body.getString(field))
        }
    }

    @Test
    fun `login классифицирует ошибки сервера и битый ответ`() = runBlocking {
        val http = FakeHttp()
        suspend fun loginError(response: ResponseData): AppError {
            http.responder = { _, _ -> response }
            return failureOf { http.api.login("a@b.c", "p") }
        }

        assertEquals(
            AppError.SessionExpired,
            loginError(ResponseData(200, """{"error":true,"error_msg":"session expired"}""")),
        )
        assertEquals(
            AppError.SessionExpired,
            loginError(ResponseData(200, """{"error":true,"error_msg":"Сессия истекла"}""")),
        )
        assertEquals(
            AppError.SessionExpired,
            loginError(ResponseData(200, """{"error":true,"error_msg":"avtoriz failed"}""")),
        )
        assertEquals(
            AppError.Server("boom"),
            loginError(ResponseData(200, """{"error":true,"error_msg":"boom"}""")),
        )
        assertEquals(
            AppError.Server("login"),
            loginError(ResponseData(200, """{"error":true,"error_msg":""}""")),
        )
        assertEquals(
            AppError.MalformedResponse("Нет профиля пользователя"),
            loginError(ResponseData(200, """{"ssid":"sid"}""")),
        )
        assertEquals(
            AppError.MalformedResponse("Нет сессии в ответе"),
            loginError(ResponseData(200, """{"user":{"ID":"42"},"ssid":""}""")),
        )
        assertEquals(AppError.Server("HTTP 500"), loginError(ResponseData(500, "{}")))
        assertTrue(loginError(ResponseData(200, "not-json")) is AppError.MalformedResponse)

        http.responder = { _, _ -> throw IOException("offline") }
        assertEquals(AppError.Network, failureOf { http.api.login("a@b.c", "p") })
    }

    @Test
    fun `sync передаёт сессию, даты и настройки`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ -> ResponseData(200, """{"error":false,"transaction":[]}""") }
        val session = Session("42", "ssid", "spc", "a@b.c")

        val payload = http.api.sync(
            session = session,
            since = mapOf("transaction_data_up" to "2026-10-01"),
        )

        assertEquals(0, payload.getJSONArray("transaction").length())
        val body = JSONObject(http.requestBody!!)
        assertEquals(Protocol.TAG_SYNC, body.getString("tag"))
        assertEquals("42", body.getString("UID"))
        assertEquals("ssid", body.getString("session_id"))
        assertEquals("spc", body.getString("session_pc"))
        assertEquals(Protocol.VERS, body.getString("VERS"))
        assertEquals(0, body.getInt("BTN_SYNC"))
        assertEquals("2026-10-01", body.getString("transaction_data_up"))
        assertEquals(Protocol.FULL_DATE_SHORT, body.getString("category_data_up"))
        assertEquals("RUB", body.getJSONObject("settings").getString("currency"))

        http.responder = { _, _ -> ResponseData(200, """{"error":true,"error_msg":"sync failed"}""") }
        assertEquals(AppError.Server("sync failed"), failureOf { http.api.sync(session, emptyMap()) })
    }

    @Test
    fun `push подписывает запрос KEY и HMAC и разбирает обновления`() = runBlocking {
        val http = FakeHttp()
        val api = http.api
        val session = Session("42", "ssid", "spc", "a@b.c")

        assertTrue(api.push("transaction.insert", "transactions", "transaction", session, emptyList()).isEmpty())
        assertEquals(0, http.calls)

        http.responder = { _, _ ->
            ResponseData(
                200,
                """{"transaction":[""" +
                    """{"ID":"t1","DATA_UP":"2026-10-10 10:00:00"},""" +
                    """{"ID":"t2","DATA_UP":"2026-10-10 10:00:00"},""" +
                    """{"ID":"","DATA_UP":"x"},{"ID":"t3","DATA_UP":""}]}""",
            )
        }
        val items = listOf(JSONObject().put("ID", "t1"), JSONObject().put("ID", "t2"))

        val updates = api.push("transaction.insert", "transactions", "transaction", session, items)

        assertEquals(
            mapOf("t1" to "2026-10-10 10:00:00", "t2" to "2026-10-10 10:00:00"),
            updates,
        )
        val request = http.request!!
        val body = JSONObject(http.requestBody!!)
        assertEquals("transaction.insert", body.getString("tag"))
        assertEquals("42", body.getString("UID"))
        assertEquals("ssid", body.getString("session_id"))
        assertEquals("spc", body.getString("session_pc"))
        assertEquals(0, body.getInt("BTN_SYNC"))
        assertEquals(Protocol.VERS, body.getString("VERS"))
        assertEquals(2, body.getJSONArray("transactions").length())
        val key = request.header("KEY")
        assertNotNull(key)
        assertEquals(32, key!!.length)
        assertTrue(key.all { it in "0123456789abcdef" })
        assertEquals(
            Protocol.hmacSha256(http.requestBody!!.toByteArray().size.toString(), key),
            request.header("HMAC"),
        )

        http.responder = { _, _ -> ResponseData(200, """{"transaction":[]}""") }
        assertTrue(api.push("transaction.insert", "transactions", "transaction", session, items).isEmpty())
        http.responder = { _, _ -> ResponseData(200, """{}""") }
        assertTrue(api.push("transaction.insert", "transactions", "other", session, items).isEmpty())

        http.responder = { _, _ -> ResponseData(200, """{"error":true,"error_msg":""}""") }
        assertEquals(
            AppError.Server("transaction.insert"),
            failureOf { api.push("transaction.insert", "transactions", "transaction", session, items) },
        )
        http.responder = { _, _ -> ResponseData(500, "{}") }
        assertEquals(
            AppError.Server("HTTP 500"),
            failureOf { api.push("transaction.insert", "transactions", "transaction", session, items) },
        )
    }

    @Test
    fun `rates читает курсы, отбрасывает мусор и сообщает об ошибках`() = runBlocking {
        val http = FakeHttp()
        http.responder = { _, _ ->
            ResponseData(
                200,
                """{"usd":90.5,"eur":"bad","RUB":1.0,"zero":0,"neg":-2}""",
            )
        }

        val rates = http.api.rates()

        assertEquals(mapOf("USD" to 90.5, "RUB" to 1.0), rates)
        val request = http.request!!
        assertEquals(Protocol.RATES_URL, request.url.toString())
        assertEquals("GET", request.method)
        assertNull(request.body)
        assertEquals("okhttp/3.12.0", request.header("User-Agent"))

        http.responder = { _, _ -> ResponseData(503, "{}") }
        assertEquals(AppError.Server("HTTP 503"), failureOf { http.api.rates() })
        http.responder = { _, _ -> throw IOException("offline") }
        assertEquals(AppError.Network, failureOf { http.api.rates() })
    }

    private suspend fun failureOf(block: suspend () -> Any?): AppError {
        val result = apiCall(block)
        assertTrue(result is ApiResult.Failure)
        return (result as ApiResult.Failure).error
    }

    private data class ResponseData(val code: Int, val body: String)

    private class FakeHttp {
        var responder: (Request, String?) -> ResponseData = { _, _ -> ResponseData(200, "{}") }
        var request: Request? = null
        var requestBody: String? = null
        var calls: Int = 0
            private set

        private val client = OkHttpClient.Builder()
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

        val api: ProCoinsRemote = ProCoinsApi(client)
    }

}
