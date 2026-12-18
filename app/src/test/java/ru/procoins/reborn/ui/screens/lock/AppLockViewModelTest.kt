package ru.procoins.reborn.ui.screens.lock

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.domain.FakeAppLockRepository
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.AppLockSession
import ru.procoins.reborn.domain.model.PinHasher
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.repository.AutoSyncScheduler
import ru.procoins.reborn.domain.repository.BiometricStatus
import ru.procoins.reborn.domain.repository.SessionRepository
import ru.procoins.reborn.domain.repository.SyncRepository
import ru.procoins.reborn.domain.usecase.CheckBiometricAvailabilityUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.domain.usecase.LogoutUseCase
import ru.procoins.reborn.domain.usecase.ObserveAppLockUseCase
import ru.procoins.reborn.domain.usecase.PrepareAfterUnlockUseCase
import ru.procoins.reborn.domain.usecase.SyncOnEntryUseCase
import ru.procoins.reborn.domain.usecase.SynchronizeUseCase
import ru.procoins.reborn.domain.usecase.UnlockSessionUseCase
import ru.procoins.reborn.domain.usecase.VerifyPinUseCase
import ru.procoins.reborn.ui.components.UNLOCK_ANIMATION_MILLIS

/**
 * Экран блокировки: автоподстановка длины кода, проверка, попытки и пауза после промахов.
 * Вход (код или отпечаток) сначала готовит данные — снимок базы и синхронизацию — и только
 * потом снимает блокировку.
 *
 * Виртуальное время — `StandardTestDispatcher`, «настенное» — `FakeClock` в VM.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppLockViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `длина кода приходит из настроек`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope)
        advanceUntilIdle()

        assertEquals(4, harness.state().pinLength)
        assertEquals("", harness.state().entered)
    }

    @Test
    fun `доступность биометрии приходит из use case`() = runTest(dispatcher) {
        val available = Harness(pin = "1234", scope = backgroundScope, biometricAvailable = true)
        val unavailable = Harness(pin = "1234", scope = backgroundScope, biometricAvailable = false)

        advanceUntilIdle()

        assertTrue(available.state().biometricAvailable)
        assertFalse(unavailable.state().biometricAvailable)
    }

    @Test
    fun `верный код не разблокирует, пока данные не готовы`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope)
        advanceUntilIdle()
        harness.sync.hold()

        harness.digits("1234")
        runCurrent()
        harness.digits("1")

        assertTrue(harness.state().unlocking)
        assertEquals("", harness.state().entered)
        assertFalse(harness.session.unlocked.value)

        harness.sync.release()
        advanceUntilIdle()

        assertEquals(1, harness.snapshotLoads)
        assertTrue(harness.session.unlocked.value)
        assertFalse(harness.state().unlocking)
    }

    @Test
    fun `вход досматривает анимацию, даже когда данные готовы сразу`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope)
        advanceUntilIdle()

        harness.digits("1234")
        advanceTimeBy(UNLOCK_ANIMATION_MILLIS - 100L)

        // Данные уже готовы, но точки ещё сходятся: экран не отдаёт обзор раньше времени.
        assertTrue(harness.state().unlocking)
        assertFalse(harness.session.unlocked.value)

        advanceUntilIdle()

        assertTrue(harness.session.unlocked.value)
        assertFalse(harness.state().unlocking)
    }

    @Test
    fun `вход синхронизируется один раз за процесс`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope)
        advanceUntilIdle()

        harness.digits("1234")
        advanceUntilIdle()
        harness.viewModel.handleEvent(AppLockUiEvent.BiometricSucceeded)
        advanceUntilIdle()

        assertEquals(1, harness.sync.calls)
        assertTrue(harness.session.unlocked.value)
    }

    @Test
    fun `неверный код показывает остаток попыток и очищает ввод`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope)
        advanceUntilIdle()

        harness.digits("1111")
        advanceUntilIdle()

        assertFalse(harness.session.unlocked.value)
        assertEquals("", harness.state().entered)
        assertEquals(4, harness.state().attemptsLeft)
        assertNotNull(harness.state().error)
    }

    @Test
    fun `пять промахов включают паузу и блокируют ввод`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope)
        advanceUntilIdle()

        repeat(5) {
            harness.digits("1111")
            runCurrent()
        }

        assertTrue(harness.state().cooldownSeconds > 0)

        harness.digits("1")
        assertEquals("", harness.state().entered)
    }

    @Test
    fun `после паузы ввод снова работает`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope)
        advanceUntilIdle()
        repeat(5) {
            harness.digits("1111")
            runCurrent()
        }
        assertTrue(harness.state().cooldownSeconds > 0)

        advanceTimeBy(COOLDOWN_MILLIS + TICK_MILLIS)
        runCurrent()

        assertEquals(0, harness.state().cooldownSeconds)
        harness.digits("1234")
        advanceUntilIdle()
        assertTrue(harness.session.unlocked.value)
    }

    @Test
    fun `успешный отпечаток сначала готовит данные, потом разблокирует`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope, biometricAvailable = true)
        advanceUntilIdle()
        harness.sync.hold()

        harness.viewModel.handleEvent(AppLockUiEvent.BiometricSucceeded)
        runCurrent()

        assertTrue(harness.state().unlocking)
        assertFalse(harness.session.unlocked.value)

        harness.sync.release()
        advanceUntilIdle()

        assertTrue(harness.session.unlocked.value)
        assertFalse(harness.state().unlocking)
    }

    @Test
    fun `пока готовим данные, ввод игнорируется`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope, biometricAvailable = true)
        advanceUntilIdle()
        harness.sync.hold()

        harness.viewModel.handleEvent(AppLockUiEvent.BiometricSucceeded)
        runCurrent()
        harness.digits("1")

        assertEquals("", harness.state().entered)
        assertTrue(harness.state().unlocking)
    }

    @Test
    fun `отмена отпечатка не показывает ошибку`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope, biometricAvailable = true)
        advanceUntilIdle()

        harness.viewModel.handleEvent(AppLockUiEvent.BiometricFailed)
        assertNotNull(harness.state().error)
        assertFalse(harness.state().unlocking)

        harness.viewModel.handleEvent(AppLockUiEvent.BiometricCancelled)
        assertNull(harness.state().error)
        assertFalse(harness.session.unlocked.value)
    }

    @Test
    fun `забыли код завершает сеанс и стирает код`() = runTest(dispatcher) {
        val harness = Harness(pin = "1234", scope = backgroundScope)
        advanceUntilIdle()

        harness.viewModel.handleEvent(AppLockUiEvent.ForgotPin)
        advanceUntilIdle()

        assertTrue(harness.logout.sync.loggedOut)
        assertFalse(harness.appLock.current().hasPin)
    }

    private inner class Harness(
        pin: String,
        scope: CoroutineScope,
        biometricAvailable: Boolean = false,
    ) {
        val clock = FakeClock()
        val session = AppLockSession()
        val appLock = FakeAppLockRepository(
            AppLockSettings(
                enabled = true,
                pinHash = PinHasher.hash(pin, SALT, ITERATIONS),
                salt = SALT,
                pinLength = pin.length,
                iterations = ITERATIONS,
            )
        )
        val logout = FakeLogout()
        val sync = StubSync()
        var snapshotLoads = 0
            private set

        private val snapshotCache = LedgerSnapshotCache(
            load = {
                snapshotLoads++
                LedgerSnapshot(
                    transactions = emptyList(),
                    categories = emptyList(),
                    subcategories = emptyList(),
                    rates = mapOf("RUB" to 1.0),
                )
            },
            changes = emptyFlow(),
            scope = scope,
        )

        val viewModel = AppLockViewModel(
            observeAppLock = ObserveAppLockUseCase(appLock),
            verifyPin = VerifyPinUseCase(appLock),
            prepareAfterUnlock = PrepareAfterUnlockUseCase(
                syncOnEntry = SyncOnEntryUseCase(SynchronizeUseCase(sync)),
                snapshotCache = snapshotCache,
                scope = scope,
            ),
            unlockSession = UnlockSessionUseCase(session),
            logout = LogoutUseCase(logout.sync, logout.session, logout.scheduler, appLock),
            checkBiometricAvailability = CheckBiometricAvailabilityUseCase(
                { if (biometricAvailable) BiometricStatus.Available else BiometricStatus.NoHardware },
                dispatcher,
            ),
            now = { clock.now },
        )

        fun state(): AppLockUiState.Content = viewModel.uiState.value as AppLockUiState.Content

        fun digits(value: String) {
            value.forEach { viewModel.handleEvent(AppLockUiEvent.Digit(it.toString())) }
        }
    }

    private class FakeClock {
        var now = 0L
    }

    private class FakeLogout {
        val sync = StubSync()
        val session = StubSession()
        val scheduler = object : AutoSyncScheduler {
            override fun setEnabled(enabled: Boolean) = Unit
        }
    }

    private class StubSync : SyncRepository {
        var loggedOut = false
        var calls = 0
            private set
        private var gate: CompletableDeferred<Unit>? = null

        /** Держит синк открытым, пока тест не отпустит: проверяем состояние «готовим данные». */
        fun hold() {
            gate = CompletableDeferred()
        }

        fun release() {
            gate?.complete(Unit)
        }

        override suspend fun login(email: String, password: String): ApiResult<Unit> = ApiResult.Ok(Unit)

        override suspend fun sync(): ApiResult<SyncReport> {
            calls++
            gate?.await()
            return ApiResult.Ok(SyncReport(0, 0, 0, 0))
        }

        override suspend fun logout() {
            loggedOut = true
        }
    }

    private class StubSession : SessionRepository {
        private val sessionFlow = MutableStateFlow<Session?>(Session("u1", "s1", "", "a@b.c"))
        override val session: Flow<Session?> = sessionFlow
        override val lastSyncAt: Flow<Long?> = MutableStateFlow(null)
        override val autoSync: Flow<Boolean> = MutableStateFlow(true)
        override val themeMode: Flow<ThemeMode> = MutableStateFlow(ThemeMode.System)

        override suspend fun currentSession(): Session? = sessionFlow.value

        override suspend fun saveSession(session: Session) {
            sessionFlow.value = session
        }

        override suspend fun clearSession() {
            sessionFlow.value = null
        }

        override suspend fun markSynced(at: Long) = Unit

        override suspend fun setAutoSync(enabled: Boolean) = Unit

        override suspend fun setThemeMode(mode: ThemeMode) = Unit

        override suspend fun cachedRates(): Map<String, Double>? = null

        override suspend fun saveRates(rates: Map<String, Double>) = Unit
    }

    private companion object {
        const val SALT = "c2FsdA=="
        const val ITERATIONS = 1_000
        const val COOLDOWN_MILLIS = 30_000L
        const val TICK_MILLIS = 1_000L
    }
}
