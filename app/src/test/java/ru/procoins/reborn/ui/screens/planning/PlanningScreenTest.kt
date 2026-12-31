package ru.procoins.reborn.ui.screens.planning

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.DebtRowUi
import ru.procoins.reborn.ui.model.TargetRowUi
import ru.procoins.reborn.ui.model.UiText

/** Планы: Loading/Error/Content, пустые подсказки, бюджеты, цели и долги. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class PlanningScreenTest : ComposeTestBase() {

    private fun content(
        state: PlanningUiState,
        onEvent: (PlanningUiEvent) -> Unit = {},
    ) {
        setContent {
            PlanningContent(
                state = state,
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onEvent = onEvent,
            )
        }
    }

    @Test
    fun loadingShowsIndicator() {
        content(PlanningUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText("GoPinkMoney").assertIsDisplayed()
    }

    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<PlanningUiEvent>()
        content(
            state = PlanningUiState.Error(UiText.Res(R.string.error_network)),
            onEvent = { events += it },
        )
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<PlanningUiEvent>(PlanningUiEvent.Retry), events)
    }

    @Test
    fun emptyPlanningShowsAllEmptyHints() {
        content(PlanningUiState.Content(emptyList(), emptyList(), emptyList()))
        compose.onNodeWithText("БЮДЖЕТЫ НА МЕСЯЦ").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.planning_no_budgets)).assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("ДОЛГИ"))
        compose.onNodeWithText("ЦЕЛИ").assertExists()
        compose.onNodeWithText(text(R.string.planning_no_targets)).assertExists()
        compose.onNodeWithText("ДОЛГИ").assertExists()
        compose.onNodeWithText(text(R.string.planning_no_debts)).assertExists()
    }

    @Test
    fun rowsShowBudgetOverspendTargetDoneAndDebts() {
        val state = PlanningUiState.Content(
            budgets = listOf(
                BudgetRowUi("b1", "Продукты", "", 30_000.0, 21_400.0, 8_600.0, 0.71f, false),
                BudgetRowUi("b2", "Кафе", "", 8_000.0, 9_200.0, -1_200.0, 1.15f, true),
            ),
            targets = listOf(
                TargetRowUi("t1", "Отпуск", "", 200_000.0, 74_000.0, 126_000.0, 0.37f, false),
                TargetRowUi("t2", "Подушка", "", 10_000.0, 10_000.0, 0.0, 1f, true),
            ),
            debts = listOf(
                DebtRowUi("d1", "Друг", 50_000.0, 20_000.0, 30_000.0, true),
                DebtRowUi("d2", "Банк", 100_000.0, 10_000.0, 90_000.0, false),
            ),
        )
        content(state)
        compose.onNodeWithTag("budget_b1").assertIsDisplayed()
        compose.onNodeWithText("Продукты").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.planning_progress, Money.format(21_400.0), Money.format(30_000.0))).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.planning_remaining, Money.format(8_600.0))).assertIsDisplayed()
        compose.onNodeWithText("Кафе").assertExists()
        compose.onNodeWithText(text(R.string.planning_overspent, Money.format(1_200.0))).assertExists()

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("target_t1"))
        compose.onNodeWithText("Отпуск").assertExists()
        compose.onNodeWithText(text(R.string.planning_progress, Money.format(74_000.0), Money.format(200_000.0))).assertExists()
        compose.onNodeWithText("Подушка").assertExists()
        compose.onNodeWithText(text(R.string.planning_target_done)).assertExists()

        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("debt_d1"))
        compose.onNodeWithTag("debt_d1").assertExists()
        compose.onNodeWithText("Друг").assertExists()
        compose.onNodeWithText(text(R.string.planning_owed_to_me)).assertExists()
        compose.onNodeWithText(text(R.string.planning_repaid, Money.format(20_000.0))).assertExists()
        compose.onNodeWithText("Банк").assertExists()
        compose.onNodeWithText(text(R.string.planning_i_owe)).assertExists()
    }
}