package ru.procoins.reborn.domain.usecase

import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.LedgerMath
import ru.procoins.reborn.domain.model.PeriodComparison
import ru.procoins.reborn.domain.model.PeriodRange
import ru.procoins.reborn.domain.model.StatPeriod
import ru.procoins.reborn.domain.model.StatisticsSnapshot
import ru.procoins.reborn.domain.model.Transaction
import java.time.LocalDate

data class PeriodRangeWithPrevious(
    val current: PeriodRange,
    val previous: PeriodRange?,
)

/**
 * Границы периодов экрана статистики. Повторяют переключатель оригинала
 * (`Menu/Statistics/Loader/DataLoader`): день, неделя, месяц, квартал, год, всё время, свой.
 * «Сегодня» и первый день недели передаются снаружи — расчёт детерминирован.
 */
class BuildPeriodRangeUseCase {

    operator fun invoke(
        period: StatPeriod,
        today: LocalDate,
        firstDayOfWeek: Int = 1,
        customFrom: String? = null,
        customTo: String? = null,
    ): PeriodRangeWithPrevious {
        val todayIso = Dates.format(today)
        return when (period) {
            StatPeriod.Day -> PeriodRangeWithPrevious(
                current = PeriodRange(todayIso, todayIso),
                previous = PeriodRange(
                    Dates.format(today.minusDays(1)),
                    Dates.format(today.minusDays(1)),
                ),
            )

            StatPeriod.Week -> {
                val start = Dates.startOfWeek(today, firstDayOfWeek)
                val previousEnd = start.minusDays(1)
                PeriodRangeWithPrevious(
                    current = PeriodRange(Dates.format(start), todayIso),
                    previous = PeriodRange(
                        Dates.format(previousEnd.minusDays(6)),
                        Dates.format(previousEnd),
                    ),
                )
            }

            StatPeriod.Month -> {
                val start = Dates.startOfMonth(today)
                val previousEnd = start.minusDays(1)
                PeriodRangeWithPrevious(
                    current = PeriodRange(Dates.format(start), todayIso),
                    previous = PeriodRange(
                        Dates.format(Dates.startOfMonth(previousEnd)),
                        Dates.format(previousEnd),
                    ),
                )
            }

            StatPeriod.Quarter -> {
                val start = Dates.startOfQuarter(today)
                val previousEnd = start.minusDays(1)
                PeriodRangeWithPrevious(
                    current = PeriodRange(Dates.format(start), todayIso),
                    previous = PeriodRange(
                        Dates.format(Dates.startOfQuarter(previousEnd)),
                        Dates.format(previousEnd),
                    ),
                )
            }

            StatPeriod.Year -> {
                val start = Dates.startOfYear(today)
                val previousEnd = start.minusDays(1)
                PeriodRangeWithPrevious(
                    current = PeriodRange(Dates.format(start), todayIso),
                    previous = PeriodRange(
                        Dates.format(Dates.startOfYear(previousEnd)),
                        Dates.format(previousEnd),
                    ),
                )
            }

            StatPeriod.AllTime -> PeriodRangeWithPrevious(
                current = PeriodRange(ALL_TIME_START, todayIso),
                previous = null,
            )

            StatPeriod.Custom -> customRange(todayIso, customFrom, customTo)
        }
    }

    private fun customRange(
        today: String,
        customFrom: String?,
        customTo: String?,
    ): PeriodRangeWithPrevious {
        // Разбираем каждую дату один раз: `parse` и валидация — одна и та же операция.
        val todayDate = Dates.parse(today)
            ?: return PeriodRangeWithPrevious(PeriodRange(today, today), null)
        val toDate = customTo?.let(Dates::parse) ?: todayDate
        val fromDate = customFrom?.let(Dates::parse) ?: toDate
        val from = Dates.format(fromDate)
        val to = Dates.format(toDate)
        val days = Dates.daysInclusive(from, to)
        val previousEnd = fromDate.minusDays(1)
        return PeriodRangeWithPrevious(
            current = PeriodRange(from, to),
            previous = PeriodRange(
                Dates.format(previousEnd.minusDays(days.toLong() - 1)),
                Dates.format(previousEnd),
            ),
        )
    }

    private companion object {
        const val ALL_TIME_START = "2000-01-01"
    }
}

/**
 * Статистика за период + сравнение с предыдущим периодом + структура расходов.
 *
 * Test seam: домен готов и покрыт тестами (`StatisticsUseCasesTest`), экран периодов —
 * Phase 2 (BRD-04 §2.2). Сейчас из UI не вызывается, удалять нельзя.
 */
class BuildStatisticsUseCase(
    private val buildStructure: BuildCategoryStructureUseCase,
) {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
        period: StatPeriod,
        range: PeriodRangeWithPrevious,
    ): StatisticsSnapshot {
        val byId = categories.associateBy { it.id }
        val current = transactions.inRange(range.current)
        val previous = range.previous?.let { transactions.inRange(it) }

        val income = LedgerMath.income(current, byId, displayCurrency, rates)
        val expense = LedgerMath.expense(current, byId, displayCurrency, rates)

        val previousIncome = previous?.let { LedgerMath.income(it, byId, displayCurrency, rates) } ?: 0.0
        val previousExpense = previous?.let { LedgerMath.expense(it, byId, displayCurrency, rates) } ?: 0.0

        return StatisticsSnapshot(
            period = period,
            from = range.current.from,
            to = range.current.to,
            income = income,
            expense = expense,
            balance = income - expense,
            previous = range.previous?.let {
                PeriodComparison(
                    from = it.from,
                    to = it.to,
                    income = previousIncome,
                    expense = previousExpense,
                    incomeDelta = income - previousIncome,
                    expenseDelta = expense - previousExpense,
                )
            },
            categories = buildStructure(current, categories, displayCurrency, rates),
        )
    }

    private fun List<Transaction>.inRange(range: PeriodRange): List<Transaction> =
        filter { it.isActive && it.date in range.from..range.to }
}
