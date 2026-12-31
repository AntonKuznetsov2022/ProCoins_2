package ru.procoins.reborn.ui.screens.login

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText

/** Вход: поля, показ пароля, ошибка, загрузка и ссылка на регистрацию. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class LoginScreenTest : ComposeTestBase() {

    private fun content(
        state: LoginUiState = LoginUiState(),
        events: MutableList<LoginUiEvent> = mutableListOf(),
        registerClicks: IntArray = IntArray(1),
    ) {
        setContent {
            LoginContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onRegister = { registerClicks[0]++ },
            )
        }
    }

    @Test
    fun contentShowsFieldsButtonsAndRegisterLink() {
        content()
        compose.onNodeWithText("GoPinkMoney").assertIsDisplayed()
        compose.onNodeWithTag("field_email").assertIsDisplayed()
        compose.onNodeWithTag("field_password").assertIsDisplayed()
        compose.onNodeWithTag("action_toggle_password").assertIsDisplayed()
        compose.onNodeWithTag("action_login").assertIsDisplayed()
        compose.onNodeWithTag("action_register").assertIsDisplayed()
        compose.onNodeWithTag("action_google_account").assertDoesNotExist()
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
    fun submitAndRegisterLinkEmitCallbacks() {
        val events = mutableListOf<LoginUiEvent>()
        val registerClicks = IntArray(1)
        content(events = events, registerClicks = registerClicks)
        compose.onNodeWithTag("action_login").performClick()
        assertEquals(LoginUiEvent.Submit, events.last())
        compose.onNodeWithTag("action_register").performClick()
        assertEquals(1, registerClicks[0])
    }

    @Test
    fun errorIsShown() {
        content(LoginUiState(error = UiText.Res(R.string.login_error_empty)))
        compose.onNodeWithText(text(R.string.login_error_empty)).assertExists()
    }

    @Test
    fun loadingDisablesSubmitAndHidesLabel() {
        content(LoginUiState(loading = true))
        compose.onNodeWithTag("action_login").assertIsNotEnabled()
        compose.onNodeWithTag("action_register").assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.login_submit).uppercase()).assertDoesNotExist()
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
