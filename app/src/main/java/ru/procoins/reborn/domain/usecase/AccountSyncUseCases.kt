package ru.procoins.reborn.domain.usecase

import ru.procoins.reborn.domain.model.AccountSyncReport
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.repository.AccountSyncRepository
import ru.procoins.reborn.domain.repository.IconLogoRepository

/**
 * Синхронизация счетов. В продакшене её ведёт `SyncAllUseCase`; use case оставлен
 * как test seam (`AGENTS.md` §9) и покрыт тестом.
 */
class SyncAccountsUseCase(private val repository: AccountSyncRepository) {
    suspend operator fun invoke(): ApiResult<AccountSyncReport> = repository.sync()
}

/** Логотипы банков для иконок счетов: из локального кэша или с сервера. */
class LoadIconLogosUseCase(private val repository: IconLogoRepository) {
    suspend operator fun invoke(icons: List<LedgerIcon>): Map<String, ByteArray> =
        repository.logos(icons)
}
