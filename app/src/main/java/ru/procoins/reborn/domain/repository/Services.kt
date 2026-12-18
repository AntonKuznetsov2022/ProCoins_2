package ru.procoins.reborn.domain.repository

/** Экспорт операций в CSV: путь к готовому файлу, файловую систему знает только data/UI. */
interface CsvExporter {
    suspend fun export(): String
}

/** Планировщик фоновой синхронизации. */
interface AutoSyncScheduler {
    fun setEnabled(enabled: Boolean)
}
