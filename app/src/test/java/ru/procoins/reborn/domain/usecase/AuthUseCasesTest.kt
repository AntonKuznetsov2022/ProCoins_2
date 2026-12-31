package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.FakeAppLockRepository
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.ui.FakeAuthRepository

/** Вход, регистрация, проверка сессии, refresh и выход — на фейковом порту аутентификации. */
class AuthUseCasesTest {

    @Test
    fun `login обрезает email и читает подписку, сетевая ошибка подписки не валит вход`() =
        runBlocking {
            val auth = FakeAuthRepository(subscriptionResult = ApiResult.Failure(AppError.Network))
            val result = LoginUseCase(auth)("  user@example.com ", "secret")

            assertEquals(ApiResult.Ok(Unit), result)
            assertEquals(1, auth.logins)
            assertEquals(1, auth.subscriptions)
            assertEquals("user@example.com", auth.lastEmail)
            assertEquals("secret", auth.lastPassword)
        }

    @Test
    fun `login не читает подписку при ошибке и возвращает SessionExpired подписки`() =
        runBlocking {
            val bad = FakeAuthRepository(loginResult = ApiResult.Failure(AppError.InvalidCredentials))
            assertEquals(
                ApiResult.Failure(AppError.InvalidCredentials),
                LoginUseCase(bad)("user@example.com", "bad"),
            )
            assertEquals(0, bad.subscriptions)

            val expired = FakeAuthRepository(
                subscriptionResult = ApiResult.Failure(AppError.SessionExpired)
            )
            assertEquals(
                ApiResult.Failure(AppError.SessionExpired),
                LoginUseCase(expired)("user@example.com", "secret"),
            )
            assertEquals(1, expired.subscriptions)
        }

    @Test
    fun `register проверяет поля до сети и передаёт очищенные значения`() = runBlocking {
        val auth = FakeAuthRepository()
        val useCase = RegisterUseCase(auth)

        assertEquals(ApiResult.Failure(AppError.EmailRequired), useCase(" ", "12345678", "12345678", ""))
        assertEquals(
            ApiResult.Failure(AppError.PasswordTooShort),
            useCase("user@example.com", "123", "123", ""),
        )
        assertEquals(
            ApiResult.Failure(AppError.PasswordsMismatch),
            useCase("user@example.com", "12345678", "12345679", ""),
        )
        assertEquals(0, auth.registers)

        assertEquals(
            ApiResult.Ok(Unit),
            useCase(" user@example.com ", "12345678", "12345678", "  Антон "),
        )
        assertEquals(1, auth.registers)
        assertEquals("user@example.com", auth.lastEmail)
        assertEquals("Антон", auth.lastRegisterName)
        assertTrue(auth.subscriptions == 1)

        assertEquals(ApiResult.Ok(Unit), useCase("user@example.com", "12345678", "12345678", " "))
        assertNull(auth.lastRegisterName)
    }

    @Test
    fun `register при ошибке сервера не читает подписку`() = runBlocking {
        val auth = FakeAuthRepository(registerResult = ApiResult.Failure(AppError.EmailTaken))
        val result = RegisterUseCase(auth)("user@example.com", "12345678", "12345678", "")
        assertEquals(ApiResult.Failure(AppError.EmailTaken), result)
        assertEquals(0, auth.subscriptions)
    }

    @Test
    fun `register не валится из-за сетевой ошибки подписки, но отдаёт SessionExpired`() =
        runBlocking {
            val network = FakeAuthRepository(subscriptionResult = ApiResult.Failure(AppError.Network))
            assertEquals(
                ApiResult.Ok(Unit),
                RegisterUseCase(network)("user@example.com", "12345678", "12345678", ""),
            )
            val expired = FakeAuthRepository(
                subscriptionResult = ApiResult.Failure(AppError.SessionExpired)
            )
            assertEquals(
                ApiResult.Failure(AppError.SessionExpired),
                RegisterUseCase(expired)("user@example.com", "12345678", "12345678", ""),
            )
        }

    @Test
    fun `EnsureSession чистит истёкшую сессию без запроса`() = runBlocking {
        val sessions = FakeSessionRepository(
            Session("u1", "u@example.com", "token", expiresAt = 1_000L)
        )
        val auth = FakeAuthRepository()
        val useCase = EnsureSessionUseCase(
            sessions,
            RefreshTokenUseCase(auth),
            auth,
            clock = { 2_000L },
        )

        useCase()

        assertNull(sessions.currentSession())
        assertEquals(0, auth.refreshes)
        assertEquals(0, auth.subscriptions)
    }

    @Test
    fun `EnsureSession продлевает токен в последней половине срока`() = runBlocking {
        val now = 10_000_000_000L
        val remaining = Session.REFRESH_THRESHOLD_MS - 1
        val sessions = FakeSessionRepository(
            Session("u1", "u@example.com", "token", expiresAt = now + remaining)
        )
        val auth = FakeAuthRepository()
        val useCase = EnsureSessionUseCase(
            sessions,
            RefreshTokenUseCase(auth),
            auth,
            clock = { now },
        )

        useCase()

        assertEquals(1, auth.refreshes)
        assertEquals(1, auth.subscriptions)
        assertEquals(now + remaining, sessions.currentSession()?.expiresAt)
    }

    @Test
    fun `EnsureSession не продлевает свежий токен и ничего не делает без сессии`() = runBlocking {
        val now = 10_000_000_000L
        val sessions = FakeSessionRepository(
            Session(
                "u1",
                "u@example.com",
                "token",
                expiresAt = now + Session.REFRESH_THRESHOLD_MS,
            )
        )
        val auth = FakeAuthRepository()
        val useCase = EnsureSessionUseCase(
            sessions,
            RefreshTokenUseCase(auth),
            auth,
            clock = { now },
        )

        useCase()
        assertEquals(0, auth.refreshes)
        assertEquals(1, auth.subscriptions)

        sessions.clearSession()
        useCase()
        assertEquals(0, auth.refreshes)
        assertEquals(1, auth.subscriptions)
    }

    @Test
    fun `RefreshTokenUseCase делегирует refresh`() = runBlocking {
        val auth = FakeAuthRepository(refreshResult = ApiResult.Failure(AppError.Network))
        assertEquals(ApiResult.Failure(AppError.Network), RefreshTokenUseCase(auth)())
        assertEquals(1, auth.refreshes)
    }

    @Test
    fun `Logout выходит и выключает замок`() =
        runBlocking {
            val auth = FakeAuthRepository()
            val sessions = FakeSessionRepository()
            val lock = FakeAppLockRepository()
            lock.enable("1234", biometricEnabled = true)
            val useCase = LogoutUseCase(
                auth = auth,
                session = sessions,
                appLock = lock,
            )

            useCase()

            assertEquals(1, auth.logouts)
            assertFalse(lock.settings.first().hasPin)
        }
}
