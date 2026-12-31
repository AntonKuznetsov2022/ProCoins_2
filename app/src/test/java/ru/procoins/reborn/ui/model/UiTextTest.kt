package ru.procoins.reborn.ui.model

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.PinError
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.model.TransactionValidation
import ru.procoins.reborn.ui.format.quotaMoment
import java.time.Instant

/** Один маппер ошибок домена в тексты: ни одно сообщение сервера не попадает на экран. */
class UiTextTest {

    @Test
    fun `ошибки приложения переводятся в свои строки`() {
        assertEquals(UiText.Res(R.string.error_session_expired), AppError.SessionExpired.toUiText())
        assertEquals(UiText.Res(R.string.error_network), AppError.Network.toUiText())
        assertEquals(UiText.Res(R.string.error_server), AppError.Server("пятьсот").toUiText())
        assertEquals(UiText.Res(R.string.error_malformed), AppError.MalformedResponse("мусор").toUiText())
        assertEquals(UiText.Res(R.string.error_receipt_not_found), AppError.NotFound.toUiText())
        assertEquals(UiText.Res(R.string.error_conflict), AppError.Conflict.toUiText())
        assertEquals(UiText.Res(R.string.error_unexpected), AppError.Unexpected("сбой").toUiText())
    }

    @Test
    fun `исчерпание квоты показывает лимит и момент сброса по Москве`() {
        val resetsAt = Instant.parse("2026-10-26T21:00:00Z").toEpochMilli()
        val error = AppError.ReceiptQuotaExceeded(limit = 15, resetsAt = resetsAt)

        assertEquals(
            UiText.Res(
                R.string.error_receipt_quota,
                listOf(15, quotaMoment(Instant.ofEpochMilli(resetsAt))),
            ),
            error.toUiText(),
        )
    }

    @Test
    fun `ошибки валидации операции переводятся в тексты формы`() {
        assertEquals(UiText.Res(R.string.edit_error_amount), TransactionValidation.AmountInvalid.toUiText())
        assertEquals(UiText.Res(R.string.edit_error_category), TransactionValidation.CategoryMissing.toUiText())
        assertEquals(UiText.Res(R.string.edit_error_account), TransactionValidation.AccountMissing.toUiText())
        assertEquals(UiText.Res(R.string.edit_error_date), TransactionValidation.DateInvalid.toUiText())
        assertEquals(
            UiText.Res(R.string.edit_error_destination),
            TransactionValidation.DestinationMissing.toUiText(),
        )
        assertEquals(
            UiText.Res(R.string.edit_error_same_account),
            TransactionValidation.SameAccount.toUiText(),
        )
        assertEquals(
            UiText.Res(R.string.edit_error_description),
            TransactionValidation.DescriptionTooLong.toUiText(),
        )
    }

    @Test
    fun `ошибки кода доступа переводятся в тексты`() {
        assertEquals(UiText.Res(R.string.settings_pin_error_short), PinError.TooShort.toUiText())
        assertEquals(UiText.Res(R.string.settings_pin_error_mismatch), PinError.Mismatch.toUiText())
        assertEquals(UiText.Res(R.string.settings_pin_error_wrong), PinError.Wrong.toUiText())
    }

    @Test
    fun `итог синхронизации берет текст из результата`() {
        assertEquals(
            UiText.Res(R.string.sync_report, listOf(1, 2)),
            ApiResult.Ok(SyncReport(1, 2, 0, 0L)).toUiText(),
        )
        assertEquals(
            UiText.Res(R.string.error_network),
            ApiResult.Failure(AppError.Network).toUiText(),
        )
    }
}
