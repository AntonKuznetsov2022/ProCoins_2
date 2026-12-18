package ru.procoins.reborn.ui.model

import androidx.compose.runtime.Immutable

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
)

/**
 * Доска быстрого ввода: поступления, счета и статьи расходов в порядке потока.
 * Плитки — источник жеста (поступления и счета) и цель (счета и статьи); выбранный тапом
 * счёт живёт в доске, чтобы подсказка и подсветка были частью MVI-состояния.
 */
@Immutable
data class QuickAddBoardUi(
    val accounts: List<AccountRowUi>,
    val incomes: List<IncomeSourceUi>,
    val cells: List<BudgetRowUi>,
    val selectedAccountId: String? = null,
) {
    /** Доска пуста: ни счетов, ни источников дохода, ни статей расходов. */
    val isEmpty: Boolean get() = accounts.isEmpty() && incomes.isEmpty() && cells.isEmpty()

    /** Выбранный счёт для следующего тапа по статье расхода. */
    val selectedAccount: AccountRowUi?
        get() = accounts.firstOrNull { it.id == selectedAccountId }
}
