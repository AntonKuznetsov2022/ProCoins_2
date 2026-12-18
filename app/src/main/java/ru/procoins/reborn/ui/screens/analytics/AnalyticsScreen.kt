package ru.procoins.reborn.ui.screens.analytics

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AnalyticsSnapshot
import ru.procoins.reborn.domain.model.CategorySlice
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.MonthPoint
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppCard
import ru.procoins.reborn.ui.components.AppChipRow
import ru.procoins.reborn.ui.components.AppDateRangePickerDialog
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.CategoryStructureRow
import ru.procoins.reborn.ui.components.EmptyState
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.SectionHeader
import ru.procoins.reborn.ui.components.tabContentPadding
import ru.procoins.reborn.ui.format.monthShort
import ru.procoins.reborn.ui.format.sharePercent
import ru.procoins.reborn.ui.model.CategorySliceUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import ru.procoins.reborn.ui.theme.appColors
import java.time.LocalDate

@Composable
fun AnalyticsScreen(modifier: Modifier = Modifier) {
    val viewModel: AnalyticsViewModel = appViewModel {
        AnalyticsViewModel(it.ledgerSnapshotCache, it.buildAnalytics)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    AnalyticsContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        modifier = modifier,
    )
}

@Composable
fun AnalyticsContent(
    state: AnalyticsUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (AnalyticsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRangePicker by remember { mutableStateOf(false) }
    val content = state as? AnalyticsUiState.Content

    AppScreenScaffold(
        title = stringResource(R.string.nav_analytics),
        tabTopBar = true,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    ) { inner ->
        when (state) {
            AnalyticsUiState.Loading -> LoadingState()
            is AnalyticsUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(AnalyticsUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is AnalyticsUiState.Content -> AnalyticsList(
                state = state,
                inner = inner,
                onEvent = onEvent,
                onOpenRangePicker = { showRangePicker = true },
            )
        }
    }

    if (showRangePicker) {
        // Один календарь. Для календарных периодов он открывается пустым, а если на экране
        // уже произвольный период (в том числе месяц, выбранный на графике) — с его датами.
        val customRange = content?.range?.takeIf { content.period == null }
        AppDateRangePickerDialog(
            initialFrom = customRange?.from,
            initialTo = customRange?.to,
            onDismiss = { showRangePicker = false },
            onConfirm = { from, to ->
                showRangePicker = false
                onEvent(AnalyticsUiEvent.RangeSelected(from, to))
            },
        )
    }
}

@Composable
private fun AnalyticsList(
    state: AnalyticsUiState.Content,
    inner: androidx.compose.foundation.layout.PaddingValues,
    onEvent: (AnalyticsUiEvent) -> Unit,
    onOpenRangePicker: () -> Unit,
) {
    val analytics = state.snapshot
    val structure = remember(analytics.structure) { analytics.structure.take(STRUCTURE_LIMIT) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = tabContentPadding(inner),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        item(key = "period") {
            // Над чипсами всегда видно, какие именно даты попали в период: «3 мес» — это
            // 1 января – 31 марта, а не абстрактное «три месяца».
            val monthsGenitive = stringArrayResource(R.array.months_genitive)
            fun rangeDate(date: LocalDate): String =
                "${date.dayOfMonth} ${monthsGenitive[date.monthValue - 1]} ${date.year}"
            Text(
                text = stringResource(
                    R.string.analytics_range_value,
                    rangeDate(state.range.from),
                    rangeDate(state.range.to),
                ),
                style = AppType.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
            ) {
                AppChipRow(
                    items = AnalyticsPeriod.entries,
                    isSelected = { state.period == it },
                    onSelect = { onEvent(AnalyticsUiEvent.PeriodSelected(it)) },
                    modifier = Modifier.weight(1f),
                    wrap = true,
                    testTag = { "period_${it.name.lowercase()}" },
                    label = { stringResource(it.labelRes) },
                )
                // «Свой период» — иконка календаря: без подложки, при активном произвольном
                // диапазоне меняется только её цвет.
                val customSelected = state.period == null
                IconButton(
                    onClick = onOpenRangePicker,
                    modifier = Modifier.size(dimensionResource(R.dimen.touch_target)),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = stringResource(R.string.analytics_period_custom),
                        tint = if (customSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        item(key = "dynamics") {
            AppCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_lg))) {
                    Legend(stringResource(R.string.analytics_income), MaterialTheme.appColors.success)
                    Legend(stringResource(R.string.analytics_expense), MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
                if (analytics.months.isEmpty()) {
                    EmptyState(stringResource(R.string.analytics_not_enough_data))
                } else {
                    MonthBars(
                        months = analytics.months,
                        onMonthClick = { onEvent(AnalyticsUiEvent.MonthSelected(it)) },
                    )
                }
            }
        }

        item(key = "totals") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                MiniStat(
                    label = stringResource(R.string.analytics_income),
                    value = Money.format(analytics.totalIncome),
                    valueColor = MaterialTheme.appColors.success,
                    modifier = Modifier.weight(1f),
                )
                MiniStat(
                    label = stringResource(R.string.analytics_expense),
                    value = Money.format(analytics.totalExpense),
                    valueColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "structure") {
            AppCard(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.analytics_structure))
                Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
                if (analytics.structure.isEmpty()) {
                    Text(
                        text = stringResource(R.string.analytics_no_expenses),
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    structure.forEachIndexed { index, slice ->
                        CategoryStructureRow(
                            slice = slice.toUi(),
                            index = index,
                            value = stringResource(
                                R.string.analytics_share,
                                Money.format(slice.amount),
                                sharePercent(slice.share),
                            ),
                            valueStyle = AppType.supporting,
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(dimensionResource(R.dimen.legend_dot_size))
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(dimensionResource(R.dimen.legend_gap)))
        Text(
            text = label,
            style = AppType.meta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MonthBars(
    months: List<MonthPoint>,
    onMonthClick: (MonthKey) -> Unit = {},
) {
    val maxValue = months.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1.0) ?: 1.0
    val barsHeight = dimensionResource(R.dimen.chart_bars_height)
    Row(
        Modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.chart_height)),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom,
    ) {
        months.forEach { point ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.analytics_month_open),
                        onClick = { onMonthClick(point.month) },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.height(barsHeight),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.chart_bar_gap)),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Bar(value = point.income, maxValue = maxValue, color = MaterialTheme.appColors.success, maxHeight = barsHeight)
                    Bar(value = point.expense, maxValue = maxValue, color = MaterialTheme.colorScheme.error, maxHeight = barsHeight)
                }
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                Text(
                    text = monthShort(point.month),
                    style = AppType.meta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Bar(
    value: Double,
    maxValue: Double,
    color: Color,
    maxHeight: androidx.compose.ui.unit.Dp,
) {
    val ratio = (value / maxValue).coerceIn(0.0, 1.0).toFloat()
    val height = (maxHeight * ratio).coerceAtLeast(dimensionResource(R.dimen.chart_bar_min_height))
    Box(
        Modifier
            .width(dimensionResource(R.dimen.chart_bar_width))
            .height(height)
            .clip(
                RoundedCornerShape(
                    topStart = dimensionResource(R.dimen.chart_bar_corner),
                    topEnd = dimensionResource(R.dimen.chart_bar_corner),
                )
            )
            .background(color)
    )
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier) {
        Text(
            text = label,
            style = AppType.meta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
        Text(text = value, style = AppType.amountEmphasis, color = valueColor)
    }
}

private fun CategorySlice.toUi() = CategorySliceUi(
    categoryId = categoryId,
    name = name,
    color = color,
    amount = amount,
    share = share,
)

private const val STRUCTURE_LIMIT = 10

@Preview(name = "Analytics · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Analytics · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AnalyticsContentPreview() {
    ProCoinsTheme {
        AnalyticsContent(
            state = AnalyticsUiState.Content(
                period = AnalyticsPeriod.Half,
                range = AnalyticsPeriod.Half.rangeIn(2026),
                snapshot = AnalyticsSnapshot(
                    months = listOf(
                        MonthPoint(MonthKey("2026-09"), 120_000.0, 74_000.0),
                        MonthPoint(MonthKey("2026-10"), 130_000.0, 81_000.0),
                    ),
                    structure = listOf(
                        CategorySlice("1", "Продукты", "", 44_000.0, 0.54f),
                        CategorySlice("2", "Транспорт", "", 18_000.0, 0.22f),
                    ),
                    totalIncome = 250_000.0,
                    totalExpense = 155_000.0,
                    averageExpensePerDay = 861.0,
                    operationCount = 128,
                ),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
