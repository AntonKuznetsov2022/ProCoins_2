package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.TestTimeSource
import ru.procoins.reborn.domain.FakeAppLockRepository
import ru.procoins.reborn.domain.model.AppLockResult
import ru.procoins.reborn.domain.model.AppLockSession
import ru.procoins.reborn.domain.model.PinError
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.BiometricStatus

class AppLockUseCasesTest {

    private val repository = FakeAppLockRepository()
    private val timeSource = TestTimeSource()
    private val session = AppLockSession(timeSource = timeSource, grace = AppLockSession.GRACE)
    private val enable = EnableAppLockUseCase(repository, session)
    private val verify = VerifyPinUseCase(repository)
    private val disable = DisableAppLockUseCase(repository, session)
    private val setBiometric = SetBiometricUseCase(repository)

    /** Замок по продакшен-пути: уход в фон дольше grace-периода. */
    private fun lockSession() {
        session.onBackground()
        timeSource += AppLockSession.GRACE
        session.onForeground()
    }

    @Test
    fun `код включается и сразу разблокирует текущий процесс`() = runTest {
        val result = enable("1234", "1234")

        assertEquals(AppLockResult.Ok, result)
        val settings = repository.settings.first()
        assertTrue(settings.hasPin)
        assertEquals(4, settings.pinLength)
        assertTrue(session.unlocked.value)
    }

    @Test
    fun `процесс разблокирован к моменту записи кода`() = runTest {
        // Иначе корневой экран успевает увидеть `hasPin = true` при заблокированной сессии
        // и показывает замок сразу после создания кода, сбрасывая навигацию.
        val unlockedWhileWriting = mutableListOf<Boolean>()
        val recording = object : AppLockRepository by repository {
            override suspend fun enable(pin: String, biometricEnabled: Boolean) {
                unlockedWhileWriting += session.unlocked.value
                repository.enable(pin, biometricEnabled)
            }
        }

        EnableAppLockUseCase(recording, session)("1234", "1234")

        assertEquals(listOf(true), unlockedWhileWriting)
    }

    @Test
    fun `короткий код не включается`() = runTest {
        val result = enable("12", "12")

        assertEquals(AppLockResult.Invalid(PinError.TooShort), result)
        assertFalse(repository.current().enabled)
    }

    @Test
    fun `несовпадающие коды не включаются`() = runTest {
        val result = enable("1234", "1235")

        assertEquals(AppLockResult.Invalid(PinError.Mismatch), result)
        assertFalse(repository.current().hasPin)
    }

    @Test
    fun `верный код подтверждает вход, но сессию не разблокирует`() = runTest {
        enable("5678", "5678")
        lockSession()

        val result = verify("5678")

        assertEquals(AppLockResult.Ok, result)
        assertFalse(session.unlocked.value)
    }

    @Test
    fun `флаг сессии снимает только явная разблокировка`() = runTest {
        enable("5678", "5678")
        lockSession()

        UnlockSessionUseCase(session)()

        assertTrue(session.unlocked.value)
    }

    @Test
    fun `неверный код оставляет приложение заблокированным`() = runTest {
        enable("5678", "5678")
        lockSession()

        val result = verify("1111")

        assertEquals(AppLockResult.Invalid(PinError.Wrong), result)
        assertFalse(session.unlocked.value)
    }

    @Test
    fun `неполный код не проверяется по хешу`() = runTest {
        enable("5678", "5678")
        lockSession()

        val result = verify("56")

        assertEquals(AppLockResult.Invalid(PinError.TooShort), result)
        assertFalse(session.unlocked.value)
    }

    @Test
    fun `отключение замка разблокирует и стирает код`() = runTest {
        enable("5678", "5678")
        lockSession()

        disable()

        assertFalse(repository.current().hasPin)
        assertTrue(session.unlocked.value)
    }

    @Test
    fun `биометрия переключается отдельно от кода`() = runTest {
        enable("1234", "1234", biometricEnabled = false)
        assertFalse(repository.current().biometricEnabled)

        setBiometric(true)

        assertTrue(repository.current().biometricEnabled)
        assertTrue(repository.current().hasPin)
    }

    @Test
    fun `пять цифр больше не принимаются`() = runTest {
        assertEquals(AppLockResult.Invalid(PinError.TooShort), enable("12345", "12345"))
        assertFalse(repository.current().hasPin)
    }

    @Test
    fun `биометрия доступна только при настроенном сканере`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        fun check(status: BiometricStatus) =
            CheckBiometricAvailabilityUseCase({ status }, dispatcher)

        assertTrue(check(BiometricStatus.Available)())
        assertFalse(check(BiometricStatus.NoHardware)())
        assertFalse(check(BiometricStatus.NotEnrolled)())
        assertFalse(check(BiometricStatus.Unavailable)())
    }
}
