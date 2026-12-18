package ru.procoins.reborn.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Session
import java.util.concurrent.TimeUnit

/**
 * Порт сетевого клиента синхронизации. Нужен тестам data-слоя: JVM-тесты подменяют его
 * фейком и проверяют порядок push → pull, ошибки и сессии без выхода в сеть.
 */
interface ProCoinsRemote {

    suspend fun login(email: String, password: String): Pair<Session, JSONObject>

    suspend fun sync(
        session: Session,
        since: Map<String, String>,
        settings: JSONObject = Protocol.DEFAULT_SETTINGS,
    ): JSONObject

    /**
     * Push одной таблицы. Сервер отвечает массивом {ID, DATA_UP}, который нужно
     * записать локально — иначе строки будут отправляться бесконечно.
     */
    suspend fun push(
        tag: String,
        arrayKey: String,
        responseKey: String,
        session: Session,
        items: List<JSONObject>,
    ): Map<String, String>

    suspend fun rates(): Map<String, Double>
}

/**
 * Клиент к procoins.ru. Полностью повторяет то, что делает оригинальное приложение:
 *  - user.login (email + base64-пароль) -> ssid/sspc/user.ID
 *  - synchronization (инкрементально по *_data_up)
 *  - *.insert (push локальных изменений) с заголовками KEY/HMAC
 */
class ProCoinsApi(
    private val client: OkHttpClient = defaultClient(),
) : ProCoinsRemote {

    private val jsonType = "application/json; charset=UTF-8".toMediaType()

    override suspend fun login(email: String, password: String): Pair<Session, JSONObject> {
        val response = post(Protocol.loginBody(email.trim(), password)).throwIfServerError()
        val user = response.optJSONObject("user")
            ?: throw ApiErrorException(AppError.MalformedResponse("Нет профиля пользователя"))
        val uid = user.optString("ID")
        val ssid = response.optString("ssid")
        val sspc = response.optString("sspc")
        if (uid.isBlank() || ssid.isBlank()) {
            throw ApiErrorException(AppError.MalformedResponse("Нет сессии в ответе"))
        }
        return Session(uid = uid, ssid = ssid, sspc = sspc, email = email.trim()) to response
    }

    override suspend fun sync(
        session: Session,
        since: Map<String, String>,
        settings: JSONObject,
    ): JSONObject = post(
        Protocol.syncBody(session.uid, session.ssid, session.sspc, since, settings)
    ).throwIfServerError()

    /**
     * Push одной таблицы. Сервер отвечает массивом {ID, DATA_UP}, который нужно
     * записать локально — иначе строки будут отправляться бесконечно.
     *
     * @param tag например "transaction.insert"
     * @param arrayKey ключ массива в теле: "transactions", "categories", ...
     * @param responseKey ключ массива в ответе: "transaction", "category", ...
     */
    override suspend fun push(
        tag: String,
        arrayKey: String,
        responseKey: String,
        session: Session,
        items: List<JSONObject>,
    ): Map<String, String> {
        if (items.isEmpty()) return emptyMap()

        val body = JSONObject()
            .put("tag", tag)
            .put("UID", session.uid)
            .put("session_id", session.ssid)
            .put("session_pc", session.sspc)
            .put("BTN_SYNC", 0)
            .put("VERS", Protocol.VERS)
            .put(arrayKey, org.json.JSONArray(items))

        val key = Protocol.clientKey()
        val response = post(body, key).throwIfServerError(tag)

        return buildMap {
            val array = response.optJSONArray(responseKey) ?: return@buildMap
            array.optObjects().forEach { row ->
                val id = row.optString("ID")
                val dataUp = row.optString("DATA_UP")
                if (id.isNotBlank() && dataUp.isNotBlank()) put(id, dataUp)
            }
        }
    }

    override suspend fun rates(): Map<String, Double> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(Protocol.RATES_URL)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) {
                throw ApiErrorException(AppError.Server("HTTP ${response.code}"))
            }
            val json = JSONObject(text)
            buildMap {
                json.keys().forEach { code ->
                    val value = json.optDouble(code, Double.NaN)
                    if (!value.isNaN() && value > 0) put(code.uppercase(), value)
                }
            }
        }
    }

    private suspend fun post(body: JSONObject, key: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            val builder = Request.Builder()
                .url(Protocol.API_URL)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)

            if (key != null) {
                builder.header("KEY", key)
                builder.header("HMAC", Protocol.hmacSha256(bytes.size.toString(), key))
            }

            val request = builder.post(bytes.toRequestBody(jsonType)).build()

            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    throw ApiErrorException(AppError.Server("HTTP ${response.code}"))
                }
                Protocol.firstJsonObject(text)
            }
        }

    private fun JSONObject.throwIfServerError(tag: String = "login"): JSONObject {
        if (!optBoolean("error")) return this
        val message = optString("error_msg")
        val error = if (looksLikeSessionError(message)) {
            AppError.SessionExpired
        } else {
            AppError.Server(message.ifBlank { tag })
        }
        throw ApiErrorException(error)
    }

    private fun looksLikeSessionError(message: String): Boolean {
        val text = message.lowercase()
        return "session" in text || "сесси" in text || "avtoriz" in text
    }

    private companion object {
        const val USER_AGENT = "okhttp/3.12.0"
        const val CONNECT_TIMEOUT_SECONDS = 20L
        const val IO_TIMEOUT_SECONDS = 60L

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
