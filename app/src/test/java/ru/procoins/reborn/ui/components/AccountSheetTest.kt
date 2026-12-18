package ru.procoins.reborn.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.usecase.AccountEdit
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.uiAccountCard
import ru.procoins.reborn.ui.uiAccountDay

/** Шторка счёта: факты, операции, правка полей, валидация и сохранение. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AccountSheetTest : ComposeTestBase() {

    private fun sheet(
        card: ru.procoins.reborn.domain.model.AccountCard = uiAccountCard(),
        onSave: (AccountEdit) -> Unit = {},
        onShowAll: () -> Unit = {},
    ) {
        setContent {
            AccountSheet(
                card = card,
                onDismiss = {},
                onSave = onSave,
                onShowAll = onShowAll,
            )
        }
    }

    @Test
    fun sheetShowsBalanceEmptyOperationsAndShowAll() {
        var showAll = 0
        sheet(onShowAll = { showAll++ })
        compose.waitForIdle()
        compose.onNodeWithText("Карта").assertIsDisplayed()
        compose.onNodeWithText(Money.format(1_500.0)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.account_sheet_recent)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.account_sheet_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.account_sheet_all_operations).uppercase()).performScrollTo().performClick()
        assertEquals(1, showAll)
    }

    @Test
    fun sheetShowsRecentOperationsAndHidesShowAllWithoutOperations() {
        val card = uiAccountCard(days = listOf(uiAccountDay(total = -50.0)), hasOperations = false)
        sheet(card)
        compose.waitForIdle()
        compose.onNodeWithText("24 октября").assertExists()
        compose.onNodeWithText("Кофе").assertExists()
        compose.onNodeWithText("Кафе").assertExists()
        compose.onNodeWithText("−50 ₽").assertExists()
        compose.onNodeWithText("−100 ₽").assertExists()
        compose.onNodeWithText(text(R.string.account_sheet_all_operations).uppercase()).assertDoesNotExist()
    }

    @Test
    fun editAndSaveEmitsAccountEdit() {
        var saved: AccountEdit? = null
        sheet(onSave = { saved = it })
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(R.string.action_edit)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("НАЗВАНИЕ").assertExists()
        compose.onNodeWithTag("field_account_name").performTextReplacement("Наличные")
        compose.onNodeWithTag("field_account_balance").performScrollTo().performTextReplacement("2000")
        compose.onNodeWithTag("switch_account_in_balance").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.action_save).uppercase()).performScrollTo().performClick()
        val edit = saved
        assertEquals("Наличные", edit?.name)
        assertEquals(2000.0, edit?.balance ?: -1.0, 0.001)
        assertEquals(false, edit?.includeInBalance)
        assertEquals("RUB", edit?.currency)
    }

    @Test
    fun saveWithEmptyNameShowsValidationError() {
        var saved: AccountEdit? = null
        sheet(onSave = { saved = it })
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(R.string.action_edit)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("field_account_name").performTextReplacement("   ")
        compose.onNodeWithText(text(R.string.action_save).uppercase()).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.account_sheet_name_required)).assertExists()
        assertTrue(saved == null)
    }

    @Test
    fun currencyMenuChangesCurrencyInSavedEdit() {
        var saved: AccountEdit? = null
        sheet(onSave = { saved = it })
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(R.string.action_edit)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("field_account_currency").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("currency_USD").performClick()
        compose.onNodeWithText(text(R.string.action_save).uppercase()).performScrollTo().performClick()
        assertEquals("USD", saved?.currency)
    }
}