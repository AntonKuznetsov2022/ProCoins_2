package ru.procoins.reborn.data.repository

import ru.procoins.reborn.data.local.db.AppDatabase

/** Удаляет локальные строки пользователя при выходе или смене аккаунта. */
internal suspend fun clearLocalData(database: AppDatabase, uid: String) {
    database.transactions().clearForUser(uid)
    database.categories().clearForUser(uid)
    database.accounts().clearForOwner(uid)
    database.subcategories().clearForUser(uid)
    database.budgets().clearForUser(uid)
    database.tags().clearForUser(uid)
    database.tagLinks().clearForUser(uid)
    database.investments().clearForOwner(uid)
    database.investments().clearCursorForOwner(uid)
}
