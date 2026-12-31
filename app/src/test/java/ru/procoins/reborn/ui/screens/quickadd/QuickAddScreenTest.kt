package ru.procoins.reborn.ui.screens.quickadd

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import ru.procoins.reborn.ui.model.QuickAddAddKind
import ru.procoins.reborn.ui.model.QuickAddBoardUi
import ru.procoins.reborn.ui.model.UiText

/**
 * Быстрый ввод: Loading/Content/Error, пустая доска, три секции, плитки
 * (4 колонки; поступления и счета ниже расходов — без пустого слота меты),
 * тапы по плиткам и drag.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class QuickAddScreenTest : ComposeTestBase() {

    private val board = QuickAddBoardUi(
        accounts = listOf(
            AccountRowUi(
                id = "a1",
                name = "Карта",
                icon = null,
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
        onAdd: (QuickAddAddKind) -> Unit = {},
    ) {
        setContent {
            QuickAddContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = onEvent,
                onAdd = onAdd,
            )
        }
    }

    @Test
    fun loadingShowsIndicator() {
        content(QuickAddUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText("GoPinkMoney").assertIsDisplayed()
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
    fun emptyBoardShowsThreeSectionsWithAddTiles() {
        val adds = mutableListOf<QuickAddAddKind>()
        content(
            QuickAddUiState.Content(QuickAddBoardUi(emptyList(), emptyList(), emptyList())),
            onAdd = { adds += it },
        )
        compose.onNodeWithText(text(R.string.quickadd_block_incomes)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_block_accounts)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.quickadd_block_expenses)).assertIsDisplayed()
        compose.onNodeWithTag("quickadd_add_income").assertIsDisplayed()
        compose.onNodeWithTag("quickadd_add_account").performClick()
        compose.onNodeWithTag("quickadd_add_expense").performClick()
        assertEquals(
            listOf(QuickAddAddKind.Account, QuickAddAddKind.Expense),
            adds,
        )
    }

    @Test
    fun addTileHasAccessibleDescription() {
        content(QuickAddUiState.Content(board))
        compose.onNodeWithContentDescription(text(R.string.quickadd_add_income_cd))
            .assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.quickadd_add_account_cd))
            .assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.quickadd_add_expense_cd))
            .assertIsDisplayed()
    }

    @Test
    fun boardShowsThreeSectionsWithoutCountersAndWithValues() {
        content(QuickAddUiState.Content(board))
        compose.onNodeWithText(text(R.string.quickadd_title)).assertDoesNotExist()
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
            AccountRowUi("a$it", "Счёт $it", null, 1_000.0 * it, "RUB")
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
    fun lastAccountPageKeepsExpensesInPlace() {
        val accounts = (1..5).map {
            AccountRowUi("a$it", "Счёт $it", null, 1_000.0 * it, "RUB")
        }
        val cells = (1..4).map {
            BudgetRowUi("c$it", "Статья $it", "", 1_000.0, 100.0, 900.0, 0.1f, false)
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(accounts = accounts, incomes = emptyList(), cells = cells),
            ),
        )
        val expenseTopBefore = compose.onNodeWithTag("quickadd_expense_c1")
            .fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithTag("quickadd_account_a1").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(
            text(
                R.string.paged_row_description,
                text(R.string.quickadd_block_accounts),
                2,
                2,
            ),
        ).assertIsDisplayed()
        val expenseTopAfter = compose.onNodeWithTag("quickadd_expense_c1")
            .fetchSemanticsNode().boundsInRoot.top
        assertEquals(expenseTopBefore, expenseTopAfter, HEIGHT_EPSILON)
    }

    @Test
    fun expensePagerShowsPageIndicatorForManyCells() {
        val cells = (1..17).map {
            BudgetRowUi("c$it", "Статья $it", "", 1_000.0, 100.0, 900.0, 0.1f, false)
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(
                    accounts = board.accounts,
                    incomes = board.incomes,
                    cells = cells,
                ),
            ),
        )
        compose.onNodeWithTag("quickadd_expense_c1").assertIsDisplayed()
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
    @Config(sdk = [35], qualifiers = "w411dp-h640dp-xxhdpi")
    fun lowScreenFitsOneExpenseRowAndPagesTheRest() {
        val cells = (1..5).map {
            BudgetRowUi("c$it", "Статья $it", "", 1_000.0, 100.0, 900.0, 0.1f, false)
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(
                    accounts = board.accounts,
                    incomes = board.incomes,
                    cells = cells,
                ),
            ),
        )
        compose.onNodeWithTag("quickadd_expense_c1").assertIsDisplayed()
        compose.onNodeWithContentDescription(
            text(
                R.string.paged_row_description,
                text(R.string.quickadd_block_expenses),
                1,
                2,
            ),
        ).assertIsDisplayed()
        compose.onNodeWithTag("quickadd_expense_c1").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(
            text(
                R.string.paged_row_description,
                text(R.string.quickadd_block_expenses),
                2,
                2,
            ),
        ).assertIsDisplayed()
        compose.onNodeWithTag("quickadd_expense_c5").assertIsDisplayed()
    }

    @Test
    fun emptyAccountsAndExpensesKeepHeadersAndShowAddTiles() {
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
        compose.onNodeWithTag("quickadd_add_account").assertIsDisplayed()
        compose.onNodeWithTag("quickadd_add_expense").assertIsDisplayed()
    }

    @Test
    fun emptyIncomesKeepHeaderAndShowAddTile() {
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
        compose.onNodeWithTag("quickadd_add_income").assertIsDisplayed()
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
    fun defaultAccountTileShowsStarOnlyOnDefault() {
        val accounts = listOf(
            board.accounts.first(),
            AccountRowUi("a2", "Наличные", null, 300.0, "RUB"),
        )
        content(
            QuickAddUiState.Content(
                board.copy(accounts = accounts),
                defaultAccountId = "a2",
            ),
        )
        compose.onNodeWithTag("quickadd_account_default_a1").assertDoesNotExist()
        compose.onNodeWithTag("quickadd_account_default_a2").assertIsDisplayed()
        compose.onNodeWithContentDescription(
            text(R.string.account_default_badge, "Наличные"),
        ).assertIsDisplayed()
    }

    @Test
    fun accountWithoutDefaultHasNoStar() {
        content(QuickAddUiState.Content(board))
        compose.onNodeWithTag("quickadd_account_default_a1").assertDoesNotExist()
        compose.onNodeWithContentDescription(
            text(R.string.account_default_badge, "Карта"),
        ).assertDoesNotExist()
    }

    @Test
    fun tilesAreFourEqualColumnsWithCompactIncomeAndAccountHeight() {
        val accounts = (1..4).map {
            AccountRowUi("a$it", "Счёт $it", null, 1_000.0 * it, "RUB")
        }
        val incomes = listOf(IncomeSourceUi("i1", "Зарплата", "", 50_000.0))
        val cells = (1..4).map {
            BudgetRowUi("c$it", "Статья $it", "", 1_000.0, 100.0, 900.0, 0.1f, false)
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(accounts = accounts, incomes = incomes, cells = cells),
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
        val income = compose.onNodeWithTag("quickadd_income_i1").fetchSemanticsNode().boundsInRoot
        assertEquals(first.width, income.width, WIDTH_EPSILON)
        assertEquals(first.height, income.height, HEIGHT_EPSILON)
        val expense = compose.onNodeWithTag("quickadd_expense_c1").fetchSemanticsNode().boundsInRoot
        assertEquals(first.width, expense.width, WIDTH_EPSILON)
        // У расходов есть строка меты бюджета; у поступлений и счетов пустого слота нет.
        assertTrue(expense.height > first.height + HEIGHT_EPSILON)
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


    @Test
    fun dragHorizontallyTurnsExpensePageAndDropsOnNewPageTile() {
        val events = mutableListOf<QuickAddUiEvent>()
        val accounts = listOf(AccountRowUi("a1", "Карта", null, 1_500.0, "RUB"))
        val incomes = listOf(IncomeSourceUi("i1", "Зарплата", "", 50_000.0))
        val cells = (1..30).map {
            BudgetRowUi("c$it", "Статья $it", "", 1_000.0, 100.0, 900.0, 0.1f, false)
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(accounts = accounts, incomes = incomes, cells = cells),
            ),
            onEvent = { events += it },
        )
        val rootWidth = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val source = compose.onNodeWithTag("quickadd_account_a1").fetchSemanticsNode().boundsInRoot
        val start = compose.onNodeWithTag("quickadd_expense_c4").fetchSemanticsNode().boundsInRoot
        val shift = rootWidth * DRAG_PAGE_SHARE
        val dropPoint = start.center - Offset(shift, 0f)
        val expenseIds = (1..30).map { "c$it" }
        val before = tileAt(dropPoint, "quickadd_expense_", expenseIds)
        compose.onRoot().performTouchInput {
            down(source.center)
            advanceEventTime(LONG_PRESS_MILLIS)
        }
        compose.mainClock.advanceTimeBy(PAGE_ANIMATION_MILLIS)
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            moveTo(start.center)
            advanceEventTime(FRAME_MILLIS)
        }
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            moveBy(Offset(-shift, 0f))
            advanceEventTime(FRAME_MILLIS)
        }
        compose.mainClock.advanceTimeBy(PAGE_ANIMATION_MILLIS)
        compose.waitForIdle()
        val target = tileAt(dropPoint, "quickadd_expense_", expenseIds)
        assertTrue("после листания под пальцем нет плитки", target != null)
        assertTrue("страница не перелистнулась", target != before)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(
            listOf<QuickAddUiEvent>(QuickAddUiEvent.QuickAdd("a1", target!!)),
            events,
        )
    }

    @Test
    fun dragFromAccountPagesAccountsAndDropsOnSecondPageAccount() {
        val events = mutableListOf<QuickAddUiEvent>()
        val accounts = (1..6).map {
            AccountRowUi("a$it", "Счёт $it", null, 1_000.0 * it, "RUB")
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(accounts = accounts, incomes = emptyList(), cells = emptyList()),
            ),
            onEvent = { events += it },
        )
        val rootWidth = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val source = compose.onNodeWithTag("quickadd_account_a4").fetchSemanticsNode().boundsInRoot
        val shift = rootWidth * DRAG_PAGE_SHARE
        val dropPoint = source.center - Offset(shift, 0f)
        val accountIds = (1..6).map { "a$it" }
        val before = tileAt(dropPoint, "quickadd_account_", accountIds)
        compose.onRoot().performTouchInput {
            down(source.center)
            advanceEventTime(LONG_PRESS_MILLIS)
        }
        compose.mainClock.advanceTimeBy(PAGE_ANIMATION_MILLIS)
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            moveBy(Offset(-shift, 0f))
            advanceEventTime(FRAME_MILLIS)
        }
        compose.mainClock.advanceTimeBy(PAGE_ANIMATION_MILLIS)
        compose.waitForIdle()
        val target = tileAt(dropPoint, "quickadd_account_", accountIds)
        assertTrue("после листания под пальцем нет счёта", target != null)
        assertTrue("страница не перелистнулась", target != before)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(
            listOf<QuickAddUiEvent>(QuickAddUiEvent.QuickAdd("a4", target!!)),
            events,
        )
    }

    private fun tileAt(point: Offset, prefix: String, ids: List<String>): String? =
        ids.firstOrNull { id ->
            runCatching {
                val bounds = compose.onNodeWithTag(prefix + id).fetchSemanticsNode().boundsInRoot
                point.x in bounds.left..bounds.right && point.y in bounds.top..bounds.bottom
            }.getOrDefault(false)
        }

    @Test
    fun pageBoundaryKeepsGapBetweenLastAndFirstTile() {
        val accounts = (1..5).map {
            AccountRowUi("a$it", "Счёт $it", null, 1_000.0 * it, "RUB")
        }
        content(
            QuickAddUiState.Content(
                QuickAddBoardUi(accounts = accounts, incomes = emptyList(), cells = emptyList()),
            ),
        )
        compose.onNodeWithTag("quickadd_account_a1").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val lastOfFirst = compose.onNodeWithTag("quickadd_account_a4").fetchSemanticsNode()
        val firstOfNext = compose.onNodeWithTag("quickadd_account_a5").fetchSemanticsNode()
        val lastRight = lastOfFirst.positionInRoot.x + lastOfFirst.size.width
        val gap = firstOfNext.positionInRoot.x - lastRight
        val gutter = ApplicationProvider.getApplicationContext<Context>()
            .resources.getDimension(R.dimen.space_lg)
        assertTrue(gap >= gutter * 2 - 1f)
    }

    private companion object {
        const val WIDTH_EPSILON = 1.5f
        const val HEIGHT_EPSILON = 0.5f
        const val LONG_PRESS_MILLIS = 700L
        const val FRAME_MILLIS = 50L
        const val DRAG_PAGE_SHARE = 0.4f
        const val PAGE_ANIMATION_MILLIS = 1_000L
    }
}
