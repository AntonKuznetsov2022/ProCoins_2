package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ru.procoins.reborn.domain.model.AppLockResult
import ru.procoins.reborn.domain.model.AppLockSession
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.PinCode
import ru.procoins.reborn.domain.model.PinError
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.BiometricStatus

class ObserveAppLockUseCase(private val repository: AppLockRepository) {
    operator fun invoke(): Flow<AppLockSettings> = repository.settings
}

/**
 * Включает вход по коду. Пара «код + повтор» проверяется здесь, а не только в диалоге:
 * use case не доверяет UI и не включает замок с неполным кодом.
 */
class EnableAppLockUseCase(
    private val repository: AppLockRepository,
    private val session: AppLockSession,
) {
    suspend operator fun invoke(
        pin: String,
        confirmation: String,
        biometricEnabled: Boolean = false,
    ): AppLockResult {
        PinCode.validate(pin, confirmation)?.let { return AppLockResult.Invalid(it) }
        // Сначала разблокируем процесс, потом пишем код: коллектор настроек может увидеть
        // `hasPin = true` раньше, чем `unlock()`, и тогда корень успевает показать замок —
        // пользователь, только что задавший код, получил бы экран входа вместо настроек.
        session.unlock()
        repository.enable(pin, biometricEnabled)
        return AppLockResult.Ok
    }
}

class DisableAppLockUseCase(
    private val repository: AppLockRepository,
    private val session: AppLockSession,
) {
    suspend operator fun invoke() {
        repository.disable()
        session.unlock()
    }
}

/**
 * Проверка кода на экране блокировки. Успех сам процесс не разблокирует: экран сначала готовит
 * данные ([PrepareAfterUnlockUseCase]) и только потом снимает флаг ([UnlockSessionUseCase]) —
 * обзор открывается уже с данными, а не с индикатором загрузки.
 */
class VerifyPinUseCase(private val repository: AppLockRepository) {
    suspend operator fun invoke(pin: String): AppLockResult {
        if (!PinCode.isComplete(pin)) return AppLockResult.Invalid(PinError.TooShort)
        return if (repository.verify(pin)) AppLockResult.Ok else AppLockResult.Invalid(PinError.Wrong)
    }
}

/** Разблокировка процесса после верного кода или распознанного отпечатка. */
class UnlockSessionUseCase(private val session: AppLockSession) {
    operator fun invoke() = session.unlock()
}

/**
 * Подготовка данных после успешного входа: синхронизация и прогрев снимка базы, чтобы обзор
 * открылся готовым. Сеть не держит вход дольше [SYNC_GATE_MILLIS]: обмен идёт в [scope]
 * приложения ([SyncOnEntryUseCase] — один раз за процесс) и, если не успел, досинхронизируется
 * после разблокировки — `SynchronizeUseCase` сбросит снимок, и экраны обновятся сами. Ошибки
 * чтения базы вход тоже не блокируют: замок не должен превращаться в экран с вечным индикатором.
 */
class PrepareAfterUnlockUseCase(
    private val syncOnEntry: SyncOnEntryUseCase,
    private val snapshotCache: LedgerSnapshotCache,
    private val scope: CoroutineScope,
) {
    suspend operator fun invoke() {
        try {
            val sync = scope.launch { syncOnEntry() }
            withTimeoutOrNull(SYNC_GATE_MILLIS) { sync.join() }
            snapshotCache.get()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Подготовка — best effort: вход не должен зависеть от сети или чтения базы.
        }
    }

    companion object {
        /** Дольше этого замок сеть не ждёт: дальше синк дотянут WorkManager или кнопка обновления. */
        const val SYNC_GATE_MILLIS = 3_000L
    }
}

class SetBiometricUseCase(private val repository: AppLockRepository) {
    suspend operator fun invoke(enabled: Boolean) {
        repository.setBiometricEnabled(enabled)
    }
}

/**
 * Доступность сканера на устройстве. `BiometricManager.canAuthenticate` — binder-вызов,
 * поэтому проверка выполняется на фоновом диспетчере, а не в композиции. Диспетчер
 * параметризован для тестов.
 */
class CheckBiometricAvailabilityUseCase(
    private val status: () -> BiometricStatus,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    suspend operator fun invoke(): Boolean = withContext(dispatcher) {
        status() == BiometricStatus.Available
    }
}
