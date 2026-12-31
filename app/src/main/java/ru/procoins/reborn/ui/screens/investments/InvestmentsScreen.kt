package ru.procoins.reborn.ui.screens.investments

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlin.math.abs
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.SecurityType
import ru.procoins.reborn.ui.LocalContainer
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppButton
import ru.procoins.reborn.ui.components.AppCard
import ru.procoins.reborn.ui.components.AppChipRow
import ru.procoins.reborn.ui.components.AppConfirmDialog
import ru.procoins.reborn.ui.components.AppDatePickerDialog
import ru.procoins.reborn.ui.components.AppDivider
import ru.procoins.reborn.ui.components.AppFab
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppSearchField
import ru.procoins.reborn.ui.components.AppSegmentedSwitch
import ru.procoins.reborn.ui.components.AppTagChip
import ru.procoins.reborn.ui.components.AppTextField
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.EmptyState
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.FormFieldBox
import ru.procoins.reborn.ui.components.FormFieldLabel
import ru.procoins.reborn.ui.components.FormTextField
import ru.procoins.reborn.ui.components.KeyValueRow
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.SectionHeader
import ru.procoins.reborn.ui.components.appContentPadding
import ru.procoins.reborn.ui.components.fullScreenCenterOffset
import ru.procoins.reborn.ui.format.formDate
import ru.procoins.reborn.ui.format.formatMarketChange
import ru.procoins.reborn.ui.format.formatMarketNumber
import ru.procoins.reborn.ui.format.formatMarketQuote
import ru.procoins.reborn.ui.format.formatMarketRate
import ru.procoins.reborn.ui.model.resolve
import ru.procoins.reborn.ui.screens.form.DropdownOption
import ru.procoins.reborn.ui.screens.form.FormSelectDropdown
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import ru.procoins.reborn.ui.theme.appColors

@Composable
fun InvestmentsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: InvestmentsViewModel = appViewModel { container ->
        InvestmentsViewModel(
            getRates = container.getRates,
            observeSecurities = container.observeSecurities,
            observeInvestments = container.observeInvestments,
            refreshMarketData = container.refreshMarketData,
            saveInvestment = container.saveInvestment,
            deleteInvestment = container.deleteInvestment,
            refreshInvestments = container.refreshInvestments,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectUiEffects(viewModel.uiEffects, snackbarHostState)
    InvestmentsContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
internal fun InvestmentsContent(
    state: InvestmentsUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (InvestmentsUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = state as? InvestmentsUiState.Content
    val mode = content?.mode
    var deleteRequested by remember { mutableStateOf(false) }
    val title = when (mode) {
        InvestmentsMode.Form -> if (content.form?.clientId == null) {
            stringResource(R.string.invest_new_operation)
        } else {
            stringResource(R.string.invest_edit_operation)
        }
        InvestmentsMode.List, null -> stringResource(R.string.invest_title)
    }
    val onBackClick: () -> Unit = when (mode) {
        InvestmentsMode.Form -> { { onEvent(InvestmentsUiEvent.FormBack) } }
        else -> onBack
    }
    BackHandler(enabled = mode == InvestmentsMode.Form) {
        onEvent(InvestmentsUiEvent.FormBack)
    }
    AppScreenScaffold(
        title = title,
        onBack = onBackClick,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        actions = {
            if (mode == InvestmentsMode.Form && content.form?.clientId != null) {
                IconButton(
                    onClick = { deleteRequested = true },
                    modifier = Modifier.testTag("invest_form_delete"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                    )
                }
            }
        },
    ) { inner ->
        when (state) {
            InvestmentsUiState.Loading -> LoadingState()
            is InvestmentsUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(InvestmentsUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is InvestmentsUiState.Content -> when (state.mode) {
                InvestmentsMode.List -> ListBody(
                    state = state,
                    onEvent = onEvent,
                    inner = inner,
                )
                InvestmentsMode.Form -> FormBody(state, onEvent, inner)
            }
        }
    }
    val selectedSecurity = content?.selectedSecurity
    if (selectedSecurity != null && mode == InvestmentsMode.List) {
        SecuritySheet(
            security = selectedSecurity,
            onDismiss = { onEvent(InvestmentsUiEvent.SecurityDismiss) },
        )
    }
    if (deleteRequested) {
        AppConfirmDialog(
            title = stringResource(R.string.invest_delete_title),
            message = stringResource(R.string.invest_delete_message),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                deleteRequested = false
                onEvent(InvestmentsUiEvent.FormDelete)
            },
            onDismiss = { deleteRequested = false },
        )
    }
}

@Composable
private fun ListBody(
    state: InvestmentsUiState.Content,
    onEvent: (InvestmentsUiEvent) -> Unit,
    inner: PaddingValues,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(appContentPadding(inner)),
    ) {
        AppSegmentedSwitch(
            options = InvestmentsTab.entries,
            selected = state.tab,
            onSelected = { onEvent(InvestmentsUiEvent.TabSelected(it)) },
            label = { tabLabel(it) },
            testTag = { "invest_tab_${it.name.lowercase()}" },
        )
        state.refreshError?.takeIf { state.tab != InvestmentsTab.Operations }?.let { error ->
            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = dimensionResource(R.dimen.space_sm))
                    .testTag("invest_refresh_error"),
            ) {
                Text(
                    text = error.resolve(context),
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
        when (state.tab) {
            InvestmentsTab.Securities -> SecuritiesTab(state, onEvent, Modifier.weight(1f))
            InvestmentsTab.Rates -> RatesTab(state, Modifier.weight(1f))
            InvestmentsTab.Operations -> OperationsTab(
                state = state,
                onEvent = onEvent,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SecuritiesTab(
    state: InvestmentsUiState.Content,
    onEvent: (InvestmentsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.allSecurities.isEmpty()) {
        EmptyState(
            text = stringResource(R.string.invest_no_securities),
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    Column(modifier.fillMaxWidth()) {
        AppSearchField(
            value = state.query,
            onValueChange = { onEvent(InvestmentsUiEvent.QueryChanged(it)) },
            placeholder = stringResource(R.string.invest_search_hint),
            testTag = "invest_search",
        )
        Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
        AppChipRow(
            items = SECURITY_FILTERS,
            isSelected = { it == state.typeFilter },
            onSelect = { onEvent(InvestmentsUiEvent.TypeFilterChanged(it)) },
            label = { securityFilterLabel(it) },
            testTag = { "invest_filter_${it?.name?.lowercase() ?: "all"}" },
        )
        Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
        if (state.securities.isEmpty()) {
            EmptyState(
                text = stringResource(R.string.invest_search_empty),
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                items(state.securities, key = { it.secid }) { security ->
                    SecurityRow(security, onClick = { onEvent(InvestmentsUiEvent.SecurityOpen(security.secid)) })
                    AppDivider()
                }
            }
        }
    }
}

@Composable
private fun SecurityRow(
    row: InvestmentSecurityRow,
    onClick: () -> Unit,
) {
    val dash = stringResource(R.string.settings_value_empty)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = dimensionResource(R.dimen.touch_target))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = dimensionResource(R.dimen.space_sm))
            .testTag("invest_security_${row.secid}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = row.secid, style = AppType.bodyEmphasis)
            Text(
                text = row.shortName,
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = row.price?.let(::formatMarketQuote) ?: dash,
                style = AppType.bodyEmphasis,
            )
            Text(
                text = if (row.change != null && row.changePct != null) {
                    formatMarketChange(row.change, row.changePct)
                } else {
                    dash
                },
                style = AppType.supporting,
                color = changeColor(row.change),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RatesTab(
    state: InvestmentsUiState.Content,
    modifier: Modifier = Modifier,
) {
    if (state.rates.isEmpty()) {
        EmptyState(
            text = stringResource(R.string.invest_no_rates),
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    LazyColumn(
        modifier = modifier
            .fillMaxWidth(),
    ) {
        items(state.rates, key = { it.code }) { rate ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = dimensionResource(R.dimen.touch_target))
                    .padding(vertical = dimensionResource(R.dimen.space_sm))
                    .testTag("invest_rate_${rate.code}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = rate.code,
                    style = AppType.bodyEmphasis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatMarketRate(rate.value) + " " + Money.symbol(Money.BASE_CURRENCY),
                    style = AppType.bodyEmphasis,
                )
            }
            AppDivider()
        }
    }
}

/**
 * Вкладка «Операции»: в пустом состоянии текст «Пока нет операций» стоит над FAB добавления
 * по центру свободной области; при наличии операций FAB остаётся над списком по центру.
 */
@Composable
private fun OperationsTab(
    state: InvestmentsUiState.Content,
    onEvent: (InvestmentsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        if (state.operations.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.invest_operations_empty),
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
                    AddOperationFab(onClick = { onEvent(InvestmentsUiEvent.AddOperation) })
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                AddOperationFab(onClick = { onEvent(InvestmentsUiEvent.AddOperation) })
            }
            Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                items(state.operations, key = { it.clientId }) { operation ->
                    OperationRow(operation, onClick = { onEvent(InvestmentsUiEvent.OperationOpen(operation.clientId)) })
                    AppDivider()
                }
            }
        }
    }
}

/** Кнопка добавления операции — тот же FAB приложения с «+», что и на вкладках. */
@Composable
private fun AddOperationFab(onClick: () -> Unit) {
    AppFab(
        onClick = onClick,
        contentDescription = stringResource(R.string.invest_add_operation),
        modifier = Modifier.testTag("invest_add_operation"),
    )
}

@Composable
private fun OperationRow(
    operation: InvestmentRow,
    onClick: () -> Unit,
) {
    val date = formDate(operation.data)
    val trade = operation.type.equals("buy", ignoreCase = true) ||
        operation.type.equals("sell", ignoreCase = true)
    val parts = buildList {
        if (trade) add(formatMarketNumber(operation.qty, 2) + " × " + formatMarketNumber(operation.price, 3))
        if (operation.account.isNotBlank()) add(operation.account)
        add(date + " " + operation.time)
    }
    val sign = when (operation.type.lowercase()) {
        "sell", "dividend" -> "+"
        "buy", "fee" -> Money.MINUS
        else -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = dimensionResource(R.dimen.touch_target))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = dimensionResource(R.dimen.space_sm))
            .testTag("invest_operation_${operation.clientId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
    ) {
        Box(
            modifier = Modifier
                .size(dimensionResource(R.dimen.list_avatar_size))
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(dimensionResource(R.dimen.field_corner)),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = operationTypeIcon(operation.type),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(dimensionResource(R.dimen.list_avatar_icon_size)),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = operationTypeLabel(operation.type) + " · " + operation.security,
                style = AppType.bodyEmphasis,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = parts.joinToString(" · "),
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = sign + Money.format(abs(operation.value)),
            style = AppType.bodyEmphasis,
            maxLines = 1,
        )
    }
}

/** Карточка бумаги — нижняя шторка поверх списка, без отдельного экрана и стрелки «Назад». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecuritySheet(
    security: InvestmentSecurityRow,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dash = stringResource(R.string.settings_value_empty)
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimensionResource(R.dimen.screen_padding_horizontal))
                .padding(bottom = dimensionResource(R.dimen.space_2xl))
                .testTag("invest_security_sheet"),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
        ) {
            Text(text = security.secid, style = AppType.cardHeader)
            AppCard(Modifier.fillMaxWidth()) {
                Text(text = security.shortName, style = AppType.amountEmphasis)
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                AppTagChip(text = securityTypeLabel(security.type))
                Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
                SectionHeader(
                    text = if (security.type == SecurityType.Index) {
                        stringResource(R.string.invest_value)
                    } else {
                        stringResource(R.string.invest_price)
                    }
                )
                Text(
                    text = security.price?.let(::formatMarketQuote) ?: dash,
                    style = AppType.amountField,
                )
                Text(
                    text = if (security.change != null && security.changePct != null) {
                        formatMarketChange(security.change, security.changePct)
                    } else {
                        dash
                    },
                    style = AppType.bodyEmphasis,
                    color = changeColor(security.change),
                )
            }
            if (security.type == SecurityType.Bond) {
                AppCard(Modifier.fillMaxWidth()) {
                    KeyValueRow(
                        label = stringResource(R.string.invest_accrued),
                        value = security.accruedInt?.let { Money.format(it) } ?: dash,
                    )
                    KeyValueRow(
                        label = stringResource(R.string.invest_bond_type),
                        value = security.bondType.ifBlank { dash },
                    )
                }
            }
        }
    }
}

@Composable
private fun FormBody(
    state: InvestmentsUiState.Content,
    onEvent: (InvestmentsUiEvent) -> Unit,
    inner: PaddingValues,
) {
    val form = state.form ?: return
    val context = LocalContext.current
    val trade = form.type.equals("buy", ignoreCase = true) ||
        form.type.equals("sell", ignoreCase = true)
    val typeOptions = if (form.type in KNOWN_OPERATION_TYPES) {
        KNOWN_OPERATION_TYPES
    } else {
        KNOWN_OPERATION_TYPES + form.type
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(appContentPadding(inner, ignoreBottomWhenIme = true))
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        AppSegmentedSwitch(
            options = typeOptions,
            selected = form.type,
            onSelected = { onEvent(InvestmentsUiEvent.FormTypeChanged(it)) },
            label = { operationTypeLabel(it) },
            testTag = { "invest_form_type_${it.lowercase()}" },
        )
        FormSelectDropdown(
            icon = Icons.AutoMirrored.Outlined.TrendingUp,
            options = state.allSecurities.map { security ->
                DropdownOption(
                    id = security.secid,
                    name = security.secid + " · " + security.shortName,
                    icon = Icons.AutoMirrored.Outlined.TrendingUp,
                    trailingText = security.price?.let(::formatMarketQuote),
                )
            },
            selectedId = form.security,
            onSelected = { onEvent(InvestmentsUiEvent.FormSecurityChanged(it)) },
            testTag = "invest_form_security",
            optionTagPrefix = "invest_form_security_option",
            title = stringResource(R.string.invest_type_select_title),
            label = stringResource(R.string.invest_field_security),
        )
        FormTextField(
            value = form.account,
            onValueChange = { onEvent(InvestmentsUiEvent.FormAccountChanged(it)) },
            label = stringResource(R.string.invest_field_account),
            testTag = "invest_form_account",
        )
        if (trade) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
            ) {
                FormTextField(
                    value = form.qty,
                    onValueChange = { onEvent(InvestmentsUiEvent.FormQtyChanged(it)) },
                    label = stringResource(R.string.invest_field_qty),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    testTag = "invest_form_qty",
                )
                FormTextField(
                    value = form.price,
                    onValueChange = { onEvent(InvestmentsUiEvent.FormPriceChanged(it)) },
                    label = stringResource(R.string.invest_field_price),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    testTag = "invest_form_price",
                )
            }
        }
        FormTextField(
            value = form.value,
            onValueChange = { onEvent(InvestmentsUiEvent.FormValueChanged(it)) },
            label = stringResource(R.string.invest_field_value),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            testTag = "invest_form_value",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
        ) {
            FormDateField(
                value = form.data,
                onDateSelected = { onEvent(InvestmentsUiEvent.FormDateChanged(it.toString())) },
                modifier = Modifier.weight(1f),
            )
            FormTextField(
                value = form.time,
                onValueChange = { onEvent(InvestmentsUiEvent.FormTimeChanged(it)) },
                label = stringResource(R.string.invest_field_time),
                placeholder = stringResource(R.string.invest_time_hint),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                testTag = "invest_form_time",
            )
        }
        form.error?.let { error ->
            Text(
                text = error.resolve(context),
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        AppButton(
            text = stringResource(R.string.action_save),
            onClick = { onEvent(InvestmentsUiEvent.FormSave) },
            enabled = !form.saving,
            loading = form.saving,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("invest_form_save"),
        )
    }
}

@Composable
private fun FormDateField(
    value: String,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        FormFieldLabel(stringResource(R.string.form_date))
        Spacer(Modifier.height(dimensionResource(R.dimen.field_label_gap)))
        FormFieldBox(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = { picking = true })
                .testTag("invest_form_date"),
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
            )
            Spacer(Modifier.width(dimensionResource(R.dimen.space_md)))
            Text(
                text = formDate(value),
                style = AppType.field,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (picking) {
        AppDatePickerDialog(
            initialDate = remember(value) {
                runCatching { LocalDate.parse(value) }.getOrNull() ?: LocalDate.now()
            },
            onDateSelected = {
                picking = false
                onDateSelected(it)
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun changeColor(value: Double?): Color = when {
    value == null -> MaterialTheme.colorScheme.onSurfaceVariant
    value > 0.0 -> MaterialTheme.appColors.success
    value < 0.0 -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun tabLabel(tab: InvestmentsTab): String = when (tab) {
    InvestmentsTab.Securities -> stringResource(R.string.invest_tab_securities)
    InvestmentsTab.Rates -> stringResource(R.string.invest_tab_rates)
    InvestmentsTab.Operations -> stringResource(R.string.invest_tab_operations)
}

@Composable
private fun securityFilterLabel(type: SecurityType?): String = when (type) {
    null -> stringResource(R.string.invest_filter_all)
    SecurityType.Stock -> stringResource(R.string.invest_filter_stock)
    SecurityType.Fund -> stringResource(R.string.invest_filter_fund)
    SecurityType.Bond -> stringResource(R.string.invest_filter_bond)
    SecurityType.Index -> stringResource(R.string.invest_filter_index)
    SecurityType.Other -> stringResource(R.string.invest_type_other)
}

@Composable
private fun securityTypeLabel(type: SecurityType): String = when (type) {
    SecurityType.Stock -> stringResource(R.string.invest_type_stock)
    SecurityType.Fund -> stringResource(R.string.invest_type_fund)
    SecurityType.Bond -> stringResource(R.string.invest_type_bond)
    SecurityType.Index -> stringResource(R.string.invest_type_index)
    SecurityType.Other -> stringResource(R.string.invest_type_other)
}

@Composable
private fun operationTypeLabel(type: String): String = when (type.lowercase()) {
    "buy" -> stringResource(R.string.invest_op_buy)
    "sell" -> stringResource(R.string.invest_op_sell)
    "dividend" -> stringResource(R.string.invest_op_dividend)
    "fee" -> stringResource(R.string.invest_op_fee)
    else -> type
}

private fun operationTypeIcon(type: String): ImageVector = when (type.lowercase()) {
    "buy" -> Icons.AutoMirrored.Outlined.TrendingUp
    "sell" -> Icons.Outlined.Sell
    "dividend" -> Icons.Outlined.Payments
    "fee" -> Icons.Outlined.Receipt
    else -> Icons.Outlined.Receipt
}

private val SECURITY_FILTERS: List<SecurityType?> = listOf(
    null,
    SecurityType.Stock,
    SecurityType.Fund,
    SecurityType.Bond,
    SecurityType.Index,
)

private val KNOWN_OPERATION_TYPES: List<String> = listOf("buy", "sell", "dividend", "fee")

@Preview(name = "Investments · List · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Investments · List · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InvestmentsListPreview() {
    val securities = listOf(
        InvestmentSecurityRow(
            secid = "SBER",
            shortName = "Сбербанк",
            type = SecurityType.Stock,
            price = 277.98,
            change = 3.2,
            changePct = 1.1646,
            bondType = "",
            accruedInt = null,
        ),
        InvestmentSecurityRow(
            secid = "GAZP",
            shortName = "Газпром",
            type = SecurityType.Stock,
            price = 92.7,
            change = 1.27,
            changePct = 1.39,
            bondType = "",
            accruedInt = null,
        ),
        InvestmentSecurityRow(
            secid = "RU000A10DQA8",
            shortName = "ОФЗ-ПД 12156121V 01/06/33",
            type = SecurityType.Bond,
            price = 92.95,
            change = -0.1,
            changePct = -0.11,
            bondType = "ОФЗ",
            accruedInt = 12.34,
        ),
    )
    ProCoinsTheme {
        InvestmentsContent(
            state = InvestmentsUiState.Content(
                mode = InvestmentsMode.List,
                allSecurities = securities,
                securities = securities,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onBack = {},
        )
    }
}

@Preview(name = "Investments · Operations · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun InvestmentsOperationsPreview() {
    ProCoinsTheme {
        InvestmentsContent(
            state = InvestmentsUiState.Content(
                mode = InvestmentsMode.List,
                tab = InvestmentsTab.Operations,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onBack = {},
        )
    }
}

@Preview(name = "Investments · Security · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Investments · Security · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InvestmentsSecurityPreview() {
    val security = InvestmentSecurityRow(
        secid = "SBER",
        shortName = "Сбербанк",
        type = SecurityType.Stock,
        price = 277.98,
        change = 3.2,
        changePct = 1.1646,
        bondType = "",
        accruedInt = null,
    )
    ProCoinsTheme {
        InvestmentsContent(
            state = InvestmentsUiState.Content(
                mode = InvestmentsMode.List,
                allSecurities = listOf(security),
                securities = listOf(security),
                selectedSecurity = security,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onBack = {},
        )
    }
}
