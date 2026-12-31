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

/** Создание кода: шаги Create/Confirm, ввод, «Изменить код», ошибка и сохранение. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class PinSetupScreenTest : ComposeTestBase() {

    private fun content(
        state: PinSetupUiState,
        events: MutableList<PinSetupUiEvent> = mutableListOf(),
        cancels: IntArray = IntArray(1),
        onSkip: (() -> Unit)? = null,
    ) {
        setContent {
            PinSetupContent(
                state = state,
                onEvent = { events += it },
                onCancel = { cancels[0]++ },
                onSkip = onSkip,
            )
        }
    }

    private fun state(
        step: PinSetupStep = PinSetupStep.Create,
        entered: String = "",
        error: UiText? = null,
        saving: Boolean = false,
    ) = PinSetupUiState.Content(
        step = step,
        entered = entered,
        pinLength = 4,
        error = error,
        saving = saving,
    )

    @Test
    fun createStepShowsTitleAndKeypad() {
        content(state())
        compose.onNodeWithText(text(R.string.pin_setup_title_create)).assertIsDisplayed()
        compose.onNodeWithTag("pin_setup_key_1").assertIsDisplayed()
        compose.onNodeWithTag("pin_setup_dots").assertExists()
        compose.onNodeWithContentDescription(text(R.string.action_back)).assertIsDisplayed()
    }

    @Test
    fun digitAndBackspaceEmitEvents() {
        val events = mutableListOf<PinSetupUiEvent>()
        content(state(entered = "1"), events)
        compose.onNodeWithTag("pin_setup_key_2").performClick()
        assertEquals(PinSetupUiEvent.Digit("2"), events.last())
        compose.onNodeWithTag("pin_setup_action_backspace").performClick()
        assertEquals(PinSetupUiEvent.Backspace, events.last())
    }

    @Test
    fun createBackCallsCancel() {
        val cancels = IntArray(1)
        content(state(), cancels = cancels)
        compose.onNodeWithTag("pin_setup_action_back").performClick()
        assertEquals(1, cancels[0])
    }

    @Test
    fun confirmStepShowsEditCodeAndBackEmitsEditCode() {
        val events = mutableListOf<PinSetupUiEvent>()
        val cancels = IntArray(1)
        content(
            state(step = PinSetupStep.Confirm, entered = "12"),
            events,
            cancels,
        )
        compose.onNodeWithText(text(R.string.pin_setup_title_confirm)).assertIsDisplayed()
        compose.onNodeWithTag("pin_setup_action_edit").performClick()
        assertEquals(PinSetupUiEvent.EditCode, events.last())
        compose.onNodeWithTag("pin_setup_action_back").performClick()
        assertEquals(PinSetupUiEvent.EditCode, events.last())
        assertEquals(0, cancels[0])
    }

    @Test
    fun savingShowsLabelDisablesKeypadAndHidesEdit() {
        content(state(step = PinSetupStep.Confirm, saving = true))
        compose.onNodeWithText(text(R.string.pin_setup_saving)).assertIsDisplayed()
        compose.onNodeWithTag("pin_setup_key_1").assertIsNotEnabled()
        compose.onNodeWithTag("pin_setup_action_edit").assertDoesNotExist()
    }

    @Test
    fun mismatchErrorIsShown() {
        content(
            state(
                step = PinSetupStep.Confirm,
                error = UiText.Res(R.string.settings_pin_error_mismatch),
            ),
        )
        compose.onNodeWithText(text(R.string.settings_pin_error_mismatch)).assertIsDisplayed()
    }
    @Test
    fun emptyErrorLeavesNoEmptyTextForScreenReaders() {
        content(state())
        compose.onNodeWithTag("pin_setup_error").assertDoesNotExist()
    }

    @Test
    fun afterLoginSkipReplacesBack() {
        var skips = 0
        content(state(), onSkip = { skips++ })

        compose.onNodeWithTag("pin_setup_action_skip").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.action_back)).assertDoesNotExist()
        compose.onNodeWithTag("pin_setup_action_back").assertDoesNotExist()
        compose.onNodeWithTag("pin_setup_action_skip").performClick()

        assertEquals(1, skips)
    }

    @Test
    fun skipIsDisabledWhileCodeIsSaving() {
        content(state(step = PinSetupStep.Confirm, saving = true), onSkip = {})

        compose.onNodeWithTag("pin_setup_action_skip").assertIsNotEnabled()
    }

}