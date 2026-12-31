package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CancellationException
import ru.procoins.reborn.domain.model.AccountBalance
import ru.procoins.reborn.domain.model.AccountCard
import ru.procoins.reborn.domain.model.AccountDayGroup
import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountGroup
import ru.procoins.reborn.domain.model.AccountGroupKind
import ru.procoins.reborn.domain.model.AccountOperation
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.AnalyticsSnapshot
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.CategorySlice
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.LedgerMath
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.MonthPoint
import ru.procoins.reborn.domain.model.MonthSummary
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.AccountSyncRepository
import ru.procoins.reborn.domain.repository.LedgerRepository
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToLong

/** Серверный `tb_category.TYPE` счёта: в общий баланс входит только `purse`. */
private const val ACCOUNT_IN_BALANCE = "purse"
private const val ACCOUNT_OUT_OF_BALANCE = "purse_done"
private const val BALANCE_EPSILON = 0.005

/**
 * Доходы, расходы и сумма остатков счетов за один месяц. Доменный расчёт без экрана
 * (test seam, `AGENTS.md` §9): Обзор заменён быстрым вводом, правило остаётся контрактом.
 */
class BuildMonthSummaryUseCase {

    operator fun invoke(
        monthTransactions: List<Transaction>,
        allTransactions: List<Transaction>,
        categories: List<Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): MonthSummary {
        val byId = categories.associateBy { it.id }
        // Как в оригинале (`Units/Balance`): в общий остаток входят только счета `purse`,
        // а `purse_done` — счёт, выключенный переключателем «Учитывать в балансе».
        val accounts = categories.filter { it.isAccount && it.rawType == ACCOUNT_IN_BALANCE }
        val totalBalance = accounts.sumOf { account ->
            Money.convertBetween(
                amount = LedgerMath.balance(account, allTransactions),
                from = account.currency,
                to = displayCurrency,
                rates = rates,
            )
        }
        return MonthSummary(
            income = LedgerMath.income(monthTransactions, byId, displayCurrency, rates),
            expense = LedgerMath.expense(monthTransactions, byId, displayCurrency, rates),
            totalBalance = totalBalance,
        )
    }
}

/** Остатки всех активных счетов. */
class BuildAccountsUseCase {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): List<AccountBalance> = categories
        .filter { it.isAccount }
        .sortedWith(compareBy({ it.position }, { it.name }))
        .map { account ->
            val balance = LedgerMath.balance(account, transactions)
            AccountBalance(
                account = account,
                balance = balance,
                balanceDisplay = Money.convertBetween(balance, account.currency, displayCurrency, rates),
                operationCount = LedgerMath.operationCount(account.id, transactions),
            )
        }
}

/**
 * Группы счетов: доменный расчёт без экрана в Core (test seam, AGENTS.md §9) — Обзор заменён
 * быстрым вводом, но правило группировки остаётся контрактом серверных `SUBTYPE`.
 * Серверный `SUBTYPE` сначала превращается в [AccountType], затем
 * в [AccountGroupKind]: наличные, карты и общие счета сходятся в «Карты и счета».
 * Порядок групп фиксирован [AccountGroupKind] — не зависит от `POSITION`; внутри группы
 * счёт идёт по `POSITION`, затем по имени (как в оригинале).
 */
class BuildAccountGroupsUseCase {

    operator fun invoke(accounts: List<AccountBalance>): List<AccountGroup> =
        AccountGroupKind.entries.mapNotNull { kind ->
            val group = accounts
                .filter { AccountGroupKind.of(AccountType.of(it.account.subtype)) == kind }
                .sortedWith(compareBy({ it.account.position }, { it.account.name }))
            if (group.isEmpty()) null else AccountGroup(kind = kind, accounts = group)
        }
}

/**
 * Ручное перемещение счёта на любую позицию внутри его группы — доменный расчёт без экрана
 * в Core (test seam, AGENTS.md §9): экрана перемещения после отказа от Обзора нет.
 *
 * Меняются только `POSITION` счетов группы, которым новый порядок действительно сдвинул
 * позицию (и `DATA_UP = ''`, чтобы порядок ушёл на сервер). Если сервер когда-то прислал
 * одинаковые позиции, сортировка упадёт на имя, поэтому такие группы один раз нумеруются
 * подряд по фактическому порядку. За границу группы перемещение не выходит: перевод счёта
 * в чужую группу — это смена `SUBTYPE`/группы, а не порядка.
 */
class MoveAccountUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(
        groups: List<AccountGroup>,
        accountId: String,
        toIndex: Int,
    ): Boolean {
        val group = groups.firstOrNull { group ->
            group.accounts.any { it.account.id == accountId }
        } ?: return false
        val reordered = reorder(groups, accountId, toIndex) ?: return false
        val movedGroup = reordered.first { it.kind == group.kind }

        val positionsAreUnique = group.accounts.map { it.account.position }.distinct().size == group.accounts.size
        val updates = if (positionsAreUnique) {
            // Позиции группы по возрастанию — это слоты в текущем порядке. Ставим счёт
            // в слот новой позиции: двигаются только строки, которые реально сдвинулись.
            val slots = group.accounts.map { it.account.position }.sorted()
            movedGroup.accounts.mapIndexedNotNull { index, balance ->
                val position = slots[index]
                if (balance.account.position == position) null else balance.account.id to position
            }.toMap()
        } else {
            reordered.flatMap { it.accounts }
                .mapIndexedNotNull { position, balance ->
                    if (balance.account.position == position) null else balance.account.id to position
                }
                .toMap()
        }
        if (updates.isEmpty()) return false
        return try {
            ledger.updateAccountPositions(updates)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        /**
         * Чистый новый порядок групп без записи в базу: им пользуются и use case,
         * и ViewModel для мгновенной перерисовки до прихода Room.
         * `null` — счёт не найден, позиция вне группы или перемещение ничего не меняет.
         */
        fun reorder(
            groups: List<AccountGroup>,
            accountId: String,
            toIndex: Int,
        ): List<AccountGroup>? {
            val group = groups.firstOrNull { group ->
                group.accounts.any { it.account.id == accountId }
            } ?: return null
            val from = group.accounts.indexOfFirst { it.account.id == accountId }
            if (from < 0 || toIndex !in group.accounts.indices || toIndex == from) return null
            val reordered = group.accounts.toMutableList().apply { add(toIndex, removeAt(from)) }
            return groups.map { if (it.kind == group.kind) group.copy(accounts = reordered) else it }
        }
    }
}

/**
 * Расходы по категориям с долями. `name == null` — категория не найдена, текст подставит UI.
 * Суммы берутся через [LedgerMath.displayAmount], поэтому мультивалютность не «плывёт».
 */
class BuildCategoryStructureUseCase {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): List<CategorySlice> {
        val byId = categories.associateBy { it.id }
        val grouped = transactions
            .asSequence()
            .filter {
                it.kind == TransactionKind.Expense &&
                    LedgerMath.isReportable(it, byId)
            }
            .groupBy { it.categoryId }

        val slices = grouped.map { (categoryId, list) ->
            CategorySlice(
                categoryId = categoryId,
                name = byId[categoryId]?.name,
                color = byId[categoryId]?.color.orEmpty(),
                amount = list.sumOf { LedgerMath.displayAmount(it, byId, displayCurrency, rates) },
                share = 0f,
            )
        }
            .filter { it.amount > 0.0 }
            .sortedByDescending { it.amount }

        val total = slices.sumOf { it.amount }
        if (total <= 0.0) return slices
        return slices.map { it.copy(share = (it.amount / total).toFloat()) }
    }
}

/**
 * Точки для графика и структура расходов за выбранный период.
 *
 * Период задаётся списком месяцев; [from]/[to] отсекают неполные месяцы, когда выбран
 * произвольный диапазон дат: без них «среднее в день» считалось бы по полным месяцам.
 */
class BuildAnalyticsUseCase(
    private val buildStructure: BuildCategoryStructureUseCase,
) {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
        months: List<MonthKey>,
        from: LocalDate? = null,
        to: LocalDate? = null,
    ): AnalyticsSnapshot {
        val byId = categories.associateBy { it.id }
        val scoped = if (from == null && to == null) {
            transactions
        } else {
            transactions.filter { transaction ->
                val date = Dates.parse(transaction.date) ?: return@filter false
                (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to))
            }
        }
        val byMonth = scoped
            .mapNotNull { transaction -> MonthKey.of(transaction.date)?.let { it to transaction } }
            .groupBy({ it.first }, { it.second })

        val points = months.map { month ->
            val list = byMonth[month].orEmpty()
            MonthPoint(
                month = month,
                income = LedgerMath.income(list, byId, displayCurrency, rates),
                expense = LedgerMath.expense(list, byId, displayCurrency, rates),
            )
        }

        val periodTransactions = months.flatMap { byMonth[it].orEmpty() }
        val structure = buildStructure(periodTransactions, categories, displayCurrency, rates)
        val totalExpense = structure.sumOf { it.amount }
        val totalIncome = LedgerMath.income(periodTransactions, byId, displayCurrency, rates)
        val days = if (from != null && to != null) {
            ChronoUnit.DAYS.between(from, to).toInt() + 1
        } else {
            months.sumOf { YearMonth.of(it.year, it.month).lengthOfMonth() }
        }.coerceAtLeast(1)

        return AnalyticsSnapshot(
            months = points,
            structure = structure,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            averageExpensePerDay = totalExpense / days,
            operationCount = periodTransactions.count { LedgerMath.isReportable(it, byId) },
        )
    }
}

/** Итог сохранения счёта (правка или создание): имя обязательно, баланс и валюта проверяются. */
sealed interface AccountUpdateResult {
    /** Успех. [account] — обновлённый счёт (правка); `null` — новый счёт (id присвоил репозиторий). */
    data class Saved(val account: Category? = null) : AccountUpdateResult
    data object InvalidName : AccountUpdateResult
    data object InvalidBalance : AccountUpdateResult
    data object InvalidCurrency : AccountUpdateResult
    data class Failed(val error: AppError) : AccountUpdateResult
}

/**
 * Правка счёта из шторки: имя, тип из `KIND`, иконка из tb_icon, валюта, текущий баланс,
 * участие в общем балансе и в отчётах.
 */
data class AccountEdit(
    val name: String,
    val kind: AccountType,
    val iconId: String,
    val currency: String,
    val balance: Double,
    val includeInBalance: Boolean,
    val showInReport: Boolean,
)

/**
 * Правка счёта. `OPENING_BALANCE_MINOR` — начальный остаток; введённый текущий баланс — это он
 * плюс операции, поэтому меняется только начальный остаток на разницу: история операций и их
 * суммы не пересчитываются. Строка становится «грязной» и уходит на сервер (PATCH) ближайшей
 * синхронизацией; архив, позиция и версия при этом не меняются.
 */
/**
 * Создание счёта из экрана добавления: те же правила имени, баланса и валюты, что у правки;
 * запись ложится в локальный кэш и уходит на сервер (`POST tb_account`) при синхронизации.
 */
class CreateAccountUseCase(private val accounts: AccountSyncRepository) {

    suspend operator fun invoke(draft: AccountDraft): AccountUpdateResult {
        val cleanName = draft.name.trim()
        if (cleanName.isEmpty()) return AccountUpdateResult.InvalidName
        if (!draft.balance.isFinite()) return AccountUpdateResult.InvalidBalance
        val currency = draft.currency.trim().uppercase()
        if (currency.isEmpty()) return AccountUpdateResult.InvalidCurrency
        return when (val result = accounts.create(draft.copy(name = cleanName, currency = currency))) {
            is ApiResult.Ok -> AccountUpdateResult.Saved()
            is ApiResult.Failure -> AccountUpdateResult.Failed(result.error)
        }
    }
}

class UpdateAccountUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(
        accountId: String,
        edit: AccountEdit,
        transactions: List<Transaction>,
    ): AccountUpdateResult {
        val cleanName = edit.name.trim()
        if (cleanName.isEmpty()) return AccountUpdateResult.InvalidName
        if (!edit.balance.isFinite()) return AccountUpdateResult.InvalidBalance
        val currency = edit.currency.trim()
        if (currency.isEmpty()) return AccountUpdateResult.InvalidCurrency
        return try {
            val account = ledger.categoriesSnapshot()
                .firstOrNull { it.id == accountId && it.isAccount }
                ?: return AccountUpdateResult.Failed(AppError.NotFound)
            val currentBalance = LedgerMath.balance(account, transactions)
            val delta = edit.balance - currentBalance
            // Поле показывает остаток с точностью до копейки: сохранение без правки
            // баланса не должно сдвигать `VALUE` на хвост double-погрешности.
            val value = if (abs(delta) < BALANCE_EPSILON) account.value else account.value + delta
            ledger.updateAccount(
                id = accountId,
                name = cleanName,
                kind = edit.kind.code,
                iconId = edit.iconId.trim(),
                currency = currency,
                openingBalanceMinor = (value * 100.0).roundToLong(),
                includeInBalance = edit.includeInBalance,
                showInReport = edit.showInReport,
            )
            AccountUpdateResult.Saved(
                account = account.copy(
                    name = cleanName,
                    subtype = edit.kind.code,
                    icon = edit.iconId.trim(),
                    currency = currency,
                    value = value,
                    rawType = if (edit.includeInBalance) ACCOUNT_IN_BALANCE else ACCOUNT_OUT_OF_BALANCE,
                    showInReport = edit.showInReport,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AccountUpdateResult.Failed(AppError.Unexpected(e.message))
        }
    }
}

/**
 * Карточка счёта: последние операции текущего месяца по дням и остаток.
 *
 * Операция принадлежит счёту с двух сторон: у расхода и перевода «откуда» — это `FROMCATEGORY`
 * (`accountId`), у дохода и входящего перевода — `CATEGORY` (`categoryId`). Поэтому направление
 * определяется тем, какая из сторон равна счёту, а не видом операции: перевод бывает оба.
 * Суммы приводятся к валюте отображения тем же [LedgerMath.displayAmount], что и в списках.
 *
 * В список попадают только активные операции текущего месяца [today]; старые месяцы остаются
 * доступны через «Показать все операции», поэтому карточка помнит, есть ли операции вообще.
 */
class BuildAccountCardUseCase {

    operator fun invoke(
        account: Category,
        transactions: List<Transaction>,
        categories: List<Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
        today: LocalDate,
        limit: Int = RECENT_LIMIT,
    ): AccountCard {
        val byId = categories.associateBy { it.id }
        val month = MonthKey.of(today)
        val accountOperations = transactions.filter {
            it.isActive && (it.categoryId == account.id || it.accountId == account.id)
        }
        val recent = accountOperations.asSequence()
            .filter { MonthKey.of(it.date) == month }
            // Порядок как в списке операций: сначала поздние даты, внутри дня — позднее время.
            .sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.time })
            .take(limit.coerceAtLeast(0))
            .map { it.toAccountOperation(account.id, byId, displayCurrency, rates) }
            .toList()

        // `groupBy` сохраняет порядок встречи, а операции уже отсортированы по убыванию даты.
        val days = recent.groupBy { it.date }.map { (date, operations) ->
            AccountDayGroup(
                date = date,
                total = operations.sumOf { if (it.incoming) it.amount else -it.amount },
                operations = operations,
            )
        }
        return AccountCard(
            account = account,
            balance = LedgerMath.balance(account, transactions),
            days = days,
            hasOperations = accountOperations.isNotEmpty(),
        )
    }

    private fun Transaction.toAccountOperation(
        accountId: String,
        categories: Map<String, Category>,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): AccountOperation {
        val incoming = categoryId == accountId
        val counterpart = categories[if (incoming) this.accountId else categoryId]
        val detail = description.trim()
        return AccountOperation(
            id = id,
            // Описание точнее контрагента; пустой заголовок UI заменит канонической строкой.
            title = detail.ifEmpty { counterpart?.name.orEmpty() },
            subtitle = if (detail.isNotEmpty()) counterpart?.name.orEmpty() else "",
            amount = LedgerMath.displayAmount(this, categories, displayCurrency, rates),
            incoming = incoming,
            date = date,
            time = time,
        )
    }

    companion object {
        /** Сколько последних операций показывает карточка; за остальными ведёт «Все операции». */
        const val RECENT_LIMIT = 10
    }
}
