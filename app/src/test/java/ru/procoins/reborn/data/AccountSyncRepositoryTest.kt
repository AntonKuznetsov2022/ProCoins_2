package ru.procoins.reborn.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.remote.AccountDto
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.IconDto
import ru.procoins.reborn.data.repository.AccountSyncRepositoryImpl
import ru.procoins.reborn.data.repository.AuthRepositoryImpl
import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError

/** Синхронизация счетов tb_account и справочника tb_icon с gopinkmoney.ru. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccountSyncRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var remote: FakeGopinkRemote
    private lateinit var sessions: FakeSessionRepository
    private lateinit var repository: AccountSyncRepositoryImpl

    @Before
    fun setUp() {
        db = roomDatabase()
        remote = FakeGopinkRemote()
        sessions = FakeSessionRepository()
        repository = AccountSyncRepositoryImpl(
            database = db,
            api = remote,
            sessions = sessions,
            auth = AuthRepositoryImpl(remote, sessions, db),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `pull тянет иконки и счета в Room, заменяя справочник`() = runBlocking {
        db.icons().upsert(listOf(iconEntity(id = "old-icon")))
        remote.icons = listOf(
            iconDto(
                id = "i1",
                code = "credit_card",
                iconName = "CreditCard",
                label = "Банковская карта",
                logo = null,
                position = 30,
            ),
        )
        remote.accounts = listOf(
            accountDto(
                id = "a1",
                name = "Карта",
                opening = 4_500_000L,
                version = 3,
                iconId = "i1",
                showInReport = false,
            ),
        )

        val result = repository.sync()

        assertTrue(result is ApiResult.Ok)
        assertEquals(1, (result as ApiResult.Ok).value.pulled)
        val icons = db.icons().active()
        assertEquals(listOf("i1"), icons.map { it.id })
        assertEquals("CreditCard", icons.single().iconName)
        assertEquals("credit_card", icons.single().code)
        assertEquals(30, icons.single().position)
        val account = db.accounts().byId("a1")!!
        assertEquals("Карта", account.name)
        assertEquals(4_500_000L, account.openingBalanceMinor)
        assertEquals("i1", account.iconId)
        assertEquals(3, account.version)
        assertEquals("a1", account.serverId)
        assertFalse(account.showInReport)
        assertFalse(account.dirty)
        assertEquals(listOf("token"), remote.iconTokens)
        assertEquals(listOf("token"), remote.accountTokens)
    }

    @Test
    fun `push отправляет грязный счёт с version+1 и обновляет локальную строку`() = runBlocking {
        db.accounts().upsert(
            listOf(
                accountEntity(
                    id = "a1",
                    name = "Локальное",
                    version = 1,
                    dirty = true,
                    iconId = "i1",
                    openingBalanceMinor = 1_000L,
                ),
            ),
        )
        remote.patchAccountHandler = { _, id, body ->
            accountDto(
                id = id,
                name = body.getString("NAME"),
                opening = body.getLong("OPENING_BALANCE_MINOR"),
                version = body.getInt("version"),
                iconId = body.getString("ICON"),
                showInReport = body.getBoolean("SHOW_IN_REPORT"),
            )
        }

        val result = repository.sync()

        assertTrue(result is ApiResult.Ok)
        assertEquals(1, (result as ApiResult.Ok).value.pushed)
        val (id, body) = remote.patchAccountRequests.single()
        assertEquals("a1", id)
        assertEquals("Локальное", body.getString("NAME"))
        assertEquals(2, body.getInt("version"))
        assertEquals("i1", body.getString("ICON"))
        assertTrue(!body.has("owner"))
        val saved = db.accounts().byId("a1")!!
        assertFalse(saved.dirty)
        assertEquals(2, saved.version)
    }

    @Test
    fun `конфликт версий перечитывает сервер и снимает локальную правку`() = runBlocking {
        db.accounts().upsert(
            listOf(accountEntity(id = "a1", name = "Локальное", version = 1, dirty = true)),
        )
        remote.accounts = listOf(
            accountDto(id = "a1", name = "Серверное", version = 5, opening = 500L),
        )
        remote.patchAccountHandler = { _, _, _ ->
            throw ApiErrorException(AppError.Conflict)
        }

        val result = repository.sync()

        assertTrue(result is ApiResult.Ok)
        val report = (result as ApiResult.Ok).value
        assertEquals(1, report.conflicts)
        assertEquals(0, report.pushed)
        val saved = db.accounts().byId("a1")!!
        assertEquals("Серверное", saved.name)
        assertEquals(5, saved.version)
        assertFalse(saved.dirty)
        assertEquals(listOf("accounts", "accounts"), remote.calls.filter { it == "accounts" })
    }

    @Test
    fun `старый счёт из categories переносится в tb_account с перепривязкой операций`() = runBlocking {
        db.categories().upsert(
            listOf(
                categoryEntity(
                    id = "old1",
                    type = "purse",
                    name = "Старая карта",
                    value = 10.0,
                    currency = "rub",
                    subtype = "bank_card",
                    position = 4,
                    showInReport = 1,
                ),
            ),
        )
        db.transactions().upsert(
            listOf(
                txEntity(id = "t1", type = "purse", categoryId = "e1", fromCategoryId = "old1"),
                txEntity(id = "t2", type = "profit", categoryId = "old1", fromCategoryId = "i1"),
            ),
        )
        sessions.setDefaultAccountId("old1")
        val createdBodies = mutableListOf<org.json.JSONObject>()
        remote.icons = listOf(
            iconDto(
                id = "icon-card",
                code = "credit_card",
                iconName = "CreditCard",
                label = "Банковская карта",
                logo = null,
                position = 30,
            ),
        )
        remote.createAccountHandler = { _, body ->
            createdBodies += body
            accountDto(
                id = "new1",
                name = body.getString("NAME"),
                kind = body.getString("KIND"),
                currency = body.getString("CURRENCY"),
                opening = body.getLong("OPENING_BALANCE_MINOR"),
                position = body.getInt("POSITION"),
                archived = body.getBoolean("ARCHIVED"),
                include = body.getBoolean("INCLUDE_IN_BALANCE"),
                showInReport = body.getBoolean("SHOW_IN_REPORT"),
                iconId = body.getString("ICON"),
                version = 1,
            )
        }

        val result = repository.sync()

        assertTrue(result is ApiResult.Ok)
        assertEquals(1, (result as ApiResult.Ok).value.pulled)
        val body = createdBodies.single()
        assertEquals("Старая карта", body.getString("NAME"))
        assertEquals("card", body.getString("KIND"))
        assertEquals("RUB", body.getString("CURRENCY"))
        assertEquals(1_000L, body.getLong("OPENING_BALANCE_MINOR"))
        assertEquals(4, body.getInt("POSITION"))
        assertEquals("icon-card", body.getString("ICON"))
        assertTrue(!body.has("owner"))
        val migrated = db.accounts().byId("new1")!!
        assertEquals("Старая карта", migrated.name)
        assertTrue(migrated.includeInBalance)
        assertTrue(db.categories().legacyAccounts().isEmpty())
        assertEquals("new1", db.transactions().byId("t1")!!.fromCategoryId)
        assertEquals("new1", db.transactions().byId("t2")!!.categoryId)
        assertEquals("new1", sessions.defaultAccountId.first())
    }

    @Test
    fun `совпавший серверный счёт не создаётся повторно`() = runBlocking {
        db.categories().upsert(
            listOf(
                categoryEntity(
                    id = "old1",
                    type = "purse_done",
                    name = "Карта",
                    value = 0.0,
                    currency = "RUB",
                    subtype = "bank_card",
                    position = 2,
                ),
            ),
        )
        remote.accounts = listOf(
            accountDto(
                id = "srv1",
                name = "Карта",
                opening = 0L,
                position = 2,
                include = false,
                iconId = "",
            ),
        )
        remote.createAccountHandler = { _, _ -> error("createAccount не должен вызываться") }

        val result = repository.sync()

        assertTrue(result is ApiResult.Ok)
        assertTrue(remote.createAccountBodies.isEmpty())
        assertEquals("srv1", db.accounts().byId("srv1")!!.id)
        assertTrue(db.categories().legacyAccounts().isEmpty())
        assertNull(db.accounts().byId("old1"))
    }

    @Test
    fun `создание счёта локальное — сервер не вызывается, строка ждёт синхронизации`() = runBlocking {
        db.accounts().upsert(listOf(accountEntity(id = "old", name = "Старый", position = 3)))
        remote.createAccountHandler = { _, _ -> error("createAccount не должен вызываться") }
        val draft = AccountDraft(
            name = "Карта",
            kind = AccountType.BankCard,
            iconId = "i1",
            currency = "rub",
            balance = 1_500.0,
            includeInBalance = true,
            showInReport = false,
        )

        val result = repository.create(draft)

        assertTrue(result is ApiResult.Ok)
        assertTrue(remote.createAccountBodies.isEmpty())
        val row = db.accounts().all().first { it.name == "Карта" }
        assertTrue(row.id.isNotBlank())
        assertEquals("card", row.kind)
        assertEquals("RUB", row.currency)
        assertEquals(150_000L, row.openingBalanceMinor)
        assertEquals(4, row.position)
        assertFalse(row.archived)
        assertEquals("i1", row.iconId)
        assertEquals("u1", row.owner)
        assertFalse(row.showInReport)
        assertTrue(row.dirty)
        assertNull(row.serverId)
        assertEquals("Старый", db.accounts().byId("old")!!.name)
    }

    @Test
    fun `без сессии локальное создание возвращает SessionExpired и не пишет строку`() = runBlocking {
        sessions.clearSession()
        val result = repository.create(
            AccountDraft(
                name = "Карта",
                kind = AccountType.BankCard,
                iconId = "",
                currency = "RUB",
                balance = 0.0,
                includeInBalance = true,
                showInReport = true,
            )
        )

        assertEquals(ApiResult.Failure(AppError.SessionExpired), result)
        assertTrue(db.accounts().all().isEmpty())
    }

    @Test
    fun `sync отправляет новый локальный счёт POST с client_id и сохраняет серверный id`() = runBlocking {
        repository.create(
            AccountDraft(
                name = "Карта",
                kind = AccountType.BankCard,
                iconId = "i1",
                currency = "RUB",
                balance = 1_500.0,
                includeInBalance = true,
                showInReport = false,
            )
        )
        val local = db.accounts().all().single()
        remote.createAccountHandler = { _, body ->
            accountDto(
                id = "new-server",
                name = body.getString("NAME"),
                kind = body.getString("KIND"),
                currency = body.getString("CURRENCY"),
                opening = body.getLong("OPENING_BALANCE_MINOR"),
                position = body.getInt("POSITION"),
                include = body.getBoolean("INCLUDE_IN_BALANCE"),
                showInReport = body.getBoolean("SHOW_IN_REPORT"),
                iconId = body.optString("ICON"),
                clientId = body.optString("client_id"),
            )
        }

        val result = repository.sync()

        assertTrue(result is ApiResult.Ok)
        assertEquals(1, (result as ApiResult.Ok).value.pushed)
        val body = remote.createAccountBodies.single()
        assertEquals(local.id, body.getString("client_id"))
        assertEquals("Карта", body.getString("NAME"))
        assertEquals("card", body.getString("KIND"))
        assertEquals("RUB", body.getString("CURRENCY"))
        assertEquals(150_000L, body.getLong("OPENING_BALANCE_MINOR"))
        assertEquals(1, body.getInt("POSITION"))
        assertFalse(body.getBoolean("ARCHIVED"))
        assertEquals("i1", body.getString("ICON"))
        val saved = db.accounts().byId(local.id)!!
        assertEquals("new-server", saved.serverId)
        assertFalse(saved.dirty)
        assertNull(db.accounts().byId("new-server"))
    }

    @Test
    fun `pull привязывает серверный счёт к локальному по client_id без второго POST`() = runBlocking {
        repository.create(
            AccountDraft(
                name = "Карта",
                kind = AccountType.BankCard,
                iconId = "",
                currency = "RUB",
                balance = 0.0,
                includeInBalance = true,
                showInReport = true,
            )
        )
        val local = db.accounts().all().single()
        remote.accounts = listOf(
            accountDto(
                id = "srv-1",
                name = "Карта",
                clientId = local.id,
                version = 2,
            ),
        )
        remote.patchAccountHandler = { _, id, body ->
            accountDto(
                id = id,
                name = body.getString("NAME"),
                version = body.getInt("version"),
                clientId = local.id,
            )
        }

        val result = repository.sync()

        assertTrue(result is ApiResult.Ok)
        assertTrue(remote.createAccountBodies.isEmpty())
        val (id, body) = remote.patchAccountRequests.single()
        assertEquals("srv-1", id)
        assertEquals(3, body.getInt("version"))
        val saved = db.accounts().byId(local.id)!!
        assertEquals("srv-1", saved.serverId)
        assertFalse(saved.dirty)
        assertNull(db.accounts().byId("srv-1"))
    }

    private fun iconDto(
        id: String,
        code: String,
        iconName: String,
        label: String,
        logo: String?,
        position: Int,
        scopes: List<String> = listOf("account"),
    ) = IconDto(
        id = id,
        code = code,
        iconName = iconName,
        style = "outlined",
        labelRu = label,
        scopes = scopes,
        logo = logo,
        position = position,
        active = true,
    )

    private fun accountDto(
        id: String,
        name: String,
        kind: String = "card",
        currency: String = "RUB",
        opening: Long = 0L,
        position: Int = 0,
        archived: Boolean = false,
        include: Boolean = true,
        showInReport: Boolean = true,
        iconId: String = "",
        version: Int = 1,
        owner: String = "u1",
        deletedAt: String = "",
        clientId: String = "",
    ) = AccountDto(
        id = id,
        name = name,
        kind = kind,
        currency = currency,
        openingBalanceMinor = opening,
        position = position,
        archived = archived,
        includeInBalance = include,
        showInReport = showInReport,
        iconId = iconId,
        version = version,
        owner = owner,
        deletedAt = deletedAt,
        clientId = clientId,
    )
}
