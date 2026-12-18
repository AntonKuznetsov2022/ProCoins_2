package ru.procoins.reborn.ui.model

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.SyncReport

/** Один текст отчёта синка на все экраны с кнопкой «синхронизировать»: дашборд, операции, настройки. */
class SyncReportTextTest {

    @Test
    fun `clean sync shows pushed and pulled`() {
        assertEquals(
            UiText.Res(R.string.sync_report, listOf(3, 7)),
            report(pushed = 3, pulled = 7, warnings = 0).toUiText(),
        )
    }

    @Test
    fun `sync with warnings adds the warning count`() {
        assertEquals(
            UiText.Res(R.string.sync_report_warnings, listOf(3, 7, 2)),
            report(pushed = 3, pulled = 7, warnings = 2).toUiText(),
        )
    }

    @Test
    fun `failed sync shows the domain error text`() {
        val failure: ApiResult<SyncReport> = ApiResult.Failure(AppError.Network)
        assertEquals(UiText.Res(R.string.error_network), failure.toUiText())
    }

    private fun report(pushed: Int, pulled: Int, warnings: Int) =
        SyncReport(pushed = pushed, pulled = pulled, warnings = warnings, at = 0L)
}
