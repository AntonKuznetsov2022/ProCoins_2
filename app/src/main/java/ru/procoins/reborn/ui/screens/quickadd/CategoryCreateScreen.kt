package ru.procoins.reborn.ui.screens.quickadd

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppButton
import ru.procoins.reborn.ui.components.AppFieldError
import ru.procoins.reborn.ui.components.AppFormColumn
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppTextField
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.TbIconPicker

/**
 * Экран новой статьи расхода или поступления. Открывается плюс-плиткой в конце блока
 * «Расходы» или «Поступления»; отдельный экран, а не шторка.
 */
@Composable
fun CategoryCreateScreen(
    kind: CategoryKind,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: CategoryCreateViewModel = appViewModel(key = "category_create_${kind.name}") { container ->
        CategoryCreateViewModel(
            kind = kind,
            snapshotCache = container.ledgerSnapshotCache,
            createCategory = container.createCategory,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is CategoryCreateUiEffect.Saved) onDone()
    }

    CategoryCreateContent(
        kind = kind,
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onBack = onDone,
        modifier = modifier,
    )
}

/** Содержимое экрана без ViewModel — точка входа Compose-тестов. */
@Composable
fun CategoryCreateContent(
    kind: CategoryKind,
    state: CategoryCreateUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (CategoryCreateUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = if (kind == CategoryKind.Income) {
        R.string.quickadd_create_income_title
    } else {
        R.string.quickadd_create_expense_title
    }
    AppScreenScaffold(
        title = stringResource(title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { inner ->
        when (state) {
            CategoryCreateUiState.Loading -> LoadingState(Modifier.padding(inner))
            is CategoryCreateUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(CategoryCreateUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is CategoryCreateUiState.Content -> CategoryCreateForm(state, inner, onEvent)
        }
    }
}

@Composable
private fun CategoryCreateForm(
    state: CategoryCreateUiState.Content,
    inner: PaddingValues,
    onEvent: (CategoryCreateUiEvent) -> Unit,
) {
    AppFormColumn(inner) {
        Column(Modifier.fillMaxWidth()) {
            AppTextField(
                value = state.name,
                onValueChange = { onEvent(CategoryCreateUiEvent.NameChanged(it)) },
                label = stringResource(R.string.account_sheet_name),
                isError = state.nameError,
                testTag = "field_category_name",
            )
            AppFieldError(state.nameError, R.string.quickadd_create_name_required)
        }

        if (state.icons.isNotEmpty()) {
            TbIconPicker(
                icons = state.icons,
                selectedIconId = state.iconId,
                initialSelectedId = state.iconId,
                onSelect = { onEvent(CategoryCreateUiEvent.IconSelected(it)) },
            )
        }

        AppButton(
            text = stringResource(R.string.action_save),
            onClick = { onEvent(CategoryCreateUiEvent.Save) },
            enabled = !state.saving,
            loading = state.saving,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("category_create_save"),
        )
    }
}
