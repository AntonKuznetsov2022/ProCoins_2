package ru.procoins.reborn.ui.screens.login

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText

/** Вход: поля и их события, показ пароля, ошибка, загрузка и диалог аккаунтов Google. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class LoginScreenTest : ComposeTestBase() {

    private fun content(
        state: LoginUiState = LoginUiState(),
        events: MutableList<LoginUiEvent> = mutableListOf(),
        googleRequests: IntArray = IntArray(1),
    ) {
        setContent {
            LoginContent(
                state = state,
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onEvent = { events += it },
                onGoogleAccountsRequested = { googleRequests[0]++ },
            )
        }
    }

    @Test
    fun contentShowsSubtitleFieldsButtonsAndDisclaimer() {
        content()
        compose.onNodeWithText("ProCoins 2").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.login_subtitle)).assertIsDisplayed()
        compose.onNodeWithTag("field_email").assertIsDisplayed()
        compose.onNodeWithTag("field_password").assertIsDisplayed()
        compose.onNodeWithTag("action_toggle_password").assertIsDisplayed()
        compose.onNodeWithTag("action_login").assertIsDisplayed()
        compose.onNodeWithTag("action_google_account").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.login_disclaimer)).assertExists()
    }

    @Test
    fun typingFieldsAndTogglePasswordEmitEvents() {
        val events = mutableListOf<LoginUiEvent>()
        content(events = events)
        compose.onNodeWithTag("field_email").performTextInput("user@example.com")
        assertEquals(LoginUiEvent.EmailChanged("user@example.com"), events.last())
        compose.onNodeWithTag("field_password").performTextInput("secret")
        assertEquals(LoginUiEvent.PasswordChanged("secret"), events.last())
        compose.onNodeWithTag("action_toggle_password").performClick()
        assertEquals(LoginUiEvent.PasswordVisibilityToggled, events.last())
    }

    @Test
    fun submitAndGoogleButtonEmitCallbacks() {
        val events = mutableListOf<LoginUiEvent>()
        val googleRequests = IntArray(1)
        content(events = events, googleRequests = googleRequests)
        compose.onNodeWithTag("action_login").performClick()
        assertEquals(LoginUiEvent.Submit, events.last())
        compose.onNodeWithTag("action_google_account").performClick()
        assertEquals(1, googleRequests[0])
    }

    @Test
    fun errorAndGoogleHintAreShown() {
        content(
            LoginUiState(
                error = UiText.Res(R.string.error_login),
                googleHint = UiText.Res(R.string.login_no_accounts),
            ),
        )
        compose.onNodeWithText(text(R.string.error_login)).assertExists()
        compose.onNodeWithText(text(R.string.login_no_accounts)).assertExists()
    }

    @Test
    fun loadingDisablesSubmitAndHidesLabel() {
        content(LoginUiState(loading = true))
        compose.onNodeWithTag("action_login").assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.login_submit).uppercase()).assertDoesNotExist()
    }

    @Test
    fun googleAccountsDialogPicksAccountAndDismisses() {
        val events = mutableListOf<LoginUiEvent>()
        content(
            state = LoginUiState(googleAccounts = listOf("user@example.com", "other@example.com")),
            events = events,
        )
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.login_google_accounts)).assertIsDisplayed()
        compose.onNodeWithText("user@example.com").performClick()
        assertEquals(LoginUiEvent.GoogleAccountPicked("user@example.com"), events.last())
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        assertEquals(LoginUiEvent.GoogleAccountsDialogDismissed, events.last())
        assertTrue(events.size == 2)
    }
    @Test
    fun passwordToggleIsSpeakableForScreenReaders() {
        content()
        compose.onNodeWithTag("action_toggle_password")
            .assertContentDescriptionEquals(text(R.string.login_show_password))
    }

    @Test
    fun visiblePasswordToggleLabelOffersHide() {
        content(LoginUiState(passwordVisible = true))
        compose.onNodeWithTag("action_toggle_password")
            .assertContentDescriptionEquals(text(R.string.login_hide_password))
    }

}