package ru.procoins.reborn.ui.screens.settings

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.FakeAppLockRepository
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.AppLockSession
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.repository.AutoSyncScheduler
import ru.procoins.reborn.domain.repository.BiometricStatus
import ru.procoins.reborn.domain.repository.CsvExporter
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository
import ru.procoins.reborn.domain.usecase.CheckBiometricAvailabilityUseCase
import ru.procoins.reborn.domain.usecase.CountTransactionsUseCase
import ru.procoins.reborn.domain.usecase.DisableAppLockUseCase
import ru.procoins.reborn.domain.usecase.ExportCsvUseCase
import ru.procoins.reborn.domain.usecase.LogoutUseCase
import ru.procoins.reborn.domain.usecase.ObserveAppLockUseCase
import ru.procoins.reborn.domain.usecase.ObserveAutoSyncUseCase
import ru.procoins.reborn.domain.usecase.ObserveEmailUseCase
import ru.procoins.reborn.domain.usecase.ObserveLastSyncUseCase
import ru.procoins.reborn.domain.usecase.ObserveReceiptQuotaUseCase
import ru.procoins.reborn.domain.usecase.ObserveThemeModeUseCase
import ru.procoins.reborn.domain.usecase.SetAutoSyncUseCase
import ru.procoins.reborn.domain.usecase.SetBiometricUseCase
import ru.procoins.reborn.domain.usecase.SetThemeModeUseCase
import ru.procoins.reborn.domain.usecase.SynchronizeUseCase
import ru.procoins.reborn.ui.FakeSyncRepository
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText
import java.io.File
import java.time.Instant

/** Настройки: сборка состояния из потоков, busy-операции, экспорт, выход, замок и биометрия. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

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
    fun `до сборки данных состояние Loading`() = runTest(dispatcher) {
        assertEquals(SettingsUiState.Loading, Harness().viewModel.uiState.value)
    }

    @Test
    fun `собирает Content из потоков сессии, замка, квоты и счетчика`() = runTest(dispatcher) {
        val harness = Harness(
            initialAppLock = enabledLock().copy(biometricEnabled = true),
            initialQuota = quotaOf(used = 3),
        )

        val state = awaitContent(harness) { it.biometricAvailable }

        assertEquals("user@example.com", state.email)
        assertTrue(state.autoSync)
        assertNull(state.lastSyncAt)
        assertEquals(2, state.localOperations)
        assertFalse(state.busy)
        assertTrue(state.appLockEnabled)
        assertTrue(state.biometricEnabled)
        assertTrue(state.biometricAvailable)
        assertEquals(3, state.receiptQuota.used)
        assertEquals(ThemeMode.System, state.themeMode)
    }

    @Test
    fun `пустая сессия дает пустую почту`() = runTest(dispatcher) {
        val harness = Harness(initialSession = null)

        val state = awaitContent(harness)

        assertEquals("", state.email)
        assertFalse(state.appLockEnabled)
    }

    @Test
    fun `изменения сессии, замка, темы и квоты обновляют Content`() = runTest(dispatcher) {
        val harness = Harness(initialAppLock = enabledLock(), initialQuota = quotaOf(used = 3))
        awaitContent(harness)

        harness.session.saveSession(Session("u1", "s1", "p1", "new@example.com"))
        harness.session.setAutoSync(false)
        harness.session.markSynced(123L)
        harness.session.setThemeMode(ThemeMode.Dark)
        harness.lock.disable()
        harness.quota.state.value = quotaOf(used = 5)

        val state = awaitContent(harness) {
            it.email == "new@example.com" &&
                !it.autoSync &&
                it.lastSyncAt == 123L &&
                it.themeMode == ThemeMode.Dark &&
                !it.appLockEnabled &&
                it.receiptQuota.used == 5
        }

        assertEquals("new@example.com", state.email)
        assertFalse(state.autoSync)
        assertEquals(123L, state.lastSyncAt)
        assertEquals(ThemeMode.Dark, state.themeMode)
        assertFalse(state.appLockEnabled)
        assertFalse(state.biometricEnabled)
        assertEquals(5, state.receiptQuota.used)
    }

    @Test
    fun `переключение автосинхронизации и темы пишет в репозиторий`() = runTest(dispatcher) {
        val harness = Harness()
        awaitContent(harness)

        harness.viewModel.handleEvent(SettingsUiEvent.AutoSyncChanged(false))
        harness.viewModel.handleEvent(SettingsUiEvent.ThemeModeChanged(ThemeMode.Dark))
        advanceUntilIdle()

        assertFalse(harness.session.autoSync.first())
        assertEquals(false, harness.scheduler.enabled)
        assertEquals(ThemeMode.Dark, harness.session.themeMode.first())
        val state = awaitContent(harness) { it.themeMode == ThemeMode.Dark && !it.autoSync }
        assertFalse(state.autoSync)
    }

    @Test
    fun `SyncNow блокирует повтор, синхронизирует и обновляет счетчик`() = runTest(dispatcher) {
        val harness = Harness()
        awaitContent(harness)
        val effects = effects(harness, count = 1)
        harness.ledger.softDelete("t1")

        harness.viewModel.handleEvent(SettingsUiEvent.SyncNow)
        assertTrue((harness.viewModel.uiState.value as SettingsUiState.Content).busy)
        harness.viewModel.handleEvent(SettingsUiEvent.SyncNow)
        advanceUntilIdle()

        val state = awaitContent(harness) { !it.busy && it.localOperations == 1 }
        assertEquals(1, harness.sync.syncs)
        assertFalse(state.busy)
        assertEquals(1, state.localOperations)
        assertEquals(
            listOf<SettingsUiEffect>(SettingsUiEffect.ShowMessage(SyncReport(0, 0, 0, 0L).toUiText())),
            effects.await(),
        )
    }

    @Test
    fun `SyncNow при ошибке показывает текст ошибки и снимает busy`() = runTest(dispatcher) {
        val harness = Harness()
        harness.sync.syncResult = ApiResult.Failure(AppError.Network)
        awaitContent(harness)
        val effects = effects(harness, count = 1)

        harness.viewModel.handleEvent(SettingsUiEvent.SyncNow)
        advanceUntilIdle()

        val state = awaitContent(harness) { !it.busy }
        assertFalse(state.busy)
        assertEquals(1, harness.sync.syncs)
        assertEquals(
            listOf<SettingsUiEffect>(
                SettingsUiEffect.ShowMessage(UiText.Res(R.string.error_network)),
            ),
            effects.await(),
        )
    }

    @Test
    fun `SyncNow до Content синхронизирует и не ломает состояние`() = runTest(dispatcher) {
        val harness = Harness()

        harness.viewModel.handleEvent(SettingsUiEvent.SyncNow)
        advanceUntilIdle()

        assertEquals(1, harness.sync.syncs)
        val state = awaitContent(harness)
        assertFalse(state.busy)
    }

    @Test
    fun `успешный экспорт отдает файл и сообщение о готовности`() = runTest(dispatcher) {
        val file = File("operations.csv")
        val harness = Harness(exportFile = file)
        awaitContent(harness)
        val effects = effects(harness, count = 2)

        harness.viewModel.handleEvent(SettingsUiEvent.ExportCsv)
        assertTrue((harness.viewModel.uiState.value as SettingsUiState.Content).busy)
        harness.viewModel.handleEvent(SettingsUiEvent.ExportCsv)
        advanceUntilIdle()

        val state = awaitContent(harness) { !it.busy }
        assertFalse(state.busy)
        assertEquals(1, harness.exporter.calls)
        assertEquals(
            listOf<SettingsUiEffect>(
                SettingsUiEffect.ShareFile(file),
                SettingsUiEffect.ShowMessage(UiText.Res(R.string.settings_csv_ready)),
            ),
            effects.await(),
        )
    }

    @Test
    fun `сбой экспорта показывает ошибку без файла`() = runTest(dispatcher) {
        val harness = Harness(exportFailure = true)
        awaitContent(harness)
        val effects = effects(harness, count = 1)

        harness.viewModel.handleEvent(SettingsUiEvent.ExportCsv)
        advanceUntilIdle()

        val state = awaitContent(harness) { !it.busy }
        assertFalse(state.busy)
        assertEquals(1, harness.exporter.calls)
        assertEquals(
            listOf<SettingsUiEffect>(
                SettingsUiEffect.ShowMessage(UiText.Res(R.string.error_export)),
            ),
            effects.await(),
        )
    }

    @Test
    fun `Logout выходит из аккаунта и выключает автосинк, планировщик и замок`() =
        runTest(dispatcher) {
            val harness = Harness(initialAppLock = enabledLock())
            awaitContent(harness)

            harness.viewModel.handleEvent(SettingsUiEvent.Logout)
            advanceUntilIdle()

            assertEquals(1, harness.sync.logouts)
            assertFalse(harness.session.autoSync.first())
            assertEquals(false, harness.scheduler.enabled)
            assertFalse(harness.lock.current().hasPin)
        }

    @Test
    fun `отключение замка разблокирует сессию и показывает сообщение`() = runTest(dispatcher) {
        val harness = Harness(initialAppLock = enabledLock())
        awaitContent(harness)
        val effects = effects(harness, count = 1)

        harness.viewModel.handleEvent(SettingsUiEvent.AppLockDisable)
        advanceUntilIdle()

        assertFalse(harness.lock.current().hasPin)
        assertTrue(harness.lockSession.unlocked.value)
        assertEquals(
            listOf<SettingsUiEffect>(
                SettingsUiEffect.ShowMessage(UiText.Res(R.string.settings_app_lock_disabled)),
            ),
            effects.await(),
        )
    }

    @Test
    fun `недоступная биометрия не включается и показывает предупреждение`() = runTest(dispatcher) {
        val harness = Harness(biometric = BiometricStatus.NoHardware)
        val state = awaitContent(harness)
        assertFalse(state.biometricAvailable)
        val effects = effects(harness, count = 1)

        harness.viewModel.handleEvent(SettingsUiEvent.BiometricChanged(true))
        advanceUntilIdle()

        assertFalse(harness.lock.current().biometricEnabled)
        assertEquals(
            listOf<SettingsUiEffect>(
                SettingsUiEffect.ShowMessage(UiText.Res(R.string.settings_biometric_unavailable)),
            ),
            effects.await(),
        )
    }

    @Test
    fun `доступная биометрия включается и выключается с сообщениями`() = runTest(dispatcher) {
        val harness = Harness(initialAppLock = enabledLock(), biometric = BiometricStatus.Available)
        awaitContent(harness) { it.biometricAvailable }
        val effects = effects(harness, count = 2)

        harness.viewModel.handleEvent(SettingsUiEvent.BiometricChanged(true))
        advanceUntilIdle()
        assertTrue(harness.lock.current().biometricEnabled)

        harness.viewModel.handleEvent(SettingsUiEvent.BiometricChanged(false))
        advanceUntilIdle()
        assertFalse(harness.lock.current().biometricEnabled)

        assertEquals(
            listOf<SettingsUiEffect>(
                SettingsUiEffect.ShowMessage(UiText.Res(R.string.settings_biometric_enabled)),
                SettingsUiEffect.ShowMessage(UiText.Res(R.string.settings_biometric_disabled)),
            ),
            effects.await(),
        )
    }

    @Test
    fun `выключение биометрии работает и при недоступном сканере`() = runTest(dispatcher) {
        val harness = Harness(
            initialAppLock = enabledLock().copy(biometricEnabled = true),
            biometric = BiometricStatus.NotEnrolled,
        )
        awaitContent(harness)

        harness.viewModel.handleEvent(SettingsUiEvent.BiometricChanged(false))
        advanceUntilIdle()

        assertFalse(harness.lock.current().biometricEnabled)
    }

    @Test
    fun `сбой загрузки даёт Error с текстом error_unexpected`() = runTest(dispatcher) {
        val harness = Harness(countFailure = true)
        val state = awaitState(harness.viewModel.uiState) {
            it is SettingsUiState.Error
        } as SettingsUiState.Error
        assertEquals(UiText.Res(R.string.error_unexpected), state.message)
    }

    @Test
    fun `Retry из Content перезапускает загрузку`() = runTest(dispatcher) {
        val harness = Harness()
        awaitContent(harness)
        harness.viewModel.handleEvent(SettingsUiEvent.Retry)
        assertEquals(SettingsUiState.Loading, harness.viewModel.uiState.value)
        awaitContent(harness)
    }

    @Test
    fun `Retry сбрасывает Loading и перезагружает Content после устранения сбоя`() = runTest(dispatcher) {
        val harness = Harness(countFailure = true)
        awaitState(harness.viewModel.uiState) { it is SettingsUiState.Error }
        harness.ledger.countTransactionsFails = false
        harness.viewModel.handleEvent(SettingsUiEvent.Retry)
        assertEquals(SettingsUiState.Loading, harness.viewModel.uiState.value)
        awaitContent(harness)
    }

    private fun TestScope.awaitContent(
        harness: Harness,
        predicate: (SettingsUiState.Content) -> Boolean = { true },
    ): SettingsUiState.Content = awaitState(harness.viewModel.uiState) {
        it is SettingsUiState.Content && predicate(it)
    } as SettingsUiState.Content

    private fun TestScope.effects(harness: Harness, count: Int): Deferred<List<SettingsUiEffect>> {
        val deferred = backgroundScope.async {
            harness.viewModel.uiEffect.take(count).toList()
        }
        runCurrent()
        return deferred
    }

    private fun quotaOf(used: Int) = ReceiptQuota(
        limit = 15,
        used = used,
        resetsAt = Instant.parse("2026-12-16T00:00:00Z"),
        checkedAt = null,
        demo = false,
    )

    private fun enabledLock() = AppLockSettings(
        enabled = true,
        pinHash = "hash",
        salt = "salt",
        pinLength = 4,
        biometricEnabled = false,
    )

    private class AutoSyncRecorder : AutoSyncScheduler {
        var enabled: Boolean? = null
        var calls = 0

        override fun setEnabled(enabled: Boolean) {
            calls++
            this.enabled = enabled
        }
    }

    private class FakeQuotaRepository(initial: ReceiptQuota) : ReceiptQuotaRepository {
        val state = MutableStateFlow(initial)
        override fun observe(): Flow<ReceiptQuota> = state
        override suspend fun current(): ReceiptQuota = state.value
        override suspend fun recordFetch(serverTimeMillis: Long?) = Unit
    }

    private class FakeExporter(
        private val file: File,
        private val failure: Boolean,
    ) : CsvExporter {
        var calls = 0
        override suspend fun export(): String {
            calls++
            if (failure) error("disk is full")
            return file.path
        }
    }

    private inner class Harness(
        initialSession: Session? = Session("u1", "ssid", "sspc", "user@example.com"),
        initialAppLock: AppLockSettings = AppLockSettings(),
        initialQuota: ReceiptQuota = quotaOf(used = 0),
        biometric: BiometricStatus = BiometricStatus.Available,
        exportFile: File = File("operations.csv"),
        exportFailure: Boolean = false,
        countFailure: Boolean = false,
    ) {
        val session = FakeSessionRepository(initialSession)
        val ledger = FakeLedgerRepository(
            transactions = listOf(
                Fixtures.tx("t1", amount = 100.0),
                Fixtures.tx("t2", amount = 200.0),
            ),
        ).also { it.countTransactionsFails = countFailure }
        val sync = FakeSyncRepository()
        val exporter = FakeExporter(exportFile, exportFailure)
        val quota = FakeQuotaRepository(initialQuota)
        val lock = FakeAppLockRepository(initialAppLock)
        val lockSession = AppLockSession()
        val scheduler = AutoSyncRecorder()

        val viewModel = SettingsViewModel(
            observeEmail = ObserveEmailUseCase(session),
            observeAutoSync = ObserveAutoSyncUseCase(session),
            observeLastSync = ObserveLastSyncUseCase(session),
            countTransactions = CountTransactionsUseCase(ledger),
            synchronize = SynchronizeUseCase(sync),
            exportCsv = ExportCsvUseCase(exporter),
            logoutUseCase = LogoutUseCase(sync, session, scheduler, lock),
            setAutoSyncUseCase = SetAutoSyncUseCase(session, scheduler),
            observeAppLock = ObserveAppLockUseCase(lock),
            disableAppLock = DisableAppLockUseCase(lock, lockSession),
            setBiometric = SetBiometricUseCase(lock),
            observeReceiptQuota = ObserveReceiptQuotaUseCase(quota),
            observeThemeMode = ObserveThemeModeUseCase(session),
            setThemeMode = SetThemeModeUseCase(session),
            checkBiometricAvailability = CheckBiometricAvailabilityUseCase({ biometric }, dispatcher),
        )
    }
}