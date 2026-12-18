package ru.procoins.reborn.ui.components

import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import ru.procoins.reborn.R

/**
 * Горизонтальная лента страниц фиксированной ширины и точки под ней: блок листается
 * страницами по [pageWidth], снап останавливается на границе страницы, а не на элементе.
 * Точка — страница; пока страница одна, подсказки нет. [fillHeight] нужен блокам, которые
 * делят высоту доски: лента забирает остаток [Column], а страница заполняет его целиком.
 */
@Composable
fun PagedRow(
    pageCount: Int,
    pageWidth: Dp,
    label: String,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
    horizontalPadding: Dp = dimensionResource(R.dimen.screen_padding_horizontal),
    page: @Composable (Int) -> Unit,
) {
    if (pageCount <= 0) return
    val listState = rememberLazyListState()
    val pageWidthPx = with(LocalDensity.current) { pageWidth.roundToPx() }
    // Ближайшая страница, а не firstVisibleItemIndex: у LazyRow индекс меняется только
    // когда предыдущая страница ушла целиком. Вперёд точка отставала бы на пол-свайпа,
    // а назад перескакивала бы в начале жеста — направление меняло бы поведение.
    // Смещение читаем в derivedStateOf: иначе страница пересобиралась бы каждый кадр.
    val current by remember(listState, pageCount, pageWidthPx) {
        derivedStateOf {
            pagedRowPage(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                pageWidthPx = pageWidthPx,
                pageCount = pageCount,
            )
        }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            // Паддинг снаружи клипа: жёлоб остаётся пустым, соседняя страница в него
            // не выглядывает ни в покое, ни во время свайпа.
            modifier = (if (fillHeight) Modifier.weight(1f) else Modifier)
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .clipToBounds(),
            // Снап к началу страницы, а не к элементу внутри неё: остановка всегда на
            // целом блоке, поэтому столбцы сетки остаются в одной фазе с монетами.
            flingBehavior = rememberSnapFlingBehavior(
                lazyListState = listState,
                snapPosition = SnapPosition.Start,
            ),
        ) {
            items(count = pageCount) { index ->
                Box(
                    modifier = Modifier
                        .width(pageWidth)
                        .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier),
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
 * Страница, которая ближе к левому краю вьюпорта: индекс первого видимого элемента плюс
 * округлённая доля его ширины. Округление — порог в половину страницы, как у
 * `Math.round(scrollLeft / stride)` в прототипе: точка и страница меняются одновременно
 * и при прокрутке вперёд, и назад. [pageWidthPx] защищён от нуля — на нулевых ограничениях
 * раскладки остаётся первый видимый элемент.
 */
internal fun pagedRowPage(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    pageWidthPx: Int,
    pageCount: Int,
): Int {
    if (pageCount <= 0) return 0
    val fallback = firstVisibleItemIndex.coerceIn(0, pageCount - 1)
    if (pageWidthPx <= 0) return fallback
    val pageOffset = (firstVisibleItemScrollOffset.toLong() + pageWidthPx / 2) / pageWidthPx
    return (firstVisibleItemIndex.toLong() + pageOffset)
        .coerceIn(0L, (pageCount - 1).toLong())
        .toInt()
}
