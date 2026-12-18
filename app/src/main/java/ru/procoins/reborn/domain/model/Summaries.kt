package ru.procoins.reborn.domain.model

/** Сводка по одному месяцу. */
data class MonthSummary(
    val income: Double,
    val expense: Double,
    val totalBalance: Double,
) {
    val balance: Double get() = income - expense
}

/** Доля категории в расходах за период. */
data class CategorySlice(
    val categoryId: String,
    val name: String?,
    val color: String,
    val amount: Double,
    val share: Float,
)

/** Столбик диаграммы «доходы/расходы по месяцам». */
data class MonthPoint(
    val month: MonthKey,
    val income: Double,
    val expense: Double,
)

/** Всё, что нужно экрану аналитики, в одном снимке. */
data class AnalyticsSnapshot(
    val months: List<MonthPoint>,
    val structure: List<CategorySlice>,
    val totalIncome: Double,
    val totalExpense: Double,
    val averageExpensePerDay: Double,
    val operationCount: Int,
)
