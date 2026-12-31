package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.SecurityQuote

/** Публичные справочники gopinkmoney.ru: бумаги с последними котировками. */
interface MarketRepository {

    /** Активные бумаги из Room, склеенные с котировками по SECID. */
    fun observeSecurities(): Flow<List<SecurityQuote>>

    /** Обновляет курсы, справочник и котировки. Ошибка не стирает прежний кэш. */
    suspend fun refresh(): ApiResult<Unit>
}
