package ru.procoins.reborn.ui.components

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.ui.ComposeTestBase

/**
 * AppSwitchRow: интерактивный элемент — строка целиком (§11.14). TalkBack читает одну
 * merged-ноду «подпись, пояснение, состояние», у переключателя нет отдельного «On»,
 * которое у двух включённых строк становится дубликатом speakable-текста (ATF, задача #272).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AppSwitchRowTest : ComposeTestBase() {

    @Test
    fun tapOnTitleTogglesRow() {
        var checked = false
        var changes = 0
        setContent {
            AppSwitchRow(
                title = "Автосинхронизация",
                hint = "Каждые 6 часов",
                checked = checked,
                onCheckedChange = {
                    changes++
                    checked = it
                },
                switchTag = "switch_row",
            )
        }
        compose.onNodeWithText("Автосинхронизация").performClick()
        assertEquals(1, changes)
        assertTrue(checked)
    }

    @Test
    fun rowUnderTagIsSwitchWithToggleAction() {
        setContent {
            AppSwitchRow(
                title = "Блокировка приложения",
                checked = true,
                onCheckedChange = {},
                switchTag = "switch_row",
            )
        }
        compose.onNodeWithTag("switch_row")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
    }

    @Test
    fun titleAndHintStayVisible() {
        setContent {
            AppSwitchRow(
                title = "Автосинхронизация",
                hint = "Каждые 6 часов",
                checked = false,
                onCheckedChange = {},
            )
        }
        compose.onNodeWithText("Автосинхронизация").assertIsDisplayed()
        compose.onNodeWithText("Каждые 6 часов").assertIsDisplayed()
    }
}
