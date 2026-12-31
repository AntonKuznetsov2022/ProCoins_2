package ru.procoins.reborn.ui.screens.analytics

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AnalyticsSnapshot
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.CategorySlice
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.MonthPoint
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText

/** Аналитика: Loading/Error/Content, пустые подсказки, период, график и структура. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w411dp-h1000dp-xxhdpi")
class AnalyticsScreenTest : ComposeTestBase() {

    private val emptySnapshot = AnalyticsSnapshot(
        months = emptyList(),
        structure = emptyList(),
        totalIncome = 0.0,
        totalExpense = 0.0,
        averageExpensePerDay = 0.0,
        operationCount = 0,
    )

    private val emptyContent = AnalyticsUiState.Content(
        period = AnalyticsPeriod.Quarter,
        range = AnalyticsPeriod.Quarter.rangeIn(2026),
        snapshot = emptySnapshot,
    )

    private val filledSnapshot = emptySnapshot.copy(
        months = listOf(
            MonthPoint(MonthKey("2026-09"), 120_000.0, 74_000.0),
            MonthPoint(MonthKey("2026-10"), 130_000.0, 81_000.0),
        ),
        structure = listOf(
            CategorySlice("c1", "Продукты", "", 44_000.0, 0.54f),
            CategorySlice("c2", null, "", 18_000.0, 0.22f),
        ),
        totalIncome = 250_000.0,
        totalExpense = 155_000.0,
    )

    private fun content(
        state: AnalyticsUiState,
        events: MutableList<AnalyticsUiEvent> = mutableListOf(),
    ) {
        setContent {
            AnalyticsContent(
                state = state,
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onEvent = { events += it },
            )
        }
    }

    @Test
    fun loadingShowsIndicator() {
        content(AnalyticsUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText("GoPinkMoney").assertIsDisplayed()
    }

    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<AnalyticsUiEvent>()
        content(
            state = AnalyticsUiState.Error(UiText.Res(R.string.error_network)),
            events = events,
        )
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<AnalyticsUiEvent>(AnalyticsUiEvent.Retry), events)
    }

    @Test
    fun contentShowsRangeChipsAndEmptyHints() {
        content(emptyContent)
        compose.onNodeWithText("1 января 2026 — 31 марта 2026").assertIsDisplayed()
        compose.onNodeWithText("3 мес").assertIsDisplayed()
        compose.onNodeWithText("6 мес").assertIsDisplayed()
        compose.onNodeWithText("9 мес").assertIsDisplayed()
        compose.onNodeWithText("Год").assertIsDisplayed()
        compose.onNodeWithContentDescription("Свой период").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.analytics_not_enough_data)).assertIsDisplayed()
        compose.onNodeWithText("СТРУКТУРА РАСХОДОВ").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.analytics_no_expenses)).assertIsDisplayed()
    }

    @Test
    fun selectingPeriodEmitsPeriodSelected() {
        val events = mutableListOf<AnalyticsUiEvent>()
        content(emptyContent, events)
        compose.onNodeWithTag("period_year").performClick()
        assertEquals(listOf<AnalyticsUiEvent>(AnalyticsUiEvent.PeriodSelected(AnalyticsPeriod.Year)), events)
    }

    @Test
    fun contentWithDataShowsMonthsTotalsAndStructure() {
        content(emptyContent.copy(snapshot = filledSnapshot))
        compose.onNodeWithText("сен").assertIsDisplayed()
        compose.onNodeWithText("окт").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(Money.format(250_000.0)))
        compose.onNodeWithText(Money.format(250_000.0)).assertExists()
        compose.onNodeWithText(Money.format(155_000.0)).assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Продукты"))
        compose.onNodeWithText("Продукты").assertExists()
        compose.onNodeWithText(text(R.string.analytics_share, Money.format(44_000.0), 54)).assertExists()
        compose.onNodeWithText(text(R.string.transaction_uncategorized)).assertExists()
    }

    @Test
    fun customPeriodPicksRangeAndEmitsRangeSelected() {
        val events = mutableListOf<AnalyticsUiEvent>()
        val content = emptyContent.copy(
            period = null,
            range = AnalyticsRange(
                from = java.time.LocalDate.of(2026, 2, 1),
                to = java.time.LocalDate.of(2026, 2, 10),
            ),
        )
        content(content, events)
        compose.onNodeWithContentDescription("Свой период").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("February 15, 2026", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("February 20, 2026", substring = true).performClick()
        compose.waitForIdle()
        assertEquals(
            listOf<AnalyticsUiEvent>(
                AnalyticsUiEvent.RangeSelected(
                    java.time.LocalDate.of(2026, 2, 15),
                    java.time.LocalDate.of(2026, 2, 20),
                ),
            ),
            events,
        )
    }
}