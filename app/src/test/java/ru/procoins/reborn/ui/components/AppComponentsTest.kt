package ru.procoins.reborn.ui.components

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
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
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.uiRow

/** AppComponents: карточка, строки операций, состояния загрузки/ошибки и переключатели. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AppComponentsTest : ComposeTestBase() {

    @Test
    fun cardContainerIsLowestInLightAndLowInDark() {
        val light = lightColorScheme(
            surface = Color(0xFFFFF8F6),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFFF1EC),
        )
        val dark = darkColorScheme(
            surface = Color(0xFF1D100C),
            surfaceContainerLowest = Color(0xFF170B07),
            surfaceContainerLow = Color(0xFF261814),
        )
        assertEquals(light.surfaceContainerLowest, cardContainerColor(light))
        assertEquals(dark.surfaceContainerLow, cardContainerColor(dark))
    }

    @Test
    fun cardAndSectionHeaderRenderUppercasedTitle() {
        setContent {
            AppCard {
                SectionHeader("Заголовок")
            }
        }
        compose.onNodeWithText("ЗАГОЛОВОК").assertIsDisplayed()
    }

    @Test
    fun transactionRowShowsFieldsTagsAmountAndEmitsClick() {
        var clicked = false
        setContent {
            TransactionListRow(
                row = uiRow(tags = listOf("еда", "кафе")),
                onClick = { clicked = true },
            )
        }
        compose.onNodeWithText("Кофе").assertIsDisplayed()
        compose.onNodeWithText("Кафе").assertIsDisplayed()
        compose.onNodeWithText("#еда").assertIsDisplayed()
        compose.onNodeWithText("#кафе").assertIsDisplayed()
        compose.onNodeWithText("#еда · #кафе").assertDoesNotExist()
        compose.onNodeWithText("−100 ₽").assertIsDisplayed()
        compose.onNodeWithTag("transaction_row_1").assertHasClickAction().performClick()
        assertTrue(clicked)
    }

    @Test
    fun transactionRowWithoutTitleFallsBackToUntitledString() {
        setContent {
            TransactionListRow(row = uiRow(title = null), onClick = null)
        }
        compose.onNodeWithText(text(R.string.transaction_untitled)).assertIsDisplayed()
        compose.onNodeWithTag("transaction_row_1").assertHasNoClickAction()
    }

    @Test
    fun incomeRowShowsPlusSign() {
        setContent {
            TransactionListRow(
                row = uiRow(amount = 250.0, kind = TransactionKind.Income),
                onClick = {},
            )
        }
        compose.onNodeWithText("+250 ₽").assertIsDisplayed()
    }

    @Test
    fun splitRowShowsPartsLabelAndEmitsClick() {
        var clicked = false
        val row = uiRow(
            id = "split:1",
            title = "Продукты",
            editable = false,
            children = listOf(
                uiRow(id = "2", title = "Хлеб", amount = 50.0),
                uiRow(id = "3", title = "Молоко", amount = 50.0),
            ),
        )
        setContent {
            SplitTransactionRow(row = row, onClick = { clicked = true })
        }
        compose.onNodeWithText("Продукты").assertIsDisplayed()
        compose.onNodeWithText(plural(R.plurals.transaction_split_parts, 2, 2)).assertIsDisplayed()
        compose.onNodeWithTag("transaction_split_split:1").performClick()
        assertTrue(clicked)
    }

    @Test
    fun tabTopBarShowsBrandAndBellAvatarCallbacks() {
        var notifications = 0
        var settings = 0
        setContent {
            CompositionLocalProvider(
                LocalTabChrome provides TabChrome(
                    avatarInitial = "A",
                    onNotifications = { notifications++ },
                    onSettings = { settings++ },
                ),
            ) {
                AppScreenScaffold(title = "Заголовок", tabTopBar = true) { }
            }
        }
        compose.onNodeWithText("GoPinkMoney").assertIsDisplayed()
        compose.onNodeWithTag("action_notifications").assertHasClickAction().performClick()
        compose.onNodeWithTag("action_settings").assertHasClickAction().performClick()
        assertEquals(1, notifications)
        assertEquals(1, settings)
    }

    @Test
    fun loadingStateShowsIndicatorAndCaption() {
        setContent { LoadingState() }
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.loading)).assertIsDisplayed()
    }

    @Test
    fun errorStateResolvesTextAndEmitsRetry() {
        var retried = false
        setContent {
            ErrorState(
                text = UiText.Res(R.string.error_network),
                onRetry = { retried = true },
            )
        }
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").assertHasClickAction().performClick()
        assertTrue(retried)
    }

    @Test
    fun emptyStateShowsText() {
        setContent { EmptyState("Пока пусто") }
        compose.onNodeWithText("Пока пусто").assertIsDisplayed()
    }

    @Test
    fun emptyStateShowsActionHint() {
        setContent { EmptyState("Пока пусто", hint = "Нажмите +, чтобы добавить") }
        compose.onNodeWithText("Пока пусто").assertIsDisplayed()
        compose.onNodeWithText("Нажмите +, чтобы добавить").assertIsDisplayed()
    }

    @Test
    fun switchRowShowsHintAndToggles() {
        var checked by mutableStateOf(false)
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
                switchTag = "switch_auto",
            )
        }
        compose.onNodeWithText("Автосинхронизация").assertIsDisplayed()
        compose.onNodeWithText("Каждые 6 часов").assertIsDisplayed()
        compose.onNodeWithTag("switch_auto").performClick()
        assertEquals(1, changes)
        assertTrue(checked)
    }

    @Test
    fun keyValueRowShowsLabelAndValue() {
        setContent {
            KeyValueRow(label = "Активных операций", value = "12")
        }
        compose.onNodeWithText("Активных операций").assertIsDisplayed()
        compose.onNodeWithText("12").assertIsDisplayed()
    }

    @Test
    fun categoryStructureRowShowsNameAndShareValue() {
        setContent {
            CategoryStructureRow(
                slice = ru.procoins.reborn.ui.model.CategorySliceUi(
                    categoryId = "c1",
                    name = "Продукты",
                    color = "",
                    amount = 440.0,
                    share = 0.5f,
                ),
                index = 0,
                value = "440 ₽ · 50%",
            )
        }
        compose.onNodeWithText("Продукты").assertIsDisplayed()
        compose.onNodeWithText("440 ₽ · 50%").assertIsDisplayed()
    }
}