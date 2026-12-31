package ru.procoins.reborn.domain.model

/** Лимит категории на период (`tb_budget`). `date` — начало периода. */
data class Budget(
    val id: String,
    val categoryId: String,
    val value: Double,
    val date: String,
    val status: Int = 1,
)

/** Остаток счёта: `balance` — в валюте счёта, `balanceDisplay` — в валюте отображения. */
data class AccountBalance(
    val account: Category,
    val balance: Double,
    val balanceDisplay: Double,
    val operationCount: Int,
)

/**
 * Тип счёта из серверного `KIND` (`tb_account`). Старые значения `SUBTYPE` тоже
 * понимаются: `bank_card`, `purse`, `saving_account` встречаются у перенесённых счетов.
 * Всё остальное, включая пустой вид, — [Other]: счёт не пропадает с экрана.
 *
 * [code] — значение, которое пишется и читается в `KIND`. Тип — это данные; то, какие типы
 * показывать одной раскрывашкой, задаёт [AccountGroupKind].
 */
enum class AccountType(val code: String) {
    Cash("cash"),
    BankCard("card"),
    BankAccount("bank"),
    Broker("broker"),
    Saving("saving"),
    Credit("credit"),
    Asset("asset"),
    Other("other"),
    ;

    companion object {
        fun of(kind: String): AccountType = when (kind.trim().lowercase()) {
            "cash" -> Cash
            "card", "bank_card" -> BankCard
            "bank", "purse" -> BankAccount
            "broker" -> Broker
            "saving", "saving_account" -> Saving
            "credit" -> Credit
            "asset" -> Asset
            else -> Other
        }
    }
}

/**
 * Группа счетов на экране. Порядок объявления — порядок раскрывашек:
 * «Карты и счета» → «Накопительные счета» → «Кредитные счета» → «Другие».
 *
 * Наличные, карты и общие счета сервер различает по `SUBTYPE`, но пользователю они нужны
 * одной группой: это деньги «на каждый день», в отличие от накоплений и кредитов.
 */
enum class AccountGroupKind {
    CardsAndAccounts,
    Saving,
    Credit,
    Other,
    ;

    companion object {
        fun of(type: AccountType): AccountGroupKind = when (type) {
            AccountType.Cash, AccountType.BankCard, AccountType.BankAccount -> CardsAndAccounts
            AccountType.Saving -> Saving
            AccountType.Credit -> Credit
            AccountType.Broker, AccountType.Asset, AccountType.Other -> Other
        }
    }
}

/** Счета одной группы; `totalDisplay` — сумма в валюте отображения. */
data class AccountGroup(
    val kind: AccountGroupKind,
    val accounts: List<AccountBalance>,
) {
    /** Test seam: сумма группы для теста группировки; экран сумму не показывает. */
    val totalDisplay: Double get() = accounts.sumOf { it.balanceDisplay }
}

/** Строка бюджета: план на период, факт и остаток в валюте отображения. */
data class BudgetLine(
    val categoryId: String,
    val name: String,
    val color: String,
    val plan: Double,
    val fact: Double,
    val remaining: Double,
    val progress: Float,
) {
    /** Лимит задан: ноль и отрицательный план — это «без бюджета», а не нулевой лимит. */
    val hasLimit: Boolean get() = plan > 0.0

    val overspent: Boolean get() = hasLimit && remaining < 0.0
}

/** Лимит категории в месячном обзоре бюджета: к строке бюджета добавлены иконка и процент. */
data class BudgetLimit(
    val categoryId: String,
    val name: String,
    val color: String,
    val icon: String,
    val plan: Double,
    val fact: Double,
    val remaining: Double,
    val progress: Float,
    val percent: Int,
    val overspent: Boolean,
)

/** Тревога месяца: перерасход или приближение к лимиту (≥80%). */
data class BudgetAlert(
    val categoryId: String,
    val name: String,
    val percent: Int,
    val overspent: Boolean,
    val overrun: Double,
)

/**
 * Месячный обзор бюджета — готовые числа для экрана «Бюджет»: итоги месяца, лимиты с
 * выполнением свыше 75% и тревоги. «На день» — остаток, распределённый на дни до конца месяца
 * (включая сегодня).
 */
data class BudgetMonthOverview(
    val month: MonthKey,
    val limit: Double,
    val spent: Double,
    val left: Double,
    val spentPercent: Int,
    val daysLeft: Int,
    val daily: Double,
    val topLimits: List<BudgetLimit>,
    val limitCount: Int,
    val alerts: List<BudgetAlert>,
) {
    /** Лимиты настроены: иначе экран показывает пустой месяц, а не нулевой бюджет. */
    val hasBudget: Boolean get() = limitCount > 0
}

/** Прогресс цели накопления. */
data class TargetProgress(
    val targetId: String,
    val name: String,
    val color: String,
    val goal: Double,
    val accumulated: Double,
    val remaining: Double,
    val progress: Float,
    val done: Boolean,
)

enum class DebtDirection { IOwe, OwedToMe }

/** Итог по долговой категории: сколько занято, сколько погашено, сколько осталось. */
data class DebtSummary(
    val debtId: String,
    val name: String,
    val direction: DebtDirection,
    val principal: Double,
    val repaid: Double,
    val remaining: Double,
)

/**
 * Операция в карточке счёта. Сумма уже приведена к валюте отображения и всегда положительна:
 * направление задаёт [incoming], иначе знак пришлось бы угадывать по виду операции — перевод
 * бывает и входящим, и исходящим.
 */
data class AccountOperation(
    val id: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val incoming: Boolean,
    val date: String,
    val time: String,
)

/** День карточки счёта: операции по времени и нетто за день (доходы минус расходы). */
data class AccountDayGroup(
    val date: String,
    val total: Double,
    val operations: List<AccountOperation>,
)

/** Карточка счёта: остаток в валюте счёта и последние операции текущего месяца по дням. */
data class AccountCard(
    val account: Category,
    val balance: Double,
    val days: List<AccountDayGroup>,
    /** У счёта есть активные операции за любой месяц — тогда доступна кнопка «Все операции». */
    val hasOperations: Boolean,
)

/** Период статистики, как в оригинальном экране «Статистика». */
enum class StatPeriod { Day, Week, Month, Quarter, Year, AllTime, Custom }

data class PeriodRange(val from: String, val to: String)

data class PeriodComparison(
    val from: String,
    val to: String,
    val income: Double,
    val expense: Double,
    val incomeDelta: Double,
    val expenseDelta: Double,
)

data class StatisticsSnapshot(
    val period: StatPeriod,
    val from: String,
    val to: String,
    val income: Double,
    val expense: Double,
    val balance: Double,
    val previous: PeriodComparison?,
    val categories: List<CategorySlice>,
)
