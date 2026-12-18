package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.repository.LedgerRepository
import ru.procoins.reborn.domain.repository.SessionRepository

class ObserveMonthTransactionsUseCase(private val ledger: LedgerRepository) {
    operator fun invoke(month: MonthKey): Flow<List<Transaction>> = ledger.observeTransactions(month)
}

class ObserveCategoriesUseCase(private val ledger: LedgerRepository) {
    operator fun invoke(): Flow<List<Category>> = ledger.observeCategories()
}

class ObserveSubcategoriesUseCase(private val ledger: LedgerRepository) {
    operator fun invoke(): Flow<List<Subcategory>> = ledger.observeSubcategories()
}

/** Метки операций месяца: строка списка показывает их рядом с категорией. */
class LoadOperationTagsUseCase(private val ledger: LedgerRepository) {
    suspend operator fun invoke(operationIds: Collection<String>): Map<String, List<String>> =
        ledger.tagNamesFor(operationIds)
}

/** Один снимок всей локальной базы, нужный для денежных расчётов. */
data class LedgerSnapshot(
    val transactions: List<Transaction>,
    val categories: List<Category>,
    val subcategories: List<Subcategory>,
    val rates: Map<String, Double>,
    val budgets: List<Budget> = emptyList(),
)

class LoadLedgerSnapshotUseCase(
    private val ledger: LedgerRepository,
    private val session: SessionRepository,
) {
    suspend operator fun invoke(): LedgerSnapshot = coroutineScope {
        val transactions = async { ledger.transactionsSnapshot() }
        val categories = async { ledger.categoriesSnapshot() }
        val subcategories = async { ledger.allSubcategories() }
        val budgets = async { ledger.budgetsSnapshot() }
        val rates = async { Money.completeRates(session.cachedRates()) }
        LedgerSnapshot(
            transactions = transactions.await(),
            categories = categories.await(),
            subcategories = subcategories.await(),
            rates = rates.await(),
            budgets = budgets.await(),
        )
    }
}

/**
 * Один снимок базы на приложение: Обзор, Аналитика и Планы читают его вместо трёх
 * независимых `SELECT *` по 19 тысячам операций.
 *
 * [version] растёт, когда меняются таблицы, из которых собран снимок (Room `InvalidationTracker`),
 * и когда синхронизация/курсы обновили данные. Экраны подписаны на [version] и пересчитывают
 * себя, поэтому снимок не устаревает. Потребителей может быть несколько — загрузка одна
 * ([Mutex]), а ошибка загрузки не кэшируется: следующий вызов повторит попытку.
 */
class LedgerSnapshotCache(
    private val load: suspend () -> LedgerSnapshot,
    changes: Flow<Unit>,
    scope: CoroutineScope,
) {

    private val mutex = Mutex()

    private val _version = MutableStateFlow(0L)

    /** Номер актуальной версии данных: эмитится при каждом изменении базы. */
    val version: StateFlow<Long> = _version.asStateFlow()

    @Volatile
    private var cached: LedgerSnapshot? = null

    init {
        scope.launch {
            changes.collect { invalidate() }
        }
    }

    /** Сбрасывает снимок: следующий [get] перечитает базу. */
    fun invalidate() {
        cached = null
        _version.update { it + 1 }
    }

    suspend fun get(): LedgerSnapshot {
        cached?.let { return it }
        val versionBefore = _version.value
        return mutex.withLock {
            cached?.let { return@withLock it }
            val loaded = load()
            // Если база изменилась, пока читали, — не кэшируем: иначе вернём устаревший снимок
            // и уже не узнаем об изменении (эмит версии прошёл до записи в кэш).
            if (_version.value == versionBefore) cached = loaded
            loaded
        }
    }
}
