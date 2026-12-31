package ru.procoins.reborn.data.receipt
import kotlin.math.round
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptItem
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.repository.ReceiptSource

/**
 * Test seam: локальный источник позиций для тестов и превью, работает без сети и без токена.
 * В рабочей сборке источник — ProxyReceiptSource, демо-позиции пользователь не видит.
 *
 * Нужен, пока платный доступ к ОФД не подключён, — так весь сценарий «скан → позиции →
 * категории → сохранение» проверяется на реальном устройстве. Позиции выдуманы, поэтому чек
 * помечается [Receipt.demo] и UI показывает это пользователю.
 *
 * Суммы считаются от итога QR: строки складываются ровно в итог чека, иначе проверка
 * «сумма строк не совпадает с чеком» ругалась бы на собственные демо-данные.
 */
class DemoReceiptSource : ReceiptSource {

    override suspend fun fetch(qr: ReceiptQr): ApiResult<Receipt> {
        val total = qr.total?.takeIf { it > 0.0 } ?: DEMO_TOTAL
        return ApiResult.Ok(
            Receipt(
                shop = DEMO_SHOP,
                total = total,
                items = split(total),
                demo = true,
            )
        )
    }

    private fun split(total: Double): List<ReceiptItem> {
        val kopecks = round(total * 100.0).toLong()
        if (kopecks <= 0L) return emptyList()
        // На крошечном итоге четыре позиции не разложить — оставляем одну.
        val chosen = if (kopecks < CATALOG.size) CATALOG.take(1) else CATALOG

        var left = kopecks
        return chosen.mapIndexed { index, entry ->
            val part = if (index == chosen.lastIndex) {
                left
            } else {
                round(kopecks * entry.weight).toLong().coerceIn(1L, left)
            }
            left -= part
            ReceiptItem(
                name = entry.name,
                price = part / 100.0,
                quantity = 1.0,
                sum = part / 100.0,
            )
        }
    }

    private data class DemoEntry(val name: String, val weight: Double)

    private companion object {
        const val DEMO_SHOP = "Демо-магазин"
        const val DEMO_TOTAL = 1_357.42

        /** Доли итога чека: в сумме ровно 1.0, последняя позиция добирает остаток в копейках. */
        val CATALOG = listOf(
            DemoEntry("Молоко 3,2%", 0.14),
            DemoEntry("Хлеб бородинский", 0.09),
            DemoEntry("Сыр «Российский»", 0.34),
            DemoEntry("Кофе молотый 250 г", 0.43),
        )
    }
}
