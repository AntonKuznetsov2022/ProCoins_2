package ru.procoins.reborn.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.ReceiptQuotaDay
import ru.procoins.reborn.domain.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt

/** Локализованные подписи дат. ISO-формат остаётся в домене, текст — только здесь. */
@Composable
fun monthShort(month: MonthKey): String {
    val names = stringArrayResource(R.array.months_short)
    return names.getOrElse(month.month - 1) { month.value }
}

/** Название месяца в родительном падеже: «января» для «Бюджет января не настроен». */
@Composable
fun monthNameGenitive(month: MonthKey): String {
    val names = stringArrayResource(R.array.months_genitive)
    return names.getOrElse(month.month - 1) { month.value }
}

@Composable
fun dayTitle(date: String): String {
    val parsed = Dates.parse(date) ?: return date
    // Заголовок дня — «5 ноября»: полное название в родительном падеже, а не «5 ноя».
    val names = stringArrayResource(R.array.months_genitive)
    return stringResource(
        R.string.day_title,
        parsed.dayOfMonth,
        names.getOrElse(parsed.monthValue - 1) { date },
    )
}

@Composable
fun syncStatus(lastSync: Long?): String {
    if (lastSync == null || lastSync == 0L) return stringResource(R.string.sync_never)
    // `ofPattern` — компиляция шаблона; в композиции повторять её на каждый кадр нельзя.
    val pattern = stringResource(R.string.date_time_format_pattern)
    val formatter = remember(pattern) { DateTimeFormatter.ofPattern(pattern) }
    val text = remember(lastSync, formatter) {
        Instant.ofEpochMilli(lastSync).atZone(ZoneId.systemDefault()).format(formatter)
    }
    return text
}

/** Разбор суммы из поля ввода: пробелы (включая NBSP) и запятая как разделитель. */
fun parseAmountInput(input: String): Double? = input
    .filterNot(Char::isWhitespace)
    .replace(',', '.')
    .toBigDecimalOrNull()
    ?.toDouble()

/**
 * Сумма из домена в строку поля ввода: не больше двух цифр после запятой, без лишних нулей,
 * разрядов и валюты. То же отображение, что у [Money.format], поэтому перевод и остальные
 * виды операции выглядят одинаково.
 */
fun formatAmountInput(value: Double): String = value
    .toBigDecimal()
    .setScale(2, RoundingMode.HALF_UP)
    .stripTrailingZeros()
    .toPlainString()
    .replace('.', ',')

/**
 * Ввод суммы в поле: только цифры, не больше одной запятой и двух знаков после неё.
 * Точка с цифровой клавиатуры становится запятой; лишние символы отбрасываются сразу,
 * поэтому в поле не бывает «12,3,4» или «12,345».
 */
fun sanitizeAmountInput(raw: String): String = buildString {
    var separatorSeen = false
    var decimals = 0
    raw.forEach { char ->
        when {
            char.isDigit() -> {
                if (!separatorSeen) {
                    append(char)
                } else if (decimals < 2) {
                    append(char)
                    decimals++
                }
            }
            (char == ',' || char == '.') && !separatorSeen -> {
                append(',')
                separatorSeen = true
            }
        }
    }
}

/** Сумма со знаком вида операции: доход — `+`, расход — `−`, перевод — без знака. */
fun signedAmount(
    amount: Double,
    kind: TransactionKind,
    currency: String = Money.BASE_CURRENCY,
): String = when (kind) {
    TransactionKind.Income -> "+"
    TransactionKind.Expense -> Money.MINUS
    else -> ""
} + Money.format(amount, currency)

/** Итог со знаком значения: положительный получает `+`, остальные — как форматирует `Money`. */
fun signedTotal(value: Double): String =
    if (value > 0) "+" + Money.format(value) else Money.format(value)

/**
 * Сумма для узкой клетки календаря: целые рубли (копейки округляются), единый символ валюты.
 * До 9 000 — полное число с разрядами, дальше до 100 000 — одна десятая тысячи, до миллиона —
 * целые тысячи, от миллиона — компактно в миллионах: длинные суммы не упираются в рамку.
 */
fun calendarAmount(value: Double, thousands: String, millions: String): String {
    val rounded = value.toBigDecimal().setScale(0, RoundingMode.HALF_UP).toDouble()
    val absolute = abs(rounded)
    return when {
        absolute < 9_000.0 -> Money.format(rounded)
        absolute < 99_950.0 -> compactAmount(rounded, 1_000.0, thousands, decimals = 1)
        absolute < 999_500.0 -> compactAmount(rounded, 1_000.0, thousands, decimals = 0)
        absolute < 99_950_000.0 -> compactAmount(rounded, 1_000_000.0, millions, decimals = 1)
        else -> compactAmount(rounded, 1_000_000.0, millions, decimals = 0)
    }
}

/**
 * Компактная сумма с единицей и символом валюты. Между числом и единицей — волосяной
 * пробел, символ валюты приклеен к единице: так длинная сумма помещается в клетку календаря.
 */
private fun compactAmount(value: Double, unitValue: Double, unit: String, decimals: Int): String {
    val scaled = (abs(value) / unitValue).toBigDecimal().setScale(decimals, RoundingMode.HALF_UP)
    val number = if (decimals > 0) {
        scaled.toPlainString().replace('.', ',').removeSuffix(",0")
    } else {
        scaled.toBigInteger().toString()
    }
    val sign = if (value < 0 && scaled.signum() != 0) Money.MINUS else ""
    return "$sign$number\u200A$unit${Money.symbol(Money.BASE_CURRENCY)}"
}

/** Доля в процентах для показа: округляем, а не отбрасываем дробную часть. */
fun sharePercent(share: Float): Int = (share * 100f).roundToInt()

/** Дата операции для поля формы: ISO из домена переводим в привычный вид. */
fun formDate(date: String): String = Dates.parse(date)?.format(FORM_DATE) ?: date

/** Дата операции в форме «Пульс»: «15 декабря 2026» — как в согласованном макете. */
@Composable
fun formDateLong(date: String): String {
    val parsed = Dates.parse(date) ?: return date
    val names = stringArrayResource(R.array.months_genitive)
    return stringResource(
        R.string.form_date_long,
        parsed.dayOfMonth,
        names.getOrElse(parsed.monthValue - 1) { date },
        parsed.year,
    )
}

/** Дата и время чека в подписи: ISO из домена переводим в пользовательский формат. */
fun receiptStamp(receipt: ReceiptQr, pattern: String): String {
    val local = runCatching {
        LocalDateTime.of(LocalDate.parse(receipt.date), LocalTime.parse(receipt.time))
    }.getOrNull() ?: return receipt.date
    return local.format(DateTimeFormatter.ofPattern(pattern))
}

/** Момент квоты чеков — по Москве: в этом поясе провайдер считает суточный лимит. */
fun quotaMoment(moment: Instant): String = QUOTA_MOMENT
    .format(moment.atZone(ReceiptQuotaDay.ZONE))

private val QUOTA_MOMENT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
private val FORM_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
