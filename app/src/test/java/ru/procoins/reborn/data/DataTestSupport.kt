package ru.procoins.reborn.data

import androidx.room.Room
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.robolectric.RuntimeEnvironment
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.entity.AccountEntity
import ru.procoins.reborn.data.local.entity.BudgetEntity
import ru.procoins.reborn.data.local.entity.CategoryEntity
import ru.procoins.reborn.data.local.entity.IconEntity
import ru.procoins.reborn.data.local.entity.SubcategoryEntity
import ru.procoins.reborn.data.local.entity.TagEntity
import ru.procoins.reborn.data.local.entity.TagLinkEntity
import ru.procoins.reborn.data.local.entity.TransactionEntity
import ru.procoins.reborn.data.remote.LegacySession
import ru.procoins.reborn.data.remote.ProCoinsRemote
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.repository.SessionRepository

/** In-memory Room для JVM-тестов слоя данных (Robolectric даёт Android SQLite). */
internal fun roomDatabase(): AppDatabase =
    Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()

internal fun txEntity(
    id: String,
    type: String = "purse",
    categoryId: String = "e1",
    fromCategoryId: String = "a1",
    subcategoryId: String = "",
    value: Double = 100.0,
    valueCurrency: Double = value,
    currency: String = "RUB",
    description: String = "",
    status: Int = 1,
    period: Int = 0,
    iteration: String = "",
    imageUri: String = "",
    data: String = "2026-10-10",
    time: String = "12:00:00",
    data2: String = "",
    child: String = "0",
    idSplit: String = "0",
    dataUp: String = "",
    uid: String = "u1",
) = TransactionEntity(
    id = id,
    type = type,
    categoryId = categoryId,
    fromCategoryId = fromCategoryId,
    subcategoryId = subcategoryId,
    value = value,
    valueCurrency = valueCurrency,
    currency = currency,
    description = description,
    status = status,
    period = period,
    iteration = iteration,
    imageUri = imageUri,
    data = data,
    time = time,
    data2 = data2,
    child = child,
    idSplit = idSplit,
    dataUp = dataUp,
    uid = uid,
)

internal fun accountEntity(
    id: String,
    name: String = id,
    kind: String = "card",
    currency: String = "RUB",
    openingBalanceMinor: Long = 0L,
    position: Int = 0,
    archived: Boolean = false,
    includeInBalance: Boolean = true,
    showInReport: Boolean = true,
    iconId: String = "",
    version: Int = 1,
    owner: String = "u1",
    deletedAt: String = "",
    dirty: Boolean = false,
    serverId: String? = id,
) = AccountEntity(
    id = id,
    name = name,
    kind = kind,
    currency = currency,
    openingBalanceMinor = openingBalanceMinor,
    position = position,
    archived = archived,
    includeInBalance = includeInBalance,
    showInReport = showInReport,
    iconId = iconId,
    version = version,
    owner = owner,
    deletedAt = deletedAt,
    dirty = dirty,
    serverId = serverId,
)

internal fun iconEntity(
    id: String,
    code: String = id,
    iconName: String = "CreditCard",
    style: String = "outlined",
    labelRu: String = id,
    scopes: String = "account",
    logo: String = "",
    position: Int = 0,
    active: Boolean = true,
) = IconEntity(
    id = id,
    code = code,
    iconName = iconName,
    style = style,
    labelRu = labelRu,
    scopes = scopes,
    logo = logo,
    position = position,
    active = active,
)

internal fun categoryEntity(
    id: String,
    type: String = "expense",
    name: String = id,
    icon: String = "",
    value: Double = 0.0,
    currency: String = "RUB",
    status: Int = 1,
    color: String = "",
    colorFalse: String = "",
    phone: String = "",
    position: Int = 0,
    showInReport: Int = 1,
    subtype: String = "",
    valueLimit: Double = 0.0,
    multicurrency: String = "0",
    dataUp: String = "",
    uid: String = "u1",
    serverId: String? = id,
) = CategoryEntity(
    id = id,
    type = type,
    icon = icon,
    value = value,
    currency = currency,
    status = status,
    name = name,
    color = color,
    colorFalse = colorFalse,
    phone = phone,
    position = position,
    showInReport = showInReport,
    subtype = subtype,
    valueLimit = valueLimit,
    multicurrency = multicurrency,
    dataUp = dataUp,
    uid = uid,
    serverId = serverId,
)

internal fun subcategoryEntity(
    id: String,
    name: String = id,
    status: Int = 1,
    categoryId: String = "c1",
    position: Int = 0,
    dataUp: String = "",
    uid: String = "u1",
) = SubcategoryEntity(
    id = id,
    name = name,
    status = status,
    categoryId = categoryId,
    position = position,
    dataUp = dataUp,
    uid = uid,
)

internal fun budgetEntity(
    id: String,
    categoryId: String = "e1",
    value: Double = 1000.0,
    date: String = "2026-10-01",
    status: Int = 1,
    dataUp: String = "",
    uid: String = "u1",
) = BudgetEntity(
    id = id,
    categoryId = categoryId,
    value = value,
    date = date,
    status = status,
    dataUp = dataUp,
    uid = uid,
)

internal fun tagEntity(
    id: String,
    name: String = id,
    status: Int = 1,
    dataUp: String = "",
    uid: String = "u1",
) = TagEntity(id = id, name = name, status = status, dataUp = dataUp, uid = uid)

internal fun tagLinkEntity(
    id: String,
    operationId: String = "t1",
    tagId: String = "tag1",
    status: Int = 1,
    dataUp: String = "",
    uid: String = "u1",
) = TagLinkEntity(
    id = id,
    operationId = operationId,
    tagId = tagId,
    status = status,
    dataUp = dataUp,
    uid = uid,
)

/** Сессия и настройки для тестов data-слоя: всё в памяти, без DataStore. */
internal class FakeSessionRepository(
    initial: Session? = Session(
        userId = "u1",
        email = "u@example.com",
        token = "token",
        expiresAt = Long.MAX_VALUE,
    ),
) : SessionRepository {

    private val sessionFlow = MutableStateFlow(initial)
    private val lastSyncFlow = MutableStateFlow<Long?>(null)
    private val themeFlow = MutableStateFlow(ThemeMode.System)
    private val defaultAccountFlow = MutableStateFlow<String?>(null)

    var rates: Map<String, Double>? = null
    var savedRates: Map<String, Double>? = null
    var markSyncedAt: Long? = null

    override val session: Flow<Session?> = sessionFlow
    override val lastSyncAt: Flow<Long?> = lastSyncFlow
    override val themeMode: Flow<ThemeMode> = themeFlow
    override val defaultAccountId: Flow<String?> = defaultAccountFlow

    override suspend fun currentSession(): Session? = sessionFlow.value

    override suspend fun saveSession(session: Session) {
        sessionFlow.value = session
    }

    override suspend fun clearSession() {
        sessionFlow.value = null
        lastSyncFlow.value = null
        defaultAccountFlow.value = null
    }

    override suspend fun markSynced(at: Long) {
        markSyncedAt = at
        lastSyncFlow.value = at
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        themeFlow.value = mode
    }

    override suspend fun setDefaultAccountId(id: String?) {
        defaultAccountFlow.value = id
    }

    override suspend fun cachedRates(): Map<String, Double>? = rates

    override suspend fun saveRates(rates: Map<String, Double>) {
        savedRates = rates
        this.rates = rates
    }

    var tagLinkRepair = false

    override suspend fun takeTagLinkRepair(): Boolean {
        val pending = tagLinkRepair
        tagLinkRepair = false
        return pending
    }
}

/** Фейковый HTTP-слой синхронизации: записывает порядок вызовов и отдаёт заданные ответы. */
internal class FakeRemoteApi : ProCoinsRemote {

    val calls = mutableListOf<String>()
    val pushed = mutableMapOf<String, List<JSONObject>>()
    var lastSince: Map<String, String>? = null
    var lastSettings: JSONObject? = null

    var syncHandler: suspend (LegacySession, Map<String, String>) -> JSONObject = { _, _ ->
        JSONObject()
    }
    var pushHandler: suspend (
        String,
        List<JSONObject>,
    ) -> Map<String, String> = { _, items ->
        items.associate { it.optString("ID") to "2026-12-15 10:00:00" }
    }

    override suspend fun sync(
        session: LegacySession,
        since: Map<String, String>,
        settings: JSONObject,
    ): JSONObject {
        calls += "sync"
        lastSince = since
        lastSettings = settings
        return syncHandler(session, since)
    }

    override suspend fun push(
        tag: String,
        arrayKey: String,
        responseKey: String,
        session: LegacySession,
        items: List<JSONObject>,
    ): Map<String, String> {
        calls += "push:$tag"
        pushed[tag] = items
        return pushHandler(tag, items)
    }

}
