package ru.procoins.reborn.ui.screens.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/**
 * Поля перевода «Со счёта (из)» → «На счёт (в)»: источники — счета, приёмники — счета и цели.
 * Каждый — select-field «Пульса» с иконкой направления и двумя строками.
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
            icon = Icons.Outlined.ArrowUpward,
            label = stringResource(R.string.form_transfer_from),
            options = state.accounts.map { DropdownOption(it.id, it.name) },
            selectedId = state.accountId,
            onSelected = { onEvent(FormUiEvent.AccountSelected(it)) },
            testTag = "form_account",
            optionTagPrefix = "form_account_option",
        )
        FormSelectDropdown(
            icon = Icons.Outlined.ArrowDownward,
            label = stringResource(R.string.form_transfer_to),
            options = state.destinations.map { DropdownOption(it.id, it.name) },
            selectedId = state.destinationId,
            onSelected = { onEvent(FormUiEvent.DestinationSelected(it)) },
            testTag = "form_destination",
            optionTagPrefix = "form_destination_option",
        )
    }
}

/** Примечание перевода под формой: общий баланс при переводе между своими счетами не меняется. */
@Composable
internal fun TransferBalanceNote(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(dimensionResource(R.dimen.icon_size_small)),
        )
        Text(
            text = stringResource(R.string.form_balance_note),
            style = AppType.supporting,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
