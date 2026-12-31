package ru.procoins.reborn.data.remote

import java.util.concurrent.TimeUnit
import kotlin.math.round
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptItem
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository
import ru.procoins.reborn.domain.repository.ReceiptSource
import ru.procoins.reborn.domain.repository.SessionRepository

/**
 * Проверка чека через наш сервер: приложение отправляет строку QR и токен сессии PocketBase,
 * получает нормализованный чек. Токен провайдера, URL ОФД и разбор его формата приложению
 * больше не нужны. Квоту в ответе проверки не читаем — её отдаёт отдельный запрос
 * [ProxyReceiptQuotaSource]; кэш квоты здесь нужен только как запасной лимит для 429.
 */
class ProxyReceiptSource(
    private val sessions: SessionRepository,
    private val quota: ReceiptQuotaRepository,
    baseUrl: String,
    private val client: OkHttpClient = receiptHttpClient(),
) : ReceiptSource {

    private val endpoint: String = baseUrl.trim().trimEnd('/') + PATH

    override suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt> = apiCall {
        withContext(Dispatchers.IO) {
            val session = sessions.currentSession()
                ?: throw ApiErrorException(AppError.SessionExpired)
            if (session.token.isBlank()) {
                throw ApiErrorException(AppError.SessionExpired)
            }
            val payload = JSONObject().put("qr_raw", qr.raw).toString()
            val request = Request.Builder()
                .url(endpoint)
                .header("Authorization", session.token)
                .header("Accept", "application/json")
                .post(payload.toRequestBody(JSON_TYPE))
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                when {
                    response.isSuccessful -> parseProxyReceipt(text)
                        ?: throw ApiErrorException(
                            AppError.MalformedResponse("Некорректный ответ проверки чека")
                        )

                    response.code == 404 -> throw ApiErrorException(AppError.NotFound)

                    response.code == 429 ->
                        throw ApiErrorException(proxyQuotaExceeded(text, quota.current()))

                    response.code == 401 || response.code == 403 ->
                        throw ApiErrorException(AppError.SessionExpired)

                    else -> throw ApiErrorException(AppError.Server("HTTP ${response.code}"))
                }
            }
        }
    }

    private companion object {
        const val PATH = "/v2/receipts/check"
        val JSON_TYPE = "application/json; charset=UTF-8".toMediaType()
    }
}

/**
 * Разбор нормализованного ответа [POST /v2/receipts/check]: суммы уже в рублях, позиции
 * и магазин — в терминах домена. Поле quota в ответе проверки не читаем: квоту отдаёт
 * отдельный запрос. null означает, что ответ не похож на чек.
 */
internal fun parseProxyReceipt(response: String): Receipt? {
    val root = runCatching { JSONObject(response) }.getOrNull() ?: return null
    val itemsArray = root.optJSONArray("items") ?: return null
    val items = itemsArray.optObjects().mapNotNull { row ->
        val name = row.optString("name").trim().ifBlank { null } ?: return@mapNotNull null
        val quantity = row.optDouble("quantity", 1.0).takeIf { it > 0.0 } ?: 1.0
        val price = row.optDouble("price", Double.NaN).takeIf { !it.isNaN() } ?: 0.0
        val sum = row.optDouble("sum", Double.NaN).takeIf { !it.isNaN() }
            ?: round(price * quantity * 100.0) / 100.0
        ReceiptItem(name = name, price = price, quantity = quantity, sum = sum)
    }
    if (items.isEmpty()) return null

    val shop = root.optString("shop").trim()
    val total = root.optDouble("total", Double.NaN).takeIf { !it.isNaN() }
        ?: round(items.sumOf { it.sum } * 100.0) / 100.0
    return Receipt(shop = shop, total = total, items = items)
}

/** Ошибка 429: лимит и момент сброса из тела, недостающее — из кэша отдельного API квоты. */
internal fun proxyQuotaExceeded(response: String?, cached: ReceiptQuota): AppError.ReceiptQuotaExceeded {
    val body = response?.let { runCatching { JSONObject(it) }.getOrNull() }
    val quotaJson = body?.optJSONObject("quota")
    val limit = quotaJson?.optInt("limit", -1)?.takeIf { it >= 0 }
        ?: body?.optInt("limit", -1)?.takeIf { it >= 0 }
        ?: cached.limit
    val resetsAt = parseServerInstant(quotaJson?.optString("resets_at"))
        ?: parseServerInstant(body?.optString("resets_at"))
        ?: cached.resetsAt
    return AppError.ReceiptQuotaExceeded(limit = limit, resetsAt = resetsAt.toEpochMilli())
}

/** Общий HTTP-клиент для запросов к нашим хукам проверки чека и квоты. */
internal fun receiptHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .readTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .writeTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .retryOnConnectionFailure(true)
    .build()

private const val CONNECT_TIMEOUT_SECONDS = 20L
private const val IO_TIMEOUT_SECONDS = 30L
