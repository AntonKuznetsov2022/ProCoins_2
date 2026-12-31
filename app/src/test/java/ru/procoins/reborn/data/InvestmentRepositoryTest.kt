package ru.procoins.reborn.data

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
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.entity.InvestmentSyncStateEntity
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.AuthDto
import ru.procoins.reborn.data.remote.InvestmentDto
import ru.procoins.reborn.data.repository.AuthRepositoryImpl
import ru.procoins.reborn.data.repository.InvestmentRepositoryImpl
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSyncCursor
import ru.procoins.reborn.domain.model.Session

/** Личные инвестиции на общей сессии: owner из сессии, курсор, мягкое удаление и 401. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InvestmentRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var remote: FakeGopinkRemote
    private lateinit var sessions: FakeSessionRepository
    private lateinit var repository: InvestmentRepositoryImpl

    private val now = 1_800_000_000_000L

    @Before
    fun setUp() {
        db = roomDatabase()
        remote = FakeGopinkRemote()
        sessions = FakeSessionRepository(null)
        repository = InvestmentRepositoryImpl(
            database = db,
            api = remote,
            sessions = sessions,
            auth = AuthRepositoryImpl(remote, sessions, db, clock = { now }),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `create генерирует client_id и отправляет owner из общей сессии`() = runBlocking {
        setSession("owner-A")
        saveDraft(clientId = null)

        val local = db.investments().allForOwner("owner-A").single()
        assertTrue(local.clientId.isNotBlank())
        assertNull(local.serverId)
        assertTrue(local.dirty)
        assertEquals(listOf(local.clientId), repository.observeInvestments().first().map { it.clientId })

        remote.createHandler = { _, body -> echoCreated("srv-1", body) }
        val result = repository.sync()

        assertTrue(result is ApiResult.Ok)
        val body = remote.createBodies.single()
        assertEquals("owner-A", body.getString("owner"))
        assertEquals(local.clientId, body.getString("client_id"))
        assertEquals(1, body.getInt("STATUS"))
        val saved = db.investments().byClientId("owner-A", local.clientId)
        assertNotNull(saved)
        assertEquals("srv-1", saved?.serverId)
        assertFalse(saved?.dirty ?: true)
        assertEquals("2026-12-13 10:00:00.000Z", saved?.updated)
    }

    @Test
    fun `без общей сессии личные вызовы возвращают SessionExpired`() = runBlocking {
        val save = repository.save(draft(clientId = null))
        assertEquals(ApiResult.Failure(AppError.SessionExpired), save)
        assertEquals(ApiResult.Failure(AppError.SessionExpired), repository.delete("cid-1"))
        assertEquals(ApiResult.Failure(AppError.SessionExpired), repository.sync())
        assertTrue(repository.observeInvestments().first().isEmpty())
    }

    @Test
    fun `повторный create после обрыва находит запись по owner,client_id и делает PATCH`() = runBlocking {
        setSession("owner-1")
        saveDraft(clientId = "cid-1")
        remote.findHandler = { _, owner, clientId ->
            if (owner == "owner-1" && clientId == "cid-1") {
                investmentDto("srv-1", "cid-1", updated = "2026-12-13 10:00:00.000Z")
            } else {
                null
            }
        }
        remote.updateHandler = { _, serverId, body ->
            investmentDto(serverId, "cid-1", updated = "2026-12-13 10:00:01.000Z", status = body.getInt("STATUS"))
        }
        remote.createHandler = { _, _ -> error("create не должен вызываться") }

        assertTrue(repository.sync() is ApiResult.Ok)
        assertTrue(remote.createBodies.isEmpty())
        assertEquals(1, remote.updateRequests.size)
        assertEquals(Triple("token-owner-1", "owner-1", "cid-1"), remote.findRequests.single())
        val saved = db.investments().byClientId("owner-1", "cid-1")
        assertEquals("srv-1", saved?.serverId)
        assertFalse(saved?.dirty ?: true)
        assertEquals("2026-12-13 10:00:01.000Z", saved?.updated)

        assertTrue(repository.sync() is ApiResult.Ok)
        assertEquals(1, remote.updateRequests.size)
        assertTrue(remote.createBodies.isEmpty())
    }

    @Test
    fun `pull идёт по курсору, мягкое удаление уходит STATUS=0, а не owner`() = runBlocking {
        setSession("owner-1")
        var pull = 0
        remote.pullHandler = { _, _, _ ->
            pull++
            when (pull) {
                1 -> listOf(investmentDto("srv-1", "cid-1", updated = "2026-12-01 10:00:00.000Z"))
                2 -> listOf(investmentDto("srv-2", "cid-2", updated = "2026-12-01 10:00:00.000Z"))
                else -> emptyList()
            }
        }
        assertTrue(repository.sync() is ApiResult.Ok)
        assertTrue(repository.sync() is ApiResult.Ok)
        assertEquals(
            InvestmentSyncCursor("2026-12-01 10:00:00.000Z", "srv-1"),
            remote.pullCursors[1],
        )
        assertEquals(
            setOf("cid-1", "cid-2"),
            repository.observeInvestments().first().map { it.clientId }.toSet(),
        )

        assertTrue(repository.delete("cid-1") is ApiResult.Ok)
        assertEquals(
            setOf("cid-2"),
            repository.observeInvestments().first().map { it.clientId }.toSet(),
        )

        remote.updateHandler = { _, serverId, body ->
            investmentDto(serverId, "cid-1", updated = "2026-12-02 10:00:00.000Z", status = body.getInt("STATUS"))
        }
        remote.pullHandler = { _, _, _ -> emptyList() }
        assertTrue(repository.sync() is ApiResult.Ok)
        val update = remote.updateRequests.single()
        assertEquals("srv-1", update.first)
        assertEquals(0, update.second.getInt("STATUS"))
        assertFalse(update.second.has("owner"))
        val deleted = db.investments().byClientId("owner-1", "cid-1")
        assertEquals(0, deleted?.status)
        assertFalse(deleted?.dirty ?: true)
    }

    @Test
    fun `pull обновляет серверные строки и не отправляет грязные`() = runBlocking {
        setSession("owner-1")
        saveDraft(clientId = "cid-local")
        remote.pullHandler = { _, _, _ ->
            listOf(
                investmentDto("srv-remote", "cid-remote", updated = "2026-12-01 10:00:00.000Z"),
                investmentDto("srv-local", "cid-local", updated = "2026-12-01 10:00:00.000Z"),
            )
        }

        val result = repository.pull()

        assertEquals(ApiResult.Ok(1), result)
        assertTrue(remote.createBodies.isEmpty())
        assertTrue(remote.updateRequests.isEmpty())
        val local = db.investments().byClientId("owner-1", "cid-local")!!
        assertTrue(local.dirty)
        assertNull(local.serverId)
        assertEquals(
            "srv-remote",
            db.investments().byClientId("owner-1", "cid-remote")?.serverId,
        )
    }

    @Test
    fun `наблюдение идёт по владельцу из общей сессии`() = runBlocking {
        setSession("owner-A")
        saveDraft(clientId = "cid-a")
        db.investments().saveCursor(InvestmentSyncStateEntity("owner-A", "2026-12-01", "srv-a"))

        setSession("owner-B")
        saveDraft(clientId = "cid-b")

        assertEquals(listOf("cid-b"), repository.observeInvestments().first().map { it.clientId })
        assertEquals(listOf("cid-a"), db.investments().allForOwner("owner-A").map { it.clientId })
        assertEquals("srv-a", db.investments().cursor("owner-A")?.lastId)

        sessions.clearSession()
        assertTrue(repository.observeInvestments().first().isEmpty())
    }

    @Test
    fun `401 запускает общий refresh и повторяет запрос с новым токеном`() = runBlocking {
        setSession("owner-1", token = "token-old", expiresAt = now + 14L * 86_400_000L)
        val newToken = Fixtures.jwt(now / 1_000 + 14L * 86_400L, userId = "owner-1")
        remote.pullErrorOnce = ApiErrorException(AppError.SessionExpired)
        remote.refreshHandler = { oldToken ->
            assertEquals("token-old", oldToken)
            AuthDto(token = newToken, recordId = "owner-1", email = "owner-1@example.com")
        }
        remote.pullHandler = { token, _, _ ->
            if (token == newToken) {
                listOf(investmentDto("srv-1", "cid-1", updated = "2026-12-01 10:00:00.000Z"))
            } else {
                emptyList()
            }
        }

        assertTrue(repository.sync() is ApiResult.Ok)
        assertEquals(listOf("token-old"), remote.refreshTokens)
        assertEquals(newToken, sessions.currentSession()?.token)
        assertEquals("srv-1", db.investments().byClientId("owner-1", "cid-1")?.serverId)
    }

    @Test
    fun `неудачный refresh очищает общую сессию`() = runBlocking {
        setSession("owner-1")
        saveDraft(clientId = "cid-1")
        remote.findHandler = { _, _, _ -> throw ApiErrorException(AppError.SessionExpired) }
        remote.refreshHandler = { throw ApiErrorException(AppError.SessionExpired) }

        val result = repository.sync()

        assertTrue(result is ApiResult.Failure)
        assertEquals(AppError.SessionExpired, (result as ApiResult.Failure).error)
        assertNull(sessions.currentSession())
        assertTrue(repository.observeInvestments().first().isEmpty())
    }

    private suspend fun setSession(
        ownerId: String,
        token: String = "token-$ownerId",
        expiresAt: Long = Long.MAX_VALUE,
    ) {
        sessions.saveSession(
            Session(
                userId = ownerId,
                email = "$ownerId@example.com",
                token = token,
                expiresAt = expiresAt,
            )
        )
    }

    private fun draft(clientId: String?): InvestmentDraft = InvestmentDraft(
        clientId = clientId,
        type = "buy",
        security = "SBER",
        account = "Брокерский",
        qty = 10.0,
        price = 270.0,
        value = 2700.0,
        data = "2026-12-12",
        time = "14:30",
    )

    private suspend fun saveDraft(clientId: String?) {
        val result = repository.save(draft(clientId))
        assertTrue(result is ApiResult.Ok)
    }

    private fun echoCreated(id: String, body: JSONObject): InvestmentDto = InvestmentDto(
        id = id,
        owner = body.getString("owner"),
        clientId = body.getString("client_id"),
        type = body.getString("TYPE"),
        security = body.getString("SECURITY"),
        account = body.getString("ACCOUNT"),
        qty = body.getDouble("QTY"),
        price = body.getDouble("PRICE"),
        value = body.getDouble("VALUE"),
        data = body.getString("DATA"),
        time = body.getString("TIME"),
        status = body.getInt("STATUS"),
        updated = "2026-12-13 10:00:00.000Z",
    )

    private fun investmentDto(
        id: String,
        clientId: String,
        updated: String = "2026-12-01 10:00:00.000Z",
        status: Int = 1,
        owner: String = "owner-1",
    ): InvestmentDto = InvestmentDto(
        id = id,
        owner = owner,
        clientId = clientId,
        type = "buy",
        security = "SBER",
        account = "Брокерский",
        qty = 10.0,
        price = 270.0,
        value = 2700.0,
        data = "2026-12-12",
        time = "14:30",
        status = status,
        updated = updated,
    )
}
