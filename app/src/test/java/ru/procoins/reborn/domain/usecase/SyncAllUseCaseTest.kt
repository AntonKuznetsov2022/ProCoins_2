package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountSyncReport
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSyncReport
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.repository.AccountSyncRepository
import ru.procoins.reborn.domain.repository.CategorySyncRepository
import ru.procoins.reborn.domain.repository.InvestmentRepository

/** Единая синхронизация: счета, статьи и инвестиции, отметка времени и ошибки. */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncAllUseCaseTest {

    @Test
    fun `синхронизирует всё, суммирует отчёт и отмечает время`() = runTest {
        val session = FakeSessionRepository()
        val accounts = FakeAccounts(ApiResult.Ok(AccountSyncReport(pulled = 2, pushed = 1, conflicts = 1)))
        val categories = FakeCategories(ApiResult.Ok(3))
        val investments = FakeInvestments(
            ApiResult.Ok(InvestmentSyncReport(pushed = 4, pulled = 5)),
        )
        val useCase = SyncAllUseCase(accounts, categories, investments, session) { 777L }

        val result = useCase()

        assertEquals(
            ApiResult.Ok(SyncReport(pushed = 8, pulled = 7, warnings = 1, at = 777L)),
            result,
        )
        assertEquals(777L, session.markSyncedAt)
        assertEquals(1, accounts.syncCalls)
        assertEquals(1, categories.pushCalls)
        assertEquals(1, investments.syncCalls)
    }

    @Test
    fun `ошибка счётов останавливает синк и не отмечает время`() = runTest {
        val session = FakeSessionRepository()
        val accounts = FakeAccounts(ApiResult.Failure(AppError.Network))
        val categories = FakeCategories(ApiResult.Ok(0))
        val investments = FakeInvestments(ApiResult.Ok(InvestmentSyncReport()))
        val useCase = SyncAllUseCase(accounts, categories, investments, session) { 777L }

        assertEquals(ApiResult.Failure(AppError.Network), useCase())
        assertEquals(null, session.markSyncedAt)
        assertEquals(0, categories.pushCalls)
        assertEquals(0, investments.syncCalls)
    }

    @Test
    fun `ошибка статей и инвестиций возвращает ошибку и не отмечает время`() = runTest {
        val categories = FakeCategories(ApiResult.Failure(AppError.Server("HTTP 500")))
        val useCase = SyncAllUseCase(
            FakeAccounts(ApiResult.Ok(AccountSyncReport())),
            categories,
            FakeInvestments(ApiResult.Ok(InvestmentSyncReport())),
            FakeSessionRepository(),
        ) { 777L }

        assertTrue(useCase() is ApiResult.Failure)
        assertEquals(null, FakeSessionRepository().markSyncedAt)
    }

    @Test
    fun `без сессии синхронизация ничего не запрашивает и не отмечает время`() = runTest {
        val session = FakeSessionRepository(initial = null)
        val accounts = FakeAccounts(ApiResult.Ok(AccountSyncReport()))
        val useCase = SyncAllUseCase(
            accounts,
            FakeCategories(ApiResult.Ok(0)),
            FakeInvestments(ApiResult.Ok(InvestmentSyncReport())),
            session,
        ) { 777L }

        assertEquals(ApiResult.Ok(SyncReport(0, 0, 0, 777L)), useCase())
        assertEquals(0, accounts.syncCalls)
        assertEquals(null, session.markSyncedAt)
    }

    @Test
    fun `вход синкает на старте и после смены пользователя, но не на смене токена`() = runTest {
        val sessions = FakeSessionRepository()
        var calls = 0
        val job = backgroundScope.launch {
            ObserveForegroundSyncUseCase(sessions) { calls++ }.observe()
        }
        runCurrent()
        assertEquals(1, calls)

        val fresh = sessions.currentSession()!!.copy(token = "token-2")
        sessions.saveSession(fresh)
        runCurrent()
        assertEquals(1, calls)

        sessions.saveSession(fresh.copy(userId = "u2"))
        runCurrent()
        assertEquals(2, calls)

        sessions.clearSession()
        runCurrent()
        assertEquals(2, calls)

        sessions.saveSession(fresh.copy(userId = "u1"))
        runCurrent()
        assertEquals(3, calls)
        job.cancel()
    }

    @Test
    fun `без сессии подписка не запускает синк`() = runTest {
        val sessions = FakeSessionRepository(initial = null)
        var calls = 0
        val job = backgroundScope.launch {
            ObserveForegroundSyncUseCase(sessions) { calls++ }.observe()
        }
        runCurrent()
        assertEquals(0, calls)
        job.cancel()
    }

    private class FakeAccounts(private val result: ApiResult<AccountSyncReport>) : AccountSyncRepository {
        var syncCalls = 0
        override suspend fun sync(): ApiResult<AccountSyncReport> {
            syncCalls++
            return result
        }
        override suspend fun create(draft: AccountDraft): ApiResult<Unit> = ApiResult.Ok(Unit)
    }

    private class FakeCategories(private val result: ApiResult<Int>) : CategorySyncRepository {
        var pushCalls = 0
        override suspend fun create(kind: CategoryKind, name: String, iconId: String): ApiResult<Unit> =
            ApiResult.Ok(Unit)
        override suspend fun pushPending(): ApiResult<Int> {
            pushCalls++
            return result
        }
    }

    private class FakeInvestments(private val result: ApiResult<InvestmentSyncReport>) : InvestmentRepository {
        var syncCalls = 0
        override fun observeInvestments(): Flow<List<Investment>> = flowOf(emptyList())
        override suspend fun save(draft: InvestmentDraft): ApiResult<Unit> = ApiResult.Ok(Unit)
        override suspend fun delete(clientId: String): ApiResult<Unit> = ApiResult.Ok(Unit)
        override suspend fun sync(): ApiResult<InvestmentSyncReport> {
            syncCalls++
            return result
        }
        override suspend fun pull(): ApiResult<Int> = ApiResult.Ok(0)
    }
}
