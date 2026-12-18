package ru.procoins.reborn.domain.model

/**
 * Сборка серверной записи из намерения формы. Единственное место, где «расход/доход/перевод»
 * превращаются в `TYPE`/`CATEGORY`/`FROMCATEGORY`/`VALUE`/`VALUE_CURRENCY`/`CURRENCY`.
 *
 * Гарантирует главное свойство оригинала: `VALUE` хранится в валюте источника,
 * `VALUE_CURRENCY` — в валюте приёмника, `CURRENCY` — валюта `VALUE_CURRENCY`.
 */
object TransactionFactory {

    fun build(
        draft: NewTransaction,
        id: String,
        uid: String,
        categories: Map<String, Category>,
        rates: Map<String, Double>,
        time: String,
    ): Transaction? = when (draft.kind) {
        TransactionKind.Expense -> buildExpense(draft, id, uid, categories, rates, time)
        TransactionKind.Income -> buildIncome(draft, id, uid, categories, rates, time)
        TransactionKind.Transfer -> buildTransfer(draft, id, uid, categories, rates, time)
        else -> null
    }

    private fun buildExpense(
        draft: NewTransaction,
        id: String,
        uid: String,
        categories: Map<String, Category>,
        rates: Map<String, Double>,
        time: String,
    ): Transaction? {
        val account = categories[draft.accountId] ?: return null
        val category = categories[draft.categoryId] ?: return null
        return Transaction(
            id = id,
            rawType = "purse",
            categoryId = category.id,
            accountId = account.id,
            subcategoryId = draft.subcategoryId,
            amount = Money.convertBetween(draft.amount, draft.currency, account.currency, rates),
            amountRub = Money.convertBetween(draft.amount, draft.currency, category.currency, rates),
            currency = category.currency,
            description = draft.description,
            date = draft.date,
            time = draft.time.ifBlank { time },
            status = ACTIVE,
            uid = uid,
        )
    }

    private fun buildIncome(
        draft: NewTransaction,
        id: String,
        uid: String,
        categories: Map<String, Category>,
        rates: Map<String, Double>,
        time: String,
    ): Transaction? {
        val account = categories[draft.destinationId] ?: return null
        val category = categories[draft.categoryId] ?: return null
        return Transaction(
            id = id,
            rawType = "profit",
            categoryId = account.id,
            accountId = category.id,
            subcategoryId = draft.subcategoryId,
            amount = Money.convertBetween(draft.amount, draft.currency, category.currency, rates),
            amountRub = Money.convertBetween(draft.amount, draft.currency, account.currency, rates),
            currency = account.currency,
            description = draft.description,
            date = draft.date,
            time = draft.time.ifBlank { time },
            status = ACTIVE,
            uid = uid,
        )
    }

    private fun buildTransfer(
        draft: NewTransaction,
        id: String,
        uid: String,
        categories: Map<String, Category>,
        rates: Map<String, Double>,
        time: String,
    ): Transaction? {
        val source = categories[draft.accountId] ?: return null
        val destination = categories[draft.destinationId] ?: return null
        return Transaction(
            id = id,
            rawType = "transfer",
            categoryId = destination.id,
            accountId = source.id,
            subcategoryId = draft.subcategoryId,
            amount = Money.convertBetween(draft.amount, draft.currency, source.currency, rates),
            amountRub = Money.convertBetween(draft.amount, draft.currency, destination.currency, rates),
            currency = destination.currency,
            description = draft.description,
            date = draft.date,
            time = draft.time.ifBlank { time },
            status = ACTIVE,
            uid = uid,
        )
    }

    private const val ACTIVE = 1
}
