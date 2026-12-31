package ru.procoins.reborn.data.repository

import androidx.room.withTransaction
import java.util.UUID
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.entity.AccountEntity
import ru.procoins.reborn.data.local.entity.CategoryEntity
import ru.procoins.reborn.data.mapper.PocketBaseMappers
import ru.procoins.reborn.data.remote.AccountDto
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.GopinkMoneyRemote
import ru.procoins.reborn.data.remote.IconDto
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountSyncReport
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.repository.AccountSyncRepository
import ru.procoins.reborn.domain.repository.AuthRepository
import ru.procoins.reborn.domain.repository.SessionRepository

/**
 * Обмен счетов tb_account и справочника tb_icon с gopinkmoney.ru. Room — источник истины,
 * сервер — обмен: синхронизация тянет иконки и счета, затем отправляет «грязные» правки
 * (новые — POST, изменённые — PATCH). Создание счёта локальное: строка с server_id = null
 * уходит на сервер только при синхронизации.
 *
 * Старые счета из локальной `categories` (`purse`/`purse_done`) один раз переносятся в
 * `tb_account` (или сопоставляются с уже существующей серверной записью) с перепривязкой
 * ссылок в локальных операциях. Иконка для них подбирается по виду счёта из справочника.
 */
class AccountSyncRepositoryImpl(
    private val database: AppDatabase,
    private val api: GopinkMoneyRemote,
    private val sessions: SessionRepository,
    private val auth: AuthRepository,
) : AccountSyncRepository {

    private val mutex = Mutex()
    private val authorized = AuthorizedSession(sessions, auth)

    override suspend fun sync(): ApiResult<AccountSyncReport> = mutex.withLock {
        apiCall { authorized.withSession { syncFor(it) } }
    }

    override suspend fun create(draft: AccountDraft): ApiResult<Unit> = mutex.withLock {
        apiCall {
            val current = sessions.currentSession() ?: throw ApiErrorException(AppError.SessionExpired)
            val position = (database.accounts().all().maxOfOrNull { it.position } ?: 0) + 1
            database.accounts().upsert(
                listOf(
                    AccountEntity(
                        id = UUID.randomUUID().toString(),
                        name = draft.name.trim(),
                        kind = draft.kind.code,
                        currency = draft.currency.trim().uppercase().take(3).ifEmpty { Money.BASE_CURRENCY },
                        openingBalanceMinor = (draft.balance * 100.0).roundToLong(),
                        position = position,
                        archived = false,
                        includeInBalance = draft.includeInBalance,
                        showInReport = draft.showInReport,
                        iconId = draft.iconId.trim(),
                        version = 1,
                        owner = current.userId,
                        deletedAt = "",
                        dirty = true,
                        serverId = null,
                    ),
                ),
            )
        }
    }

    private suspend fun syncFor(session: Session): AccountSyncReport {
        val icons = api.fetchIcons(session.token)
        val iconEntities = icons.map(PocketBaseMappers::iconEntity)
        database.withTransaction {
            database.icons().clear()
            if (iconEntities.isNotEmpty()) database.icons().upsert(iconEntities)
        }

        val serverAccounts = api.fetchAccounts(session.token)
        val migrated = migrateLegacyAccounts(session, icons, serverAccounts)
        val pulled = mergeAccounts(serverAccounts)
        val push = pushDirty(session)
        return AccountSyncReport(
            pulled = pulled + migrated,
            pushed = push.pushed,
            conflicts = push.conflicts,
        )
    }

    /**
     * Раскладывает серверные счета по локальным. Строка с серверным id ищется сначала по
     * server_id, затем по локальному id (старые копии), затем по client_id. Грязную строку
     * сервер не перезаписывает; если она ещё без server_id, привязываем найденный серверный
     * id, чтобы push сделал PATCH, а не второй POST. Новый серверный счёт без локальной
     * копии получает client_id (или server id, если client_id пуст).
     */
    private suspend fun mergeAccounts(serverAccounts: List<AccountDto>): Int {
        val local = database.accounts().all()
        val byId = local.associateBy { it.id }
        val byServerId = local.mapNotNull { row -> row.serverId?.let { it to row } }.toMap()
        val incoming = mutableListOf<AccountEntity>()
        val bound = mutableListOf<AccountEntity>()

        for (dto in serverAccounts) {
            val existing = byServerId[dto.id]
                ?: byId[dto.id]
                ?: dto.clientId.takeIf { it.isNotBlank() }?.let(byId::get)
            if (existing != null) {
                if (existing.dirty) {
                    if (existing.serverId == null && dto.clientId == existing.id) {
                        bound += existing.copy(serverId = dto.id, version = dto.version)
                    }
                    continue
                }
                incoming += PocketBaseMappers.accountEntity(dto).copy(
                    id = existing.id,
                    serverId = dto.id,
                )
            } else {
                val localId = dto.clientId.takeIf { it.isNotBlank() } ?: dto.id
                incoming += PocketBaseMappers.accountEntity(dto).copy(
                    id = localId,
                    serverId = dto.id,
                )
            }
        }
        if (bound.isNotEmpty()) database.accounts().upsert(bound)
        if (incoming.isNotEmpty()) database.accounts().upsert(incoming)
        return incoming.size
    }

    private suspend fun pushDirty(session: Session): PushResult {
        val dirty = database.accounts().dirty()
        if (dirty.isEmpty()) return PushResult(0, 0)
        var pushed = 0
        val conflicted = mutableListOf<AccountEntity>()
        for (row in dirty) {
            try {
                val saved = if (row.serverId == null) {
                    api.createAccount(session.token, PocketBaseMappers.accountCreateBody(row))
                } else {
                    api.patchAccount(session.token, row.serverId, PocketBaseMappers.accountUpdateBody(row))
                }
                database.accounts().upsert(
                    listOf(PocketBaseMappers.accountEntity(saved).copy(id = row.id, serverId = saved.id))
                )
                pushed++
            } catch (e: ApiErrorException) {
                if (e.error is AppError.Conflict) {
                    conflicted += row
                } else {
                    throw e
                }
            }
        }
        if (conflicted.isNotEmpty()) {
            val remote = api.fetchAccounts(session.token)
            val winners = mutableListOf<AccountEntity>()
            for (row in conflicted) {
                val dto = remote.firstOrNull { it.id == row.serverId } ?: continue
                winners += PocketBaseMappers.accountEntity(dto).copy(id = row.id, serverId = dto.id)
            }
            if (winners.isNotEmpty()) database.accounts().upsert(winners)
        }
        return PushResult(pushed = pushed, conflicts = conflicted.size)
    }

    private suspend fun migrateLegacyAccounts(
        session: Session,
        icons: List<IconDto>,
        serverAccounts: List<AccountDto>,
    ): Int {
        val legacy = database.categories().legacyAccounts()
        if (legacy.isEmpty()) return 0
        val iconsByCode = icons.associateBy { it.code }
        val pool = serverAccounts.toMutableList()
        var migrated = 0
        for (category in legacy) {
            val kind = legacyKind(category.subtype)
            val body = legacyAccountBody(category, kind, iconsByCode[iconCodeFor(kind)])
            val matchIndex = pool.indexOfFirst { dto -> matches(dto, category, body) }
            val dto = if (matchIndex >= 0) {
                pool.removeAt(matchIndex)
            } else {
                api.createAccount(session.token, body)
            }
            val account = PocketBaseMappers.accountEntity(dto)
            database.withTransaction {
                database.accounts().upsert(listOf(account))
                if (dto.id != category.id) {
                    database.transactions().relinkCategoryId(category.id, dto.id)
                    database.transactions().relinkFromCategoryId(category.id, dto.id)
                }
                database.categories().deleteById(category.id)
            }
            if (sessions.defaultAccountId.first() == category.id) {
                sessions.setDefaultAccountId(dto.id)
            }
            migrated++
        }
        return migrated
    }

    private fun matches(dto: AccountDto, category: CategoryEntity, body: JSONObject): Boolean =
        dto.name == category.name.trim() &&
            dto.kind == body.getString("KIND") &&
            dto.currency == body.getString("CURRENCY") &&
            dto.openingBalanceMinor == body.getLong("OPENING_BALANCE_MINOR") &&
            dto.archived == body.getBoolean("ARCHIVED") &&
            dto.includeInBalance == body.getBoolean("INCLUDE_IN_BALANCE") &&
            dto.showInReport == body.getBoolean("SHOW_IN_REPORT")

    private fun legacyAccountBody(
        legacy: CategoryEntity,
        kind: String,
        icon: IconDto?,
    ): JSONObject = JSONObject()
        .put("NAME", legacy.name.trim())
        .put("KIND", kind)
        .put("CURRENCY", legacy.currency.trim().uppercase().take(3).ifEmpty { "RUB" })
        .put("OPENING_BALANCE_MINOR", (legacy.value * 100.0).roundToLong())
        .put("POSITION", legacy.position)
        .put("ARCHIVED", legacy.status != 1)
        .put("INCLUDE_IN_BALANCE", legacy.type == "purse")
        .put("SHOW_IN_REPORT", legacy.showInReport != 0)
        .apply { if (icon != null) put("ICON", icon.id) }

    /** Старый SUBTYPE счёта → KIND новой таблицы. */
    private fun legacyKind(subtype: String): String = when (subtype.trim().lowercase()) {
        "cash" -> "cash"
        "bank_card" -> "card"
        "purse" -> "bank"
        "saving_account" -> "saving"
        "credit" -> "credit"
        "broker" -> "broker"
        "asset" -> "asset"
        else -> "other"
    }

    /** Иконка tb_icon по виду счёта для перенесённого старого счёта. */
    private fun iconCodeFor(kind: String): String = when (kind) {
        "cash" -> "payments"
        "card" -> "credit_card"
        "bank" -> "account_balance"
        "saving" -> "savings"
        "credit" -> "request_quote"
        "broker" -> "show_chart"
        "asset" -> "diamond"
        else -> "more_horiz"
    }

    private data class PushResult(val pushed: Int, val conflicts: Int)
}
