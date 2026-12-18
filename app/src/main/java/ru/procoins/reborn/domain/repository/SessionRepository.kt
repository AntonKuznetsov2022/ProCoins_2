package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.ThemeMode

/** Сессия, настройки синхронизации и кэш курсов. */
interface SessionRepository {

    val session: Flow<Session?>

    val lastSyncAt: Flow<Long?>

    val autoSync: Flow<Boolean>

    /**
     * Оформление. Живёт рядом с [autoSync], а не в сессии: [clearSession] его не трогает,
     * поэтому выбор темы переживает выход из аккаунта.
     */
    val themeMode: Flow<ThemeMode>

    suspend fun currentSession(): Session?

    suspend fun saveSession(session: Session)

    suspend fun clearSession()

    suspend fun markSynced(at: Long = System.currentTimeMillis())

    suspend fun setAutoSync(enabled: Boolean)

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun cachedRates(): Map<String, Double>?

    suspend fun saveRates(rates: Map<String, Double>)
}
