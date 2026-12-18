package ru.procoins.reborn.data.export

/**
 * Поле CSV (RFC 4180) при разделителе `;`.
 *
 * Кавычки нужны, только если внутри есть разделитель, кавычка или перевод строки; внутренняя
 * кавычка удваивается. Без этого описание с `"` или переносом из буфера обмена рвало колонки.
 */
internal fun String.toCsvField(): String {
    val needsQuotes = any { it == ';' || it == '"' || it == '\n' || it == '\r' }
    return if (needsQuotes) "\"" + replace("\"", "\"\"") + "\"" else this
}
