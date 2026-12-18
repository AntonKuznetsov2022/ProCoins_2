package ru.procoins.reborn.ui.components

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.Modifier
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.ui.ComposeTestBase

/** AppFields: ввод, подпись, плейсхолдер, select-меню, поиск с очисткой и метки. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AppFieldsTest : ComposeTestBase() {

    @Test
    fun textFieldShowsLabelPlaceholderAndEmitsInput() {
        var value by mutableStateOf("")
        val changes = mutableListOf<String>()
        setContent {
            AppTextField(
                value = value,
                onValueChange = {
                    changes += it
                    value = it
                },
                label = "Email",
                placeholder = "Введите email",
                testTag = "field_email",
            )
        }
        compose.onNodeWithText("EMAIL").assertIsDisplayed()
        compose.onNodeWithText("Введите email").assertIsDisplayed()
        compose.onNodeWithTag("field_email").performTextInput("user@example.com")
        assertEquals(listOf("user@example.com"), changes)
        compose.onNodeWithTag("field_email").assertTextContains("user@example.com")
    }

    @Test
    fun disabledTextFieldIsNotEditable() {
        setContent {
            AppTextField(
                value = "текст",
                onValueChange = {},
                label = null,
                enabled = false,
                testTag = "field_disabled",
            )
        }
        compose.onNodeWithTag("field_disabled").assertIsNotEnabled()
    }

    @Test
    fun selectFieldShowsValueAndOpensMenuToEmitSelection() {
        var expanded by mutableStateOf(false)
        var picked: String? = null
        setContent {
            AppSelectField(
                value = "Карта",
                label = "Счёт",
                expanded = expanded,
                onExpandedChange = { expanded = it },
                testTag = "field_account",
            ) {
                DropdownMenuItem(
                    text = { Text("Наличные") },
                    onClick = {
                        picked = "cash"
                        expanded = false
                    },
                    modifier = Modifier.testTag("option_cash"),
                )
            }
        }
        compose.onNodeWithText("СЧЁТ").assertIsDisplayed()
        compose.onNodeWithText("Карта").assertIsDisplayed()
        compose.onNodeWithTag("field_account").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Наличные").assertIsDisplayed()
        compose.onNodeWithTag("option_cash").performClick()
        assertEquals("cash", picked)
    }

    @Test
    fun searchFieldFiltersInputAndClearActionEmitsEmpty() {
        val changes = mutableListOf<String>()
        setContent {
            AppSearchField(
                value = "",
                onValueChange = { changes += it },
                placeholder = "Поиск операций…",
                testTag = "field_search",
            )
        }
        compose.onNodeWithText("Поиск операций…").assertIsDisplayed()
        compose.onNodeWithTag("field_search").performTextInput("кофе")
        assertEquals("кофе", changes.last())
        compose.waitForIdle()
        compose.onNode(hasClickAction() and hasOnClickLabel(text(R.string.action_clear))).performClick()
        assertEquals("", changes.last())
    }

    @Test
    fun tagPickerShowsSelectedTagsAndTogglesOption() {
        val toggled = mutableListOf<String>()
        setContent {
            TagPickerField(
                tags = listOf(Tag("t1", "еда"), Tag("t2", "кафе")),
                selectedTagIds = setOf("t1"),
                onToggle = { toggled += it },
                onCreate = {},
            )
        }
        compose.onNodeWithText("Метки").assertIsDisplayed()
        compose.onNodeWithText("еда").assertIsDisplayed()
        compose.onNodeWithTag("field_tags").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tag_option_t2").performClick()
        assertEquals(listOf("t2"), toggled)
    }

    @Test
    fun tagPickerCreatesNewTagFromSearch() {
        val created = mutableListOf<String>()
        setContent {
            TagPickerField(
                tags = listOf(Tag("t1", "еда")),
                selectedTagIds = emptySet(),
                onToggle = {},
                onCreate = { created += it },
            )
        }
        compose.onNodeWithTag("field_tags").performTextInput("спорт")
        compose.waitForIdle()
        compose.onNodeWithTag("tag_create").performClick()
        assertEquals(listOf("спорт"), created)
    }

    @Test
    fun multilineFieldBoxAllowsGrowingContent() {
        setContent {
            AppFieldBox(singleLine = false) {
                Text("Позиция чека", modifier = Modifier.testTag("multiline_field"))
            }
        }
        compose.onNodeWithTag("multiline_field").assertIsDisplayed()
    }

    private fun hasOnClickLabel(label: String): SemanticsMatcher =
        SemanticsMatcher("OnClick label = $label") { node ->
            node.config.getOrNull(SemanticsActions.OnClick)?.label == label
        }
}
