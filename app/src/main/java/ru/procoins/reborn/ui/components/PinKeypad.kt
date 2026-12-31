package ru.procoins.reborn.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
 *
 * `rejected` — код неверный: заполненные точки вспыхивают цветом ошибки, затем плавно
 * гаснут до пустого формата ввода. Сколько держать и гасить, задаёт [REJECT_ANIMATION_MILLIS]:
 * столько же ввод заблокирован в `AppLockViewModel`.
 */
@Composable
fun PinDots(
    filled: Int,
    total: Int,
    modifier: Modifier = Modifier,
    tag: String = "lock_pin_dots",
    rejected: Boolean = false,
) {
    val fillColor by animateColorAsState(
        targetValue = if (rejected) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(DOT_COLOR_MILLIS),
        label = "pin_dot_color",
    )
    val fillAlpha = remember { Animatable(1f) }
    LaunchedEffect(rejected) {
        if (rejected) {
            fillAlpha.snapTo(1f)
            delay(REJECT_HOLD_MILLIS.toLong())
            fillAlpha.animateTo(0f, tween(REJECT_FADE_MILLIS))
        } else {
            fillAlpha.snapTo(1f)
        }
    }
    Row(
        modifier = modifier.testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(total) { index ->
            Box(
                modifier = Modifier
                    .size(dimensionResource(R.dimen.lock_dot_size))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                if (index < filled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(fillColor)
                            .alpha(if (rejected) fillAlpha.value else 1f),
                    )
                }
            }
        }
    }
}

/**
 * Вход разрешён (код или отпечаток): точки появляются цветом ввода с всплеском,
 * перекрашиваются в success, сходятся в одну, точка сворачивается, и на её месте появляется
 * индикатор загрузки. Подписи нет — состояние читается по движению. Таймлайн совпадает
 * с [UNLOCK_ANIMATION_MILLIS].
 */
@Composable
fun UnlockProgress(total: Int, modifier: Modifier = Modifier) {
    val dotSize = dimensionResource(R.dimen.lock_dot_size)
    val gap = dimensionResource(R.dimen.space_md)
    val span = dotSize * total.toFloat() + gap * (total - 1).toFloat()
    val dotScale = remember { Animatable(FILL_START_SCALE) }
    val successTint = remember { Animatable(0f) }
    val merge = remember { Animatable(0f) }
    val collapse = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        dotScale.animateTo(
            targetValue = 1f,
            animationSpec = keyframes {
                durationMillis = FILL_MILLIS
                FILL_START_SCALE at 0
                FILL_OVERSHOOT_SCALE at FILL_OVERSHOOT_MILLIS
                1f at FILL_MILLIS
            },
        )
        successTint.animateTo(1f, tween(TINT_MILLIS))
        delay(HOLD_MILLIS.toLong())
        merge.animateTo(1f, tween(MERGE_MILLIS, easing = FastOutSlowInEasing))
        delay(SINGLE_HOLD_MILLIS.toLong())
        collapse.animateTo(1f, tween(COLLAPSE_MILLIS))
        delay(SPINNER_HOLD_MILLIS.toLong())
    }
    val dotColor = lerp(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.appColors.success,
        successTint.value,
    )
    val dotVisibility = 1f - collapse.value
    Box(
        modifier = modifier
            .width(span)
            .height(dimensionResource(R.dimen.progress_indicator_size)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(span)
                .height(dotSize),
            contentAlignment = Alignment.Center,
        ) {
            repeat(total) { index ->
                val shift = (dotSize + gap) *
                    (index - (total - 1) / 2f) * (1f - merge.value)
                Box(
                    modifier = Modifier
                        .offset(x = shift)
                        .size(dotSize)
                        .graphicsLayer {
                            scaleX = dotScale.value * dotVisibility
                            scaleY = dotScale.value * dotVisibility
                            alpha = dotVisibility
                        }
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
        }
        CircularProgressIndicator(
            modifier = Modifier
                .size(dimensionResource(R.dimen.progress_indicator_size))
                .graphicsLayer {
                    alpha = collapse.value
                    scaleX = SPINNER_START_SCALE + (1f - SPINNER_START_SCALE) * collapse.value
                    scaleY = SPINNER_START_SCALE + (1f - SPINNER_START_SCALE) * collapse.value
                },
            strokeWidth = dimensionResource(R.dimen.progress_stroke_width),
        )
    }
}

private const val FILL_MILLIS = 200
private const val FILL_OVERSHOOT_MILLIS = 120
private const val FILL_START_SCALE = 0.3f
private const val FILL_OVERSHOOT_SCALE = 1.15f
private const val TINT_MILLIS = 160
private const val HOLD_MILLIS = 120
private const val MERGE_MILLIS = 320
private const val SINGLE_HOLD_MILLIS = 80
private const val COLLAPSE_MILLIS = 180
private const val SPINNER_HOLD_MILLIS = 200
private const val SPINNER_START_SCALE = 0.4f
private const val DOT_COLOR_MILLIS = 120

private const val REJECT_HOLD_MILLIS = 400
private const val REJECT_FADE_MILLIS = 180

/**
 * Полная длительность входа: пока замок не даст экран раньше, анимация (всплеск → success →
 * слияние → спиннер) обрывалась бы на середине при быстрых локальных данных.
 */
const val UNLOCK_ANIMATION_MILLIS =
    FILL_MILLIS + TINT_MILLIS + HOLD_MILLIS + MERGE_MILLIS + SINGLE_HOLD_MILLIS +
        COLLAPSE_MILLIS + SPINNER_HOLD_MILLIS

/**
 * Длительность показа неверного кода: точки подсвечиваются error и плавно сбрасываются
 * в пустой формат ввода. Ввод заблокирован всё это время.
 */
const val REJECT_ANIMATION_MILLIS = REJECT_HOLD_MILLIS + REJECT_FADE_MILLIS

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
