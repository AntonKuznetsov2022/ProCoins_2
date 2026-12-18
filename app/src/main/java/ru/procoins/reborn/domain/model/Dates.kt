package ru.procoins.reborn.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** ISO-даты и время — формат хранения и обмена, без локализации. */
object Dates {

    private val DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun today(): String = LocalDate.now().format(DATE)

    fun nowTime(): String = LocalDateTime.now().format(TIME)

    fun format(date: LocalDate): String = date.format(DATE)

    /** Строгий разбор серверной/пользовательской даты; `null` вместо исключения. */
    fun parse(value: String): LocalDate? = try {
        LocalDate.parse(value.trim(), DATE)
    } catch (_: DateTimeParseException) {
        null
    }

    /** Пользовательский ввод `yyyy-MM-dd` -> ISO-строка; `null`, если дата некорректна. */
    fun parseUserDate(input: String): String? = parse(input)?.format(DATE)

    /** Сдвиг даты в ISO-формате; `null`, если строка — не дата. */
    fun plusDays(date: String, days: Long): String? = parse(date)?.plusDays(days)?.format(DATE)

    /**
     * Дата для кнопки «Вчера / Сегодня»: если в форме сегодня — переключаем на вчера,
     * из любой другой даты — возвращаем сегодня.
     */
    fun previousOrToday(date: String, today: String = today()): String =
        if (parse(date) == parse(today)) plusDays(today, -1) ?: today else today

    /**
     * ISO-дата → полночь UTC в миллисекундах.
     *
     * Test seam: production-код переводит даты через `LocalDate` (`AppDatePickerDialog`),
     * функция нужна тестам фиксированного дня без сдвига локальной зоны (`DatesTest`).
     */
    fun toEpochMillis(date: String): Long? =
        parse(date)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()

    /** Test seam: обратный перевод epoch-дня (UTC) → ISO-дата нужен тестам `DatesTest`. */
    fun fromEpochMillis(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().format(DATE)

    fun daysInclusive(from: String, to: String): Int {
        val start = parse(from) ?: return 1
        val end = parse(to) ?: return 1
        return (ChronoUnit.DAYS.between(start, end) + 1).toInt().coerceAtLeast(1)
    }

    fun startOfMonth(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.firstDayOfMonth())

    /** `TemporalAdjusters.firstDayOfQuarter()` есть только с Java 9 — Android его не даёт. */
    fun startOfQuarter(date: LocalDate): LocalDate {
        val firstMonth = ((date.monthValue - 1) / 3) * 3 + 1
        return date.withMonth(firstMonth).withDayOfMonth(1)
    }

    fun startOfYear(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.firstDayOfYear())

    /** Начало недели по локали пользователя (`firstDayOfWeek` = 1..7, ISO = 1). */
    fun startOfWeek(date: LocalDate, firstDayOfWeek: Int): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.of(firstDayOfWeek)))
}
