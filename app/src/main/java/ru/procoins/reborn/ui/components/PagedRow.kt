package ru.procoins.reborn.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import ru.procoins.reborn.R

/**
 * Горизонтальная лента страниц фиксированной ширины и точки под ней: блок листается
 * страницами по [pageWidth], снап останавливается на границе страницы, а не на элементе.
 * За один флинг — не больше одной страницы, даже от лёгкого толчка: скорость не уносит
 * через несколько страниц. Точка — страница; пока страница одна, подсказки нет. [fillHeight]
 * нужен блокам, которые делят высоту доски: лента забирает остаток [Column], а страница
 * заполняет его целиком. [initialPage] — страница, с которой лента открывается: смена
 * значения пересоздаёт состояние ленты и переносит её на новую стартовую страницу.
 * [listState] — внешняя лента, если экран сам листает страницы во время жеста; без неё
 * состояние создаётся здесь и живёт по [initialPage].
 */
@Composable
fun PagedRow(
    pageCount: Int,
    pageWidth: Dp,
    label: String,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
    horizontalPadding: Dp = dimensionResource(R.dimen.screen_padding_horizontal),
    initialPage: Int = 0,
    listState: LazyListState? = null,
    page: @Composable (Int) -> Unit,
) {
    if (pageCount <= 0) return
    val rowState: LazyListState = listState ?: key(initialPage) {
        rememberLazyListState(
            initialFirstVisibleItemIndex = initialPage.coerceIn(0, pageCount - 1),
        )
    }
    // Слот страницы шире её содержимого на два боковых жёлоба: в покое страница стоит
    // на жёлобе экрана, а между соседними страницами остаётся зазор в два жёлоба —
    // крайние плитки не слипаются на границе, как в прототипе.
    val pageSlotWidth = pageWidth + horizontalPadding * 2
    val pageStridePx = with(LocalDensity.current) { pageSlotWidth.roundToPx() }
    val minFlingVelocity = with(LocalDensity.current) {
        dimensionResource(R.dimen.paged_row_min_fling_velocity).toPx()
    }
    // Ближайшая страница, а не firstVisibleItemIndex: у LazyRow индекс меняется только
    // когда предыдущая страница ушла целиком. Вперёд точка отставала бы на пол-свайпа,
    // а назад перескакивала бы в начале жеста — направление меняло бы поведение.
    // Смещение читаем в derivedStateOf: иначе страница пересобиралась бы каждый кадр.
    val current by remember(rowState, pageCount, pageStridePx) {
        derivedStateOf {
            pagedRowPage(
                firstVisibleItemIndex = rowState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = rowState.firstVisibleItemScrollOffset,
                pageStridePx = pageStridePx,
                pageCount = pageCount,
            )
        }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            state = rowState,
            modifier = (if (fillHeight) Modifier.weight(1f) else Modifier)
                .fillMaxWidth()
                .clipToBounds(),
            // Остановка всегда на целом блоке, и за один флинг — не дальше соседней
            // страницы; столбцы сетки остаются в одной фазе с монетами.
            flingBehavior = rememberPagedRowFlingBehavior(
                listState = rowState,
                pageCount = pageCount,
                pageStridePx = pageStridePx,
                minFlingVelocity = minFlingVelocity,
            ),
        ) {
            items(count = pageCount) { index ->
                Box(
                    modifier = Modifier
                        .width(pageSlotWidth)
                        .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                        .padding(horizontal = horizontalPadding),
                ) {
                    page(index)
                }
            }
        }
        if (pageCount > 1) {
            PageDots(
                count = pageCount,
                current = current,
                contentDescription = stringResource(
                    R.string.paged_row_description,
                    label,
                    current + 1,
                    pageCount,
                ),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = dimensionResource(R.dimen.space_sm)),
            )
        }
    }
}

/**
 * Флинг ленты страниц: анимация всегда приземляется на соседнюю или текущую страницу,
 * независимо от силы толчка; пружина мягче стандартной, поэтому листание спокойнее.
 */
@Composable
private fun rememberPagedRowFlingBehavior(
    listState: LazyListState,
    pageCount: Int,
    pageStridePx: Int,
    minFlingVelocity: Float,
): FlingBehavior {
    val snapSpec = remember {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow,
        )
    }
    return remember(listState, pageCount, pageStridePx, minFlingVelocity, snapSpec) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                if (pageCount <= 0 || pageStridePx <= 0) return 0f
                val currentOffset = listState.firstVisibleItemIndex.toFloat() * pageStridePx +
                    listState.firstVisibleItemScrollOffset
                val position = currentOffset / pageStridePx
                val target = pagedRowFlingTarget(
                    pagePosition = position,
                    velocity = initialVelocity,
                    pageCount = pageCount,
                    minFlingVelocity = minFlingVelocity,
                )
                val delta = target * pageStridePx - currentOffset
                var consumed = 0f
                animate(
                    initialValue = 0f,
                    targetValue = delta,
                    animationSpec = snapSpec,
                ) { value, _ ->
                    consumed += scrollBy(value - consumed)
                }
                return 0f
            }
        }
    }
}

/**
 * Целевая страница флинга: быстрый толчок двигает на одну страницу вперёд/назад от
 * текущей позиции, медленный — к ближайшей. Никогда не перепрыгивает несколько страниц.
 */
internal fun pagedRowFlingTarget(
    pagePosition: Float,
    velocity: Float,
    pageCount: Int,
    minFlingVelocity: Float,
): Int {
    if (pageCount <= 1) return 0
    val fast = abs(velocity) >= minFlingVelocity
    val target = when {
        fast && velocity > 0f -> floor(pagePosition).toInt() + 1
        fast && velocity < 0f -> ceil(pagePosition).toInt() - 1
        else -> pagePosition.roundToInt()
    }
    return target.coerceIn(0, pageCount - 1)
}

/**
 * Страница, которая ближе к левому краю вьюпорта: индекс первого видимого элемента плюс
 * округлённая доля его шага. Округление — порог в половину страницы, как у
 * `Math.round(scrollLeft / stride)` в прототипе: точка и страница меняются одновременно
 * и при прокрутке вперёд, и назад. [pageStridePx] — шаг страницы вместе с боковыми жёлобами;
 * защищён от нуля — на нулевых ограничениях раскладки остаётся первый видимый элемент.
 */
internal fun pagedRowPage(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    pageStridePx: Int,
    pageCount: Int,
): Int {
    if (pageCount <= 0) return 0
    val fallback = firstVisibleItemIndex.coerceIn(0, pageCount - 1)
    if (pageStridePx <= 0) return fallback
    val pageOffset = (firstVisibleItemScrollOffset.toLong() + pageStridePx / 2) / pageStridePx
    return (firstVisibleItemIndex.toLong() + pageOffset)
        .coerceIn(0L, (pageCount - 1).toLong())
        .toInt()
}
