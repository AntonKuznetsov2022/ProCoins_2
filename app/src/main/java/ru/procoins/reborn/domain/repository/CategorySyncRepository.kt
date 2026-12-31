package ru.procoins.reborn.domain.repository

import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.CategoryKind

/** Статьи tb_category gopinkmoney.ru: создание локальное, push — только при синхронизации. */
interface CategorySyncRepository {
    /** Сохраняет статью в Room; на сервер строка уйдёт при следующей синхронизации. */
    suspend fun create(kind: CategoryKind, name: String, iconId: String): ApiResult<Unit>

    /** Отправляет созданные локально статьи в tb_category. Возвращает число отправленных. */
    suspend fun pushPending(): ApiResult<Int>
}
