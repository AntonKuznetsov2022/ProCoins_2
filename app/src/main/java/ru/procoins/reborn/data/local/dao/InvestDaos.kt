package ru.procoins.reborn.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.data.local.entity.InvestmentEntity
import ru.procoins.reborn.data.local.entity.InvestmentSyncStateEntity
import ru.procoins.reborn.data.local.entity.QuoteEntity
import ru.procoins.reborn.data.local.entity.SecurityEntity

@Dao
interface MarketDao {

    @Query("SELECT * FROM securities WHERE status = 1 ORDER BY secid")
    fun observeActiveSecurities(): Flow<List<SecurityEntity>>

    @Query("SELECT * FROM quotes ORDER BY secid")
    fun observeQuotes(): Flow<List<QuoteEntity>>

    @Upsert
    suspend fun upsertSecurities(items: List<SecurityEntity>)

    @Upsert
    suspend fun upsertQuotes(items: List<QuoteEntity>)

    @Query("DELETE FROM securities")
    suspend fun clearSecurities()

    @Query("DELETE FROM quotes")
    suspend fun clearQuotes()
}

@Dao
interface InvestmentDao {

    @Query(
        "SELECT * FROM investments WHERE owner = :owner AND status = 1 " +
            "ORDER BY data DESC, time DESC, client_id"
    )
    fun observeActive(owner: String): Flow<List<InvestmentEntity>>

    @Query("SELECT * FROM investments WHERE owner = :owner")
    suspend fun allForOwner(owner: String): List<InvestmentEntity>

    @Query("SELECT * FROM investments WHERE owner = :owner AND client_id = :clientId")
    suspend fun byClientId(owner: String, clientId: String): InvestmentEntity?

    @Query("SELECT * FROM investments WHERE owner = :owner AND dirty = 1 ORDER BY client_id")
    suspend fun dirty(owner: String): List<InvestmentEntity>

    @Upsert
    suspend fun upsert(item: InvestmentEntity)

    @Upsert
    suspend fun upsertAll(items: List<InvestmentEntity>)

    @Query(
        "UPDATE investments SET server_id = :serverId, updated = :updated, dirty = 0 " +
            "WHERE owner = :owner AND client_id = :clientId"
    )
    suspend fun markPushed(owner: String, clientId: String, serverId: String, updated: String)

    @Query(
        "UPDATE investments SET status = 0, dirty = 1 " +
            "WHERE owner = :owner AND client_id = :clientId"
    )
    suspend fun softDelete(owner: String, clientId: String)

    @Query("DELETE FROM investments WHERE owner = :owner")
    suspend fun clearForOwner(owner: String)

    @Query("SELECT * FROM investment_sync_state WHERE owner = :owner")
    suspend fun cursor(owner: String): InvestmentSyncStateEntity?

    @Upsert
    suspend fun saveCursor(cursor: InvestmentSyncStateEntity)

    @Query("DELETE FROM investment_sync_state WHERE owner = :owner")
    suspend fun clearCursorForOwner(owner: String)
}
