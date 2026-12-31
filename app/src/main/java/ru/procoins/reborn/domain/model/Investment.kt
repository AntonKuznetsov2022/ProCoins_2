package ru.procoins.reborn.domain.model

import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Личная инвестиционная операция. [owner] и [clientId] — ключ локальной записи;
 * [serverId] и [serverUpdated] заполняет только сервер после успешного push/pull.
 */
data class Investment(
    val owner: String,
    val clientId: String,
    val serverId: String?,
    val type: String,
    val security: String,
    val account: String,
    val qty: Double,
    val price: Double,
    val value: Double,
    val data: String,
    val time: String,
    val status: Int,
    val serverUpdated: String?,
    val dirty: Boolean,
)

/** Данные формы. Для новой операции clientId = null, для правки — clientId записи. */
data class InvestmentDraft(
    val clientId: String? = null,
    val type: String,
    val security: String,
    val account: String,
    val qty: Double,
    val price: Double,
    val value: Double,
    val data: String,
    val time: String,
)

/** Итог обмена инвестиций с сервером: сколько строк ушло и сколько пришло. */
data class InvestmentSyncReport(
    val pushed: Int = 0,
    val pulled: Int = 0,
)

/** Курсор pull: сначала updated, при равенстве — id. */
data class InvestmentSyncCursor(
    val updated: String,
    val id: String,
)

enum class InvestmentValidation {
    TypeMissing,
    SecurityMissing,
    AccountMissing,
    QuantityInvalid,
    PriceInvalid,
    ValueInvalid,
    DateInvalid,
    TimeInvalid,
}

private val TIME_PATTERN = Regex("""^([01][0-9]|2[0-3]):[0-5][0-9]$""")

/** Доменная проверка черновика. Неизвестный TYPE не запрещён: сохраняется как есть. */
fun InvestmentDraft.validate(): InvestmentValidation? {
    if (type.isBlank()) return InvestmentValidation.TypeMissing
    if (security.isBlank()) return InvestmentValidation.SecurityMissing
    if (account.isBlank()) return InvestmentValidation.AccountMissing
    if (!value.isFinite() || value <= 0.0) return InvestmentValidation.ValueInvalid
    if (type.equals("buy", ignoreCase = true) || type.equals("sell", ignoreCase = true)) {
        if (!qty.isFinite() || qty <= 0.0) return InvestmentValidation.QuantityInvalid
        if (!price.isFinite() || price <= 0.0) return InvestmentValidation.PriceInvalid
    }
    try {
        LocalDate.parse(data)
    } catch (_: DateTimeParseException) {
        return InvestmentValidation.DateInvalid
    }
    if (!TIME_PATTERN.matches(time)) return InvestmentValidation.TimeInvalid
    return null
}

/** Результат сохранения операции в домене. */
sealed interface InvestmentSaveResult {
    data object Ok : InvestmentSaveResult
    data class Invalid(val error: InvestmentValidation) : InvestmentSaveResult
    data class Failed(val error: AppError) : InvestmentSaveResult
}
