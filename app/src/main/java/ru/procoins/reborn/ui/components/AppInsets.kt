package ru.procoins.reborn.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.procoins.reborn.R

/**
 * Запас под снекбаром, пока на вкладке висит плавающий тулбар: снекбар должен стоять над ним,
 * а `Scaffold` экрана о тулбаре не знает — он живёт в каркасе (`MainScaffold`).
 * Для дочерних экранов без тулбара значение — `0.dp`.
 */
val LocalSnackbarBottomPadding = compositionLocalOf { 0.dp }

/**
 * Для формы входа: центр блока должен совпадать с центром экрана, а не области под шапкой.
 * Добавляется к нижнему отступу после PaddingValues scaffold; на экране без шапки — ноль.
 */
fun fullScreenCenterOffset(inner: PaddingValues): Dp =
    (inner.calculateTopPadding() - inner.calculateBottomPadding()).coerceAtLeast(0.dp)

/**
 * Единые контентные инсеты экрана: системные бары из `Scaffold` + продуктовые поля.
 * Список скроллится под барами, а содержимое остаётся читаемым — без хардкода высот баров.
 *
 * [ignoreBottomWhenIme] — для формы с `Modifier.imePadding()`: при открытой клавиатуре нижний
 * системный и продуктовый запас обнуляется, иначе он суммируется с IME и между полем и
 * клавиатурой остаётся пустая полоса.
 */
@Composable
fun appContentPadding(
    inner: PaddingValues,
    top: Dp = dimensionResource(R.dimen.screen_padding_top),
    bottom: Dp = dimensionResource(R.dimen.screen_padding_bottom),
    horizontal: Dp = dimensionResource(R.dimen.screen_padding_horizontal),
    ignoreBottomWhenIme: Boolean = false,
): PaddingValues {
    val imeOpen = ignoreBottomWhenIme &&
        WindowInsets.ime.getBottom(LocalDensity.current) > 0
    return PaddingValues(
        start = horizontal,
        end = horizontal,
        top = inner.calculateTopPadding() + top,
        bottom = if (imeOpen) 0.dp else inner.calculateBottomPadding() + bottom,
    )
}

/**
 * Запас под плавающий тулбар и FAB вкладки: они лежат поверх контента, поэтому последний
 * элемент списка должен доскроллиться выше них, а не прятаться под ними.
 */
@Composable
fun tabContentPadding(inner: PaddingValues): PaddingValues = appContentPadding(
    inner = inner,
    top = dimensionResource(R.dimen.screen_padding_top),
    bottom = dimensionResource(R.dimen.screen_padding_bottom_fab),
)

/** Верхний отступ фиксированной шапки вкладки: системный верх + продуктовый отступ. */
@Composable
fun tabHeaderTopPadding(inner: PaddingValues): Dp =
    inner.calculateTopPadding() + dimensionResource(R.dimen.screen_padding_top)

/**
 * Отступы страницы месяца под фиксированной шапкой вкладки: поля экрана, [top]-зазор и
 * нижний запас под плавающий тулбар. Верх системных баров уже занят шапкой.
 */
@Composable
fun tabPagePadding(
    inner: PaddingValues,
    top: Dp,
    horizontal: Dp = dimensionResource(R.dimen.screen_padding_horizontal),
): PaddingValues = PaddingValues(
    start = horizontal,
    end = horizontal,
    top = top,
    bottom = inner.calculateBottomPadding() + dimensionResource(R.dimen.screen_padding_bottom_fab),
)
