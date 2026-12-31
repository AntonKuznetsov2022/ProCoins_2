package ru.procoins.reborn.data.remote

import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.ReceiptQuotaDay
import ru.procoins.reborn.domain.repository.ReceiptQuotaSource
import ru.procoins.reborn.domain.repository.SessionRepository

/**
 * Суточная квота проверок чеков отдельным запросом [GET /v2/receipts/quota]. Сервер сам
 * считает limit/used/resets_at; провайдер чеков не вызывается, счётчик не расходуется.
 */
class ProxyReceiptQuotaSource(
    private val sessions: SessionRepository,
    baseUrl: String,
    private val client: OkHttpClient = receiptHttpClient(),
    private val clock: () -> Long = System::currentTimeMillis,
) : ReceiptQuotaSource {

    private val endpoint: String = baseUrl.trim().trimEnd('/') + PATH

    override suspend fun fetch(): ApiResult<ReceiptQuota> = apiCall {
        withContext(Dispatchers.IO) {
            val session = sessions.currentSession()
                ?: throw ApiErrorException(AppError.SessionExpired)
            if (session.token.isBlank()) {
                throw ApiErrorException(AppError.SessionExpired)
            }
            val request = Request.Builder()
                .url(endpoint)
                .header("Authorization", session.token)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                when {
                    response.isSuccessful -> parseProxyQuotaResponse(text, clock())
                        ?: throw ApiErrorException(
                            AppError.MalformedResponse("Некорректный ответ квоты")
                        )

                    response.code == 401 || response.code == 403 ->
                        throw ApiErrorException(AppError.SessionExpired)

                    response.code == 429 ->
                        throw ApiErrorException(AppError.RateLimited)

                    else -> throw ApiErrorException(AppError.Server("HTTP ${response.code}"))
                }
            }
        }
    }

    private companion object {
        const val PATH = "/v2/receipts/quota"
    }
}

/**
 * Ответ [GET /v2/receipts/quota]: объект quota с limit, used и resets_at. Без resets_at
 * подставляем ближайшую московскую полночь — как и для прежней подсказки из проверки.
 */
internal fun parseProxyQuotaResponse(response: String, now: Long): ReceiptQuota? {
    val root = runCatching { JSONObject(response) }.getOrNull() ?: return null
    val json = root.optJSONObject("quota") ?: return null
    val limit = json.optInt("limit", -1)
    val used = json.optInt("used", -1)
    if (limit < 0 || used < 0) return null
    val resetsAt = parseServerInstant(json.optString("resets_at"))
        ?: ReceiptQuotaDay.resetsAt(Instant.ofEpochMilli(now))
    return ReceiptQuota(
        limit = limit,
        used = used,
        resetsAt = resetsAt,
        checkedAt = Instant.ofEpochMilli(now),
    )
}

/** PocketBase и JS-хук отдают даты с поясом; терпим и вариант с пробелом вместо T. */
internal fun parseServerInstant(value: String?): Instant? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return null
    val normalized = text.replace(' ', 'T')
    return runCatching { OffsetDateTime.parse(normalized).toInstant() }.getOrNull()
        ?: runCatching { Instant.parse(normalized) }.getOrNull()
}
