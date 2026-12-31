package ru.procoins.reborn.ui.screens.accounts

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.AccountIconUi
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.uiAccountIcons

/** Экран правки счёта: поля, иконки, меню, переключатели и события. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AccountEditScreenTest : ComposeTestBase() {

    private fun content(
        state: AccountEditUiState = contentState(),
        onEvent: (AccountEditUiEvent) -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        setContent {
            AccountEditContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = onEvent,
                onBack = onBack,
            )
        }
    }

    private fun contentState(
        name: String = "Карта",
        kind: AccountType = AccountType.BankCard,
        iconId: String = "a1",
        initialIconId: String = iconId,
        currency: String = "RUB",
        balanceText: String = "1500",
        includeInBalance: Boolean = true,
        showInReport: Boolean = true,
        icons: List<AccountIconUi> = uiAccountIcons(),
        nameError: Boolean = false,
        balanceError: Boolean = false,
    ) = AccountEditUiState.Content(
        name = name,
        kind = kind,
        iconId = iconId,
        initialIconId = initialIconId,
        currency = currency,
        balanceText = balanceText,
        includeInBalance = includeInBalance,
        showInReport = showInReport,
        icons = icons,
        nameError = nameError,
        balanceError = balanceError,
    )

    @Test
    fun loadingShowsProgressAndTitle() {
        content(AccountEditUiState.Loading)
        compose.onNodeWithText(text(R.string.account_edit_title)).assertIsDisplayed()
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.action_back)).assertIsDisplayed()
    }

    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<AccountEditUiEvent>()
        content(
            state = AccountEditUiState.Error(UiText.Res(R.string.error_network)),
            onEvent = { events += it },
        )
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<AccountEditUiEvent>(AccountEditUiEvent.Retry), events)
    }

    @Test
    fun contentShowsFieldsValuesAndActions() {
        content()
        compose.onNodeWithText(text(R.string.account_edit_title)).assertIsDisplayed()
        compose.onNodeWithTag("field_account_name").assertIsDisplayed()
        compose.onNodeWithTag("field_account_kind").assertIsDisplayed()
        compose.onNodeWithTag("field_account_currency").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("field_account_balance").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("switch_account_in_balance").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("switch_account_in_report").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Банковская карта").assertExists()
        compose.onNodeWithContentDescription("Банковский счёт").assertExists()
        compose.onNodeWithText(text(R.string.action_save).uppercase()).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun backCallsOnBack() {
        var backs = 0
        content(onBack = { backs++ })
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        assertEquals(1, backs)
    }

    @Test
    fun saveEmitsSaveEvent() {
        val events = mutableListOf<AccountEditUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithText(text(R.string.action_save).uppercase()).performScrollTo().performClick()
        assertEquals(listOf<AccountEditUiEvent>(AccountEditUiEvent.Save), events)
    }

    @Test
    fun nameAndBalanceEditsEmitEvents() {
        val events = mutableListOf<AccountEditUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithTag("field_account_name").performTextReplacement("Наличные")
        compose.onNodeWithTag("field_account_balance").performScrollTo().performTextReplacement("2000")
        assertEquals(
            listOf<AccountEditUiEvent>(
                AccountEditUiEvent.NameChanged("Наличные"),
                AccountEditUiEvent.BalanceChanged("2000"),
            ),
            events,
        )
    }

    @Test
    fun kindPickerOpensSheetAndSelectsOption() {
        val events = mutableListOf<AccountEditUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithTag("field_account_kind").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("account_kind_saving").assertIsDisplayed().performClick()
        assertEquals(listOf<AccountEditUiEvent>(AccountEditUiEvent.KindChanged(AccountType.Saving)), events)
    }

    @Test
    fun currencyPickerOpensSheetAndSelectsOption() {
        val events = mutableListOf<AccountEditUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithTag("field_account_currency").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("currency_USD").assertIsDisplayed().performClick()
        assertEquals(listOf<AccountEditUiEvent>(AccountEditUiEvent.CurrencyChanged("USD")), events)
    }

    @Test
    fun iconSelectionEmitsIconSelected() {
        val events = mutableListOf<AccountEditUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithContentDescription("Банковский счёт").performClick()
        assertEquals(listOf<AccountEditUiEvent>(AccountEditUiEvent.IconSelected("icon-bank")), events)
    }

    @Test
    fun switchesEmitEvents() {
        val events = mutableListOf<AccountEditUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithTag("switch_account_in_balance").performScrollTo().performClick()
        compose.onNodeWithTag("switch_account_in_report").performScrollTo().performClick()
        assertEquals(
            listOf<AccountEditUiEvent>(
                AccountEditUiEvent.IncludeInBalanceChanged(false),
                AccountEditUiEvent.ShowInReportChanged(false),
            ),
            events,
        )
    }

    @Test
    fun fieldErrorsAreShown() {
        content(state = contentState(nameError = true, balanceError = true))
        compose.onNodeWithText(text(R.string.account_sheet_name_required)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.account_sheet_balance_invalid)).performScrollTo().assertExists()
    }

    @Test
    fun iconPagesSwipeHorizontallyAndSelectFromNextPage() {
        val events = mutableListOf<AccountEditUiEvent>()
        content(
            state = contentState(
                iconId = "icon-1",
                initialIconId = "icon-1",
                icons = manyIcons(25),
            ),
            onEvent = { events += it },
        )
        compose.onNodeWithContentDescription(
            text(R.string.paged_row_description, text(R.string.account_sheet_icon), 1, 2),
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription("Иконка 1").performTouchInput {
            swipeLeft(durationMillis = 100)
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(
            text(R.string.paged_row_description, text(R.string.account_sheet_icon), 2, 2),
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription("Иконка 25").performClick()
        assertEquals(listOf<AccountEditUiEvent>(AccountEditUiEvent.IconSelected("icon-25")), events)
    }

    @Test
    fun iconPagesOpenOnCurrentIconPage() {
        content(
            state = contentState(
                iconId = "icon-24",
                initialIconId = "icon-24",
                icons = manyIcons(25),
            ),
        )
        compose.onNodeWithContentDescription(
            text(R.string.paged_row_description, text(R.string.account_sheet_icon), 2, 2),
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription("Иконка 24").assertIsDisplayed()
    }

    private fun manyIcons(count: Int): List<AccountIconUi> = (1..count).map { index ->
        AccountIconUi(
            id = "icon-$index",
            iconName = "CreditCard",
            style = IconStyle.Outlined,
            labelRu = "Иконка $index",
        )
    }
}
