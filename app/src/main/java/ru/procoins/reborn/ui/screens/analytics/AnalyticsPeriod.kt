package ru.procoins.reborn.ui.screens.analytics

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.MonthKey
import java.time.LocalDate
import java.time.YearMonth

/**
 * Периоды аналитики — фиксированные отрезки календарного года, а не «последние N месяцев»:
 * 3 месяца начинаются 1 января и заканчиваются 31 марта, то есть это ровно первый квартал,
 * а не плавающее окно, которое сдвигается вместе с текущей датой.
 */
enum class AnalyticsPeriod(val months: Int, @param:StringRes val labelRes: Int) {
    Quarter(3, R.string.analytics_period_3),
    Half(6, R.string.analytics_period_6),
    NineMonths(9, R.string.analytics_period_9),
    Year(12, R.string.analytics_period_12),
}

/** Границы выбранного периода; для произвольного диапазона задаются датами. */
@Immutable
data class AnalyticsRange(val from: LocalDate, val to: LocalDate) {

    /** Месяцы, которые попадают в диапазон: по ним строятся столбцы графика. */
    val months: List<YearMonth>
        get() {
            val last = YearMonth.from(to)
            return generateSequence(YearMonth.from(from)) { it.plusMonths(1) }
                .takeWhile { !it.isAfter(last) }
                .toList()
        }
}

/** Календарный отрезок периода внутри [year]: 1 января + N месяцев минус день. */
fun AnalyticsPeriod.rangeIn(year: Int): AnalyticsRange {
    val from = LocalDate.of(year, 1, 1)
    return AnalyticsRange(from = from, to = from.plusMonths(months.toLong()).minusDays(1))
}

/** Границы одного месяца — так выбирается месяц тапом по столбцу графика. */
fun monthRange(month: MonthKey): AnalyticsRange {
    val yearMonth = YearMonth.of(month.year, month.month)
    return AnalyticsRange(from = yearMonth.atDay(1), to = yearMonth.atEndOfMonth())
}
