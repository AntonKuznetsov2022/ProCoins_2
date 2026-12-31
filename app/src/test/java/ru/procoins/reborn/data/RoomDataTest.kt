package ru.procoins.reborn.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.db.AppMigrations
import java.io.File

/** Room: DAO, мягкое удаление/DATA_UP, скрытые поля протокола и миграции v1→v6. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomDataTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = roomDatabase()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `операции читаются по месяцу и сохраняют скрытые поля протокола`() = runBlocking {
        val hidden = txEntity(
            id = "t1",
            data = "2026-10-05",
            time = "10:00:00",
            description = "кофе",
            period = 3,
            iteration = "2",
            imageUri = "content://photo/1",
            data2 = "extra",
            child = "parent-7",
            idSplit = "group-1",
            uid = "u1",
        )
        db.transactions().upsert(
            listOf(
                hidden,
                txEntity(id = "t2", data = "2026-10-05", time = "12:00:00"),
                txEntity(id = "t3", data = "2026-10-01", time = "09:00:00"),
                txEntity(id = "t4", data = "2026-10-06", status = 0, idSplit = "group-1"),
                txEntity(id = "t5", data = "2026-11-01", uid = "u2", dataUp = "2026-12-01 00:00:00"),
            ),
        )

        val byId = db.transactions().byId("t1")
        assertNotNull(byId)
        assertEquals("u1", byId!!.uid)
        assertEquals(3, byId.period)
        assertEquals("2", byId.iteration)
        assertEquals("content://photo/1", byId.imageUri)
        assertEquals("extra", byId.data2)
        assertEquals("parent-7", byId.child)
        assertEquals("group-1", byId.idSplit)

        val month = db.transactions().observeRange("2026-10-01", "2026-11-01").first()
        assertEquals(listOf("t2", "t1", "t3"), month.map { it.id })
        assertEquals(4, db.transactions().allActive().size)
        assertEquals(4, db.transactions().countActive())
        assertEquals(listOf("t1"), db.transactions().bySplit("group-1").map { it.id })

        // dirty — пустой DATA_UP; uid в maxDataUp учитывается отдельно.
        assertTrue(db.transactions().dirty().any { it.id == "t1" })
        assertEquals("2026-12-01 00:00:00", db.transactions().maxDataUp("u2"))
        assertNull(db.transactions().maxDataUp("unknown"))

        db.transactions().markPushed("t1", "2026-10-10 10:00:00")
        assertFalse(db.transactions().dirty().any { it.id == "t1" })
        assertEquals("2026-10-10 10:00:00", db.transactions().maxDataUp("u1"))

        // Правка upsert-ом сохраняет скрытые поля, но сама строка снова «грязная».
        db.transactions().upsert(listOf(hidden.copy(description = "правка", dataUp = "")))
        val edited = db.transactions().byId("t1")!!
        assertEquals("правка", edited.description)
        assertEquals("2", edited.iteration)
        assertEquals("group-1", edited.idSplit)

        db.transactions().clearForUser("u2")
        assertNull(db.transactions().byId("t5"))
        assertNotNull(db.transactions().byId("t1"))
        db.transactions().clearForUser("u1")
        assertEquals(0, db.transactions().countActive())
    }

    @Test
    fun `категории — порядок и грязные строки`() = runBlocking {
        db.categories().upsert(
            listOf(
                categoryEntity(id = "c2", position = 2, name = "Еда", value = 500.0, valueLimit = 900.0),
                categoryEntity(id = "c0", position = 0, name = "Карта"),
                categoryEntity(id = "c1", position = 1, name = "Скрытая", status = 0),
                categoryEntity(id = "c3", position = 1, name = "Чужая", uid = "u2"),
            ),
        )

        val ordered = db.categories().observeActive().first()
        assertEquals(listOf("c0", "c3", "c2"), ordered.map { it.id })
        assertEquals(listOf("c0", "c3", "c2"), db.categories().active().map { it.id })
        assertEquals(500.0, db.categories().active().first { it.id == "c2" }.value, DELTA)
        assertTrue(db.categories().dirty().any { it.id == "c0" })

        assertEquals("", db.categories().active().first { it.id == "c0" }.dataUp)
        db.categories().markPushed("c0", "2026-10-10 10:00:00")
        assertEquals("2026-10-10 10:00:00", db.categories().maxDataUp("u1"))
        assertFalse(db.categories().dirty().any { it.id == "c0" })

        db.categories().clearForUser("u2")
        assertEquals(listOf("c0", "c2"), db.categories().active().map { it.id })
        db.categories().clearForUser("u1")
        assertTrue(db.categories().active().isEmpty())
    }

    @Test
    fun `счета и иконки фильтруются, сортируются и очищаются по владельцу`() = runBlocking {
        db.accounts().upsert(
            listOf(
                accountEntity(id = "a2", position = 2),
                accountEntity(id = "a1", position = 1),
                accountEntity(id = "a3", position = 0, archived = true),
                accountEntity(id = "a4", position = 3, deletedAt = "2026-12-30"),
                accountEntity(id = "a5", position = 4, owner = "u2"),
            ),
        )
        db.icons().upsert(
            listOf(
                iconEntity(id = "i2", position = 2),
                iconEntity(id = "i1", position = 1),
                iconEntity(id = "i3", position = 0, active = false),
            ),
        )

        assertEquals(listOf("a1", "a2", "a5"), db.accounts().active().map { it.id })
        assertEquals(listOf("i1", "i2"), db.icons().active().map { it.id })
        db.accounts().updatePosition("a1", 5)
        assertTrue(db.accounts().byId("a1")!!.dirty)
        assertEquals(listOf("a2", "a5", "a1"), db.accounts().active().map { it.id })

        db.accounts().clearForOwner("u1")
        assertEquals(listOf("a5"), db.accounts().all().map { it.id })
        db.icons().clear()
        assertTrue(db.icons().active().isEmpty())
    }

    @Test
    fun `подкатегории фильтруются по категории и помечаются pushed`() = runBlocking {
        db.subcategories().upsert(
            listOf(
                subcategoryEntity(id = "s2", categoryId = "c1", position = 2),
                subcategoryEntity(id = "s1", categoryId = "c1", position = 1),
                subcategoryEntity(id = "s3", categoryId = "c2", position = 0),
                subcategoryEntity(id = "s4", categoryId = "c1", position = 3, status = 0),
                subcategoryEntity(id = "s5", categoryId = "c1", position = 4, uid = "u2"),
            ),
        )

        assertEquals(setOf("s1", "s2", "s5"), db.subcategories().byCategory("c1").map { it.id }.toSet())
        assertEquals(listOf("s3", "s1", "s2", "s5"), db.subcategories().active().map { it.id })
        assertEquals(
            listOf("s3", "s1", "s2", "s5"),
            db.subcategories().observeActive().first().map { it.id },
        )

        assertTrue(db.subcategories().dirty().isNotEmpty())
        db.subcategories().markPushed("s1", "2026-10-10 10:00:00")
        assertEquals("2026-10-10 10:00:00", db.subcategories().maxDataUp("u1"))
        assertFalse(db.subcategories().dirty().any { it.id == "s1" })

        db.subcategories().clearForUser("u2")
        assertFalse(db.subcategories().active().any { it.id == "s5" })
        db.subcategories().clearForUser("u1")
        assertTrue(db.subcategories().active().isEmpty())
    }

    @Test
    fun `бюджеты и метки — выборка, push и очистка пользователя`() = runBlocking {
        db.budgets().upsert(
            listOf(
                budgetEntity(id = "b1", value = 300.0),
                budgetEntity(id = "b2", status = 0),
                budgetEntity(id = "b3", uid = "u2"),
            ),
        )
        assertEquals(listOf("b1", "b3"), db.budgets().active().map { it.id })
        assertEquals(300.0, db.budgets().active().first { it.id == "b1" }.value, DELTA)
        assertTrue(db.budgets().dirty().any { it.id == "b1" })
        db.budgets().markPushed("b1", "2026-10-10 10:00:00")
        assertEquals("2026-10-10 10:00:00", db.budgets().maxDataUp("u1"))
        db.budgets().clearForUser("u2")
        assertEquals(listOf("b1"), db.budgets().active().map { it.id })
        db.budgets().clearForUser("u1")
        assertTrue(db.budgets().active().isEmpty())

        db.tags().upsert(
            listOf(
                tagEntity(id = "tag1", name = "Дом"),
                tagEntity(id = "tag2", name = "работа", status = 0),
                tagEntity(id = "tag3", name = "Чужая", uid = "u2"),
            ),
        )
        assertEquals("Дом", db.tags().byId("tag1")?.name)
        assertEquals(listOf("tag1", "tag3"), db.tags().active().map { it.id })
        assertTrue(db.tags().dirty().any { it.id == "tag1" })
        db.tags().markPushed("tag1", "2026-10-10 10:00:00")
        assertEquals("2026-10-10 10:00:00", db.tags().maxDataUp("u1"))
        db.tags().clearForUser("u2")
        assertEquals(listOf("tag1"), db.tags().active().map { it.id })
        db.tags().clearForUser("u1")
        assertTrue(db.tags().active().isEmpty())
    }

    @Test
    fun `связи меток — активные имена, деактивация и push`() = runBlocking {
        db.tags().upsert(
            listOf(
                tagEntity(id = "tag1", name = "alpha"),
                tagEntity(id = "tag2", name = "Beta"),
                tagEntity(id = "tag3", name = "zeta", status = 0),
                tagEntity(id = "tag4", name = "other", uid = "u2"),
            ),
        )
        db.tagLinks().upsert(
            listOf(
                tagLinkEntity(id = "l1", operationId = "op1", tagId = "tag1"),
                tagLinkEntity(id = "l2", operationId = "op1", tagId = "tag2"),
                tagLinkEntity(id = "l3", operationId = "op1", tagId = "tag3"),
                tagLinkEntity(id = "l4", operationId = "op2", tagId = "tag2"),
                tagLinkEntity(id = "l5", operationId = "op2", tagId = "tag1", status = 0),
            ),
        )

        assertEquals(setOf("tag1", "tag2", "tag3"), db.tagLinks().tagIds("op1").toSet())
        val names = db.tagLinks().activeTagNames(listOf("op1", "op2"))
        assertEquals(listOf("op1" to "alpha", "op1" to "Beta", "op2" to "Beta"), names.map { it.operationId to it.name })
        assertTrue(db.tagLinks().activeTagNames(listOf("missing")).isEmpty())
        assertTrue(db.tagLinks().dirty().any { it.id == "l1" })

        db.tagLinks().deactivateForOperation("op1")
        assertTrue(db.tagLinks().tagIds("op1").isEmpty())
        val deactivated = db.tagLinks().dirty().filter { it.operationId == "op1" }
        assertTrue(deactivated.isNotEmpty())
        assertTrue(deactivated.all { it.status == 0 && it.dataUp == "" })

        db.tagLinks().markPushed("l4", "2026-10-10 10:00:00")
        assertEquals("2026-10-10 10:00:00", db.tagLinks().maxDataUp("u1"))
        db.tagLinks().clearForUser("u2")
        assertFalse(db.tagLinks().dirty().any { it.uid == "u2" })
        db.tagLinks().clearForUser("u1")
        assertTrue(db.tagLinks().dirty().isEmpty())
    }

    @Test
    fun `сборка AppDatabase открывает базу текущей версии`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("procoins_reborn.db")
        try {
            val built = AppDatabase.build(context)
            try {
                assertEquals(0, built.transactions().countActive())
            } finally {
                built.close()
            }
        } finally {
            context.deleteDatabase("procoins_reborn.db")
        }
    }

    @Test
    fun `миграции v1-v6 сохраняют строки и добавляют индексы и новые таблицы`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "migration-v1-v3.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val schema = JSONObject(schemaFile(1).readText()).getJSONObject("database")

        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                raw.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    raw.execSQL(
                        indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table),
                    )
                }
            }
            raw.execSQL(
                "INSERT INTO transactions (" +
                    "id,type,category_id,from_category_id,subcategory_id,value,value_currency," +
                    "currency,description,status,period,iteration,image_uri,data,time,data2," +
                    "child,id_split,data_up,uid) VALUES (" +
                    "'t1','purse','e1','a1','',100.0,100.0,'RUB','до миграции',1,7,'it'," +
                    "'img','2026-10-10','12:00:00','d2','ch','split','','u1')",
            )
            raw.version = 1
        } finally {
            raw.close()
        }

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*AppMigrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            val row = migrated.transactions().byId("t1")
            assertNotNull(row)
            assertEquals("до миграции", row!!.description)
            assertEquals(7, row.period)
            assertEquals("it", row.iteration)
            assertEquals("img", row.imageUri)
            assertEquals("d2", row.data2)
            assertEquals("ch", row.child)
            assertEquals("split", row.idSplit)
        } finally {
            migrated.close()
        }

        val check = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            val indexes = mutableSetOf<String>()
            check.rawQuery("SELECT name FROM sqlite_master WHERE type = 'index'", null).use { cursor ->
                while (cursor.moveToNext()) indexes += cursor.getString(0)
            }
            assertTrue(indexes.contains("index_transactions_status_data_time"))
            assertTrue(indexes.contains("index_transactions_id_split"))
            assertTrue(indexes.contains("index_investments_owner_status"))
            val tables = mutableSetOf<String>()
            check.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { cursor ->
                while (cursor.moveToNext()) tables += cursor.getString(0)
            }
            assertTrue(
                tables.containsAll(
                    setOf(
                        "securities", "quotes", "investments", "investment_sync_state",
                        "accounts", "icons",
                    ),
                ),
            )
            assertEquals(6, check.version)
        } finally {
            check.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun `миграция v5-v6 проставляет server_id существующим счетам и статьям`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "migration-v5-v6.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val schema = JSONObject(schemaFile(5).readText()).getJSONObject("database")

        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                raw.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    raw.execSQL(
                        indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table),
                    )
                }
            }
            raw.execSQL(
                "INSERT INTO accounts (" +
                    "id,name,kind,currency,opening_balance_minor,position,archived," +
                    "include_in_balance,show_in_report,icon_id,version,owner,deleted_at,dirty) VALUES (" +
                    "'acc-1','Карта','card','RUB',1000,1,0,1,1,'',1,'u1','',0)",
            )
            raw.execSQL(
                "INSERT INTO categories (" +
                    "id,type,icon,value,currency,status,name,color,color_false,phone,position," +
                    "show_in_report,subtype,value_limit,multicurrency,data_up,uid) VALUES (" +
                    "'cat-1','expense','',0.0,'RUB',1,'Еда','','','',1,1,'',0.0,'','','u1')",
            )
            raw.version = 5
        } finally {
            raw.close()
        }

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*AppMigrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            val account = migrated.accounts().byId("acc-1")
            assertNotNull(account)
            assertEquals("acc-1", account!!.serverId)
            val category = migrated.categories().dirty().firstOrNull { it.id == "cat-1" }
            assertNotNull(category)
            assertEquals("cat-1", category!!.serverId)
            assertTrue(migrated.categories().pendingSync().isEmpty())
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    private fun schemaFile(version: Int): File {
        val relative = "schemas/ru.procoins.reborn.data.local.db.AppDatabase/$version.json"
        return listOf(File(relative), File("app/$relative"), File("../app/$relative"))
            .firstOrNull { it.isFile }
            ?: error("Не найден экспортированный schema $version (cwd=${File(".").absolutePath})")
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
