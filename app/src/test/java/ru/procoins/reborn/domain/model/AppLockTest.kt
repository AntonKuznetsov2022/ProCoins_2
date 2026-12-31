package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class PinCodeTest {

    @Test
    fun `sanitize оставляет только цифры и обрезает до четырёх`() {
        assertEquals("1234", PinCode.sanitize("1a2 3-4"))
        assertEquals("1234", PinCode.sanitize("1234567890"))
        assertEquals("", PinCode.sanitize("код"))
    }

    @Test
    fun `isComplete принимает только ровно четыре цифры`() {
        assertFalse(PinCode.isComplete("123"))
        assertTrue(PinCode.isComplete("1234"))
        assertFalse(PinCode.isComplete("12345"))
        assertFalse(PinCode.isComplete("12a4"))
    }

    @Test
    fun `validate ловит короткий код и несовпадение`() {
        assertEquals(PinError.TooShort, PinCode.validate("12", "12"))
        assertEquals(PinError.Mismatch, PinCode.validate("1234", "1235"))
        assertNull(PinCode.validate("1234", "1234"))
    }
}

class PinHasherTest {

    private val iterations = 1_000

    @Test
    fun `один код и соль дают одинаковый хеш`() {
        val salt = PinHasher.newSalt()

        assertEquals(
            PinHasher.hash("1234", salt, iterations),
            PinHasher.hash("1234", salt, iterations),
        )
    }

    @Test
    fun `разные соли дают разные хеши`() {
        val first = PinHasher.hash("1234", PinHasher.newSalt(), iterations)
        val second = PinHasher.hash("1234", PinHasher.newSalt(), iterations)

        assertNotEquals(first, second)
    }

    @Test
    fun `matches подтверждает только верный код`() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("1234", salt, iterations)

        assertTrue(PinHasher.matches("1234", salt, hash, iterations))
        assertFalse(PinHasher.matches("4321", salt, hash, iterations))
    }

    @Test
    fun `битая соль не роняет проверку`() {
        assertFalse(PinHasher.matches("1234", "не-base64", "hash", iterations))
    }
}

class AppLockSessionTest {

    private val timeSource = TestTimeSource()
    private val session = AppLockSession(timeSource = timeSource, grace = GRACE)

    @Test
    fun `после запуска приложение заблокировано`() {
        assertFalse(session.unlocked.value)
    }

    @Test
    fun `короткий уход в фон не требует кода`() {
        session.unlock()

        session.onBackground()
        timeSource += GRACE - 1.milliseconds
        session.onForeground()

        assertTrue(session.unlocked.value)
    }

    @Test
    fun `долгий уход в фон блокирует снова`() {
        session.unlock()

        session.onBackground()
        timeSource += GRACE
        session.onForeground()

        assertFalse(session.unlocked.value)
    }

    @Test
    fun `возврат без ухода в фон не блокирует`() {
        session.unlock()

        session.onForeground()

        assertTrue(session.unlocked.value)
    }

    @Test
    fun `вход по паролю просит настроить код до конца сценария`() {
        assertFalse(session.setupRequested.value)

        session.requestSetup()
        assertTrue(session.setupRequested.value)

        session.finishSetup()
        assertFalse(session.setupRequested.value)
    }

    private companion object {
        val GRACE = 1.seconds
    }
}
