package ru.procoins.reborn.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Счёт из `tb_account` gopinkmoney.ru. Локальная строка — кэш сервера; `dirty` означает
 * неотправленную правку, `version` нужна для оптимистичного PATCH (`version + 1`).
 * Начальный остаток хранится в копейках — как на сервере.
 */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val currency: String,
    @ColumnInfo(name = "opening_balance_minor") val openingBalanceMinor: Long,
    val position: Int,
    val archived: Boolean,
    @ColumnInfo(name = "include_in_balance") val includeInBalance: Boolean,
    @ColumnInfo(name = "show_in_report") val showInReport: Boolean,
    @ColumnInfo(name = "icon_id") val iconId: String,
    val version: Int,
    val owner: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String,
    val dirty: Boolean,
    /** Серверный id записи tb_account; null — счёт создан локально и ждёт push. */
    @ColumnInfo(name = "server_id") val serverId: String? = null,
)

/** Запись глобального справочника `tb_icon`. В кэш попадают только активные записи. */
@Entity(tableName = "icons")
data class IconEntity(
    @PrimaryKey val id: String,
    val code: String,
    @ColumnInfo(name = "icon_name") val iconName: String,
    val style: String,
    @ColumnInfo(name = "label_ru") val labelRu: String,
    /** Значения SCOPES через запятую: `account`, `income`, `expense`. */
    val scopes: String,
    /** Имя файла логотипа банка в защищённом хранилище PocketBase; пусто — Material-иконка. */
    val logo: String,
    val position: Int,
    val active: Boolean,
)
