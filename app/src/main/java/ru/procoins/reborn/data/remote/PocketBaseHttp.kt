package ru.procoins.reborn.data.remote

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject

/**
 * HTTP-ошибка PocketBase. Хранит только статус и коды полей валидации — сообщения и тело
 * ответа могут содержать пользовательские данные и наружу не выходят.
 */
class PocketBaseHttpException(
    val status: Int,
    val fieldCodes: Map<String, String> = emptyMap(),
) : Exception("HTTP $status")

/**
 * Минимальный транспорт PocketBase на OkHttp. Отвечает только за URL-кодирование,
 * Authorization, разбор JSON/байтов и повторы 429 с backoff. Блокирующий вызов уходит в IO.
 */
class PocketBaseHttp(
    baseUrl: String,
    private val client: OkHttpClient = defaultClient(),
    private val retryDelay: suspend (Long) -> Unit = { delay(it) },
) {
    private val base = baseUrl.trim().trimEnd('/').toHttpUrl()

    init {
        require(base.scheme == "https") { "Backend должен быть HTTPS" }
    }

    suspend fun get(
        path: String,
        query: Map<String, String> = emptyMap(),
        token: String? = null,
    ): JSONObject = request("GET", path, query, null, token)

    suspend fun post(
        path: String,
        body: JSONObject = JSONObject(),
        token: String? = null,
    ): JSONObject = request("POST", path, emptyMap(), body, token)

    suspend fun patch(
        path: String,
        body: JSONObject,
        token: String? = null,
    ): JSONObject = request("PATCH", path, emptyMap(), body, token)

    /** Скачивание файла (логотипы tb_icon): ответ не JSON, а байты. */
    suspend fun getBytes(
        path: String,
        query: Map<String, String> = emptyMap(),
        token: String? = null,
    ): ByteArray = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url(path, query))
            .header("Accept", "*/*")
        if (token != null) builder.header("Authorization", token)
        execute(builder.get().build()) { response -> response.body.bytes() }
    }

    private suspend fun request(
        method: String,
        path: String,
        query: Map<String, String>,
        body: JSONObject?,
        token: String?,
    ): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url(path, query))
            .header("Accept", "application/json")
        if (token != null) builder.header("Authorization", token)
        val payload = body?.toString()?.toRequestBody(JSON_TYPE) ?: EMPTY_JSON_BODY
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(payload)
            "PATCH" -> builder.patch(payload)
            else -> error("Неподдерживаемый метод $method")
        }
        execute(builder.build()) { response ->
            val text = response.body.string()
            if (text.isBlank()) JSONObject() else JSONObject(text)
        }
    }

    private fun url(path: String, query: Map<String, String>) =
        base.newBuilder()
            .addPathSegments(path.trimStart('/'))
            .apply { query.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build()

    /** Общий цикл: 429 с ожиданием, остальные не-2xx — [PocketBaseHttpException]. */
    private suspend fun <T> execute(request: Request, read: (Response) -> T): T {
        var attempt = 0
        while (true) {
            val outcome = client.newCall(request).execute().use { response ->
                when {
                    response.code == 429 -> Outcome.TooManyRequests(
                        retryAfterMillis(response.header("Retry-After")),
                    )

                    !response.isSuccessful -> throw PocketBaseHttpException(
                        response.code,
                        PocketBaseJson.errorCodes(response.body.string()),
                    )

                    else -> Outcome.Success(read(response))
                }
            }
            when (outcome) {
                is Outcome.Success -> return outcome.value
                is Outcome.TooManyRequests -> {
                    if (attempt >= MAX_ATTEMPTS - 1) throw PocketBaseHttpException(429)
                    val wait = outcome.retryAfterMs?.coerceAtMost(MAX_RETRY_AFTER_MS)
                        ?: minOf(BASE_BACKOFF_MS shl attempt, MAX_BACKOFF_MS)
                    attempt++
                    retryDelay(wait)
                }
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("Недостижимо")
    }

    private sealed interface Outcome<out T> {
        data class Success<T>(val value: T) : Outcome<T>
        data class TooManyRequests(val retryAfterMs: Long?) : Outcome<Nothing>
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val BASE_BACKOFF_MS = 1_000L
        const val MAX_BACKOFF_MS = 8_000L
        const val MAX_RETRY_AFTER_MS = 30_000L
        const val CONNECT_TIMEOUT_SECONDS = 20L
        const val READ_TIMEOUT_SECONDS = 30L
        val JSON_TYPE = "application/json; charset=UTF-8".toMediaType()
        val EMPTY_JSON_BODY = "{}".toRequestBody(JSON_TYPE)

        fun retryAfterMillis(value: String?): Long? =
            value?.trim()?.toLongOrNull()?.takeIf { it > 0 }?.times(1_000L)

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
