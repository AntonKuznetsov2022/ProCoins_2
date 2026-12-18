package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.ExportedFile
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.AutoSyncScheduler
import ru.procoins.reborn.domain.repository.CsvExporter
import ru.procoins.reborn.domain.repository.LedgerRepository
import ru.procoins.reborn.domain.repository.SessionRepository
import ru.procoins.reborn.domain.repository.SyncRepository

class LoginUseCase(private val sync: SyncRepository) {
    suspend operator fun invoke(email: String, password: String): ApiResult<Unit> =
        sync.login(email.trim(), password)
}

class LogoutUseCase(
    private val sync: SyncRepository,
    private val session: SessionRepository,
    private val scheduler: AutoSyncScheduler,
    private val appLock: AppLockRepository,
) {
    suspend operator fun invoke() {
        sync.logout()
        session.setAutoSync(false)
        scheduler.setEnabled(false)
        // Код принадлежит устройству, а не аккаунту: иначе следующий пользователь упрётся в чужой PIN.
        appLock.disable()
    }
}

/**
 * Синхронизация с сервером. [onSynced] вызывается после успешного обмена: за время синка
 * обновились и строки, и курсы, поэтому снимок базы нужно перечитать даже когда сервер
 * не прислал ни одной записи (изменились только курсы).
 */
class SynchronizeUseCase(
    private val sync: SyncRepository,
    private val onSynced: () -> Unit = {},
) {
    suspend operator fun invoke(): ApiResult<SyncReport> = sync.sync().also { result ->
        if (result is ApiResult.Ok) onSynced()
    }
}

/**
 * Синхронизация при входе в приложение: один раз за жизнь процесса. Порядок входа единый —
 * разблокировка (`PrepareAfterUnlockUseCase`) и просто открытие приложения (`MainScaffold`)
 * зовут этот use case, поэтому обмен с сервером начинается сразу после входа и не дублируется.
 */
class SyncOnEntryUseCase(
    private val synchronize: SynchronizeUseCase,
) {

    private val mutex = Mutex()
    private var done = false

    suspend operator fun invoke() {
        mutex.withLock {
            if (done) return
            done = true
        }
        synchronize()
    }
}

/** Курсы валют с рублём в качестве базы. */
class GetRatesUseCase(private val session: SessionRepository) {
    suspend operator fun invoke(): Map<String, Double> = Money.completeRates(session.cachedRates())
}

class ObserveLastSyncUseCase(private val session: SessionRepository) {
    operator fun invoke(): Flow<Long?> = session.lastSyncAt
}

class ObserveEmailUseCase(private val session: SessionRepository) {
    operator fun invoke(): Flow<String> = session.session.map { it?.email.orEmpty() }
}

class SetAutoSyncUseCase(
    private val session: SessionRepository,
    private val scheduler: AutoSyncScheduler,
) {
    suspend operator fun invoke(enabled: Boolean) {
        session.setAutoSync(enabled)
        scheduler.setEnabled(enabled)
    }
}

class CountTransactionsUseCase(private val ledger: LedgerRepository) {
    suspend operator fun invoke(): Int = ledger.countTransactions()
}

class ObserveAutoSyncUseCase(private val session: SessionRepository) {
    operator fun invoke(): Flow<Boolean> = session.autoSync
}

class ObserveThemeModeUseCase(private val session: SessionRepository) {
    operator fun invoke(): Flow<ThemeMode> = session.themeMode
}

class SetThemeModeUseCase(private val session: SessionRepository) {
    suspend operator fun invoke(mode: ThemeMode) = session.setThemeMode(mode)
}

class ExportCsvUseCase(private val exporter: CsvExporter) {
    suspend operator fun invoke(): ApiResult<ExportedFile> = try {
        ApiResult.Ok(ExportedFile(exporter.export()))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Failure(ru.procoins.reborn.domain.model.AppError.Unexpected(e.message))
    }
}
