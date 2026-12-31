package ru.procoins.reborn.domain.repository

import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountSyncReport
import ru.procoins.reborn.domain.model.ApiResult

/** Обмен счетов и справочника иконок с gopinkmoney.ru. Room остаётся источником правды. */
interface AccountSyncRepository {
    suspend fun sync(): ApiResult<AccountSyncReport>

    /** Создаёт счёт в tb_account и сохраняет ответ сервера в локальный кэш. */
    suspend fun create(draft: AccountDraft): ApiResult<Unit>
}
