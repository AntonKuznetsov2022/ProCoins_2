package ru.procoins.reborn.domain.model

/**
 * Намерение пользователя в форме операции. Это ещё не серверная запись: `categoryId`,
 * `accountId` и `destinationId` означают «статья», «откуда» и «куда» в терминах формы,
 * а сборка `CATEGORY`/`FROMCATEGORY`/`VALUE`/`VALUE_CURRENCY` — задача [TransactionFactory].
 */
data class NewTransaction(
    val kind: TransactionKind,
    val amount: Double,
    val currency: String,
    val categoryId: String,
    val accountId: String,
    val destinationId: String,
    val subcategoryId: String,
    val description: String,
    val date: String,
    val time: String,
    /** Метки операции; связь M:N пишется в `tb_tags_link` после сохранения самой операции. */
    val tagIds: Set<String> = emptySet(),
)

/** Причина, по которой операцию нельзя сохранить. Текст выбирает UI-слой. */
enum class TransactionValidation {
    AmountInvalid,
    CategoryMissing,
    AccountMissing,
    DestinationMissing,
    SameAccount,
    DateInvalid,
    DescriptionTooLong,
}

sealed interface SaveTransactionResult {
    data class Saved(val id: String) : SaveTransactionResult
    data class Invalid(val reason: TransactionValidation) : SaveTransactionResult
    data class Failed(val error: AppError) : SaveTransactionResult
}
