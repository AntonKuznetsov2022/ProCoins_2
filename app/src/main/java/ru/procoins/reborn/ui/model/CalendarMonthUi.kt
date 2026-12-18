package ru.procoins.reborn.ui.model

import androidx.compose.runtime.Immutable
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.MonthKey
import java.time.LocalDate
import java.time.YearMonth

/** Календарь месяца: недели пн–вс, в ячейке дата и итоги дня в валюте отображения; `null` — клетка вне месяца. */
@Immutable
data class CalendarMonthUi(val weeks: List<CalendarWeekUi>)

/** Неделя календаря: ровно семь клеток. */
@Immutable
data class CalendarWeekUi(val days: List<CalendarDayUi?>) {
    init {
        require(days.size == 7) { "В неделе календаря должно быть 7 дней" }
    }
}

/** День календаря: дата, суммы дня и отметка «сегодня». */
@Immutable
data class CalendarDayUi(val date: String, val dayOfMonth: Int, val income: Double, val expense: Double, val isToday: Boolean) {
    /** Есть ли в клетке суммы: пустой день показывается одним приглушённым нулём. */
    val hasAmounts: Boolean
        get() = income > 0.0 || expense > 0.0

    /** Что больше в этот день; по этому выбирается цвет рамки клетки. */
    val balance: CalendarDayBalance
        get() = when {
            income > expense -> CalendarDayBalance.Income
            expense > income -> CalendarDayBalance.Expense
            else -> CalendarDayBalance.Even
        }
}

enum class CalendarDayBalance { Income, Expense, Even }

/** Собирает сетку [month] из дневных групп списка; дни без операций остаются с нулями. */
fun calendarMonth(month: MonthKey, groups: List<DayGroupUi>, today: LocalDate = LocalDate.now()): CalendarMonthUi {
    val yearMonth = YearMonth.of(month.year, month.month)
    val byDate = groups.associateBy(DayGroupUi::date)
    val cells = buildList<CalendarDayUi?> {
        repeat(yearMonth.atDay(1).dayOfWeek.value - 1) { add(null) }
        for (day in 1..yearMonth.lengthOfMonth()) {
            val date = LocalDate.of(month.year, month.month, day)
            val iso = Dates.format(date)
            val group = byDate[iso]
            add(
                CalendarDayUi(
                    date = iso, dayOfMonth = day,
                    income = group?.income ?: 0.0, expense = group?.expense ?: 0.0,
                    isToday = date == today,
                )
            )
        }
        while (size % 7 != 0) add(null)
    }
    return CalendarMonthUi(cells.chunked(7).map(::CalendarWeekUi))
}

/** Дневная группа выбранного дня; `null` — день не выбран или в нём нет операций. */
fun calendarDayGroup(groups: List<DayGroupUi>, selectedDate: String?): DayGroupUi? =
    selectedDate?.let { date -> groups.firstOrNull { it.date == date } }
