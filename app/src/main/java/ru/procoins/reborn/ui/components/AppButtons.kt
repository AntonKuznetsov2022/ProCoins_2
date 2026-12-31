package ru.procoins.reborn.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/**
 * Кнопки приложения: одна высота (`button_height`) и Expressive-форма пилюли (`CircleShape`,
 * `CornerFull` — как у M3 Expressive `Button`). Форма задаётся здесь и только здесь — экран
 * не передаёт `shape`.
 *
 * Подпись — роль `cta` (12/16 Bold) с капсом на рендере: плотная строка держит кнопку.
 */

/** Основное действие: заливка `primaryContainer` с `onPrimaryContainer`, полная ширина в форме. */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    loading: Boolean = false,
    uppercase: Boolean = true,
    textStyle: TextStyle = AppType.cta,
    colors: ButtonColors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
) {
    // M3 оборачивает кнопку в `minimumInteractiveComponentSize` (48dp): видимая высота
    // отличается от layout, и зазор до соседнего поля читается больше нужного. Снимаем halo
    // и задаём высоту явно из `button_height`: ритм формы считается от настоящей кнопки.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Button(
            onClick = onClick,
            modifier = modifier.height(dimensionResource(R.dimen.button_height)),
            enabled = enabled,
            shape = CircleShape,
            colors = colors,
            contentPadding = buttonContentPadding(),
        ) {
            CtaContent(
                text = text,
                icon = icon,
                loading = loading,
                uppercase = uppercase,
                textStyle = textStyle,
            )
        }
    }
}

/**
 * Плавающая кнопка добавления: Expressive-форма приложения — 80 dp, r20, иконка 28;
 * в узкой плавающей панели вкладок — компактный вариант 56/24. Иконка всегда «+».
 */
@Composable
fun AppFab(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.size(
            dimensionResource(
                if (compact) {
                    R.dimen.floating_fab_size_compact
                } else {
                    R.dimen.floating_fab_size
                }
            )
        ),
        shape = RoundedCornerShape(dimensionResource(R.dimen.floating_corner)),
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = contentDescription,
            modifier = Modifier.size(
                dimensionResource(
                    if (compact) {
                        R.dimen.floating_fab_icon_size_compact
                    } else {
                        R.dimen.floating_fab_icon_size
                    }
                )
            ),
        )
    }
}

/** Второстепенное действие: контурная кнопка той же геометрии, что и [AppButton]. */
@Composable
fun AppOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(dimensionResource(R.dimen.button_height)),
            enabled = enabled,
            shape = CircleShape,
            colors = colors,
            border = border,
            contentPadding = buttonContentPadding(),
        ) {
            CtaContent(text = text, icon = icon, loading = loading)
        }
    }
}

/** Паддинги кнопки: 16 по горизонтали, чтобы подпись не липла к скруглению кнопки. */
@Composable
private fun buttonContentPadding(): PaddingValues =
    PaddingValues(horizontal = dimensionResource(R.dimen.space_lg))

/**
 * Текстовое действие внутри формы («Добавить позицию», «Повторить», «Убрать чек»).
 * Та же высота и та же CTA-подпись, что у кнопок, но без заливки и рамки: действие
 * не спорит с главной кнопкой и не разъезжается с полями по ритму.
 */
@Composable
fun AppTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    uppercase: Boolean = true,
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        TextButton(
            onClick = onClick,
            modifier = modifier.height(dimensionResource(R.dimen.button_height)),
            enabled = enabled,
            colors = colors,
            contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.space_sm)),
        ) {
            CtaContent(text = text, icon = icon, uppercase = uppercase)
        }
    }
}

/**
 * Содержимое кнопки: иконка → зазор → подпись. Пока действие в полёте, подпись заменяется
 * спиннером того же цвета, что и текст, — кнопка не меняет ширину в `fillMaxWidth`.
 */
@Composable
private fun RowScope.CtaContent(
    text: String,
    icon: ImageVector? = null,
    loading: Boolean = false,
    uppercase: Boolean = true,
    textStyle: TextStyle = AppType.cta,
) {
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(dimensionResource(R.dimen.progress_indicator_size)),
            strokeWidth = dimensionResource(R.dimen.progress_stroke_width),
            color = LocalContentColor.current,
        )
        return
    }
    if (icon != null) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(dimensionResource(R.dimen.icon_size_small)),
        )
        Spacer(Modifier.size(dimensionResource(R.dimen.space_sm)))
    }
    Text(
        text = if (uppercase) text.uppercase() else text,
        style = textStyle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
