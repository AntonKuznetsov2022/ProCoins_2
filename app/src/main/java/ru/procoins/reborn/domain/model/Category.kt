package ru.procoins.reborn.domain.model

/**
 * Роль категории в серверной модели. Оригинал различает семь типов; здесь сведены к ролям,
 * от которых зависят расчёты. `Other` — всё, что сервер прислал вне известных типов:
 * запись не теряется, но в отчёты не попадает.
 */
enum class CategoryKind {
    Account,
    Expense,
    Income,
    Target,
    Debt,
    Other,
    ;

    companion object {
        fun of(rawType: String): CategoryKind = when (rawType) {
            "purse", "purse_done" -> Account
            "expense" -> Expense
            "profit" -> Income
            "target", "target_done" -> Target
            "debt" -> Debt
            else -> Other
        }
    }
}

/**
 * Категория/счёт/цель/долг — одна серверная таблица `tb_category`.
 * Поля с значениями по умолчанию присутствуют не всегда (старые записи), поэтому дефолты
 * повторяют DDL оригинала, а не «красивые» значения.
 */
data class Category(
    val id: String,
    val name: String,
    val rawType: String,
    val color: String,
    val currency: String,
    val icon: String = "",
    val subtype: String = "",
    val value: Double = 0.0,
    val valueLimit: Double = 0.0,
    val showInReport: Boolean = true,
    val position: Int = 0,
    val status: Int = 1,
) {
    val kind: CategoryKind get() = CategoryKind.of(rawType)

    val isAccount: Boolean get() = kind == CategoryKind.Account
    val isExpense: Boolean get() = kind == CategoryKind.Expense
    val isIncome: Boolean get() = kind == CategoryKind.Income
    val isTarget: Boolean get() = kind == CategoryKind.Target
    val isDebt: Boolean get() = kind == CategoryKind.Debt

    /** `target_done` физически хранит деньги, но исключается из отчётов. */
    val isClosedTarget: Boolean get() = rawType == "target_done"

    val isReportable: Boolean get() = showInReport && status == 1 && !isClosedTarget
}

data class Subcategory(
    val id: String,
    val name: String,
    val categoryId: String,
)

/**
 * Метка операции (`tb_tags`). Связь с операцией — M:N (`tb_tags_link`), поэтому метки
 * не поле операции, а отдельный справочник.
 */
data class Tag(
    val id: String,
    val name: String,
    val status: Int = 1,
)
