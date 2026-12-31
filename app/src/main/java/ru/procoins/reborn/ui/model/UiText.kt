package ru.procoins.reborn.ui.model

import android.content.Context
import androidx.annotation.StringRes
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.InvestmentValidation
import ru.procoins.reborn.domain.model.PinError
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.model.TransactionValidation
import ru.procoins.reborn.ui.format.quotaMoment
import java.time.Instant

/**
 * Текст, который выбирает ViewModel, но получает ресурс UI-слой.
 * Единственный способ показать что-то пользователю из ViewModel — без Context и без строк.
 */
sealed interface UiText {

    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
}

fun UiText.resolve(context: Context): String = when (this) {
    is UiText.Res -> context.getString(id, *args.toTypedArray())
}

/** Единственный маппер доменных ошибок в тексты — без «сырых» сообщений сервера. */
fun AppError.toUiText(): UiText = when (this) {
    AppError.SessionExpired -> UiText.Res(R.string.error_session_expired)
    AppError.Network -> UiText.Res(R.string.error_network)
    AppError.InvalidCredentials -> UiText.Res(R.string.error_invalid_credentials)
    AppError.EmailRequired -> UiText.Res(R.string.register_error_email_empty)
    AppError.InvalidEmail -> UiText.Res(R.string.register_error_email_invalid)
    AppError.EmailTaken -> UiText.Res(R.string.register_error_email_taken)
    AppError.PasswordTooShort -> UiText.Res(R.string.register_error_password_short)
    AppError.PasswordsMismatch -> UiText.Res(R.string.register_error_password_mismatch)
    AppError.RateLimited -> UiText.Res(R.string.error_rate_limited)
    is AppError.Server -> UiText.Res(R.string.error_server)
    is AppError.MalformedResponse -> UiText.Res(R.string.error_malformed)
    AppError.NotFound -> UiText.Res(R.string.error_receipt_not_found)
    AppError.Conflict -> UiText.Res(R.string.error_conflict)
    is AppError.ReceiptQuotaExceeded -> UiText.Res(
        R.string.error_receipt_quota,
        listOf(limit, quotaMoment(Instant.ofEpochMilli(resetsAt))),
    )
    is AppError.Unexpected -> UiText.Res(R.string.error_unexpected)
}

fun InvestmentValidation.toUiText(): UiText = when (this) {
    InvestmentValidation.TypeMissing -> UiText.Res(R.string.invest_error_type)
    InvestmentValidation.SecurityMissing -> UiText.Res(R.string.invest_error_security)
    InvestmentValidation.AccountMissing -> UiText.Res(R.string.invest_error_account)
    InvestmentValidation.QuantityInvalid -> UiText.Res(R.string.invest_error_qty)
    InvestmentValidation.PriceInvalid -> UiText.Res(R.string.invest_error_price)
    InvestmentValidation.ValueInvalid -> UiText.Res(R.string.invest_error_value)
    InvestmentValidation.DateInvalid -> UiText.Res(R.string.invest_error_date)
    InvestmentValidation.TimeInvalid -> UiText.Res(R.string.invest_error_time)
}

fun TransactionValidation.toUiText(): UiText = when (this) {
    TransactionValidation.AmountInvalid -> UiText.Res(R.string.edit_error_amount)
    TransactionValidation.CategoryMissing -> UiText.Res(R.string.edit_error_category)
    TransactionValidation.AccountMissing -> UiText.Res(R.string.edit_error_account)
    TransactionValidation.DateInvalid -> UiText.Res(R.string.edit_error_date)
    TransactionValidation.DestinationMissing -> UiText.Res(R.string.edit_error_destination)
    TransactionValidation.SameAccount -> UiText.Res(R.string.edit_error_same_account)
    TransactionValidation.DescriptionTooLong -> UiText.Res(R.string.edit_error_description)
}

/** Ошибки кода доступа — один маппер для диалога настройки, экрана блокировки и snackbar. */
fun PinError.toUiText(): UiText = when (this) {
    PinError.TooShort -> UiText.Res(R.string.settings_pin_error_short)
    PinError.Mismatch -> UiText.Res(R.string.settings_pin_error_mismatch)
    PinError.Wrong -> UiText.Res(R.string.settings_pin_error_wrong)
}

/**
 * Отчёт синхронизации: дашборд, список операций и настройки показывают его одинаково —
 * предупреждения добавляют третий аргумент, а не новый формат строки.
 */
fun SyncReport.toUiText(): UiText = if (warnings > 0) {
    UiText.Res(R.string.sync_report_warnings, listOf(pushed, pulled, warnings))
} else {
    UiText.Res(R.string.sync_report, listOf(pushed, pulled))
}

/** Итог синка целиком: успех отдаёт отчёт, сбой — доменную ошибку. Текст выбирает один маппер. */
fun ApiResult<SyncReport>.toUiText(): UiText = when (this) {
    is ApiResult.Ok -> value.toUiText()
    is ApiResult.Failure -> error.toUiText()
}
