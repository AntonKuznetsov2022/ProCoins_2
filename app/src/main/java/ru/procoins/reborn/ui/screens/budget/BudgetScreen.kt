package ru.procoins.reborn.ui.screens.budget

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.BudgetAlert
import ru.procoins.reborn.domain.model.BudgetLimit
import ru.procoins.reborn.domain.model.BudgetMonthOverview
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppProgressBar
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.appCardContainerColor
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.categoryColor
import ru.procoins.reborn.ui.components.categoryIcon
import ru.procoins.reborn.ui.components.categoryIconTint
import ru.procoins.reborn.ui.components.tabContentPadding
import ru.procoins.reborn.ui.format.monthNameGenitive
import ru.procoins.reborn.ui.format.monthTitle
import ru.procoins.reborn.ui.theme.AppType

/** Тёмная подпись на hero-карточке: приглушаем не роль, а только её прозрачность. */
private const val HERO_CAPTION_ALPHA = 0.8f
private const val HERO_TRACK_ALPHA = 0.18f
private const val LIMIT_ICON_TINT_ALPHA = 0.16f

@Composable
fun BudgetScreen(modifier: Modifier = Modifier) {
    val viewModel: BudgetViewModel = appViewModel {
        BudgetViewModel(
            snapshotCache = it.ledgerSnapshotCache,
            buildBudgetMonth = it.buildBudgetMonth,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BudgetContent(
        state = state,
        onEvent = viewModel::handleEvent,
        modifier = modifier,
    )
}

@Composable
fun BudgetContent(
    state: BudgetUiState,
    onEvent: (BudgetUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScreenScaffold(
        title = stringResource(R.string.app_name),
        tabTopBar = true,
        modifier = modifier,
    ) { inner ->
        when (state) {
            BudgetUiState.Loading -> LoadingState()
            is BudgetUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(BudgetUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is BudgetUiState.Content -> {
                if (state.overview.hasBudget) {
                    BudgetMonthContent(
                        overview = state.overview,
                        inner = inner,
                        onEvent = onEvent,
                    )
                } else {
                    BudgetEmptyMonth(
                        overview = state.overview,
                        inner = inner,
                        onEvent = onEvent,
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetMonthContent(
    overview: BudgetMonthOverview,
    inner: androidx.compose.foundation.layout.PaddingValues,
    onEvent: (BudgetUiEvent) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = tabContentPadding(inner),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
    ) {
        item(key = "month") {
            BudgetMonthNavigator(month = overview.month, onEvent = onEvent)
        }
        item(key = "hero") { BudgetHero(overview) }
        item(key = "stats") { BudgetStats(overview) }
        overview.alerts.firstOrNull()?.let { alert ->
            item(key = "alert") { BudgetAlertBanner(alert) }
        }
        item(key = "limits-title") {
            Text(
                text = stringResource(R.string.budget_limits_title),
                style = AppType.bodyEmphasis,
                modifier = Modifier.padding(top = dimensionResource(R.dimen.space_xs)),
            )
        }
        items(overview.topLimits, key = { it.categoryId }) { limit ->
            BudgetLimitCard(limit)
        }
    }
}

@Composable
private fun BudgetEmptyMonth(
    overview: BudgetMonthOverview,
    inner: androidx.compose.foundation.layout.PaddingValues,
    onEvent: (BudgetUiEvent) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(tabContentPadding(inner)),
    ) {
        BudgetMonthNavigator(month = overview.month, onEvent = onEvent)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            BudgetEmptyState(overview.month)
        }
    }
}

@Composable
private fun BudgetMonthNavigator(
    month: MonthKey,
    onEvent: (BudgetUiEvent) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { onEvent(BudgetUiEvent.PreviousMonth) },
            modifier = Modifier.testTag("budget_previous_month"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.budget_previous_month),
                modifier = Modifier.size(dimensionResource(R.dimen.top_bar_icon_size)),
            )
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = CircleShape,
            ) {
                Box(
                    modifier = Modifier
                        .height(dimensionResource(R.dimen.budget_month_pill_height))
                        .padding(horizontal = dimensionResource(R.dimen.space_lg)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = monthTitle(month),
                        style = AppType.bodyEmphasis,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        IconButton(
            onClick = { onEvent(BudgetUiEvent.NextMonth) },
            modifier = Modifier.testTag("budget_next_month"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.budget_next_month),
                modifier = Modifier.size(dimensionResource(R.dimen.top_bar_icon_size)),
            )
        }
    }
}

@Composable
private fun BudgetHero(overview: BudgetMonthOverview) {
    val inverse = MaterialTheme.colorScheme.inverseOnSurface
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(dimensionResource(R.dimen.card_corner)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = inverse,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(dimensionResource(R.dimen.space_lg)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BudgetHeroRing(overview)
            Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(dimensionResource(R.dimen.page_dot_size))
                        .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape),
                )
                Spacer(Modifier.width(dimensionResource(R.dimen.space_sm)))
                Text(
                    text = stringResource(R.string.budget_spent, Money.format(overview.spent)),
                    style = AppType.supporting,
                    color = inverse.copy(alpha = HERO_CAPTION_ALPHA),
                )
            }
        }
    }
}

@Composable
private fun BudgetHeroRing(overview: BudgetMonthOverview) {
    val inverse = MaterialTheme.colorScheme.inverseOnSurface
    val ringSize = dimensionResource(R.dimen.budget_ring_size)
    val strokeWidth = dimensionResource(R.dimen.budget_ring_stroke)
    val trackColor = inverse.copy(alpha = HERO_TRACK_ALPHA)
    // На inverseSurface (светлая — тёмная карточка, тёмная — светлая) брендовая заливка
    // primaryContainer теряет контраст; inversePrimary — парная роль для обратной поверхности.
    val progressColor = MaterialTheme.colorScheme.inversePrimary
    val progress = overview.spentPercent / 100f
    Box(
        modifier = Modifier.size(ringSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            val style = Stroke(width = stroke, cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = style,
            )
            if (progress > 0f) {
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = style,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.budget_left),
                style = AppType.supporting,
                color = inverse.copy(alpha = HERO_CAPTION_ALPHA),
            )
            Text(
                text = Money.format(overview.left),
                style = AppType.amountPrimary,
                color = inverse,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.budget_of_limit, Money.format(overview.limit)),
                style = AppType.supporting,
                color = inverse.copy(alpha = HERO_CAPTION_ALPHA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BudgetStats(overview: BudgetMonthOverview) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
    ) {
        BudgetStatCard(
            label = stringResource(R.string.budget_per_day),
            value = Money.format(overview.daily),
            modifier = Modifier.weight(1f),
        )
        BudgetStatCard(
            label = stringResource(R.string.budget_until_end),
            value = stringResource(R.string.budget_days_left, overview.daysLeft),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BudgetStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(dimensionResource(R.dimen.card_corner)),
        color = appCardContainerColor(),
        border = BorderStroke(
            width = dimensionResource(R.dimen.field_border_width),
            color = MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(R.dimen.card_padding_horizontal),
                    vertical = dimensionResource(R.dimen.card_padding_vertical),
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
        ) {
            Text(
                text = label,
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = AppType.amountEmphasis,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BudgetAlertBanner(alert: BudgetAlert) {
    val text = if (alert.overspent) {
        stringResource(R.string.budget_alert_overspent, alert.name, Money.format(alert.overrun))
    } else {
        stringResource(R.string.budget_alert_near_limit, alert.name, alert.percent)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(dimensionResource(R.dimen.card_corner)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(R.dimen.card_padding_horizontal),
                    vertical = dimensionResource(R.dimen.card_padding_vertical),
                ),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(dimensionResource(R.dimen.icon_size_small)),
            )
            Spacer(Modifier.width(dimensionResource(R.dimen.space_sm)))
            Text(
                text = text,
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun BudgetLimitCard(limit: BudgetLimit) {
    val accent = remember(limit.color, limit.categoryId) {
        categoryColor(limit.color, limit.categoryId.hashCode())
    }
    val iconTint = categoryIconTint(accent)
    val icon = remember(limit.name, limit.icon) {
        categoryIcon(
            categoryName = limit.name,
            categoryIcon = limit.icon,
            content = "",
            kind = TransactionKind.Expense,
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = appCardContainerColor(),
        shape = RoundedCornerShape(dimensionResource(R.dimen.card_corner)),
        border = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
            BorderStroke(
                dimensionResource(R.dimen.field_border_width),
                MaterialTheme.colorScheme.outlineVariant,
            )
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(R.dimen.card_padding_horizontal),
                    vertical = dimensionResource(R.dimen.card_padding_vertical),
                ),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(dimensionResource(R.dimen.budget_limit_icon_size))
                    .clip(CircleShape)
                    .background(accent.copy(alpha = LIMIT_ICON_TINT_ALPHA)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                )
            }
            Spacer(Modifier.width(dimensionResource(R.dimen.space_md)))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
                ) {
                    Text(
                        text = limit.name,
                        style = AppType.body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.budget_percent, limit.percent),
                        style = AppType.bodyEmphasis,
                        color = if (limit.overspent) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
                Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                AppProgressBar(
                    progress = limit.progress,
                    color = if (limit.overspent) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
                Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (limit.overspent) {
                            stringResource(R.string.budget_limit_overspent, Money.format(limit.remaining))
                        } else {
                            stringResource(R.string.budget_limit_remaining, Money.format(limit.remaining))
                        },
                        style = AppType.supporting,
                        color = if (limit.overspent) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = Money.format(limit.plan),
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetEmptyState(month: MonthKey) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimensionResource(R.dimen.space_2xl)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(dimensionResource(R.dimen.budget_empty_icon_box))
                .clip(RoundedCornerShape(dimensionResource(R.dimen.card_corner)))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.AccountBalanceWallet,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(dimensionResource(R.dimen.budget_empty_icon_size)),
            )
        }
        Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
        Text(
            text = stringResource(R.string.budget_empty_title, monthNameGenitive(month)),
            style = AppType.dialogTitle,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
        Text(
            text = stringResource(R.string.budget_empty_hint),
            style = AppType.supporting,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
