package ru.procoins.reborn.data.repository

import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.mapper.RemoteMappers
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.ProCoinsRemote
import ru.procoins.reborn.data.remote.Protocol
import ru.procoins.reborn.data.remote.apiCall
import ru.procoins.reborn.data.remote.optObjects
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.repository.SessionRepository
import ru.procoins.reborn.domain.repository.SyncRepository

/**
 * Двусторонняя синхронизация с procoins.ru.
 *
 * Порядок как в оригинале: сначала push «грязных» строк (data_up = ''), затем
 * инкрементальный pull по максимальным data_up каждой таблицы.
 */
class SyncRepositoryImpl(
    private val database: AppDatabase,
    private val api: ProCoinsRemote,
    private val store: SessionRepository,
) : SyncRepository {

    override suspend fun login(email: String, password: String): ApiResult<Unit> = apiCall {
        val previousUid = store.currentSession()?.uid
        val (newSession, payload) = api.login(email, password)

        if (previousUid != null && previousUid != newSession.uid) {
            clearLocalData(previousUid)
        }
        store.saveSession(newSession)
        applyPayload(payload, newSession)
        store.markSynced()
        refreshRatesQuietly()
    }

    override suspend fun sync(): ApiResult<SyncReport> = apiCall {
        val current = store.currentSession() ?: throw ApiErrorException(AppError.SessionExpired)
        val warnings = Warnings()

        val pushed = pushAll(current, warnings)
        val pulled = pull(current, warnings)

        store.markSynced()
        refreshRatesQuietly()
        SyncReport(
            pushed = pushed,
            pulled = pulled,
            warnings = warnings.count,
            at = System.currentTimeMillis(),
        )
    }

    override suspend fun logout() {
        val uid = store.currentSession()?.uid
        store.clearSession()
        if (uid != null) clearLocalData(uid)
    }

    private suspend fun rates(): Map<String, Double> {
        store.cachedRates()?.let { return it }
        val fresh = api.rates()
        store.saveRates(fresh)
        return fresh
    }

    // ------------------------------------------------------------------ push

    private suspend fun pushAll(session: Session, warnings: Warnings): Int {
        var pushed = 0
        val tables = listOf(
            PushTable(
                tag = "category.insert",
                arrayKey = "categories",
                responseKey = "category",
                rows = database.categories().dirty().map { it.id to RemoteMappers.categoryJson(it) },
                apply = { id, dataUp -> database.categories().markPushed(id, dataUp) },
            ),
            PushTable(
                tag = "subcategory.insert",
                arrayKey = "subcategories",
                responseKey = "subcategory",
                rows = database.subcategories().dirty().map { it.id to RemoteMappers.subcategoryJson(it) },
                apply = { id, dataUp -> database.subcategories().markPushed(id, dataUp) },
            ),
            PushTable(
                tag = "budget.insert",
                arrayKey = "budgets",
                responseKey = "budget",
                rows = database.budgets().dirty().map { it.id to RemoteMappers.budgetJson(it) },
                apply = { id, dataUp -> database.budgets().markPushed(id, dataUp) },
            ),
            // операции отправляем после справочников: они ссылаются на категории
            PushTable(
                tag = "transaction.insert",
                arrayKey = "transactions",
                responseKey = "transaction",
                rows = database.transactions().dirty().map { it.id to RemoteMappers.transactionJson(it) },
                apply = { id, dataUp -> database.transactions().markPushed(id, dataUp) },
            ),
            // метки — до связей: сервер не примет ссылку на ещё не созданную метку
            PushTable(
                tag = "tags.insert",
                arrayKey = "tags",
                responseKey = "tags",
                rows = database.tags().dirty().map { it.id to RemoteMappers.tagJson(it) },
                apply = { id, dataUp -> database.tags().markPushed(id, dataUp) },
            ),
            // связи меток — после операций: сервер не примет ссылку на несуществующую операцию
            PushTable(
                tag = "tags_link.insert",
                arrayKey = "tags_link",
                responseKey = "tags_link",
                rows = database.tagLinks().dirty().map { it.id to RemoteMappers.tagLinkJson(it) },
                apply = { id, dataUp -> database.tagLinks().markPushed(id, dataUp) },
            ),
        )

        for (table in tables) {
            if (table.rows.isEmpty()) continue
            try {
                val updates = api.push(
                    tag = table.tag,
                    arrayKey = table.arrayKey,
                    responseKey = table.responseKey,
                    session = session,
                    items = table.rows.map { it.second },
                )
                val fallback = "${Dates.today()} ${Dates.nowTime()}"
                for ((id, _) in table.rows) {
                    table.apply(id, updates[id] ?: fallback)
                }
                pushed += table.rows.size
            } catch (e: ApiErrorException) {
                handleSessionError(e)
                warnings.increment()
            }
        }
        return pushed
    }

    private class PushTable(
        val tag: String,
        val arrayKey: String,
        val responseKey: String,
        val rows: List<Pair<String, JSONObject>>,
        val apply: suspend (String, String) -> Unit,
    )

    private class Warnings {
        var count: Int = 0
            private set

        fun increment() {
            count++
        }
    }

    // ------------------------------------------------------------------ pull

    private suspend fun pull(session: Session, warnings: Warnings): Int {
        val uid = session.uid
        val since = mapOf(
            "category_data_up" to sinceDate(database.categories().maxDataUp(uid)),
            "subcategory_data_up" to sinceDate(database.subcategories().maxDataUp(uid)),
            "transaction_data_up" to sinceDate(database.transactions().maxDataUp(uid)),
            "budget_data_up" to sinceDate(database.budgets().maxDataUp(uid)),
            "tags_data_up" to sinceDate(database.tags().maxDataUp(uid)),
            "tags_link_data_up" to sinceDate(database.tagLinks().maxDataUp(uid)),
            "job_data_up" to Protocol.FULL_DATE_SHORT,
            "template_data_up" to Protocol.FULL_DATE_SHORT,
            "sms_template_data_up" to Protocol.FULL_DATE_SHORT,
            "sms_parse_data_up" to Protocol.FULL_DATE_SHORT,
            "percent_data_up" to Protocol.FULL_DATE_SHORT,
        )
        val payload = try {
            api.sync(session, since)
        } catch (e: ApiErrorException) {
            handleSessionError(e)
            warnings.increment()
            return 0
        }
        return applyPayload(payload, session)
    }

    private suspend fun handleSessionError(error: ApiErrorException) {
        if (error.error is AppError.SessionExpired) {
            store.clearSession()
            throw error
        }
    }

    private fun sinceDate(value: String?): String =
        value?.take(10)?.takeIf { it.length == 10 } ?: Protocol.FULL_DATE_SHORT

    /** Раскладывает ответ сервера по локальным таблицам. Возвращает число записей. */
    private suspend fun applyPayload(payload: JSONObject, session: Session): Int = listOf(
        applyTable(payload, "transaction", session.uid, RemoteMappers::transaction) {
            database.transactions().upsert(it)
        },
        applyTable(payload, "category", session.uid, RemoteMappers::category) {
            database.categories().upsert(it)
        },
        applyTable(payload, "subcategory", session.uid, RemoteMappers::subcategory) {
            database.subcategories().upsert(it)
        },
        applyTable(payload, "budget", session.uid, RemoteMappers::budget) {
            database.budgets().upsert(it)
        },
        applyTable(payload, "tags", session.uid, RemoteMappers::tag) {
            database.tags().upsert(it)
        },
        applyTable(payload, "tags_link", session.uid, RemoteMappers::tagLink) {
            database.tagLinks().upsert(it)
        },
    ).sum()

    /**
     * Один массив ответа → локальная таблица: разбор, uid сессии «безымянным» строкам, upsert.
     * Все шесть таблиц устроены одинаково, поэтому обход живёт здесь, а не копией на каждую.
     */
    private suspend fun <T> applyTable(
        payload: JSONObject,
        key: String,
        uid: String,
        map: (JSONObject) -> T,
        upsert: suspend (List<T>) -> Unit,
    ): Int {
        val array = payload.optJSONArray(key) ?: return 0
        val items = array.optObjects().map { map(it.withSessionUid(uid)) }
        upsert(items)
        return items.size
    }

    private suspend fun clearLocalData(uid: String) {
        database.transactions().clearForUser(uid)
        database.categories().clearForUser(uid)
        database.subcategories().clearForUser(uid)
        database.budgets().clearForUser(uid)
        database.tags().clearForUser(uid)
        database.tagLinks().clearForUser(uid)
    }

    private suspend fun refreshRatesQuietly() {
        try {
            rates()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // курсы не критичны: расчёт упадёт на сохранённый VALUE_CURRENCY
        }
    }
}

/** Сервер иногда не отдаёт UID — такие строки принадлежат сессии, которая их забрала. */
private fun JSONObject.withSessionUid(uid: String): JSONObject =
    if (optString("UID").isBlank()) put("UID", uid) else this
