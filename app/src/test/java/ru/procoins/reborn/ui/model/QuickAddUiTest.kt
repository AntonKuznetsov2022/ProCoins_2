package ru.procoins.reborn.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Доска быстрого ввода: пустота, выбранный счёт и перерасход. */
class QuickAddUiTest {

    private val account = AccountRowUi("a1", "Карта", "", "", 100.0, "RUB")
    private val income = IncomeSourceUi("i1", "Зарплата", "", 1000.0)
    private val cell = BudgetRowUi("e1", "Продукты", "", 1000.0, 100.0, 900.0, 0.1f, false)

    @Test
    fun `доска пуста только без всех секций`() {
        assertTrue(QuickAddBoardUi(emptyList(), emptyList(), emptyList()).isEmpty)
        assertFalse(QuickAddBoardUi(listOf(account), emptyList(), emptyList()).isEmpty)
        assertFalse(QuickAddBoardUi(emptyList(), listOf(income), emptyList()).isEmpty)
        assertFalse(QuickAddBoardUi(emptyList(), emptyList(), listOf(cell)).isEmpty)
    }

    @Test
    fun `выбранный счет читается из доски`() {
        val board = QuickAddBoardUi(listOf(account), emptyList(), emptyList())
        assertNull(board.selectedAccount)
        val selected = board.copy(selectedAccountId = "a1")
        assertEquals(account, selected.selectedAccount)
        assertNull(board.copy(selectedAccountId = "missing").selectedAccount)
    }

    @Test
    fun `перерасход считается только у статьи с лимитом`() {
        assertEquals(0.0, cell.overspendAmount, EPSILON.toDouble())
        val over = cell.copy(
            plan = 1000.0,
            fact = 1600.0,
            remaining = -600.0,
            progress = 1.6f,
            overspent = true,
        )
        assertEquals(600.0, over.overspendAmount, EPSILON.toDouble())
    }

    private companion object {
        const val EPSILON = 0.0001f
    }
}
