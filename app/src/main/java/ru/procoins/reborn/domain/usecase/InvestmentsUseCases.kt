package ru.procoins.reborn.domain.usecase

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSaveResult
import ru.procoins.reborn.domain.model.InvestmentSyncReport
import ru.procoins.reborn.domain.model.SecurityQuote
import ru.procoins.reborn.domain.model.validate
import ru.procoins.reborn.domain.repository.InvestmentRepository
import ru.procoins.reborn.domain.repository.MarketRepository

/**
 * Публичный кэш обновляется не чаще раза в 30 минут за жизнь процесса: экран не должен
 * дёргать сеть на каждую рекомпозицию или повторный вход. Неудачная попытка не сдвигает
 * отметку — следующий заход повторит её.
 */
class RefreshMarketDataUseCase(
    private val repository: MarketRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val intervalMs: Long = REFRESH_INTERVAL_MS,
) {
    private val mutex = Mutex()
    private var lastSuccessAt: Long? = null

    suspend operator fun invoke(): ApiResult<Unit> = mutex.withLock {
        val now = clock()
        val last = lastSuccessAt
        if (last != null && now - last in 0 until intervalMs) return ApiResult.Ok(Unit)
        val result = repository.refresh()
        if (result is ApiResult.Ok) lastSuccessAt = now
        result
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 30 * 60 * 1000L
    }
}

class ObserveSecuritiesUseCase(private val repository: MarketRepository) {
    operator fun invoke(): Flow<List<SecurityQuote>> = repository.observeSecurities()
}

class ObserveInvestmentsUseCase(private val repository: InvestmentRepository) {
    operator fun invoke(): Flow<List<Investment>> = repository.observeInvestments()
}

/** Черновик получает стабильный UUID-клиентский ID до первого сохранения. */
class SaveInvestmentUseCase(
    private val repository: InvestmentRepository,
    private val newClientId: () -> String = { UUID.randomUUID().toString() },
) {
    suspend operator fun invoke(draft: InvestmentDraft): InvestmentSaveResult {
        val normalized = draft.copy(
            clientId = draft.clientId ?: newClientId(),
            type = draft.type.trim(),
            security = draft.security.trim(),
            account = draft.account.trim(),
            data = draft.data.trim(),
            time = draft.time.trim(),
        )
        normalized.validate()?.let { return InvestmentSaveResult.Invalid(it) }
        return when (val result = repository.save(normalized)) {
            is ApiResult.Ok -> InvestmentSaveResult.Ok
            is ApiResult.Failure -> InvestmentSaveResult.Failed(result.error)
        }
    }
}

class DeleteInvestmentUseCase(private val repository: InvestmentRepository) {
    suspend operator fun invoke(clientId: String): ApiResult<Unit> = repository.delete(clientId)
}

/** Test seam (`AGENTS.md` §9): общую синхронизацию инвестиций ведёт `SyncAllUseCase`. */
class SyncInvestmentsUseCase(private val repository: InvestmentRepository) {
    suspend operator fun invoke(): ApiResult<InvestmentSyncReport> = repository.sync()
}

/** Только обновить список инвестиций с сервера, не отправляя локальные правки. */
class RefreshInvestmentsUseCase(private val repository: InvestmentRepository) {
    suspend operator fun invoke(): ApiResult<Int> = repository.pull()
}
