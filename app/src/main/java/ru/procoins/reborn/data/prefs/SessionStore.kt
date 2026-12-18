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
import ru.procoins.reborn.domain.repository.SessionRepository
import kotlin.time.Duration.Companion.hours

private val Context.sessionDataStore by preferencesDataStore(name = "procoins_session")

/** Сессия, настройки синхронизации и кэш курсов. */
class SessionStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : SessionRepository {

    constructor(context: Context) : this(context.sessionDataStore)

    private object Keys {
        val EMAIL = stringPreferencesKey("email")
        val UID = stringPreferencesKey("uid")
        val SSID = stringPreferencesKey("ssid")
        val SSPC = stringPreferencesKey("sspc")
        val LAST_SYNC = longPreferencesKey("last_sync")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val RATES_JSON = stringPreferencesKey("rates_json")
        val RATES_AT = longPreferencesKey("rates_at")
    }

    override val session: Flow<Session?> = dataStore.data.map { prefs ->
        val uid = prefs[Keys.UID].orEmpty()
        val ssid = prefs[Keys.SSID].orEmpty()
        if (uid.isBlank() || ssid.isBlank()) {
            null
        } else {
            Session(
                uid = uid,
                ssid = ssid,
                sspc = prefs[Keys.SSPC].orEmpty(),
                email = prefs[Keys.EMAIL].orEmpty(),
            )
        }
    }

    override val lastSyncAt: Flow<Long?> = dataStore.data.map { it[Keys.LAST_SYNC] }

    override val autoSync: Flow<Boolean> = dataStore.data.map { it[Keys.AUTO_SYNC] ?: true }

    override val themeMode: Flow<ThemeMode> = dataStore.data.map {
        ThemeMode.ofStored(it[Keys.THEME_MODE])
    }

    override suspend fun currentSession(): Session? = session.first()

    override suspend fun saveSession(session: Session) {
        dataStore.edit { prefs ->
            prefs[Keys.EMAIL] = session.email
            prefs[Keys.UID] = session.uid
            prefs[Keys.SSID] = session.ssid
            prefs[Keys.SSPC] = session.sspc
        }
    }

    override suspend fun clearSession() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.UID)
            prefs.remove(Keys.SSID)
            prefs.remove(Keys.SSPC)
            prefs.remove(Keys.LAST_SYNC)
        }
    }

    override suspend fun markSynced(at: Long) {
        dataStore.edit { it[Keys.LAST_SYNC] = at }
    }

    override suspend fun setAutoSync(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    /** Оформление — настройка устройства: [clearSession] ключ не удаляет. */
    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    /** Курсы кэшируем на сутки — как в оригинале. */
    override suspend fun cachedRates(): Map<String, Double>? {
        val prefs = dataStore.data.first()
        val raw = prefs[Keys.RATES_JSON] ?: return null
        val at = prefs[Keys.RATES_AT] ?: 0L
        if (System.currentTimeMillis() - at > RATES_TTL_MS) return null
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

    private companion object {
        val RATES_TTL_MS = 24.hours.inWholeMilliseconds
    }
}
