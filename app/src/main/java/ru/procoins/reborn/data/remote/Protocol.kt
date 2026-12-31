package ru.procoins.reborn.data.remote

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Контракт ProCoins, восстановленный из app-release.apk 1.13.3-beta (ru.var.procoins.app).
 *
 * Один endpoint, маршрутизация по полю "tag":
 *   POST https://procoins.ru/ru/api/android/api.php
 *   Content-Type: application/json; charset=UTF-8
 */
object Protocol {

    const val API_URL = "https://procoins.ru/ru/api/android/api.php"
    const val VERS = "1.2.9"

    /** Полная дата «с начала времён» — заставляет сервер отдать всё. */
    const val FULL_DATE = "2000-01-01 12:12:12"
    const val FULL_DATE_SHORT = "2000-01-01"

    const val TAG_LOGIN = "user.login"
    const val TAG_SYNC = "synchronization"

    /** Поля login-запроса (тянем всё). */
    val LOGIN_DATE_FIELDS = listOf(
        "category_data_up",
        "subcategory_data_up",
        "transaction_data_up",
        "job_data_up",
        "template_data_up",
        "sms_template_data_up",
        "sms_parse_data_up",
        "percent_data_up",
        "budget_data_up",
        "tags_data_up",
        "tags_link_data_up",
    )

    /** Поля synchronization-запроса (инкрементально). */
    val SYNC_DATE_FIELDS = listOf(
        "category_data_up",
        "subcategory_data_up",
        "transaction_data_up",
        "job_data_up",
        "template_data_up",
        "sms_template_data_up",
        "sms_parse_data_up",
        "percent_data_up",
        "budget_data_up",
        "tags_data_up",
        "tags_link_data_up",
    )

    /** Значения настроек по умолчанию — как в приложении (ItemSettings). */
    val DEFAULT_SETTINGS = JSONObject(
        """
        {
          "budget": false,
          "currency": "RUB",
          "currency_update": true,
          "date_budget": "2000-01-01",
          "language": "ru",
          "navigation_hide": false,
          "notification": true,
          "period": 1,
          "show_debt": true,
          "show_profit": true,
          "show_round": false,
          "sms": false,
          "sms_to_comment": false,
          "sound": true,
          "synchronization": true,
          "time_notification": "20:00",
          "time_visible": false,
          "touch_long_value": 0,
          "theme": 0
        }
        """.trimIndent()
    )

    /**
     * Сервер отдаёт JSON дважды подряд: {"tag":...}{"tag":...}.
     * `JSONTokener` читает ровно один объект и корректно пропускает строки со скобками.
     */
    fun firstJsonObject(raw: String): JSONObject {
        val text = raw.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val parsed = try {
            JSONTokener(text).nextValue()
        } catch (_: JSONException) {
            null
        }
        require(parsed is JSONObject) { "Ответ сервера не похож на JSON: ${text.take(160)}" }
        return parsed
    }

    /** KEY, который приложение считает на клиенте: md5(метка времени в миллисекундах). */
    fun clientKey(): String = md5(System.currentTimeMillis().toString())

    fun md5(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray()).toHexString()

    fun hmacSha256(data: String, key: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
        return Base64.getEncoder().encodeToString(mac.doFinal(data.toByteArray()))
    }

    /**
     * Тело входа легаси-протокола. Приложение входит через PocketBase, а метод оставлен
     * как test seam для сверки контракта и покрыт `ProtocolTest`.
     */
    fun loginBody(email: String, password: String): JSONObject {
        val body = JSONObject()
            .put("tag", TAG_LOGIN)
            .put("email", email)
            .put("password", Base64.getEncoder().encodeToString(password.toByteArray()))
            .put("VERS", VERS)
        LOGIN_DATE_FIELDS.forEach { body.put(it, FULL_DATE) }
        return body
    }

    fun syncBody(
        uid: String,
        ssid: String,
        sspc: String,
        since: Map<String, String>,
        settings: JSONObject = DEFAULT_SETTINGS,
        buttonSync: Int = 0,
    ): JSONObject {
        val body = JSONObject()
            .put("tag", TAG_SYNC)
            .put("BTN_SYNC", buttonSync)
            .put("UID", uid)
            .put("session_id", ssid)
            .put("session_pc", sspc)
            .put("settings", settings)
            .put("VERS", VERS)
        SYNC_DATE_FIELDS.forEach { body.put(it, since[it] ?: FULL_DATE_SHORT) }
        return body
    }
}
