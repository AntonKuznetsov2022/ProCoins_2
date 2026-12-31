package ru.procoins.reborn.data.mapper

import org.json.JSONObject
import ru.procoins.reborn.data.local.entity.AccountEntity
import ru.procoins.reborn.data.local.entity.IconEntity
import ru.procoins.reborn.data.local.entity.InvestmentEntity
import ru.procoins.reborn.data.local.entity.QuoteEntity
import ru.procoins.reborn.data.local.entity.SecurityEntity
import ru.procoins.reborn.data.remote.AccountDto
import ru.procoins.reborn.data.remote.IconDto
import ru.procoins.reborn.data.remote.InvestmentDto
import ru.procoins.reborn.data.remote.QuoteDto
import ru.procoins.reborn.data.remote.RateDto
import ru.procoins.reborn.data.remote.SecurityDto
import ru.procoins.reborn.data.remote.SubscriptionDto
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.Quote
import ru.procoins.reborn.domain.model.Security
import ru.procoins.reborn.domain.model.SecurityType
import ru.procoins.reborn.domain.model.Subscription
import ru.procoins.reborn.domain.model.SubscriptionStatus
import ru.procoins.reborn.domain.model.SubscriptionTier
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** Перевод между DTO PocketBase, Room-сущностями и доменом. */
object PocketBaseMappers {

    fun rates(dtos: List<RateDto>): Map<String, Double> = buildMap {
        dtos.forEach { dto ->
            val code = dto.name.trim().uppercase()
            if (code.isNotEmpty() && dto.value.isFinite() && dto.value > 0.0) {
                put(code, dto.value)
            }
        }
    }

    fun securityEntity(dto: SecurityDto): SecurityEntity = SecurityEntity(
        secid = dto.secid,
        shortName = dto.shortName,
        secName = dto.secName,
        type = dto.type,
        board = dto.board,
        instrId = dto.instrId,
        faceUnit = dto.faceUnit,
        bondType = dto.bondType,
        status = dto.status,
        updated = dto.updated,
    )

    fun security(entity: SecurityEntity): Security = Security(
        secid = entity.secid,
        shortName = entity.shortName,
        secName = entity.secName,
        type = SecurityType.of(entity.type),
        board = entity.board,
        instrId = entity.instrId,
        faceUnit = entity.faceUnit,
        bondType = entity.bondType,
        status = entity.status,
        updated = entity.updated,
    )

    fun quoteEntity(dto: QuoteDto): QuoteEntity = QuoteEntity(
        secid = dto.secid,
        type = dto.type,
        value = dto.value,
        change = dto.change,
        changePct = dto.changePct,
        last = dto.last,
        marketPrice = dto.marketPrice,
        accruedInt = dto.accruedInt,
        currentValue = dto.currentValue,
        lastChangePrc = dto.lastChangePrc,
        lastChange = dto.lastChange,
        updatedAt = dto.updatedAt,
    )

    fun quote(entity: QuoteEntity): Quote = Quote(
        secid = entity.secid,
        type = SecurityType.of(entity.type),
        value = entity.value,
        change = entity.change,
        changePct = entity.changePct,
        last = entity.last,
        marketPrice = entity.marketPrice,
        accruedInt = entity.accruedInt,
        currentValue = entity.currentValue,
        lastChangePrc = entity.lastChangePrc,
        lastChange = entity.lastChange,
        updatedAt = entity.updatedAt,
    )

    /** Владелец берётся из сессии, а не из тела ответа. */
    fun investmentEntity(dto: InvestmentDto, owner: String): InvestmentEntity = InvestmentEntity(
        owner = owner,
        clientId = dto.clientId,
        serverId = dto.id,
        type = dto.type,
        security = dto.security,
        account = dto.account,
        qty = dto.qty,
        price = dto.price,
        value = dto.value,
        data = dto.data,
        time = dto.time,
        status = dto.status,
        updated = dto.updated,
        dirty = false,
    )

    fun investment(entity: InvestmentEntity): Investment = Investment(
        owner = entity.owner,
        clientId = entity.clientId,
        serverId = entity.serverId,
        type = entity.type,
        security = entity.security,
        account = entity.account,
        qty = entity.qty,
        price = entity.price,
        value = entity.value,
        data = entity.data,
        time = entity.time,
        status = entity.status,
        serverUpdated = entity.updated,
        dirty = entity.dirty,
    )

    /** POST: owner обязателен и равен владельцу auth-сессии. */
    fun createInvestmentBody(entity: InvestmentEntity): JSONObject =
        investmentBody(entity, withIdentity = true)

    /** PATCH: owner и client_id не меняем и не отправляем. */
    fun updateInvestmentBody(entity: InvestmentEntity): JSONObject =
        investmentBody(entity, withIdentity = false)

    private fun investmentBody(entity: InvestmentEntity, withIdentity: Boolean): JSONObject = JSONObject()
        .apply {
            if (withIdentity) {
                put("owner", entity.owner)
                put("client_id", entity.clientId)
            }
        }
        .put("TYPE", entity.type)
        .put("SECURITY", entity.security)
        .put("ACCOUNT", entity.account)
        .put("QTY", entity.qty)
        .put("PRICE", entity.price)
        .put("VALUE", entity.value)
        .put("DATA", entity.data)
        .put("TIME", entity.time)
        .put("STATUS", entity.status)

    fun subscription(dto: SubscriptionDto): Subscription = Subscription(
        tier = when (dto.tier.lowercase()) {
            "free" -> SubscriptionTier.FREE
            "pro" -> SubscriptionTier.PRO
            "family" -> SubscriptionTier.FAMILY
            else -> throw IllegalArgumentException("Неизвестный tier подписки")
        },
        status = when (dto.status.lowercase()) {
            "active" -> SubscriptionStatus.ACTIVE
            "past_due" -> SubscriptionStatus.PAST_DUE
            "canceled" -> SubscriptionStatus.CANCELED
            "expired" -> SubscriptionStatus.EXPIRED
            else -> throw IllegalArgumentException("Неизвестный status подписки")
        },
        paidUntil = dto.paidUntil?.let(::parsePaidUntil),
    )

    /** Значения SCOPES храним строкой, чтобы обойтись без конвертеров Room. */
    fun iconEntity(dto: IconDto): IconEntity = IconEntity(
        id = dto.id,
        code = dto.code,
        iconName = dto.iconName,
        style = dto.style,
        labelRu = dto.labelRu,
        scopes = dto.scopes.joinToString(","),
        logo = dto.logo.orEmpty(),
        position = dto.position,
        active = dto.active,
    )

    fun accountEntity(dto: AccountDto): AccountEntity = AccountEntity(
        id = dto.id,
        name = dto.name,
        kind = dto.kind,
        currency = dto.currency,
        openingBalanceMinor = dto.openingBalanceMinor,
        position = dto.position,
        archived = dto.archived,
        includeInBalance = dto.includeInBalance,
        showInReport = dto.showInReport,
        iconId = dto.iconId,
        version = dto.version,
        owner = dto.owner,
        deletedAt = dto.deletedAt,
        dirty = false,
        serverId = dto.id,
    )

    /** Общие поля счёта для POST и PATCH: вид, валюта, позиция и флаги уходят как есть. */
    private fun accountBody(entity: AccountEntity): JSONObject = JSONObject()
        .put("NAME", entity.name)
        .put("KIND", entity.kind)
        .put("CURRENCY", entity.currency)
        .put("OPENING_BALANCE_MINOR", entity.openingBalanceMinor)
        .put("POSITION", entity.position)
        .put("ARCHIVED", entity.archived)
        .put("INCLUDE_IN_BALANCE", entity.includeInBalance)
        .put("SHOW_IN_REPORT", entity.showInReport)
        .put("ICON", entity.iconId)

    /** POST счёта: клиентский id уходит в client_id, владельца ставит сервер. */
    fun accountCreateBody(entity: AccountEntity): JSONObject = accountBody(entity)
        .put("client_id", entity.id)

    /**
     * PATCH счёта: сервер сверяет `version` и принимает только текущую + 1. Поля владельца
     * и версии-ответа не отправляются; вид, архив и позиция сохраняются как есть.
     */
    fun accountUpdateBody(entity: AccountEntity): JSONObject = accountBody(entity)
        .put("version", entity.version + 1)

    private fun parsePaidUntil(raw: String): Long = try {
        OffsetDateTime.parse(raw.replace(' ', 'T')).toInstant().toEpochMilli()
    } catch (_: DateTimeParseException) {
        throw IllegalArgumentException("Некорректная дата подписки")
    }
}
