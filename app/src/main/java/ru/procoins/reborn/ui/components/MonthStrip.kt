package ru.procoins.reborn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.ui.theme.AppType
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/**
 * Лента месяцев в шапке «Операций»: выбранный месяц по центру жирным с полосой-индикатором,
 * соседние серым и частично обрезаны у краёв. Лента листается влево/вправо со снапом к центру;
 * выбранным становится месяц в центре. У месяцев другого года подписан год.
 */
@Composable
fun MonthStrip(
    month: MonthKey,
    onMonthSelected: (MonthKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val names = stringArrayResource(R.array.months_full)
    val itemWidth = dimensionResource(R.dimen.month_strip_item_width)
    val itemHeight = dimensionResource(R.dimen.month_strip_height)
    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(itemHeight).clipToBounds()) {
        val edgePadding = ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)
        val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = monthStripIndex(month),
        )
        // Offset элементов отсчитывается после бокового паддинга: у центрированного месяц начинается с нуля.
        val centeredIndex = remember(listState, itemWidthPx) {
            derivedStateOf {
                val target = itemWidthPx / 2f
                listState.layoutInfo.visibleItemsInfo
                    .minByOrNull { abs(it.offset + it.size / 2f - target) }?.index
                    ?: monthStripIndex(month)
            }
        }
        val centered by centeredIndex
        val centeredMonth = monthStripMonth(centered)
        val latestMonth by rememberUpdatedState(month)
        val latestOnMonthSelected by rememberUpdatedState(onMonthSelected)

        // Внешняя смена месяца (свайп по операциям) двигает ленту к выбранному месяцу.
        LaunchedEffect(month) {
            val target = monthStripIndex(month)
            if (centeredIndex.value != target) listState.animateScrollToItem(target)
        }
        // Экран переключается один раз — после остановки, а не на каждый кадр прокрутки.
        LaunchedEffect(listState) {
            snapshotFlow { listState.isScrollInProgress }
                .distinctUntilChanged()
                .drop(1)
                .filter { scrolling -> !scrolling }
                .collect {
                    val settled = monthStripMonth(centeredIndex.value)
                    if (settled != latestMonth) latestOnMonthSelected(settled)
                }
        }

        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().height(itemHeight),
            contentPadding = PaddingValues(horizontal = edgePadding),
            flingBehavior = rememberSnapFlingBehavior(
                lazyListState = listState,
                snapPosition = SnapPosition.Center,
            ),
        ) {
            items(count = MONTH_STRIP_COUNT, key = { index -> index }) { index ->
                val itemMonth = monthStripMonth(index)
                val isSelected = index == centered
                MonthStripItem(
                    monthName = names.getOrElse(itemMonth.month - 1) { itemMonth.value },
                    yearText = itemMonth.year.toString()
                        .takeIf { monthStripShowsYear(itemMonth, centeredMonth) },
                    selected = isSelected,
                    modifier = Modifier
                        .width(itemWidth)
                        .height(itemHeight)
                        .clickable(role = Role.Button) { onMonthSelected(itemMonth) }
                        .semantics { selected = isSelected }
                        .testTag("month_item_${itemMonth.value}"),
                )
            }
        }
    }
}

@Composable
private fun MonthStripItem(
    monthName: String,
    yearText: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val indicatorHeight = dimensionResource(R.dimen.month_strip_indicator_height)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = monthName,
                style = if (selected) AppType.amountEmphasis else AppType.body,
                color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
            )
            yearText?.let {
                Text(
                    text = it,
                    style = AppType.supporting,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(indicatorHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(scheme.primary)
                    .testTag("month_indicator"),
            )
        }
    }
}

/** Год показываем только у месяцев другого года, чем выбранный: подпись отмечает границу годов. */
internal fun monthStripShowsYear(month: MonthKey, centered: MonthKey): Boolean =
    month.year != centered.year

/** Направление перелистывания по горизонтальному свайпу: вправо — назад, влево — вперёд. */
internal enum class HorizontalSwipeDirection { Previous, Next }

/**
 * Куда перелистнуть страницу по накопленному горизонтальному сдвигу [dragPx]. Сдвиг меньше
 * [thresholdPx] в любую сторону игнорируется: короткое дрожание пальца при тапе страницу не меняет.
 */
internal fun horizontalSwipeDirection(dragPx: Float, thresholdPx: Float): HorizontalSwipeDirection? = when {
    dragPx >= thresholdPx -> HorizontalSwipeDirection.Previous
    dragPx <= -thresholdPx -> HorizontalSwipeDirection.Next
    else -> null
}

/**
 * Модификатор горизонтального свайпа по странице (месяц, вид операции). Вертикальный скролл
 * содержимого не перехватывается: Compose распознаёт только горизонтальный жест после touch slop.
 */
@Composable
internal fun Modifier.horizontalSwipe(
    onPrevious: () -> Unit,
    onNext: () -> Unit,
): Modifier {
    val threshold = dimensionResource(R.dimen.horizontal_swipe_threshold)
    val thresholdPx = with(LocalDensity.current) { threshold.toPx() }
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentOnNext by rememberUpdatedState(onNext)
    return pointerInput(thresholdPx) {
        var totalDrag = 0f
        detectHorizontalDragGestures(
            onDragStart = { totalDrag = 0f },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                totalDrag += dragAmount
            },
            onDragEnd = {
                when (horizontalSwipeDirection(totalDrag, thresholdPx)) {
                    HorizontalSwipeDirection.Previous -> currentOnPrevious()
                    HorizontalSwipeDirection.Next -> currentOnNext()
                    null -> Unit
                }
                totalDrag = 0f
            },
            onDragCancel = { totalDrag = 0f },
        )
    }
}

/** Лента покрывает 1800–2299 годы; месяц вне диапазона прижимается к краю. */
private val MONTH_STRIP_START = YearMonth.of(1800, 1)
private const val MONTH_STRIP_YEARS = 500
internal const val MONTH_STRIP_COUNT = MONTH_STRIP_YEARS * 12

/** Индекс месяца в ленте: 0 — январь 1800, последний — декабрь 2299. */
internal fun monthStripIndex(month: MonthKey): Int =
    ((month.year - MONTH_STRIP_START.year) * 12 + (month.month - 1))
        .coerceIn(0, MONTH_STRIP_COUNT - 1)

/** Месяц по индексу ленты; обратная к [monthStripIndex] на всём диапазоне ленты. */
internal fun monthStripMonth(index: Int): MonthKey =
    MonthKey.of(MONTH_STRIP_START.plusMonths(index.coerceIn(0, MONTH_STRIP_COUNT - 1).toLong()))
