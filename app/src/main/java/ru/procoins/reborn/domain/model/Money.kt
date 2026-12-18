package ru.procoins.reborn.domain.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/** Пересчёт сумм и их текстовое представление. Никаких Android-зависимостей. */
object Money {

    /** База курсов ProCoins: все `tb_exchangerate.value` заданы в рублях. */
    const val BASE_CURRENCY = "RUB"

    /** Типографский минус: суммы со знаком печатаются одинаково во всех местах. */
    const val MINUS = "\u2212"

    /** Курс валюты к рублю. Неизвестная валюта считается равной базе, а не нулю. */
    fun rate(currency: String, rates: Map<String, Double>): Double {
        if (currency.equals(BASE_CURRENCY, ignoreCase = true)) return 1.0
        return rates[currency.uppercase(Locale.ROOT)]?.takeIf { it > 0.0 && it.isFinite() } ?: 1.0
    }

    /**
     * Курсы для расчётов: кэш сессии, дополненный базой. Единственное место сборки карты —
     * раньше формулу собирали в трёх копиях, и в двух из них «RUB» был литералом вместо
     * [BASE_CURRENCY].
     */
    fun completeRates(cached: Map<String, Double>?): Map<String, Double> =
        (cached ?: emptyMap()) + (BASE_CURRENCY to 1.0)

    /**
     * Test seam: рублёвый эквивалент операции. Домен сейчас считает суммы через
     * [LedgerMath.displayAmount], а helper закрепляет контракт `VALUE`/`VALUE_CURRENCY`
     * из оригинала и проверяется в `MoneyTest`.
     */
    fun rubAmount(transaction: Transaction, rates: Map<String, Double>): Double {
        if (transaction.currency.equals(BASE_CURRENCY, ignoreCase = true)) return transaction.amount
        if (transaction.amountRub > 0.0) return transaction.amountRub
        return transaction.amount * rate(transaction.currency, rates)
    }

    /** Перевод суммы между валютами через рублёвую базу. */
    fun convertBetween(
        amount: Double,
        from: String,
        to: String,
        rates: Map<String, Double>,
    ): Double {
        if (from.equals(to, ignoreCase = true)) return amount
        return amount * rate(from, rates) / rate(to, rates)
    }

    fun format(value: Double, currency: String = BASE_CURRENCY): String {
        val absolute = abs(value)
        var whole = absolute.toLong()
        var cents = round((absolute - whole) * 100).toInt()
        if (cents >= 100) {
            whole += 1
            cents -= 100
        }
        // Остаток меньше половины копейки — это ноль: минус у него не печатаем, иначе
        // накопленная погрешность double даёт «-0 ₽» при нулевом остатке счёта.
        val sign = if (value < 0 && (whole != 0L || cents != 0)) MINUS else ""
        val grouped = group(whole)
        return buildString {
            append(sign)
            append(grouped)
            if (cents != 0) append(",").append(cents.toString().padStart(2, '0'))
            append(' ')
            append(symbol(currency))
        }
    }

    private fun group(whole: Long): String = whole.toString()
        .reversed()
        .chunked(3)
        .joinToString("\u00A0")
        .reversed()

    fun symbol(currency: String): String = when (currency.uppercase(Locale.ROOT)) {
        "RUB" -> "₽"
        "USD" -> "$"
        "EUR" -> "€"
        "KZT" -> "₸"
        "BYN" -> "Br"
        "UAH" -> "₴"
        else -> currency
    }
}
