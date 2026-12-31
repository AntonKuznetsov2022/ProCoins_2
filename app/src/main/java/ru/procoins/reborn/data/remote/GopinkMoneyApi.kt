package ru.procoins.reborn.data.remote

import org.json.JSONObject
import ru.procoins.reborn.data.mapper.PocketBaseMappers
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.InvestmentSyncCursor

/** Порт сети нового сервера: репозитории data-слоя тестируются через фейк. */
interface GopinkMoneyRemote {

    suspend fun fetchRates(): Map<String, Double>

    suspend fun fetchSecurities(): List<SecurityDto>

    suspend fun fetchQuotes(): List<QuoteDto>

    suspend fun authWithPassword(login: String, password: String): AuthDto

    suspend fun authRefresh(token: String): AuthDto

    /** Публичная регистрация пользователя в коллекции users. */
    suspend fun register(email: String, password: String, passwordConfirm: String, name: String?)

    /** Своя запись users_subscriptions; null — записи нет, это бесплатный уровень. */
    suspend fun fetchSubscription(token: String): SubscriptionDto?

    suspend fun findInvestment(token: String, ownerId: String, clientId: String): InvestmentDto?

    suspend fun createInvestment(token: String, body: JSONObject): InvestmentDto

    suspend fun updateInvestment(token: String, serverId: String, body: JSONObject): InvestmentDto

    suspend fun pullInvestments(
        token: String,
        ownerId: String,
        cursor: InvestmentSyncCursor?,
    ): List<InvestmentDto>

    /** Глобальный справочник иконок: активные записи в порядке POSITION. */
    suspend fun fetchIcons(token: String): List<IconDto>

    /** Счета текущего пользователя из tb_account. */
    suspend fun fetchAccounts(token: String): List<AccountDto>

    /** Разовая загрузка старых локальных счетов в tb_account. */
    suspend fun createAccount(token: String, body: JSONObject): AccountDto

    /** PATCH счёта; в теле version = текущая + 1, иначе сервер вернёт 409. */
    suspend fun patchAccount(token: String, serverId: String, body: JSONObject): AccountDto

    /** Новая статья в tb_category; владельца ставит сервер. */
    suspend fun createCategory(token: String, body: JSONObject): CategoryDto

    /** Статья, уже созданная этим устройством, — поиск по client_id для идемпотентного push. */
    suspend fun findCategory(token: String, ownerId: String, clientId: String): CategoryDto?

    /** Короткоживущий файловый токен для защищённых файлов tb_icon (LOGO). */
    suspend fun fetchFileToken(token: String): String

    /** Файл логотипа из защищённого хранилища tb_icon по файловому токену. */
    suspend fun downloadIconLogo(fileToken: String, iconId: String, logo: String): ByteArray
}

/**
 * Клиент gopinkmoney.ru на PocketBase REST API. Публичные коллекции читаются без токена,
 * личные — с Authorization. Все ошибки переводятся в AppError, тело ответа не попадает в UI.
 */
class GopinkMoneyApi(private val http: PocketBaseHttp) : GopinkMoneyRemote {

    override suspend fun fetchRates(): Map<String, Double> {
        val items = fetchAllPages(collection = "tb_exchangerate", sort = "NAME")
        val rates = items.mapNotNull { PocketBaseJson.rate(it) }
        return PocketBaseMappers.rates(rates)
    }

    override suspend fun fetchSecurities(): List<SecurityDto> {
        val items = fetchAllPages(
            collection = "tb_security",
            filter = "STATUS=1",
            sort = "SECID",
        )
        return items.map { PocketBaseJson.security(it) }.filter { it.status == 1 }
    }

    override suspend fun fetchQuotes(): List<QuoteDto> {
        val items = fetchAllPages(collection = "tb_quote", sort = "SECID")
        return items.map { PocketBaseJson.quote(it) }
    }

    override suspend fun authWithPassword(login: String, password: String): AuthDto =
        authRequest {
            val body = JSONObject()
                .put("identity", login.trim())
                .put("password", password)
            PocketBaseJson.auth(
                http.post("/api/collections/users/auth-with-password", body)
            )
        }

    override suspend fun authRefresh(token: String): AuthDto = refreshRequest {
        PocketBaseJson.auth(
            http.post("/api/collections/users/auth-refresh", JSONObject(), token = token)
        )
    }

    override suspend fun register(
        email: String,
        password: String,
        passwordConfirm: String,
        name: String?,
    ) {
        val body = JSONObject()
            .put("email", email)
            .put("password", password)
            .put("passwordConfirm", passwordConfirm)
        if (!name.isNullOrBlank()) body.put("name", name)
        registerRequest { http.post("/api/collections/users/records", body) }
    }

    override suspend fun fetchSubscription(token: String): SubscriptionDto? = request {
        val page = http.get(
            path = "/api/collections/users_subscriptions/records",
            query = mapOf("perPage" to "1"),
            token = token,
        )
        PocketBaseJson.items(page).firstOrNull()?.let(PocketBaseJson::subscription)
    }

    override suspend fun findInvestment(
        token: String,
        ownerId: String,
        clientId: String,
    ): InvestmentDto? = request {
        val filter = "owner = ${quote(ownerId)} && client_id = ${quote(clientId)}"
        val page = http.get(
            path = "/api/collections/tb_investment/records",
            query = mapOf("perPage" to "1", "filter" to filter),
            token = token,
        )
        PocketBaseJson.items(page).firstOrNull()?.let { PocketBaseJson.investment(it) }
    }

    override suspend fun createInvestment(token: String, body: JSONObject): InvestmentDto =
        request {
            PocketBaseJson.investment(
                http.post("/api/collections/tb_investment/records", body, token = token)
            )
        }

    override suspend fun updateInvestment(
        token: String,
        serverId: String,
        body: JSONObject,
    ): InvestmentDto = request {
        PocketBaseJson.investment(
            http.patch("/api/collections/tb_investment/records/$serverId", body, token = token)
        )
    }

    override suspend fun fetchIcons(token: String): List<IconDto> {
        val items = fetchAllPages(
            collection = "tb_icon",
            filter = "ACTIVE=true",
            sort = "POSITION",
            pageSize = ICON_PAGE_SIZE,
            token = token,
        )
        return items.map { PocketBaseJson.icon(it) }
    }

    override suspend fun fetchAccounts(token: String): List<AccountDto> {
        val items = fetchAllPages(
            collection = "tb_account",
            sort = "POSITION",
            token = token,
        )
        return items.map { PocketBaseJson.account(it) }
    }

    override suspend fun createAccount(token: String, body: JSONObject): AccountDto = request {
        PocketBaseJson.account(
            http.post("/api/collections/tb_account/records", body, token = token)
        )
    }

    override suspend fun patchAccount(
        token: String,
        serverId: String,
        body: JSONObject,
    ): AccountDto = request {
        PocketBaseJson.account(
            http.patch("/api/collections/tb_account/records/$serverId", body, token = token)
        )
    }

    override suspend fun createCategory(token: String, body: JSONObject): CategoryDto = request {
        PocketBaseJson.category(
            http.post("/api/collections/tb_category/records", body, token = token)
        )
    }

    override suspend fun findCategory(
        token: String,
        ownerId: String,
        clientId: String,
    ): CategoryDto? = request {
        val filter = "owner = ${quote(ownerId)} && client_id = ${quote(clientId)}"
        val page = http.get(
            path = "/api/collections/tb_category/records",
            query = mapOf("perPage" to "1", "filter" to filter),
            token = token,
        )
        PocketBaseJson.items(page).firstOrNull()?.let(PocketBaseJson::category)
    }

    override suspend fun fetchFileToken(token: String): String = request {
        val json = http.post("/api/files/token", JSONObject(), token = token)
        val value = json.optString("token").trim()
        require(value.isNotEmpty()) { "Сервер не вернул файловый токен" }
        value
    }

    override suspend fun downloadIconLogo(
        fileToken: String,
        iconId: String,
        logo: String,
    ): ByteArray = request {
        http.getBytes(
            path = "/api/files/tb_icon/$iconId/$logo",
            query = mapOf("token" to fileToken),
        )
    }

    override suspend fun pullInvestments(
        token: String,
        ownerId: String,
        cursor: InvestmentSyncCursor?,
    ): List<InvestmentDto> = request {
        var filter = "owner = ${quote(ownerId)}"
        if (cursor != null) {
            val updated = quote(cursor.updated)
            val id = quote(cursor.id)
            filter += " && (updated > $updated || (updated = $updated && id > $id))"
        }
        val result = mutableListOf<InvestmentDto>()
        var page = 1
        while (true) {
            val query = mapOf(
                "perPage" to PAGE_SIZE.toString(),
                "page" to page.toString(),
                "filter" to filter,
                "sort" to "updated,id",
                "skipTotal" to "1",
            )
            val json = http.get(
                path = "/api/collections/tb_investment/records",
                query = query,
                token = token,
            )
            val items = PocketBaseJson.items(json)
            result += items.map { PocketBaseJson.investment(it) }
            if (items.size < PAGE_SIZE) break
            page++
        }
        result
    }

    private suspend fun fetchAllPages(
        collection: String,
        filter: String? = null,
        sort: String? = null,
        pageSize: Int = PAGE_SIZE,
        token: String? = null,
    ): List<JSONObject> = request {
        val result = mutableListOf<JSONObject>()
        var page = 1
        while (true) {
            val query = buildMap {
                put("perPage", pageSize.toString())
                put("page", page.toString())
                if (filter != null) put("filter", filter)
                if (sort != null) put("sort", sort)
            }
            val json = http.get("/api/collections/$collection/records", query, token = token)
            val items = PocketBaseJson.items(json)
            result += items
            if (items.isEmpty()) break
            val totalPages = json.optInt("totalPages", 0)
            if (totalPages > 0) {
                if (page >= totalPages) break
            } else if (items.size < pageSize) {
                break
            }
            page++
        }
        result
    }

    private suspend fun <T> request(block: suspend () -> T): T = try {
        block()
    } catch (e: PocketBaseHttpException) {
        throw ApiErrorException(
            when (e.status) {
                401 -> AppError.SessionExpired
                404 -> AppError.NotFound
                409 -> AppError.Conflict
                429 -> AppError.RateLimited
                else -> AppError.Server("HTTP ${e.status}")
            }
        )
    }

    private suspend fun <T> authRequest(block: suspend () -> T): T = try {
        block()
    } catch (e: PocketBaseHttpException) {
        throw ApiErrorException(
            when (e.status) {
                400, 401 -> AppError.InvalidCredentials
                429 -> AppError.RateLimited
                else -> AppError.Server("HTTP ${e.status}")
            }
        )
    }

    private suspend fun <T> refreshRequest(block: suspend () -> T): T = try {
        block()
    } catch (e: PocketBaseHttpException) {
        throw ApiErrorException(
            when (e.status) {
                400, 401 -> AppError.SessionExpired
                429 -> AppError.RateLimited
                else -> AppError.Server("HTTP ${e.status}")
            }
        )
    }

    private suspend fun <T> registerRequest(block: suspend () -> T): T = try {
        block()
    } catch (e: PocketBaseHttpException) {
        throw ApiErrorException(registrationError(e))
    }

    private fun registrationError(e: PocketBaseHttpException): AppError = when {
        e.status == 429 -> AppError.RateLimited
        e.status == 401 -> AppError.SessionExpired
        e.status != 400 -> AppError.Server("HTTP ${e.status}")
        else -> registrationValidationError(e.fieldCodes)
    }

    private fun registrationValidationError(codes: Map<String, String>): AppError = when {
        codes["email"] == "validation_not_unique" -> AppError.EmailTaken
        codes["email"] == "validation_is_email" -> AppError.InvalidEmail
        codes["email"] == "validation_required" -> AppError.EmailRequired
        codes["password"] == "validation_min_text_constraint" -> AppError.PasswordTooShort
        codes["password"] == "validation_required" -> AppError.PasswordTooShort
        codes["passwordConfirm"] == "validation_values_mismatch" -> AppError.PasswordsMismatch
        codes["passwordConfirm"] == "validation_mismatch" -> AppError.PasswordsMismatch
        else -> AppError.Server("HTTP 400")
    }

    private fun quote(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    companion object {
        const val PAGE_SIZE = 500
        const val ICON_PAGE_SIZE = 200
    }
}
