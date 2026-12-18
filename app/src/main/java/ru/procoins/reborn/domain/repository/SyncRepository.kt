package ru.procoins.reborn.domain.repository

import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.SyncReport

/** Двусторонняя синхронизация с procoins.ru. */
interface SyncRepository {

    suspend fun login(email: String, password: String): ApiResult<Unit>

    suspend fun sync(): ApiResult<SyncReport>

    suspend fun logout()
}
