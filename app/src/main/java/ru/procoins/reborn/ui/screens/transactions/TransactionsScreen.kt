package ru.procoins.reborn.ui.screens.transactions

import android.content.res.Configuration
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppCard
import ru.procoins.reborn.ui.components.AppChipRow
import ru.procoins.reborn.ui.components.AppConfirmDialog
import ru.procoins.reborn.ui.components.AppDismissChip
import ru.procoins.reborn.ui.components.AppDivider
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppSearchField
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.EmptyState
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.MonthAnimatedContent
import ru.procoins.reborn.ui.components.MonthStrip
import ru.procoins.reborn.ui.components.SplitTransactionRow
import ru.procoins.reborn.ui.components.previewSplitRow
import ru.procoins.reborn.ui.components.TransactionListRow
import ru.procoins.reborn.ui.components.TransactionSheet
import ru.procoins.reborn.ui.components.horizontalSwipe
import ru.procoins.reborn.ui.components.findActivity
import ru.procoins.reborn.ui.components.tabHeaderTopPadding
import ru.procoins.reborn.ui.components.tabPagePadding
import ru.procoins.reborn.ui.format.dayTitle
import ru.procoins.reborn.ui.format.signedTotal
import ru.procoins.reborn.ui.model.DayGroupUi
import ru.procoins.reborn.ui.model.calendarDayGroup
import ru.procoins.reborn.ui.model.TransactionRowUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import ru.procoins.reborn.ui.theme.appColors
import java.time.LocalDate

@Composable
fun TransactionsScreen(
    savedStateHandle: SavedStateHandle,
    onEditTransaction: (String) -> Unit,
    onEditSplit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Вкладка «Операции» читает тот же SavedStateHandle, что и навигация: сброс месяца и вида
    // при входе на вкладку приходит из `navigateToTab` и сразу виден ViewModel.
    val viewModel: TransactionsViewModel = appViewModel { container ->
        TransactionsViewModel(
            savedStateHandle = savedStateHandle,
            observeMonth = container.observeMonthTransactions,
            observeCategories = container.observeCategories,
            observeSubcategories = container.observeSubcategories,
            loadOperationTags = container.loadOperationTags,
            getRates = container.getRates,
            deleteTransaction = container.deleteTransaction,
            deleteSplitPurchase = container.deleteSplitPurchase,
            copyTransaction = container.copyTransaction,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectUiEffects(viewModel.uiEffect, snackbarHostState)

    TransactionsContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onEditTransaction = onEditTransaction,
        onEditSplit = onEditSplit,
        modifier = modifier,
    )
}

@Composable
fun TransactionsContent(
    state: TransactionsUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (TransactionsUiEvent) -> Unit,
    onEditTransaction: (String) -> Unit,
    onEditSplit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<TransactionRowUi?>(null) }
    // Тап по операции открывает шторку, а не форму: правка — одно из действий шторки.
    var sheetRow by remember { mutableStateOf<TransactionRowUi?>(null) }
    val content = state as? TransactionsUiState.Content

    // Любой тап вне поля поиска (шапка, чипы, строки, пустое место) снимает фокус и прячет
    // клавиатуру. Событие не потребляем — клик уходит своим обработчикам (строки, кнопки).
    var searchBounds by remember { mutableStateOf<Rect?>(null) }
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    // `LocalSoftwareKeyboardController.hide()` на Compose-вью не срабатывает после `clearFocus`,
    // поэтому IME прячем через оконный инсетс-контроллер.
    val imeController = remember(view) {
        view.context.findActivity()?.let { WindowInsetsControllerCompat(it.window, view) }
    }
    val dismissSearchFocus = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (searchBounds?.contains(down.position) != true) {
                imeController?.hide(WindowInsetsCompat.Type.ime())
                focusManager.clearFocus(force = true)
            }
            // Дожидаемся конца жеста, ничего не потребляя.
            waitForUpOrCancellation(pass = PointerEventPass.Initial)
        }
    }
    AppScreenScaffold(
        title = stringResource(R.string.nav_transactions),
        tabTopBar = true,
        modifier = modifier.then(dismissSearchFocus),
        actions = {
            content?.let { current ->
                val calendarMode = current.viewMode == TransactionsViewMode.Calendar
                IconButton(
                    onClick = { onEvent(TransactionsUiEvent.ToggleViewMode) },
                    modifier = Modifier.testTag("action_toggle_view"),
                ) {
                    Icon(
                        imageVector = if (calendarMode) Icons.AutoMirrored.Filled.List else Icons.Filled.CalendarMonth,
                        contentDescription = stringResource(
                            if (calendarMode) R.string.transactions_view_list else R.string.transactions_view_calendar
                        ),
                    )
                }
            }
        },
        snackbarHostState = snackbarHostState,
    ) { inner ->
        when (state) {
            TransactionsUiState.Loading -> LoadingState()
            is TransactionsUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(TransactionsUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is TransactionsUiState.Content -> TransactionsList(
                state = state,
                inner = inner,
                onEvent = onEvent,
                onRowTap = { sheetRow = it },
                onSearchBounds = { searchBounds = it },
            )
        }
    }

    // Шторка дня календаря: строки только для просмотра, в шторку операции не ведут.
    if (content != null && content.viewMode == TransactionsViewMode.Calendar) {
        val groups = content.groups
        content.selectedDate?.let { date ->
            TransactionsDaySheet(
                date = date,
                group = calendarDayGroup(groups, date),
                onDismiss = { onEvent(TransactionsUiEvent.DayDismissed) },
            )
        }
    }

    sheetRow?.let { row ->
        TransactionSheet(
            row = row,
            onDismiss = { sheetRow = null },
            onEdit = { target ->
                sheetRow = null
                if (target.isSplit) {
                    target.splitId?.let(onEditSplit)
                } else {
                    onEditTransaction(target.id)
                }
            },
            onCopy = { target ->
                sheetRow = null
                onEvent(TransactionsUiEvent.Copy(target.id))
            },
            onDelete = { target ->
                sheetRow = null
                pendingDelete = target
            },
            onPart = { part -> sheetRow = part },
        )
    }

    pendingDelete?.let { row ->
        val split = row.isSplit
        AppConfirmDialog(
            title = stringResource(
                if (split) R.string.transaction_split_delete_title else R.string.transaction_delete_title
            ),
            message = stringResource(
                if (split) {
                    R.string.transaction_split_delete_message
                } else {
                    R.string.transaction_delete_message
                }
            ),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                if (split) {
                    row.splitId?.let { onEvent(TransactionsUiEvent.DeleteSplit(it)) }
                } else {
                    onEvent(TransactionsUiEvent.Delete(row.id))
                }
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun TransactionsList(
    state: TransactionsUiState.Content,
    inner: PaddingValues,
    onEvent: (TransactionsUiEvent) -> Unit,
    onRowTap: (TransactionRowUi) -> Unit,
    onSearchBounds: (Rect) -> Unit,
) {
    val horizontal = dimensionResource(R.dimen.screen_padding_horizontal)
    Column(Modifier.fillMaxSize()) {
        // Шапка с месяцем, поиском и фильтрами стоит на месте; листается только страница месяца.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = horizontal,
                    end = horizontal,
                    top = tabHeaderTopPadding(inner),
                ),
        ) {
            TransactionsControls(state = state, onEvent = onEvent, onSearchBounds = onSearchBounds)
        }
        MonthAnimatedContent(
            targetState = state,
            monthOf = { it.month },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            // Календарь показывает и пустой месяц целиком: сетка с нулями — это тоже содержание.
            if (page.groups.isEmpty() && page.viewMode == TransactionsViewMode.List) {
                TransactionsEmptyPage(
                    contentPadding = tabPagePadding(inner = inner, top = 0.dp),
                    onEvent = onEvent,
                )
            } else {
                val pageHorizontal = if (page.viewMode == TransactionsViewMode.Calendar) {
                    dimensionResource(R.dimen.calendar_page_padding_horizontal)
                } else {
                    dimensionResource(R.dimen.screen_padding_horizontal)
                }
                TransactionsMonthPage(
                    state = page,
                    contentPadding = tabPagePadding(
                        inner = inner,
                        top = dimensionResource(R.dimen.space_xs),
                        horizontal = pageHorizontal,
                    ),
                    onEvent = onEvent,
                    onRowTap = onRowTap,
                )
            }
        }
    }
}

@Composable
private fun TransactionsMonthPage(
    state: TransactionsUiState.Content,
    contentPadding: PaddingValues,
    onEvent: (TransactionsUiEvent) -> Unit,
    onRowTap: (TransactionRowUi) -> Unit,
) {
    // Фильтр или вид заменяют набор строк: список стартует с первой строки, а не якорится на
    // исчезнувшем ключе (см. `AGENTS.md` §5).
    val listState = remember(state.query, state.viewMode) { LazyListState() }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .horizontalSwipe(
                onPrevious = { onEvent(TransactionsUiEvent.PreviousMonth) },
                onNext = { onEvent(TransactionsUiEvent.NextMonth) },
            ),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs)),
    ) {
        when (state.viewMode) {
            TransactionsViewMode.List -> {
                // «Пульс»: день — заголовок снаружи, строки дня внутри одной карточки.
                state.groups.forEach { group ->
                    item(key = "day-${group.date}") {
                        DayGroupCard(group = group, onRowTap = onRowTap)
                    }
                }
            }

            TransactionsViewMode.Calendar -> item(key = "calendar") {
                TransactionsCalendar(
                    calendar = state.calendar,
                    selectedDate = state.selectedDate,
                    onDayClick = { onEvent(TransactionsUiEvent.DaySelected(it)) },
                    modifier = Modifier.padding(
                        top = dimensionResource(R.dimen.space_sm),
                        bottom = dimensionResource(R.dimen.space_sm),
                    ),
                )
            }
        }
    }
}

/**
 * Пустой месяц: шапка с месяцем, поиском и фильтрами стоит на месте, а текст-подсказка —
 * по центру свободной области под чипсами. Скроллить нечего, поэтому это `Box`, а не
 * `LazyColumn`: в списке центрировать текст по занятой высоте нечем.
 */
@Composable
private fun TransactionsEmptyPage(
    contentPadding: PaddingValues,
    onEvent: (TransactionsUiEvent) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .horizontalSwipe(
                onPrevious = { onEvent(TransactionsUiEvent.PreviousMonth) },
                onNext = { onEvent(TransactionsUiEvent.NextMonth) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            text = stringResource(R.string.transactions_empty),
            textStyle = AppType.body,
            hint = stringResource(R.string.transactions_empty_hint),
        )
    }
}

/** Верхняя часть экрана: месяц, поиск и фильтры. Одна и та же в списке и в пустом месяце. */
@Composable
private fun TransactionsControls(
    state: TransactionsUiState.Content,
    onEvent: (TransactionsUiEvent) -> Unit,
    onSearchBounds: (Rect) -> Unit,
) {
    MonthStrip(
        month = state.month,
        onMonthSelected = { onEvent(TransactionsUiEvent.MonthSelected(it)) },
    )
    AppSearchField(
        value = state.query,
        onValueChange = { onEvent(TransactionsUiEvent.QueryChanged(it)) },
        placeholder = stringResource(R.string.transactions_search_hint),
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onSearchBounds(it.boundsInRoot()) }
            .padding(bottom = dimensionResource(R.dimen.space_sm)),
        testTag = "field_search",
    )
    AppChipRow(
        items = filterOptions(),
        isSelected = { it.first == state.filter },
        onSelect = { onEvent(TransactionsUiEvent.FilterChanged(it.first)) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = dimensionResource(R.dimen.space_sm)),
        label = { it.second },
    )
    // Фильтр по счёту приходит из карточки счёта: он не в ряду видов операций,
    // потому что комбинируется с ним, а не заменяет.
    state.accountFilterName?.let { name ->
        AppDismissChip(
            text = stringResource(R.string.transactions_account_filter, name),
            dismissLabel = stringResource(R.string.transactions_account_filter_clear),
            onDismiss = { onEvent(TransactionsUiEvent.ClearAccountFilter) },
            modifier = Modifier.padding(bottom = dimensionResource(R.dimen.space_sm)),
        )
    }
}

@Composable
internal fun DayGroupCard(
    group: DayGroupUi,
    /** `null` — строки только для просмотра (шторка дня календаря). */
    onRowTap: ((TransactionRowUi) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        DayHeader(group)
        Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
        AppCard(Modifier.fillMaxWidth(), padding = PaddingValues()) {
            group.rows.forEachIndexed { index, row ->
                if (index > 0) {
                    AppDivider()
                }
                val onClick: (() -> Unit)? = onRowTap?.let { tap -> { tap(row) } }
                if (row.isSplit) {
                    // Покупка: тап открывает шторку с составом и итогом — в списке одна строка.
                    SplitTransactionRow(
                        row = row,
                        onClick = onClick,
                    )
                } else {
                    TransactionListRow(
                        row = row,
                        onClick = onClick,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DayHeader(group: DayGroupUi) {
    // Итог дня — одно число (доход минус расход), как в макете: две раздельные суммы в
    // заголовке дня читались как ещё две строки списка.
    val net = group.income - group.expense
    val title = when (group.date) {
        Dates.today() -> stringResource(R.string.day_title_today, dayTitle(group.date))
        Dates.format(LocalDate.now().minusDays(1)) ->
            stringResource(R.string.day_title_yesterday, dayTitle(group.date))

        else -> dayTitle(group.date)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                start = dimensionResource(R.dimen.space_xs),
                top = dimensionResource(R.dimen.space_md),
                bottom = dimensionResource(R.dimen.space_xs),
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = AppType.meta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = dimensionResource(R.dimen.space_sm)),
        )
        Text(
            text = stringResource(R.string.transactions_day_total, signedTotal(net)),
            style = AppType.metaNumeric,
            color = if (net > 0) {
                MaterialTheme.appColors.success
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

/** Варианты фильтра: порядок чипов и пунктов меню — один, из одного источника. */
@Composable
private fun filterOptions(): List<Pair<TransactionsFilter, String>> = listOf(
    TransactionsFilter.All to stringResource(R.string.transactions_filter_all),
    TransactionsFilter.Expense to stringResource(R.string.transactions_filter_expense),
    TransactionsFilter.Income to stringResource(R.string.transactions_filter_income),
    TransactionsFilter.Transfer to stringResource(R.string.transactions_filter_transfer),
)

@Preview(name = "Transactions · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Transactions · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TransactionsContentPreview() {
    ProCoinsTheme {
        TransactionsContent(
            state = TransactionsUiState.Content(
                month = MonthKey("2026-10"),
                groups = listOf(
                    DayGroupUi(
                        date = "2026-10-24",
                        income = 0.0,
                        expense = 1_240.0,
                        rows = listOf(
                            TransactionRowUi("1", "Кофе", "Кафе", 320.0, "RUB", TransactionKind.Expense, "3", ""),
                            TransactionRowUi("2", "Такси", "Транспорт", 920.0, "RUB", TransactionKind.Expense, "4", ""),
                            previewSplitRow(),
                        ),
                    )
                ),
                query = "",
                filter = TransactionsFilter.All,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onEditTransaction = {},
            onEditSplit = {},
        )
    }
}