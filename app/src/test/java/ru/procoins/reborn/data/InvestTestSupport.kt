package ru.procoins.reborn.data

import org.json.JSONObject
import ru.procoins.reborn.data.remote.AccountDto
import ru.procoins.reborn.data.remote.AuthDto
import ru.procoins.reborn.data.remote.CategoryDto
import ru.procoins.reborn.data.remote.GopinkMoneyRemote
import ru.procoins.reborn.data.remote.IconDto
import ru.procoins.reborn.data.remote.InvestmentDto
import ru.procoins.reborn.data.remote.QuoteDto
import ru.procoins.reborn.data.remote.SecurityDto
import ru.procoins.reborn.data.remote.SubscriptionDto
import ru.procoins.reborn.domain.model.InvestmentSyncCursor

/** Управляемый фейк нового сервера для тестов репозиториев. */
internal class FakeGopinkRemote : GopinkMoneyRemote {

    val calls = mutableListOf<String>()
    val findRequests = mutableListOf<Triple<String, String, String>>()
    val createBodies = mutableListOf<JSONObject>()
    val updateRequests = mutableListOf<Pair<String, JSONObject>>()
    val pullCursors = mutableListOf<InvestmentSyncCursor?>()
    val authLogins = mutableListOf<String>()
    val refreshTokens = mutableListOf<String>()
    val registerCalls = mutableListOf<List<String?>>()
    val subscriptionTokens = mutableListOf<String>()
    val iconTokens = mutableListOf<String>()
    val accountTokens = mutableListOf<String>()
    val createAccountBodies = mutableListOf<JSONObject>()
    val patchAccountRequests = mutableListOf<Pair<String, JSONObject>>()
    val createCategoryBodies = mutableListOf<JSONObject>()
    var createCategoryHandler: suspend (String, JSONObject) -> CategoryDto = { _, _ ->
        throw IllegalStateException("createCategory не настроен")
    }
    val findCategoryRequests = mutableListOf<Triple<String, String, String>>()
    var findCategoryHandler: suspend (String, String, String) -> CategoryDto? = { _, _, _ -> null }
    val fileTokenRequests = mutableListOf<String>()
    val logoRequests = mutableListOf<Triple<String, String, String>>()

    var icons: List<IconDto> = emptyList()
    var accounts: List<AccountDto> = emptyList()
    var iconsError: Exception? = null
    var accountsError: Exception? = null
    var createAccountHandler: suspend (String, JSONObject) -> AccountDto = { _, _ ->
        throw IllegalStateException("createAccount не настроен")
    }
    var patchAccountHandler: suspend (String, String, JSONObject) -> AccountDto = { _, _, _ ->
        throw IllegalStateException("patchAccount не настроен")
    }
    var fileToken: String = "file-token"
    var fileTokenError: Exception? = null
    var logoHandler: suspend (String, String, String) -> ByteArray = { _, _, _ ->
        throw IllegalArgumentException("logo не настроен")
    }

    var rates: Map<String, Double> = emptyMap()
    var securities: List<SecurityDto> = emptyList()
    var quotes: List<QuoteDto> = emptyList()
    var fetchRatesError: Exception? = null
    var fetchSecuritiesError: Exception? = null
    var fetchQuotesError: Exception? = null
    var pullError: Exception? = null
    var pullErrorOnce: Exception? = null
    var loginHandler: suspend (String, String) -> AuthDto = { login, _ ->
        AuthDto(token = "token-1", recordId = "owner-1", email = login)
    }
    var refreshHandler: suspend (String) -> AuthDto = { throw IllegalStateException("refresh не настроен") }
    var registerError: Exception? = null
    var subscription: SubscriptionDto? = null
    var subscriptionError: Exception? = null
    var findHandler: suspend (String, String, String) -> InvestmentDto? = { _, _, _ -> null }
    var createHandler: suspend (String, JSONObject) -> InvestmentDto = { _, _ ->
        throw IllegalStateException("create не настроен")
    }
    var updateHandler: suspend (String, String, JSONObject) -> InvestmentDto = { _, _, _ ->
        throw IllegalStateException("update не настроен")
    }
    var pullHandler: suspend (String, String, InvestmentSyncCursor?) -> List<InvestmentDto> = { _, _, _ ->
        emptyList()
    }

    override suspend fun fetchRates(): Map<String, Double> {
        calls += "rates"
        fetchRatesError?.let { throw it }
        return rates
    }

    override suspend fun fetchSecurities(): List<SecurityDto> {
        calls += "securities"
        fetchSecuritiesError?.let { throw it }
        return securities
    }

    override suspend fun fetchQuotes(): List<QuoteDto> {
        calls += "quotes"
        fetchQuotesError?.let { throw it }
        return quotes
    }

    override suspend fun authWithPassword(login: String, password: String): AuthDto {
        calls += "login"
        authLogins += login
        return loginHandler(login, password)
    }

    override suspend fun authRefresh(token: String): AuthDto {
        calls += "refresh"
        refreshTokens += token
        return refreshHandler(token)
    }

    override suspend fun register(
        email: String,
        password: String,
        passwordConfirm: String,
        name: String?,
    ) {
        calls += "register"
        registerCalls += listOf(email, password, passwordConfirm, name)
        registerError?.let { throw it }
    }

    override suspend fun fetchSubscription(token: String): SubscriptionDto? {
        calls += "subscription"
        subscriptionTokens += token
        subscriptionError?.let { throw it }
        return subscription
    }

    override suspend fun findInvestment(token: String, ownerId: String, clientId: String): InvestmentDto? {
        calls += "find"
        findRequests += Triple(token, ownerId, clientId)
        return findHandler(token, ownerId, clientId)
    }

    override suspend fun createInvestment(token: String, body: JSONObject): InvestmentDto {
        calls += "create"
        createBodies += JSONObject(body.toString())
        return createHandler(token, body)
    }

    override suspend fun updateInvestment(token: String, serverId: String, body: JSONObject): InvestmentDto {
        calls += "update"
        updateRequests += serverId to JSONObject(body.toString())
        return updateHandler(token, serverId, body)
    }

    override suspend fun pullInvestments(
        token: String,
        ownerId: String,
        cursor: InvestmentSyncCursor?,
    ): List<InvestmentDto> {
        calls += "pull"
        pullCursors += cursor
        pullError?.let { throw it }
        pullErrorOnce?.let { error ->
            pullErrorOnce = null
            throw error
        }
        return pullHandler(token, ownerId, cursor)
    }

    override suspend fun fetchIcons(token: String): List<IconDto> {
        calls += "icons"
        iconTokens += token
        iconsError?.let { throw it }
        return icons
    }

    override suspend fun fetchAccounts(token: String): List<AccountDto> {
        calls += "accounts"
        accountTokens += token
        accountsError?.let { throw it }
        return accounts
    }

    override suspend fun createAccount(token: String, body: JSONObject): AccountDto {
        calls += "createAccount"
        createAccountBodies += JSONObject(body.toString())
        return createAccountHandler(token, body)
    }

    override suspend fun patchAccount(
        token: String,
        serverId: String,
        body: JSONObject,
    ): AccountDto {
        calls += "patchAccount"
        patchAccountRequests += serverId to JSONObject(body.toString())
        return patchAccountHandler(token, serverId, body)
    }

    override suspend fun createCategory(token: String, body: JSONObject): CategoryDto {
        calls += "createCategory"
        createCategoryBodies += JSONObject(body.toString())
        return createCategoryHandler(token, body)
    }

    override suspend fun findCategory(
        token: String,
        ownerId: String,
        clientId: String,
    ): CategoryDto? {
        calls += "findCategory"
        findCategoryRequests += Triple(token, ownerId, clientId)
        return findCategoryHandler(token, ownerId, clientId)
    }

    override suspend fun fetchFileToken(token: String): String {
        calls += "fileToken"
        fileTokenRequests += token
        fileTokenError?.let { throw it }
        return fileToken
    }

    override suspend fun downloadIconLogo(
        fileToken: String,
        iconId: String,
        logo: String,
    ): ByteArray {
        calls += "logo"
        logoRequests += Triple(fileToken, iconId, logo)
        return logoHandler(fileToken, iconId, logo)
    }
}
