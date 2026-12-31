package ru.procoins.reborn.data.prefs

import android.content.Context
import java.io.File

/** Каталог файлов preferences DataStore приложения. */
internal val Context.dataStoreDirectory: File
    get() = File(filesDir, "datastore")

/**
 * Переносит файл DataStore со старого имени на новое. Вызывается до первого обращения
 * к DataStore с новым именем, поэтому старый файл заменяет возможный остаток нового.
 */
internal fun migrateLegacyDataStore(dir: File, legacyName: String, name: String) {
    val legacy = File(dir, "$legacyName.preferences_pb")
    if (!legacy.exists()) return
    val current = File(dir, "$name.preferences_pb")
    current.delete()
    legacy.copyTo(current, overwrite = true)
    legacy.delete()
}

/** Удаляет файл старого DataStore, данные которого не переносятся. */
internal fun deleteLegacyDataStore(dir: File, legacyName: String) {
    File(dir, "$legacyName.preferences_pb").delete()
}
