package ru.procoins.reborn.domain.model

/**
 * Разбивка суммы операции: в валюте отображения для списка/итогов и в деталях для шторки —
 * сумма в валюте операции, курс к рублю на дату операции и рублёвый эквивалент.
 */
data class TransactionAmounts(
    val displayAmount: Double,
    val displayCurrency: String,
    val operationAmount: Double,
    val operationCurrency: String,
    val rubAmount: Double,
    val exchangeRate: Double?,
)

/**
 * Все денежные формулы в одном месте. Повторяют запросы оригинального приложения
 * (`Units/Balance`, `Units/Expense`, `Units/Profit`, `HomeVoids.GetCategoryPurse/Target`,
 * `Budget/Loader/DataLoader`), но без SQL и без Android.
 *
 * Валюта операции (`transaction.currency`) — это валюта `VALUE_CURRENCY`. Для расхода это
 * валюта статьи, для дохода и перевода — валюта счёта-приёмника. Поэтому сумма в валюте
 * отображения выбирается по валютам участвующих категорий, а не «на глаз».
 */
object LedgerMath {

    /**
     * Сумма операции в валюте отображения.
     *
     * Оригинал: `CASE WHEN CC.currency = display THEN VALUE_CURRENCY
     * WHEN CF.currency = display THEN VALUE ELSE VALUE_CURRENCY * rate END`.
     */
    fun displayAmount(
        transaction: Transaction,
        categories: Map<String, Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): Double {
        val to = categories[transaction.categoryId]
        val from = categories[transaction.accountId]
        return when {
            to != null && to.currency.equals(displayCurrency, ignoreCase = true) ->
                transaction.amountRub
            from != null && from.currency.equals(displayCurrency, ignoreCase = true) ->
                transaction.amount
            else -> Money.convertBetween(
                amount = transaction.amountRub,
                from = transaction.currency.ifBlank { Money.BASE_CURRENCY },
                to = displayCurrency,
                rates = rates,
            )
        }
    }

    /**
     * Полная разбивка суммы операции для строки списка и шторки.
     *
     * [displayAmount] — сумма в валюте отображения (список и итоги дня). Валюта операции
     * повторяет форму: у расхода и перевода это валюта счёта-источника (сумма в `VALUE`),
     * у дохода — валюта счёта-приёмника (сумма в `VALUE_CURRENCY`). Курс обмена на дату
     * восстанавливается из сохранённой пары сумм (`VALUE`/`VALUE_CURRENCY`), поэтому он
     * остаётся тем же, по которому операция была записана, даже если кэш курсов уже обновился.
     */
    fun amounts(
        transaction: Transaction,
        categories: Map<String, Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): TransactionAmounts {
        val from = categories[transaction.accountId]
        val to = categories[transaction.categoryId]
        val fromCurrency = from?.currency?.takeIf { it.isNotBlank() } ?: transaction.currency
        val toCurrency = to?.currency?.takeIf { it.isNotBlank() } ?: transaction.currency
        val operationCurrency: String
        val operationAmount: Double
        when (transaction.kind) {
            TransactionKind.Income -> {
                operationCurrency = toCurrency
                operationAmount = transaction.amountRub
            }

            TransactionKind.Expense, TransactionKind.Transfer -> {
                operationCurrency = fromCurrency
                operationAmount = transaction.amount
            }

            else -> {
                operationCurrency = transaction.currency
                operationAmount = transaction.amountRub
            }
        }
        val display = displayAmount(transaction, categories, displayCurrency, rates)
        val rub = if (displayCurrency.equals(Money.BASE_CURRENCY, ignoreCase = true)) {
            display
        } else {
            Money.convertBetween(display, displayCurrency, Money.BASE_CURRENCY, rates)
        }
        val exchangeRate = operationAmount
            .takeIf { it > 0.0 && it.isFinite() && rub.isFinite() }
            ?.let { rub / it }
            ?.takeIf { it > 0.0 }
        return TransactionAmounts(
            displayAmount = display,
            displayCurrency = displayCurrency,
            operationAmount = operationAmount,
            operationCurrency = operationCurrency.ifBlank { Money.BASE_CURRENCY },
            rubAmount = rub,
            exchangeRate = exchangeRate,
        )
    }

    /**
     * Учитывается ли операция в доходах/расходах. Неизвестная категория не выбрасывает
     * операцию: потеря данных хуже расхождения на битой ссылке.
     */
    fun isReportable(transaction: Transaction, categories: Map<String, Category>): Boolean {
        if (!transaction.isActive || transaction.isTransfer) return false
        val to = categories[transaction.categoryId]
        val from = categories[transaction.accountId]
        if (to != null && !to.isReportable) return false
        if (from != null && !from.isReportable) return false
        return true
    }

    fun income(
        transactions: List<Transaction>,
        categories: Map<String, Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): Double = transactions
        .asSequence()
        .filter { it.rawType.contains("profit") && isReportable(it, categories) }
        .sumOf { displayAmount(it, categories, displayCurrency, rates) }

    fun expense(
        transactions: List<Transaction>,
        categories: Map<String, Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): Double = transactions
        .asSequence()
        .filter { it.rawType.contains("purse") && isReportable(it, categories) }
        .sumOf { displayAmount(it, categories, displayCurrency, rates) }

    /**
     * Остаток счёта/цели в его собственной валюте:
     * `value + Σ VALUE_CURRENCY (входящие) − Σ VALUE (исходящие)`.
     * `includeInitial = false` нужен целям: их `value` — это цель, а не начальный остаток.
     */
    fun balance(
        account: Category,
        transactions: List<Transaction>,
        includeInitial: Boolean = true,
    ): Double = transactions.fold(if (includeInitial) account.value else 0.0) { acc, transaction ->
        if (!transaction.isActive) {
            acc
        } else {
            var next = acc
            if (transaction.categoryId == account.id) next += transaction.amountRub
            if (transaction.accountId == account.id) next -= transaction.amount
            next
        }
    }

    fun operationCount(accountId: String, transactions: List<Transaction>): Int =
        transactions.count { it.isActive && (it.categoryId == accountId || it.accountId == accountId) }

    /** Факт по бюджетной статье: только расходные операции, учитываемые в отчётах. */
    fun budgetFact(
        categoryId: String,
        transactions: List<Transaction>,
        categories: Map<String, Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): Double = transactions
        .asSequence()
        .filter {
            it.rawType.contains("purse") &&
                it.categoryId == categoryId &&
                isReportable(it, categories)
        }
        .sumOf { displayAmount(it, categories, displayCurrency, rates) }

    /**
     * Сумма поступлений по источнику дохода. У дохода источник живёт в `accountId`,
     * счёт-приёмник — в `categoryId` (форма разбирает те же слоты), поэтому группировка —
     * по `accountId`. Симметрично [budgetFact]: только операции, учитываемые в отчётах.
     */
    fun incomeFact(
        sourceId: String,
        transactions: List<Transaction>,
        categories: Map<String, Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): Double = transactions
        .asSequence()
        .filter {
            it.rawType.contains("profit") &&
                it.accountId == sourceId &&
                isReportable(it, categories)
        }
        .sumOf { displayAmount(it, categories, displayCurrency, rates) }

    fun targetAccumulated(targetId: String, transactions: List<Transaction>): Double {
        val target = Category(id = targetId, name = "", rawType = "target", color = "", currency = "")
        return balance(target, transactions, includeInitial = false)
    }

    /**
     * Долг = сумма родительских операций минус сумма погашений (`CHILD` = `UID` родителя).
     * Направление определяется типом родителя: `debt_profit` — «мне должны», иначе «я должен».
     */
    fun debtSummary(
        debt: Category,
        transactions: List<Transaction>,
        categories: Map<String, Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): DebtSummary {
        val parents = transactions.filter { transaction ->
            transaction.isActive &&
                transaction.isDebtParent &&
                (transaction.categoryId == debt.id || transaction.accountId == debt.id)
        }
        val parentUids = parents.mapNotNull { it.uid.takeIf(String::isNotBlank) }.toSet()
        val children = transactions.filter { transaction ->
            transaction.isActive &&
                transaction.child.isNotBlank() &&
                transaction.child != "0" &&
                transaction.child in parentUids
        }
        val principal = parents.sumOf { displayAmount(it, categories, displayCurrency, rates) }
        val repaid = children.sumOf { displayAmount(it, categories, displayCurrency, rates) }
        val direction = if (parents.any { it.rawType.contains("profit") }) {
            DebtDirection.OwedToMe
        } else {
            DebtDirection.IOwe
        }
        return DebtSummary(
            debtId = debt.id,
            name = debt.name,
            direction = direction,
            principal = principal,
            repaid = repaid,
            remaining = principal - repaid,
        )
    }
}
