package ru.procoins.reborn.ui.screens.planning

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppCard
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.CategoryColorDot
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.SectionHeader
import ru.procoins.reborn.ui.components.tabContentPadding
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.DebtRowUi
import ru.procoins.reborn.ui.model.TargetRowUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import ru.procoins.reborn.ui.theme.appColors

@Composable
fun PlanningScreen(modifier: Modifier = Modifier) {
    val viewModel: PlanningViewModel = appViewModel {
        PlanningViewModel(
            snapshotCache = it.ledgerSnapshotCache,
            buildBudgets = it.buildBudgets,
            buildTargets = it.buildTargets,
            buildDebts = it.buildDebts,
            buildPeriodRange = it.buildPeriodRange,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    PlanningContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        modifier = modifier,
    )
}

@Composable
fun PlanningContent(
    state: PlanningUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (PlanningUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScreenScaffold(
        title = stringResource(R.string.nav_planning),
        tabTopBar = true,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    ) { inner ->
        when (state) {
            PlanningUiState.Loading -> LoadingState()
            is PlanningUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(PlanningUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is PlanningUiState.Content -> PlanningList(state = state, inner = inner)
        }
    }
}

@Composable
private fun PlanningList(state: PlanningUiState.Content, inner: PaddingValues) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = tabContentPadding(inner),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        item(key = "budgets") {
            AppCard(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.planning_budgets))
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                if (state.budgets.isEmpty()) {
                    EmptyHint(stringResource(R.string.planning_no_budgets))
                } else {
                    state.budgets.forEachIndexed { index, budget ->
                        BudgetRow(budget = budget, index = index)
                    }
                }
            }
        }

        item(key = "targets") {
            AppCard(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.planning_targets))
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                if (state.targets.isEmpty()) {
                    EmptyHint(stringResource(R.string.planning_no_targets))
                } else {
                    state.targets.forEachIndexed { index, target ->
                        TargetRow(target = target, index = index)
                    }
                }
            }
        }

        item(key = "debts") {
            AppCard(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.planning_debts))
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                if (state.debts.isEmpty()) {
                    EmptyHint(stringResource(R.string.planning_no_debts))
                } else {
                    state.debts.forEach { debt -> DebtRow(debt) }
                }
            }
        }
    }
}

@Composable
private fun BudgetRow(budget: BudgetRowUi, index: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = dimensionResource(R.dimen.space_sm))
            .testTag("budget_${budget.categoryId}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryColorDot(budget.color, fallbackIndex = index)
            Spacer(Modifier.size(dimensionResource(R.dimen.category_dot_gap)))
            Text(
                text = budget.name,
                style = AppType.body,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    R.string.planning_progress,
                    Money.format(budget.fact),
                    Money.format(budget.plan),
                ),
                style = AppType.amountRow,
            )
        }
        ProgressBar(budget.progress, error = budget.overspent)
        Text(
            text = if (budget.overspent) {
                stringResource(R.string.planning_overspent, Money.format(-budget.remaining))
            } else {
                stringResource(R.string.planning_remaining, Money.format(budget.remaining))
            },
            style = AppType.supporting,
            color = if (budget.overspent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TargetRow(target: TargetRowUi, index: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = dimensionResource(R.dimen.space_sm))
            .testTag("target_${target.targetId}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryColorDot(target.color, fallbackIndex = index)
            Spacer(Modifier.size(dimensionResource(R.dimen.category_dot_gap)))
            Text(
                text = target.name,
                style = AppType.body,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    R.string.planning_progress,
                    Money.format(target.accumulated),
                    Money.format(target.goal),
                ),
                style = AppType.amountRow,
                color = if (target.done) MaterialTheme.appColors.success else MaterialTheme.colorScheme.onSurface,
            )
        }
        ProgressBar(target.progress)
        Text(
            text = if (target.done) {
                stringResource(R.string.planning_target_done)
            } else {
                stringResource(R.string.planning_remaining, Money.format(target.remaining))
            },
            style = AppType.supporting,
            color = if (target.done) MaterialTheme.appColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DebtRow(debt: DebtRowUi) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = dimensionResource(R.dimen.space_sm))
            .testTag("debt_${debt.debtId}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = debt.name,
                style = AppType.body,
                modifier = Modifier.weight(1f),
            )
            Text(text = Money.format(debt.remaining), style = AppType.amountRow)
        }
        Text(
            text = stringResource(
                if (debt.owedToMe) R.string.planning_owed_to_me else R.string.planning_i_owe
            ),
            style = AppType.meta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.planning_repaid, Money.format(debt.repaid)),
            style = AppType.supporting,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProgressBar(progress: Float, error: Boolean = false) {
    Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth(),
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
    Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        style = AppType.supporting,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Preview(name = "Planning · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Planning · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlanningContentPreview() {
    ProCoinsTheme {
        PlanningContent(
            state = PlanningUiState.Content(
                budgets = listOf(
                    BudgetRowUi("1", "Продукты", "", 30_000.0, 21_400.0, 8_600.0, 0.71f, false),
                    BudgetRowUi("2", "Кафе", "", 8_000.0, 9_200.0, -1_200.0, 1.15f, true),
                ),
                targets = listOf(
                    TargetRowUi("3", "Отпуск", "", 200_000.0, 74_000.0, 126_000.0, 0.37f, false),
                ),
                debts = listOf(
                    DebtRowUi("4", "Друг", 50_000.0, 20_000.0, 30_000.0, true),
                ),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
