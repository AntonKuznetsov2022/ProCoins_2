package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.NewTransaction
import ru.procoins.reborn.domain.model.SaveTransactionResult
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionFactory
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.model.TransactionValidation
import ru.procoins.reborn.domain.repository.LedgerRepository

/** Всё, что нужно форме операции при открытии. */
data class TransactionFormData(
    val transaction: Transaction?,
    val kind: TransactionKind,
    val accounts: List<Category>,
    val categories: List<Category>,
    val destinations: List<Category>,
    /** Остатки счетов в валюте счёта: их показывает шторка выбора во всех видах операции. */
    val accountBalances: Map<String, Double> = emptyMap(),
    val subcategories: List<Subcategory>,
    /** Активные метки, отсортированные по алфавиту. */
    val tags: List<Tag>,
    /** Метки, которые уже стоят на редактируемой операции. */
    val selectedTagIds: Set<String>,
    val today: String,
    val currency: String,
    /** Счёт по умолчанию из настроек: форма подставит его новой операции, если он есть. */
    val defaultAccountId: String? = null,
    /** Позиции покупки, разнесённой по статьям; пусто — обычная операция. */
    val parts: List<Transaction> = emptyList(),
    /** Все активные категории: смена вида операции фильтрует их без нового запроса. */
    val allCategories: List<Category> = emptyList(),
)

class LoadTransactionFormUseCase(
    private val ledger: LedgerRepository,
    private val loadDefaultAccountId: suspend () -> String? = { null },
) {

    suspend operator fun invoke(transactionId: String?, splitId: String? = null): TransactionFormData =
        coroutineScope {
            // Справочники, метки и операция не зависят друг от друга: читаются параллельно,
            // форма не ждёт сумму последовательных запросов к базе.
            val allAsync = async { ledger.categoriesSnapshot() }
            val defaultAccountAsync = async { loadDefaultAccountId() }
            val tagsAsync = async { ledger.tagsSnapshot().sortedByName { it.name } }
            // Покупку правим по её позициям: счёт, дата и метки у них общие. Читаются только
            // строки группы, а не вся база операций.
            val partsAsync = async { splitId?.let { group -> ledger.splitPurchase(group) }.orEmpty() }
            val byIdAsync = async { transactionId?.let { ledger.transaction(it) } }
            val transactionsAsync = async { ledger.transactionsSnapshot() }

            val all = allAsync.await()
            val accounts = all.filter { it.isAccount }.sortedWith(compareBy({ it.position }, { it.name }))
            val targets = all.filter { it.isTarget }.sortedWith(compareBy({ it.position }, { it.name }))
            val parts = partsAsync.await()
            val transaction = parts.firstOrNull() ?: byIdAsync.await()
            val kind = transaction?.kind
                ?.takeIf { it == TransactionKind.Income || it == TransactionKind.Transfer }
                ?: TransactionKind.Expense

            val categoryId = when (kind) {
                TransactionKind.Income -> transaction?.accountId.orEmpty()
                TransactionKind.Expense -> transaction?.categoryId.orEmpty()
                else -> ""
            }
            val accountId = when (kind) {
                TransactionKind.Expense, TransactionKind.Transfer -> transaction?.accountId.orEmpty()
                else -> ""
            }
            val destinationId = when (kind) {
                TransactionKind.Income -> transaction?.categoryId.orEmpty()
                TransactionKind.Transfer -> transaction?.categoryId.orEmpty()
                else -> ""
            }
            val categories = categoriesFor(kind, all)
            val currency = when (kind) {
                TransactionKind.Expense -> all.firstOrNull { it.id == accountId }?.currency
                TransactionKind.Income -> all.firstOrNull { it.id == categoryId }?.currency
                else -> all.firstOrNull { it.id == accountId }?.currency
            } ?: Money.BASE_CURRENCY
            val selectedCategory = categoryId.ifBlank { categories.firstOrNull()?.id.orEmpty() }
            // Подкатегории и метки операции зависят от операции и выбранной статьи —
            // стартуют после них, но параллельно друг другу.
            val subcategoriesAsync = async {
                if (selectedCategory.isBlank()) {
                    emptyList()
                } else {
                    ledger.subcategoriesSnapshot(selectedCategory).sortedByName { it.name }
                }
            }
            // У покупки метки собираются со всех позиций: прежняя версия оставляла метку
            // только на части строк, и форма, читая первую позицию, показывала «нет меток»
            // и при сохранении снимала метки со всей покупки.
            val selectedTagIdsAsync = async {
                val ids = if (parts.isNotEmpty()) parts.map { it.id } else listOfNotNull(transaction?.id)
                ids.flatMap { ledger.tagIdsForTransaction(it) }.toSet()
            }
            val accountBalances = BuildAccountsUseCase()(
                transactions = transactionsAsync.await(),
                categories = all,
                displayCurrency = Money.BASE_CURRENCY,
                rates = mapOf(Money.BASE_CURRENCY to 1.0),
            ).associate { it.account.id to it.balance }

            TransactionFormData(
                transaction = transaction,
                kind = kind,
                accounts = accounts,
                categories = categories,
                destinations = (accounts + targets).sortedWith(compareBy({ it.position }, { it.name })),
                accountBalances = accountBalances,
                subcategories = subcategoriesAsync.await(),
                tags = tagsAsync.await(),
                selectedTagIds = selectedTagIdsAsync.await(),
                today = Dates.today(),
                currency = currency,
                defaultAccountId = defaultAccountAsync.await(),
                parts = parts,
                allCategories = all,
            )
        }
}

/**
 * Все подкатегории сразу. Нужны форме покупки по чеку: позицию можно перенести в другую статью,
 * и подкатегории для неё должны быть под рукой без запроса при каждом переключении.
 */
class LoadAllSubcategoriesUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(): List<Subcategory> = ledger.allSubcategories().sortedByName { it.name }
}

/**
 * Статьи вида операции из полного списка категорий. Локальная фильтрация вместо запроса:
 * форме при смене вида достаточно уже загруженного списка.
 */
internal fun categoriesFor(kind: TransactionKind, all: List<Category>): List<Category> = when (kind) {
    TransactionKind.Expense -> all.filter { it.isExpense }
    TransactionKind.Income -> all.filter { it.isIncome }
    else -> emptyList()
}.sortedByName { it.name }

/**
 * Алфавитный порядок без учёта регистра. `position` с сервера — порядок оригинального
 * приложения, а в форме пользователю проще искать статьи и подкатегории по названию.
 */
private fun <T> List<T>.sortedByName(name: (T) -> String): List<T> =
    sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, name))

/**
 * Новая метка из формы операции. Имя чистится от лишних пробелов и обрезается по лимиту
 * (в оригинальном приложении `tb_tags.NAME` короткое). Если метка с таким именем уже есть,
 * возвращается она: дубли в списке выбора только мешают, а сервер хранит метки по `ID`.
 *
 * @return созданная или найденная метка; `null`, если после чистки имени не осталось.
 */
class CreateTagUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(rawName: String): Tag? {
        val name = cleanTagName(rawName) ?: return null
        val existing = ledger.tagsSnapshot().firstOrNull { it.name.equals(name, ignoreCase = true) }
        return existing ?: ledger.createTag(name)
    }
}

/** Имя метки без лишних пробелов и в пределах лимита; пустое имя меткой не считается. */
internal fun cleanTagName(raw: String): String? =
    raw.trim().replace(WHITESPACE, " ").trim().take(TAG_NAME_LIMIT).trim().ifBlank { null }

/** Поиск метки в выпадающем списке: регистр и «ё/е» не различаются. */
fun Tag.matchesQuery(query: String): Boolean {
    val needle = query.trim().toSearchForm()
    return needle.isEmpty() || name.toSearchForm().contains(needle)
}

private fun String.toSearchForm(): String =
    replace('ё', 'е').replace('Ё', 'Е').lowercase()

private val WHITESPACE = Regex("\\s+")

/** Лимит имени метки: `tb_tags.NAME` в оригинале — VARCHAR(50), оставляем запас. */
internal const val TAG_NAME_LIMIT = 40

/** Лимит описания операции: общий для одиночной операции и позиций покупки. */
internal const val DESCRIPTION_LIMIT = 500

/** Сумма операции — положительное конечное число: одна проверка для формы и покупки. */
internal fun isValidAmount(amount: Double): Boolean =
    amount > 0.0 && !amount.isNaN() && !amount.isInfinite()

class SaveTransactionUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(
        existing: Transaction?,
        draft: NewTransaction,
        rates: Map<String, Double>,
    ): SaveTransactionResult {
        validate(draft)?.let { return SaveTransactionResult.Invalid(it) }
        val date = Dates.parseUserDate(draft.date)
            ?: return SaveTransactionResult.Invalid(TransactionValidation.DateInvalid)
        val categories = ledger.categoriesSnapshot().associateBy { it.id }

        return try {
            val prepared = TransactionFactory.build(
                draft = draft.copy(date = date),
                id = existing?.id.orEmpty(),
                uid = existing?.uid.orEmpty(),
                categories = categories,
                rates = rates,
                time = Dates.nowTime(),
            ) ?: return SaveTransactionResult.Invalid(missingReference(draft))

            if (existing != null) {
                ledger.save(
                    existing.copy(
                        rawType = prepared.rawType,
                        categoryId = prepared.categoryId,
                        accountId = prepared.accountId,
                        subcategoryId = prepared.subcategoryId,
                        amount = prepared.amount,
                        amountRub = prepared.amountRub,
                        currency = prepared.currency,
                        description = prepared.description,
                        date = prepared.date,
                        time = prepared.time,
                        status = ACTIVE,
                    )
                )
                ledger.replaceTagLinks(existing.id, draft.tagIds)
                SaveTransactionResult.Saved(existing.id)
            } else {
                val id = ledger.create(prepared)
                ledger.replaceTagLinks(id, draft.tagIds)
                SaveTransactionResult.Saved(id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SaveTransactionResult.Failed(AppError.Unexpected(e.message))
        }
    }

    private fun validate(draft: NewTransaction): TransactionValidation? {
        if (!isValidAmount(draft.amount)) {
            return TransactionValidation.AmountInvalid
        }
        if (draft.description.length > DESCRIPTION_LIMIT) {
            return TransactionValidation.DescriptionTooLong
        }
        if (Dates.parse(draft.date) == null) {
            return TransactionValidation.DateInvalid
        }
        return when (draft.kind) {
            TransactionKind.Expense -> when {
                draft.categoryId.isBlank() -> TransactionValidation.CategoryMissing
                draft.accountId.isBlank() -> TransactionValidation.AccountMissing
                else -> null
            }

            TransactionKind.Income -> when {
                draft.categoryId.isBlank() -> TransactionValidation.CategoryMissing
                draft.destinationId.isBlank() -> TransactionValidation.DestinationMissing
                else -> null
            }

            TransactionKind.Transfer -> when {
                draft.accountId.isBlank() -> TransactionValidation.AccountMissing
                draft.destinationId.isBlank() -> TransactionValidation.DestinationMissing
                draft.accountId == draft.destinationId -> TransactionValidation.SameAccount
                else -> null
            }

            else -> TransactionValidation.CategoryMissing
        }
    }

    private fun missingReference(draft: NewTransaction): TransactionValidation = when (draft.kind) {
        TransactionKind.Expense -> TransactionValidation.CategoryMissing
        TransactionKind.Income -> TransactionValidation.CategoryMissing
        else -> TransactionValidation.DestinationMissing
    }

    private companion object {
        const val ACTIVE = 1
    }
}

class DeleteTransactionUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(id: String): ApiResult<Unit> = try {
        ledger.softDelete(id)
        ApiResult.Ok(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Failure(AppError.Unexpected(e.message))
    }
}

/**
 * Копия операции на сегодня: та же сумма, статья, счёт, описание и метки, но новый `id`.
 * `ID_SPLIT` рвётся — копия становится обычной операцией, даже если исходная была позицией покупки.
 */
class CopyTransactionUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(id: String): ApiResult<String> = try {
        val source = ledger.transaction(id) ?: return ApiResult.Failure(AppError.NotFound)
        val copyId = ledger.create(
            source.copy(
                id = "",
                date = Dates.today(),
                time = "",
                uid = "",
                period = 0,
                iteration = "",
                imageUri = "",
                data2 = "",
                child = "0",
                idSplit = "0",
                status = ACTIVE,
            )
        )
        ledger.replaceTagLinks(copyId, ledger.tagIdsForTransaction(id))
        ApiResult.Ok(copyId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Failure(AppError.Unexpected(e.message))
    }

    private companion object {
        const val ACTIVE = 1
    }
}
