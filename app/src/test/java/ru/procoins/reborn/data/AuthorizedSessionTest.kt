package ru.procoins.reborn.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.repository.AuthorizedSession
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.Subscription
import ru.procoins.reborn.domain.repository.AuthRepository

/** Повтор запроса после продления сессии: общий хелпер репозиториев. */
class AuthorizedSessionTest {

    @Test
    fun `без сессии запрос не уходит и возвращается SessionExpired`() {
        val sessions = FakeSessionRepository(initial = null)
        val auth = FakeAuth()
        val helper = AuthorizedSession(sessions, auth)

        val error = assertThrows(ApiErrorException::class.java) {
            runBlocking { helper.withSession { it.token } }
        }

        assertEquals(AppError.SessionExpired, error.error)
        assertEquals(0, auth.refreshes)
    }

    @Test
    fun `успешный запрос получает текущую сессию`() = runBlocking {
        val helper = AuthorizedSession(FakeSessionRepository(session("old")), FakeAuth())

        assertEquals("old", helper.withSession { it.token })
    }

    @Test
    fun `истёкшая сессия продлевается и запрос повторяется`() = runBlocking {
        val sessions = FakeSessionRepository(session("old"))
        val auth = FakeAuth(onRefresh = { sessions.saveSession(session("new")) })
        var calls = 0
        val helper = AuthorizedSession(sessions, auth)

        val result = helper.withSession { current ->
            calls++
            if (current.token == "old") throw ApiErrorException(AppError.SessionExpired)
            current.token
        }

        assertEquals("new", result)
        assertEquals(2, calls)
        assertEquals(1, auth.refreshes)
    }

    @Test
    fun `чужая ошибка пробрасывается без продления`() {
        val auth = FakeAuth()
        val helper = AuthorizedSession(FakeSessionRepository(session("old")), auth)

        val error = assertThrows(ApiErrorException::class.java) {
            runBlocking {
                helper.withSession { throw ApiErrorException(AppError.Conflict) }
            }
        }

        assertEquals(AppError.Conflict, error.error)
        assertEquals(0, auth.refreshes)
    }

    @Test
    fun `сбой продления возвращает ошибку продления`() {
        val auth = FakeAuth(refreshResult = ApiResult.Failure(AppError.Network))
        val helper = AuthorizedSession(FakeSessionRepository(session("old")), auth)

        val error = assertThrows(ApiErrorException::class.java) {
            runBlocking {
                helper.withSession { throw ApiErrorException(AppError.SessionExpired) }
            }
        }

        assertEquals(AppError.Network, error.error)
        assertEquals(1, auth.refreshes)
    }

    @Test
    fun `пропавшая после продления сессия даёт SessionExpired`() {
        val sessions = FakeSessionRepository(session("old"))
        val auth = FakeAuth(onRefresh = { sessions.clearSession() })
        val helper = AuthorizedSession(sessions, auth)

        val error = assertThrows(ApiErrorException::class.java) {
            runBlocking {
                helper.withSession { throw ApiErrorException(AppError.SessionExpired) }
            }
        }

        assertEquals(AppError.SessionExpired, error.error)
    }

    private fun session(token: String) = Session(
        userId = "u1",
        email = "u@example.com",
        token = token,
        expiresAt = Long.MAX_VALUE,
    )

    private class FakeAuth(
        private val refreshResult: ApiResult<Unit> = ApiResult.Ok(Unit),
        private val onRefresh: suspend () -> Unit = {},
    ) : AuthRepository {

        var refreshes = 0

        override val subscription: Flow<Subscription?> = emptyFlow()

        override suspend fun register(
            email: String,
            password: String,
            passwordConfirm: String,
            name: String?,
        ): ApiResult<Unit> = error("register не используется")

        override suspend fun login(email: String, password: String): ApiResult<Unit> =
            error("login не используется")

        override suspend fun refresh(): ApiResult<Unit> = error("refresh не используется")

        override suspend fun refreshAfterUnauthorized(): ApiResult<Unit> {
            refreshes++
            onRefresh()
            return refreshResult
        }

        override suspend fun loadSubscription(): ApiResult<Unit> =
            error("loadSubscription не используется")

        override suspend fun logout() = Unit
    }
}
