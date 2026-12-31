package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSyncReport

/**
 * Личные инвестиционные операции текущего пользователя GoPinkMoney.
 * Владелец и токен берутся из общей сессии приложения.
 */
interface InvestmentRepository {

    /** Активные операции текущего владельца. Без сессии поток пустой. */
    fun observeInvestments(): Flow<List<Investment>>

    suspend fun save(draft: InvestmentDraft): ApiResult<Unit>

    suspend fun delete(clientId: String): ApiResult<Unit>

    /** Push грязных строк и pull по курсору (updated, id). */
    suspend fun sync(): ApiResult<InvestmentSyncReport>

    /** Только pull по курсору: чужие изменения без отправки локальных правок. */
    suspend fun pull(): ApiResult<Int>
}
