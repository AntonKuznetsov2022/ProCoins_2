package ru.procoins.reborn.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.appColors

/**
 * Точки ввода кода: общие для экрана блокировки и экрана создания кода.
 * Компонент не знает про домен — ему передают только «сколько заполнено».
 */
@Composable
fun PinDots(
    filled: Int,
    total: Int,
    modifier: Modifier = Modifier,
    tag: String = "lock_pin_dots",
) {
    Row(
        modifier = modifier.testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(total) { index ->
            Box(
                Modifier
                    .size(dimensionResource(R.dimen.lock_dot_size))
                    .clip(CircleShape)
                    .background(
                        if (index < filled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    )
            )
        }
    }
}

/**
 * Вход разрешён (код или отпечаток): четыре зелёные точки сходятся в одну, и на её месте
 * появляется индикатор загрузки. Подписи нет — состояние читается по движению.
 */
@Composable
fun UnlockProgress(total: Int, modifier: Modifier = Modifier) {
    val dotSize = dimensionResource(R.dimen.lock_dot_size)
    val gap = dimensionResource(R.dimen.space_md)
    val span = dotSize * total.toFloat() + gap * (total - 1).toFloat()
    val merge = animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(
            durationMillis = MERGE_MILLIS,
            delayMillis = HOLD_MILLIS,
            easing = FastOutSlowInEasing,
        ),
        label = "pin_merge",
    )
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((HOLD_MILLIS + MERGE_MILLIS).toLong())
        loading = true
    }
    // Затухание точек и проявление спиннера — две независимые альфы в одном центрированном боксе:
    // так размеры состояний не влияют на раскладку и индикатор не съезжает в угол.
    val loadingAlpha = animateFloatAsState(
        targetValue = if (loading) 1f else 0f,
        animationSpec = tween(FADE_MILLIS),
        label = "pin_loading",
    )
    Box(
        modifier = modifier
            .width(span)
            .height(dimensionResource(R.dimen.progress_indicator_size)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(span)
                .height(dotSize)
                .alpha(1f - loadingAlpha.value),
            contentAlignment = Alignment.Center,
        ) {
            repeat(total) { index ->
                val shift = (dotSize + gap) *
                    (index - (total - 1) / 2f) * (1f - merge.value)
                Box(
                    Modifier
                        .offset(x = shift)
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.appColors.success)
                )
            }
        }
        CircularProgressIndicator(
            modifier = Modifier
                .alpha(loadingAlpha.value)
                .size(dimensionResource(R.dimen.progress_indicator_size)),
            strokeWidth = dimensionResource(R.dimen.progress_stroke_width),
        )
    }
}

private const val HOLD_MILLIS = 200
private const val MERGE_MILLIS = 450
private const val FADE_MILLIS = 160

/**
 * Полная длительность входа: пока замок не даст экран раньше, анимация (точки → одна → спиннер)
 * обрывалась бы на середине при быстрых локальных данных.
 */
const val UNLOCK_ANIMATION_MILLIS = HOLD_MILLIS + MERGE_MILLIS + FADE_MILLIS

/**
 * Цифровая клавиатура 1–9, 0 и «стереть». `leftSlot` занимает место слева от нуля:
 * на экране блокировки там кнопка отпечатка, на создании кода — пусто.
 */
@Composable
fun PinKeypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leftSlot: (@Composable () -> Unit)? = null,
    tagPrefix: String = "lock",
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KEYPAD_ROWS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md))) {
                row.forEach { digit ->
                    KeyButton(
                        label = digit,
                        enabled = enabled,
                        onClick = { onDigit(digit) },
                        modifier = Modifier.testTag("${tagPrefix}_key_$digit"),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md))) {
            Box(
                modifier = Modifier.size(dimensionResource(R.dimen.lock_key_size)),
                contentAlignment = Alignment.Center,
            ) {
                leftSlot?.invoke()
            }
            KeyButton(
                label = ZERO,
                enabled = enabled,
                onClick = { onDigit(ZERO) },
                modifier = Modifier.testTag("${tagPrefix}_key_$ZERO"),
            )
            Box(
                modifier = Modifier.size(dimensionResource(R.dimen.lock_key_size)),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(
                    onClick = onBackspace,
                    enabled = enabled,
                    modifier = Modifier.testTag("${tagPrefix}_action_backspace"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = stringResource(R.string.lock_delete_digit),
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        modifier = modifier.size(dimensionResource(R.dimen.lock_key_size)),
    ) {
        Text(text = label, style = AppType.amountEmphasis)
    }
}

private const val ZERO = "0"

private val KEYPAD_ROWS = listOf(
    listOf("1", "2", "3"),
    listOf("4", "5", "6"),
    listOf("7", "8", "9"),
)
