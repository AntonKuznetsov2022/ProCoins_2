package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.ThemeMode

/** Сессия, время последней синхронизации и кэш курсов. */
interface SessionRepository {

    val session: Flow<Session?>

    val lastSyncAt: Flow<Long?>

    /**
     * Оформление. Живёт рядом с сессией, а не в ней: [clearSession] его не трогает,
     * поэтому выбор темы переживает выход из аккаунта.
     */
    val themeMode: Flow<ThemeMode>

    /** Счёт по умолчанию для новых операций; `null` — не выбран, форма берёт первый. */
    val defaultAccountId: Flow<String?> get() = flowOf(null)

    suspend fun currentSession(): Session?

    suspend fun saveSession(session: Session)

    suspend fun clearSession()

    suspend fun markSynced(at: Long = System.currentTimeMillis())

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setDefaultAccountId(id: String?) = Unit

    suspend fun cachedRates(): Map<String, Double>?

    suspend fun saveRates(rates: Map<String, Double>)

    /**
     * Одноразовая переотправка связей меток после исправления потери данных на сервере.
     * Возвращает true один раз на устройство: [SessionStore] запоминает, что починка сделана.
     */
    suspend fun takeTagLinkRepair(): Boolean = false
}
