package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ExportedFile
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.RegistrationRules
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.repository.AccountSyncRepository
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.AuthRepository
import ru.procoins.reborn.domain.repository.CategorySyncRepository
import ru.procoins.reborn.domain.repository.CsvExporter
import ru.procoins.reborn.domain.repository.InvestmentRepository
import ru.procoins.reborn.domain.repository.LedgerRepository
import ru.procoins.reborn.domain.repository.SessionRepository

class LoginUseCase(private val auth: AuthRepository) {
    suspend operator fun invoke(email: String, password: String): ApiResult<Unit> {
        val result = auth.login(email.trim(), password)
        if (result is ApiResult.Failure) return result
        return auth.loadSubscriptionAfterAuth()
    }
}

class RegisterUseCase(private val auth: AuthRepository) {
    suspend operator fun invoke(
        email: String,
        password: String,
        passwordConfirm: String,
        name: String,
    ): ApiResult<Unit> {
        val trimmedEmail = email.trim()
        val invalid = RegistrationRules.firstError(trimmedEmail, password, passwordConfirm)
        if (invalid != null) return ApiResult.Failure(invalid)
        val result = auth.register(
            email = trimmedEmail,
            password = password,
            passwordConfirm = passwordConfirm,
            name = name.trim().ifEmpty { null },
        )
        if (result is ApiResult.Failure) return result
        return auth.loadSubscriptionAfterAuth()
    }
}

/** Подписка после входа не должна валить сам вход: сеть или сервер оставляют tier неизвестным. */
private suspend fun AuthRepository.loadSubscriptionAfterAuth(): ApiResult<Unit> =
    when (val loaded = loadSubscription()) {
        is ApiResult.Ok -> loaded
        is ApiResult.Failure -> if (loaded.error == AppError.SessionExpired) {
            loaded
        } else {
            ApiResult.Ok(Unit)
        }
    }

class RefreshTokenUseCase(private val auth: AuthRepository) {
    suspend operator fun invoke(): ApiResult<Unit> = auth.refresh()
}

/**
 * Проверка сессии при запуске и возврате в foreground: истёкший токен забываем без запросов,
 * действующий с остатком меньше половины срока продлеваем, остальное не трогаем.
 */
class EnsureSessionUseCase(
    private val sessions: SessionRepository,
    private val refreshToken: RefreshTokenUseCase,
    private val auth: AuthRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend operator fun invoke() {
        val current = sessions.currentSession() ?: return
        val now = clock()
        when {
            current.isExpired(now) -> {
                sessions.clearSession()
                return
            }
            current.needsRefresh(now) -> refreshToken()
        }
        if (sessions.currentSession() != null && auth.subscription.first() == null) {
            auth.loadSubscription()
        }
    }
}

class LogoutUseCase(
    private val auth: AuthRepository,
    private val session: SessionRepository,
    private val appLock: AppLockRepository,
) {
    suspend operator fun invoke() {
        auth.logout()
        // Код принадлежит устройству, а не аккаунту: иначе следующий пользователь упрётся в чужой PIN.
        appLock.disable()
    }
}

/**
 * Единая синхронизация: счета (включая иконки), статьи и инвестиции. Отправляет накопленные
 * локальные правки и забирает серверные изменения, затем обновляет отметку последней
 * синхронизации. Запускается только по кнопке в настройках и при входе в приложение
 * (первый запуск и каждый возврат из фона); параллельные вызовы идут по очереди.
 */
class SyncAllUseCase(
    private val accounts: AccountSyncRepository,
    private val categories: CategorySyncRepository,
    private val investments: InvestmentRepository,
    private val session: SessionRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    suspend operator fun invoke(): ApiResult<SyncReport> = mutex.withLock {
        if (session.currentSession() == null) {
            return@withLock ApiResult.Ok(SyncReport(0, 0, 0, clock()))
        }
        val accountReport = when (val result = accounts.sync()) {
            is ApiResult.Failure -> return@withLock ApiResult.Failure(result.error)
            is ApiResult.Ok -> result.value
        }
        val categoryPushed = when (val result = categories.pushPending()) {
            is ApiResult.Failure -> return@withLock ApiResult.Failure(result.error)
            is ApiResult.Ok -> result.value
        }
        val investmentReport = when (val result = investments.sync()) {
            is ApiResult.Failure -> return@withLock ApiResult.Failure(result.error)
            is ApiResult.Ok -> result.value
        }

        val report = SyncReport(
            pushed = accountReport.pushed + categoryPushed + investmentReport.pushed,
            pulled = accountReport.pulled + investmentReport.pulled,
            warnings = accountReport.conflicts,
            at = clock(),
        )
        session.markSynced(report.at)
        ApiResult.Ok(report)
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

/**
 * Подписка на вход в приложение: синхронизация запускается при появлении сессии — на первом
 * запуске, каждом возврате из фона и после входа. Смена токена того же пользователя повтором
 * не считается; выход и вход другим пользователем запускают новый обмен. Подписку держит
 * Activity, пока она на переднем плане.
 */
class ObserveForegroundSyncUseCase(
    private val sessions: SessionRepository,
    private val sync: suspend () -> Unit,
) {
    suspend fun observe() {
        sessions.session
            .map { it?.userId }
            .distinctUntilChanged()
            .collect { userId ->
                if (userId != null) sync()
            }
    }
}

class CountTransactionsUseCase(private val ledger: LedgerRepository) {
    suspend operator fun invoke(): Int = ledger.countTransactions()
}

class ObserveThemeModeUseCase(private val session: SessionRepository) {
    operator fun invoke(): Flow<ThemeMode> = session.themeMode
}

class SetThemeModeUseCase(private val session: SessionRepository) {
    suspend operator fun invoke(mode: ThemeMode) = session.setThemeMode(mode)
}

/** Счёт по умолчанию: звезда на счёте в шторке и на плитке быстрого ввода. */
class ObserveDefaultAccountUseCase(private val session: SessionRepository) {
    operator fun invoke(): Flow<String?> = session.defaultAccountId
}

/** Установка или сброс счёта по умолчанию для новых операций. */
class SetDefaultAccountUseCase(private val session: SessionRepository) {
    suspend operator fun invoke(id: String?) = session.setDefaultAccountId(id)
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
