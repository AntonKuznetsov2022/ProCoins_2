package ru.procoins.reborn.ui.screens.form

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptItem
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppButton
import ru.procoins.reborn.ui.components.AppConfirmDialog
import ru.procoins.reborn.ui.components.AppDatePickerDialog
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppSegmentedSwitch
import ru.procoins.reborn.ui.components.AppTextButton
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.FormFieldBox
import ru.procoins.reborn.ui.components.FormFieldLabel
import ru.procoins.reborn.ui.components.FormTextField
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.PageAnimatedContent
import ru.procoins.reborn.ui.components.QrScanDialog
import ru.procoins.reborn.ui.components.TagPickerField
import ru.procoins.reborn.ui.components.appContentPadding
import ru.procoins.reborn.ui.components.horizontalSwipe
import ru.procoins.reborn.ui.format.formDateLong
import ru.procoins.reborn.ui.format.receiptStamp
import ru.procoins.reborn.ui.model.resolve
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme

/**
 * Единственная форма операции: создание расхода, дохода и перевода, а также правка
 * существующей операции. Отличаются только поля: у перевода вместо статей — счёт-приёмник,
 * у чека — блок позиций.
 *
 * Предзаполнение [prefillAccountId]/[prefillCategoryId]/[prefillDestinationId] приходит из
 * жеста быстрого ввода и работает только для новой операции: правка всегда показывает
 * значения самой операции.
 */
@Composable
fun TransactionFormScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    transactionId: String? = null,
    initialKind: TransactionKind? = null,
    startScanning: Boolean = false,
    splitId: String? = null,
    prefillAccountId: String? = null,
    prefillCategoryId: String? = null,
    prefillDestinationId: String? = null,
) {
    val viewModel: TransactionFormViewModel = appViewModel(
        key = "form:${transactionId ?: NEW_TRANSACTION_KEY}:${initialKind?.name.orEmpty()}:" +
            "${splitId.orEmpty()}:${prefillAccountId.orEmpty()}:${prefillCategoryId.orEmpty()}:" +
            "${prefillDestinationId.orEmpty()}",
    ) { container ->
        TransactionFormViewModel(
            transactionId = transactionId,
            initialKind = initialKind,
            splitId = splitId,
            prefillAccountId = prefillAccountId,
            prefillCategoryId = prefillCategoryId,
            prefillDestinationId = prefillDestinationId,
            loadForm = container.loadTransactionForm,
            loadAllSubcategories = container.loadAllSubcategories,
            saveCheckout = container.saveCheckout,
            saveSplitPurchase = container.saveSplitPurchase,
            saveTransaction = container.saveTransaction,
            deleteTransaction = container.deleteTransaction,
            deleteSplitPurchase = container.deleteSplitPurchase,
            createTag = container.createTag,
            getRates = container.getRates,
            fetchReceipt = container.fetchReceipt,
            buildFromReceipt = container.buildCheckoutFromReceipt,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var scanning by rememberSaveable { mutableStateOf(startScanning) }

    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is FormUiEffect.Close) onDone()
    }

    if (scanning) {
        QrScanDialog(
            onScanned = { raw ->
                // Сканер закрываем только на валидном коде: иначе ошибка показывается в нём же.
                val valid = viewModel.isReceiptQrValid(raw)
                if (valid) {
                    scanning = false
                    viewModel.handleEvent(FormUiEvent.ReceiptScanned(raw))
                }
                valid
            },
            onDismiss = { scanning = false },
        )
    }

    TransactionFormContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onScanReceipt = { scanning = true },
        onDone = onDone,
        modifier = modifier,
    )
}

@Composable
fun TransactionFormContent(
    state: FormUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (FormUiEvent) -> Unit,
    onScanReceipt: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = state as? FormUiState.Content
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    AppScreenScaffold(
        title = when {
            content?.splitPurchase == true -> stringResource(R.string.transaction_split_title)
            content?.isEditing == true -> stringResource(R.string.transaction_untitled)
            else -> stringResource(R.string.edit_title_new)
        },
        modifier = modifier,
        onBack = onDone,
        centerTitle = true,
        actions = {
            if (content?.isEditing == true) {
                IconButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.testTag("action_delete_transaction"),
                ) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                    )
                }
            } else if (content?.hasReceipt == true) {
                IconButton(
                    onClick = onScanReceipt,
                    modifier = Modifier.testTag("form_scan"),
                ) {
                    Icon(
                        Icons.Filled.QrCodeScanner,
                        contentDescription = stringResource(R.string.checkout_scan_qr),
                    )
                }
            }
        },
        snackbarHostState = snackbarHostState,
    ) { inner ->
        when (state) {
            FormUiState.Loading -> LoadingState()
            is FormUiState.Content -> TransactionForm(
                state = state,
                inner = inner,
                onEvent = onEvent,
            )
        }
    }

    if (confirmDelete) {
        AppConfirmDialog(
            title = stringResource(
                if (content?.splitPurchase == true) {
                    R.string.transaction_split_delete_title
                } else {
                    R.string.transaction_delete_title
                }
            ),
            message = stringResource(
                if (content?.splitPurchase == true) {
                    R.string.transaction_split_delete_message
                } else {
                    R.string.transaction_delete_message
                }
            ),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                confirmDelete = false
                onEvent(FormUiEvent.Delete)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun TransactionForm(
    state: FormUiState.Content,
    inner: PaddingValues,
    onEvent: (FormUiEvent) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            // Нижний запас при открытой клавиатуре не кладём: его даёт только imePadding —
            // иначе поле «Метки» зависает над IME с пустой полосой.
            .padding(appContentPadding(inner, ignoreBottomWhenIme = true))
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        // Вид операции — общий ряд вверху формы: выбор одной из трёх операций всегда на виду;
        // свайп по странице ниже переключает их плавным слайдом, как месяцы в «Операциях».
        KindSwitcher(
            selected = state.kind,
            onSelected = { onEvent(FormUiEvent.KindChanged(it)) },
        )
        PageAnimatedContent(
            targetState = state,
            contentKey = { it.kind },
            forward = { initial, target -> formKindSlideForward(initial.kind, target.kind) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("form_page")
                .horizontalSwipe(
                    onPrevious = {
                        previousFormKind(state.kind)?.let {
                            onEvent(FormUiEvent.KindChanged(it))
                        }
                    },
                    onNext = {
                        nextFormKind(state.kind)?.let {
                            onEvent(FormUiEvent.KindChanged(it))
                        }
                    },
                ),
            label = "form_kind_page",
        ) { page ->
            TransactionFormPage(state = page, onEvent = onEvent)
        }
    }
}

@Composable
private fun TransactionFormPage(
    state: FormUiState.Content,
    onEvent: (FormUiEvent) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        when (state.kind) {
            TransactionKind.Transfer -> {
                // Перевод: общая hero-карточка суммы с валютой-префиксом и поля «откуда → куда».
                FormAmountCard(
                    value = state.amount,
                    onValueChange = { onEvent(FormUiEvent.AmountChanged(it)) },
                    currency = state.currency,
                    exchangeRate = state.exchangeRate,
                    rubAmount = state.rubTotal,
                    onCurrencySelected = { onEvent(FormUiEvent.CurrencySelected(it)) },
                )
                TransferAccountFields(state = state, onEvent = onEvent)
            }

            TransactionKind.Income -> {
                // Доход: сумма одной строкой, поля «С категории» → «На счёт», без позиций
                // и без чека. Валюта по умолчанию — из статьи, выбор валюты — в hero-карточке.
                LinesAmountCard(state = state, onEvent = onEvent)
                IncomeFields(state = state, onEvent = onEvent)
            }

            else -> {
                // Расход: hero-карточка суммы и поля «Со счёта» → «На категорию». Чек
                // подключается после даты — только у новой операции.
                LinesAmountCard(state = state, onEvent = onEvent)
                ExpenseFields(state = state, onEvent = onEvent)
            }
        }

        DateFieldRow(
            date = state.date,
            onDateChanged = { onEvent(FormUiEvent.DateChanged(it)) },
            onToggle = { onEvent(FormUiEvent.DateToggled) },
        )

        // Когда показаны позиции, общее поле комментария сверху скрыто: комментарий
        // переезжает в каждый блок позиции — над строкой «подкатегория — сумма».
        if (!state.showsLineItems) {
            FormTextField(
                value = state.description,
                onValueChange = { onEvent(FormUiEvent.DescriptionChanged(it)) },
                label = stringResource(R.string.edit_description),
                placeholder = stringResource(R.string.form_description_placeholder),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Notes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                    )
                },
                testTag = "form_description",
            )
        }

        if (state.hasReceipt && state.receipt != null) {
            ReceiptBlock(
                state = state,
                onClear = { onEvent(FormUiEvent.ReceiptCleared) },
                onRetry = { onEvent(FormUiEvent.ReceiptScanned(state.receipt.raw)) },
            )
        }

        // У дохода позиции убраны по решению владельца; блок остаётся только у расхода
        // и у правки существующей split-покупки — иначе её строки не отредактировать.
        if (state.showsLineItems) {
            LineRows(state = state, onEvent = onEvent)
        }

        TagPickerField(
            tags = state.tags,
            selectedTagIds = state.selectedTagIds,
            onToggle = { onEvent(FormUiEvent.TagToggled(it)) },
            onCreate = { onEvent(FormUiEvent.TagCreated(it)) },
        )

        if (state.hasLines && state.totalMismatch) {
            Text(
                text = stringResource(R.string.checkout_receipt_mismatch),
                color = MaterialTheme.colorScheme.error,
                style = AppType.supporting,
            )
        }

        state.error?.let { error ->
            Text(
                text = error.resolve(LocalContext.current),
                color = MaterialTheme.colorScheme.error,
                style = AppType.supporting,
            )
        }

        val saveLabel = when (state.kind) {
            TransactionKind.Expense -> R.string.form_save_expense
            TransactionKind.Income -> R.string.form_save_income
            TransactionKind.Transfer -> R.string.form_save_transfer
            else -> R.string.action_save
        }
        AppButton(
            text = stringResource(saveLabel),
            onClick = { onEvent(FormUiEvent.Save) },
            // Пока идёт запрос позиций, сохранять нельзя: строки ещё заменятся.
            enabled = !state.saving && !state.receiptLoading,
            loading = state.saving,
            uppercase = false,
            textStyle = AppType.dialogButton,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("form_save"),
        )
    }
}

private fun formKindOrder(kind: TransactionKind): Int = when (kind) {
    TransactionKind.Expense -> 0
    TransactionKind.Income -> 1
    TransactionKind.Transfer -> 2
    else -> 0
}

internal fun formKindSlideForward(initial: TransactionKind, target: TransactionKind): Boolean =
    formKindOrder(target) > formKindOrder(initial)

internal fun previousFormKind(kind: TransactionKind): TransactionKind? = when (kind) {
    TransactionKind.Income -> TransactionKind.Expense
    TransactionKind.Transfer -> TransactionKind.Income
    else -> null
}

internal fun nextFormKind(kind: TransactionKind): TransactionKind? = when (kind) {
    TransactionKind.Expense -> TransactionKind.Income
    TransactionKind.Income -> TransactionKind.Transfer
    else -> null
}

/** Поля расхода: счёт с иконкой карты → статья с иконкой из данных, без подписей. */
@Composable
private fun ExpenseFields(
    state: FormUiState.Content,
    onEvent: (FormUiEvent) -> Unit,
) {
    val selectedCategory = state.categories.firstOrNull { it.id == state.categoryId }
    val categoryLeadingIcon = leadingCategoryIcon(selectedCategory, TransactionKind.Expense)
    Column(
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        FormSelectDropdown(
            icon = Icons.Outlined.CreditCard,
            options = state.accounts.map {
                it.toDropdownOption(TransactionKind.Expense, state.accountBalances[it.id])
            },
            selectedId = state.accountId,
            onSelected = { onEvent(FormUiEvent.AccountSelected(it)) },
            testTag = "form_account",
            optionTagPrefix = "form_account_option",
            title = stringResource(R.string.transaction_sheet_account),
        )
        FormSelectDropdown(
            icon = categoryLeadingIcon,
            options = state.categories.map { it.toDropdownOption(TransactionKind.Expense) },
            selectedId = state.categoryId,
            onSelected = { onEvent(FormUiEvent.CategorySelected(it)) },
            testTag = "form_category",
            optionTagPrefix = "form_category_option",
            title = stringResource(R.string.transaction_sheet_category),
        )
    }
}

/** Строки позиций: комментарий позиции и строка «подкатегория — сумма»; у дохода — только в split-правке. */
@Composable
private fun LineRows(
    state: FormUiState.Content,
    onEvent: (FormUiEvent) -> Unit,
) {
    // Статьи с их подкатегориями: строка открывает список сразу с подкатегорий своей статьи
    // и может переключиться на другую статью, чтобы перенести туда позицию из чека.
    val categoryOptions = remember(state.categories, state.allSubcategories, state.kind) {
        lineCategoryOptions(state.categories, state.allSubcategories, state.kind)
    }
    state.lines.forEach { line ->
        FormLineRow(
            line = line,
            categoryOptions = categoryOptions,
            categoryId = state.categoryOf(line),
            currency = state.currency,
            showAmount = state.lines.size > 1,
            canRemove = state.canEditLines && state.lines.size > 1,
            // Другую категорию позиции выбираем только при разборе чека; у обычной
            // операции позиция остаётся в её категории, меняется лишь подкатегория.
            allowCategoryChange = state.receipt != null ||
                state.fetchedReceipt != null ||
                state.splitPurchase,
            onCommentChanged = { value -> onEvent(FormUiEvent.LineCommentChanged(line.key, value)) },
            onMoved = { categoryId, subcategoryId ->
                onEvent(FormUiEvent.LineMoved(line.key, categoryId, subcategoryId))
            },
            onAmountChanged = { value -> onEvent(FormUiEvent.LineAmountChanged(line.key, value)) },
            onRemove = { onEvent(FormUiEvent.LineRemoved(line.key)) },
        )
    }

    // У существующей операции статья и сумма одни: добавлять к ней позиции нельзя.
    if (state.canEditLines) {
        AppTextButton(
            text = stringResource(R.string.checkout_add_line),
            onClick = { onEvent(FormUiEvent.LineAdded) },
            icon = Icons.Filled.Add,
            modifier = Modifier.testTag("form_add_line"),
        )
    }
}

/**
 * Дата: нажатие на поле открывает календарь. Поле — форма «Пульс»: иконка календаря слева,
 * дата в длинном формате и шеврон справа. Подсказка «Вчера / Сегодня» остаётся в поле
 * (требование задачи — не терять быстрый выбор), но оформлена как текстовая кнопка, а не
 * отдельное поле.
 *
 * Календарь — M3 `DatePicker` без шапки (год / «Чт, 29 окт.») и без кнопок: только навигация
 * по месяцу и сетка дней. Тап по дню сразу пишет дату в форму и закрывает диалог; тап снаружи
 * или Back — отмена без изменения.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateFieldRow(
    date: String,
    onDateChanged: (String) -> Unit,
    onToggle: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val pickLabel = stringResource(R.string.form_date_pick)
    // Кнопка называет то, куда она вернёт: сегодня — предлагает вчера, другая дата — сегодня.
    val toggleLabel = stringResource(
        if (date == Dates.today()) R.string.form_date_yesterday else R.string.form_date_today
    )

    Column(Modifier.fillMaxWidth()) {
        FormFieldLabel(stringResource(R.string.form_date))
        Spacer(Modifier.height(dimensionResource(R.dimen.field_label_gap)))
        Box(Modifier.fillMaxWidth()) {
            // Поле рисует рамку формы; значение, переключатель и иконки стоят в одном `Row`
            // поверх неё, поэтому делят одну осевую линию и не двигают высоту поля.
            FormFieldBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_date"),
            ) {}
            // Слой поверх открывает календарь; кнопка переключателя забирает нажатие себе.
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { picking = true },
                    )
                    .semantics {
                        contentDescription = pickLabel
                        role = Role.Button
                    }
                    .testTag("form_date_open")
                    .padding(horizontal = dimensionResource(R.dimen.form_field_padding_horizontal)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                )
                Spacer(Modifier.size(dimensionResource(R.dimen.space_md)))
                Text(
                    text = formDateLong(date),
                    style = AppType.field,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("form_date_value"),
                )
                // Переключатель — текстовая кнопка внутри поля: быстрый выбор «Вчера / Сегодня»
                // остаётся доступным, но не отнимает ширину у даты отдельным полем.
                Text(
                    text = toggleLabel,
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(dimensionResource(R.dimen.row_corner)))
                        .clickable(onClick = onToggle)
                        .padding(horizontal = dimensionResource(R.dimen.space_sm))
                        .testTag("form_date_toggle"),
                )
            }
        }
    }

    if (picking) {
        CompactDatePickerDialog(
            date = date,
            onDateSelected = { selected ->
                onDateChanged(selected)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/**
 * Компактный M3-календарь: месяц + дни, без headline и без «Готово/Отмена».
 * Выбор дня — сразу результат; повторный тап по уже выбранному дню M3 не шлёт (состояние
 * то же) — тогда закрытие только снаружи / Back. Общий вид — `AppDatePickerDialog`.
 */
@Composable
private fun CompactDatePickerDialog(
    date: String,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AppDatePickerDialog(
        initialDate = Dates.parse(date) ?: java.time.LocalDate.now(),
        onDateSelected = { onDateSelected(Dates.format(it)) },
        onDismiss = onDismiss,
    )
}

/** Блок чека: компактная карточка после даты с загрузкой, ошибкой и итогом. */
@Composable
private fun ReceiptBlock(
    state: FormUiState.Content,
    onClear: () -> Unit,
    onRetry: () -> Unit,
) {
    val receipt = state.receipt ?: return
    val fetched = state.fetchedReceipt
    val pattern = stringResource(R.string.date_time_format_pattern)
    val stamp = receiptStamp(receipt, pattern)
    val shop = fetched?.shop?.takeIf { it.isNotBlank() }
    val title = when {
        shop != null -> stringResource(R.string.checkout_receipt_title, shop)
        fetched != null -> stringResource(R.string.checkout_receipt_unknown_shop)
        else -> stringResource(R.string.checkout_receipt, stamp)
    }
    val meta = fetched?.let {
        stringResource(R.string.checkout_receipt_meta, stamp, it.items.size)
    }
    val error = state.receiptFailure != null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .dashedBorder(
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                radius = dimensionResource(R.dimen.card_corner),
                width = dimensionResource(R.dimen.field_border_width),
                dash = dimensionResource(R.dimen.space_xs),
                gap = dimensionResource(R.dimen.space_xs),
            )
            .padding(
                horizontal = dimensionResource(R.dimen.space_md),
                vertical = dimensionResource(R.dimen.space_md),
            )
            .testTag("form_receipt"),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(dimensionResource(R.dimen.list_avatar_size))
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        RoundedCornerShape(dimensionResource(R.dimen.field_corner)),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Receipt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(dimensionResource(R.dimen.list_avatar_icon_size)),
                )
            }
            Spacer(Modifier.size(dimensionResource(R.dimen.space_md)))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = AppType.bodyEmphasis,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta != null) {
                    Text(
                        text = meta,
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                state.receiptTotal?.let { total ->
                    Text(
                        text = Money.format(total, state.currency),
                        style = AppType.bodyEmphasis,
                        maxLines = 1,
                    )
                }
                AppTextButton(
                    text = stringResource(R.string.checkout_receipt_clear),
                    onClick = onClear,
                    uppercase = false,
                    modifier = Modifier.testTag("form_receipt_clear"),
                )
            }
        }

        when {
            state.receiptLoading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
                modifier = Modifier.testTag("form_receipt_loading"),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(dimensionResource(R.dimen.progress_indicator_size)),
                    strokeWidth = dimensionResource(R.dimen.progress_stroke_width),
                )
                Text(
                    text = stringResource(R.string.checkout_receipt_searching),
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            fetched != null -> {
                if (state.receiptIsDemo) {
                    Text(
                        text = stringResource(R.string.checkout_receipt_demo),
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("form_receipt_demo"),
                    )
                }
            }

            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = state.receiptFailure?.resolve(LocalContext.current)
                        ?: stringResource(R.string.checkout_receipt_manual),
                    style = AppType.supporting,
                    color = if (error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("form_receipt_failure"),
                )
                if (state.receiptRetryable) {
                    AppTextButton(
                        text = stringResource(R.string.checkout_receipt_retry),
                        onClick = onRetry,
                        uppercase = false,
                        modifier = Modifier.testTag("form_receipt_retry"),
                    )
                }
            }
        }
    }
}

/** Пунктирная рамка карточки чека: контур по форме карточки, без нового радиуса. */
private fun Modifier.dashedBorder(
    color: Color,
    radius: Dp,
    width: Dp,
    dash: Dp,
    gap: Dp,
): Modifier = drawBehind {
    drawRoundRect(
        color = color,
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(
            width = width.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), gap.toPx())),
        ),
    )
}

/** Вид операции в форме: подпись и соответствующий доменный тип. */
private enum class Kind(@param:StringRes val labelRes: Int, val kind: TransactionKind) {
    Expense(R.string.edit_type_expense, TransactionKind.Expense),
    Income(R.string.edit_type_income, TransactionKind.Income),
    Transfer(R.string.edit_type_transfer, TransactionKind.Transfer),
}

/**
 * Переключатель вида операции — общий [AppSegmentedSwitch]: один выбор, без иконок,
 * выбранная кнопка заливается брендовым primaryContainer (D1').
 */
@Composable
private fun KindSwitcher(
    selected: TransactionKind,
    onSelected: (TransactionKind) -> Unit,
) {
    AppSegmentedSwitch(
        options = Kind.entries,
        selected = Kind.entries.first { it.kind == selected },
        onSelected = { onSelected(it.kind) },
        label = { stringResource(it.labelRes) },
        testTag = { "form_kind_${it.kind.name}" },
    )
}

private const val NEW_TRANSACTION_KEY = "new"

@Preview(name = "Expense · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Expense · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TransactionFormExpensePreview() {
    ProCoinsTheme {
        TransactionFormContent(
            state = previewState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onScanReceipt = {},
            onDone = {},
        )
    }
}

@Preview(name = "Transfer · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Transfer · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TransactionFormTransferPreview() {
    ProCoinsTheme {
        TransactionFormContent(
            state = previewState().copy(
                kind = TransactionKind.Transfer,
                amount = "500",
                destinationId = "a2",
                description = "",
                lines = emptyList(),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onScanReceipt = {},
            onDone = {},
        )
    }
}

private fun previewState(): FormUiState.Content = FormUiState.Content(
    kind = TransactionKind.Expense,
    isEditing = false,
    accounts = listOf(
        Category("a1", "Зарплатная карта", "purse", "", "RUB"),
        Category("a2", "Наличные", "purse", "", "RUB"),
    ),
    categories = listOf(
        Category("e1", "Продукты", "expense", "", "RUB"),
        Category("e2", "Хозтовары", "expense", "", "RUB"),
    ),
    destinations = listOf(
        Category("a1", "Зарплатная карта", "purse", "", "RUB"),
        Category("a2", "Наличные", "purse", "", "RUB"),
    ),
    accountId = "a1",
    destinationId = "",
    categoryId = "e1",
    amount = "",
    allSubcategories = listOf(
        Subcategory("s1", "Молочные продукты", "e1"),
        Subcategory("s2", "Бакалея", "e1"),
        Subcategory("s3", "Бытовая химия", "e2"),
    ),
    currency = "RUB",
    date = "2026-10-25",
    description = "Магнит",
    lines = listOf(
        FormLineUi("line-1", subcategoryId = "s1", amount = "1102,90", comment = "Молоко 3,2%"),
        // Позиция из другой статьи: в чеке так бывает с хозтоварами.
        FormLineUi(
            key = "line-2",
            categoryId = "e2",
            subcategoryId = "s3",
            amount = "254,52",
            comment = "Салфетки",
        ),
    ),
    tags = listOf(Tag("t1", "Продукты"), Tag("t2", "Командировка")),
    selectedTagIds = setOf("t1"),
    saving = false,
    error = null,
    receipt = ReceiptQr(
        date = "2026-10-25",
        time = "14:00",
        total = 1357.42,
        fiscalNumber = "9960440301234567",
        fiscalDocument = "12345",
        fiscalSign = "3527837872",
        operationType = "1",
        raw = "",
    ),
    fetchedReceipt = Receipt(
        shop = "Магнит",
        total = 1357.42,
        items = listOf(
            ReceiptItem("Молоко 3,2%", 1102.90, 1.0, 1102.90),
            ReceiptItem("Салфетки", 254.52, 1.0, 254.52),
        ),
        demo = true,
    ),
)