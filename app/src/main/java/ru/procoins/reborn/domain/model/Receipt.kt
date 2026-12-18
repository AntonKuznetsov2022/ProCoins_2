package ru.procoins.reborn.domain.model

/**
 * Позиция чека в рублях.
 *
 * [quantity] дробное: весовой товар в чеке ФНС идёт как `0.438 кг`. [sum] — итог по строке,
 * и именно он попадает в операцию: в чеке бывают скидки, из-за которых `price * quantity`
 * не равен сумме строки.
 */
data class ReceiptItem(
    val name: String,
    val price: Double,
    val quantity: Double,
    val sum: Double,
)

/**
 * Чек, полученный от источника позиций.
 *
 * [demo] — позиции сгенерированы локально: провайдер не настроен, интернет не нужен.
 * Признак нужен UI, чтобы не выдать выдуманные строки за настоящий чек.
 */
data class Receipt(
    val shop: String,
    val total: Double,
    val items: List<ReceiptItem>,
    val demo: Boolean = false,
)
