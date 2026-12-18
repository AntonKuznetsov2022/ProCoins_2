package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.ReceiptQuota

/**
 * Счётчик суточного лимита проверок чека.
 *
 * Отдельный порт, потому что лимит — свойство провайдера, а не формы разнесения покупки:
 * источник чеков проверяет остаток перед запросом, а экран настроек только показывает его.
 */
interface ReceiptQuotaRepository {

    /** Текущая квота; обновляется сама при смене суток. */
    fun observe(): Flow<ReceiptQuota>

    suspend fun current(): ReceiptQuota

    /**
     * Учитывает состоявшийся запрос к провайдеру.
     * [serverTimeMillis] — `Date` из ответа API; `null`, если заголовка не было.
     */
    suspend fun recordFetch(serverTimeMillis: Long?)
}
