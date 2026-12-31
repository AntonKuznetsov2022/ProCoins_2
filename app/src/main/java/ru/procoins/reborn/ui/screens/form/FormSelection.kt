package ru.procoins.reborn.ui.screens.form

import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind

/** Выбранные статья, счёт и приёмник при открытии формы. */
internal data class FormSelection(
    val categoryId: String,
    val accountId: String,
    val destinationId: String,
)

/**
 * Начальные значения формы: исходная операция важнее первого элемента списка. Без учёта
 * `transaction` правка молча подставляла первую статью и первый счёт, и сохранение
 * переписывало операцию. Для новой операции незаполненный счёт берётся из
 * [defaultAccountId] — звезды на счёте, а без неё остаётся первый элемент списка.
 */
internal fun resolveFormSelection(
    kind: TransactionKind,
    originalKind: TransactionKind,
    transaction: Transaction?,
    accounts: List<Category>,
    categories: List<Category>,
    destinations: List<Category>,
    restoredCategory: String? = null,
    restoredAccount: String? = null,
    restoredDestination: String? = null,
    defaultAccountId: String? = null,
): FormSelection {
    // Если пользователь сменил тип операции, поля исходной операции к новой форме не относятся.
    val original = transaction?.takeIf { kind == originalKind }

    val category = restoredCategory ?: when (kind) {
        TransactionKind.Expense -> original?.categoryId
        TransactionKind.Income -> original?.accountId
        else -> null
    }
    val account = restoredAccount ?: original?.accountId
    val destination = restoredDestination ?: when (kind) {
        TransactionKind.Income, TransactionKind.Transfer -> original?.categoryId
        else -> null
    }

    val defaultAccount = defaultAccountId?.takeIf { id -> accounts.any { it.id == id } }
    val accountId = account
        ?.takeIf { id -> accounts.any { it.id == id } }
        ?: defaultAccount
        ?: accounts.firstOrNull()?.id.orEmpty()
    val categoryId = category
        ?.takeIf { id -> categories.any { it.id == id } }
        ?: categories.firstOrNull()?.id.orEmpty()
    val destinationId = destination
        ?.takeIf { id -> destinations.any { it.id == id } }
        ?.takeIf { kind != TransactionKind.Transfer || it != accountId }
        ?: defaultDestination(kind, destinations, accountId, defaultAccount)
    return FormSelection(categoryId = categoryId, accountId = accountId, destinationId = destinationId)
}

internal fun defaultDestination(
    kind: TransactionKind,
    destinations: List<Category>,
    accountId: String,
    defaultAccountId: String? = null,
): String = when (kind) {
    TransactionKind.Transfer -> destinations
        .firstOrNull { it.id != accountId && it.isAccount }
        ?.id
        ?: destinations.firstOrNull { it.id != accountId }?.id

    TransactionKind.Income -> defaultAccountId
        ?.let { id -> destinations.firstOrNull { it.id == id && it.isAccount } }
        ?.id
        ?: destinations.firstOrNull { it.isAccount }?.id

    else -> null
}.orEmpty()
