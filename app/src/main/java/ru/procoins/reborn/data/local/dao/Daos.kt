package ru.procoins.reborn.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.data.local.entity.BudgetEntity
import ru.procoins.reborn.data.local.entity.CategoryEntity
import ru.procoins.reborn.data.local.entity.SubcategoryEntity
import ru.procoins.reborn.data.local.entity.TagEntity
import ru.procoins.reborn.data.local.entity.TagLinkEntity
import ru.procoins.reborn.data.local.entity.TransactionEntity

@Dao
interface TransactionDao {

    /**
     * Диапазон вместо `LIKE :month || '%'`: `LIKE` с конкатенацией не даёт Room использовать
     * границы индекса, план вырождается в `SCAN` всего индекса `data` + `TEMP B-TREE` на
     * `ORDER BY time`. Границы — ISO-строки месяца: `[from, to)`, где `to` — первый день
     * следующего месяца, поэтому `status/data/time` закрывают и фильтр, и сортировку.
     */
    @Query(
        "SELECT * FROM transactions " +
            "WHERE status = 1 AND data >= :from AND data < :to " +
            "ORDER BY data DESC, time DESC"
    )
    fun observeRange(from: String, to: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status = 1")
    suspend fun allActive(): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions WHERE status = 1")
    suspend fun countActive(): Int

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun byId(id: String): TransactionEntity?

    /**
     * Активные позиции покупки (`ID_SPLIT`). Фильтр снимается индексом `id_split`:
     * правка и удаление покупки не читают всю таблицу операций.
     */
    @Query("SELECT * FROM transactions WHERE id_split = :groupId AND status = 1")
    suspend fun bySplit(groupId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE data_up = ''")
    suspend fun dirty(): List<TransactionEntity>

    @Query("SELECT MAX(data_up) FROM transactions WHERE uid = :uid")
    suspend fun maxDataUp(uid: String): String?

    @Upsert
    suspend fun upsert(items: List<TransactionEntity>)

    @Query("UPDATE transactions SET data_up = :dataUp WHERE id = :id")
    suspend fun markPushed(id: String, dataUp: String)

    @Query("UPDATE transactions SET category_id = :newId WHERE category_id = :oldId")
    suspend fun relinkCategoryId(oldId: String, newId: String)

    @Query("UPDATE transactions SET from_category_id = :newId WHERE from_category_id = :oldId")
    suspend fun relinkFromCategoryId(oldId: String, newId: String)

    @Query("DELETE FROM transactions WHERE uid = :uid")
    suspend fun clearForUser(uid: String)
}

@Dao
interface CategoryDao {

    /** Статьи и цели; старые счета (`purse`/`purse_done`) живут уже в таблице accounts. */
    @Query(
        "SELECT * FROM categories WHERE status = 1 " +
            "AND type NOT IN ('purse', 'purse_done') ORDER BY position ASC"
    )
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query(
        "SELECT * FROM categories WHERE status = 1 " +
            "AND type NOT IN ('purse', 'purse_done') ORDER BY position ASC"
    )
    suspend fun active(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE data_up = ''")
    suspend fun dirty(): List<CategoryEntity>

    /** Статьи, созданные локально: серверного id ещё нет, push создаст их в tb_category. */
    @Query("SELECT * FROM categories WHERE data_up = '' AND server_id IS NULL")
    suspend fun pendingSync(): List<CategoryEntity>

    @Query("SELECT MAX(data_up) FROM categories WHERE uid = :uid")
    suspend fun maxDataUp(uid: String): String?

    @Upsert
    suspend fun upsert(items: List<CategoryEntity>)

    @Query("UPDATE categories SET data_up = :dataUp WHERE id = :id")
    suspend fun markPushed(id: String, dataUp: String)

    @Query("DELETE FROM categories WHERE uid = :uid")
    suspend fun clearForUser(uid: String)

    /** Старые счета до перехода на tb_account: нужны для разовой загрузки на сервер. */
    @Query("SELECT * FROM categories WHERE type IN ('purse', 'purse_done') ORDER BY position ASC")
    suspend fun legacyAccounts(): List<CategoryEntity>

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SubcategoryDao {

    @Query("SELECT * FROM subcategories WHERE status = 1 ORDER BY position ASC")
    fun observeActive(): Flow<List<SubcategoryEntity>>

    @Query("SELECT * FROM subcategories WHERE status = 1 ORDER BY position ASC")
    suspend fun active(): List<SubcategoryEntity>

    @Query("SELECT * FROM subcategories WHERE category_id = :categoryId AND status = 1")
    suspend fun byCategory(categoryId: String): List<SubcategoryEntity>

    @Query("SELECT * FROM subcategories WHERE data_up = ''")
    suspend fun dirty(): List<SubcategoryEntity>

    @Query("SELECT MAX(data_up) FROM subcategories WHERE uid = :uid")
    suspend fun maxDataUp(uid: String): String?

    @Upsert
    suspend fun upsert(items: List<SubcategoryEntity>)

    @Query("UPDATE subcategories SET data_up = :dataUp WHERE id = :id")
    suspend fun markPushed(id: String, dataUp: String)

    @Query("DELETE FROM subcategories WHERE uid = :uid")
    suspend fun clearForUser(uid: String)
}

@Dao
interface BudgetDao {

    @Query("SELECT * FROM budgets WHERE status = 1")
    suspend fun active(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE data_up = ''")
    suspend fun dirty(): List<BudgetEntity>

    @Query("SELECT MAX(data_up) FROM budgets WHERE uid = :uid")
    suspend fun maxDataUp(uid: String): String?

    @Upsert
    suspend fun upsert(items: List<BudgetEntity>)

    @Query("UPDATE budgets SET data_up = :dataUp WHERE id = :id")
    suspend fun markPushed(id: String, dataUp: String)

    @Query("DELETE FROM budgets WHERE uid = :uid")
    suspend fun clearForUser(uid: String)
}

@Dao
interface TagDao {

    @Query("SELECT * FROM tags WHERE status = 1")
    suspend fun active(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE id = :id")
    suspend fun byId(id: String): TagEntity?

    /** Локально созданные метки: `data_up = ''` — ещё не ушли на сервер. */
    @Query("SELECT * FROM tags WHERE data_up = ''")
    suspend fun dirty(): List<TagEntity>

    /** Разово помечает все метки к отправке: починка потерянных на сервере меток. */
    @Query("UPDATE tags SET data_up = ''")
    suspend fun markAllDirty()

    @Query("SELECT MAX(data_up) FROM tags WHERE uid = :uid")
    suspend fun maxDataUp(uid: String): String?

    @Upsert
    suspend fun upsert(items: List<TagEntity>)

    @Query("UPDATE tags SET data_up = :dataUp WHERE id = :id")
    suspend fun markPushed(id: String, dataUp: String)

    @Query("DELETE FROM tags WHERE uid = :uid")
    suspend fun clearForUser(uid: String)
}

@Dao
interface TagLinkDao {

    @Query("SELECT tag_id FROM tag_links WHERE operation_id = :operationId AND status = 1")
    suspend fun tagIds(operationId: String): List<String>

    /**
     * Метки пачки операций одним запросом: список месяца рисует метку в каждой строке, и
     * отдельный запрос на строку превратил бы отрисовку в N+1.
     */
    @Query(
        "SELECT l.operation_id AS operation_id, t.name AS name " +
            "FROM tag_links l JOIN tags t ON t.id = l.tag_id " +
            "WHERE l.status = 1 AND t.status = 1 AND l.operation_id IN (:operationIds) " +
            "ORDER BY t.name COLLATE NOCASE"
    )
    suspend fun activeTagNames(operationIds: List<String>): List<OperationTagName>

    /** Гасит прежние связи операции: так же их снимает оригинальное приложение. */
    @Query("UPDATE tag_links SET status = 0, data_up = '' WHERE operation_id = :operationId AND status = 1")
    suspend fun deactivateForOperation(operationId: String)

    @Query("SELECT * FROM tag_links WHERE data_up = ''")
    suspend fun dirty(): List<TagLinkEntity>

    /** Разово помечает все связи меток к отправке: починка потерянных на сервере связей. */
    @Query("UPDATE tag_links SET data_up = ''")
    suspend fun markAllDirty()

    @Query("SELECT MAX(data_up) FROM tag_links WHERE uid = :uid")
    suspend fun maxDataUp(uid: String): String?

    @Upsert
    suspend fun upsert(items: List<TagLinkEntity>)

    @Query("UPDATE tag_links SET data_up = :dataUp WHERE id = :id")
    suspend fun markPushed(id: String, dataUp: String)

    @Query("DELETE FROM tag_links WHERE uid = :uid")
    suspend fun clearForUser(uid: String)
}

/** Название активной метки и операция, к которой она привязана: строки списка показывают метки. */
data class OperationTagName(
    @ColumnInfo(name = "operation_id") val operationId: String,
    val name: String,
)
