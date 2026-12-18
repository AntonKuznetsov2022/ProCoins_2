package ru.procoins.reborn.ui.screens.form

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.procoins.reborn.domain.model.TransactionKind

/**
 * Поле суммы в шапке формы: пока позиция одна, оно редактирует её; при двух и более
 * строках показывает итог, а суммы вводятся в строках. Перевод живёт отдельным полем.
 */
class FormAmountTest {

    @Test
    fun `единственная строка расхода редактируется полем суммы`() {
        val line = FormLineUi(key = "line-1", subcategoryId = "", amount = "1234,56")

        val state = content(TransactionKind.Expense, listOf(line))

        assertEquals(line, state.editableAmountLine)
        assertEquals(1234.56, state.total, DELTA)
    }

    @Test
    fun `две строки показывают итог вместо поля суммы`() {
        val state = content(
            kind = TransactionKind.Expense,
            lines = listOf(
                FormLineUi(key = "line-1", subcategoryId = "", amount = "100"),
                FormLineUi(key = "line-2", subcategoryId = "", amount = "200"),
            ),
        )

        assertNull(state.editableAmountLine)
        assertEquals(300.0, state.total, DELTA)
    }

    @Test
    fun `перевод редактирует отдельную сумму`() {
        val state = content(TransactionKind.Transfer, lines = emptyList(), amount = "500")

        assertNull(state.editableAmountLine)
        assertEquals(500.0, state.total, DELTA)
    }

    @Test
    fun `перевод считает сумму`() {
        val state = content(TransactionKind.Transfer, lines = emptyList(), amount = "150,5")

        assertEquals(150.5, state.total, DELTA)
    }

    @Test
    fun `некорректная сумма перевода даёт ноль`() {
        val state = content(TransactionKind.Transfer, lines = emptyList(), amount = "abc")

        assertEquals(0.0, state.total, DELTA)
    }

    @Test
    fun `строка дохода считает сумму`() {
        val line = FormLineUi(key = "line-1", subcategoryId = "", amount = "350")

        val state = content(TransactionKind.Income, listOf(line))

        assertEquals(line, state.editableAmountLine)
        assertEquals(350.0, state.total, DELTA)
    }

    @Test
    fun `сумма нескольких строк складывается`() {
        val state = content(
            kind = TransactionKind.Income,
            lines = listOf(
                FormLineUi(key = "line-1", subcategoryId = "", amount = "100"),
                FormLineUi(key = "line-2", subcategoryId = "", amount = "230,5"),
            ),
        )

        assertNull(state.editableAmountLine)
        assertEquals(330.5, state.total, DELTA)
    }

    @Test
    fun `существующая одиночная операция редактируется полем суммы`() {
        val line = FormLineUi(key = "line-1", subcategoryId = "", amount = "99,90")

        val state = content(TransactionKind.Expense, listOf(line), isEditing = true)

        assertEquals(line, state.editableAmountLine)
    }

    @Test
    fun `покупка с несколькими позициями показывает итог`() {
        val state = content(
            kind = TransactionKind.Expense,
            lines = listOf(
                FormLineUi(key = "line-1", subcategoryId = "", amount = "10"),
                FormLineUi(key = "line-2", subcategoryId = "", amount = "20"),
            ),
            splitPurchase = true,
        )

        assertNull(state.editableAmountLine)
    }

    private fun content(
        kind: TransactionKind,
        lines: List<FormLineUi>,
        isEditing: Boolean = false,
        splitPurchase: Boolean = false,
        amount: String = "",
    ) = FormUiState.Content(
        kind = kind,
        isEditing = isEditing,
        accounts = emptyList(),
        categories = emptyList(),
        destinations = emptyList(),
        accountId = "a1",
        destinationId = "",
        categoryId = "c1",
        amount = amount,
        currency = "RUB",
        date = "2026-12-12",
        description = "",
        lines = lines,
        saving = false,
        error = null,
        splitPurchase = splitPurchase,
    )

    private companion object {
        const val DELTA = 0.001
    }
}
