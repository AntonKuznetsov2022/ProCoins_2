package ru.procoins.reborn.data.repository

import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.entity.InvestmentEntity
import ru.procoins.reborn.data.local.entity.InvestmentSyncStateEntity
import ru.procoins.reborn.data.mapper.PocketBaseMappers
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.GopinkMoneyRemote
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSyncCursor
import ru.procoins.reborn.domain.model.InvestmentSyncReport
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.repository.AuthRepository
import ru.procoins.reborn.domain.repository.InvestmentRepository
import ru.procoins.reborn.domain.repository.SessionRepository

/**
 * Личные инвестиции: Room — источник истины, PocketBase — обмен.
 * Владелец и токен берутся из общей сессии приложения. Push идёт по грязным строкам
 * (с поиском по client_id), затем pull по (updated, id).
 */
class InvestmentRepositoryImpl(
    private val database: AppDatabase,
    private val api: GopinkMoneyRemote,
    private val sessions: SessionRepository,
    private val auth: AuthRepository,
) : InvestmentRepository {

    private val authorized = AuthorizedSession(sessions, auth)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeInvestments(): Flow<List<Investment>> =
        sessions.session.flatMapLatest { current ->
            if (current == null) {
                flowOf(emptyList())
            } else {
                database.investments().observeActive(current.userId).map { rows ->
                    rows.map(PocketBaseMappers::investment)
                }
            }
        }

    override suspend fun save(draft: InvestmentDraft): ApiResult<Unit> = apiCall {
        val current = sessions.currentSession() ?: throw ApiErrorException(AppError.SessionExpired)
        val clientId = draft.clientId ?: UUID.randomUUID().toString()
        val existing = database.investments().byClientId(current.userId, clientId)
        val row = if (existing != null) {
            existing.copy(
                type = draft.type,
                security = draft.security,
                account = draft.account,
                qty = draft.qty,
                price = draft.price,
                value = draft.value,
                data = draft.data,
                time = draft.time,
                dirty = true,
            )
        } else {
            InvestmentEntity(
                owner = current.userId,
                clientId = clientId,
                serverId = null,
                type = draft.type,
                security = draft.security,
                account = draft.account,
                qty = draft.qty,
                price = draft.price,
                value = draft.value,
                data = draft.data,
                time = draft.time,
                status = 1,
                updated = null,
                dirty = true,
            )
        }
        database.investments().upsert(row)
    }

    override suspend fun delete(clientId: String): ApiResult<Unit> = apiCall {
        val current = sessions.currentSession() ?: throw ApiErrorException(AppError.SessionExpired)
        database.investments().byClientId(current.userId, clientId)
            ?: throw ApiErrorException(AppError.NotFound)
        database.investments().softDelete(current.userId, clientId)
    }

    override suspend fun sync(): ApiResult<InvestmentSyncReport> = apiCall {
        authorized.withSession { current ->
            val pushed = pushDirty(current)
            val pulled = pull(current)
            InvestmentSyncReport(pushed = pushed, pulled = pulled)
        }
    }

    override suspend fun pull(): ApiResult<Int> = apiCall {
        authorized.withSession { current -> pull(current) }
    }

    private suspend fun pushDirty(current: Session): Int {
        val rows = database.investments().dirty(current.userId)
        for (row in rows) {
            val saved = if (row.serverId == null) {
                val remote = api.findInvestment(current.token, current.userId, row.clientId)
                if (remote != null) {
                    api.updateInvestment(
                        token = current.token,
                        serverId = remote.id,
                        body = PocketBaseMappers.updateInvestmentBody(row),
                    )
                } else {
                    api.createInvestment(
                        token = current.token,
                        body = PocketBaseMappers.createInvestmentBody(row),
                    )
                }
            } else {
                api.updateInvestment(
                    token = current.token,
                    serverId = row.serverId,
                    body = PocketBaseMappers.updateInvestmentBody(row),
                )
            }
            database.investments().markPushed(
                owner = current.userId,
                clientId = row.clientId,
                serverId = saved.id,
                updated = saved.updated,
            )
        }
        return rows.size
    }

    private suspend fun pull(current: Session): Int {
        val owner = current.userId
        val stored = database.investments().cursor(owner)
        val cursor = stored?.let { InvestmentSyncCursor(updated = it.updated, id = it.lastId) }
        val remote = api.pullInvestments(current.token, owner, cursor)
        if (remote.isEmpty()) return 0
        val local = database.investments().allForOwner(owner).associateBy { it.clientId }
        val incoming = remote.mapNotNull { dto ->
            if (local[dto.clientId]?.dirty == true) {
                null
            } else {
                PocketBaseMappers.investmentEntity(dto, owner)
            }
        }
        if (incoming.isNotEmpty()) database.investments().upsertAll(incoming)
        val last = remote.last()
        database.investments().saveCursor(
            InvestmentSyncStateEntity(owner = owner, updated = last.updated, lastId = last.id)
        )
        return incoming.size
    }

}
