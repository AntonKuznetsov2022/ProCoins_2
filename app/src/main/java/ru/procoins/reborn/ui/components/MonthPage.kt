package ru.procoins.reborn.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import ru.procoins.reborn.domain.model.MonthKey

/** Длительность перелистывания страницы: как слайд деталей и шагов создания кода. */
private const val PAGE_SLIDE_MILLIS = 240

/**
 * Смена страницы как горизонтальный слайд: старая уезжает в сторону, новая въезжает с
 * противоположной. Направление задаёт [forward]; обновления данных той же страницы переход
 * не запускают ([contentKey]), поэтому это только перелистывание, а не анимация каждого кадра.
 */
@Composable
fun <T> PageAnimatedContent(
    targetState: T,
    contentKey: (T) -> Any?,
    forward: (T, T) -> Boolean,
    modifier: Modifier = Modifier,
    label: String = "page",
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        contentKey = contentKey,
        transitionSpec = {
            val slide = tween<IntOffset>(PAGE_SLIDE_MILLIS, easing = FastOutSlowInEasing)
            if (forward(initialState, targetState)) {
                slideInHorizontally(slide) { it } togetherWith
                    slideOutHorizontally(slide) { -it }
            } else {
                slideInHorizontally(slide) { -it } togetherWith
                    slideOutHorizontally(slide) { it }
            }
        },
        label = label,
    ) { page ->
        content(page)
    }
}

/**
 * Смена месяца как страница: направление — по порядку месяцев; обновления данных того же
 * месяца переход не запускают ([contentKey] по месяцу).
 */
@Composable
fun <T> MonthAnimatedContent(
    targetState: T,
    monthOf: (T) -> MonthKey,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    PageAnimatedContent(
        targetState = targetState,
        contentKey = { monthOf(it) },
        forward = { initial, target -> monthSlideForward(monthOf(initial), monthOf(target)) },
        modifier = modifier,
        label = "month_page",
        content = content,
    )
}

/** Вперёд — следующий месяц, назад — предыдущий; тот же месяц направления не меняет. */
internal fun monthSlideForward(initial: MonthKey, target: MonthKey): Boolean =
    monthStripIndex(target) > monthStripIndex(initial)
