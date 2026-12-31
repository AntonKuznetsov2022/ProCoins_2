package ru.procoins.reborn.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.mapper.PocketBaseMappers
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.AuthDto
import ru.procoins.reborn.data.remote.GopinkMoneyRemote
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.Subscription
import ru.procoins.reborn.domain.model.jwtExpiresAt
import ru.procoins.reborn.domain.repository.AuthRepository
import ru.procoins.reborn.domain.repository.SessionRepository

/**
 * Вход и регистрация через тот же PocketBase-клиент, что у инвестиций. Токен сохраняется
 * в [SessionRepository]; продление — single-flight, чтобы параллельные вызовы не дёргали сервер.
 */
class AuthRepositoryImpl(
    private val api: GopinkMoneyRemote,
    private val sessions: SessionRepository,
    private val database: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Успешный вход или регистрация — момент, когда UI предлагает заново задать код. */
    private val onSignedIn: () -> Unit = {},
) : AuthRepository {

    private val refreshMutex = Mutex()
    private val _subscription = MutableStateFlow<Subscription?>(null)
    override val subscription: Flow<Subscription?> = _subscription.asStateFlow()

    override suspend fun register(
        email: String,
        password: String,
        passwordConfirm: String,
        name: String?,
    ): ApiResult<Unit> = apiCall {
        api.register(email, password, passwordConfirm, name)
        val auth = api.authWithPassword(email, password)
        establish(auth, email)
    }

    override suspend fun login(email: String, password: String): ApiResult<Unit> = apiCall {
        val auth = api.authWithPassword(email, password)
        establish(auth, email)
    }

    override suspend fun refresh(): ApiResult<Unit> = refresh(force = false)

    override suspend fun refreshAfterUnauthorized(): ApiResult<Unit> = refresh(force = true)

    private suspend fun refresh(force: Boolean): ApiResult<Unit> = apiCall {
        refreshMutex.withLock {
            val current = sessions.currentSession()
                ?: throw ApiErrorException(AppError.SessionExpired)
            val now = clock()
            if (current.isExpired(now)) {
                clearSession()
                throw ApiErrorException(AppError.SessionExpired)
            }
            if (!force && !current.needsRefresh(now)) return@withLock
            val auth = try {
                api.authRefresh(current.token)
            } catch (e: ApiErrorException) {
                if (e.error == AppError.SessionExpired) clearSession()
                throw e
            }
            val refreshed = session(auth, current.email)
            if (refreshed.userId != current.userId) {
                clearLocalData(database, current.userId)
            }
            sessions.saveSession(refreshed)
        }
    }

    override suspend fun loadSubscription(): ApiResult<Unit> {
        val result = apiCall {
            val current = sessions.currentSession()
                ?: throw ApiErrorException(AppError.SessionExpired)
            val dto = api.fetchSubscription(current.token)
            _subscription.value = dto?.let(PocketBaseMappers::subscription) ?: Subscription.free()
        }
        if (result is ApiResult.Failure && result.error == AppError.SessionExpired) {
            clearSession()
        }
        return result
    }

    override suspend fun logout() {
        sessions.currentSession()?.let { clearLocalData(database, it.userId) }
        clearSession()
    }

    private suspend fun establish(auth: AuthDto, email: String) {
        val newSession = session(auth, email)
        val previous = sessions.currentSession()
        if (previous != null && previous.userId != newSession.userId) {
            clearLocalData(database, previous.userId)
        }
        sessions.saveSession(newSession)
        _subscription.value = null
        onSignedIn()
    }

    private fun session(auth: AuthDto, fallbackEmail: String): Session {
        val expiresAt = jwtExpiresAt(auth.token)
            ?: throw ApiErrorException(AppError.MalformedResponse("В токене нет срока"))
        return Session(
            userId = auth.recordId,
            email = auth.email?.takeIf { it.isNotBlank() } ?: fallbackEmail.trim(),
            token = auth.token,
            expiresAt = expiresAt,
        )
    }

    private suspend fun clearSession() {
        sessions.clearSession()
        _subscription.value = null
    }
}
