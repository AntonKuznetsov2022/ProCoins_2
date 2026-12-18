package ru.procoins.reborn.ui.screens.quickadd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.ui.model.AccountRowUi
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.IncomeSourceUi
import ru.procoins.reborn.ui.model.QuickAddBoardUi

/**
 * Раскладка доски быстрого ввода: ряды по четыре плитки и допустимые цели жеста.
 * Сама вёрстка (равные колонки/размер) проверяется Compose-тестом QuickAddScreenTest.
 */
class QuickAddLayoutTest {

    private val account1 = AccountRowUi("a1", "Карта", "", "", 100.0, "RUB")
    private val account2 = AccountRowUi("a2", "Наличные", "", "", 200.0, "RUB")
    private val income = IncomeSourceUi("i1", "Зарплата", "", 1000.0)
    private val cell1 = BudgetRowUi("e1", "Продукты", "", 1000.0, 100.0, 900.0, 0.1f, false)
    private val cell2 = BudgetRowUi("e2", "Кафе", "", 0.0, 0.0, 0.0, 0f, false)
    private val board = QuickAddBoardUi(
        accounts = listOf(account1, account2),
        incomes = listOf(income),
        cells = listOf(cell1, cell2),
    )

    @Test
    fun `плитки режутся на ряды по четыре`() {
        assertEquals(COLUMNS, 4)
        assertEquals(
            listOf(listOf(1, 2, 3, 4), listOf(5)),
            quickAddRows((1..5).toList()),
        )
        assertEquals(
            listOf(listOf(1, 2, 3, 4)),
            quickAddRows((1..4).toList()),
        )
    }

    @Test
    fun `пустой список не даёт рядов`() {
        assertTrue(quickAddRows(emptyList<Int>()).isEmpty())
    }

    @Test
    fun `цели счета — статьи расхода и другие счета`() {
        assertEquals(setOf("e1", "e2", "a2"), validTargetsFor("a1", board))
    }

    @Test
    fun `цели дохода — только счета`() {
        assertEquals(setOf("a1", "a2"), validTargetsFor("i1", board))
    }

    @Test
    fun `без источника, неизвестный id и статья источником не дают целей`() {
        assertTrue(validTargetsFor(null, board).isEmpty())
        assertTrue(validTargetsFor("missing", board).isEmpty())
        assertTrue(validTargetsFor("e1", board).isEmpty())
    }

    @Test
    fun `поступления и счета листаются по четыре плитки`() {
        assertEquals(
            listOf(listOf(1, 2, 3, 4), listOf(5)),
            quickAddPages((1..5).toList(), rows = 1),
        )
        assertEquals(
            listOf(listOf(1, 2, 3, 4)),
            quickAddPages((1..4).toList(), rows = 1),
        )
    }

    @Test
    fun `расходы листаются по два яруса из четырёх плиток`() {
        assertEquals(
            listOf(listOf(1, 2, 3, 4, 5, 6, 7, 8), listOf(9)),
            quickAddPages((1..9).toList(), rows = 2),
        )
        assertEquals(2, quickAddPages((1..16).toList(), rows = 2).size)
    }

    @Test
    fun `пустой список не даёт страниц`() {
        assertTrue(quickAddPages(emptyList<Int>(), rows = 1).isEmpty())
        assertTrue(quickAddPages(emptyList<Int>(), rows = 2).isEmpty())
    }
}
