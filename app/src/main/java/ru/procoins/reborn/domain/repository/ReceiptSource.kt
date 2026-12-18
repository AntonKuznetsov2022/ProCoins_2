package ru.procoins.reborn.domain.repository

import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQr

/**
 * Источник позиций чека по реквизитам QR.
 *
 * Временная сборка без прокси зовёт провайдера напрямую из приложения; когда появится сервис,
 * реализация сменится на клиент прокси, а домен и UI останутся прежними.
 */
interface ReceiptSource {
    suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt>
}
