package ru.procoins.reborn.domain.repository

import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQr

/**
 * Источник позиций чека по реквизитам QR.
 *
 * В рабочей сборке это клиент нашего сервера: приложение отправляет сырую строку QR
 * и получает нормализованные позиции; квоту отдаёт отдельный запрос, домен и UI от
 * провайдера не зависят.
 */
interface ReceiptSource {
    suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt>
}
