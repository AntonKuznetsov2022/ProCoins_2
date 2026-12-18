package ru.procoins.reborn.domain.usecase

import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.repository.ReceiptSource

/**
 * Загрузка позиций чека по QR. Единственная точка, через которую экран формы обращается
 * к провайдеру чеков: сам экран не знает про порт [ReceiptSource].
 */
class FetchReceiptUseCase(private val source: ReceiptSource) {
    suspend operator fun invoke(qr: ReceiptQr): ApiResult<Receipt> = source.fetch(qr)
}
