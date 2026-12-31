package ru.procoins.reborn.data.repository

import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.repository.AuthRepository
import ru.procoins.reborn.domain.repository.SessionRepository

/**
 * Запрос с сессией пользователя: при [AppError.SessionExpired] продлевает её и повторяет
 * запрос один раз. Остальные ошибки уходят вызывающему без повтора.
 */
class AuthorizedSession(
    private val sessions: SessionRepository,
    private val auth: AuthRepository,
) {
    suspend fun <T> withSession(block: suspend (Session) -> T): T {
        val current = sessions.currentSession() ?: throw ApiErrorException(AppError.SessionExpired)
        return try {
            block(current)
        } catch (e: ApiErrorException) {
            if (e.error !is AppError.SessionExpired) throw e
            when (val refresh = auth.refreshAfterUnauthorized()) {
                is ApiResult.Failure -> throw ApiErrorException(refresh.error)
                is ApiResult.Ok -> Unit
            }
            val refreshed = sessions.currentSession()
                ?: throw ApiErrorException(AppError.SessionExpired)
            block(refreshed)
        }
    }
}
