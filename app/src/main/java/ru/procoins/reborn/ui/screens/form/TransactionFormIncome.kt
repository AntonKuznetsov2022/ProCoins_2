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
 * Поля дохода: статья (иконка из данных) → счёт зачисления (иконка карты), без подписей.
 * Маппинг состояния не меняется: статья — categoryId, счёт зачисления — accountId; порядок
 * полей — по согласованному макету.
 */
@Composable
internal fun IncomeFields(
    state: FormUiState.Content,
    onEvent: (FormUiEvent) -> Unit,
) {
    val selectedCategory = state.categories.firstOrNull { it.id == state.categoryId }
    val categoryLeadingIcon = leadingCategoryIcon(selectedCategory, TransactionKind.Income)
    Column(
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        FormSelectDropdown(
            icon = categoryLeadingIcon,
            options = state.categories.map { it.toDropdownOption(TransactionKind.Income) },
            selectedId = state.categoryId,
            onSelected = { onEvent(FormUiEvent.CategorySelected(it)) },
            testTag = "form_category",
            optionTagPrefix = "form_category_option",
            title = stringResource(R.string.transaction_sheet_category),
        )
        FormSelectDropdown(
            icon = Icons.Outlined.CreditCard,
            options = state.accounts.map {
                it.toDropdownOption(TransactionKind.Income, state.accountBalances[it.id])
            },
            selectedId = state.accountId,
            onSelected = { onEvent(FormUiEvent.AccountSelected(it)) },
            testTag = "form_account",
            optionTagPrefix = "form_account_option",
            title = stringResource(R.string.transaction_sheet_account),
        )
    }
}

