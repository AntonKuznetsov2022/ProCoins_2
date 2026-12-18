package ru.procoins.reborn.ui.screens.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.TransactionKind

/**
 * Поля дохода: «С категории» → «На счёт». Маппинг состояния не меняется: статья — categoryId,
 * счёт зачисления — accountId; порядок полей — по согласованному макету.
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
            label = stringResource(R.string.form_income_category),
            options = state.categories.map { DropdownOption(it.id, it.name) },
            selectedId = state.categoryId,
            onSelected = { onEvent(FormUiEvent.CategorySelected(it)) },
            testTag = "form_category",
            optionTagPrefix = "form_category_option",
        )
        FormSelectDropdown(
            icon = Icons.Outlined.ArrowDownward,
            label = stringResource(R.string.form_income_account),
            options = state.accounts.map { DropdownOption(it.id, it.name) },
            selectedId = state.accountId,
            onSelected = { onEvent(FormUiEvent.AccountSelected(it)) },
            testTag = "form_account",
            optionTagPrefix = "form_account_option",
        )
    }
}

