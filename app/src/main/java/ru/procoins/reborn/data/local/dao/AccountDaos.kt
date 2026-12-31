package ru.procoins.reborn.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.data.local.entity.AccountEntity
import ru.procoins.reborn.data.local.entity.IconEntity

@Dao
interface AccountDao {

    @Query("SELECT * FROM accounts ORDER BY position ASC")
    suspend fun all(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE archived = 0 AND deleted_at = '' ORDER BY position ASC")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE archived = 0 AND deleted_at = '' ORDER BY position ASC")
    suspend fun active(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun byId(id: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE dirty = 1")
    suspend fun dirty(): List<AccountEntity>

    @Upsert
    suspend fun upsert(items: List<AccountEntity>)

    /** Ручной порядок счёта: строка становится «грязной» и уходит на сервер при синхронизации. */
    @Query("UPDATE accounts SET position = :position, dirty = 1 WHERE id = :id")
    suspend fun updatePosition(id: String, position: Int)

    @Query("DELETE FROM accounts WHERE owner = :owner")
    suspend fun clearForOwner(owner: String)
}

@Dao
interface IconDao {

    @Query("SELECT * FROM icons WHERE active = 1 ORDER BY position ASC")
    suspend fun active(): List<IconEntity>

    @Upsert
    suspend fun upsert(items: List<IconEntity>)

    @Query("DELETE FROM icons")
    suspend fun clear()
}
