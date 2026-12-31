package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.ReceiptQuota

/**
 * Последняя известная суточная квота проверок чека. Лимит и остаток приходят с сервера
 * отдельным запросом `GET /v2/receipts/quota`; приложение хранит их только как подсказку
 * для экрана настроек и не блокирует запросы по локальному счётчику.
 */
interface ReceiptQuotaRepository {

    /** Текущая подсказка о квоте; обновляется после ответа сервера и при смене суток. */
    fun observe(): Flow<ReceiptQuota>

    suspend fun current(): ReceiptQuota

    /** Сохраняет квоту, которую вернул отдельный запрос квоты. */
    suspend fun save(quota: ReceiptQuota)
}

/** Сетевой источник квоты: отдельный запрос к серверу не расходует попытки. */
interface ReceiptQuotaSource {

    suspend fun fetch(): ApiResult<ReceiptQuota>
}
