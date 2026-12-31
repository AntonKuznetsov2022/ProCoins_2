package ru.procoins.reborn.ui.screens.register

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

/** Регистрация: поля, показ паролей, ошибки под полями, кнопка и возврат назад. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class RegisterScreenTest : ComposeTestBase() {

    private fun content(
        state: RegisterUiState = RegisterUiState.Content(),
        events: MutableList<RegisterUiEvent> = mutableListOf(),
        backs: IntArray = IntArray(1),
    ) {
        setContent {
            RegisterContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = { backs[0]++ },
            )
        }
    }

    @Test
    fun contentShowsFieldsAndButtonWithoutPasswordHint() {
        content()
        compose.onNodeWithText(text(R.string.register_title)).assertIsDisplayed()
        compose.onNodeWithTag("field_register_email").assertIsDisplayed()
        compose.onNodeWithTag("field_register_password").assertIsDisplayed()
        compose.onNodeWithTag("field_register_password_confirm").assertIsDisplayed()
        compose.onNodeWithTag("field_register_name").assertIsDisplayed()
        compose.onNodeWithTag("action_register_submit").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.register_error_password_short)).assertDoesNotExist()
    }

    @Test
    fun typingFieldsAndVisibilityTogglesEmitEvents() {
        val events = mutableListOf<RegisterUiEvent>()
        content(events = events)
        compose.onNodeWithTag("field_register_email").performTextInput("user@example.com")
        assertEquals(RegisterUiEvent.EmailChanged("user@example.com"), events.last())
        compose.onNodeWithTag("field_register_password").performTextInput("secret12")
        assertEquals(RegisterUiEvent.PasswordChanged("secret12"), events.last())
        compose.onNodeWithTag("field_register_password_confirm").performTextInput("secret12")
        assertEquals(RegisterUiEvent.PasswordConfirmChanged("secret12"), events.last())
        compose.onNodeWithTag("field_register_name").performTextInput("Имя")
        assertEquals(RegisterUiEvent.NameChanged("Имя"), events.last())
        compose.onNodeWithTag("action_toggle_register_password").performClick()
        assertEquals(RegisterUiEvent.PasswordVisibilityToggled, events.last())
        compose.onNodeWithTag("action_toggle_register_password_confirm").performClick()
        assertEquals(RegisterUiEvent.PasswordConfirmVisibilityToggled, events.last())
    }

    @Test
    fun submitAndBackEmitCallbacks() {
        val events = mutableListOf<RegisterUiEvent>()
        val backs = IntArray(1)
        content(events = events, backs = backs)
        compose.onNodeWithTag("action_register_submit").performClick()
        assertEquals(RegisterUiEvent.Submit, events.last())
        compose.onNodeWithTag("action_back").performClick()
        assertEquals(1, backs[0])
    }

    @Test
    fun fieldErrorsShowTheirTexts() {
        content(
            RegisterUiState.Content(
                emailError = UiText.Res(R.string.register_error_email_taken),
                passwordError = UiText.Res(R.string.register_error_password_short),
                passwordConfirmError = UiText.Res(R.string.register_error_password_mismatch),
                error = UiText.Res(R.string.error_network),
            )
        )
        compose.onNodeWithText(text(R.string.register_error_email_taken)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.register_error_password_short)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.register_error_password_mismatch)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
    }

    @Test
    fun loadingDisablesSubmitAndHidesLabel() {
        content(RegisterUiState.Content(loading = true))
        compose.onNodeWithTag("action_register_submit").assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.register_submit).uppercase()).assertDoesNotExist()
    }

    @Test
    fun passwordToggleIsSpeakableForScreenReaders() {
        content()
        compose.onNodeWithTag("action_toggle_register_password")
            .assertContentDescriptionEquals(text(R.string.login_show_password))
        compose.onNodeWithTag("action_toggle_register_password_confirm")
            .assertContentDescriptionEquals(text(R.string.login_show_password))
    }
}
