package ru.procoins.reborn.domain.model

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Реквизиты чека из QR-кода ФНС.
 *
 * В QR нет ни магазина, ни позиций — только ключ запроса к ОФД: дата-время (`t`), итог (`s`),
 * номер фискального накопителя (`fn`), номер фискального документа (`i`) и фискальный признак (`fp`).
 * Позиции по этим реквизитам отдаёт провайдер (ОФД или сторонний сервис проверки чеков).
 */
data class ReceiptQr(
    /** Дата чека в ISO (`yyyy-MM-dd`) — в том же виде, в каком её ждёт форма операции. */
    val date: String,
    /** Время чека `HH:mm`. */
    val time: String,
    /** Итог чека (`s`); `null`, если в QR его нет. */
    val total: Double?,
    val fiscalNumber: String,
    val fiscalDocument: String,
    val fiscalSign: String,
    /** Признак расчёта (`n`) по порядку ФНС: 1 — приход, 2 — возврат прихода, 3 — расход, 4 — возврат расхода. */
    val operationType: String,
    /** Исходная строка QR — её и отправляют провайдеру, если он принимает `qrraw`. */
    val raw: String,
) {
    companion object {
        private val STAMP = Regex("""^(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})?$""")
        private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        private const val DEFAULT_OPERATION = "1"
        private const val MIN_YEAR = 2000

        /**
         * Разбирает строку QR (`t=20261025T1400&s=1234.56&fn=...&i=...&fp=...&n=1`).
         *
         * Терпим к обёртке в ссылку и к лишним пробелам/переводам строк, но не к отсутствию
         * обязательных реквизитов: без `fn`/`i`/`fp` чек у провайдера не найти, поэтому такой QR
         * считается нераспознанным, а не «частично валидным».
         */
        fun parse(raw: String): ReceiptQr? {
            val params = params(raw)
            val stamp = params["t"]?.let { STAMP.matchEntire(it.trim()) } ?: return null
            val date = isoDate(stamp.groupValues[1], stamp.groupValues[2], stamp.groupValues[3]) ?: return null
            if (date.year < MIN_YEAR) return null
            val time = isoTime(stamp.groupValues[4], stamp.groupValues[5]) ?: return null
            val fiscalNumber = params["fn"]?.takeIf { it.isNotBlank() } ?: return null
            val fiscalDocument = params["i"]?.takeIf { it.isNotBlank() } ?: return null
            val fiscalSign = params["fp"]?.takeIf { it.isNotBlank() } ?: return null
            val total = params["s"]?.let { amount(it) ?: return null }
            return ReceiptQr(
                date = date.toString(),
                time = time,
                total = total,
                fiscalNumber = fiscalNumber,
                fiscalDocument = fiscalDocument,
                fiscalSign = fiscalSign,
                operationType = params["n"]?.takeIf { it.isNotBlank() } ?: DEFAULT_OPERATION,
                raw = raw.trim(),
            )
        }

        private fun params(raw: String): Map<String, String> {
            val text = raw.trim().replace("&amp;", "&")
            return text.substringAfter('?', text)
                .split('&', '\n', '\r')
                .mapNotNull { pair ->
                    val key = pair.substringBefore('=').trim().lowercase()
                    // Пара без «=» или с «=» в начале — мусор в QR, а не параметр.
                    if (key.isEmpty() || '=' !in pair) return@mapNotNull null
                    key to pair.substringAfter('=').trim()
                }
                .toMap()
        }

        private fun isoDate(year: String, month: String, day: String): LocalDate? = try {
            LocalDate.of(year.toInt(), month.toInt(), day.toInt())
        } catch (_: DateTimeException) {
            null
        } catch (_: NumberFormatException) {
            null
        }

        private fun isoTime(hour: String, minute: String): String? {
            val hours = hour.toIntOrNull() ?: return null
            val minutes = minute.toIntOrNull() ?: return null
            return try {
                LocalTime.of(hours, minutes).format(TIME_FORMAT)
            } catch (_: DateTimeException) {
                null
            }
        }

        /** Сумма в QR бывает и с точкой, и с запятой, и с неразрывным пробелом между разрядами. */
        private fun amount(value: String): Double? {
            val normalized = value.replace('\u00A0', ' ').replace(" ", "").replace(',', '.')
            val parsed = normalized.toDoubleOrNull() ?: return null
            return if (parsed < 0.0) null else parsed
        }
    }
}
