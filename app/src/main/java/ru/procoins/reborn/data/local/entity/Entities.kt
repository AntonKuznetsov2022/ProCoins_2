package ru.procoins.reborn.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Локальные таблицы повторяют серверные сущности ProCoins.
 * Пустой dataUp = «грязная» строка, которую надо отправить на сервер
 * (ровно та же семантика, что в оригинальном приложении).
 */
@Entity(
    tableName = "transactions",
    indices = [
        Index("data"),
        Index("data_up"),
        // Месяц списка операций: фильтр по status + диапазон data + сортировка data,time.
        Index(value = ["status", "data", "time"], name = "index_transactions_status_data_time"),
        // Покупка по `ID_SPLIT`: правка и удаление читают только её позиции, а не всю базу.
        Index("id_split"),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "from_category_id") val fromCategoryId: String,
    @ColumnInfo(name = "subcategory_id") val subcategoryId: String,
    val value: Double,
    @ColumnInfo(name = "value_currency") val valueCurrency: Double,
    val currency: String,
    val description: String,
    val status: Int,
    val period: Int,
    val iteration: String,
    @ColumnInfo(name = "image_uri") val imageUri: String,
    val data: String,
    val time: String,
    val data2: String,
    val child: String,
    @ColumnInfo(name = "id_split") val idSplit: String,
    @ColumnInfo(name = "data_up") val dataUp: String,
    val uid: String,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val type: String,
    val icon: String,
    val value: Double,
    val currency: String,
    val status: Int,
    val name: String,
    val color: String,
    @ColumnInfo(name = "color_false") val colorFalse: String,
    val phone: String,
    val position: Int,
    @ColumnInfo(name = "show_in_report") val showInReport: Int,
    val subtype: String,
    @ColumnInfo(name = "value_limit") val valueLimit: Double,
    @ColumnInfo(name = "multicurrency") val multicurrency: String,
    @ColumnInfo(name = "data_up") val dataUp: String,
    val uid: String,
    /** Серверный id записи tb_category; null — статья создана локально и ждёт push. */
    @ColumnInfo(name = "server_id") val serverId: String? = null,
)

@Entity(tableName = "subcategories", indices = [Index("category_id")])
data class SubcategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val status: Int,
    @ColumnInfo(name = "category_id") val categoryId: String,
    val position: Int,
    @ColumnInfo(name = "data_up") val dataUp: String,
    val uid: String,
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    val value: Double,
    val date: String,
    val status: Int,
    @ColumnInfo(name = "data_up") val dataUp: String,
    val uid: String,
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    val status: Int,
    @ColumnInfo(name = "data_up") val dataUp: String,
    val uid: String,
)

@Entity(tableName = "tag_links", indices = [Index("operation_id")])
data class TagLinkEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "operation_id") val operationId: String,
    @ColumnInfo(name = "tag_id") val tagId: String,
    val status: Int,
    @ColumnInfo(name = "data_up") val dataUp: String,
    val uid: String,
)
