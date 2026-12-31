package ru.procoins.reborn.ui.screens.form

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptItem
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.format.receiptStamp
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.theme.AppType

/** Форма операции: Loading/Content, вид операции, поля, позиции, чек, удаление и сохранение. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class TransactionFormScreenTest : ComposeTestBase() {

    private val account = Category("a1", "Карта", "purse", "", "RUB")
    private val cash = Category("a2", "Наличные", "purse", "", "RUB")
    private val products = Category("c1", "Продукты", "expense", "", "RUB")
    private val cafe = Category("c2", "Кафе", "expense", "", "RUB")
    private val salary = Category("i1", "Зарплата", "profit", "", "RUB")
    private val bonus = Category("i2", "Премия", "profit", "", "RUB")
    private val subcategory = Subcategory("s1", "Молочные", "c1")

    private fun form(
        kind: TransactionKind = TransactionKind.Expense,
        isEditing: Boolean = false,
        amount: String = "100",
        lines: List<FormLineUi> = listOf(FormLineUi(key = "l1", subcategoryId = "", amount = "100")),
        description: String = "",
        saving: Boolean = false,
        error: UiText? = null,
        receipt: ReceiptQr? = null,
        receiptLoading: Boolean = false,
    ) = FormUiState.Content(
        kind = kind,
        isEditing = isEditing,
        accounts = listOf(account, cash),
        categories = listOf(products, cafe),
        destinations = listOf(account, cash),
        accountId = "a1",
        destinationId = if (kind == TransactionKind.Transfer) "a2" else "",
        categoryId = "c1",
        amount = amount,
        allSubcategories = listOf(subcategory),
        currency = "RUB",
        date = "2026-10-24",
        description = description,
        lines = lines,
        saving = saving,
        error = error,
        receipt = receipt,
        receiptLoading = receiptLoading,
    )

    private fun receiptQr() = ReceiptQr(
        date = "2026-10-24",
        time = "14:00",
        total = 150.0,
        fiscalNumber = "fn",
        fiscalDocument = "i",
        fiscalSign = "fp",
        operationType = "1",
        raw = "t=20261024T1400&s=150&fn=fn&i=i&fp=fp",
    )

    private fun content(
        state: FormUiState,
        events: MutableList<FormUiEvent> = mutableListOf(),
        scans: IntArray = IntArray(1),
        onDone: () -> Unit = {},
    ) {
        setContent {
            TransactionFormContent(
                state = state,
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onEvent = { events += it },
                onScanReceipt = { scans[0]++ },
                onDone = onDone,
            )
        }
    }

    @Test
    fun incomeFormShowsCategoryThenAccountWithoutPositionsOrReceipt() {
        val events = mutableListOf<FormUiEvent>()
        val state = form(
            kind = TransactionKind.Income,
            lines = listOf(FormLineUi(key = "l1", subcategoryId = "", amount = "350")),
        ).copy(
            categories = listOf(salary, bonus),
            categoryId = "i1",
        )
        content(state, events)

        compose.onNodeWithTag("form_kind_Income").assertIsDisplayed()
        compose.onNodeWithText("С категории").assertDoesNotExist()
        compose.onNodeWithText("На счёт").assertDoesNotExist()
        compose.onNodeWithText("Зарплата").assertExists()
        compose.onNodeWithText("Карта").assertExists()
        compose.onNodeWithTag("form_category").assertExists()
        compose.onNodeWithTag("form_account").assertExists()
        // По макету статьи идут раньше счёта.
        val categoryTop = compose.onNodeWithTag("form_category").fetchSemanticsNode().boundsInRoot.top
        val accountTop = compose.onNodeWithTag("form_account").fetchSemanticsNode().boundsInRoot.top
        assertTrue(categoryTop < accountTop)
        compose.onNodeWithTag("form_amount").assertTextContains("350")
        compose.onNodeWithTag("form_scan").assertDoesNotExist()
        compose.onNodeWithTag("form_line_category_l1").assertDoesNotExist()
        compose.onNodeWithTag("form_add_line").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.form_save_income)).assertExists()
        // У дохода позиций нет, поэтому комментарий остаётся общим полем сверху.
        compose.onNodeWithTag("form_description").assertExists()

        compose.onNodeWithTag("form_amount").performTextReplacement("351")
        assertEquals(FormUiEvent.LineAmountChanged("l1", "351"), events.last())
    }

    @Test
    fun amountCardHasNoPlusButton() {
        val state = form(
            kind = TransactionKind.Income,
            lines = listOf(FormLineUi(key = "l1", subcategoryId = "", amount = "")),
        ).copy(
            categories = listOf(salary, bonus),
            categoryId = "i1",
        )
        content(state)

        compose.onNodeWithTag("form_amount_plus").assertDoesNotExist()
    }

    @Test
    fun accountAndCategoryOpenSheetsWithSelectedOptionAndEmitChoice() {
        val events = mutableListOf<FormUiEvent>()
        content(
            form().copy(accountBalances = mapOf("a1" to 1_234.0, "a2" to 500.0)),
            events,
        )

        compose.onNodeWithTag("form_account").performClick()
        compose.waitForIdle()
        // Счёт «Наличные» есть в шторке, текущий «Карта» выделен; справа — остатки.
        compose.onNodeWithTag("form_account_option_a2").assertExists()
        compose.onNodeWithTag("form_account_option_a2").assertTextContains(Money.format(500.0))
        compose.onNodeWithTag("form_account_option_a1").assertIsSelected()
        compose.onNodeWithTag("form_account_option_a2").performClick()
        assertEquals(FormUiEvent.AccountSelected("a2"), events.last())

        compose.onNodeWithTag("form_category").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_category_option_c2").assertExists()
        compose.onNodeWithTag("form_category_option_c1").assertIsSelected()
        compose.onNodeWithTag("form_category_option_c2").performClick()
        assertEquals(FormUiEvent.CategorySelected("c2"), events.last())
    }

    @Test
    fun incomeAccountSheetShowsBalances() {
        val state = form(
            kind = TransactionKind.Income,
            lines = listOf(FormLineUi(key = "l1", subcategoryId = "", amount = "500")),
        ).copy(
            categories = listOf(salary, bonus),
            categoryId = "i1",
            accountBalances = mapOf("a1" to 1_234.0, "a2" to 500.0),
        )
        content(state)

        compose.onNodeWithTag("form_account").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_account_option_a2").assertTextContains(Money.format(500.0))
        compose.onNodeWithTag("form_account_option_a1").assertTextContains(Money.format(1_234.0))
    }

    @Test
    fun transferAccountSheetsShowBalances() {
        val events = mutableListOf<FormUiEvent>()
        val state = form(
            kind = TransactionKind.Transfer,
            amount = "500",
            lines = emptyList(),
        ).copy(accountBalances = mapOf("a1" to 1_234.0, "a2" to 500.0))
        content(state, events)

        compose.onNodeWithTag("form_account").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_account_option_a2").assertTextContains(Money.format(500.0))
        compose.onNodeWithTag("form_account_option_a1").performClick()
        compose.onNodeWithTag("form_destination").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_destination_option_a2").assertTextContains(Money.format(500.0))
        compose.onNodeWithTag("form_destination_option_a1").assertTextContains(Money.format(1_234.0))
    }

    @Test
    fun incomeCurrencySelectorEmitsSelectedCurrency() {
        val events = mutableListOf<FormUiEvent>()
        val state = form(
            kind = TransactionKind.Income,
            lines = listOf(FormLineUi(key = "l1", subcategoryId = "", amount = "500")),
        ).copy(
            categories = listOf(salary, bonus),
            categoryId = "i1",
        )
        content(state, events)

        compose.onNodeWithTag("form_currency").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_currency_USD").performClick()
        assertEquals(FormUiEvent.CurrencySelected("USD"), events.last())
    }

    @Test
    fun incomeCurrencyShowsRateAndRubTotal() {
        val state = form(
            kind = TransactionKind.Income,
            lines = listOf(FormLineUi(key = "l1", subcategoryId = "", amount = "100")),
        ).copy(
            categories = listOf(salary, bonus),
            categoryId = "i1",
            currency = "USD",
            exchangeRate = 90.0,
        )
        content(state)

        compose.onNodeWithTag("form_exchange_rate").assertExists()
        compose.onNodeWithTag("form_rub_amount").assertExists()
        compose.onNodeWithText(
            text(R.string.form_rub_amount, Money.format(9_000.0)),
        ).assertExists()
    }

    @Test
    fun incomeSplitPurchaseKeepsPositions() {
        val state = form(
            kind = TransactionKind.Income,
            isEditing = true,
            lines = listOf(
                FormLineUi(key = "l1", subcategoryId = "", amount = "100"),
                FormLineUi(key = "l2", subcategoryId = "", amount = "200"),
            ),
        ).copy(
            categories = listOf(salary, bonus),
            categoryId = "i1",
            splitPurchase = true,
        )
        content(state)

        compose.onNodeWithTag("form_line_category_l1").assertTextContains("Без подкатегории")
        compose.onNodeWithTag("form_amount_total").assertExists()
        // В split-правке дохода позиции видны — комментарий у каждой, общего поля сверху нет.
        compose.onNodeWithTag("form_line_comment_l1").assertExists()
        compose.onNodeWithTag("form_description").assertDoesNotExist()
    }

    @Test
    fun loadingShowsIndicator() {
        content(FormUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.edit_title_new)).assertIsDisplayed()
    }

    @Test
    fun expenseFormShowsKindFieldsLinesAndSave() {
        content(form())
        compose.onNodeWithText(text(R.string.edit_title_new)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.edit_type_expense)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.edit_type_income)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.edit_type_transfer)).assertIsDisplayed()
        compose.onNodeWithTag("form_kind_Expense").assertExists()
        compose.onNodeWithTag("form_amount").assertTextContains("100")
        compose.onNodeWithText("Карта").assertExists()
        compose.onNodeWithTag("form_category").assertExists()
        compose.onNodeWithText("24 октября 2026").assertExists()
        compose.onNodeWithContentDescription(text(R.string.form_date_pick)).assertExists()
        compose.onNodeWithTag("form_line_category_l1").assertTextContains("Без подкатегории")
        compose.onNodeWithText(text(R.string.checkout_add_line).uppercase()).assertExists()
        compose.onNodeWithTag("form_scan").assertIsDisplayed()
        compose.onNodeWithTag("form_save").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun kindSwitchEmitsKindChanged() {
        val events = mutableListOf<FormUiEvent>()
        content(form(), events)
        compose.onNodeWithTag("form_kind_Transfer").performClick()
        assertEquals(listOf<FormUiEvent>(FormUiEvent.KindChanged(TransactionKind.Transfer)), events)
    }

    @Test
    fun formPageSwipeSwitchesKind() {
        val events = mutableListOf<FormUiEvent>()
        content(form(), events)
        compose.onNodeWithTag("form_page").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf<FormUiEvent>(FormUiEvent.KindChanged(TransactionKind.Income)), events)
        // Порядок видов: расход → доход → перевод и обратно, без перескоков.
        assertEquals(TransactionKind.Income, nextFormKind(TransactionKind.Expense))
        assertEquals(TransactionKind.Transfer, nextFormKind(TransactionKind.Income))
        assertEquals(null, nextFormKind(TransactionKind.Transfer))
        assertEquals(TransactionKind.Income, previousFormKind(TransactionKind.Transfer))
        assertEquals(TransactionKind.Expense, previousFormKind(TransactionKind.Income))
        assertEquals(null, previousFormKind(TransactionKind.Expense))
    }

    @Test
    fun kindSwitchUsesConnectedButtonGroupHeight() {
        content(form())
        // M3 Expressive connected button group: ToggleButton 40, без иконок; выбор — капсулой.
        listOf("Expense", "Income", "Transfer").forEach { name ->
            compose.onNodeWithTag("form_kind_$name")
                .assertHeightIsEqualTo(40.dp)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        }
    }

    @Test
    fun amountAndLineCommentInputEmitEvents() {
        val events = mutableListOf<FormUiEvent>()
        content(form(), events)
        compose.onNodeWithTag("form_amount").performTextReplacement("250")
        assertEquals(FormUiEvent.LineAmountChanged("l1", "250"), events.last())
        compose.onNodeWithTag("form_line_comment_l1").performScrollTo().performTextReplacement("Обед")
        assertEquals(FormUiEvent.LineCommentChanged("l1", "Обед"), events.last())
    }

    @Test
    fun expenseCommentIsShownAboveSubcategoryAndSumInEachPosition() {
        val events = mutableListOf<FormUiEvent>()
        val state = form(
            lines = listOf(
                FormLineUi(key = "l1", subcategoryId = "", amount = "110", comment = "Молоко"),
                FormLineUi(key = "l2", subcategoryId = "", amount = "50", comment = "Хлеб"),
            ),
        )
        content(state, events)

        compose.onNodeWithTag("form_description").assertDoesNotExist()
        compose.onNodeWithTag("form_line_comment_l1").assertExists()
        compose.onNodeWithTag("form_line_comment_l2").assertExists()
        compose.onNodeWithTag("form_line_comment_l1").assertTextContains("Молоко")
        val commentBottom = compose.onNodeWithTag("form_line_comment_l1")
            .fetchSemanticsNode().boundsInRoot.bottom
        val categoryTop = compose.onNodeWithTag("form_line_category_l1")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(commentBottom < categoryTop)
        compose.onNodeWithTag("form_line_comment_l1").performScrollTo().performTextReplacement("Кефир")
        assertEquals(FormUiEvent.LineCommentChanged("l1", "Кефир"), events.last())
    }

    @Test
    fun lineCategoryMenuMovesPositionToSubcategory() {
        val events = mutableListOf<FormUiEvent>()
        content(
            form(
                lines = listOf(
                    FormLineUi(key = "l1", subcategoryId = "", amount = "100"),
                    FormLineUi(key = "l2", subcategoryId = "", amount = "50"),
                ),
            ),
            events,
        )
        compose.onNodeWithTag("form_line_category_l1").performScrollTo().performClick()
        compose.waitForIdle()
        // По умолчанию выбрано «Без подкатегории»; после выбора категории список не прыгает.
        compose.onNodeWithTag("form_line_category_option_l1_none").assertIsSelected()
        // Без чека категорию позиции менять нельзя — только подкатегорию.
        compose.onNodeWithTag("form_line_category_option_l1_other").assertDoesNotExist()
        compose.onNodeWithTag("form_line_category_option_l1_s1").performClick()
        assertEquals(FormUiEvent.LineMoved("l1", "c1", "s1"), events.last())
    }

    @Test
    fun lineCategoryMenuCanMovePositionToAnotherCategory() {
        val events = mutableListOf<FormUiEvent>()
        content(
            form(
                receipt = receiptQr(),
                lines = listOf(
                    FormLineUi(key = "l1", subcategoryId = "", amount = "100"),
                    FormLineUi(key = "l2", subcategoryId = "", amount = "50"),
                ),
            ),
            events,
        )
        compose.onNodeWithTag("form_line_category_l1").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_line_category_option_l1_other").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_line_category_option_l1_c2").performClick()
        assertEquals(FormUiEvent.LineMoved("l1", "c2", ""), events.last())
    }

    @Test
    fun dateToggleAddLineScanAndSaveEmitEvents() {
        val events = mutableListOf<FormUiEvent>()
        val scans = IntArray(1)
        content(form(), events, scans)
        compose.onNodeWithTag("form_date_toggle").performScrollTo().performClick()
        assertEquals(FormUiEvent.DateToggled, events.last())
        compose.onNodeWithTag("form_add_line").performScrollTo().performClick()
        assertEquals(FormUiEvent.LineAdded, events.last())
        compose.onNodeWithTag("form_scan").performClick()
        assertEquals(1, scans[0])
        compose.onNodeWithTag("form_save").performScrollTo().performClick()
        assertEquals(FormUiEvent.Save, events.last())
    }

    @Test
    fun transferFormShowsDestinationAndAmountWithoutCategory() {
        val events = mutableListOf<FormUiEvent>()
        content(
            form(
                kind = TransactionKind.Transfer,
                amount = "500",
                lines = emptyList(),
            ),
            events,
        )
        compose.onNodeWithText(text(R.string.edit_amount)).assertDoesNotExist()
        compose.onNodeWithTag("form_account").assertExists()
        compose.onNodeWithTag("form_destination").assertExists()
        compose.onNodeWithTag("form_category").assertDoesNotExist()
        compose.onNodeWithTag("form_amount").assertTextContains("500")
        compose.onNodeWithTag("form_amount").performTextReplacement("600")
        assertEquals(FormUiEvent.AmountChanged("600"), events.last())
        compose.onNodeWithTag("form_scan").assertDoesNotExist()
        compose.onNodeWithText("Со счёта (из)").assertDoesNotExist()
        compose.onNodeWithText("На счёт (в)").assertDoesNotExist()
        compose.onNodeWithText("Перевод между своими счетами не меняет общий баланс.")
            .assertDoesNotExist()
        compose.onNodeWithText(text(R.string.form_save_transfer)).assertExists()
    }

    @Test
    fun transferFormUsesPulseFieldsAndCurrencySelector() {
        val events = mutableListOf<FormUiEvent>()
        content(
            form(
                kind = TransactionKind.Transfer,
                amount = "300",
                lines = emptyList(),
            ),
            events,
        )
        compose.onNodeWithText("24 октября 2026").assertExists()
        compose.onNodeWithText(text(R.string.edit_description)).assertExists()
        compose.onNodeWithText(text(R.string.form_description_placeholder)).assertExists()
        compose.onNodeWithText(text(R.string.edit_tags)).assertExists()
        compose.onNodeWithText(text(R.string.form_save_transfer)).assertExists()
        compose.onNodeWithTag("form_currency").assertExists()
        compose.onNodeWithTag("form_amount").assertTextContains("300")
        compose.onNodeWithTag("form_amount").performTextReplacement("301")
        assertEquals(FormUiEvent.AmountChanged("301"), events.last())
    }

    @Test
    fun transferCurrencySelectorEmitsSelectedCurrency() {
        val events = mutableListOf<FormUiEvent>()
        content(
            form(
                kind = TransactionKind.Transfer,
                amount = "500",
                lines = emptyList(),
            ),
            events,
        )
        compose.onNodeWithTag("form_currency").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_currency_USD").performClick()
        assertEquals(FormUiEvent.CurrencySelected("USD"), events.last())
    }

    @Test
    fun transferWithoutDestinationKeepsFieldWithoutLabel() {
        content(
            form(
                kind = TransactionKind.Transfer,
                lines = emptyList(),
            ).copy(destinationId = ""),
        )
        compose.onNodeWithTag("form_destination").assertExists()
        compose.onNodeWithText("На счёт (в)").assertDoesNotExist()
    }

    @Test
    fun transferErrorIsShownAsText() {
        content(
            form(
                kind = TransactionKind.Transfer,
                lines = emptyList(),
                error = UiText.Res(R.string.edit_error_same_account),
            ),
        )
        compose.onNodeWithText(text(R.string.edit_error_same_account)).assertExists()
    }

    @Test
    fun editingFormDeletesAfterConfirmation() {
        val events = mutableListOf<FormUiEvent>()
        content(
            form(
                isEditing = true,
                lines = listOf(FormLineUi(key = "l1", subcategoryId = "", amount = "100", comment = "Старое")),
            ),
            events,
        )
        compose.onNodeWithText(text(R.string.transaction_untitled)).assertIsDisplayed()
        compose.onNodeWithTag("form_scan").assertDoesNotExist()
        compose.onNodeWithTag("form_add_line").assertDoesNotExist()
        // Комментарий существующей операции редактируется в позиции, отдельных строк нет.
        compose.onNodeWithTag("form_line_comment_l1").assertTextContains("Старое")
        compose.onNodeWithTag("form_line_comment_l1").performScrollTo().performTextReplacement("Новое")
        assertEquals(FormUiEvent.LineCommentChanged("l1", "Новое"), events.last())
        compose.onNodeWithTag("action_delete_transaction").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.transaction_delete_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_delete)).performClick()
        assertEquals(FormUiEvent.Delete, events.last())
    }

    @Test
    fun errorAndSavingStateAreVisible() {
        content(form(saving = true, error = UiText.Res(R.string.edit_error_amount)))
        compose.onNodeWithText(text(R.string.edit_error_amount)).assertExists()
        compose.onNodeWithTag("form_save").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun receiptLoadingDisablesSaveAndClearEmitsReceiptCleared() {
        val events = mutableListOf<FormUiEvent>()
        val receipt = ReceiptQr(
            date = "2026-10-24",
            time = "14:00",
            total = 100.0,
            fiscalNumber = "fn",
            fiscalDocument = "i",
            fiscalSign = "fp",
            operationType = "1",
            raw = "t=20261024T1400&s=100&fn=fn&i=i&fp=fp",
        )
        content(
            form(receipt = receipt, receiptLoading = true),
            events,
        )
        compose.onNodeWithText(text(R.string.checkout_receipt_searching)).assertExists()
        compose.onNodeWithTag("form_save").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("form_receipt_clear").performScrollTo().performClick()
        assertEquals(FormUiEvent.ReceiptCleared, events.last())
    }

    @Test
    fun expenseFormUsesPulseFieldsAndSharedAmountCard() {
        content(form())
        compose.onNodeWithText("Со счёта").assertDoesNotExist()
        compose.onNodeWithText("На категорию").assertDoesNotExist()
        compose.onNodeWithTag("form_account").assertHeightIsEqualTo(52.dp)
        compose.onNodeWithTag("form_category").assertHeightIsEqualTo(52.dp)
        val accountTop = compose.onNodeWithTag("form_account").fetchSemanticsNode().boundsInRoot.top
        val categoryTop = compose.onNodeWithTag("form_category").fetchSemanticsNode().boundsInRoot.top
        assertTrue(accountTop < categoryTop)
        compose.onNodeWithTag("form_currency").assertExists()
        compose.onNodeWithContentDescription(text(R.string.checkout_scan_qr)).assertExists()
        compose.onNodeWithText(text(R.string.form_save_expense)).assertExists()
    }

    @Test
    fun expenseCurrencySelectorEmitsSelectedCurrency() {
        val events = mutableListOf<FormUiEvent>()
        content(form(), events)
        compose.onNodeWithTag("form_currency").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("form_currency_USD").performClick()
        assertEquals(FormUiEvent.CurrencySelected("USD"), events.last())
    }

    @Test
    fun expenseMultipleLinesShowReadOnlyTotal() {
        content(
            form(
                lines = listOf(
                    FormLineUi("l1", subcategoryId = "", amount = "100"),
                    FormLineUi("l2", subcategoryId = "", amount = "50"),
                ),
            ),
        )
        compose.onNodeWithTag("form_amount_total").assertExists()
        compose.onNodeWithTag("form_amount").assertDoesNotExist()
        compose.onNodeWithTag("form_line_amount_l1").assertExists()
        compose.onNodeWithTag("form_line_amount_l2").assertExists()
    }

    @Test
    fun expenseFieldsKeepHeightWhenPositionsAreAdded() {
        content(
            form(
                lines = listOf(
                    FormLineUi("l1", subcategoryId = "", amount = "100"),
                    FormLineUi("l2", subcategoryId = "", amount = "50"),
                ),
            ),
        )
        compose.onNodeWithTag("form_account").assertHeightIsEqualTo(52.dp)
        compose.onNodeWithTag("form_category").assertHeightIsEqualTo(52.dp)
        compose.onNodeWithTag("form_line_category_l1").assertHeightIsEqualTo(52.dp)
        compose.onNodeWithTag("form_line_amount_l1").assertHeightIsEqualTo(52.dp)
        compose.onNodeWithTag("form_line_comment_l1").assertHeightIsEqualTo(52.dp)
    }

    @Test
    fun expenseReceiptCardShowsShopPositionsDemoAndTotal() {
        val events = mutableListOf<FormUiEvent>()
        val receipt = receiptQr()
        content(
            form(
                lines = listOf(
                    FormLineUi("l1", subcategoryId = "", amount = "100"),
                    FormLineUi("l2", subcategoryId = "", amount = "50"),
                ),
                receipt = receipt,
            ).copy(
                fetchedReceipt = Receipt(
                    shop = "Магнит",
                    total = 150.0,
                    items = listOf(
                        ReceiptItem("Молоко", 100.0, 1.0, 100.0),
                        ReceiptItem("Хлеб", 50.0, 1.0, 50.0),
                    ),
                    demo = true,
                ),
            ),
            events,
        )
        val stamp = receiptStamp(receipt, text(R.string.date_time_format_pattern))
        compose.onNodeWithTag("form_receipt").assertExists()
        compose.onNodeWithText(text(R.string.checkout_receipt_title, "Магнит")).assertExists()
        compose.onNodeWithText(text(R.string.checkout_receipt_meta, stamp, 2)).assertExists()
        compose.onNodeWithText(text(R.string.checkout_receipt_demo)).assertExists()
        compose.onNodeWithText(Money.format(150.0)).assertExists()
        compose.onNodeWithTag("form_receipt_clear").performScrollTo().performClick()
        assertEquals(FormUiEvent.ReceiptCleared, events.last())
    }

    @Test
    fun expenseReceiptFailureShowsRetry() {
        val events = mutableListOf<FormUiEvent>()
        val receipt = receiptQr()
        content(
            form(receipt = receipt).copy(
                receiptFailure = UiText.Res(R.string.error_unexpected),
                receiptRetryable = true,
            ),
            events,
        )
        compose.onNodeWithText(text(R.string.error_unexpected)).assertExists()
        compose.onNodeWithTag("form_receipt_retry").performScrollTo().performClick()
        assertEquals(FormUiEvent.ReceiptScanned(receipt.raw), events.last())
    }

    @Test
    fun expenseSplitEditShowsAllLinesAndPurchaseDeleteDialog() {
        val events = mutableListOf<FormUiEvent>()
        content(
            form(
                isEditing = true,
                lines = listOf(
                    FormLineUi("l1", subcategoryId = "", amount = "100"),
                    FormLineUi("l2", subcategoryId = "", amount = "50"),
                ),
            ).copy(splitPurchase = true),
            events,
        )
        compose.onNodeWithText(text(R.string.transaction_split_title)).assertIsDisplayed()
        compose.onNodeWithTag("form_add_line").assertExists()
        compose.onNodeWithTag("form_line_remove_l1").assertExists()
        compose.onNodeWithTag("form_line_remove_l2").assertExists()
        compose.onNodeWithTag("action_delete_transaction").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.transaction_split_delete_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.transaction_split_delete_message)).assertExists()
        compose.onNodeWithText(text(R.string.action_delete)).performClick()
        assertEquals(FormUiEvent.Delete, events.last())
    }

    private fun textStyleOf(tag: String): TextStyle {
        val nodes = compose.onAllNodesWithTag(tag).fetchSemanticsNodes() +
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        val node = nodes.firstOrNull { it.config.contains(SemanticsActions.GetTextLayoutResult) }
        val results = mutableListOf<TextLayoutResult>()
        val action = node?.config?.get(SemanticsActions.GetTextLayoutResult)?.action
        assertTrue("$tag has no text layout", action != null)
        action!!.invoke(results)
        return results.first().layoutInput.style
    }

    private fun assertFieldTextStyle(tag: String, expected: TextStyle) {
        val style = textStyleOf(tag)
        assertEquals("$tag fontSize", expected.fontSize, style.fontSize)
        assertEquals("$tag fontWeight", expected.fontWeight, style.fontWeight)
    }

    @Test
    fun formFieldsUseSameTextStyleAsCommentField() {
        // Доход без позиций: общее поле комментария видно вместе с остальными полями.
        content(form(kind = TransactionKind.Income, description = ""))
        val commentStyle = textStyleOf("form_description")
        assertEquals(14.sp, commentStyle.fontSize)
        assertEquals(FontWeight.Normal, commentStyle.fontWeight)
        listOf(
            "form_account",
            "form_category",
            "form_date_value",
            "field_tags",
        ).forEach { tag -> assertFieldTextStyle(tag, commentStyle) }
    }

    @Test
    fun lineItemFieldsUseSameTextStyleAsCommentField() {
        content(
            form(
                lines = listOf(
                    FormLineUi(key = "l1", subcategoryId = "", amount = "100"),
                    FormLineUi(key = "l2", subcategoryId = "", amount = "50"),
                ),
            ),
        )
        val expected = styleOfField()
        listOf(
            "form_line_category_l1",
            "form_line_comment_l1",
            "form_line_amount_l1",
        ).forEach { tag -> assertFieldTextStyle(tag, expected) }
    }

    private fun styleOfField(): TextStyle = AppType.field

}
