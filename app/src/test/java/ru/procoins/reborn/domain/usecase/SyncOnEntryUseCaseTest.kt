package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.repository.SyncRepository

/**
 * Синхронизация при входе — один раз за процесс: и замок, и каркас зовут один use case,
 * второй вызов не должен повторять обмен с сервером.
 */
class SyncOnEntryUseCaseTest {

    @Test
    fun `вход синхронизирует один раз`() = runBlocking {
        val sync = CountingSync()
        val useCase = SyncOnEntryUseCase(SynchronizeUseCase(sync))

        useCase()
        useCase()

        assertEquals(1, sync.calls)
    }

    @Test
    fun `после сбоя повторного обмена при входе нет`() = runBlocking {
        val sync = CountingSync(failure = true)
        val useCase = SyncOnEntryUseCase(SynchronizeUseCase(sync))

        useCase()
        useCase()

        assertEquals(1, sync.calls)
    }

    private class CountingSync(private val failure: Boolean = false) : SyncRepository {
        var calls = 0
            private set

        override suspend fun login(email: String, password: String): ApiResult<Unit> =
            ApiResult.Ok(Unit)

        override suspend fun sync(): ApiResult<SyncReport> {
            calls++
            return if (failure) {
                ApiResult.Failure(AppError.Network)
            } else {
                ApiResult.Ok(SyncReport(0, 0, 0, 0))
            }
        }

        override suspend fun logout() = Unit
    }
}
