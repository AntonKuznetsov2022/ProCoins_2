package ru.procoins.reborn.domain.usecase

import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.BudgetLine
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.domain.model.LedgerMath
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.CategorySyncRepository

/**
 * Предзаполнение формы операции из жеста быстрого ввода. Слоты совпадают со слотами
 * `resolveFormSelection` в форме: у расхода «статья» — цель жеста, «счёт» — источник;
 * у перевода «счёт» и «приёмник» — обе монеты; у поступления «статья» — источник дохода,
 * «приёмник» — счёт зачисления. Форма сама провалидирует значения против справочников.
 */
data class QuickAddPrefill(
    val kind: TransactionKind,
    val categoryId: String,
    val accountId: String,
    val destinationId: String,
)

/**
 * Пара «источник → цель» из жеста быстрого ввода превращается в вид операции и предзаполнение
 * формы — механика CoinKeeper в токенах GoPinkMoney:
 *
 * - счёт → категория расхода = расход;
 * - счёт → счёт = перевод (тот же счёт — не операция);
 * - источник дохода → счёт = поступление.
 *
 * `null` — пара невалидна: жест не подсвечивает такую цель и дроп в неё не принимается
 * (категория → категория, доход → категория и т.д.).
 */
fun resolveQuickAdd(source: Category, target: Category): QuickAddPrefill? = when {
    source.isAccount && target.isExpense -> QuickAddPrefill(
        kind = TransactionKind.Expense,
        categoryId = target.id,
        accountId = source.id,
        destinationId = "",
    )

    source.isAccount && target.isAccount && source.id != target.id -> QuickAddPrefill(
        kind = TransactionKind.Transfer,
        categoryId = "",
        accountId = source.id,
        destinationId = target.id,
    )

    source.isIncome && target.isAccount -> QuickAddPrefill(
        kind = TransactionKind.Income,
        categoryId = source.id,
        accountId = "",
        destinationId = target.id,
    )

    else -> null
}

/** Поступление на доске быстрого ввода: активный источник дохода и его факт за период. */
data class QuickAddIncome(
    val category: Category,
    val amount: Double,
)

/**
 * Доходы доски быстрого ввода. Факт считается через [LedgerMath.incomeFact] по окну
 * бюджетного периода; порядок — `POSITION`, затем имя, неактивные источники не попадают.
 */
class BuildQuickAddIncomesUseCase {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        periodStart: String,
        today: String,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): List<QuickAddIncome> {
        val monthTransactions = transactions.filter { it.isActive && it.date in periodStart..today }
        val categoriesById = categories.associateBy { it.id }
        return categories
            .filter { it.isIncome && it.status == 1 }
            .sortedWith(compareBy({ it.position }, { it.name }))
            .map { source ->
                QuickAddIncome(
                    category = source,
                    amount = LedgerMath.incomeFact(
                        sourceId = source.id,
                        transactions = monthTransactions,
                        categories = categoriesById,
                        displayCurrency = displayCurrency,
                        rates = rates,
                    ),
                )
            }
    }
}

/**
 * Ячейки категорий расходов для доски быстрого ввода. В отличие от [BuildBudgetsUseCase]
 * не выбрасывает категории без лимита: тратить можно и без бюджета, поэтому такая ячейка
 * остаётся целью жеста — без заливки кольца и процента, но с общим обрамлением (`plan = 0`).
 * Порядок `POSITION`, затем имя — как в оригинале; неактивные категории на доску не попадают.
 */
/** Итог создания статьи: имя обязательно, вид — только расход или доход. */
sealed interface CategoryCreateResult {
    data object Saved : CategoryCreateResult
    data object InvalidName : CategoryCreateResult
    data object InvalidKind : CategoryCreateResult
    data class Failed(val error: AppError) : CategoryCreateResult
}

/**
 * Создание статьи из экрана добавления: строка сразу ложится в локальную categories и
 * уходит на сервер (`POST tb_category`) при синхронизации — доска видит статью без сети.
 */
class CreateCategoryUseCase(private val categories: CategorySyncRepository) {

    suspend operator fun invoke(
        kind: CategoryKind,
        name: String,
        iconId: String,
    ): CategoryCreateResult {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return CategoryCreateResult.InvalidName
        if (kind != CategoryKind.Expense && kind != CategoryKind.Income) {
            return CategoryCreateResult.InvalidKind
        }
        return when (val result = categories.create(kind, cleanName, iconId.trim())) {
            is ApiResult.Ok -> CategoryCreateResult.Saved
            is ApiResult.Failure -> CategoryCreateResult.Failed(result.error)
        }
    }
}

class BuildQuickAddCellsUseCase(private val buildBudgets: BuildBudgetsUseCase) {

    operator fun invoke(
        transactions: List<Transaction>,
        categories: List<Category>,
        budgets: List<Budget>,
        periodStart: String,
        today: String,
        displayCurrency: String,
        rates: Map<String, Double>,
    ): List<BudgetLine> {
        val budgetLines = buildBudgets(
            transactions = transactions,
            categories = categories,
            budgets = budgets,
            periodStart = periodStart,
            today = today,
            displayCurrency = displayCurrency,
            rates = rates,
        ).associateBy { it.categoryId }
        return categories
            .filter { it.isExpense && it.status == 1 }
            .sortedWith(compareBy({ it.position }, { it.name }))
            .map { category ->
                budgetLines[category.id] ?: BudgetLine(
                    categoryId = category.id,
                    name = category.name,
                    color = category.color,
                    plan = 0.0,
                    fact = 0.0,
                    remaining = 0.0,
                    progress = 0f,
                )
            }
    }
}
