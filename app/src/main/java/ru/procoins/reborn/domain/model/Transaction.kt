package ru.procoins.reborn.domain.model

/**
 * Направление операции. Серверные типы составные (`debt_purse`, `purse`, `profit`),
 * поэтому порядок проверок важен: `debt_purse` — расход, а не долг.
 */
enum class TransactionKind {
    Income,
    Expense,
    Transfer,
    Debt,
    Other,
    ;

    companion object {
        fun of(rawType: String): TransactionKind = when {
            rawType.contains("transfer") -> Transfer
            rawType.contains("profit") -> Income
            rawType.contains("purse") -> Expense
            rawType.contains("debt") -> Debt
            else -> Other
        }
    }
}

/**
 * Доменная операция. Поля `uid`, `period`, `iteration`, `imageUri`, `data2`, `child`,
 * `idSplit` — сквозные поля протокола procoins.ru: домен их не интерпретирует, но обязан
 * сохранить при правке, иначе сервер потеряет данные.
 *
 * `categoryId` — серверное `CATEGORY` («куда»), `accountId` — `FROMCATEGORY` («откуда»).
 * Для расхода это статья и счёт, для дохода — счёт и статья, для перевода — приёмник и источник.
 */
data class Transaction(
    val id: String,
    val rawType: String,
    val categoryId: String,
    val accountId: String,
    val subcategoryId: String,
    val amount: Double,
    val amountRub: Double,
    val currency: String,
    val description: String,
    val date: String,
    val time: String,
    val status: Int,
    val uid: String = "",
    val period: Int = 0,
    val iteration: String = "",
    val imageUri: String = "",
    val data2: String = "",
    val child: String = "0",
    val idSplit: String = "0",
) {
    val kind: TransactionKind get() = TransactionKind.of(rawType)

    val isActive: Boolean get() = status == 1

    val isTransfer: Boolean get() = rawType == "transfer"

    /** Операция долга/погашения: `debt_purse`, `debt_profit`, `debt_child_*`. */
    val isDebt: Boolean get() = rawType.contains("debt")

    /** Родительская операция, у которой нет ссылки на другую (`CHILD = "0"`). */
    val isDebtParent: Boolean get() = isDebt && child == "0" && iteration != "close"
}
