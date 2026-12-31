package ru.procoins.reborn.ui.screens.quickadd

import android.content.res.Configuration
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.usecase.BuildQuickAddCellsUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddIncomesUseCase
import ru.procoins.reborn.domain.usecase.QuickAddPrefill
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AccountDefaultStarBadge
import ru.procoins.reborn.ui.components.AccountIcon
import ru.procoins.reborn.ui.components.AccountSheet
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.accountIconVectorOrFallback
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.PagedRow
import ru.procoins.reborn.ui.components.appContentPadding
import ru.procoins.reborn.ui.components.categoryColor
import ru.procoins.reborn.ui.components.categoryIconTint
import ru.procoins.reborn.ui.components.categoryIconVector
import ru.procoins.reborn.ui.model.AccountRowUi
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.IncomeSourceUi
import ru.procoins.reborn.ui.model.QuickAddAddKind
import ru.procoins.reborn.ui.model.QuickAddBoardUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import ru.procoins.reborn.ui.theme.appColors

private const val SECTION_INCOMES = "incomes"
private const val SECTION_ACCOUNTS = "accounts"
private const val SECTION_EXPENSES = "expenses"

/** Ключ результата в SavedStateHandle вкладки: экран правки счёта сохранил изменения. */
internal const val ACCOUNT_SAVED_KEY = "account_saved"

/**
 * Доска быстрого ввода — поток «Поступления → Счета → Расходы». Плитки единые: кольцо 44,
 * имя, значение; 4 равные колонки и один размер. Блоки листаются страницами: поступления и
 * счета — по одной строке (4 плитки), расходы — по стольким ярусам, сколько помещается
 * по высоте экрана; вертикального скролла на доске нет. Drag сохраняет прежние
 * пары: поступление → счёт = доход, счёт → статья = расход, счёт → счёт = перевод.
 * Тап: поступление → форма дохода; статья → форма расхода; счёт → только шторка счёта.
 * Выбора счёта тапом нет: счёт для расхода/дохода задаётся перетаскиванием.
 */
@Composable
fun QuickAddScreen(
    onOpenForm: (QuickAddPrefill) -> Unit,
    onShowAccountOperations: (String) -> Unit,
    onEditAccount: (String) -> Unit,
    onAdd: (QuickAddAddKind) -> Unit,
    savedStateHandle: SavedStateHandle,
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
            observeDefaultAccount = it.observeDefaultAccount,
            setDefaultAccount = it.setDefaultAccount,
            accountIconImages = it.accountIconImages,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accountCard by viewModel.accountCard.collectAsStateWithLifecycle()
    val accountIcons by viewModel.accountIcons.collectAsStateWithLifecycle()
    val accountSaved by savedStateHandle.getStateFlow(ACCOUNT_SAVED_KEY, false)
        .collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedAccountMessage = stringResource(R.string.account_sheet_saved)
    val scope = rememberCoroutineScope()
    val currentOpenForm by rememberUpdatedState(onOpenForm)
    val currentShowAll by rememberUpdatedState(onShowAccountOperations)
    val currentEditAccount by rememberUpdatedState(onEditAccount)
    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is QuickAddUiEffect.OpenForm) currentOpenForm(effect.prefill)
    }
    LaunchedEffect(accountSaved) {
        if (accountSaved) {
            savedStateHandle[ACCOUNT_SAVED_KEY] = false
            // Сообщение о результате навигации показываем из экрана: к моменту возврата
            // CollectUiEffects может ещё не подписаться на эффекты ViewModel.
            scope.launch { snackbarHostState.showSnackbar(savedAccountMessage) }
        }
    }

    QuickAddContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onAdd = onAdd,
        modifier = modifier,
    )

    val defaultAccountId = (state as? QuickAddUiState.Content)?.defaultAccountId.orEmpty()
    accountCard?.let { card ->
        AccountSheet(
            card = card,
            icons = accountIcons,
            isDefault = defaultAccountId == card.account.id,
            onToggleDefault = {
                viewModel.handleEvent(QuickAddUiEvent.ToggleDefaultAccount(card.account.id))
            },
            onDismiss = { viewModel.handleEvent(QuickAddUiEvent.CloseAccount) },
            // Шторка сама скрывается и вызывает onDismiss перед действием: экран правки
            // и вкладка «Операции» открываются уже без неё.
            onEdit = { currentEditAccount(card.account.id) },
            onShowAll = { currentShowAll(card.account.id) },
            snackbarHostState = snackbarHostState,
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
    onAdd: (QuickAddAddKind) -> Unit,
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
                defaultAccountId = state.defaultAccountId,
                inner = inner,
                onEvent = onEvent,
                onAdd = onAdd,
            )
        }
    }
}

/**
 * Доска: плитки регистрируют границы целей в [QuickAddDragState], жест доски ведёт
 * полупрозрачную копию кольца за пальцем и на отпускании завершает валидную пару.
 * Один экземпляр состояния на доску — цели находятся между секциями. Страницы блоков
 * листаются свайпом, а во время перетаскивания — горизонтальным движением плитки, точки —
 * из [PagedRow]. Секция расходов забирает остаток
 * высоты после поступлений и счетов: число её ярусов считается по этому остатку,
 * поэтому вертикальный скролл доске не нужен.
 */
@Composable
private fun QuickAddBoard(
    board: QuickAddBoardUi,
    defaultAccountId: String,
    inner: PaddingValues,
    onEvent: (QuickAddUiEvent) -> Unit,
    onAdd: (QuickAddAddKind) -> Unit,
) {
    val drag = remember { QuickAddDragState() }
    val currentEvent by rememberUpdatedState(onEvent)
    val currentAdd by rememberUpdatedState(onAdd)
    val validTargets = remember(drag.sourceId, board) { validTargetsFor(drag.sourceId, board) }
    LaunchedEffect(validTargets) { drag.validTargets = validTargets }
    val hasSource = drag.active
    val horizontal = dimensionResource(R.dimen.space_lg)
    val contentPadding = appContentPadding(
        inner = inner,
        bottom = dimensionResource(R.dimen.screen_padding_bottom_fab),
        horizontal = 0.dp,
    )
    val onQuickAdd: (String, String) -> Unit = { source, target ->
        currentEvent(QuickAddUiEvent.QuickAdd(source, target))
    }
    val quickAddState = rememberUpdatedState(onQuickAdd)
    val boardState = rememberUpdatedState(board)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val origin = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(drag.active) {
        if (!drag.active) return@LaunchedEffect
        snapshotFlow { drag.targets.toMap() }
            .collect { drag.refreshHover() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin.value = it.positionInRoot() }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val source = drag.sources.entries
                        .firstOrNull { it.value.bounds.contains(origin.value + down.position) }
                        ?: return@awaitEachGesture
                    val sourceId = source.key
                    val sourceInfo = source.value
                    val longPress = awaitLongPressOrCancellation(down.id)
                        ?: return@awaitEachGesture
                    drag.begin(
                        sourceId = sourceId,
                        pointer = origin.value + longPress.position,
                        color = sourceInfo.color,
                        icon = sourceInfo.icon,
                    )
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    var released = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                released = true
                                break
                            }
                            if (change.positionChanged()) {
                                change.consume()
                                drag.move(origin.value + change.position, scope)
                            }
                        }
                    } finally {
                        if (!released) drag.reset()
                    }
                    if (released) {
                        drag.refreshHover()
                        val droppedFrom = drag.sourceId
                        val target = drag.hovered
                        drag.reset()
                        if (droppedFrom != null && target != null &&
                            target in validTargetsFor(droppedFrom, boardState.value)
                        ) {
                            quickAddState.value(droppedFrom, target)
                        }
                    }
                }
            },
    ) {
        val pageWidth = maxWidth - horizontal * 2
        val expenseTileHeight = quickAddTileHeight(compact = false)
        val gridRowGap = dimensionResource(R.dimen.quickadd_grid_gap_vertical)
        val pageDotsHeight = dimensionResource(R.dimen.space_sm) +
            dimensionResource(R.dimen.page_dot_size)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_lg)),
        ) {
                QuickAddPagedSection(
                    sectionKey = SECTION_INCOMES,
                    title = stringResource(R.string.quickadd_block_incomes),
                    items = board.incomes,
                    drag = drag,
                    pageWidth = pageWidth,
                    horizontal = horizontal,
                    rows = 1,
                    compact = true,
                    addKind = QuickAddAddKind.Income,
                    onAdd = { currentAdd(QuickAddAddKind.Income) },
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
                        compact = true,
                        iconContent = {
                            Icon(
                                imageVector = categoryIconVector(
                                    source.iconUi,
                                    source.icon,
                                    source.name,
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
                        dragIcon = categoryIconVector(
                            source.iconUi,
                            source.icon,
                            source.name,
                            TransactionKind.Income,
                        ),
                        highlighted = hasSource && source.id in validTargets,
                        hovered = drag.active && drag.hovered == source.id,
                        canDrag = true,
                        isTarget = false,
                        drag = drag,
                        onTap = { currentEvent(QuickAddUiEvent.TapIncome(source.id)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                QuickAddPagedSection(
                    sectionKey = SECTION_ACCOUNTS,
                    title = stringResource(R.string.quickadd_block_accounts),
                    items = board.accounts,
                    drag = drag,
                    pageWidth = pageWidth,
                    horizontal = horizontal,
                    rows = 1,
                    compact = true,
                    addKind = QuickAddAddKind.Account,
                    onAdd = { currentAdd(QuickAddAddKind.Account) },
                ) { account ->
                    val iconTint = categoryIconTint(MaterialTheme.colorScheme.primary)
                    Box(modifier = Modifier.weight(1f)) {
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
                            compact = true,
                            iconContent = {
                                AccountIcon(
                                    icon = account.icon,
                                    name = account.name,
                                    contentDescription = null,
                                    tint = iconTint,
                                )
                            },
                            dragColor = MaterialTheme.colorScheme.primary,
                            dragIcon = accountIconVectorOrFallback(account.icon, account.name),
                            highlighted = hasSource && account.id in validTargets,
                            hovered = drag.active && drag.hovered == account.id,
                            canDrag = true,
                            isTarget = true,
                            drag = drag,
                            onTap = { currentEvent(QuickAddUiEvent.OpenAccount(account.id)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (defaultAccountId == account.id) {
                            AccountDefaultStarBadge(
                                accountName = account.name,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(dimensionResource(R.dimen.space_sm))
                                    .testTag("quickadd_account_default_" + account.id),
                            )
                        }
                    }
                }
                QuickAddPagedSection(
                    sectionKey = SECTION_EXPENSES,
                    title = stringResource(R.string.quickadd_block_expenses),
                    items = board.cells,
                    drag = drag,
                    pageWidth = pageWidth,
                    horizontal = horizontal,
                    rows = 1,
                    compact = false,
                    addKind = QuickAddAddKind.Expense,
                    onAdd = { currentAdd(QuickAddAddKind.Expense) },
                    modifier = Modifier.weight(1f),
                    rowsForHeight = { availableHeight ->
                        quickAddExpenseRows(
                            itemCount = board.cells.size + 1,
                            availableHeight = availableHeight,
                            tileHeight = expenseTileHeight,
                            rowGap = gridRowGap,
                            dotsHeight = pageDotsHeight,
                        )
                    },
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
                        compact = false,
                        ringProgress = if (cell.hasLimit) cell.progress else null,
                        ringColor = if (cell.overspent) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        iconContent = {
                            Icon(
                                imageVector = categoryIconVector(
                                    cell.iconUi,
                                    cell.icon,
                                    cell.name,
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
                        dragIcon = categoryIconVector(
                            cell.iconUi,
                            cell.icon,
                            cell.name,
                            TransactionKind.Expense,
                        ),
                        highlighted = hasSource && cell.categoryId in validTargets,
                        hovered = drag.active && drag.hovered == cell.categoryId,
                        canDrag = false,
                        isTarget = true,
                        drag = drag,
                        onTap = { currentEvent(QuickAddUiEvent.TapExpense(cell.categoryId)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

        if (drag.active) {
            QuickGhost(drag = drag, modifier = Modifier.zIndex(2f))
        }
    }
}

/**
 * Секция-лента: заголовок и [PagedRow] по [rows] ярусов на страницу или по числу ярусов,
 * которое [rowsForHeight] считает из доступной высоты. Неполная страница добирает пустые
 * колонки/ярусы, чтобы высота блока не прыгала при листании. [modifier] с весом получает
 * секция расходов: её ярусы считаются по остатку высоты доски, поэтому вертикальный скролл
 * не нужен.
 */
@Composable
private fun <T> QuickAddPagedSection(
    sectionKey: String,
    title: String,
    items: List<T>,
    drag: QuickAddDragState,
    pageWidth: Dp,
    horizontal: Dp,
    rows: Int,
    compact: Boolean,
    addKind: QuickAddAddKind,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    rowsForHeight: ((Dp) -> Int)? = null,
    tile: @Composable RowScope.(T) -> Unit,
) {
    val cells = remember(items) { items.toQuickAddCells() }
    val renderTile: @Composable RowScope.(QuickAddCell<T>) -> Unit = { cell ->
        when (cell) {
            is QuickAddCell.Item -> tile(cell.value)
            QuickAddCell.Add -> QuickAddAddTile(
                kind = addKind,
                compact = compact,
                onClick = onAdd,
                modifier = Modifier.weight(1f),
            )
        }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
    ) {
        SectionHeaderRow(title = title)
        if (rowsForHeight != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val pageRows = rowsForHeight(maxHeight)
                QuickAddPager(
                    sectionKey = sectionKey,
                    drag = drag,
                    pages = remember(cells, pageRows) { quickAddPages(cells, pageRows) },
                    rows = pageRows,
                    pageWidth = pageWidth,
                    horizontal = horizontal,
                    label = title,
                    compact = compact,
                    tile = renderTile,
                )
            }
        } else {
            QuickAddPager(
                sectionKey = sectionKey,
                drag = drag,
                pages = remember(cells, rows) { quickAddPages(cells, rows) },
                rows = rows,
                pageWidth = pageWidth,
                horizontal = horizontal,
                label = title,
                compact = compact,
                tile = renderTile,
            )
        }
    }
}

/** Страницы одной секции: [rows] ярусов по [COLUMNS] плиток, пустые слоты держат размер. */
@Composable
private fun <T> QuickAddPager(
    sectionKey: String,
    drag: QuickAddDragState,
    pages: List<List<T>>,
    rows: Int,
    pageWidth: Dp,
    horizontal: Dp,
    label: String,
    compact: Boolean,
    tile: @Composable RowScope.(T) -> Unit,
) {
    val listState = rememberLazyListState()
    val pager = remember(listState, pages.size) { QuickAddPagerRef(listState, pages.size) }
    DisposableEffect(sectionKey, pager) {
        drag.pagers[sectionKey] = pager
        onDispose {
            if (drag.pagers[sectionKey] === pager) drag.pagers.remove(sectionKey)
        }
    }
    DisposableEffect(sectionKey) {
        onDispose { drag.sections.remove(sectionKey) }
    }
    PagedRow(
        pageCount = pages.size,
        pageWidth = pageWidth,
        label = label,
        horizontalPadding = horizontal,
        listState = listState,
        modifier = Modifier.onGloballyPositioned {
            drag.sections[sectionKey] = it.boundsInRoot()
        },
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
                                    .height(quickAddTileHeight(compact)),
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

@Preview(name = "QuickAdd · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "QuickAdd · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuickAddContentPreview() {
    ProCoinsTheme {
        QuickAddContent(
            state = QuickAddUiState.Content(
                defaultAccountId = "a1",
                board = QuickAddBoardUi(
                    accounts = listOf(
                        previewAccount("a1", "Зарплатная карта", 84_500.0),
                        previewAccount("a2", "Наличные", 12_300.0),
                        previewAccount("a3", "Кошелёк", 2_600.0),
                        previewAccount("a4", "Подушка", 50_000.0),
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
            onAdd = {},
        )
    }
}

private fun previewAccount(id: String, name: String, balance: Double) =
    AccountRowUi(id = id, name = name, icon = null, balance = balance, currency = "RUB")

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
