package ru.procoins.reborn.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.ReceiptQuotaDay
import ru.procoins.reborn.domain.model.receiptQuotaAt
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository
import java.time.Instant

private val Context.receiptQuotaDataStore by preferencesDataStore(name = "procoins_receipt_quota")

/**
 * Локальный счётчик суточного лимита провайдера чеков.
 *
 * Время берётся из заголовка `Date` ответа API: если часы телефона убегут вперёд, счётчик
 * не перескочит на новые сутки раньше сервера и лимит не «обнулится» зря. Сохранённая разница
 * «сервер − устройство» применяется и к текущему моменту между запросами.
 *
 * [observe] тикает раз в [TICK_MS], поэтому в настройках сами меняются и остаток, и время
 * обнуления, и «последний ответ API» — без перезахода на экран.
 */
class ReceiptQuotaStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val limit: Int,
    private val demo: Boolean = false,
    private val clock: () -> Long = System::currentTimeMillis,
) : ReceiptQuotaRepository {

    constructor(
        context: Context,
        limit: Int,
        demo: Boolean = false,
        clock: () -> Long = System::currentTimeMillis,
    ) : this(context.receiptQuotaDataStore, limit, demo, clock)

    private object Keys {
        val DAY = stringPreferencesKey("day")
        val USED = intPreferencesKey("used")
        val SERVER_AT = longPreferencesKey("server_at")
        val DEVICE_AT = longPreferencesKey("device_at")
        val CHECKED_AT = longPreferencesKey("checked_at")
    }

    override fun observe(): Flow<ReceiptQuota> =
        combine(dataStore.data, ticker()) { prefs, _ -> build(prefs) }

    override suspend fun current(): ReceiptQuota = build(dataStore.data.first())

    override suspend fun recordFetch(serverTimeMillis: Long?) {
        if (demo) return
        val deviceNow = clock()
        dataStore.edit { prefs ->
            if (serverTimeMillis != null) {
                prefs[Keys.SERVER_AT] = serverTimeMillis
                prefs[Keys.DEVICE_AT] = deviceNow
            }
            val now = serverTimeMillis?.let(Instant::ofEpochMilli) ?: correctedNow(prefs, deviceNow)
            val day = ReceiptQuotaDay.key(now)
            val previous = if (prefs[Keys.DAY] == day) prefs[Keys.USED] ?: 0 else 0
            prefs[Keys.DAY] = day
            prefs[Keys.USED] = previous + 1
            prefs[Keys.CHECKED_AT] = now.toEpochMilli()
        }
    }

    private fun build(prefs: Preferences): ReceiptQuota = receiptQuotaAt(
        limit = limit,
        demo = demo,
        savedDay = prefs[Keys.DAY],
        savedUsed = prefs[Keys.USED] ?: 0,
        checkedAt = prefs[Keys.CHECKED_AT],
        now = correctedNow(prefs, clock()),
    )

    /** Текущий момент с поправкой на последний ответ API; до первого запроса — часы телефона. */
    private fun correctedNow(prefs: Preferences, deviceNow: Long): Instant {
        val server = prefs[Keys.SERVER_AT] ?: return Instant.ofEpochMilli(deviceNow)
        val device = prefs[Keys.DEVICE_AT] ?: return Instant.ofEpochMilli(deviceNow)
        return Instant.ofEpochMilli(deviceNow + (server - device))
    }

    private fun ticker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MS)
        }
    }

    private companion object {
        const val TICK_MS = 20_000L
    }
}
