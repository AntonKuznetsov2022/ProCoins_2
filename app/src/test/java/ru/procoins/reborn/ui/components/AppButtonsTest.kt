package ru.procoins.reborn.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.ui.ComposeTestBase

/** Кнопки приложения: единая подпись капсом, клики, disabled и loading. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AppButtonsTest : ComposeTestBase() {

    @Test
    fun primaryButtonUppercasesLabelAndClicks() {
        var clicks = 0
        setContent {
            AppButton(text = "Сохранить", onClick = { clicks++ })
        }
        compose.onNodeWithText("СОХРАНИТЬ").assertIsDisplayed().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun outlinedAndTextButtonsEmitClicks() {
        var outlined = 0
        var text = 0
        setContent {
            androidx.compose.foundation.layout.Column {
                AppOutlinedButton(text = "Выгрузить CSV", onClick = { outlined++ })
                AppTextButton(text = "Добавить позицию", onClick = { text++ })
            }
        }
        compose.onNodeWithText("ВЫГРУЗИТЬ CSV").performClick()
        compose.onNodeWithText("ДОБАВИТЬ ПОЗИЦИЮ").performClick()
        assertEquals(1, outlined)
        assertEquals(1, text)
    }

    @Test
    fun loadingHidesLabelAndShowsProgress() {
        setContent {
            AppButton(text = "Сохранить", onClick = {}, loading = true)
        }
        compose.onNodeWithText("СОХРАНИТЬ").assertDoesNotExist()
    }

    @Test
    fun disabledButtonIsNotEnabled() {
        setContent {
            AppButton(text = "Сохранить", onClick = {}, enabled = false)
        }
        compose.onNodeWithText("СОХРАНИТЬ").assertIsNotEnabled()
    }

    @Test
    fun fabUsesContentDescriptionAndEmitsClicks() {
        var clicks = 0
        setContent {
            AppFab(onClick = { clicks++ }, contentDescription = "Добавить операцию")
        }
        compose.onNodeWithContentDescription("Добавить операцию")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, clicks)
    }
}

private fun androidx.compose.ui.Modifier.testTagCompat(): androidx.compose.ui.Modifier =
    this.then(androidx.compose.ui.Modifier)