package ru.procoins.reborn.domain.repository

import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.SyncReport

/**
 * Легаси-синхронизация с procoins.ru. Вход больше не живёт здесь: он переведён на PocketBase
 * ([AuthRepository]); до переноса синхронизации на новый сервер обмен временно не запускается.
 */
interface SyncRepository {

    suspend fun sync(): ApiResult<SyncReport>
}
