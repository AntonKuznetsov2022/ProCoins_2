package ru.procoins.reborn.ui.format

import java.math.BigDecimal
import java.math.RoundingMode
import ru.procoins.reborn.domain.model.Money

/**
 * Числа рынка: до [maxDecimals] знаков, запятая, разряды неразрывным пробелом.
 * Для котировки до трёх знаков, для курса — до четырёх (или шести для значений меньше 1).
 */
fun formatMarketNumber(value: Double, maxDecimals: Int): String {
    if (!value.isFinite()) return "—"
    val rounded = BigDecimal.valueOf(value)
        .setScale(maxDecimals, RoundingMode.HALF_UP)
        .stripTrailingZeros()
    val negative = rounded.signum() < 0
    val plain = rounded.abs().toPlainString()
    val parts = plain.split('.')
    val whole = parts[0].reversed().chunked(3).joinToString("\u00A0").reversed()
    val fraction = parts.getOrNull(1).orEmpty()
    return buildString {
        if (negative) append(Money.MINUS)
        append(whole)
        if (fraction.isNotEmpty()) append(',').append(fraction)
    }
}

fun formatMarketQuote(value: Double): String = formatMarketNumber(value, 3)

fun formatMarketRate(value: Double): String =
    formatMarketNumber(value, if (absValue(value) >= 1.0) 4 else 6)

fun formatMarketSigned(value: Double, maxDecimals: Int): String = when {
    !value.isFinite() -> "—"
    value > 0.0 -> "+" + formatMarketNumber(value, maxDecimals)
    value < 0.0 -> formatMarketNumber(value, maxDecimals)
    else -> "0"
}

/** Изменение и процент в одной строке, как в списке бумаг и карточке. */
fun formatMarketChange(change: Double, changePct: Double): String =
    formatMarketSigned(change, 3) + " (" + formatMarketSigned(changePct, 2) + "%)"

private fun absValue(value: Double): Double = if (value < 0.0) -value else value
