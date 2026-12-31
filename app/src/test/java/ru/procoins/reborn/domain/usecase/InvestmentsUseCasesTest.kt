package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSaveResult
import ru.procoins.reborn.domain.model.InvestmentSyncReport
import ru.procoins.reborn.domain.model.InvestmentValidation
import ru.procoins.reborn.domain.model.SecurityQuote
import ru.procoins.reborn.domain.model.validate
import ru.procoins.reborn.domain.repository.InvestmentRepository
import ru.procoins.reborn.domain.repository.MarketRepository

/** Доменные правила инвестиций: валидация, client_id и троттлинг публичного обновления. */
class InvestmentsUseCasesTest {

    @Test
    fun `валидация ловит пустые поля, суммы, количество, дату и время`() {
        val valid = draft()
        assertEquals(null, valid.validate())
        assertEquals(InvestmentValidation.TypeMissing, valid.copy(type = " ").validate())
        assertEquals(InvestmentValidation.SecurityMissing, valid.copy(security = "").validate())
        assertEquals(InvestmentValidation.AccountMissing, valid.copy(account = " ").validate())
        assertEquals(InvestmentValidation.ValueInvalid, valid.copy(value = 0.0).validate())
        assertEquals(InvestmentValidation.QuantityInvalid, valid.copy(qty = 0.0).validate())
        assertEquals(InvestmentValidation.PriceInvalid, valid.copy(price = 0.0).validate())
        assertEquals(InvestmentValidation.DateInvalid, valid.copy(data = "12.12.2026").validate())
        assertEquals(InvestmentValidation.TimeInvalid, valid.copy(time = "9:00").validate())
        assertEquals(null, valid.copy(type = "dividend", qty = 0.0, price = 0.0).validate())
    }

    @Test
    fun `сохранение генерирует стабильный client_id и отдаёт ошибку репозитория`() = runTest {
        val repository = FakeInvestmentRepository()
        val useCase = SaveInvestmentUseCase(repository, newClientId = { "generated" })

        assertEquals(InvestmentSaveResult.Ok, useCase(draft(clientId = null)))
        assertEquals("generated", repository.saved.single().clientId)
        assertEquals("SBER", repository.saved.single().security)

        assertEquals(
            InvestmentSaveResult.Invalid(InvestmentValidation.SecurityMissing),
            useCase(draft(clientId = "cid", security = " ")),
        )
        assertEquals(1, repository.saved.size)

        repository.saveResult = ApiResult.Failure(AppError.Network)
        assertEquals(
            InvestmentSaveResult.Failed(AppError.Network),
            useCase(draft(clientId = "cid")),
        )
    }

    @Test
    fun `публичное обновление не чаще интервала и не запоминает ошибку`() = runTest {
        val repository = FakeMarketRepository()
        var now = 0L
        val useCase = RefreshMarketDataUseCase(
            repository = repository,
            clock = { now },
            intervalMs = 60_000L,
        )

        assertTrue(useCase() is ApiResult.Ok)
        assertEquals(1, repository.refreshCalls)
        now = 30_000L
        assertTrue(useCase() is ApiResult.Ok)
        assertEquals(1, repository.refreshCalls)

        now = 61_000L
        repository.result = ApiResult.Failure(AppError.Network)
        assertTrue(useCase() is ApiResult.Failure)
        assertEquals(2, repository.refreshCalls)

        now = 62_000L
        repository.result = ApiResult.Ok(Unit)
        assertTrue(useCase() is ApiResult.Ok)
        assertEquals(3, repository.refreshCalls)
    }

    private fun draft(
        clientId: String? = "cid",
        security: String = "SBER",
    ): InvestmentDraft = InvestmentDraft(
        clientId = clientId,
        type = "buy",
        security = security,
        account = "Брокерский",
        qty = 10.0,
        price = 270.0,
        value = 2700.0,
        data = "2026-12-25",
        time = "14:30",
    )

    @Test
    fun `наблюдающие и командные сценарии делегируют репозиториям`() = runTest {
        val market = FakeMarketRepository()
        val repository = FakeInvestmentRepository()

        assertTrue(ObserveSecuritiesUseCase(market)().first().isEmpty())
        assertTrue(ObserveInvestmentsUseCase(repository)().first().isEmpty())
        assertEquals(ApiResult.Ok(Unit), DeleteInvestmentUseCase(repository)("cid"))
        assertEquals(ApiResult.Ok(InvestmentSyncReport()), SyncInvestmentsUseCase(repository)())
        assertEquals(ApiResult.Ok(0), RefreshInvestmentsUseCase(repository)())

        assertEquals(listOf("cid"), repository.deleted)
        assertEquals(1, repository.syncCalls)
        assertEquals(1, repository.pullCalls)
    }

    private class FakeMarketRepository : MarketRepository {
        var refreshCalls = 0
        var result: ApiResult<Unit> = ApiResult.Ok(Unit)
        override fun observeSecurities(): Flow<List<SecurityQuote>> = flowOf(emptyList())
        override suspend fun refresh(): ApiResult<Unit> {
            refreshCalls++
            return result
        }
    }

    private class FakeInvestmentRepository : InvestmentRepository {
        val saved = mutableListOf<InvestmentDraft>()
        val deleted = mutableListOf<String>()
        var saveResult: ApiResult<Unit> = ApiResult.Ok(Unit)
        var syncCalls = 0
        var pullCalls = 0
        override fun observeInvestments(): Flow<List<Investment>> = flowOf(emptyList())
        override suspend fun save(draft: InvestmentDraft): ApiResult<Unit> {
            saved += draft
            return saveResult
        }
        override suspend fun delete(clientId: String): ApiResult<Unit> {
            deleted += clientId
            return ApiResult.Ok(Unit)
        }
        override suspend fun sync(): ApiResult<InvestmentSyncReport> {
            syncCalls++
            return ApiResult.Ok(InvestmentSyncReport())
        }
        override suspend fun pull(): ApiResult<Int> {
            pullCalls++
            return ApiResult.Ok(0)
        }
    }
}
