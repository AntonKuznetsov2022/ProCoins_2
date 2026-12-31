package ru.procoins.reborn.ui.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Доска быстрого ввода: перерасход статьи с лимитом. */
class QuickAddUiTest {

    private val cell = BudgetRowUi("e1", "Продукты", "", 1000.0, 100.0, 900.0, 0.1f, false)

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
