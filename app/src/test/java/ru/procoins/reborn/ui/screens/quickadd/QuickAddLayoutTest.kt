package ru.procoins.reborn.ui.screens.quickadd

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

    private val account1 = AccountRowUi("a1", "Карта", null, 100.0, "RUB")
    private val account2 = AccountRowUi("a2", "Наличные", null, 200.0, "RUB")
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

    @Test
    fun `расходы берут столько ярусов, сколько помещается по высоте`() {
        // Два яруса плиток 108 и зазор 8 — 224; ещё 14 занимают точки страницы.
        assertEquals(2, expenseRows(8, 230.dp))
        assertEquals(1, expenseRows(8, 223.dp))
        assertEquals(1, expenseRows(4, 999.dp))
    }

    @Test
    fun `точки страницы не выталкивают последний ярус за экран`() {
        // Девяти плиткам нужно два яруса, но с точками они уже не влезают.
        assertEquals(2, expenseRows(9, 238.dp))
        assertEquals(1, expenseRows(9, 237.dp))
    }

    @Test
    fun `на низком экране остаётся хотя бы один ярус`() {
        assertEquals(1, expenseRows(100, 50.dp))
        assertEquals(1, expenseRows(0, 500.dp))
    }

    @Test
    fun `сдвиг меньше трети страницы не листает`() {
        val gesture = QuickAddPageGesture()
        assertEquals(0, gesture.addHorizontal(-90f, PAGE_STRIDE))
    }

    @Test
    fun `сдвиг влево открывает следующую страницу, вправо — предыдущую`() {
        val gesture = QuickAddPageGesture()
        assertEquals(1, gesture.addHorizontal(-110f, PAGE_STRIDE))
        gesture.reset()
        assertEquals(-1, gesture.addHorizontal(110f, PAGE_STRIDE))
    }

    @Test
    fun `остаток сдвига копится и листает несколько страниц`() {
        val gesture = QuickAddPageGesture()
        assertEquals(0, gesture.addHorizontal(-70f, PAGE_STRIDE))
        assertEquals(1, gesture.addHorizontal(-70f, PAGE_STRIDE))
        assertEquals(0, gesture.addHorizontal(-50f, PAGE_STRIDE))
        assertEquals(1, gesture.addHorizontal(-20f, PAGE_STRIDE))
        assertEquals(2, gesture.addHorizontal(-260f, PAGE_STRIDE))
    }

    @Test
    fun `разворот сбрасывает накопленный сдвиг`() {
        val gesture = QuickAddPageGesture()
        assertEquals(0, gesture.addHorizontal(-90f, PAGE_STRIDE))
        assertEquals(0, gesture.addHorizontal(90f, PAGE_STRIDE))
        assertEquals(-1, gesture.addHorizontal(20f, PAGE_STRIDE))
    }

    @Test
    fun `нулевой сдвиг и нулевая ширина страницы не листают`() {
        val gesture = QuickAddPageGesture()
        assertEquals(0, gesture.addHorizontal(0f, PAGE_STRIDE))
        assertEquals(0, gesture.addHorizontal(-500f, 0f))
        assertEquals(0, gesture.addHorizontal(500f, 0f))
    }

    private fun expenseRows(items: Int, height: Dp): Int =
        quickAddExpenseRows(
            itemCount = items,
            availableHeight = height,
            tileHeight = 108.dp,
            rowGap = 8.dp,
            dotsHeight = 14.dp,
        )

    private companion object {
        const val PAGE_STRIDE = 300f
    }
}
