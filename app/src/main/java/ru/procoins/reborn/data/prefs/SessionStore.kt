package ru.procoins.reborn.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.model.jwtExpiresAt
import ru.procoins.reborn.domain.repository.SessionRepository

private const val DATASTORE_NAME = "gopinkmoney_session"
private const val LEGACY_DATASTORE_NAME = "procoins_session"

private val Context.sessionDataStore by preferencesDataStore(name = DATASTORE_NAME)

/** Сначала переносит файл сессии со старого имени, затем открывает DataStore. */
private fun sessionStoreData(context: Context): DataStore<Preferences> {
    migrateLegacyDataStore(context.dataStoreDirectory, LEGACY_DATASTORE_NAME, DATASTORE_NAME)
    return context.sessionDataStore
}

/** Сессия, время последней синхронизации и кэш курсов. */
class SessionStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : SessionRepository {

    constructor(context: Context) : this(sessionStoreData(context))

    private object Keys {
        val EMAIL = stringPreferencesKey("email")
        val USER_ID = stringPreferencesKey("user_id")
        val TOKEN = stringPreferencesKey("token")

        /** Ключи сессии legacy-протокола procoins.ru: удаляются, чтобы не остались после обновления. */
        val LEGACY_UID = stringPreferencesKey("uid")
        val LEGACY_SSID = stringPreferencesKey("ssid")
        val LEGACY_SSPC = stringPreferencesKey("sspc")
        val LAST_SYNC = longPreferencesKey("last_sync")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val RATES_JSON = stringPreferencesKey("rates_json")
        val RATES_AT = longPreferencesKey("rates_at")
        val TAG_LINK_REPAIR = booleanPreferencesKey("tag_link_repair_v2")
        val DEFAULT_ACCOUNT_ID = stringPreferencesKey("default_account_id")
    }

    override val session: Flow<Session?> = dataStore.data.map { prefs ->
        val userId = prefs[Keys.USER_ID].orEmpty()
        val token = prefs[Keys.TOKEN].orEmpty()
        val expiresAt = jwtExpiresAt(token)
        if (userId.isBlank() || token.isBlank() || expiresAt == null) {
            null
        } else {
            Session(
                userId = userId,
                email = prefs[Keys.EMAIL].orEmpty(),
                token = token,
                expiresAt = expiresAt,
            )
        }
    }

    override val lastSyncAt: Flow<Long?> = dataStore.data.map { it[Keys.LAST_SYNC] }

    override val themeMode: Flow<ThemeMode> = dataStore.data.map {
        ThemeMode.ofStored(it[Keys.THEME_MODE])
    }

    override val defaultAccountId: Flow<String?> = dataStore.data.map {
        it[Keys.DEFAULT_ACCOUNT_ID]?.takeIf(String::isNotBlank)
    }

    override suspend fun currentSession(): Session? = session.first()

    override suspend fun saveSession(session: Session) {
        dataStore.edit { prefs ->
            prefs[Keys.EMAIL] = session.email
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.TOKEN] = session.token
            prefs.remove(Keys.LEGACY_UID)
            prefs.remove(Keys.LEGACY_SSID)
            prefs.remove(Keys.LEGACY_SSPC)
        }
    }

    override suspend fun clearSession() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.EMAIL)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.TOKEN)
            prefs.remove(Keys.LEGACY_UID)
            prefs.remove(Keys.LEGACY_SSID)
            prefs.remove(Keys.LEGACY_SSPC)
            prefs.remove(Keys.LAST_SYNC)
            prefs.remove(Keys.DEFAULT_ACCOUNT_ID)
        }
    }

    override suspend fun markSynced(at: Long) {
        dataStore.edit { it[Keys.LAST_SYNC] = at }
    }

    /** Оформление — настройка устройства: [clearSession] ключ не удаляет. */
    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    /** Счёт по умолчанию принадлежит данным пользователя: выход из сессии его сбрасывает. */
    override suspend fun setDefaultAccountId(id: String?) {
        dataStore.edit { prefs ->
            if (id.isNullOrBlank()) {
                prefs.remove(Keys.DEFAULT_ACCOUNT_ID)
            } else {
                prefs[Keys.DEFAULT_ACCOUNT_ID] = id
            }
        }
    }

    /** Последний известный кэш курсов остаётся доступным офлайн; свежесть решает фоновое обновление. */
    override suspend fun cachedRates(): Map<String, Double>? {
        val prefs = dataStore.data.first()
        val raw = prefs[Keys.RATES_JSON] ?: return null
        return try {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { code -> put(code.uppercase(), json.optDouble(code)) }
            }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun saveRates(rates: Map<String, Double>) {
        val json = JSONObject()
        rates.forEach { (code, value) -> json.put(code, value) }
        dataStore.edit {
            it[Keys.RATES_JSON] = json.toString()
            it[Keys.RATES_AT] = System.currentTimeMillis()
        }
    }

    override suspend fun takeTagLinkRepair(): Boolean {
        var first = false
        dataStore.edit { prefs ->
            if (prefs[Keys.TAG_LINK_REPAIR] != true) {
                prefs[Keys.TAG_LINK_REPAIR] = true
                first = true
            }
        }
        return first
    }

}
