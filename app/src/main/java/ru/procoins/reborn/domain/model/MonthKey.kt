package ru.procoins.reborn.domain.model

import java.time.LocalDate
import java.time.YearMonth

/** Ключ месяца в формате `yyyy-MM`. Единственный тип, которым UI и домен адресуют месяц. */
@JvmInline
value class MonthKey(val value: String) {

    init {
        require(value.matches(MONTH_PATTERN)) { "Ожидался месяц yyyy-MM, получено: $value" }
    }

    val year: Int get() = value.substringBefore('-').toInt()
    val month: Int get() = value.substringAfter('-').toInt()

    fun previous(): MonthKey = shift(-1)
    fun next(): MonthKey = shift(1)

    private fun shift(months: Long): MonthKey =
        of(YearMonth.of(year, month).plusMonths(months))

    companion object {
        private val MONTH_PATTERN = Regex("""\d{4}-(0[1-9]|1[0-2])""")
        private val MONTH_FORMAT = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM")

        fun current(): MonthKey = of(LocalDate.now())

        fun of(yearMonth: YearMonth): MonthKey = MonthKey(yearMonth.format(MONTH_FORMAT))

        fun of(date: LocalDate): MonthKey = of(YearMonth.from(date))

        /** `null`, если строка не является датой `yyyy-MM-dd` — сервер иногда присылает пустые. */
        fun of(date: String): MonthKey? {
            if (date.length < 7) return null
            val month = date.take(7)
            return if (MONTH_PATTERN.matches(month)) MonthKey(month) else null
        }
    }
}
