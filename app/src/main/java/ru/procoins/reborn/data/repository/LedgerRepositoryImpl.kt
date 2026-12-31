package ru.procoins.reborn.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.entity.TagEntity
import ru.procoins.reborn.data.local.entity.TagLinkEntity
import ru.procoins.reborn.data.mapper.toDomain
import ru.procoins.reborn.data.mapper.toEntity
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.repository.LedgerRepository
import ru.procoins.reborn.domain.repository.SessionRepository
import java.util.concurrent.atomic.AtomicLong

/** Room — единственный источник правды; наружу отдаются только доменные модели. */
class LedgerRepositoryImpl(
    private val database: AppDatabase,
    private val session: SessionRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : LedgerRepository {

    override fun observeTransactions(month: MonthKey): Flow<List<Transaction>> {
        // Границы месяца считаются один раз на подписку: `data` — ISO-дата, поэтому
        // `[YYYY-MM-01, следующий месяц-01)` совпадает с префиксом месяца и снимается индексом.
        val from = "${month.value}-01"
        val to = "${month.next().value}-01"
        return database.transactions().observeRange(from, to)
            .map { entities -> entities.map { it.toDomain() } }
            // Маппинг сотен строк — не работа главного потока: иначе кадр списка рвётся.
            .flowOn(Dispatchers.Default)
    }

    override fun observeCategories(): Flow<List<Category>> =
        combine(
            database.categories().observeActive(),
            database.accounts().observeActive(),
        ) { categories, accounts ->
            categories.map { it.toDomain() } + accounts.map { it.toDomain() }
        }.flowOn(Dispatchers.Default)

    override fun observeSubcategories(): Flow<List<Subcategory>> =
        database.subcategories().observeActive()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override suspend fun transactionsSnapshot(): List<Transaction> =
        // 19 тысяч строк: маппинг на вызывающем (обычно main) потоке — это пропущенные кадры.
        withContext(Dispatchers.Default) {
            database.transactions().allActive().map { it.toDomain() }
        }

    override suspend fun splitPurchase(groupId: String): List<Transaction> =
        withContext(Dispatchers.Default) {
            database.transactions().bySplit(groupId).map { it.toDomain() }
        }

    override suspend fun categoriesSnapshot(): List<Category> =
        withContext(Dispatchers.Default) {
            database.categories().active().map { it.toDomain() } +
                database.accounts().active().map { it.toDomain() }
        }

    override suspend fun iconsSnapshot(): List<LedgerIcon> =
        withContext(Dispatchers.Default) {
            database.icons().active().map { it.toDomain() }
        }

    override suspend fun updateAccountPositions(positions: Map<String, Int>) {
        if (positions.isEmpty()) return
        database.withTransaction {
            positions.forEach { (id, position) -> database.accounts().updatePosition(id, position) }
        }
    }

    /**
     * Правка счёта в tb_account: строка остаётся в кэше, помечается «грязной» и уходит
     * на сервер PATCH при следующей синхронизации. Архив, позиция и версия не меняются.
     */
    override suspend fun updateAccount(
        id: String,
        name: String,
        kind: String,
        iconId: String,
        currency: String,
        openingBalanceMinor: Long,
        includeInBalance: Boolean,
        showInReport: Boolean,
    ) {
        val existing = database.accounts().byId(id) ?: return
        if (
            existing.name == name &&
            existing.kind == kind &&
            existing.iconId == iconId &&
            existing.currency == currency &&
            existing.openingBalanceMinor == openingBalanceMinor &&
            existing.includeInBalance == includeInBalance &&
            existing.showInReport == showInReport
        ) {
            return
        }
        database.accounts().upsert(
            listOf(
                existing.copy(
                    name = name,
                    kind = kind,
                    iconId = iconId,
                    currency = currency,
                    openingBalanceMinor = openingBalanceMinor,
                    includeInBalance = includeInBalance,
                    showInReport = showInReport,
                    dirty = true,
                ),
            ),
        )
    }

    override suspend fun budgetsSnapshot(): List<Budget> =
        withContext(Dispatchers.Default) {
            database.budgets().active().map { it.toDomain() }
        }

    override suspend fun subcategoriesSnapshot(categoryId: String): List<Subcategory> =
        withContext(Dispatchers.Default) {
            database.subcategories().byCategory(categoryId).map { it.toDomain() }
        }

    override suspend fun allSubcategories(): List<Subcategory> =
        withContext(Dispatchers.Default) {
            database.subcategories().active().map { it.toDomain() }
        }

    override suspend fun tagsSnapshot(): List<Tag> =
        withContext(Dispatchers.Default) {
            database.tags().active().map { it.toDomain() }
        }

    /**
     * Метка создаётся локально и сразу становится «грязной» (`data_up = ''`),
     * чтобы `tags.insert` отправил её на сервер вместе со следующей синхронизацией.
     */
    override suspend fun createTag(name: String): Tag {
        val current = session.currentSession() ?: throw SessionExpiredException()
        val entity = TagEntity(
            id = newTagId(),
            name = name,
            status = ACTIVE,
            dataUp = "",
            uid = current.userId,
        )
        database.tags().upsert(listOf(entity))
        return entity.toDomain()
    }

    override suspend fun tagIdsForTransaction(transactionId: String): Set<String> =
        database.tagLinks().tagIds(transactionId).toSet()

    override suspend fun tagNamesFor(operationIds: Collection<String>): Map<String, List<String>> {
        if (operationIds.isEmpty()) return emptyMap()
        return withContext(Dispatchers.Default) {
            // Плейсхолдеры `IN (?)` ограничены размером стека SQLite: месяц режем на пачки.
            operationIds.distinct().chunked(TAG_QUERY_CHUNK).flatMap { chunk ->
                database.tagLinks().activeTagNames(chunk)
            }.groupBy({ it.operationId }, { it.name })
        }
    }

    override suspend fun replaceTagLinks(transactionId: String, tagIds: Set<String>) {
        val current = session.currentSession() ?: throw SessionExpiredException()
        val links = tagIds.sorted().map { tagId ->
            TagLinkEntity(
                id = newTagLinkId(),
                operationId = transactionId,
                tagId = tagId,
                status = ACTIVE,
                dataUp = "",
                uid = current.userId,
            )
        }
        database.withTransaction {
            database.tagLinks().deactivateForOperation(transactionId)
            if (links.isNotEmpty()) database.tagLinks().upsert(links)
        }
    }

    override suspend fun transaction(id: String): Transaction? =
        database.transactions().byId(id)?.toDomain()

    override suspend fun save(transaction: Transaction) {
        val current = session.currentSession() ?: throw SessionExpiredException()
        val prepared = transaction.copy(uid = transaction.uid.ifBlank { current.userId })
        database.transactions().upsert(listOf(prepared.toEntity()))
    }

    override suspend fun create(transaction: Transaction): String =
        createAll(listOf(transaction)).first()

    override suspend fun createAll(transactions: List<Transaction>): List<String> {
        if (transactions.isEmpty()) return emptyList()
        val current = session.currentSession() ?: throw SessionExpiredException()
        val base = System.currentTimeMillis()
        val time = Dates.nowTime()
        val prepared = transactions.mapIndexed { index, transaction ->
            transaction.copy(
                id = transaction.id.ifBlank { newId(base, index) },
                uid = transaction.uid.ifBlank { current.userId },
                time = transaction.time.ifBlank { time },
            ).toEntity()
        }
        database.transactions().upsert(prepared)
        return prepared.map { it.id }
    }

    /** Мягкое удаление, как в оригинале: status = 0 и пустой data_up для отправки. */
    override suspend fun softDelete(id: String) {
        val existing = database.transactions().byId(id) ?: return
        database.transactions().upsert(listOf(existing.copy(status = 0, dataUp = "")))
    }

    override suspend fun countTransactions(): Int = database.transactions().countActive()

    /**
     * `ID` пачки: миллисекунды сохранения + индекс строки — тот же приём, что `TimeStamp(i)`
     * в оригинале. При совпадении (две покупки в одну миллисекунду) добавляется суффикс.
     */
    private suspend fun newId(base: Long, index: Int): String {
        var candidate = "$base$index"
        var suffix = 0
        while (database.transactions().byId(candidate) != null) {
            suffix++
            candidate = "$base$index$suffix"
        }
        return candidate
    }

    /**
     * `ID` связи тега: миллисекунды + сквозной счётчик процесса. Позиции покупки из чека
     * сохраняются подряд в одну миллисекунду, поэтому одного индекса метки мало — иначе
     * связи разных позиций получали бы одинаковый `ID` и перетирали друг друга.
     */
    private fun newTagLinkId(): String = "${clock()}${tagLinkSequence.incrementAndGet()}"

    /** `ID` метки: миллисекунды, как `TimeStamp` в оригинале; при совпадении — суффикс. */
    private suspend fun newTagId(): String {
        val base = System.currentTimeMillis().toString()
        var candidate = base
        var suffix = 0
        while (database.tags().byId(candidate) != null) {
            suffix++
            candidate = "$base$suffix"
        }
        return candidate
    }

    private companion object {
        const val ACTIVE = 1

        /** Сквозной счётчик процесса для `ID` связей тегов. */
        val tagLinkSequence = AtomicLong()

        /** Размер пачки для `IN (?)`: меньше лимита переменных SQLite. */
        const val TAG_QUERY_CHUNK = 400
    }
}

/** Сессия истекла между открытием экрана и сохранением. */
class SessionExpiredException : Exception("session expired")
