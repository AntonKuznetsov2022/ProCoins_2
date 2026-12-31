package ru.procoins.reborn.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.receiptQuotaAt
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository

private const val DATASTORE_NAME = "gopinkmoney_receipt_quota"
private const val LEGACY_DATASTORE_NAME = "procoins_receipt_quota"

private val Context.receiptQuotaDataStore by preferencesDataStore(name = DATASTORE_NAME)

/**
 * Старый локальный счётчик квоты не переносится: его ключи несовместимы с новой подсказкой,
 * а сама квота приходит с сервера. Файл удаляется при первом обращении к хранилищу.
 */
private fun receiptQuotaStoreData(context: Context): DataStore<Preferences> {
    deleteLegacyDataStore(context.dataStoreDirectory, LEGACY_DATASTORE_NAME)
    return context.receiptQuotaDataStore
}

/**
 * Последняя квота проверок чека, которую вернул сервер. Счётчик не локальный: [save]
 * сохраняет limit/used/resets_at из ответа, а [observe] сам пересчитывает остаток при
 * наступлении resets_at. Значения нужны только для подсказки в настройках.
 */
class ReceiptQuotaStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val clock: () -> Long = System::currentTimeMillis,
) : ReceiptQuotaRepository {

    constructor(
        context: Context,
        clock: () -> Long = System::currentTimeMillis,
    ) : this(receiptQuotaStoreData(context), clock)

    private object Keys {
        val LIMIT = intPreferencesKey("limit")
        val USED = intPreferencesKey("used")
        val RESETS_AT = longPreferencesKey("resets_at")
        val CHECKED_AT = longPreferencesKey("checked_at")
    }

    override fun observe(): Flow<ReceiptQuota> =
        combine(dataStore.data, ticker()) { prefs, _ -> build(prefs) }

    override suspend fun current(): ReceiptQuota = build(dataStore.data.first())

    override suspend fun save(quota: ReceiptQuota) {
        dataStore.edit { prefs ->
            prefs[Keys.LIMIT] = quota.limit
            prefs[Keys.USED] = quota.used
            prefs[Keys.RESETS_AT] = quota.resetsAt.toEpochMilli()
            prefs[Keys.CHECKED_AT] = (quota.checkedAt ?: Instant.ofEpochMilli(clock())).toEpochMilli()
        }
    }

    private fun build(prefs: Preferences): ReceiptQuota = receiptQuotaAt(
        limit = prefs[Keys.LIMIT] ?: DEFAULT_LIMIT,
        used = prefs[Keys.USED] ?: 0,
        resetsAt = prefs[Keys.RESETS_AT]?.let(Instant::ofEpochMilli),
        checkedAt = prefs[Keys.CHECKED_AT],
        now = Instant.ofEpochMilli(clock()),
    )

    private fun ticker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MS)
        }
    }

    private companion object {
        /** До первого ответа сервера показываем известный лимит провайдера. */
        const val DEFAULT_LIMIT = 15
        const val TICK_MS = 20_000L
    }
}
