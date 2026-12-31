package ru.procoins.reborn.data.local.db

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import ru.procoins.reborn.data.local.dao.AccountDao
import ru.procoins.reborn.data.local.dao.BudgetDao
import ru.procoins.reborn.data.local.dao.CategoryDao
import ru.procoins.reborn.data.local.dao.IconDao
import ru.procoins.reborn.data.local.dao.InvestmentDao
import ru.procoins.reborn.data.local.dao.MarketDao
import ru.procoins.reborn.data.local.dao.SubcategoryDao
import ru.procoins.reborn.data.local.dao.TagDao
import ru.procoins.reborn.data.local.dao.TagLinkDao
import ru.procoins.reborn.data.local.dao.TransactionDao
import ru.procoins.reborn.data.local.entity.AccountEntity
import ru.procoins.reborn.data.local.entity.BudgetEntity
import ru.procoins.reborn.data.local.entity.CategoryEntity
import ru.procoins.reborn.data.local.entity.IconEntity
import ru.procoins.reborn.data.local.entity.InvestmentEntity
import ru.procoins.reborn.data.local.entity.InvestmentSyncStateEntity
import ru.procoins.reborn.data.local.entity.QuoteEntity
import ru.procoins.reborn.data.local.entity.SecurityEntity
import ru.procoins.reborn.data.local.entity.SubcategoryEntity
import ru.procoins.reborn.data.local.entity.TagEntity
import ru.procoins.reborn.data.local.entity.TagLinkEntity
import ru.procoins.reborn.data.local.entity.TransactionEntity

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        SubcategoryEntity::class,
        BudgetEntity::class,
        TagEntity::class,
        TagLinkEntity::class,
        SecurityEntity::class,
        QuoteEntity::class,
        InvestmentEntity::class,
        InvestmentSyncStateEntity::class,
        AccountEntity::class,
        IconEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun transactions(): TransactionDao
    abstract fun categories(): CategoryDao
    abstract fun subcategories(): SubcategoryDao
    abstract fun budgets(): BudgetDao
    abstract fun tags(): TagDao
    abstract fun tagLinks(): TagLinkDao
    abstract fun markets(): MarketDao
    abstract fun investments(): InvestmentDao
    abstract fun accounts(): AccountDao
    abstract fun icons(): IconDao

    companion object {
        const val VERSION = 6

        /**
         * Без `fallbackToDestructiveMigration`: при изменении схемы добавляется миграция
         * в [AppMigrations.ALL], иначе сборка/открытие базы падает громко, а не теряет данные.
         */
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "procoins_reborn.db")
                .addMigrations(*AppMigrations.ALL)
                .build()
    }
}

/** Все миграции базы, по одной на шаг версии. */
object AppMigrations {

    /**
     * v1 → v2: индекс под месячный список операций (`status`, `data`, `time`). Без него
     * `ORDER BY data DESC, time DESC` не снимается индексом и Room строит `TEMP B-TREE`
     * на каждый запрос месяца.
     */
    private val V1_TO_V2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_status_data_time` " +
                    "ON `transactions` (`status`, `data`, `time`)"
            )
        }
    }

    /**
     * v2 → v3: индекс под запрос позиций покупки (`ID_SPLIT`). Без него правка и удаление
     * покупки сканируют всю таблицу операций ради нескольких строк своей группы.
     */
    private val V2_TO_V3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_id_split` " +
                    "ON `transactions` (`id_split`)"
            )
        }
    }

    /** v3 → v4: кэш публичных бумаг/котировок и личные инвестиционные операции. */
    private val V3_TO_V4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `securities` (" +
                    "`secid` TEXT NOT NULL, `short_name` TEXT NOT NULL, `sec_name` TEXT NOT NULL, " +
                    "`type` TEXT NOT NULL, `board` TEXT NOT NULL, `instr_id` TEXT NOT NULL, " +
                    "`face_unit` TEXT NOT NULL, `bond_type` TEXT NOT NULL, `status` INTEGER NOT NULL, " +
                    "`updated` TEXT NOT NULL, PRIMARY KEY(`secid`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `quotes` (" +
                    "`secid` TEXT NOT NULL, `type` TEXT NOT NULL, `value` REAL NOT NULL, " +
                    "`change` REAL NOT NULL, `change_pct` REAL NOT NULL, `last` REAL NOT NULL, " +
                    "`market_price` REAL NOT NULL, `accrued_int` REAL NOT NULL, " +
                    "`current_value` REAL NOT NULL, `last_change_prc` REAL NOT NULL, " +
                    "`last_change` REAL NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`secid`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `investments` (" +
                    "`owner` TEXT NOT NULL, `client_id` TEXT NOT NULL, `server_id` TEXT, " +
                    "`type` TEXT NOT NULL, `security` TEXT NOT NULL, `account` TEXT NOT NULL, " +
                    "`qty` REAL NOT NULL, `price` REAL NOT NULL, `value` REAL NOT NULL, " +
                    "`data` TEXT NOT NULL, `time` TEXT NOT NULL, `status` INTEGER NOT NULL, " +
                    "`updated` TEXT, `dirty` INTEGER NOT NULL, PRIMARY KEY(`owner`, `client_id`))"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_investments_owner_status` " +
                    "ON `investments` (`owner`, `status`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `investment_sync_state` (" +
                    "`owner` TEXT NOT NULL, `updated` TEXT NOT NULL, `last_id` TEXT NOT NULL, " +
                    "PRIMARY KEY(`owner`))"
            )
        }
    }

    /** v4 → v5: счета из tb_account и глобальный справочник иконок tb_icon. */
    private val V4_TO_V5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `accounts` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                    "`currency` TEXT NOT NULL, `opening_balance_minor` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, `archived` INTEGER NOT NULL, " +
                    "`include_in_balance` INTEGER NOT NULL, `show_in_report` INTEGER NOT NULL, " +
                    "`icon_id` TEXT NOT NULL, `version` INTEGER NOT NULL, `owner` TEXT NOT NULL, " +
                    "`deleted_at` TEXT NOT NULL, `dirty` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `icons` (" +
                    "`id` TEXT NOT NULL, `code` TEXT NOT NULL, `icon_name` TEXT NOT NULL, " +
                    "`style` TEXT NOT NULL, `label_ru` TEXT NOT NULL, `scopes` TEXT NOT NULL, " +
                    "`logo` TEXT NOT NULL, `position` INTEGER NOT NULL, `active` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))"
            )
        }
    }

    /**
     * v5 → v6: локальные id счетов и статей до синхронизации. Существующие строки уже
     * пришли с сервера, поэтому серверный id совпадает с локальным и заполняется backfill'ом.
     * Новые строки получают `server_id = NULL` и уходят на сервер при синхронизации.
     */
    private val V5_TO_V6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `accounts` ADD COLUMN `server_id` TEXT")
            db.execSQL("UPDATE `accounts` SET `server_id` = `id` WHERE `server_id` IS NULL")
            db.execSQL("ALTER TABLE `categories` ADD COLUMN `server_id` TEXT")
            db.execSQL("UPDATE `categories` SET `server_id` = `id` WHERE `server_id` IS NULL")
        }
    }

    val ALL: Array<Migration> = arrayOf(V1_TO_V2, V2_TO_V3, V3_TO_V4, V4_TO_V5, V5_TO_V6)
}
