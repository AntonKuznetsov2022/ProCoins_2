package ru.procoins.reborn.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.AccountIconUi
import ru.procoins.reborn.ui.uiAccountCard
import ru.procoins.reborn.ui.uiAccountDay
import ru.procoins.reborn.ui.uiAccountIcons

/** Шторка счёта — только просмотр: факты, операции, звезда и переход в отдельную правку. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AccountSheetTest : ComposeTestBase() {

    private fun sheet(
        card: ru.procoins.reborn.domain.model.AccountCard = uiAccountCard(),
        icons: List<AccountIconUi> = uiAccountIcons(),
        isDefault: Boolean = false,
        onToggleDefault: () -> Unit = {},
        onEdit: () -> Unit = {},
        onShowAll: () -> Unit = {},
    ) {
        setContent {
            AccountSheet(
                card = card,
                icons = icons,
                isDefault = isDefault,
                onToggleDefault = onToggleDefault,
                onDismiss = {},
                onEdit = onEdit,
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
        compose.waitForIdle()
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
    fun starNextToEditTogglesDefaultAccount() {
        var toggles = 0
        sheet(isDefault = false, onToggleDefault = { toggles++ })
        compose.waitForIdle()
        compose.onNodeWithContentDescription(
            text(R.string.account_default_mark, "Карта"),
        ).assertIsDisplayed().performClick()
        assertEquals(1, toggles)
    }

    @Test
    fun defaultAccountShowsFilledStar() {
        sheet(isDefault = true)
        compose.waitForIdle()
        compose.onNodeWithContentDescription(
            text(R.string.account_default_unmark, "Карта"),
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription(
            text(R.string.account_default_mark, "Карта"),
        ).assertDoesNotExist()
    }

    @Test
    fun editButtonOpensSeparateScreenAndSheetHasNoForm() {
        var edits = 0
        sheet(onEdit = { edits++ })
        compose.waitForIdle()
        compose.onNodeWithTag("field_account_name").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.action_edit)).performClick()
        compose.waitForIdle()
        assertEquals(1, edits)
    }

    @Test
    fun editOpensScreenOnlyAfterSheetHasHidden() {
        var edits = 0
        sheet(onEdit = { edits++ })
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(text(R.string.action_edit)).performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(0, edits)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, edits)
    }

    @Test
    fun showAllOpensTabOnlyAfterSheetHasHidden() {
        var showAll = 0
        sheet(onShowAll = { showAll++ })
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(text(R.string.account_sheet_all_operations).uppercase())
            .performScrollTo()
            .performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(0, showAll)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, showAll)
    }

    @Test
    fun repeatedEditTapOpensScreenOnce() {
        var edits = 0
        sheet(onEdit = { edits++ })
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val edit = compose.onNodeWithContentDescription(text(R.string.action_edit))
        edit.performClick()
        edit.performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, edits)
    }
}
