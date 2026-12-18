package ru.procoins.reborn.ui.screens.form

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.TransactionKind

/** Чистые вычисления формы: итог строк, валюта, чек и признаки редактирования. */
class FormUiStateTest {

    @Test
    fun `итог строк и рубли считаются по курсу, статьи наследуются`() {
        val state = content(
            lines = listOf(
                FormLineUi("line-1", subcategoryId = "", amount = "100"),
                FormLineUi("line-2", categoryId = "e2", subcategoryId = "s2", amount = "abc"),
                FormLineUi("line-3", subcategoryId = "", amount = "20,5"),
            ),
            exchangeRate = 90.0,
        )

        assertEquals(120.5, state.total, DELTA)
        assertEquals(10_845.0, state.rubTotal ?: 0.0, DELTA)
        assertEquals("e1", state.categoryOf(state.lines[0]))
        assertEquals("e2", state.categoryOf(state.lines[1]))
        assertTrue(state.hasLines)
    }

    @Test
    fun `перевод берет сумму из поля, а не из строк`() {
        val state = content(
            kind = TransactionKind.Transfer,
            lines = emptyList(),
            amount = "500",
            exchangeRate = 90.0,
        )

        assertEquals(500.0, state.total, DELTA)
        assertEquals(45_000.0, state.rubTotal ?: 0.0, DELTA)
        assertFalse(state.hasLines)
        assertNull(state.editableAmountLine)
        assertFalse(state.canEditLines)
        assertNull(content(kind = TransactionKind.Transfer, amount = "").rubTotal)
    }

    @Test
    fun `итог чека и расхождение считаются по копеечному допуску`() {
        val almost = content(
            lines = listOf(line("100,005")),
            receipt = receipt(total = 100.0),
        )
        val mismatch = content(
            lines = listOf(line("100,02")),
            receipt = receipt(total = 100.0),
        )
        val fromFetched = content(
            lines = listOf(line("100")),
            receipt = receipt(total = null),
            fetchedReceipt = Receipt("Магнит", 250.0, emptyList(), demo = true),
        )
        val noReceipt = content(lines = listOf(line("100")))

        assertFalse(almost.totalMismatch)
        assertEquals(100.0, almost.receiptTotal ?: 0.0, DELTA)
        assertTrue(mismatch.totalMismatch)
        assertEquals(250.0, fromFetched.receiptTotal ?: 0.0, DELTA)
        assertTrue(fromFetched.receiptIsDemo)
        assertTrue(fromFetched.totalMismatch)
        assertNull(noReceipt.receiptTotal)
        assertFalse(noReceipt.totalMismatch)
        assertFalse(noReceipt.receiptIsDemo)
    }

    @Test
    fun `флаги формы зависят от вида и режима редактирования`() {
        val newExpense = content()
        assertTrue(newExpense.hasReceipt)
        assertTrue(newExpense.canEditLines)
        assertEquals(newExpense.lines.single(), newExpense.editableAmountLine)
        assertEquals(100.0, newExpense.total, DELTA)

        val editExpense = content(isEditing = true)
        assertFalse(editExpense.hasReceipt)
        assertFalse(editExpense.canEditLines)
        assertEquals(editExpense.lines.single(), editExpense.editableAmountLine)

        val split = content(isEditing = true, splitPurchase = true)
        assertFalse(split.hasReceipt)
        assertTrue(split.canEditLines)
        assertNull(content(lines = listOf(line("1"), line("2"))).editableAmountLine)

        val income = content(kind = TransactionKind.Income)
        assertTrue(income.hasLines)
        assertFalse(income.hasReceipt)
        assertTrue(income.canEditLines)

        val transfer = content(kind = TransactionKind.Transfer, lines = listOf(line("100")), amount = "100")
        assertFalse(transfer.hasLines)
        assertFalse(transfer.hasReceipt)
        assertFalse(transfer.canEditLines)
        assertNull(transfer.editableAmountLine)
    }

    private fun line(amount: String) = FormLineUi("line-1", subcategoryId = "", amount = amount)

    private fun receipt(total: Double?) = ReceiptQr(
        date = "2026-10-25",
        time = "14:00",
        total = total,
        fiscalNumber = "fn",
        fiscalDocument = "i",
        fiscalSign = "fp",
        operationType = "1",
        raw = "",
    )

    private fun content(
        kind: TransactionKind = TransactionKind.Expense,
        isEditing: Boolean = false,
        splitPurchase: Boolean = false,
        lines: List<FormLineUi> = listOf(line("100")),
        amount: String = "",
        exchangeRate: Double? = null,
        receipt: ReceiptQr? = null,
        fetchedReceipt: Receipt? = null,
    ) = FormUiState.Content(
        kind = kind,
        isEditing = isEditing,
        accounts = emptyList(),
        categories = emptyList(),
        destinations = emptyList(),
        accountId = "a1",
        destinationId = "",
        categoryId = "e1",
        amount = amount,
        currency = "RUB",
        exchangeRate = exchangeRate,
        date = "2026-12-12",
        description = "",
        lines = lines,
        saving = false,
        error = null,
        receipt = receipt,
        fetchedReceipt = fetchedReceipt,
        splitPurchase = splitPurchase,
    )

    private companion object {
        const val DELTA = 0.0001
    }
}
