package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.Transaction

/** Единственный источник правды по операциям и справочникам — локальная база. */
interface LedgerRepository {

    fun observeTransactions(month: MonthKey): Flow<List<Transaction>>

    fun observeCategories(): Flow<List<Category>>

    fun observeSubcategories(): Flow<List<Subcategory>>

    suspend fun transactionsSnapshot(): List<Transaction>

    /** Активные позиции покупки (`ID_SPLIT`): точечный запрос, а не чтение всей базы. */
    suspend fun splitPurchase(groupId: String): List<Transaction>

    suspend fun categoriesSnapshot(): List<Category>

    /**
     * Новые `POSITION` счетов после ручного перемещения. Строки становятся «грязными»
     * (`DATA_UP = ''`) и уходят на сервер при следующей синхронизации.
     */
    suspend fun updateAccountPositions(positions: Map<String, Int>)

    /**
     * Правка счёта из шторки: имя, цвет, иконка, валюта, `VALUE` и `TYPE` (`purse`/`purse_done`).
     * Строка сразу становится «грязной» (`DATA_UP = ''`) и уходит на сервер при следующей
     * синхронизации; скрытые поля протокола и `SUBTYPE`/`POSITION` не трогаются.
     */
    suspend fun updateAccount(
        id: String,
        name: String,
        color: String,
        icon: String,
        currency: String,
        value: Double,
        rawType: String,
    )

    suspend fun budgetsSnapshot(): List<Budget>

    suspend fun subcategoriesSnapshot(categoryId: String): List<Subcategory>

    suspend fun allSubcategories(): List<Subcategory>

    /** Активные метки — варианты выбора в форме операции. */
    suspend fun tagsSnapshot(): List<Tag>

    /**
     * Создаёт метку локально: она сразу доступна в форме, а «грязная» строка уйдёт
     * на сервер (`tags.insert`) при следующей синхронизации.
     */
    suspend fun createTag(name: String): Tag

    /** Метки, уже привязанные к операции. */
    suspend fun tagIdsForTransaction(transactionId: String): Set<String>

    /** Названия активных меток пачки операций: `id операции -> метки по алфавиту`. */
    suspend fun tagNamesFor(operationIds: Collection<String>): Map<String, List<String>>

    /**
     * Заменяет набор меток операции: старые связи гасятся (`status = 0`), новые пишутся
     * «грязными» и уйдут на сервер при синхронизации.
     */
    suspend fun replaceTagLinks(transactionId: String, tagIds: Set<String>)

    suspend fun transaction(id: String): Transaction?

    suspend fun save(transaction: Transaction)

    /** Создаёт операцию с новым `ID` и возвращает его. */
    suspend fun create(transaction: Transaction): String

    /**
     * Создаёт пачку операций одного сохранения и возвращает присвоенные `ID`.
     * Нужен для покупки, разнесённой по статьям: половина записанной покупки хуже, чем ни одной.
     */
    suspend fun createAll(transactions: List<Transaction>): List<String>

    suspend fun softDelete(id: String)

    suspend fun countTransactions(): Int
}
