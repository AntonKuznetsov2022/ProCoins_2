package ru.procoins.reborn.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.PinHasher
import ru.procoins.reborn.domain.repository.AppLockRepository

private const val DATASTORE_NAME = "gopinkmoney_app_lock"
private const val LEGACY_DATASTORE_NAME = "procoins_app_lock"

private val Context.appLockDataStore by preferencesDataStore(name = DATASTORE_NAME)

/** Сначала переносит файл замка со старого имени, затем открывает DataStore. */
private fun appLockStoreData(context: Context): DataStore<Preferences> {
    migrateLegacyDataStore(context.dataStoreDirectory, LEGACY_DATASTORE_NAME, DATASTORE_NAME)
    return context.appLockDataStore
}

/**
 * Замок живёт в отдельном DataStore, а не в `gopinkmoney_session`: выход из аккаунта чистит сессию,
 * а код — только явным отключением (или сбросом «Забыли код?»).
 * Открытый код не хранится: только PBKDF2-хеш и соль.
 */
class AppLockStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : AppLockRepository {

    constructor(context: Context) : this(appLockStoreData(context))

    private object Keys {
        val ENABLED = booleanPreferencesKey("lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_LENGTH = intPreferencesKey("pin_length")
        val ITERATIONS = intPreferencesKey("pin_iterations")
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
    }

    override val settings: Flow<AppLockSettings> = dataStore.data.map { prefs ->
        AppLockSettings(
            enabled = prefs[Keys.ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH].orEmpty(),
            salt = prefs[Keys.PIN_SALT].orEmpty(),
            pinLength = prefs[Keys.PIN_LENGTH] ?: 0,
            iterations = prefs[Keys.ITERATIONS] ?: PinHasher.DEFAULT_ITERATIONS,
            biometricEnabled = prefs[Keys.BIOMETRIC] ?: false,
        )
    }

    override suspend fun enable(pin: String, biometricEnabled: Boolean) {
        val salt = PinHasher.newSalt()
        val iterations = PinHasher.DEFAULT_ITERATIONS
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin, salt, iterations) }
        dataStore.edit { prefs ->
            prefs[Keys.ENABLED] = true
            prefs[Keys.PIN_HASH] = hash
            prefs[Keys.PIN_SALT] = salt
            prefs[Keys.PIN_LENGTH] = pin.length
            prefs[Keys.ITERATIONS] = iterations
            prefs[Keys.BIOMETRIC] = biometricEnabled
        }
    }

    override suspend fun disable() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.ENABLED)
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_SALT)
            prefs.remove(Keys.PIN_LENGTH)
            prefs.remove(Keys.ITERATIONS)
            prefs.remove(Keys.BIOMETRIC)
        }
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BIOMETRIC] = enabled }
    }

    override suspend fun verify(pin: String): Boolean {
        val current = settings.first()
        if (!current.hasPin) return false
        return withContext(Dispatchers.Default) {
            PinHasher.matches(pin, current.salt, current.pinHash, current.iterations)
        }
    }
}
