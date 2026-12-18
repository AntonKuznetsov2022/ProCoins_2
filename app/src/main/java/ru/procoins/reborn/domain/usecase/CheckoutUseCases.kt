package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CancellationException
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.CheckoutEntry
import ru.procoins.reborn.domain.model.CheckoutSaveResult
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.NewTransaction
import ru.procoins.reborn.domain.model.TransactionFactory
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.model.TransactionValidation
import ru.procoins.reborn.domain.repository.LedgerRepository

/**
 * Сохраняет покупку, разнесённую по нескольким статьям расхода, как набор операций
 * с общим `ID_SPLIT` — той же схемой, что использует оригинальное приложение для кассы
 * (`CheckoutMapper.convertPagerTopToOperationSaved`).
 *
 * `ID_SPLIT` присваивается только когда операций больше одной: одиночная покупка остаётся
 * обычной операцией с `"0"`, как её создаёт форма.
 *
 * Строки не склеиваются: сколько позиций введено в форме (или пришло из чека), столько операций
 * и создаётся, даже если статья и подкатегория совпадают. Выбранные метки ставятся на каждую.
 *
 * [kind] — вид операции: расход или доход. У дохода статья — это источник дохода, поэтому
 * счёт и статья едут в другие поля серверной записи (`TransactionFactory`). Переводы сюда
 * не попадают: у них нет разбивки по статьям, их сохраняет `SaveTransactionUseCase`.
 */
class SaveCheckoutUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(
        accountId: String,
        date: String,
        description: String,
        currency: String,
        entries: List<CheckoutEntry>,
        rates: Map<String, Double>,
        kind: TransactionKind = TransactionKind.Expense,
        tagIds: Set<String> = emptySet(),
    ): CheckoutSaveResult {
        val context = when (
            val prepared = prepareCheckout(ledger, accountId, date, description, entries)
        ) {
            is CheckoutPreparation.Invalid -> return CheckoutSaveResult.Invalid(prepared.reason)
            is CheckoutPreparation.Ready -> prepared
        }

        val groupId = if (entries.size > 1) System.currentTimeMillis().toString() else NO_SPLIT

        return try {
            val built = entries.mapNotNull { entry ->
                TransactionFactory.build(
                    draft = checkoutDraft(kind, accountId, context.date, description, currency, entry),
                    id = "",
                    uid = "",
                    categories = context.categories,
                    rates = rates,
                    time = "",
                )?.copy(idSplit = groupId)
            }
            if (built.size != entries.size) {
                CheckoutSaveResult.Invalid(TransactionValidation.CategoryMissing)
            } else {
                val ids = ledger.createAll(built)
                // Метка покупки — общая для всех её позиций: одна операция из чека может
                // разъехаться по статьям, но покупка от этого не перестаёт быть одной.
                if (tagIds.isNotEmpty()) ids.forEach { ledger.replaceTagLinks(it, tagIds) }
                CheckoutSaveResult.Saved(ids = ids, groupId = groupId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CheckoutSaveResult.Failed(AppError.Unexpected(e.message))
        }
    }

    private companion object {
        const val NO_SPLIT = "0"
    }
}

/**
 * Правка покупки, разнесённой по статьям: существующие позиции обновляются по своим `id`,
 * новые создаются, убранные мягко удаляются. Группа `ID_SPLIT` остаётся прежней, пока позиций
 * больше одной; одиночная позиция становится обычной операцией (`"0"`), как и при создании.
 */
class SaveSplitPurchaseUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(
        groupId: String,
        accountId: String,
        date: String,
        description: String,
        currency: String,
        entries: List<CheckoutEntry>,
        rates: Map<String, Double>,
        kind: TransactionKind = TransactionKind.Expense,
        tagIds: Set<String> = emptySet(),
    ): CheckoutSaveResult {
        val state = prepareCheckout(ledger, accountId, date, description, entries)
        val context = when (state) {
            is CheckoutPreparation.Invalid -> return CheckoutSaveResult.Invalid(state.reason)
            is CheckoutPreparation.Ready -> state
        }
        val current = ledger.splitPurchase(groupId).associateBy { it.id }
        val group = if (entries.size > 1) groupId else NO_SPLIT

        return try {
            val ids = entries.map { entry ->
                val existing = current[entry.id]
                val draft = checkoutDraft(kind, accountId, context.date, description, currency, entry)
                val built = TransactionFactory.build(
                    draft = draft,
                    id = existing?.id.orEmpty(),
                    uid = existing?.uid.orEmpty(),
                    categories = context.categories,
                    rates = rates,
                    time = Dates.nowTime(),
                ) ?: return CheckoutSaveResult.Invalid(TransactionValidation.CategoryMissing)

                if (existing != null) {
                    // Скрытые поля протокола и `ID` сохраняются: правка не пересоздаёт запись.
                    ledger.save(
                        existing.copy(
                            rawType = built.rawType,
                            categoryId = built.categoryId,
                            accountId = built.accountId,
                            subcategoryId = built.subcategoryId,
                            amount = built.amount,
                            amountRub = built.amountRub,
                            currency = built.currency,
                            description = built.description,
                            date = built.date,
                            time = built.time,
                            status = ACTIVE,
                            idSplit = group,
                        )
                    )
                    existing.id
                } else {
                    ledger.create(built.copy(id = "", uid = "", idSplit = group))
                }
            }
            // Позиции, которых больше нет в форме, уходят мягко — как обычное удаление.
            (current.keys - ids.toSet()).forEach { ledger.softDelete(it) }
            ids.forEach { ledger.replaceTagLinks(it, tagIds) }
            CheckoutSaveResult.Saved(ids = ids, groupId = group)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CheckoutSaveResult.Failed(AppError.Unexpected(e.message))
        }
    }

    private companion object {
        const val NO_SPLIT = "0"
        const val ACTIVE = 1
    }
}

/** Мягкое удаление покупки целиком: все её позиции получают `STATUS = 0` и пустой `DATA_UP`. */
class DeleteSplitPurchaseUseCase(private val ledger: LedgerRepository) {

    suspend operator fun invoke(groupId: String): ApiResult<Unit> = try {
        ledger.splitPurchase(groupId).forEach { ledger.softDelete(it.id) }
        ApiResult.Ok(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Failure(AppError.Unexpected(e.message))
    }
}

private sealed interface CheckoutPreparation {
    data class Ready(val date: String, val categories: Map<String, Category>) : CheckoutPreparation
    data class Invalid(val reason: TransactionValidation) : CheckoutPreparation
}

/** Общая подготовка покупки: проверка, дата и справочник статей — для создания и правки. */
private suspend fun prepareCheckout(
    ledger: LedgerRepository,
    accountId: String,
    date: String,
    description: String,
    entries: List<CheckoutEntry>,
): CheckoutPreparation {
    validateCheckout(accountId, date, description, entries)?.let {
        return CheckoutPreparation.Invalid(it)
    }
    val normalizedDate = Dates.parseUserDate(date)
        ?: return CheckoutPreparation.Invalid(TransactionValidation.DateInvalid)
    val categories = ledger.categoriesSnapshot().associateBy { it.id }
    if (categories[accountId] == null) {
        return CheckoutPreparation.Invalid(TransactionValidation.AccountMissing)
    }
    return CheckoutPreparation.Ready(date = normalizedDate, categories = categories)
}

/** Черновик операции позиции покупки: общий для создания и правки. */
private fun checkoutDraft(
    kind: TransactionKind,
    accountId: String,
    date: String,
    description: String,
    currency: String,
    entry: CheckoutEntry,
): NewTransaction = NewTransaction(
    kind = kind,
    amount = entry.amount,
    currency = currency,
    categoryId = entry.categoryId,
    accountId = if (kind == TransactionKind.Income) "" else accountId,
    destinationId = if (kind == TransactionKind.Income) accountId else "",
    subcategoryId = entry.subcategoryId,
    description = checkoutDescription(entry, description),
    date = date,
    time = "",
)

/** Общая проверка покупки: её видят и создание, и правка. */
private fun validateCheckout(
    accountId: String,
    date: String,
    description: String,
    entries: List<CheckoutEntry>,
): TransactionValidation? = when {
    entries.isEmpty() -> TransactionValidation.AmountInvalid
    entries.any { !isValidAmount(it.amount) } -> TransactionValidation.AmountInvalid
    entries.any { it.categoryId.isBlank() } -> TransactionValidation.CategoryMissing
    accountId.isBlank() -> TransactionValidation.AccountMissing
    entries.any { (it.comment ?: description).trim().length > DESCRIPTION_LIMIT } ->
        TransactionValidation.DescriptionTooLong
    Dates.parse(date) == null -> TransactionValidation.DateInvalid
    else -> null
}

/**
 * Описание операции для позиции: её собственный комментарий (если он включён) или общее поле
 * покупки. Trim и лимит — как у обычной операции.
 */
private fun checkoutDescription(entry: CheckoutEntry, shared: String): String =
    (entry.comment ?: shared).trim().take(DESCRIPTION_LIMIT)
