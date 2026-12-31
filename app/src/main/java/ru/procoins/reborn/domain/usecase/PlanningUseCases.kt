package ru.procoins.reborn.domain.usecase

import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.BudgetAlert
import ru.procoins.reborn.domain.model.BudgetLimit
import ru.procoins.reborn.domain.model.BudgetLine
import ru.procoins.reborn.domain.model.BudgetMonthOverview
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.DebtSummary
import ru.procoins.reborn.domain.model.LedgerMath
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.TargetProgress
import ru.procoins.reborn.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Лимиты по статьям расходов на бюджетный период.
 *
 * План берётся из `tb_budget` (последняя запись не позже сегодняшнего дня), иначе из
 * `category.value` — как в `Budget/Loader/DataLoader` оригинала. Факт считается только по
 * операциям, которые попадают в отчёты.
 */
class BuildBudgetsUseCase {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        budgets: List<Budget>,
        periodStart: String,
        today: String,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): List<BudgetLine> {
        val byId = categories.associateBy { it.id }
        val periodTransactions = transactions.filter { it.isActive && it.date in periodStart..today }
        val budgetsByCategory = budgets
            .filter { it.status == 1 && it.date <= today }
            .groupBy { it.categoryId }

        return categories
            .asSequence()
            .filter { it.isExpense }
            .sortedWith(compareBy({ it.position }, { it.name }))
            .mapNotNull { category ->
                val planValue = budgetsByCategory[category.id]
                    ?.maxByOrNull { it.date }
                    ?.value
                    ?: category.value
                val plan = Money.convertBetween(planValue, category.currency, displayCurrency, rates)
                val fact = LedgerMath.budgetFact(
                    categoryId = category.id,
                    transactions = periodTransactions,
                    categories = byId,
                    displayCurrency = displayCurrency,
                    rates = rates,
                )
                if (plan == 0.0 && fact == 0.0) return@mapNotNull null
                BudgetLine(
                    categoryId = category.id,
                    name = category.name,
                    color = category.color,
                    plan = plan,
                    fact = fact,
                    remaining = plan - fact,
                    progress = progress(plan, fact),
                )
            }
            .toList()
    }

    private fun progress(plan: Double, fact: Double): Float = when {
        plan > 0.0 -> (fact / plan).toFloat().coerceAtLeast(0f)
        // Без лимита прогресса нет: проценты на кольце не рисуются.
        else -> 0f
    }
}

/**
 * Месячный обзор бюджета: итоги месяца, лимиты с выполнением свыше 75% и тревоги.
 *
 * Считает поверх [BuildBudgetsUseCase], чтобы не повторять формулы плана и факта. В месячный
 * бюджет входят только статьи с лимитом: статья без лимита не участвует в «Осталось» и не
 * превращает пустой месяц в ноль. Для прошедшего месяца операции берутся до конца месяца,
 * для текущего — до [today], для будущего — до [today] (операций ещё нет). Дни до конца для
 * текущего месяца считаются включительно с сегодняшним днём.
 */
class BuildBudgetMonthUseCase(
    private val buildBudgets: BuildBudgetsUseCase = BuildBudgetsUseCase(),
) {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        budgets: List<Budget>,
        month: MonthKey,
        today: LocalDate,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): BudgetMonthOverview {
        val monthKey = YearMonth.of(month.year, month.month)
        val currentMonth = YearMonth.from(today)
        val periodEnd = if (monthKey.isBefore(currentMonth)) {
            monthKey.atEndOfMonth()
        } else {
            today
        }
        val limits = buildBudgets(
            transactions = transactions,
            categories = categories,
            budgets = budgets,
            periodStart = Dates.format(monthKey.atDay(1)),
            today = Dates.format(periodEnd),
            displayCurrency = displayCurrency,
            rates = rates,
        ).filter { it.hasLimit }

        val icons = categories.associateBy { it.id }
        val monthLimits = limits.map { line ->
            BudgetLimit(
                categoryId = line.categoryId,
                name = line.name,
                color = line.color,
                icon = icons[line.categoryId]?.icon.orEmpty(),
                plan = line.plan,
                fact = line.fact,
                remaining = line.remaining,
                progress = line.progress,
                percent = percent(line.plan, line.fact),
                overspent = line.overspent,
            )
        }
        val limit = monthLimits.sumOf { it.plan }
        val spent = monthLimits.sumOf { it.fact }
        val left = limit - spent
        val daysLeft = when {
            monthKey.isBefore(currentMonth) -> 0
            monthKey.isAfter(currentMonth) -> monthKey.lengthOfMonth()
            else -> monthKey.lengthOfMonth() - today.dayOfMonth + 1
        }
        val daily = if (daysLeft > 0) {
            (max(left, 0.0) / daysLeft).roundToInt().toDouble()
        } else {
            0.0
        }
        val alerts = monthLimits
            .mapNotNull(::alertOf)
            .sortedWith(
                compareByDescending<BudgetAlert> { it.overspent }
                    .thenByDescending { it.overrun }
                    .thenByDescending { it.percent }
            )

        return BudgetMonthOverview(
            month = month,
            limit = limit,
            spent = spent,
            left = left,
            spentPercent = percent(limit, spent),
            daysLeft = daysLeft,
            daily = daily,
            // Сверху самый просроченный лимит: перерасход, затем процент выполнения
            // по убыванию; при равенстве — больший факт и имя.
            topLimits = monthLimits
                .filter { it.percent > LIMIT_SHOW_PERCENT }
                .sortedWith(
                    compareByDescending<BudgetLimit> { it.overspent }
                        .thenByDescending { it.percent }
                        .thenByDescending { it.fact }
                        .thenBy { it.name }
                ),
            limitCount = monthLimits.size,
            alerts = alerts,
        )
    }

    private fun alertOf(limit: BudgetLimit): BudgetAlert? = when {
        limit.overspent -> BudgetAlert(
            categoryId = limit.categoryId,
            name = limit.name,
            percent = limit.percent,
            overspent = true,
            overrun = -limit.remaining,
        )
        limit.plan > 0.0 && limit.fact >= limit.plan * NEAR_LIMIT_RATIO -> BudgetAlert(
            categoryId = limit.categoryId,
            name = limit.name,
            percent = limit.percent,
            overspent = false,
            overrun = 0.0,
        )
        else -> null
    }

    private fun percent(limit: Double, spent: Double): Int =
        if (limit > 0.0) (spent / limit * 100.0).roundToInt() else 0

    private companion object {
        /** В список на экране попадают категории, где бюджет выполнен строго свыше 75%. */
        const val LIMIT_SHOW_PERCENT = 75
        const val NEAR_LIMIT_RATIO = 0.8
    }
}

/** Цели накопления: `target` и `target_done`. `goal` — `category.value`. */
class BuildTargetsUseCase {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): List<TargetProgress> = categories
        .asSequence()
        .filter { it.isTarget }
        .sortedWith(compareBy({ it.position }, { it.name }))
        .map { target ->
            val accumulated = Money.convertBetween(
                amount = LedgerMath.targetAccumulated(target.id, transactions),
                from = target.currency,
                to = displayCurrency,
                rates = rates,
            )
            val goal = Money.convertBetween(target.value, target.currency, displayCurrency, rates)
            TargetProgress(
                targetId = target.id,
                name = target.name,
                color = target.color,
                goal = goal,
                accumulated = accumulated,
                remaining = max(0.0, goal - accumulated),
                progress = if (goal > 0.0) (accumulated / goal).toFloat().coerceAtLeast(0f) else 0f,
                done = target.isClosedTarget,
            )
        }
        .toList()
}

/** Долговые категории: «я должен» / «мне должны», с учётом погашений. */
class BuildDebtsUseCase {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): List<DebtSummary> {
        val byId = categories.associateBy { it.id }
        return categories
            .asSequence()
            .filter { it.isDebt }
            .sortedBy { it.name }
            .map { debt ->
                LedgerMath.debtSummary(debt, transactions, byId, displayCurrency, rates)
            }
            .toList()
    }
}
