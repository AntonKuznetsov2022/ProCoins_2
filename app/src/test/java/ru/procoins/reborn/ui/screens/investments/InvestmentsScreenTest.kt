package ru.procoins.reborn.ui.screens.investments

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.SecurityType
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText

/** Экран «Инвестиции» без отдельного входа: бумаги, курсы, операции, шторка и форма. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class InvestmentsScreenTest : ComposeTestBase() {

    @Test
    fun `загрузка показывает индикатор, а назад возвращает в настройки`() {
        var backs = 0
        setContent {
            InvestmentsContent(
                state = InvestmentsUiState.Loading,
                snackbarHostState = SnackbarHostState(),
                onEvent = {},
                onBack = { backs++ },
            )
        }
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithTag("action_back").performClick()
        assertTrue(backs == 1)
    }

    @Test
    fun `ошибка показывает текст и кнопку повтора`() {
        val events = mutableListOf<InvestmentsUiEvent>()
        setContent {
            InvestmentsContent(
                state = InvestmentsUiState.Error(UiText.Res(R.string.error_unexpected)),
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = {},
            )
        }
        compose.onNodeWithText(text(R.string.error_unexpected)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertTrue(events.contains(InvestmentsUiEvent.Retry))
    }

    @Test
    fun `экран открывается списком бумаг без формы входа`() {
        setContent {
            InvestmentsContent(
                state = contentState(mode = InvestmentsMode.List),
                snackbarHostState = SnackbarHostState(),
                onEvent = {},
                onBack = {},
            )
        }
        compose.onNodeWithText(text(R.string.invest_title)).assertIsDisplayed()
        compose.onNodeWithTag("invest_login_login").assertDoesNotExist()
        compose.onNodeWithTag("invest_login_submit").assertDoesNotExist()
    }

    @Test
    fun `пустой список бумаг и пустой поиск с баннером ошибки`() {
        val events = mutableListOf<InvestmentsUiEvent>()
        var state by mutableStateOf(
            contentState(
                mode = InvestmentsMode.List,
                allSecurities = emptyList(),
                securities = emptyList(),
            )
        )
        setContent {
            InvestmentsContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = {},
            )
        }
        compose.onNodeWithText(text(R.string.invest_no_securities)).assertIsDisplayed()

        compose.runOnIdle {
            state = contentState(
                mode = InvestmentsMode.List,
                allSecurities = listOf(securityRow("SBER")),
                securities = emptyList(),
                query = "zzz",
                refreshError = UiText.Res(R.string.error_network),
            )
        }
        compose.onNodeWithText(text(R.string.invest_search_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("invest_search").performTextInput("a")
        compose.onNodeWithTag("invest_filter_bond").performClick()
        assertTrue(events.any { it is InvestmentsUiEvent.QueryChanged })
        assertTrue(events.contains(InvestmentsUiEvent.TypeFilterChanged(SecurityType.Bond)))
    }

    @Test
    fun `курсы показывают строки, а пустой список — заглушку`() {
        var state by mutableStateOf(
            contentState(
                mode = InvestmentsMode.List,
                tab = InvestmentsTab.Rates,
                rates = listOf(
                    InvestmentRateRow("USD", 82.0458),
                    InvestmentRateRow("EUR", 87.6085),
                ),
            )
        )
        setContent {
            InvestmentsContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = {},
                onBack = {},
            )
        }
        compose.onNodeWithTag("invest_rate_USD").assertIsDisplayed()
        compose.onNodeWithTag("invest_rate_EUR").assertIsDisplayed()

        compose.runOnIdle { state = state.copy(rates = emptyList()) }
        compose.onNodeWithText(text(R.string.invest_no_rates)).assertIsDisplayed()
    }

    @Test
    fun `операции — без логина и выхода, пустое состояние и добавление`() {
        val events = mutableListOf<InvestmentsUiEvent>()
        val state = contentState(
            mode = InvestmentsMode.List,
            tab = InvestmentsTab.Operations,
            operations = emptyList(),
        )
        setContent {
            InvestmentsContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = {},
            )
        }
        compose.onNodeWithText("user@gopinkmoney.ru").assertDoesNotExist()
        compose.onNodeWithTag("invest_logout").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.invest_operations_empty)).assertIsDisplayed()
        compose.onNodeWithText("Добавьте первую покупку, продажу, дивиденд или комиссию.").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.invest_add_operation)).assertIsDisplayed()
        val emptyBounds = compose.onNodeWithText(text(R.string.invest_operations_empty))
            .fetchSemanticsNode().boundsInRoot
        val fabBounds = compose.onNodeWithTag("invest_add_operation").fetchSemanticsNode().boundsInRoot
        val rootBounds = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(emptyBounds.bottom <= fabBounds.top)
        assertEquals(
            (rootBounds.left + rootBounds.right) / 2f,
            (fabBounds.left + fabBounds.right) / 2f,
            2f,
        )
        compose.onNodeWithTag("invest_add_operation").performClick()
        assertTrue(events.contains(InvestmentsUiEvent.AddOperation))
    }

    @Test
    fun `операции разных типов показывают сумму, подпись и открываются`() {
        val events = mutableListOf<InvestmentsUiEvent>()
        val operations = listOf(
            operation("op-buy", "buy", account = "Брокерский"),
            operation("op-sell", "sell", account = ""),
            operation("op-dividend", "dividend"),
            operation("op-fee", "fee"),
            operation("op-other", "other"),
        )
        val state = contentState(
            mode = InvestmentsMode.List,
            tab = InvestmentsTab.Operations,
            operations = operations,
        )
        setContent {
            InvestmentsContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = {},
            )
        }
        operations.forEach { op ->
            compose.onNodeWithTag("invest_operation_${op.clientId}").assertIsDisplayed()
        }
        compose.onNodeWithTag("invest_add_operation").assertIsDisplayed()
        compose.onNodeWithTag("invest_operation_op-buy").performClick()
        assertTrue(events.contains(InvestmentsUiEvent.OperationOpen("op-buy")))
    }

    @Test
    fun `тап по бумаге просит открыть карточку в нижней шторке`() {
        val events = mutableListOf<InvestmentsUiEvent>()
        val security = securityRow("SBER")
        setContent {
            InvestmentsContent(
                state = contentState(
                    mode = InvestmentsMode.List,
                    allSecurities = listOf(security),
                    securities = listOf(security),
                ),
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = {},
            )
        }
        compose.onNodeWithTag("invest_security_SBER").performClick()
        assertTrue(events.contains(InvestmentsUiEvent.SecurityOpen("SBER")))
    }

    @Test
    fun `карточка бумаги показывается шторкой поверх списка, а не отдельным экраном`() {
        var state by mutableStateOf(
            contentState(
                mode = InvestmentsMode.List,
                allSecurities = listOf(securityRow("SBER")),
                securities = listOf(securityRow("SBER")),
                selectedSecurity = securityRow("SBER", type = SecurityType.Stock),
            )
        )
        setContent {
            InvestmentsContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = {},
                onBack = {},
            )
        }
        compose.waitForIdle()
        compose.onNodeWithTag("invest_security_sheet").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.invest_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.invest_price).uppercase()).assertIsDisplayed()
        compose.onNode(
            matcher = hasTestTag("invest_security_sheet") and hasAnyDescendant(hasText("Бумага SBER")),
            useUnmergedTree = true,
        ).assertIsDisplayed()

        val cards = listOf(
            securityRow("FUND", type = SecurityType.Fund, price = 12.5, change = -0.4, changePct = -3.1),
            securityRow(
                "BOND",
                type = SecurityType.Bond,
                price = null,
                change = null,
                changePct = null,
                bondType = "ОФЗ",
                accruedInt = 12.34,
            ),
            securityRow("INDEX", type = SecurityType.Index, price = 2206.22, change = 24.45, changePct = 1.12),
            securityRow("OTHER", type = SecurityType.Other, price = 1.0, change = 0.0, changePct = 0.0),
        )
        cards.forEach { card ->
            compose.runOnIdle {
                state = state.copy(selectedSecurity = card)
            }
            compose.waitForIdle()
            compose.onNodeWithText("Бумага ${card.secid}").assertIsDisplayed()
        }
        compose.runOnIdle { state = state.copy(selectedSecurity = cards[1]) }
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.invest_accrued)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.invest_bond_type)).assertIsDisplayed()

        compose.runOnIdle { state = state.copy(selectedSecurity = null) }
        compose.waitForIdle()
        compose.onNodeWithTag("invest_security_sheet").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.invest_title)).assertIsDisplayed()
    }

    @Test
    fun `форма принимает ввод, выбор бумаги, типа и сохранение`() {
        val events = mutableListOf<InvestmentsUiEvent>()
        val state = contentState(
            mode = InvestmentsMode.Form,
            allSecurities = listOf(securityRow("SBER")),
            form = InvestmentFormState(
                type = "buy",
                security = "SBER",
                account = "Брокерский",
                qty = "10",
                price = "270",
                value = "2700",
                data = "2026-12-25",
                time = "15:00",
            ),
        )
        setContent {
            InvestmentsContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = {},
            )
        }
        compose.onNodeWithTag("invest_form_type_sell").performClick()
        compose.onNodeWithTag("invest_form_security").performClick()
        compose.onNodeWithTag("invest_form_security_option_SBER").performClick()
        compose.onNodeWithTag("invest_form_account").performTextInput("x")
        compose.onNodeWithTag("invest_form_qty").performTextInput("1")
        compose.onNodeWithTag("invest_form_price").performTextInput("2")
        compose.onNodeWithTag("invest_form_value").performTextInput("3")
        compose.onNodeWithTag("invest_form_time").performTextInput("4")
        compose.onNodeWithTag("invest_form_save").performClick()
        compose.onNodeWithTag("action_back").performClick()

        assertTrue(events.contains(InvestmentsUiEvent.FormTypeChanged("sell")))
        assertTrue(events.contains(InvestmentsUiEvent.FormSecurityChanged("SBER")))
        assertTrue(events.any { it is InvestmentsUiEvent.FormAccountChanged })
        assertTrue(events.any { it is InvestmentsUiEvent.FormQtyChanged })
        assertTrue(events.any { it is InvestmentsUiEvent.FormPriceChanged })
        assertTrue(events.any { it is InvestmentsUiEvent.FormValueChanged })
        assertTrue(events.any { it is InvestmentsUiEvent.FormTimeChanged })
        assertTrue(events.contains(InvestmentsUiEvent.FormSave))
        assertTrue(events.contains(InvestmentsUiEvent.FormBack))
    }

    @Test
    fun `форма знает неизвестный тип и открывает выбор даты`() {
        val events = mutableListOf<InvestmentsUiEvent>()
        val state = contentState(
            mode = InvestmentsMode.Form,
            allSecurities = listOf(securityRow("SBER")),
            form = InvestmentFormState(
                type = "other",
                security = "SBER",
                value = "100",
                data = "2026-12-25",
                time = "15:00",
            ),
        )
        setContent {
            InvestmentsContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = {},
            )
        }
        compose.onNodeWithTag("invest_form_type_other").assertIsDisplayed()
        compose.onNodeWithTag("invest_form_date").performClick()
        compose.waitForIdle()
        assertTrue(events.isEmpty())
    }

    @Test
    fun `редактирование показывает ошибку и удаляет через подтверждение`() {
        val events = mutableListOf<InvestmentsUiEvent>()
        val state = contentState(
            mode = InvestmentsMode.Form,
            form = InvestmentFormState(
                clientId = "cid-1",
                type = "dividend",
                security = "SBER",
                account = "Брокерский",
                value = "100",
                data = "2026-12-25",
                time = "15:00",
                error = UiText.Res(R.string.invest_error_qty),
            ),
        )
        setContent {
            InvestmentsContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = { events += it },
                onBack = {},
            )
        }
        compose.onNodeWithText(text(R.string.invest_error_qty)).assertIsDisplayed()
        compose.onNodeWithTag("invest_form_qty").assertDoesNotExist()
        compose.onNodeWithTag("invest_form_delete").performClick()
        compose.onNodeWithText(text(R.string.invest_delete_title)).assertIsDisplayed()
        compose.onNodeWithTag("action_dismiss").performClick()
        compose.onNodeWithText(text(R.string.invest_delete_title)).assertDoesNotExist()

        compose.onNodeWithTag("invest_form_delete").performClick()
        compose.onNodeWithTag("action_confirm").performClick()
        assertTrue(events.contains(InvestmentsUiEvent.FormDelete))
    }

    private fun contentState(
        mode: InvestmentsMode,
        tab: InvestmentsTab = InvestmentsTab.Securities,
        query: String = "",
        typeFilter: SecurityType? = null,
        rates: List<InvestmentRateRow> = emptyList(),
        allSecurities: List<InvestmentSecurityRow> = emptyList(),
        securities: List<InvestmentSecurityRow> = allSecurities,
        operations: List<InvestmentRow> = emptyList(),
        selectedSecurity: InvestmentSecurityRow? = null,
        form: InvestmentFormState? = null,
        refreshError: UiText? = null,
    ): InvestmentsUiState.Content = InvestmentsUiState.Content(
        mode = mode,
        tab = tab,
        query = query,
        typeFilter = typeFilter,
        rates = rates,
        securities = securities,
        allSecurities = allSecurities,
        operations = operations,
        selectedSecurity = selectedSecurity,
        form = form,
        refreshError = refreshError,
    )

    private fun securityRow(
        secid: String,
        type: SecurityType = SecurityType.Stock,
        price: Double? = 277.98,
        change: Double? = 3.2,
        changePct: Double? = 1.1646,
        bondType: String = "",
        accruedInt: Double? = null,
    ): InvestmentSecurityRow = InvestmentSecurityRow(
        secid = secid,
        shortName = "Бумага $secid",
        type = type,
        price = price,
        change = change,
        changePct = changePct,
        bondType = bondType,
        accruedInt = accruedInt,
    )

    private fun operation(
        clientId: String,
        type: String,
        account: String = "Брокерский",
    ): InvestmentRow = InvestmentRow(
        clientId = clientId,
        type = type,
        security = "SBER",
        account = account,
        qty = 10.0,
        price = 270.0,
        value = 2700.0,
        data = "2026-12-12",
        time = "14:30",
    )
}
