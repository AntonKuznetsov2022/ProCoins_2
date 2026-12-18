package ru.procoins.reborn.data.local.db

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import ru.procoins.reborn.data.local.dao.BudgetDao
import ru.procoins.reborn.data.local.dao.CategoryDao
import ru.procoins.reborn.data.local.dao.SubcategoryDao
import ru.procoins.reborn.data.local.dao.TagDao
import ru.procoins.reborn.data.local.dao.TagLinkDao
import ru.procoins.reborn.data.local.dao.TransactionDao
import ru.procoins.reborn.data.local.entity.BudgetEntity
import ru.procoins.reborn.data.local.entity.CategoryEntity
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

    companion object {
        const val VERSION = 3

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

    val ALL: Array<Migration> = arrayOf(V1_TO_V2, V2_TO_V3)
}
