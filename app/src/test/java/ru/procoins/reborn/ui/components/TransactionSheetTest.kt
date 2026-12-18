package ru.procoins.reborn.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.TransactionRowUi
import ru.procoins.reborn.ui.uiRow

/** Шторка операции: факты, действия, валюта и состав покупки. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class TransactionSheetTest : ComposeTestBase() {

    private fun sheet(
        row: TransactionRowUi,
        onEdit: (TransactionRowUi) -> Unit = {},
        onCopy: (TransactionRowUi) -> Unit = {},
        onDelete: (TransactionRowUi) -> Unit = {},
        onPart: (TransactionRowUi) -> Unit = {},
    ) {
        setContent {
            TransactionSheet(
                row = row,
                onDismiss = {},
                onEdit = onEdit,
                onCopy = onCopy,
                onDelete = onDelete,
                onPart = onPart,
            )
        }
    }

    @Test
    fun sheetShowsFactsAndEmitsCopyEditDelete() {
        val row = uiRow(
            title = "Кофе",
            subtitle = "Кафе",
            categoryName = "Напитки",
            subcategoryName = "Горячие",
            accountName = "Карта",
            date = "2026-10-24",
            tags = listOf("утро"),
            comment = "Обед в кафе",
        )
        var copied: TransactionRowUi? = null
        var edited: TransactionRowUi? = null
        var deleted: TransactionRowUi? = null
        sheet(
            row,
            onEdit = { edited = it },
            onCopy = { copied = it },
            onDelete = { deleted = it },
        )
        compose.waitForIdle()
        compose.onNodeWithText("Кофе").assertIsDisplayed()
        compose.onNodeWithText("−100 ₽").assertIsDisplayed()
        compose.onNodeWithText("24 октября").assertIsDisplayed()
        compose.onNodeWithText("Напитки").assertIsDisplayed()
        compose.onNodeWithText("Горячие").assertIsDisplayed()
        compose.onNodeWithText("Карта").assertIsDisplayed()
        compose.onNodeWithText("#утро").assertIsDisplayed()
        compose.onNodeWithText("Обед в кафе").assertIsDisplayed()

        compose.onNodeWithText(text(R.string.transaction_copy).uppercase()).performClick()
        assertEquals(row, copied)
        compose.onNodeWithText(text(R.string.action_edit).uppercase()).performClick()
        assertEquals(row, edited)
        compose.onNodeWithText(text(R.string.action_delete).uppercase()).performClick()
        assertEquals(row, deleted)
    }

    @Test
    fun nonEditableSheetHasNoCopyOrEdit() {
        sheet(uiRow(editable = false))
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.transaction_copy).uppercase()).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.action_edit).uppercase()).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.action_delete).uppercase()).assertIsDisplayed()
    }

    @Test
    fun currencyRowShowsRateAndRubAmount() {
        sheet(
            uiRow(
                amount = 9_000.0,
                rubAmount = 9_000.0,
                operationAmount = 100.0,
                operationCurrency = "USD",
                exchangeRate = 90.0,
            ),
        )
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.transaction_sheet_currency_amount)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transaction_sheet_exchange_rate)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transaction_sheet_rub_amount)).assertIsDisplayed()
    }

    @Test
    fun splitSheetShowsPartsTotalAndEmitsEditAllAndPart() {
        val first = uiRow(id = "2", title = "Хлеб", amount = 60.0)
        val second = uiRow(id = "3", title = "Молоко", amount = 90.0)
        val row = uiRow(
            id = "split:1",
            title = "Продукты",
            amount = 150.0,
            editable = false,
            splitId = "s1",
            children = listOf(first, second),
        )
        var edited: TransactionRowUi? = null
        var part: TransactionRowUi? = null
        sheet(row, onEdit = { edited = it }, onPart = { part = it })
        compose.waitForIdle()
        compose.onNodeWithText("Продукты").assertIsDisplayed()
        compose.onNodeWithText(plural(R.plurals.transaction_split_parts, 2, 2)).assertIsDisplayed()
        compose.onNodeWithText("Хлеб").assertIsDisplayed()
        compose.onNodeWithText("Молоко").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transaction_sheet_total)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_delete).uppercase()).assertIsDisplayed()
        compose.onNodeWithText("Хлеб").performClick()
        assertEquals(first, part)
        compose.onNodeWithText(text(R.string.transaction_edit_all).uppercase()).performClick()
        assertEquals(row, edited)
    }
}