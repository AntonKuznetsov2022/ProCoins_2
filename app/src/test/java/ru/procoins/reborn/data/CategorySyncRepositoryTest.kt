package ru.procoins.reborn.data

import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.AuthDto
import ru.procoins.reborn.data.remote.CategoryDto
import ru.procoins.reborn.data.repository.AuthRepositoryImpl
import ru.procoins.reborn.data.repository.CategorySyncRepositoryImpl
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.CategoryKind

/** Статьи tb_category: локальное создание и отправка накопленных строк при синхронизации. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CategorySyncRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var remote: FakeGopinkRemote
    private lateinit var sessions: FakeSessionRepository
    private lateinit var repository: CategorySyncRepositoryImpl

    @Before
    fun setUp() {
        db = roomDatabase()
        remote = FakeGopinkRemote()
        sessions = FakeSessionRepository()
        repository = CategorySyncRepositoryImpl(
            database = db,
            api = remote,
            sessions = sessions,
            auth = AuthRepositoryImpl(remote, sessions, db),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `создание статьи локальное — сервер не вызывается, строка ждёт синхронизации`() = runBlocking {
        db.categories().upsert(
            listOf(categoryEntity(id = "old", name = "Старая", position = 5)),
        )
        remote.createCategoryHandler = { _, _ -> error("createCategory не должен вызываться") }

        val result = repository.create(CategoryKind.Expense, "Продукты", "icon-1")

        assertTrue(result is ApiResult.Ok)
        assertTrue(remote.createCategoryBodies.isEmpty())
        val row = db.categories().pendingSync().single()
        assertEquals("Продукты", row.name)
        assertEquals("expense", row.type)
        assertEquals("icon-1", row.icon)
        assertEquals("RUB", row.currency)
        assertEquals(1, row.status)
        assertEquals("", row.color)
        assertEquals(1, row.showInReport)
        assertEquals(6, row.position)
        assertEquals("", row.dataUp)
        assertNull(row.serverId)
        assertEquals("u1", row.uid)
        assertTrue(row.id.isNotBlank())
        assertEquals("Старая", db.categories().active().first { it.id == "old" }.name)
    }

    @Test
    fun `доход получает локальный тип profit, без пустой иконки`() = runBlocking {
        val result = repository.create(CategoryKind.Income, "Премия", "")

        assertTrue(result is ApiResult.Ok)
        val row = db.categories().pendingSync().single()
        assertEquals("profit", row.type)
        assertEquals("Премия", row.name)
        assertEquals("", row.icon)
        assertTrue(remote.createCategoryBodies.isEmpty())
    }

    @Test
    fun `pushPending отправляет client_id, сохраняет серверный id и помечает строку чистой`() = runBlocking {
        repository.create(CategoryKind.Expense, "Продукты", "icon-1")
        val local = db.categories().pendingSync().single()
        remote.createCategoryHandler = { _, body ->
            echoCategory(body, id = "c1", updated = "u-1")
        }

        val result = repository.pushPending()

        assertEquals(ApiResult.Ok(1), result)
        val body = remote.createCategoryBodies.single()
        assertEquals(local.id, body.getString("client_id"))
        assertEquals("Продукты", body.getString("NAME"))
        assertEquals("expense", body.getString("KIND"))
        assertEquals("icon-1", body.getString("ICON"))
        assertEquals(1, body.getInt("POSITION"))
        assertFalse(body.getBoolean("ARCHIVED"))
        val row = db.categories().active().first { it.id == local.id }
        assertEquals("c1", row.serverId)
        assertEquals("u-1", row.dataUp)
        assertTrue(db.categories().pendingSync().isEmpty())

        assertEquals(ApiResult.Ok(0), repository.pushPending())
        assertEquals(1, remote.createCategoryBodies.size)
    }

    @Test
    fun `сетевая ошибка при push не теряет локальную строку`() = runBlocking {
        repository.create(CategoryKind.Expense, "Кафе", "icon-1")
        val local = db.categories().pendingSync().single()
        remote.createCategoryHandler = { _, _ -> throw IOException("нет сети") }

        val result = repository.pushPending()

        assertEquals(ApiResult.Failure(AppError.Network), result)
        val row = db.categories().active().first { it.id == local.id }
        assertNull(row.serverId)
        assertEquals("", row.dataUp)
        assertEquals(1, db.categories().pendingSync().size)
    }

    @Test
    fun `истёкшая сессия при push продлевается и запрос повторяется`() = runBlocking {
        repository.create(CategoryKind.Expense, "Аптека", "icon-1")
        val newToken = jwt()
        remote.refreshHandler = { AuthDto(token = newToken, recordId = "u1", email = "u@example.com") }
        var attempts = 0
        remote.createCategoryHandler = { token, body ->
            attempts++
            if (attempts == 1) {
                assertEquals("token", token)
                throw ApiErrorException(AppError.SessionExpired)
            }
            assertEquals(newToken, token)
            echoCategory(body, id = "c3", updated = "u-3")
        }

        val result = repository.pushPending()

        assertEquals(ApiResult.Ok(1), result)
        assertEquals(2, attempts)
        assertEquals(newToken, sessions.currentSession()?.token)
        assertTrue(db.categories().pendingSync().isEmpty())
        assertEquals("c3", db.categories().active().single().serverId)
    }

    @Test
    fun `pushPending находит уже созданную статью по client_id и не делает POST`() = runBlocking {
        repository.create(CategoryKind.Expense, "Продукты", "icon-1")
        val local = db.categories().pendingSync().single()
        remote.findCategoryHandler = { _, owner, clientId ->
            assertEquals("u1", owner)
            assertEquals(local.id, clientId)
            CategoryDto(
                id = "c-existing",
                name = "Продукты",
                kind = "expense",
                iconId = "icon-1",
                position = 1,
                archived = false,
                owner = "u1",
                updated = "u-existing",
                clientId = clientId,
            )
        }

        val result = repository.pushPending()

        assertEquals(ApiResult.Ok(1), result)
        assertTrue(remote.createCategoryBodies.isEmpty())
        val row = db.categories().active().first { it.id == local.id }
        assertEquals("c-existing", row.serverId)
        assertEquals("u-existing", row.dataUp)
        assertTrue(db.categories().pendingSync().isEmpty())
    }

    private fun echoCategory(body: org.json.JSONObject, id: String, updated: String) = CategoryDto(
        id = id,
        name = body.getString("NAME"),
        kind = body.getString("KIND"),
        iconId = body.optString("ICON"),
        position = body.getInt("POSITION"),
        archived = body.optBoolean("ARCHIVED", false),
        owner = "u1",
        updated = updated,
        clientId = body.optString("client_id"),
    )

    private fun jwt(expSeconds: Long = 4_000_000_000L): String {
        fun encode(value: String) = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray())
        return encode("{") + "." + encode("{\"exp\":$expSeconds}") + ".sig"
    }
}
