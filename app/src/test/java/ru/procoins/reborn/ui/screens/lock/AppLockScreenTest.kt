package ru.procoins.reborn.ui.screens.lock

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText

/** Замок приложения: Content-состояние, клавиатура, ошибка, отпечаток, «Забыли код?». */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AppLockScreenTest : ComposeTestBase() {

    private fun content(
        state: AppLockUiState,
        events: MutableList<AppLockUiEvent> = mutableListOf(),
        biometrics: IntArray = IntArray(1),
        forgot: IntArray = IntArray(1),
    ) {
        setContent {
            AppLockContent(
                state = state,
                onEvent = { events += it },
                onBiometric = { biometrics[0]++ },
                onForgotPin = { forgot[0]++ },
            )
        }
    }

    private fun state(
        entered: String = "",
        error: UiText? = null,
        cooldownSeconds: Int = 0,
        biometricEnabled: Boolean = false,
        biometricAvailable: Boolean = true,
        unlocking: Boolean = false,
    ) = AppLockUiState.Content(
        pinLength = 4,
        entered = entered,
        error = error,
        attemptsLeft = 3,
        cooldownSeconds = cooldownSeconds,
        biometricEnabled = biometricEnabled,
        biometricAvailable = biometricAvailable,
        unlocking = unlocking,
    )

    @Test
    fun loadingContentIsEmpty() {
        content(AppLockUiState.Loading)
        compose.onNodeWithText(text(R.string.lock_title)).assertDoesNotExist()
    }

    @Test
    fun contentShowsTitleErrorDotsAndKeypad() {
        content(
            state(
                entered = "12",
                error = UiText.Res(R.string.lock_error_wrong, listOf(2)),
            ),
            biometrics = IntArray(1),
        )
        compose.onNodeWithText(text(R.string.lock_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.lock_subtitle)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.lock_error_wrong, 2)).assertIsDisplayed()
        compose.onNodeWithTag("lock_pin_dots").assertExists()
        compose.onNodeWithTag("lock_key_1").assertIsDisplayed()
        compose.onNodeWithTag("lock_key_0").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.lock_delete_digit)).assertIsDisplayed()
        compose.onNodeWithTag("lock_action_forgot").assertIsDisplayed()
    }

    @Test
    fun digitAndBackspaceEmitEvents() {
        val events = mutableListOf<AppLockUiEvent>()
        content(state(entered = "1"), events = events)
        compose.onNodeWithTag("lock_key_2").performClick()
        assertEquals(AppLockUiEvent.Digit("2"), events.last())
        compose.onNodeWithTag("lock_key_0").performClick()
        assertEquals(AppLockUiEvent.Digit("0"), events.last())
        compose.onNodeWithTag("lock_action_backspace").performClick()
        assertEquals(AppLockUiEvent.Backspace, events.last())
    }

    @Test
    fun biometricButtonAppearsOnlyWhenAvailableAndCallsCallback() {
        val biometrics = IntArray(1)
        content(
            state(biometricEnabled = true, biometricAvailable = true),
            biometrics = biometrics,
        )
        compose.onNodeWithContentDescription(text(R.string.lock_biometric)).assertIsDisplayed().performClick()
        assertEquals(1, biometrics[0])
    }

    @Test
    fun biometricButtonHiddenWhenUnavailable() {
        content(state(biometricEnabled = true, biometricAvailable = false))
        compose.onNodeWithContentDescription(text(R.string.lock_biometric)).assertDoesNotExist()
    }

    @Test
    fun forgotPinCallsCallback() {
        val forgot = IntArray(1)
        content(state(), forgot = forgot)
        compose.onNodeWithTag("lock_action_forgot").assertIsDisplayed().performClick()
        assertEquals(1, forgot[0])
    }

    @Test
    fun cooldownDisablesKeypad() {
        content(state(cooldownSeconds = 30))
        compose.onNodeWithTag("lock_key_1").assertIsNotEnabled()
        compose.onNodeWithTag("lock_action_forgot").assertIsDisplayed()
    }

    @Test
    fun unlockingDisablesKeypadAndHidesForgot() {
        content(state(unlocking = true))
        compose.onNodeWithTag("lock_key_1").assertIsNotEnabled()
        compose.onNodeWithTag("lock_action_forgot").assertDoesNotExist()
        compose.onNodeWithTag("lock_pin_dots").assertExists()
    }
    @Test
    fun emptyErrorLeavesNoEmptyTextForScreenReaders() {
        content(state())
        compose.onNodeWithTag("lock_error").assertDoesNotExist()
    }

    @Test
    fun unlockingWithoutErrorLeavesNoEmptyTextForScreenReaders() {
        content(state(unlocking = true))
        compose.onNodeWithTag("lock_error").assertDoesNotExist()
    }

}