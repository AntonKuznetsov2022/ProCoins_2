package ru.procoins.reborn.data

import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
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
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.data.repository.SyncRepositoryImpl
import ru.procoins.reborn.data.sync.WorkManagerAutoSyncScheduler
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Session

/** Синхронизация поверх in-memory Room и фейкового HTTP: порядок push → pull и ошибки. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var store: FakeSessionRepository
    private lateinit var api: FakeRemoteApi
    private lateinit var repo: SyncRepositoryImpl

    @Before
    fun setUp() {
        db = roomDatabase()
        store = FakeSessionRepository()
        api = FakeRemoteApi()
        repo = SyncRepositoryImpl(db, api, store)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `sync отправляет все грязные таблицы до pull и обновляет data_up`() = runBlocking {
        db.categories().upsert(
            listOf(
                categoryEntity(id = "c1", position = 0),
                categoryEntity(id = "c2", dataUp = "2026-10-01 00:00:00"),
            ),
        )
        db.subcategories().upsert(listOf(subcategoryEntity(id = "s1")))
        db.budgets().upsert(listOf(budgetEntity(id = "b1")))
        db.transactions().upsert(
            listOf(
                txEntity(
                    id = "t1",
                    period = 4,
                    iteration = "it",
                    imageUri = "img",
                    data2 = "d2",
                    child = "ch",
                    idSplit = "split",
                ),
            ),
        )
        db.tags().upsert(listOf(tagEntity(id = "tag1", name = "Дом")))
        db.tagLinks().upsert(listOf(tagLinkEntity(id = "l1", operationId = "t1", tagId = "tag1")))
        store.rates = mapOf("USD" to 90.0)
        api.pushHandler = { _, items -> items.associate { it.getString("ID") to "2026-12-15 09:00:00" } }

        val result = repo.sync() as ApiResult.Ok

        assertEquals(6, result.value.pushed)
        assertEquals(0, result.value.pulled)
        assertEquals(0, result.value.warnings)
        assertTrue(result.value.at > 0)
        assertNotNull(store.markSyncedAt)
        assertEquals(
            listOf(
                "push:category.insert",
                "push:subcategory.insert",
                "push:budget.insert",
                "push:transaction.insert",
                "push:tags.insert",
                "push:tags_link.insert",
                "sync",
            ),
            api.calls,
        )
        val since = api.lastSince!!
        assertEquals("2026-12-15", since["category_data_up"])
        assertEquals("2026-12-15", since["subcategory_data_up"])
        assertEquals("2000-01-01", since["job_data_up"])
        assertEquals("RUB", api.lastSettings!!.getString("currency"))
        assertTrue(db.categories().dirty().isEmpty())
        assertTrue(db.subcategories().dirty().isEmpty())
        assertTrue(db.budgets().dirty().isEmpty())
        assertTrue(db.transactions().dirty().isEmpty())
        assertTrue(db.tags().dirty().isEmpty())
        assertTrue(db.tagLinks().dirty().isEmpty())
        val pushedTx = api.pushed["transaction.insert"]!!.single()
        assertEquals(4, pushedTx.getInt("PERIOD"))
        assertEquals("it", pushedTx.getString("ITERATION"))
        assertEquals("img", pushedTx.getString("IMAGE_URI"))
        assertEquals("d2", pushedTx.getString("DATA2"))
        assertEquals("ch", pushedTx.getString("CHILD"))
        assertEquals("split", pushedTx.getString("ID_SPLIT"))
    }

    @Test
    fun `ошибка push фиксируется предупреждением, а пропущенный DATA_UP берётся из времени сервера`() =
        runBlocking {
            db.categories().upsert(listOf(categoryEntity(id = "c1"), categoryEntity(id = "c2")))
            db.subcategories().upsert(listOf(subcategoryEntity(id = "s1")))
            store.rates = mapOf("USD" to 90.0)
            api.pushHandler = { tag, items ->
                when (tag) {
                    "category.insert" -> mapOf(items.first().getString("ID") to "2026-12-15 09:00:00")
                    else -> throw ApiErrorException(AppError.Server("bad"))
                }
            }

            val result = repo.sync() as ApiResult.Ok

            assertEquals(2, result.value.pushed)
            assertEquals(1, result.value.warnings)
            assertEquals(
                listOf("push:category.insert", "push:subcategory.insert", "sync"),
                api.calls,
            )
            val categories = db.categories().active().associateBy { it.id }
            assertEquals("2026-12-15 09:00:00", categories["c1"]!!.dataUp)
            val fallback = categories["c2"]!!.dataUp
            assertTrue(fallback.matches(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}""")))
            assertEquals("", db.subcategories().active().single().dataUp)
            assertNotNull(store.currentSession())
        }

    @Test
    fun `sync без сессии сразу возвращает SessionExpired, не вызывая сеть`() = runBlocking {
        store = FakeSessionRepository(null)
        repo = SyncRepositoryImpl(db, api, store)

        val result = repo.sync()

        assertEquals(ApiResult.Failure(AppError.SessionExpired), result)
        assertTrue(api.calls.isEmpty())
        assertNull(store.markSyncedAt)
    }

    @Test
    fun `ошибка pull даёт предупреждение, а истёкшая сессия очищает её`() = runBlocking {
        store.rates = mapOf("USD" to 90.0)
        api.syncHandler = { _, _ -> throw ApiErrorException(AppError.Server("boom")) }

        val soft = repo.sync() as ApiResult.Ok
        assertEquals(1, soft.value.warnings)
        assertEquals(0, soft.value.pulled)
        assertNotNull(store.currentSession())
        assertNotNull(store.markSyncedAt)

        store.markSyncedAt = null
        api.syncHandler = { _, _ -> throw ApiErrorException(AppError.SessionExpired) }
        val expired = repo.sync()
        assertEquals(ApiResult.Failure(AppError.SessionExpired), expired)
        assertNull(store.currentSession())
        assertNull(store.markSyncedAt)
    }

    @Test
    fun `истёкшая сессия на push очищает сессию и возвращает ошибку`() = runBlocking {
        db.categories().upsert(listOf(categoryEntity(id = "c1")))
        store.rates = mapOf("USD" to 90.0)
        api.pushHandler = { _, _ -> throw ApiErrorException(AppError.SessionExpired) }

        val result = repo.sync()

        assertEquals(ApiResult.Failure(AppError.SessionExpired), result)
        assertNull(store.currentSession())
        assertTrue(db.categories().dirty().isNotEmpty())
    }

    @Test
    fun `login сохраняет сессию, применяет payload и чистит данные прошлого uid`() = runBlocking {
        db.categories().upsert(
            listOf(
                categoryEntity(id = "old1", uid = "old"),
                categoryEntity(id = "u1row", uid = "u1"),
                categoryEntity(id = "u2row", uid = "u2"),
            ),
        )
        db.transactions().upsert(listOf(txEntity(id = "old-tx", uid = "old")))
        store = FakeSessionRepository(Session("old", "oldssid", "oldsspc", "old@example.com"))
        repo = SyncRepositoryImpl(db, api, store)
        var loginEmail = ""
        api.loginHandler = { email, _ ->
            loginEmail = email
            Session("u1", "newssid", "newsspc", email) to fullPayload()
        }

        val result = repo.login("user@example.com", "secret")

        assertEquals(ApiResult.Ok(Unit), result)
        assertEquals("user@example.com", loginEmail)
        assertEquals(Session("u1", "newssid", "newsspc", "user@example.com"), store.currentSession())
        assertNotNull(store.markSyncedAt)
        assertEquals(mapOf("USD" to 90.0), store.savedRates)
        assertEquals(listOf("login", "rates"), api.calls)
        assertTrue(db.categories().active().none { it.uid == "old" })
        assertNull(db.transactions().byId("old-tx"))
        assertTrue(db.categories().active().any { it.id == "u1row" })
        assertTrue(db.categories().active().any { it.id == "u2row" })
        val pulledTx = db.transactions().byId("new-tx")!!
        assertEquals("u1", pulledTx.uid)
        assertEquals(7, pulledTx.period)
        assertEquals("it", pulledTx.iteration)
        assertEquals("img", pulledTx.imageUri)
        assertEquals("d2", pulledTx.data2)
        assertEquals("ch", pulledTx.child)
        assertEquals("split", pulledTx.idSplit)
        assertEquals("other", db.transactions().byId("other-tx")!!.uid)
        assertEquals("Новая категория", db.categories().active().first { it.id == "new-cat" }.name)
        assertEquals("u1", db.subcategories().active().first { it.id == "new-sub" }.uid)
        assertEquals(1, db.budgets().active().size)
        assertEquals("Дом", db.tags().byId("new-tag")?.name)
        assertEquals(listOf("new-tag"), db.tagLinks().tagIds("new-tx"))
    }

    @Test
    fun `login тем же uid не удаляет локальные данные`() = runBlocking {
        db.categories().upsert(listOf(categoryEntity(id = "keep", uid = "u1")))
        store.rates = mapOf("USD" to 90.0)
        api.loginHandler = { email, _ ->
            Session("u1", "ssid", "sspc", email) to JSONObject()
        }

        assertEquals(ApiResult.Ok(Unit), repo.login("user@example.com", "secret"))
        assertNotNull(db.categories().active().firstOrNull { it.id == "keep" })
        assertNull(db.transactions().byId("missing"))
    }

    @Test
    fun `ошибка login не меняет сессию и не подменяет сессию новой`() = runBlocking {
        val before = store.currentSession()
        api.loginHandler = { _, _ -> throw ApiErrorException(AppError.Server("bad")) }

        val result = repo.login("user@example.com", "bad")

        assertEquals(ApiResult.Failure(AppError.Server("bad")), result)
        assertEquals(before, store.currentSession())
        assertEquals(listOf("login"), api.calls)
    }

    @Test
    fun `pull раскладывает все таблицы, заполняет пустой UID и пропускает не-объекты`() = runBlocking {
        db.categories().upsert(listOf(categoryEntity(id = "new-cat", name = "Старое", dataUp = "old")))
        store.rates = mapOf("USD" to 90.0)
        api.syncHandler = { _, _ -> fullPayload() }

        val result = repo.sync() as ApiResult.Ok

        assertEquals(7, result.value.pulled)
        val pulledCategory = db.categories().active().first { it.id == "new-cat" }
        assertEquals("Новая категория", pulledCategory.name)
        assertEquals("2026-12-15 10:00:00", pulledCategory.dataUp)
        assertEquals("u1", db.transactions().byId("new-tx")?.uid)
        assertEquals("other", db.transactions().byId("other-tx")?.uid)
        assertEquals("u1", db.subcategories().active().first { it.id == "new-sub" }.uid)
        assertEquals("u1", db.budgets().active().single().uid)
        assertEquals("u1", db.tags().byId("new-tag")?.uid)
        assertEquals("u1", db.tagLinks().dirty().single().uid)
    }

    @Test
    fun `logout удаляет локальные данные только текущего uid`() = runBlocking {
        db.categories().upsert(
            listOf(categoryEntity(id = "mine", uid = "u1"), categoryEntity(id = "other", uid = "u2")),
        )
        db.transactions().upsert(listOf(txEntity(id = "mine-tx", uid = "u1")))

        repo.logout()

        assertNull(store.currentSession())
        assertNull(db.categories().active().firstOrNull { it.id == "mine" })
        assertNull(db.transactions().byId("mine-tx"))
        assertNotNull(db.categories().active().firstOrNull { it.id == "other" })
    }

    @Test
    fun `logout без сессии просто очищает сессию`() = runBlocking {
        store = FakeSessionRepository(null)
        repo = SyncRepositoryImpl(db, api, store)

        repo.logout()

        assertNull(store.currentSession())
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun `курсы кэшируются, а их сбой не валит синхронизацию`() = runBlocking {
        store.rates = null
        api.ratesHandler = { mapOf("EUR" to 100.0) }

        assertTrue(repo.sync() is ApiResult.Ok)
        assertEquals(mapOf("EUR" to 100.0), store.savedRates)
        assertTrue(api.calls.contains("rates"))

        api.calls.clear()
        store.rates = null
        store.savedRates = null
        api.ratesHandler = { throw IOException("offline") }
        assertTrue(repo.sync() is ApiResult.Ok)
        assertNull(store.savedRates)
        assertTrue(api.calls.contains("rates"))
    }

    @Test
    fun `apiCall классифицирует исключения в доменные ошибки`() = runBlocking {
        assertEquals(ApiResult.Ok(1), apiCall { 1 })
        assertEquals(ApiResult.Failure(AppError.Network), apiCall<Int> { throw IOException("x") })
        assertEquals(
            ApiResult.Failure(AppError.MalformedResponse("bad")),
            apiCall<Int> { throw JSONException("bad") },
        )
        assertEquals(
            ApiResult.Failure(AppError.MalformedResponse("arg")),
            apiCall<Int> { throw IllegalArgumentException("arg") },
        )
        assertEquals(
            ApiResult.Failure(AppError.Server("s")),
            apiCall<Int> { throw ApiErrorException(AppError.Server("s")) },
        )
        val unexpected = apiCall<Int> { throw IllegalStateException("boom") } as ApiResult.Failure
        assertTrue(unexpected.error is AppError.Unexpected)
    }

    @Test
    fun `apiCall пробрасывает отмену`() = runBlocking {
        try {
            apiCall<Int> { throw CancellationException("stop") }
            error("Ожидалась CancellationException")
        } catch (e: CancellationException) {
            assertEquals("stop", e.message)
        }
    }

    @Test
    fun `отмена при обновлении курсов пробрасывается из sync`() = runBlocking {
        store.rates = null
        api.ratesHandler = { throw CancellationException("stop") }

        try {
            repo.sync()
            error("Ожидалась CancellationException")
        } catch (e: CancellationException) {
            assertEquals("stop", e.message)
        }
    }

    private fun fullPayload(): JSONObject {
        val transactions = JSONArray()
            .put(
                JSONObject()
                    .put("ID", "new-tx")
                    .put("TYPE", "purse")
                    .put("CATEGORY", "new-cat")
                    .put("FROMCATEGORY", "account")
                    .put("VALUE", 100.0)
                    .put("VALUE_CURRENCY", 100.0)
                    .put("CURRENCY", "RUB")
                    .put("DESCRIPTION", "покупка")
                    .put("STATUS", 1)
                    .put("PERIOD", 7)
                    .put("ITERATION", "it")
                    .put("IMAGE_URI", "img")
                    .put("DATA", "2026-10-10")
                    .put("TIME", "12:00:00")
                    .put("DATA2", "d2")
                    .put("CHILD", "ch")
                    .put("ID_SPLIT", "split")
                    .put("DATA_UP", "2026-12-15 10:00:00"),
            )
            .put(
                JSONObject()
                    .put("ID", "other-tx")
                    .put("UID", "other")
                    .put("TYPE", "purse")
                    .put("VALUE", 10.0)
                    .put("VALUE_CURRENCY", 10.0)
                    .put("DATA", "2026-10-11")
                    .put("DATA_UP", "2026-12-15 10:00:00"),
            )
            .put(JSONObject.NULL)
            .put("skip")

        return JSONObject()
            .put("transaction", transactions)
            .put(
                "category",
                JSONArray().put(
                    JSONObject()
                        .put("ID", "new-cat")
                        .put("UID", "u1")
                        .put("TYPE", "expense")
                        .put("NAME", "Новая категория")
                        .put("CURRENCY", "RUB")
                        .put("STATUS", 1)
                        .put("DATA_UP", "2026-12-15 10:00:00"),
                ),
            )
            .put(
                "subcategory",
                JSONArray().put(
                    JSONObject()
                        .put("ID", "new-sub")
                        .put("NAME", "Кофе")
                        .put("CATEGORY_ID", "new-cat")
                        .put("STATUS", 1)
                        .put("DATA_UP", "2026-12-15 10:00:00"),
                ),
            )
            .put(
                "budget",
                JSONArray().put(
                    JSONObject()
                        .put("ID", "new-budget")
                        .put("ID_CATEGORY", "new-cat")
                        .put("VALUE", 500.0)
                        .put("DATE", "2026-10-01")
                        .put("STATUS", 1)
                        .put("DATA_UP", "2026-12-15 10:00:00"),
                ),
            )
            .put(
                "tags",
                JSONArray().put(
                    JSONObject()
                        .put("ID", "new-tag")
                        .put("NAME", "Дом")
                        .put("STATUS", 1)
                        .put("DATA_UP", "2026-12-15 10:00:00"),
                ),
            )
            .put(
                "tags_link",
                JSONArray().put(
                    JSONObject()
                        .put("ID", "new-link")
                        .put("ID_OPERATION", "new-tx")
                        .put("ID_TAG", "new-tag")
                        .put("STATUS", 1),
                ),
            )
    }
}

/** Планировщик периодической синхронизации: уникальная работа включается и снимается. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncSchedulerTest {

    @Test
    fun `планировщик включает уникальную периодическую работу и отменяет её`() {
        val context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val scheduler = WorkManagerAutoSyncScheduler(context)

        scheduler.setEnabled(true)
        scheduler.setEnabled(true)
        val enabled = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork("procoins-periodic-sync")
            .get()
        assertEquals(1, enabled.size)
        assertEquals(WorkInfo.State.ENQUEUED, enabled.single().state)

        scheduler.setEnabled(false)
        val cancelled = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork("procoins-periodic-sync")
            .get()
        assertEquals(1, cancelled.size)
        assertEquals(WorkInfo.State.CANCELLED, cancelled.single().state)
    }
}
