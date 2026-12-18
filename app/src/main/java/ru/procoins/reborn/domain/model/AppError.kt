package ru.procoins.reborn.domain.model

/**
 * Ошибка слоя данных в терминах домена. UI переводит её в текст через один маппер
 * (`AppErrorText`), поэтому ни одно сообщение сервера не попадает на экран как есть.
 */
sealed interface AppError {

    /** Сессия истекла или отозвана — нужен повторный вход. */
    data object SessionExpired : AppError

    /** Нет связи, таймаут, обрыв. */
    data object Network : AppError

    /** Сервер ответил ошибкой (`error: true` или не-2xx). */
    data class Server(val detail: String?) : AppError

    /** Некорректный ответ — разобрать не удалось. */
    data class MalformedResponse(val detail: String?) : AppError

    /** Сервер доступен, но запрошенных данных у него нет (чек не найден в базе ОФД). */
    data object NotFound : AppError

    /** Исчерпан суточный лимит проверок у провайдера чеков; [resetsAt] — когда он обновится. */
    data class ReceiptQuotaExceeded(val limit: Int, val resetsAt: Long) : AppError

    data class Unexpected(val detail: String?) : AppError
}

/** Результат операции слоя данных: без исключений в UI. */
sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data class Failure(val error: AppError) : ApiResult<Nothing>
}
