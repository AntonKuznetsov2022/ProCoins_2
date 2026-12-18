package ru.procoins.reborn.domain.usecase

import kotlin.math.round
import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.CheckoutEntry
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository

/**
 * Превращает позиции чека в строки разнесения: каждая позиция — отдельная строка формы
 * с названием из чека (только для формы) и суммой по строке.
 *
 * Статья по умолчанию одна для всех строк — пользователь меняет её в форме. Строки с нулевой
 * или отрицательной суммой пропускаются: в чеке ФНС так записаны скидки и возвраты, и
 * разносить их по статье расхода нельзя.
 */
class BuildCheckoutFromReceiptUseCase {

    operator fun invoke(receipt: Receipt, defaultCategoryId: String): List<CheckoutEntry> =
        receipt.items.mapNotNull { item ->
            val amount = round(item.sum * 100.0) / 100.0
            if (amount <= 0.0) return@mapNotNull null
            CheckoutEntry(
                categoryId = defaultCategoryId,
                subcategoryId = "",
                amount = amount,
                title = item.name.trim().take(RECEIPT_TITLE_LIMIT),
            )
        }
}

/** Лимит названия позиции чека: длиннее не поместится в описание операции. */
internal const val RECEIPT_TITLE_LIMIT = 120

/**
 * Квота проверок чека для экранов: остаток, момент обнуления и время последнего ответа API.
 * Поток обновляется сам — и после запроса, и при смене суток.
 */
class ObserveReceiptQuotaUseCase(private val repository: ReceiptQuotaRepository) {

    operator fun invoke(): Flow<ReceiptQuota> = repository.observe()
}
