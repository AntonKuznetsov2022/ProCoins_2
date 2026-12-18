package ru.procoins.reborn.ui.format

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.ui.ComposeTestBase
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Локализованные подписи дат из ресурсов: месяц, день и статус синхронизации. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class FormattersComposeTest : ComposeTestBase() {

    @Test
    fun `заголовки месяцев и дней строятся из ресурсов`() {
        val full = strings(R.array.months_full)
        val short = strings(R.array.months_short)
        val genitive = strings(R.array.months_genitive)
        setContent {
            Column {
                Text(monthTitle(MonthKey("2026-12")))
                Text(monthShort(MonthKey("2026-12")))
                Text(dayTitle("2026-12-05"))
                Text(dayTitle("bad"))
            }
        }

        compose.onNodeWithText(text(R.string.month_title, full[11], 2026)).assertIsDisplayed()
        compose.onNodeWithText(short[11]).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.day_title, 5, genitive[11])).assertIsDisplayed()
        compose.onNodeWithText("bad").assertIsDisplayed()
    }

    @Test
    fun `статус синхронизации показывает никогда и дату`() {
        val pattern = text(R.string.date_time_format_pattern)
        val epoch = 1_761_303_600_000L
        val formatted = Instant.ofEpochMilli(epoch)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern(pattern))
        setContent {
            Column {
                Text(syncStatus(null))
                Text(syncStatus(0L))
                Text(syncStatus(epoch))
            }
        }

        assertEquals(2, compose.onAllNodesWithText(text(R.string.sync_never)).fetchSemanticsNodes().size)
        compose.onNodeWithText(formatted).assertIsDisplayed()
    }
}
