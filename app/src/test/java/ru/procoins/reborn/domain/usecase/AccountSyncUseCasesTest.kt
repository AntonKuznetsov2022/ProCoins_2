package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountSyncReport
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.repository.AccountSyncRepository
import ru.procoins.reborn.domain.repository.IconLogoRepository

/** Use case'ы синхронизации счетов и логотипов: отдают результат репозитория как есть. */
class AccountSyncUseCasesTest {

    @Test
    fun `синхронизация отдаёт отчёт репозитория`() = runBlocking {
        val report = AccountSyncReport(pulled = 2, pushed = 1, conflicts = 3)
        val useCase = SyncAccountsUseCase(
            object : AccountSyncRepository {
                override suspend fun sync(): ApiResult<AccountSyncReport> = ApiResult.Ok(report)

                override suspend fun create(draft: AccountDraft): ApiResult<Unit> =
                    error("create не должен вызываться")
            },
        )

        assertEquals(ApiResult.Ok(report), useCase())
    }

    @Test
    fun `ошибка синхронизации передаётся без изменений`() = runBlocking {
        val useCase = SyncAccountsUseCase(
            object : AccountSyncRepository {
                override suspend fun sync(): ApiResult<AccountSyncReport> =
                    ApiResult.Failure(AppError.Network)

                override suspend fun create(draft: AccountDraft): ApiResult<Unit> =
                    error("create не должен вызываться")
            },
        )

        assertEquals(ApiResult.Failure(AppError.Network), useCase())
    }

    @Test
    fun `логотипы запрашиваются у репозитория тем же списком`() = runBlocking {
        val icons = listOf(
            LedgerIcon(
                id = "i1",
                code = "credit_card",
                iconName = "CreditCard",
                style = IconStyle.Outlined,
                labelRu = "Банковская карта",
                scopes = emptySet(),
                logo = "logo-i1",
            ),
        )
        val logos = mapOf("i1" to byteArrayOf(1, 2, 3))
        var requested: List<LedgerIcon>? = null
        val useCase = LoadIconLogosUseCase(
            object : IconLogoRepository {
                override suspend fun logos(icons: List<LedgerIcon>): Map<String, ByteArray> {
                    requested = icons
                    return logos
                }
            },
        )

        val actual = useCase(icons)

        assertSame(logos, actual)
        assertEquals(icons, requested)
    }
}
