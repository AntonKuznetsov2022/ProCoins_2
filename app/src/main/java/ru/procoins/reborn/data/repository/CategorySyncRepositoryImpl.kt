package ru.procoins.reborn.data.repository

import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.entity.CategoryEntity
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.GopinkMoneyRemote
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.repository.AuthRepository
import ru.procoins.reborn.domain.repository.CategorySyncRepository
import ru.procoins.reborn.domain.repository.SessionRepository

/**
 * Статьи в tb_category. Создание локальное: строка сразу попадает в Room и ждёт
 * синхронизации, а на сервер уходит POST'ом при общем синке. Сервер выдаёт id,
 * клиент сохраняет его в server_id и помечает строку чистой.
 */
class CategorySyncRepositoryImpl(
    private val database: AppDatabase,
    private val api: GopinkMoneyRemote,
    private val sessions: SessionRepository,
    private val auth: AuthRepository,
) : CategorySyncRepository {

    private val mutex = Mutex()
    private val authorized = AuthorizedSession(sessions, auth)

    override suspend fun create(
        kind: CategoryKind,
        name: String,
        iconId: String,
    ): ApiResult<Unit> = mutex.withLock {
        apiCall {
            val current = sessions.currentSession() ?: throw ApiErrorException(AppError.SessionExpired)
            val position = (database.categories().active().maxOfOrNull { it.position } ?: 0) + 1
            database.categories().upsert(
                listOf(
                    CategoryEntity(
                        id = UUID.randomUUID().toString(),
                        type = if (kind == CategoryKind.Income) "profit" else "expense",
                        icon = iconId.trim(),
                        value = 0.0,
                        currency = Money.BASE_CURRENCY,
                        status = 1,
                        name = name.trim(),
                        color = "",
                        colorFalse = "",
                        phone = "",
                        position = position,
                        showInReport = 1,
                        subtype = "",
                        valueLimit = 0.0,
                        multicurrency = "",
                        dataUp = "",
                        uid = current.userId,
                        serverId = null,
                    ),
                ),
            )
        }
    }

    override suspend fun pushPending(): ApiResult<Int> = mutex.withLock {
        apiCall {
            val pending = database.categories().pendingSync()
            if (pending.isEmpty()) return@apiCall 0
            authorized.withSession { session ->
                var pushed = 0
                for (row in pending) {
                    val saved = api.findCategory(session.token, session.userId, row.id)
                        ?: api.createCategory(session.token, createBody(row))
                    database.categories().upsert(
                        listOf(row.copy(serverId = saved.id, dataUp = saved.updated))
                    )
                    pushed++
                }
                pushed
            }
        }
    }

    private fun createBody(row: CategoryEntity): JSONObject = JSONObject()
        .put("client_id", row.id)
        .put("NAME", row.name.trim())
        .put("KIND", if (row.type.equals("profit", ignoreCase = true)) "income" else "expense")
        .put("POSITION", row.position)
        .put("ARCHIVED", row.status != 1)
        .apply { if (row.icon.isNotBlank()) put("ICON", row.icon.trim()) }
}
