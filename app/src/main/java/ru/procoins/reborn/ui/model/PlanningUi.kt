package ru.procoins.reborn.ui.model

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

/** Строка счёта на быстром вводе: только данные для отрисовки. */
@Immutable
data class AccountRowUi(
    val id: String,
    val name: String,
    val icon: AccountIconUi? = null,
    val balance: Double,
    val currency: String,
)

/** Строка бюджета: план/факт/остаток в валюте отображения. */
@Immutable
data class BudgetRowUi(
    val categoryId: String,
    val name: String,
    val color: String,
    val plan: Double,
    val fact: Double,
    val remaining: Double,
    val progress: Float,
    val overspent: Boolean,
    val icon: String = "",
    /** Иконка из tb_icon по id статьи; `null` — прежний выбор по названию/коду. */
    val iconUi: AccountIconUi? = null,
) {
    /** Лимит задан: без него на быстром вводе нет заливки кольца и процента. */
    val hasLimit: Boolean get() = plan > 0.0

    /** Процент исполнения для подписи кольца: округлённый и без отрицательных значений. */
    val percent: Int get() = (progress * 100f).roundToInt().coerceAtLeast(0)

    /** Перерасход сверх лимита: на плитке вместо факта показывается «+перерасход». */
    val overspendAmount: Double get() = if (overspent) (fact - plan).coerceAtLeast(0.0) else 0.0
}

/** Строка цели накопления. */
@Immutable
data class TargetRowUi(
    val targetId: String,
    val name: String,
    val color: String,
    val goal: Double,
    val accumulated: Double,
    val remaining: Double,
    val progress: Float,
    val done: Boolean,
)

/** Строка долга. `owedToMe = true` — «мне должны». */
@Immutable
data class DebtRowUi(
    val debtId: String,
    val name: String,
    val principal: Double,
    val repaid: Double,
    val remaining: Double,
    val owedToMe: Boolean,
)
