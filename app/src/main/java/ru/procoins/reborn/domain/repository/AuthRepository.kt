package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Subscription

/**
 * Аутентификация PocketBase GoPinkMoney. Токен хранит [SessionRepository], а здесь —
 * операции входа, регистрации, продления и подписка текущего пользователя.
 */
interface AuthRepository {

    /** Текущая подписка; null — ещё не читали или последнее чтение не удалось. */
    val subscription: Flow<Subscription?>

    /** Регистрация нового пользователя с автоматическим входом. */
    suspend fun register(
        email: String,
        password: String,
        passwordConfirm: String,
        name: String?,
    ): ApiResult<Unit>

    suspend fun login(email: String, password: String): ApiResult<Unit>

    /** Продление действующего токена через auth-refresh. */
    suspend fun refresh(): ApiResult<Unit>

    /**
     * Принудительное продление после 401: даже если срок токена ещё не подошёл,
     * запрос уходит на сервер. Используется личными данными (инвестиции).
     */
    suspend fun refreshAfterUnauthorized(): ApiResult<Unit> = refresh()

    /** Чтение своей записи users_subscriptions; пустой ответ — бесплатный уровень. */
    suspend fun loadSubscription(): ApiResult<Unit>

    /** Выход: забыть токен и локальные данные пользователя. */
    suspend fun logout()
}
