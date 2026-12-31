package ru.procoins.reborn.domain.model

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures

/** Срок PocketBase-сессии из JWT exp, порог продления и правила регистрации. */
class SessionTest {

    @Test
    fun `сессия истекает по exp и просит продление только в последней половине срока`() {
        val threshold = Session.REFRESH_THRESHOLD_MS
        val atThreshold = Session(
            userId = "u1",
            email = "u@example.com",
            token = "token",
            expiresAt = threshold,
        )
        assertFalse(atThreshold.isExpired(0L))
        assertFalse(atThreshold.needsRefresh(0L))

        assertTrue(atThreshold.needsRefresh(1L))
        assertTrue(atThreshold.isExpired(threshold))
        assertFalse(atThreshold.needsRefresh(threshold))

        val fresh = atThreshold.copy(expiresAt = threshold + 1)
        assertFalse(fresh.needsRefresh(0L))
        assertFalse(fresh.isExpired(0L))
    }

    @Test
    fun `jwtExpiresAt читает exp в секундах и терпит только JWT`() {
        assertEquals(1_700_000_000_000L, jwtExpiresAt(Fixtures.jwt(1_700_000_000L)))

        assertNull(jwtExpiresAt("not-a-jwt"))
        assertNull(jwtExpiresAt("a.@@@@.c"))
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"id\":\"u1\"}".toByteArray())
        assertNull(jwtExpiresAt("header.$payload.signature"))
    }

    @Test
    fun `правила регистрации проверяют email, длину пароля и совпадение`() {
        assertEquals(AppError.EmailRequired, RegistrationRules.emailError("   "))
        assertNull(RegistrationRules.emailError("u@example.com"))
        assertEquals(AppError.PasswordTooShort, RegistrationRules.passwordError("1234567"))
        assertNull(RegistrationRules.passwordError("12345678"))
        assertEquals(AppError.PasswordsMismatch, RegistrationRules.confirmationError("12345678", "12345679"))
        assertNull(RegistrationRules.confirmationError("12345678", "12345678"))
        assertEquals(
            AppError.EmailRequired,
            RegistrationRules.firstError("", "123", "124"),
        )
        assertEquals(
            AppError.PasswordTooShort,
            RegistrationRules.firstError("u@example.com", "123", "124"),
        )
        assertEquals(
            AppError.PasswordsMismatch,
            RegistrationRules.firstError("u@example.com", "12345678", "124"),
        )
        assertNull(RegistrationRules.firstError("u@example.com", "12345678", "12345678"))
    }
}
