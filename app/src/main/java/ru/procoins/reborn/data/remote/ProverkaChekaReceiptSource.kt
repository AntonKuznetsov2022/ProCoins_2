package ru.procoins.reborn.data.remote

import kotlin.math.round
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptItem
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository
import ru.procoins.reborn.domain.repository.ReceiptSource
import java.util.concurrent.TimeUnit

/**
 * Прямой вызов proverkacheka.com из приложения — временная схема без прокси.
 *
 * Токен попадает в APK (см. `RECEIPT_TOKEN` в `build.gradle.kts`), поэтому такую сборку нельзя
 * отдавать наружу: её токен вытаскивается из пакета. Для тестирования сценария этого достаточно,
 * а боевая схема — тот же запрос, но через собственный сервис-посредник.
 *
 * Протокол: `POST /api/v1/check/get` (form-urlencoded), в ответе `data.json` — тот же JSON,
 * который отдаёт ФНС: суммы в копейках, позиции в `items`.
 *
 * Лимит провайдера проверяется здесь же: это единственное место, откуда уходят запросы,
 * поэтому 16-й чек за сутки не уйдёт даже при повторных нажатиях на разных экранах.
 * Счётчик пополняется после любого ответа сервера (2xx), а `Date` из ответа становится
 * опорным временем квоты.
 */
class ProverkaChekaReceiptSource(
    private val token: String,
    private val quota: ReceiptQuotaRepository,
    private val url: String = DEFAULT_URL,
) : ReceiptSource {

    private val client = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    override suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt> = apiCall {
        withContext(Dispatchers.IO) {
            val state = quota.current()
            if (state.exhausted) {
                throw ApiErrorException(AppError.ReceiptQuotaExceeded(state.limit, state.resetsAt.toEpochMilli()))
            }

            val form = FormBody.Builder()
                .add("token", token)
                // Строка QR целиком: провайдер сам разбирает t/s/fn/i/fp/n.
                .add("qrraw", qr.raw)
                .build()
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .post(form)
                .build()

            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    throw ApiErrorException(AppError.Server("HTTP ${response.code}"))
                }
                // Ответ 2xx уже потратил запрос — учитываем его до разбора тела,
                // чтобы неудачный парсинг не оставил счётчик заниженным.
                quota.recordFetch(response.headers.getDate("Date")?.time)
                parseReceipt(text) ?: throw ApiErrorException(AppError.NotFound)
            }
        }
    }

    private companion object {
        const val DEFAULT_URL = "https://proverkacheka.com/api/v1/check/get"
        const val CONNECT_TIMEOUT_SECONDS = 20L
        const val IO_TIMEOUT_SECONDS = 30L
    }
}

/**
 * Разбор ответа провайдера. Вынесен из клиента, чтобы проверяться юнит-тестом без сети.
 *
 * `null` означает «чека нет»: провайдер ответил, но позиций в ответе не оказалось (чек ещё
 * не передан в ОФД или реквизиты не совпали). Битый JSON — тоже `null`, наверх он превращается
 * в «чек не найден», потому что для пользователя это одно и то же действие.
 */
internal fun parseReceipt(response: String): Receipt? {
    val root = runCatching { JSONObject(response) }.getOrNull() ?: return null
    val data = root.optJSONObject("data") ?: return null
    val payload = data.optJSONObject("json")
        ?: data.optString("json").takeIf { it.startsWith("{") }
            ?.let { runCatching { JSONObject(it) }.getOrNull() }
        ?: return null

    val itemsArray = payload.optJSONArray("items") ?: return null
    val items = itemsArray.optObjects().mapNotNull { row ->
        val name = row.optString("name").trim().ifBlank { null } ?: return@mapNotNull null
        val quantity = row.optDouble("quantity", 1.0).takeIf { it > 0.0 } ?: 1.0
        val price = kopecks(row, "price") ?: 0.0
        val sum = kopecks(row, "sum") ?: round(price * quantity * 100.0) / 100.0
        ReceiptItem(name = name, price = price, quantity = quantity, sum = sum)
    }
    if (items.isEmpty()) return null

    val shop = listOf("retailPlace", "user", "retailPlaceAddress")
        .firstNotNullOfOrNull { key -> payload.optString(key).trim().ifBlank { null } }
        .orEmpty()
    val total = kopecks(payload, "totalSum")
        ?: round(items.sumOf { it.sum } * 100.0) / 100.0

    return Receipt(shop = shop, total = total, items = items)
}

/** Суммы в ответе ФНС — в копейках; в домене всё в рублях. */
private fun kopecks(json: JSONObject, key: String): Double? {
    if (!json.has(key)) return null
    val value = json.optDouble(key, Double.NaN)
    if (value.isNaN()) return null
    return round(value) / 100.0
}
