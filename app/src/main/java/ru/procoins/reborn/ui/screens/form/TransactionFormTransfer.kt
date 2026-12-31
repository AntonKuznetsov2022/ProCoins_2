package ru.procoins.reborn.ui.screens.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.TransactionKind

/**
 * Поля перевода: источник → приёмник, иконка карты у обоих, без подписей. Источники — счета,
 * приёмники — счета и цели; примечание о балансе в форме не показывается.
 */
@Composable
internal fun TransferAccountFields(
    state: FormUiState.Content,
    onEvent: (FormUiEvent) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        FormSelectDropdown(
            icon = Icons.Outlined.CreditCard,
            options = state.accounts.map {
                it.toDropdownOption(TransactionKind.Transfer, state.accountBalances[it.id])
            },
            selectedId = state.accountId,
            onSelected = { onEvent(FormUiEvent.AccountSelected(it)) },
            testTag = "form_account",
            optionTagPrefix = "form_account_option",
            title = stringResource(R.string.transaction_sheet_account),
        )
        FormSelectDropdown(
            icon = Icons.Outlined.CreditCard,
            options = state.destinations.map {
                it.toDropdownOption(TransactionKind.Transfer, state.accountBalances[it.id])
            },
            selectedId = state.destinationId,
            onSelected = { onEvent(FormUiEvent.DestinationSelected(it)) },
            testTag = "form_destination",
            optionTagPrefix = "form_destination_option",
            title = stringResource(R.string.form_sheet_destination),
        )
    }
}
