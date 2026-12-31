package ru.procoins.reborn.ui.screens.transactions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.DayGroupUi
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.calendarMonth
import ru.procoins.reborn.ui.uiRow

/** Операции: Loading/Error/Content, пустой месяц, поиск, фильтры, шторка и удаление. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class TransactionsScreenTest : ComposeTestBase() {

    private val month = MonthKey("2026-10")

    private fun content(
        state: TransactionsUiState,
        events: MutableList<TransactionsUiEvent> = mutableListOf(),
        onEditTransaction: (String) -> Unit = {},
        onEditSplit: (String) -> Unit = {},
    ) {
        setContent {
            TransactionsContent(
                state = state,
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onEvent = { events += it },
                onEditTransaction = onEditTransaction,
                onEditSplit = onEditSplit,
            )
        }
    }

    private fun emptyContent(
        query: String = "",
        filter: TransactionsFilter = TransactionsFilter.All,
        accountFilterName: String? = null,
        viewMode: TransactionsViewMode = TransactionsViewMode.List,
        selectedDate: String? = null,
    ) = TransactionsUiState.Content(
        month = month,
        groups = emptyList(),
        query = query,
        filter = filter,
        accountFilterName = accountFilterName,
        viewMode = viewMode,
        selectedDate = selectedDate,
    )

    private val day = DayGroupUi(
        date = "2026-10-24",
        income = 0.0,
        expense = 100.0,
        rows = listOf(uiRow()),
    )

    private fun filledContent(
        viewMode: TransactionsViewMode = TransactionsViewMode.List,
        selectedDate: String? = null,
    ) = emptyContent(viewMode = viewMode, selectedDate = selectedDate).copy(
        groups = listOf(day),
    )

    @Test
    fun loadingShowsIndicator() {
        content(TransactionsUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText("GoPinkMoney").assertIsDisplayed()
    }

    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<TransactionsUiEvent>()
        content(TransactionsUiState.Error(UiText.Res(R.string.error_network)), events)
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<TransactionsUiEvent>(TransactionsUiEvent.Retry), events)
    }

    @Test
    fun emptyMonthShowsSubtitleSearchFiltersAndHint() {
        content(emptyContent())
        compose.onNodeWithText("GoPinkMoney").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transactions_search_hint)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transactions_filter_all)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transactions_filter_expense)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transactions_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transactions_empty_hint)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.transactions_view_calendar)).assertIsDisplayed()
    }

    @Test
    fun searchFilterAndViewToggleEmitEvents() {
        val events = mutableListOf<TransactionsUiEvent>()
        content(emptyContent(), events)
        compose.onNodeWithTag("field_search").performTextInput("кофе")
        assertEquals(TransactionsUiEvent.QueryChanged("кофе"), events.last())
        compose.onNodeWithText(text(R.string.transactions_filter_expense)).performClick()
        assertEquals(TransactionsUiEvent.FilterChanged(TransactionsFilter.Expense), events.last())
        compose.onNodeWithTag("action_toggle_view").performClick()
        assertEquals(TransactionsUiEvent.ToggleViewMode, events.last())
    }

    @Test
    fun accountFilterChipCanBeCleared() {
        val events = mutableListOf<TransactionsUiEvent>()
        content(emptyContent(accountFilterName = "Карта"), events)
        compose.onNodeWithText(text(R.string.transactions_account_filter, "Карта")).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.transactions_account_filter_clear)).performClick()
        assertEquals(TransactionsUiEvent.ClearAccountFilter, events.last())
    }

    @Test
    fun calendarModeShowsToggleListAndSelectedDaySheet() {
        content(filledContent(viewMode = TransactionsViewMode.Calendar, selectedDate = "2026-10-24"))
        compose.onNodeWithContentDescription(text(R.string.transactions_view_list)).assertExists()
        compose.onNodeWithText(strings(R.array.calendar_weekdays)[0]).assertExists()
        compose.waitForIdle()
        compose.onNodeWithText("24 октября").assertExists()
        compose.onNodeWithText("Кофе").assertExists()
    }

    @Test
    fun calendarLargeDayUsesCompactCaptionText() {
        val largeDay = day.copy(date = "2026-10-24", income = 189_000.0, expense = 0.0)
        val groups = listOf(largeDay)
        content(
            emptyContent(viewMode = TransactionsViewMode.Calendar).copy(
                groups = groups,
                calendar = calendarMonth(month, groups),
            )
        )
        compose.waitForIdle()
        compose.onNodeWithContentDescription(
            text(R.string.calendar_day_description, "24 октября", "189\u200aтыс₽", "0 ₽")
        ).assertExists()
    }

    @Test
    fun calendarEmptyDaySheetShowsNoOperationsHint() {
        content(emptyContent(viewMode = TransactionsViewMode.Calendar, selectedDate = "2026-10-24"))
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.transactions_calendar_day_empty)).assertExists()
        compose.onNodeWithText("24 октября").assertExists()
    }

    @Test
    fun rowClickOpensSheetAndEditEmitsTransactionId() {
        val edits = mutableListOf<String>()
        content(filledContent(), onEditTransaction = { edits += it })
        compose.onNodeWithText(text(R.string.transactions_day_total, "−100 ₽")).assertIsDisplayed()
        compose.onNodeWithTag("transaction_row_1").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.action_edit).uppercase()).assertExists()
        compose.onNodeWithText(text(R.string.transaction_copy).uppercase()).assertExists()
        compose.onNodeWithText(text(R.string.action_delete).uppercase()).assertExists()
        compose.onNodeWithText(text(R.string.action_edit).uppercase()).performClick()
        assertEquals(listOf("1"), edits)
    }

    @Test
    fun rowSheetDeleteAsksForConfirmationAndEmitsDelete() {
        val events = mutableListOf<TransactionsUiEvent>()
        content(filledContent(), events)
        compose.onNodeWithTag("transaction_row_1").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.action_delete).uppercase()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.transaction_delete_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transaction_delete_message)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_delete)).performClick()
        assertEquals(TransactionsUiEvent.Delete("1"), events.last())
    }
}