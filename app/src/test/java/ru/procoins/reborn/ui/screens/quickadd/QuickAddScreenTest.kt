package ru.procoins.reborn.ui.screens.quickadd

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.AccountRowUi
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.IncomeSourceUi
import ru.procoins.reborn.ui.model.QuickAddBoardUi
import ru.procoins.reborn.ui.model.UiText

/**
 * Быстрый ввод: Loading/Content/Error, пустая доска, три секции, единые плитки
 * (4 колонки, один размер), подсказка, выбор счёта/«Отмена», тапы и drag.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class QuickAddScreenTest : ComposeTestBase() {

    private val board = QuickAddBoardUi(
        accounts = listOf(
            AccountRowUi(
                id = "a1",
                name = "Карта",
                color = "",
                icon = "",
                balance = 1_500.0,
                currency = "RUB",
            ),
        ),
        incomes = listOf(
            IncomeSourceUi(id = "i1", name = "Зарплата", color = "", amount = 50_000.0),
        ),
        cells = listOf(
            BudgetRowUi(
                categoryId = "c1",
                name = "Продукты",
                color = "",
                plan = 10_000.0,
                fact = 4_200.0,
                remaining = 5_800.0,
                progress = 0.42f,
                overspent = false,
            ),
        ),
    )

    private fun content(
        state: QuickAddUiState,
        onEvent: (QuickAddUiEvent) -> Unit = {},
    ) {
        setContent {
            QuickAddContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = onEvent,
            )
        }
    }

    @Test
    fun loadingShowsIndicator() {
        content(QuickAddUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText("ProCoins 2").assertIsDisplayed()
    }

    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<QuickAddUiEvent>()
        content(
            state = QuickAddUiState.Error(UiText.Res(R.string.error_network)),
            onEvent = { events += it },
        )
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<QuickAddUiEvent>(QuickAddUiEvent.Retry), events)
    }

    @Test
    fun emptyBoardShowsEmptyHint() {
        content(QuickAddUiState.Content(QuickAddBoardUi(emptyList(), emptyList(), emptyList())))
        compose.onNodeWithText(text(R.string.quickadd_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_empty_hint)).assertIsDisplayed()
    }

    @Test
    fun boardShowsThreeSectionsWithoutCountersAndWithValues() {
        content(QuickAddUiState.Content(board))
        compose.onNodeWithText(text(R.string.quickadd_block_incomes)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_block_accounts)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_block_expenses)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_cancel)).assertDoesNotExist()
        compose.onNodeWithContentDescription(
            text(R.string.quickadd_coin_income_cd, "Зарплата", Money.format(50_000.0)),
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription(
            text(R.string.quickadd_coin_account_cd, "Карта", Money.format(1_500.0)),
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription(
            text(
                R.string.quickadd_tile_expense_budget_cd,
                "Продукты",
                Money.format(4_200.0),
                Money.format(10_000.0),
                42,
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun accountPagerShowsPageIndicatorForMoreThanOnePage() {
        val accounts = (1..5).map {
            AccountRowUi("a$it", "Счёт $it", "", "", 1_000.0 * it, "RUB")
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(accounts = accounts, incomes = emptyList(), cells = emptyList()),
            ),
        )
        compose.onNodeWithTag("quickadd_account_a1").assertIsDisplayed()
        compose.onNodeWithContentDescription(
            text(
                R.string.paged_row_description,
                text(R.string.quickadd_block_accounts),
                1,
                2,
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun expensePagerShowsPageIndicatorAndEightTilesPerPage() {
        val cells = (1..9).map {
            BudgetRowUi("c$it", "Статья $it", "", 1_000.0, 100.0, 900.0, 0.1f, false)
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(accounts = emptyList(), incomes = emptyList(), cells = cells),
            ),
        )
        compose.onNodeWithTag("quickadd_expense_c8").assertIsDisplayed()
        compose.onNodeWithContentDescription(
            text(
                R.string.paged_row_description,
                text(R.string.quickadd_block_expenses),
                1,
                2,
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun emptyAccountsAndExpensesKeepHeadersAndShowOwnHints() {
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(
                    accounts = emptyList(),
                    incomes = board.incomes,
                    cells = emptyList(),
                ),
            ),
        )
        compose.onNodeWithText(text(R.string.quickadd_block_accounts)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_block_expenses)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_empty_accounts)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_empty_expenses)).assertIsDisplayed()
    }

    @Test
    fun emptyIncomesKeepHeaderAndShowOwnHint() {
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(
                    accounts = board.accounts,
                    incomes = emptyList(),
                    cells = board.cells,
                ),
            ),
        )
        compose.onNodeWithText(text(R.string.quickadd_block_incomes)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_empty_incomes)).assertIsDisplayed()
    }

    @Test
    fun overspentCellShowsPlusOverspendInError() {
        val cell = board.cells.single().copy(
            plan = 1_000.0,
            fact = 1_600.0,
            remaining = -600.0,
            progress = 1.6f,
            overspent = true,
        )
        content(QuickAddUiState.Content(board.copy(cells = listOf(cell))))
        compose.onNodeWithTag("quickadd_expense_c1").assertIsDisplayed()
        compose.onNodeWithContentDescription(
            text(
                R.string.quickadd_tile_expense_over_budget_cd,
                cell.name,
                Money.format(1_600.0),
                Money.format(600.0),
                Money.format(1_000.0),
                160,
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun expenseWithoutBudgetKeepsPlainDescription() {
        val cell = board.cells.single().copy(
            plan = 0.0,
            remaining = 0.0,
            progress = 0f,
        )
        content(QuickAddUiState.Content(board.copy(cells = listOf(cell))))
        compose.onNodeWithContentDescription(
            text(R.string.quickadd_tile_expense_cd, cell.name, Money.format(4_200.0)),
        ).assertIsDisplayed()
    }

    @Test
    fun tappingIncomeEmitsTapIncomeEvent() {
        val events = mutableListOf<QuickAddUiEvent>()
        content(QuickAddUiState.Content(board), onEvent = { events += it })
        compose.onNodeWithContentDescription(
            text(R.string.quickadd_coin_income_cd, "Зарплата", Money.format(50_000.0)),
        ).performClick()
        assertEquals(listOf<QuickAddUiEvent>(QuickAddUiEvent.TapIncome("i1")), events)
    }

    @Test
    fun tappingExpenseEmitsTapExpenseEvent() {
        val events = mutableListOf<QuickAddUiEvent>()
        content(QuickAddUiState.Content(board), onEvent = { events += it })
        compose.onNodeWithContentDescription(
            text(
                R.string.quickadd_tile_expense_budget_cd,
                "Продукты",
                Money.format(4_200.0),
                Money.format(10_000.0),
                42,
            ),
        ).performClick()
        assertEquals(listOf<QuickAddUiEvent>(QuickAddUiEvent.TapExpense("c1")), events)
    }

    @Test
    fun tappingAccountEmitsOpenAccountEvent() {
        val events = mutableListOf<QuickAddUiEvent>()
        content(QuickAddUiState.Content(board), onEvent = { events += it })
        compose.onNodeWithContentDescription(
            text(R.string.quickadd_coin_account_cd, "Карта", Money.format(1_500.0)),
        ).performClick()
        assertEquals(listOf<QuickAddUiEvent>(QuickAddUiEvent.OpenAccount("a1")), events)
    }

    @Test
    fun selectedAccountShowsHintAndCancelEmitsEvent() {
        val events = mutableListOf<QuickAddUiEvent>()
        content(
            QuickAddUiState.Content(board.copy(selectedAccountId = "a1")),
            onEvent = { events += it },
        )
        compose.onNodeWithText(text(R.string.quickadd_selected_account, "Карта"))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        assertEquals(listOf<QuickAddUiEvent>(QuickAddUiEvent.CancelSelection), events)
    }

    @Test
    fun tilesAreFourEqualColumnsOfOneSize() {
        val accounts = (1..4).map {
            AccountRowUi("a$it", "Счёт $it", "", "", 1_000.0 * it, "RUB")
        }
        val cells = (1..4).map {
            BudgetRowUi("c$it", "Статья $it", "", 1_000.0, 100.0, 900.0, 0.1f, false)
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(accounts = accounts, incomes = emptyList(), cells = cells),
            ),
        )
        val accountBounds = (1..4).map {
            compose.onNodeWithTag("quickadd_account_a$it").fetchSemanticsNode().boundsInRoot
        }
        val first = accountBounds.first()
        accountBounds.forEach { bounds ->
            // Сетка weight делит ширину в пикселях: остаток в 1 px уходит крайней колонке.
            assertEquals(first.width, bounds.width, WIDTH_EPSILON)
            assertEquals(first.height, bounds.height, HEIGHT_EPSILON)
            assertEquals(first.top, bounds.top, HEIGHT_EPSILON)
        }
        assertEquals(4, accountBounds.map { it.left }.distinct().size)
        val expense = compose.onNodeWithTag("quickadd_expense_c1").fetchSemanticsNode().boundsInRoot
        assertEquals(first.width, expense.width, WIDTH_EPSILON)
        assertEquals(first.height, expense.height, HEIGHT_EPSILON)
    }

    @Test
    fun dragIncomeToAccountEmitsQuickAddPair() {
        val events = mutableListOf<QuickAddUiEvent>()
        content(QuickAddUiState.Content(board), onEvent = { events += it })
        val income = compose.onNodeWithTag("quickadd_income_i1").fetchSemanticsNode().boundsInRoot
        val account = compose.onNodeWithTag("quickadd_account_a1").fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput {
            down(income.center)
            advanceEventTime(LONG_PRESS_MILLIS)
            moveTo(account.center)
            advanceEventTime(FRAME_MILLIS)
            up()
        }
        compose.waitForIdle()
        assertEquals(
            listOf<QuickAddUiEvent>(QuickAddUiEvent.QuickAdd("i1", "a1")),
            events,
        )
    }

    private companion object {
        const val WIDTH_EPSILON = 1.5f
        const val HEIGHT_EPSILON = 0.5f
        const val LONG_PRESS_MILLIS = 700L
        const val FRAME_MILLIS = 50L
    }
}
