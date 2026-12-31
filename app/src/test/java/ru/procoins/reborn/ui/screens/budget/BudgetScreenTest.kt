package ru.procoins.reborn.ui.screens.budget

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.BudgetAlert
import ru.procoins.reborn.domain.model.BudgetLimit
import ru.procoins.reborn.domain.model.BudgetMonthOverview
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class BudgetScreenTest : ComposeTestBase() {

    private fun content(
        state: BudgetUiState,
        events: MutableList<BudgetUiEvent> = mutableListOf(),
    ) {
        setContent {
            BudgetContent(state = state, onEvent = { events += it })
        }
    }

    @Test
    fun loadingShowsIndicatorAndBrand() {
        content(BudgetUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText("GoPinkMoney").assertIsDisplayed()
    }

    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<BudgetUiEvent>()
        content(
            state = BudgetUiState.Error(UiText.Res(R.string.error_network)),
            events = events,
        )
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<BudgetUiEvent>(BudgetUiEvent.Retry), events)
    }

    @Test
    fun contentShowsHeroStatsAlertAndTopLimits() {
        content(BudgetUiState.Content(demoOverview()))

        compose.onNodeWithTag("budget_month_strip").assertIsDisplayed()
        compose.onNodeWithTag("month_item_2026-12").assertIsSelected()
        compose.onNodeWithText("Декабрь").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_left)).assertIsDisplayed()
        compose.onNodeWithText(Money.format(30_520.0)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_of_limit, Money.format(100_000.0))).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_spent, Money.format(69_480.0))).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_per_day)).assertIsDisplayed()
        compose.onNodeWithText(Money.format(1_908.0)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_days_left, 16)).assertIsDisplayed()
        compose.onNodeWithText(
            text(R.string.budget_alert_overspent, "Одежда", Money.format(600.0))
        ).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_limits_title)).assertIsDisplayed()
        compose.onNodeWithText("Продукты").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_percent, 77)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_limit_remaining, Money.format(7_440.0))).assertIsDisplayed()
        compose.onNodeWithText("Кафе").assertExists()
        compose.onNodeWithText("Одежда").assertExists()
        compose.onNodeWithText(text(R.string.budget_limit_overspent, Money.format(-600.0))).assertExists()

        val all = compose.onAllNodesWithText("Все", substring = true).fetchSemanticsNodes()
        assertEquals(0, all.size)
        val create = compose.onAllNodesWithText("Создать бюджет", substring = true).fetchSemanticsNodes()
        assertEquals(0, create.size)
    }

    @Test
    fun contentWithoutLimitsAboveThresholdHidesLimitsSection() {
        content(BudgetUiState.Content(demoOverview().copy(topLimits = emptyList())))
        compose.onNodeWithText(text(R.string.budget_limits_title)).assertDoesNotExist()
    }

    @Test
    fun nearLimitAlertUsesPercentText() {
        val overview = demoOverview(
            alerts = listOf(
                BudgetAlert(
                    categoryId = "c2",
                    name = "Кафе",
                    percent = 82,
                    overspent = false,
                    overrun = 0.0,
                ),
            ),
        )
        content(BudgetUiState.Content(overview))
        compose.onNodeWithText(
            text(R.string.budget_alert_near_limit, "Кафе", 82)
        ).assertIsDisplayed()
    }

    @Test
    fun emptyMonthShowsEmptyContentAndMonthNavigation() {
        val month = MonthKey("2027-01")
        val overview = BudgetMonthOverview(
            month = month,
            limit = 0.0,
            spent = 0.0,
            left = 0.0,
            spentPercent = 0,
            daysLeft = 31,
            daily = 0.0,
            topLimits = emptyList(),
            limitCount = 0,
            alerts = emptyList(),
        )
        val events = mutableListOf<BudgetUiEvent>()
        content(BudgetUiState.Content(overview), events)

        compose.onNodeWithTag("month_item_2027-01").assertIsSelected()
        compose.onNodeWithText("Январь").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_empty_title, "января")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_empty_hint)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.budget_limits_title)).assertDoesNotExist()
        compose.onAllNodesWithText("Создать бюджет", substring = true).fetchSemanticsNodes().let {
            assertEquals(0, it.size)
        }

        compose.onNodeWithTag("month_item_2026-12").performClick()
        assertEquals(listOf<BudgetUiEvent>(BudgetUiEvent.MonthSelected(MonthKey("2026-12"))), events)
    }

    @Test
    fun swipeAcrossContentEmitsMonthEvents() {
        val events = mutableListOf<BudgetUiEvent>()
        content(BudgetUiState.Content(demoOverview()), events)

        compose.onNodeWithTag("budget_hero").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithTag("budget_hero").performTouchInput { swipeRight() }
        compose.waitForIdle()

        assertEquals(
            listOf<BudgetUiEvent>(BudgetUiEvent.NextMonth, BudgetUiEvent.PreviousMonth),
            events,
        )
    }

    private fun demoOverview(
        alerts: List<BudgetAlert> = listOf(
            BudgetAlert(
                categoryId = "c3",
                name = "Одежда",
                percent = 108,
                overspent = true,
                overrun = 600.0,
            ),
        ),
    ) = BudgetMonthOverview(
        month = MonthKey("2026-12"),
        limit = 100_000.0,
        spent = 69_480.0,
        left = 30_520.0,
        spentPercent = 69,
        daysLeft = 16,
        daily = 1_908.0,
        topLimits = listOf(
            BudgetLimit(
                categoryId = "c1",
                name = "Продукты",
                color = "#4ADE80",
                icon = "local_grocery_store",
                plan = 32_000.0,
                fact = 24_560.0,
                remaining = 7_440.0,
                progress = 0.7675f,
                percent = 77,
                overspent = false,
            ),
            BudgetLimit(
                categoryId = "c2",
                name = "Кафе",
                color = "#FB923C",
                icon = "local_cafe",
                plan = 12_000.0,
                fact = 9_840.0,
                remaining = 2_160.0,
                progress = 0.82f,
                percent = 82,
                overspent = false,
            ),
            BudgetLimit(
                categoryId = "c3",
                name = "Одежда",
                color = "#60A5FA",
                icon = "checkroom",
                plan = 8_000.0,
                fact = 8_600.0,
                remaining = -600.0,
                progress = 1.075f,
                percent = 108,
                overspent = true,
            ),
        ),
        limitCount = 8,
        alerts = alerts,
    )
}
