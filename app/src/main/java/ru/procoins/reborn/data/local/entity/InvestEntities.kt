package ru.procoins.reborn.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Активная бумага из tb_security. Неактивные в кэш не попадают. */
@Entity(tableName = "securities")
data class SecurityEntity(
    @PrimaryKey val secid: String,
    @ColumnInfo(name = "short_name") val shortName: String,
    @ColumnInfo(name = "sec_name") val secName: String,
    val type: String,
    val board: String,
    @ColumnInfo(name = "instr_id") val instrId: String,
    @ColumnInfo(name = "face_unit") val faceUnit: String,
    @ColumnInfo(name = "bond_type") val bondType: String,
    val status: Int,
    val updated: String,
)

@Entity(tableName = "quotes")
data class QuoteEntity(
    @PrimaryKey val secid: String,
    val type: String,
    val value: Double,
    val change: Double,
    @ColumnInfo(name = "change_pct") val changePct: Double,
    val last: Double,
    @ColumnInfo(name = "market_price") val marketPrice: Double,
    @ColumnInfo(name = "accrued_int") val accruedInt: Double,
    @ColumnInfo(name = "current_value") val currentValue: Double,
    @ColumnInfo(name = "last_change_prc") val lastChangePrc: Double,
    @ColumnInfo(name = "last_change") val lastChange: Double,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
)

/**
 * Личная операция. Ключ — (owner, client_id), owner приходит из auth-сессии, а не из UI.
 * server_id и updated заполняет только сервер; dirty = есть неотправленные локальные правки.
 */
@Entity(
    tableName = "investments",
    primaryKeys = ["owner", "client_id"],
    indices = [Index(value = ["owner", "status"], name = "index_investments_owner_status")],
)
data class InvestmentEntity(
    val owner: String,
    @ColumnInfo(name = "client_id") val clientId: String,
    @ColumnInfo(name = "server_id") val serverId: String?,
    val type: String,
    val security: String,
    val account: String,
    val qty: Double,
    val price: Double,
    val value: Double,
    val data: String,
    val time: String,
    val status: Int,
    val updated: String?,
    val dirty: Boolean,
)

/** Курсор pull по (updated, id): строки с одинаковым updated не теряются. */
@Entity(tableName = "investment_sync_state")
data class InvestmentSyncStateEntity(
    @PrimaryKey val owner: String,
    val updated: String,
    @ColumnInfo(name = "last_id") val lastId: String,
)
