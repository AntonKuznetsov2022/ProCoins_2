package ru.procoins.reborn.data

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.entity.InvestmentEntity
import ru.procoins.reborn.data.local.entity.InvestmentSyncStateEntity
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.AuthDto
import ru.procoins.reborn.data.remote.SubscriptionDto
import ru.procoins.reborn.data.repository.AuthRepositoryImpl
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.Subscription
import ru.procoins.reborn.domain.model.SubscriptionStatus
import ru.procoins.reborn.domain.model.SubscriptionTier
import ru.procoins.reborn.domain.model.jwtExpiresAt

/** PocketBase-аутентификация: вход, регистрация, refresh, подписка, выход и очистка данных. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuthRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var store: FakeSessionRepository
    private lateinit var remote: FakeGopinkRemote

    private val now = 1_800_000_000_000L

    @Before
    fun setUp() {
        db = roomDatabase()
        store = FakeSessionRepository()
        remote = FakeGopinkRemote()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `login сохраняет PocketBase-сессию и чистит данные прежнего пользователя`() =
        runBlocking {
            db.categories().upsert(
                listOf(
                    categoryEntity(id = "old", uid = "old"),
                    categoryEntity(id = "other", uid = "other"),
                )
            )
            store.saveSession(Session("old", "old@example.com", "old-token", now))
            db.investments().upsert(investmentEntity("old", "cid-old"))
            db.investments().saveCursor(InvestmentSyncStateEntity("old", "2026-12-01", "srv-old"))
            remote.loginHandler = { email, _ ->
                AuthDto(token = token(14, "new"), recordId = "new", email = email)
            }
            val repo = repository()

            val result = repo.login("new@example.com", "secret")

            assertEquals(ApiResult.Ok(Unit), result)
            val session = store.currentSession()!!
            assertEquals("new", session.userId)
            assertEquals("new@example.com", session.email)
            assertEquals(token(14, "new"), session.token)
            assertEquals(jwtExpiresAt(session.token), session.expiresAt)
            assertTrue(db.categories().active().none { it.id == "old" })
            assertNotNull(db.categories().active().firstOrNull { it.id == "other" })
            assertTrue(db.investments().allForOwner("old").isEmpty())
            assertNull(db.investments().cursor("old"))
            assertEquals(listOf("new@example.com"), remote.authLogins)
        }

    @Test
    fun `login при ошибке не меняет прежнюю сессию`() = runBlocking {
        val previous = Session("u1", "u@example.com", token(14), now + 1_000)
        store.saveSession(previous)
        remote.loginHandler = { _, _ -> throw ApiErrorException(AppError.InvalidCredentials) }
        val repo = repository()

        assertEquals(
            ApiResult.Failure(AppError.InvalidCredentials),
            repo.login("u@example.com", "bad"),
        )
        assertEquals(previous, store.currentSession())

        remote.loginHandler = { _, _ -> throw IOException("offline") }
        assertEquals(ApiResult.Failure(AppError.Network), repo.login("u@example.com", "bad"))
        assertEquals(previous, store.currentSession())
    }

    @Test
    fun `login с токеном без срока не сохраняет сессию`() = runBlocking {
        store = FakeSessionRepository(null)
        remote.loginHandler = { _, _ -> AuthDto("bad-token", "u1", "u@example.com") }

        val result = repository().login("u@example.com", "secret")

        assertEquals(
            ApiResult.Failure(AppError.MalformedResponse("В токене нет срока")),
            result,
        )
        assertNull(store.currentSession())
    }

    @Test
    fun `register создаёт аккаунт, автоматически входит и сохраняет сессию`() = runBlocking {
        remote.loginHandler = { email, _ ->
            AuthDto(token = token(14, "new"), recordId = "new", email = email)
        }
        val repo = repository()

        val result = repo.register("new@example.com", "secret12", "secret12", "Антон")

        assertEquals(ApiResult.Ok(Unit), result)
        assertEquals(listOf("register", "login"), remote.calls)
        assertEquals(
            listOf("new@example.com", "secret12", "secret12", "Антон"),
            remote.registerCalls.single(),
        )
        assertEquals("new", store.currentSession()?.userId)
        assertEquals("new@example.com", store.currentSession()?.email)
    }

    @Test
    fun `ошибка регистрации не запускает вход и не меняет сессию`() = runBlocking {
        store.saveSession(Session("u1", "u@example.com", token(14), now + 1_000))
        remote.registerError = ApiErrorException(AppError.EmailTaken)
        val repo = repository()

        val result = repo.register("user@example.com", "secret12", "secret12", null)

        assertEquals(ApiResult.Failure(AppError.EmailTaken), result)
        assertEquals(listOf("register"), remote.calls)
        assertEquals("u1", store.currentSession()?.userId)
    }

    @Test
    fun `подписка читается и различает отсутствие записи от сетевой ошибки`() = runBlocking {
        store.saveSession(Session("u1", "u@example.com", token(14), now + 1_000))
        remote.subscription = SubscriptionDto("pro", "active", "2026-12-31 23:59:59.000Z")
        val repo = repository()

        assertEquals(ApiResult.Ok(Unit), repo.loadSubscription())
        assertEquals(
            Subscription(
                tier = SubscriptionTier.PRO,
                status = SubscriptionStatus.ACTIVE,
                paidUntil = Instant.parse("2026-12-31T23:59:59Z").toEpochMilli(),
            ),
            repo.subscription.first(),
        )
        assertEquals(listOf(token(14)), remote.subscriptionTokens)

        remote.subscription = null
        assertEquals(ApiResult.Ok(Unit), repo.loadSubscription())
        assertEquals(Subscription.free(), repo.subscription.first())

        remote.subscriptionError = IOException("offline")
        val failed = repository()
        assertEquals(ApiResult.Failure(AppError.Network), failed.loadSubscription())
        assertNull(failed.subscription.first())
        assertNotNull(store.currentSession())
    }

    @Test
    fun `401 при чтении подписки очищает сессию`() = runBlocking {
        store.saveSession(Session("u1", "u@example.com", token(14), now + 1_000))
        remote.subscriptionError = ApiErrorException(AppError.SessionExpired)
        val repo = repository()

        assertEquals(ApiResult.Failure(AppError.SessionExpired), repo.loadSubscription())

        assertNull(store.currentSession())
        assertNull(repo.subscription.first())
    }

    @Test
    fun `refresh обновляет токен и record, когда осталось меньше половины срока`() =
        runBlocking {
            val oldToken = token(1)
            store.saveSession(Session("u1", "old@example.com", oldToken, jwtExpiresAt(oldToken)!!))
            val newToken = token(14, "u1")
            remote.refreshHandler = { AuthDto(newToken, "u1", "new@example.com") }

            val result = repository().refresh()

            assertEquals(ApiResult.Ok(Unit), result)
            assertEquals(listOf(oldToken), remote.refreshTokens)
            assertEquals(newToken, store.currentSession()?.token)
            assertEquals("new@example.com", store.currentSession()?.email)
            assertEquals(jwtExpiresAt(newToken), store.currentSession()?.expiresAt)
        }

    @Test
    fun `refresh не ходит в сеть, пока срок больше половины`() = runBlocking {
        val token = token(14)
        store.saveSession(Session("u1", "u@example.com", token, jwtExpiresAt(token)!!))

        assertEquals(ApiResult.Ok(Unit), repository().refresh())

        assertTrue(remote.refreshTokens.isEmpty())
        assertEquals(token, store.currentSession()?.token)
    }

    @Test
    fun `refresh истёкшей сессии очищает её без сетевого запроса`() = runBlocking {
        val expired = token(-1)
        store.saveSession(Session("u1", "u@example.com", expired, jwtExpiresAt(expired)!!))

        assertEquals(ApiResult.Failure(AppError.SessionExpired), repository().refresh())

        assertNull(store.currentSession())
        assertTrue(remote.refreshTokens.isEmpty())
    }

    @Test
    fun `refresh single-flight — параллельные вызовы делают один запрос`() = runTest {
        val oldToken = token(1)
        store.saveSession(Session("u1", "u@example.com", oldToken, jwtExpiresAt(oldToken)!!))
        val newToken = token(14)
        remote.refreshHandler = {
            delay(10)
            AuthDto(newToken, "u1", "u@example.com")
        }
        val repo = repository()

        val first = async { repo.refresh() }
        val second = async { repo.refresh() }

        assertEquals(ApiResult.Ok(Unit), first.await())
        assertEquals(ApiResult.Ok(Unit), second.await())
        assertEquals(1, remote.refreshTokens.size)
        assertEquals(newToken, store.currentSession()?.token)
    }

    @Test
    fun `refreshAfterUnauthorized продлевает свежий токен после 401`() = runBlocking {
        val oldToken = token(14)
        val newToken = token(14, "u1").dropLast(1) + "x"
        store.saveSession(Session("u1", "u@example.com", oldToken, jwtExpiresAt(oldToken)!!))
        remote.refreshHandler = { AuthDto(newToken, "u1", "u@example.com") }
        val repo = repository()

        assertEquals(ApiResult.Ok(Unit), repo.refreshAfterUnauthorized())

        assertEquals(listOf(oldToken), remote.refreshTokens)
        assertEquals(newToken, store.currentSession()?.token)
        assertTrue(jwtExpiresAt(newToken)!! > now)
    }

    @Test
    fun `refresh 401 очищает сессию, сетевая ошибка оставляет`() = runBlocking {
        val oldToken = token(1)
        store.saveSession(Session("u1", "u@example.com", oldToken, jwtExpiresAt(oldToken)!!))
        remote.refreshHandler = { throw ApiErrorException(AppError.SessionExpired) }
        val repo = repository()

        assertEquals(ApiResult.Failure(AppError.SessionExpired), repo.refresh())
        assertNull(store.currentSession())

        store.saveSession(Session("u1", "u@example.com", oldToken, jwtExpiresAt(oldToken)!!))
        remote.refreshHandler = { throw IOException("offline") }
        assertEquals(ApiResult.Failure(AppError.Network), repo.refresh())
        assertNotNull(store.currentSession())
    }

    @Test
    fun `refresh без сессии возвращает SessionExpired`() = runBlocking {
        store = FakeSessionRepository(null)

        assertEquals(ApiResult.Failure(AppError.SessionExpired), repository().refresh())
        assertTrue(remote.refreshTokens.isEmpty())
    }

    @Test
    fun `logout удаляет локальные данные текущего пользователя и подписку`() = runBlocking {
        store.saveSession(Session("u1", "u@example.com", token(14), now + 1_000))
        db.categories().upsert(
            listOf(
                categoryEntity(id = "mine", uid = "u1"),
                categoryEntity(id = "other", uid = "u2"),
            )
        )
        db.investments().upsert(investmentEntity("u1", "cid-u1"))
        db.investments().upsert(investmentEntity("u2", "cid-u2"))
        db.investments().saveCursor(InvestmentSyncStateEntity("u1", "2026-12-01", "srv-u1"))
        remote.subscription = SubscriptionDto("free", "active", null)
        val repo = repository()
        assertEquals(ApiResult.Ok(Unit), repo.loadSubscription())
        assertNotNull(repo.subscription.first())

        repo.logout()

        assertNull(store.currentSession())
        assertNull(repo.subscription.first())
        assertTrue(db.categories().active().none { it.id == "mine" })
        assertNotNull(db.categories().active().firstOrNull { it.id == "other" })
        assertTrue(db.investments().allForOwner("u1").isEmpty())
        assertNull(db.investments().cursor("u1"))
        assertEquals(listOf("cid-u2"), db.investments().allForOwner("u2").map { it.clientId })
    }

    @Test
    fun `успешный вход и регистрация зовут onSignedIn, refresh и ошибка входа — нет`() =
        runBlocking {
            var signedIn = 0
            remote.loginHandler = { email, _ ->
                AuthDto(token = token(14, "new"), recordId = "new", email = email)
            }
            remote.refreshHandler = { AuthDto(token(14), "u1", "u@example.com") }
            val repo = repository(onSignedIn = { signedIn++ })

            assertEquals(ApiResult.Ok(Unit), repo.login("new@example.com", "secret"))
            assertEquals(1, signedIn)

            assertEquals(
                ApiResult.Ok(Unit),
                repo.register("new@example.com", "secret12", "secret12", null),
            )
            assertEquals(2, signedIn)

            val nearExpiry = token(1)
            store.saveSession(Session("u1", "u@example.com", nearExpiry, jwtExpiresAt(nearExpiry)!!))
            assertEquals(ApiResult.Ok(Unit), repo.refresh())
            assertEquals(2, signedIn)

            remote.loginHandler = { _, _ -> throw ApiErrorException(AppError.InvalidCredentials) }
            assertEquals(
                ApiResult.Failure(AppError.InvalidCredentials),
                repo.login("new@example.com", "bad"),
            )
            assertEquals(2, signedIn)
        }

    private fun repository(onSignedIn: () -> Unit = {}): AuthRepositoryImpl =
        AuthRepositoryImpl(
            remote,
            store,
            db,
            clock = { now },
            onSignedIn = onSignedIn,
        )

    private fun investmentEntity(owner: String, clientId: String): InvestmentEntity =
        InvestmentEntity(
            owner = owner,
            clientId = clientId,
            serverId = null,
            type = "buy",
            security = "SBER",
            account = "Брокерский",
            qty = 10.0,
            price = 270.0,
            value = 2700.0,
            data = "2026-12-12",
            time = "14:30",
            status = 1,
            updated = null,
            dirty = true,
        )

    private fun token(days: Long, userId: String = "u1"): String =
        Fixtures.jwt(now / 1_000 + days * 86_400L, userId = userId)
}
