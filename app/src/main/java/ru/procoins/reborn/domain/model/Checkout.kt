package ru.procoins.reborn.domain.model

/**
 * Строка покупки: статья расхода и сумма в валюте счёта списания.
 *
 * Покупка, разнесённая по нескольким статьям, — это не одна операция с несколькими статьями
 * (серверная модель такого не умеет), а набор обычных операций расхода с общим `ID_SPLIT`.
 * Ровно так же поступает оригинальное приложение: `CheckoutMapper` проставляет всем операциям
 * одной кассы общий `split` перед сохранением.
 */
data class CheckoutEntry(
    val categoryId: String,
    val subcategoryId: String,
    val amount: Double,
    /** Название позиции чека: форма подставляет его в комментарий позиции. */
    val title: String = "",
    /** `id` существующей позиции при правке покупки; пусто — позицию нужно создать. */
    val id: String = "",
    /**
     * Комментарий позиции. Если задан (в том числе пустой), он становится описанием этой
     * операции; `null` — описание берётся из общего поля покупки.
     */
    val comment: String? = null,
)

/** Результат сохранения покупки. Ошибки переиспользуют [TransactionValidation] — текст выбирает UI. */
sealed interface CheckoutSaveResult {
    data class Saved(val ids: List<String>, val groupId: String) : CheckoutSaveResult
    data class Invalid(val reason: TransactionValidation) : CheckoutSaveResult
    data class Failed(val error: AppError) : CheckoutSaveResult
}
