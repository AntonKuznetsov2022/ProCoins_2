package ru.procoins.reborn.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Строка бюджета: признак лимита и процент кольца для быстрого ввода. */
class PlanningUiTest {

    @Test
    fun `лимит есть только у положительного плана`() {
        assertTrue(budget(plan = 0.01).hasLimit)
        assertFalse(budget(plan = 0.0).hasLimit)
        assertFalse(budget(plan = -100.0).hasLimit)
    }

    @Test
    fun `процент округляется и не уходит в минус`() {
        assertEquals(0, budget(progress = 0f).percent)
        assertEquals(26, budget(progress = 0.256f).percent)
        assertEquals(115, budget(progress = 1.15f).percent)
        assertEquals(0, budget(progress = -0.2f).percent)
    }

    private fun budget(plan: Double = 1000.0, progress: Float = 0f) = BudgetRowUi(
        categoryId = "e1",
        name = "Продукты",
        color = "",
        plan = plan,
        fact = 0.0,
        remaining = plan,
        progress = progress,
        overspent = false,
    )
}
