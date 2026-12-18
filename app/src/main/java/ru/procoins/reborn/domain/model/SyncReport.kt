package ru.procoins.reborn.domain.model

/** Итог обмена с сервером. */
data class SyncReport(
    val pushed: Int,
    val pulled: Int,
    val warnings: Int,
    val at: Long,
)

/** Готовый к отрисовке результат экспорта: путь к файлу, без файловой системы в домене. */
data class ExportedFile(val path: String)
