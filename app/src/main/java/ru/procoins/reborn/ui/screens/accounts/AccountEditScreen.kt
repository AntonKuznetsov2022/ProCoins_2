package ru.procoins.reborn.ui.screens.accounts

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.RequestQuote
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppButton
import ru.procoins.reborn.ui.components.AppFieldError
import ru.procoins.reborn.ui.components.AppFormColumn
import ru.procoins.reborn.ui.components.AppPickerField
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppSwitchRow
import ru.procoins.reborn.ui.components.AppTextField
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.FormPickerOption
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.TbIconPicker
import ru.procoins.reborn.ui.components.currencyIcon
import ru.procoins.reborn.ui.model.AccountIconUi
import ru.procoins.reborn.ui.theme.ProCoinsTheme

/**
 * Экран правки счёта. Открывается из шторки счёта карандашом; форма — отдельный экран,
 * а не часть шторки: поля те же, что были в правке шторки, плюс 8 dp между блоками.
 */
@Composable
fun AccountEditScreen(
    accountId: String,
    onDone: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: AccountEditViewModel = appViewModel { container ->
        AccountEditViewModel(
            accountId = accountId,
            snapshotCache = container.ledgerSnapshotCache,
            buildAccountCard = container.buildAccountCard,
            updateAccount = container.updateAccount,
            accountIconImages = container.accountIconImages,
        )
    }
    AccountFormScreen(
        viewModel = viewModel,
        titleRes = R.string.account_edit_title,
        onDone = onDone,
        onSaved = onSaved,
        modifier = modifier,
    )
}

/** Общая обвязка экранов счёта: состояние, эффекты и вызов [AccountEditContent]. */
@Composable
internal fun AccountFormScreen(
    viewModel: AccountFormViewModel,
    titleRes: Int,
    onDone: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is AccountEditUiEffect.Saved) onSaved()
    }

    AccountEditContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onBack = onDone,
        modifier = modifier,
        titleRes = titleRes,
    )
}

/** Содержимое экрана без ViewModel — точка входа Compose-тестов. */
@Composable
fun AccountEditContent(
    state: AccountEditUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (AccountEditUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    @StringRes titleRes: Int = R.string.account_edit_title,
) {
    AppScreenScaffold(
        title = stringResource(titleRes),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { inner ->
        when (state) {
            AccountEditUiState.Loading -> LoadingState(Modifier.padding(inner))
            is AccountEditUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(AccountEditUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is AccountEditUiState.Content -> AccountEditForm(state, inner, onEvent)
        }
    }
}

/**
 * Форма: вертикальный шаг между блоками — 8 dp ([R.dimen.space_sm]). Ошибка поля стоит
 * вплотную к нему (4 dp), как в прежней шторке.
 */
@Composable
private fun AccountEditForm(
    state: AccountEditUiState.Content,
    inner: PaddingValues,
    onEvent: (AccountEditUiEvent) -> Unit,
) {
    AppFormColumn(inner) {
        Column(Modifier.fillMaxWidth()) {
            AppTextField(
                value = state.name,
                onValueChange = { onEvent(AccountEditUiEvent.NameChanged(it)) },
                label = stringResource(R.string.account_sheet_name),
                isError = state.nameError,
                testTag = "field_account_name",
            )
            AppFieldError(state.nameError, R.string.account_sheet_name_required)
        }

        AppPickerField(
            value = stringResource(accountKindLabel(state.kind)),
            label = stringResource(R.string.account_sheet_kind),
            title = stringResource(R.string.account_sheet_kind),
            options = AccountType.entries.map { option ->
                FormPickerOption(
                    id = option.code,
                    name = stringResource(accountKindLabel(option)),
                    icon = accountKindIcon(option),
                    testTag = "account_kind_" + option.code,
                )
            },
            selectedId = state.kind.code,
            onSelect = { code ->
                onEvent(AccountEditUiEvent.KindChanged(AccountType.of(code)))
            },
            testTag = "field_account_kind",
        )

        TbIconPicker(
            icons = state.icons,
            selectedIconId = state.iconId,
            initialSelectedId = state.initialIconId,
            onSelect = { onEvent(AccountEditUiEvent.IconSelected(it)) },
        )

        Column(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm))) {
                AppPickerField(
                    value = currencyLabel(state.currency),
                    label = stringResource(R.string.account_sheet_currency),
                    title = stringResource(R.string.account_sheet_currency),
                    options = ACCOUNT_CURRENCIES.map { code ->
                        FormPickerOption(
                            id = code,
                            name = currencyLabel(code),
                            icon = currencyIcon(code),
                            testTag = "currency_$code",
                        )
                    },
                    selectedId = state.currency,
                    onSelect = { onEvent(AccountEditUiEvent.CurrencyChanged(it)) },
                    modifier = Modifier.weight(1f),
                    testTag = "field_account_currency",
                )
                AppTextField(
                    value = state.balanceText,
                    onValueChange = { onEvent(AccountEditUiEvent.BalanceChanged(it)) },
                    label = stringResource(R.string.account_sheet_balance),
                    prefix = Money.symbol(state.currency),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = state.balanceError,
                    testTag = "field_account_balance",
                    modifier = Modifier.weight(1f),
                )
            }
            AppFieldError(state.balanceError, R.string.account_sheet_balance_invalid)
        }

        AppSwitchRow(
            title = stringResource(R.string.account_sheet_in_balance),
            checked = state.includeInBalance,
            onCheckedChange = { onEvent(AccountEditUiEvent.IncludeInBalanceChanged(it)) },
            switchTag = "switch_account_in_balance",
        )

        AppSwitchRow(
            title = stringResource(R.string.account_sheet_in_report),
            checked = state.showInReport,
            onCheckedChange = { onEvent(AccountEditUiEvent.ShowInReportChanged(it)) },
            switchTag = "switch_account_in_report",
        )

        AppButton(
            text = stringResource(R.string.action_save),
            onClick = { onEvent(AccountEditUiEvent.Save) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Подпись типа счёта в поле и в шторке выбора. */
private fun accountKindLabel(type: AccountType): Int = when (type) {
    AccountType.Cash -> R.string.account_kind_cash
    AccountType.BankCard -> R.string.account_kind_card
    AccountType.BankAccount -> R.string.account_kind_bank
    AccountType.Broker -> R.string.account_kind_broker
    AccountType.Saving -> R.string.account_kind_saving
    AccountType.Credit -> R.string.account_kind_credit
    AccountType.Asset -> R.string.account_kind_asset
    AccountType.Other -> R.string.account_kind_other
}

/** Иконка типа счёта в нижней шторке выбора. */
private fun accountKindIcon(type: AccountType): ImageVector = when (type) {
    AccountType.Cash -> Icons.Outlined.Payments
    AccountType.BankCard -> Icons.Outlined.CreditCard
    AccountType.BankAccount -> Icons.Outlined.AccountBalance
    AccountType.Broker -> Icons.AutoMirrored.Outlined.ShowChart
    AccountType.Saving -> Icons.Outlined.Savings
    AccountType.Credit -> Icons.Outlined.RequestQuote
    AccountType.Asset -> Icons.Outlined.Home
    AccountType.Other -> Icons.Outlined.MoreHoriz
}

/** Подпись валюты в списке: код и символ, если он не совпадает с кодом. */
private fun currencyLabel(code: String): String {
    val symbol = Money.symbol(code)
    return if (symbol == code) code else "$code · $symbol"
}

/** Валюты счёта в шторке выбора: ровно три, в фиксированном порядке. */
private val ACCOUNT_CURRENCIES: List<String> = listOf("RUB", "EUR", "USD")

/** Набор имён Material-иконок для превью: заполняет сетку на три яруса. */
private val PREVIEW_ICON_NAMES: List<String> = listOf(
    "AccountBalanceWallet",
    "CreditCard",
    "AccountBalance",
    "Payments",
    "Savings",
    "ShowChart",
    "House",
    "DirectionsCar",
    "Diamond",
    "BusinessCenter",
    "RequestQuote",
    "MoreHoriz",
)

@Preview(name = "Account edit · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Account edit · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AccountEditContentPreview() {
    ProCoinsTheme {
        AccountEditContent(
            state = AccountEditUiState.Content(
                name = "Карта",
                kind = AccountType.BankCard,
                iconId = "preview-0",
                initialIconId = "preview-0",
                currency = "RUB",
                balanceText = "45000",
                includeInBalance = true,
                showInReport = true,
                icons = List(PREVIEW_ICON_NAMES.size * 2) { index ->
                    AccountIconUi(
                        id = "preview-$index",
                        iconName = PREVIEW_ICON_NAMES[index % PREVIEW_ICON_NAMES.size],
                        style = IconStyle.Outlined,
                        labelRu = "Иконка ${index + 1}",
                    )
                },
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onBack = {},
        )
    }
}
