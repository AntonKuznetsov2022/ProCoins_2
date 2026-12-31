package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.LedgerIcon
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
    /** Глобальный справочник tb_icon: по нему рисуются иконки счетов и выбор в шторке. */
    val icons: List<LedgerIcon> = emptyList(),
)

class LoadLedgerSnapshotUseCase(
    private val ledger: LedgerRepository,
    private val session: SessionRepository,
) {
    suspend operator fun invoke(): LedgerSnapshot = coroutineScope {
        val transactions = async { ledger.transactionsSnapshot() }
        val categories = async { ledger.categoriesSnapshot() }
        val icons = async { ledger.iconsSnapshot() }
        val subcategories = async { ledger.allSubcategories() }
        val budgets = async { ledger.budgetsSnapshot() }
        val rates = async { Money.completeRates(session.cachedRates()) }
        LedgerSnapshot(
            transactions = transactions.await(),
            categories = categories.await(),
            subcategories = subcategories.await(),
            rates = rates.await(),
            budgets = budgets.await(),
            icons = icons.await(),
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
/**
 * Свежий снимок после локальной правки. Экран, который показывает измененные данные,
 * обновляет по нему состояние и вызывает [markApplied]; правка ждёт подтверждения, чтобы
 * не закрыться раньше, чем данные на экране.
 */
class LocalSnapshot(
    val snapshot: LedgerSnapshot,
    val version: Long,
    private val applied: CompletableDeferred<Unit>,
) {
    fun markApplied() {
        applied.complete(Unit)
    }
}

class LedgerSnapshotCache(
    private val load: suspend () -> LedgerSnapshot,
    changes: Flow<Unit>,
    scope: CoroutineScope,
) {

    private val mutex = Mutex()

    private val _version = MutableStateFlow(0L)

    /** Номер актуальной версии данных: эмитится при каждом изменении базы. */
    val version: StateFlow<Long> = _version.asStateFlow()

    private val _localSnapshots = MutableSharedFlow<LocalSnapshot>()

    /**
     * Свежий снимок после локальной правки из экрана: доска получает его сразу, еще пока
     * экран правки открыт, и не показывает старые значения первым кадром после возврата.
     */
    val localSnapshots: SharedFlow<LocalSnapshot> = _localSnapshots.asSharedFlow()

    private val _accountEdits = MutableSharedFlow<Category>()

    /**
     * Изменённый счёт после правки. В отличие от [localSnapshots] не несёт весь снимок:
     * доска обновляет одну плитку счёта и не перечитывает базу.
     */
    val accountEdits: SharedFlow<Category> = _accountEdits.asSharedFlow()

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

    /**
     * Перечитывает базу после локальной записи и отдаёт новый снимок подписчикам
     * [localSnapshots]. Вызывается экраном правки до возврата на предыдущий экран:
     * к первому кадру после возврата данные уже актуальны.
     */
    suspend fun refreshLocal(): LedgerSnapshot {
        invalidate()
        val version = _version.value
        val snapshot = get()
        val applied = CompletableDeferred<Unit>()
        val hasSubscribers = _localSnapshots.subscriptionCount.value > 0
        _localSnapshots.emit(LocalSnapshot(snapshot, version, applied))
        if (hasSubscribers) applied.await()
        return snapshot
    }

    /**
     * Отдаёт изменённый счёт доске без перечитки базы: правка одной плитки не платит за
     * загрузку всех операций. Снимок сбрасывается — другие экраны перечитают его при заходе.
     */
    suspend fun publishAccountEdit(account: Category) {
        invalidate()
        _accountEdits.emit(account)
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
