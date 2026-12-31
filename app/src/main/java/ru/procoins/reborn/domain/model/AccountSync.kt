package ru.procoins.reborn.domain.model

/** Итог обмена счетов и справочника иконок с gopinkmoney.ru. */
data class AccountSyncReport(
    val pulled: Int = 0,
    val pushed: Int = 0,
    /** Сколько локальных правок столкнулись с версией на сервере и были перечитаны. */
    val conflicts: Int = 0,
)

/** Новый счёт из экрана добавления: поля проверяет use case, позицию считает репозиторий. */
data class AccountDraft(
    val name: String,
    val kind: AccountType,
    val iconId: String,
    val currency: String,
    val balance: Double,
    val includeInBalance: Boolean,
    val showInReport: Boolean,
)
