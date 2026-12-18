package ru.procoins.reborn.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.ui.ComposeTestBase
import java.time.LocalDate

/** Диалоги: подтверждение, календарь одной даты и выбор диапазона. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w411dp-h1000dp-xxhdpi")
class DialogsTest : ComposeTestBase() {

    @Test
    fun confirmDialogShowsTextsAndEmitsConfirmAndDismiss() {
        var confirms = 0
        var dismisses = 0
        setContent {
            AppConfirmDialog(
                title = "Удалить операцию?",
                message = "Запись исчезнет",
                confirmLabel = "Удалить",
                onConfirm = { confirms++ },
                onDismiss = { dismisses++ },
            )
        }
        compose.onNodeWithText("Удалить операцию?").assertIsDisplayed()
        compose.onNodeWithText("Запись исчезнет").assertIsDisplayed()
        compose.onNodeWithText("Удалить").performClick()
        compose.onNodeWithText("Отмена").performClick()
        assertEquals(1, confirms)
        assertEquals(1, dismisses)
    }

    @Test
    fun datePickerEmitsSelectedDay() {
        var selected: LocalDate? = null
        setContent {
            AppDatePickerDialog(
                initialDate = LocalDate.of(2026, 3, 10),
                onDateSelected = { selected = it },
                onDismiss = {},
            )
        }
        compose.waitForIdle()
        compose.onNodeWithText("March 15, 2026", substring = true).performClick()
        compose.waitForIdle()
        assertEquals(LocalDate.of(2026, 3, 15), selected)
    }

    @Test
    fun dateRangePickerEmitsSelectedRange() {
        var range: Pair<LocalDate, LocalDate>? = null
        setContent {
            AppDateRangePickerDialog(
                initialFrom = LocalDate.of(2026, 3, 1),
                initialTo = LocalDate.of(2026, 3, 5),
                onDismiss = {},
                onConfirm = { from, to -> range = from to to },
            )
        }
        compose.waitForIdle()
        compose.onNodeWithText("March 10, 2026", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("March 20, 2026", substring = true).performClick()
        compose.waitForIdle()
        assertEquals(LocalDate.of(2026, 3, 10) to LocalDate.of(2026, 3, 20), range)
    }

    @Test
    fun dateRangePickerWithoutChangesDoesNotConfirm() {
        var range: Pair<LocalDate, LocalDate>? = null
        setContent {
            AppDateRangePickerDialog(
                initialFrom = LocalDate.of(2026, 3, 1),
                initialTo = LocalDate.of(2026, 3, 5),
                onDismiss = {},
                onConfirm = { from, to -> range = from to to },
            )
        }
        compose.waitForIdle()
        assertNull(range)
    }
}