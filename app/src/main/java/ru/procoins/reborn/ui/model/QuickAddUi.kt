package ru.procoins.reborn.ui.model

import androidx.compose.runtime.Immutable

/** Что добавляет плитка «+» в конце блока быстрого ввода. */
enum class QuickAddAddKind {
    Income,
    Account,
    Expense,
}

/**
 * Источник дохода на доске быстрого ввода: плитка со светлым кольцом и суммой поступлений.
 * Кольцо дохода не заливается (заливка — только у расходов), план поступлений не выдумываем.
 */
@Immutable
data class IncomeSourceUi(
    val id: String,
    val name: String,
    val color: String,
    val amount: Double,
    val icon: String = "",
    /** Иконка из tb_icon по id статьи; `null` — прежний выбор по названию/коду. */
    val iconUi: AccountIconUi? = null,
)

/**
 * Доска быстрого ввода: поступления, счета и статьи расходов в порядке потока.
 * Плитки — источник жеста (поступления и счета) и цель (счета и статьи); пары создаются
 * только перетаскиванием, выбранного счёта тапом в состоянии нет.
 */
@Immutable
data class QuickAddBoardUi(
    val accounts: List<AccountRowUi>,
    val incomes: List<IncomeSourceUi>,
    val cells: List<BudgetRowUi>,
)
