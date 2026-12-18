package ru.procoins.reborn.ui.components

import androidx.compose.material3.Text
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

/** Цифровая клавиатура и точки кода: цифры, стирание, слот, disabled и кастомный префикс. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class PinKeypadTest : ComposeTestBase() {

    @Test
    fun keypadEmitsDigitsAndBackspace() {
        val digits = mutableListOf<String>()
        var backspaces = 0
        setContent {
            PinKeypad(
                onDigit = { digits += it },
                onBackspace = { backspaces++ },
            )
        }
        compose.onNodeWithTag("lock_key_1").performClick()
        compose.onNodeWithTag("lock_key_0").performClick()
        compose.onNodeWithTag("lock_action_backspace").performClick()
        assertEquals(listOf("1", "0"), digits)
        assertEquals(1, backspaces)
        compose.onNodeWithContentDescription(text(R.string.lock_delete_digit)).assertIsDisplayed()
    }

    @Test
    fun keypadSupportsLeftSlotAndCustomTagPrefix() {
        val digits = mutableListOf<String>()
        setContent {
            PinKeypad(
                onDigit = { digits += it },
                onBackspace = {},
                leftSlot = { Text("СЛОТ") },
                tagPrefix = "pin_setup",
            )
        }
        compose.onNodeWithText("СЛОТ").assertIsDisplayed()
        compose.onNodeWithTag("pin_setup_key_3").performClick()
        assertEquals(listOf("3"), digits)
        compose.onNodeWithTag("pin_setup_action_backspace").assertIsDisplayed()
    }

    @Test
    fun disabledKeypadIsNotEnabled() {
        setContent {
            PinKeypad(onDigit = {}, onBackspace = {}, enabled = false)
        }
        compose.onNodeWithTag("lock_key_1").assertIsNotEnabled()
        compose.onNodeWithTag("lock_action_backspace").assertIsNotEnabled()
    }

    @Test
    fun pinDotsRenderWithDefaultAndCustomTags() {
        setContent {
            androidx.compose.foundation.layout.Column {
                PinDots(filled = 2, total = 4)
                PinDots(filled = 1, total = 4, tag = "pin_setup_dots")
            }
        }
        compose.onNodeWithTag("lock_pin_dots").assertExists()
        compose.onNodeWithTag("pin_setup_dots").assertExists()
    }
}
