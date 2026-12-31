package ru.procoins.reborn.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.mapper.PocketBaseMappers
import ru.procoins.reborn.data.remote.GopinkMoneyRemote
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.SecurityQuote
import ru.procoins.reborn.domain.repository.MarketRepository
import ru.procoins.reborn.domain.repository.SessionRepository

/** Публичный рынок: снимок PocketBase кладётся в Room одной транзакцией. */
class MarketRepositoryImpl(
    private val database: AppDatabase,
    private val api: GopinkMoneyRemote,
    private val session: SessionRepository,
) : MarketRepository {

    override fun observeSecurities(): Flow<List<SecurityQuote>> =
        combine(
            database.markets().observeActiveSecurities(),
            database.markets().observeQuotes(),
        ) { securities, quotes ->
            val bySecid = quotes.associateBy { it.secid }
            securities.map { security ->
                SecurityQuote(
                    security = PocketBaseMappers.security(security),
                    quote = bySecid[security.secid]?.let(PocketBaseMappers::quote),
                )
            }
        }

    override suspend fun refresh(): ApiResult<Unit> = apiCall {
        val freshRates = api.fetchRates()
        val securities = api.fetchSecurities()
            .filter { it.status == 1 }
            .map(PocketBaseMappers::securityEntity)
        val quotes = api.fetchQuotes().map(PocketBaseMappers::quoteEntity)
        database.withTransaction {
            database.markets().clearSecurities()
            database.markets().clearQuotes()
            database.markets().upsertSecurities(securities)
            database.markets().upsertQuotes(quotes)
        }
        session.saveRates(freshRates)
    }
}
