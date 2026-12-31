package ru.procoins.reborn.ui.screens.quickadd

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.AccountIconUi
import ru.procoins.reborn.ui.model.UiText

/** Экран новой статьи: заголовок по виду, поля, иконки, ошибки и события. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class CategoryCreateScreenTest : ComposeTestBase() {

    private val icons = listOf(
        AccountIconUi("icon-card", "CreditCard", IconStyle.Outlined, "Банковская карта"),
        AccountIconUi("icon-other", "MoreHoriz", IconStyle.Outlined, "Другое"),
    )

    private fun content(
        kind: CategoryKind = CategoryKind.Expense,
        state: CategoryCreateUiState = contentState(),
        onEvent: (CategoryCreateUiEvent) -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        setContent {
            CategoryCreateContent(
                kind = kind,
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = onEvent,
                onBack = onBack,
            )
        }
    }

    private fun contentState(
        name: String = "",
        iconId: String = "icon-other",
        nameError: Boolean = false,
        saving: Boolean = false,
        icons: List<AccountIconUi> = this.icons,
    ) = CategoryCreateUiState.Content(
        name = name,
        icons = icons,
        iconId = iconId,
        nameError = nameError,
        saving = saving,
    )

    @Test
    fun loadingShowsTitleAndProgress() {
        content(state = CategoryCreateUiState.Loading)
        compose.onNodeWithText(text(R.string.quickadd_create_expense_title)).assertIsDisplayed()
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.action_back)).assertIsDisplayed()
    }

    @Test
    fun incomeKindUsesIncomeTitle() {
        content(kind = CategoryKind.Income, state = CategoryCreateUiState.Loading)
        compose.onNodeWithText(text(R.string.quickadd_create_income_title)).assertIsDisplayed()
    }

    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<CategoryCreateUiEvent>()
        content(
            state = CategoryCreateUiState.Error(UiText.Res(R.string.error_network)),
            onEvent = { events += it },
        )
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<CategoryCreateUiEvent>(CategoryCreateUiEvent.Retry), events)
    }

    @Test
    fun contentShowsFieldIconsAndSave() {
        content(state = contentState(name = "Продукты"))
        compose.onNodeWithText(text(R.string.quickadd_create_expense_title)).assertIsDisplayed()
        compose.onNodeWithTag("field_category_name").assertIsDisplayed()
        compose.onNodeWithContentDescription("Банковская карта").assertExists()
        compose.onNodeWithContentDescription("Другое").assertExists()
        compose.onNodeWithText(text(R.string.action_save).uppercase()).performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun emptyIconsHideIconPicker() {
        content(state = contentState(icons = emptyList()))
        compose.onNodeWithTag("field_category_name").assertIsDisplayed()
        compose.onNodeWithContentDescription("Другое").assertDoesNotExist()
    }

    @Test
    fun backCallsOnBack() {
        var backs = 0
        content(onBack = { backs++ })
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        assertEquals(1, backs)
    }

    @Test
    fun nameEditEmitsNameChanged() {
        val events = mutableListOf<CategoryCreateUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithTag("field_category_name").performTextReplacement("Аптека")
        assertEquals(listOf<CategoryCreateUiEvent>(CategoryCreateUiEvent.NameChanged("Аптека")), events)
    }

    @Test
    fun iconClickEmitsIconSelected() {
        val events = mutableListOf<CategoryCreateUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithContentDescription("Банковская карта").performClick()
        assertEquals(
            listOf<CategoryCreateUiEvent>(CategoryCreateUiEvent.IconSelected("icon-card")),
            events,
        )
    }

    @Test
    fun saveEmitsSaveEvent() {
        val events = mutableListOf<CategoryCreateUiEvent>()
        content(onEvent = { events += it })
        compose.onNodeWithText(text(R.string.action_save).uppercase()).performScrollTo()
            .performClick()
        assertEquals(listOf<CategoryCreateUiEvent>(CategoryCreateUiEvent.Save), events)
    }

    @Test
    fun nameErrorShowsMessageUnderField() {
        content(state = contentState(nameError = true))
        compose.onNodeWithText(text(R.string.quickadd_create_name_required)).assertIsDisplayed()
    }

    @Test
    fun savingDisablesSaveButton() {
        content(state = contentState(saving = true))
        compose.onNodeWithTag("category_create_save").assertIsNotEnabled()
    }
}
