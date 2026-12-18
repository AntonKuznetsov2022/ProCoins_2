package ru.procoins.reborn.ui.screens.quickadd

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.usecase.BuildQuickAddCellsUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddIncomesUseCase
import ru.procoins.reborn.domain.usecase.QuickAddPrefill
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AccountIcon
import ru.procoins.reborn.ui.components.AccountSheet
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.EmptyState
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.PagedRow
import ru.procoins.reborn.ui.components.appContentPadding
import ru.procoins.reborn.ui.components.categoryColor
import ru.procoins.reborn.ui.components.categoryIcon
import ru.procoins.reborn.ui.components.categoryIconTint
import ru.procoins.reborn.ui.format.monthTitle
import ru.procoins.reborn.ui.model.AccountRowUi
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.IncomeSourceUi
import ru.procoins.reborn.ui.model.QuickAddBoardUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import ru.procoins.reborn.ui.theme.appColors

/**
 * Доска быстрого ввода — поток «Поступления → Счета → Расходы». Плитки единые: кольцо 44,
 * имя, значение; 4 равные колонки и один размер. Блоки листаются страницами: поступления и
 * счета — по одной строке (4 плитки), расходы — по две (8 плиток). Drag сохраняет прежние
 * пары: поступление → счёт = доход, счёт → статья = расход, счёт → счёт = перевод.
 * Тап: поступление → форма дохода; статья → форма расхода; счёт → выбор счёта и шторка
 * счёта, затем тап по статье открывает расход с этим счётом. «Отмена» снимает выбор.
 */
@Composable
fun QuickAddScreen(
    onOpenForm: (QuickAddPrefill) -> Unit,
    onShowAccountOperations: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: QuickAddViewModel = appViewModel {
        QuickAddViewModel(
            snapshotCache = it.ledgerSnapshotCache,
            buildAccounts = it.buildAccounts,
            buildCells = BuildQuickAddCellsUseCase(it.buildBudgets),
            buildIncomes = BuildQuickAddIncomesUseCase(),
            buildPeriodRange = it.buildPeriodRange,
            buildAccountCard = it.buildAccountCard,
            updateAccount = it.updateAccount,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accountCard by viewModel.accountCard.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val currentOpenForm by rememberUpdatedState(onOpenForm)
    val currentShowAll by rememberUpdatedState(onShowAccountOperations)
    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is QuickAddUiEffect.OpenForm) currentOpenForm(effect.prefill)
    }

    QuickAddContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        modifier = modifier,
    )

    accountCard?.let { card ->
        AccountSheet(
            card = card,
            onDismiss = { viewModel.handleEvent(QuickAddUiEvent.CloseAccount) },
            onSave = { edit ->
                viewModel.handleEvent(QuickAddUiEvent.SaveAccount(edit))
            },
            onShowAll = {
                viewModel.handleEvent(QuickAddUiEvent.CloseAccount)
                viewModel.handleEvent(QuickAddUiEvent.CancelSelection)
                currentShowAll(card.account.id)
            },
        )
    }
}

/**
 * Содержимое экрана быстрого ввода: те же ветви состояния, что у [QuickAddScreen], но без
 * ViewModel — состояние и события приходят снаружи. Точка входа Compose-тестов (§14).
 */
@Composable
fun QuickAddContent(
    state: QuickAddUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (QuickAddUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScreenScaffold(
        title = stringResource(R.string.app_name),
        tabTopBar = true,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { inner ->
        when (state) {
            QuickAddUiState.Loading -> LoadingState()
            is QuickAddUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(QuickAddUiEvent.Retry) },
            )
            is QuickAddUiState.Content -> QuickAddBoard(
                board = state.board,
                inner = inner,
                onEvent = onEvent,
            )
        }
    }
}

/**
 * Доска: плитки регистрируют границы целей в [QuickAddDragState], жест ведёт
 * полупрозрачную копию кольца за пальцем и на отпускании завершает валидную пару.
 * Один экземпляр состояния на доску — цели находятся между секциями. Страницы блоков
 * листаются горизонтально, точки — из [PagedRow]; вертикальный скролл — только запас
 * для низких экранов.
 */
@Composable
private fun QuickAddBoard(
    board: QuickAddBoardUi,
    inner: PaddingValues,
    onEvent: (QuickAddUiEvent) -> Unit,
) {
    val drag = remember { QuickAddDragState() }
    val currentEvent by rememberUpdatedState(onEvent)
    val validTargets = remember(drag.sourceId, board) { validTargetsFor(drag.sourceId, board) }
    LaunchedEffect(validTargets) { drag.validTargets = validTargets }
    val hasSource = drag.active
    val horizontal = dimensionResource(R.dimen.space_lg)
    val contentPadding = appContentPadding(
        inner = inner,
        bottom = dimensionResource(R.dimen.screen_padding_bottom_fab),
        horizontal = 0.dp,
    )
    val month = monthTitle(MonthKey.current())
    val onQuickAdd: (String, String) -> Unit = { source, target ->
        currentEvent(QuickAddUiEvent.QuickAdd(source, target))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val pageWidth = maxWidth - horizontal * 2
        if (board.isEmpty) {
            Column(
                modifier = Modifier.fillMaxSize().padding(contentPadding),
            ) {
                QuickAddHeader(month = month)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = horizontal),
                ) {
                    EmptyState(
                        text = stringResource(R.string.quickadd_empty),
                        hint = stringResource(R.string.quickadd_empty_hint),
                    )
                }
            }
        } else {
            val incomePages = remember(board.incomes) {
                quickAddPages(board.incomes, rows = 1)
            }
            val accountPages = remember(board.accounts) {
                quickAddPages(board.accounts, rows = 1)
            }
            val expensePages = remember(board.cells) {
                quickAddPages(board.cells, rows = EXPENSE_ROWS)
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_lg)),
            ) {
                QuickAddHeader(month = month)
                QuickAddPagedSection(
                    title = stringResource(R.string.quickadd_block_incomes),
                    pages = incomePages,
                    pageWidth = pageWidth,
                    horizontal = horizontal,
                    rows = 1,
                    emptyText = stringResource(R.string.quickadd_empty_incomes),
                ) { source ->
                    QuickAddTile(
                        id = source.id,
                        tag = "quickadd_income_" + source.id,
                        name = source.name,
                        valueText = "+" + Money.format(source.amount),
                        valueColor = MaterialTheme.appColors.success,
                        description = stringResource(
                            R.string.quickadd_coin_income_cd,
                            source.name,
                            Money.format(source.amount),
                        ),
                        ringProgress = null,
                        ringColor = Color.Transparent,
                        metaText = null,
                        iconContent = {
                            Icon(
                                imageVector = categoryIcon(
                                    source.name,
                                    source.icon,
                                    "",
                                    TransactionKind.Income,
                                ),
                                contentDescription = null,
                                tint = categoryIconTint(categoryColor(source.color)),
                                modifier = Modifier.size(
                                    dimensionResource(R.dimen.quickadd_ring_icon_size),
                                ),
                            )
                        },
                        dragColor = categoryColor(source.color),
                        dragIcon = categoryIcon(
                            source.name,
                            source.icon,
                            "",
                            TransactionKind.Income,
                        ),
                        isSelected = false,
                        highlighted = hasSource && source.id in validTargets,
                        hovered = drag.active && drag.hovered == source.id,
                        canDrag = true,
                        isTarget = false,
                        drag = drag,
                        onTap = { currentEvent(QuickAddUiEvent.TapIncome(source.id)) },
                        onQuickAdd = onQuickAdd,
                        modifier = Modifier.weight(1f),
                    )
                }
                QuickAddPagedSection(
                    title = stringResource(R.string.quickadd_block_accounts),
                    pages = accountPages,
                    pageWidth = pageWidth,
                    horizontal = horizontal,
                    rows = 1,
                    emptyText = stringResource(R.string.quickadd_empty_accounts),
                ) { account ->
                    val selected = board.selectedAccountId == account.id
                    val iconTint = categoryIconTint(categoryColor(account.color))
                    QuickAddTile(
                        id = account.id,
                        tag = "quickadd_account_" + account.id,
                        name = account.name,
                        valueText = Money.format(account.balance, account.currency),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        description = stringResource(
                            R.string.quickadd_coin_account_cd,
                            account.name,
                            Money.format(account.balance, account.currency),
                        ),
                        ringProgress = null,
                        ringColor = Color.Transparent,
                        metaText = null,
                        iconContent = {
                            if (account.icon.isNotBlank()) {
                                AccountIcon(
                                    token = account.icon,
                                    name = account.name,
                                    contentDescription = null,
                                    tint = iconTint,
                                )
                            } else {
                                Icon(
                                    imageVector = categoryIcon(
                                        account.name,
                                        "",
                                        "",
                                        TransactionKind.Debt,
                                    ),
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(
                                        dimensionResource(R.dimen.quickadd_ring_icon_size),
                                    ),
                                )
                            }
                        },
                        dragColor = categoryColor(account.color),
                        dragIcon = categoryIcon(
                            account.name,
                            account.icon,
                            "",
                            TransactionKind.Debt,
                        ),
                        isSelected = selected,
                        highlighted = hasSource && account.id in validTargets,
                        hovered = drag.active && drag.hovered == account.id,
                        canDrag = true,
                        isTarget = true,
                        drag = drag,
                        onTap = { currentEvent(QuickAddUiEvent.OpenAccount(account.id)) },
                        onQuickAdd = onQuickAdd,
                        modifier = Modifier.weight(1f),
                    )
                }
                board.selectedAccount?.let { selectedAccount ->
                    QuickAddHint(
                        selectedAccount = selectedAccount,
                        onCancel = { currentEvent(QuickAddUiEvent.CancelSelection) },
                    )
                }
                QuickAddPagedSection(
                    title = stringResource(R.string.quickadd_block_expenses),
                    pages = expensePages,
                    pageWidth = pageWidth,
                    horizontal = horizontal,
                    rows = EXPENSE_ROWS,
                    emptyText = stringResource(R.string.quickadd_empty_expenses),
                ) { cell ->
                    val valueText = if (cell.overspent) {
                        "+" + Money.format(cell.overspendAmount)
                    } else {
                        Money.format(cell.fact)
                    }
                    val budgetText = Money.format(cell.plan)
                    val metaText = if (cell.hasLimit) {
                        stringResource(
                            R.string.quickadd_tile_budget_meta,
                            budgetText,
                            cell.percent,
                        )
                    } else {
                        null
                    }
                    QuickAddTile(
                        id = cell.categoryId,
                        tag = "quickadd_expense_" + cell.categoryId,
                        name = cell.name,
                        valueText = valueText,
                        valueColor = if (cell.overspent) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        description = when {
                            cell.hasLimit && cell.overspent -> stringResource(
                                R.string.quickadd_tile_expense_over_budget_cd,
                                cell.name,
                                Money.format(cell.fact),
                                Money.format(cell.overspendAmount),
                                budgetText,
                                cell.percent,
                            )
                            cell.hasLimit -> stringResource(
                                R.string.quickadd_tile_expense_budget_cd,
                                cell.name,
                                Money.format(cell.fact),
                                budgetText,
                                cell.percent,
                            )
                            cell.overspent -> stringResource(
                                R.string.quickadd_tile_expense_over_cd,
                                cell.name,
                                Money.format(cell.fact),
                                Money.format(cell.overspendAmount),
                            )
                            else -> stringResource(
                                R.string.quickadd_tile_expense_cd,
                                cell.name,
                                Money.format(cell.fact),
                            )
                        },
                        metaText = metaText,
                        ringProgress = if (cell.hasLimit) cell.progress else null,
                        ringColor = if (cell.overspent) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        iconContent = {
                            Icon(
                                imageVector = categoryIcon(
                                    cell.name,
                                    cell.icon,
                                    "",
                                    TransactionKind.Expense,
                                ),
                                contentDescription = null,
                                tint = categoryIconTint(categoryColor(cell.color)),
                                modifier = Modifier.size(
                                    dimensionResource(R.dimen.quickadd_ring_icon_size),
                                ),
                            )
                        },
                        dragColor = categoryColor(cell.color),
                        dragIcon = categoryIcon(
                            cell.name,
                            cell.icon,
                            "",
                            TransactionKind.Expense,
                        ),
                        isSelected = false,
                        highlighted = hasSource && cell.categoryId in validTargets,
                        hovered = drag.active && drag.hovered == cell.categoryId,
                        canDrag = false,
                        isTarget = true,
                        drag = drag,
                        onTap = { currentEvent(QuickAddUiEvent.TapExpense(cell.categoryId)) },
                        onQuickAdd = onQuickAdd,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (drag.active) {
            QuickGhost(drag = drag, modifier = Modifier.zIndex(2f))
        }
    }
}

/**
 * Секция-лента: заголовок и [PagedRow] по [rows] ярусов на страницу. Неполная страница
 * добирает пустые колонки/ярусы, чтобы высота блока не прыгала при листании.
 */
@Composable
private fun <T> QuickAddPagedSection(
    title: String,
    pages: List<List<T>>,
    pageWidth: Dp,
    horizontal: Dp,
    rows: Int,
    emptyText: String,
    tile: @Composable RowScope.(T) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
    ) {
        SectionHeaderRow(title = title)
        if (pages.isEmpty()) {
            SectionEmpty(text = emptyText)
        } else {
            PagedRow(
                pageCount = pages.size,
                pageWidth = pageWidth,
                label = title,
                horizontalPadding = horizontal,
            ) { index ->
                val pageRows = quickAddRows(pages[index])
                Column(
                    verticalArrangement = Arrangement.spacedBy(
                        dimensionResource(R.dimen.quickadd_grid_gap_vertical),
                    ),
                ) {
                    repeat(rows) { rowIndex ->
                        QuickAddTileRow {
                            repeat(COLUMNS) { column ->
                                val item = pageRows.getOrNull(rowIndex)?.getOrNull(column)
                                if (item == null) {
                                    Spacer(
                                        Modifier
                                            .weight(1f)
                                            .height(
                                                dimensionResource(R.dimen.quickadd_tile_height),
                                            ),
                                    )
                                } else {
                                    tile(item)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Заголовок экрана: H1 «Быстрый ввод» и месяц справа. */
@Composable
private fun QuickAddHeader(month: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimensionResource(R.dimen.space_lg))
            .padding(top = dimensionResource(R.dimen.space_sm)),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.quickadd_title),
            style = AppType.amountPrimary,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = month,
            style = AppType.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Заголовок секции без счётчика: только название блока. */
@Composable
private fun SectionHeaderRow(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimensionResource(R.dimen.space_lg)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = AppType.bodyEmphasis,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Пустая секция: заголовок остаётся, данных пока нет. */
@Composable
private fun SectionEmpty(text: String) {
    Text(
        text = text,
        style = AppType.supporting,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = dimensionResource(R.dimen.space_lg),
                vertical = dimensionResource(R.dimen.space_xs),
            ),
    )
}

/** Подсказка выбранного счёта с «Отменой»; без выбора строка не показывается. */
@Composable
private fun QuickAddHint(selectedAccount: AccountRowUi, onCancel: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = dimensionResource(R.dimen.space_lg),
                vertical = dimensionResource(R.dimen.space_xs),
            ),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = dimensionResource(R.dimen.space_xs))
                .size(dimensionResource(R.dimen.icon_size_small)),
        )
        Text(
            text = stringResource(R.string.quickadd_selected_account, selectedAccount.name),
            style = AppType.supporting,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(start = dimensionResource(R.dimen.space_xs)),
        )
        TextButton(
            onClick = onCancel,
            contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.space_sm)),
        ) {
            Text(
                text = stringResource(R.string.action_cancel),
                style = AppType.cta,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Два яруса плиток расходов в странице. */
private const val EXPENSE_ROWS = 2

@Preview(name = "QuickAdd · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "QuickAdd · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuickAddContentPreview() {
    ProCoinsTheme {
        QuickAddContent(
            state = QuickAddUiState.Content(
                QuickAddBoardUi(
                    accounts = listOf(
                        previewAccount("a1", "Зарплатная карта", "#F97316", 84_500.0),
                        previewAccount("a2", "Наличные", "#F97316", 12_300.0),
                        previewAccount("a3", "Кошелёк", "#F97316", 2_600.0),
                        previewAccount("a4", "Подушка", "#F97316", 50_000.0),
                    ),
                    incomes = listOf(
                        previewIncome("i1", "Зарплата", "#2B9A66", 120_000.0),
                        previewIncome("i2", "Фриланс", "#2B9A66", 0.0),
                    ),
                    cells = listOf(
                        previewCell("c1", "Продукты", "#F97316", 30_000.0, 24_560.0, 0.8186f, false),
                        previewCell("c2", "Кафе", "#F97316", 12_000.0, 9_840.0, 0.82f, false),
                        previewCell("c3", "Транспорт", "#F97316", 6_000.0, 4_260.0, 0.71f, false),
                        previewCell("c4", "Одежда", "#BA1823", 3_000.0, 3_600.0, 1.2f, true),
                        previewCell("c5", "Дом", "#F97316", 12_000.0, 7_900.0, 0.658f, false),
                        previewCell("c6", "Здоровье", "#F97316", 4_000.0, 2_400.0, 0.6f, false),
                        previewCell("c7", "Развлечения", "#F97316", 8_000.0, 5_600.0, 0.7f, false),
                        previewCell("c8", "Прочее", "#F97316", 10_000.0, 6_320.0, 0.632f, false),
                    ),
                ),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}

private fun previewAccount(id: String, name: String, color: String, balance: Double) =
    AccountRowUi(id = id, name = name, color = color, icon = "", balance = balance, currency = "RUB")

private fun previewIncome(id: String, name: String, color: String, amount: Double) =
    IncomeSourceUi(id = id, name = name, color = color, amount = amount, icon = "")

private fun previewCell(
    id: String,
    name: String,
    color: String,
    plan: Double,
    fact: Double,
    progress: Float,
    overspent: Boolean,
) = BudgetRowUi(
    categoryId = id,
    name = name,
    color = color,
    plan = plan,
    fact = fact,
    remaining = plan - fact,
    progress = progress,
    overspent = overspent,
    icon = "",
)
