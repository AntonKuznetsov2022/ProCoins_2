package ru.procoins.reborn.data.remote

import kotlinx.coroutines.CancellationException
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ApiResult
import java.io.IOException
import org.json.JSONException

/** Ошибка протокола с уже классифицированной доменной причиной. */
class ApiErrorException(val error: AppError) : Exception()

/**
 * Единственная точка перевода исключений в [ApiResult]: ни один `Exception`
 * не выходит за пределы data-слоя.
 */
suspend fun <T> apiCall(block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Ok(block())
} catch (e: ApiErrorException) {
    ApiResult.Failure(e.error)
} catch (e: IOException) {
    ApiResult.Failure(AppError.Network)
} catch (e: JSONException) {
    ApiResult.Failure(AppError.MalformedResponse(e.message))
} catch (e: IllegalArgumentException) {
    ApiResult.Failure(AppError.MalformedResponse(e.message))
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ApiResult.Failure(AppError.Unexpected(e.message))
}
