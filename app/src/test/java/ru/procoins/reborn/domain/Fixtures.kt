package ru.procoins.reborn.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.IconScope
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.PinHasher
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.LedgerRepository
import java.util.Base64

/** Общие данные тестов: валюты, курсы и короткие фабрики сущностей. */
object Fixtures {

    const val RUB = "RUB"
    const val USD = "USD"

    val rates: Map<String, Double> = mapOf("RUB" to 1.0, "USD" to 90.0)

    fun icon(
        id: String,
        code: String = id,
        iconName: String = "CreditCard",
        style: IconStyle = IconStyle.Outlined,
        labelRu: String = id,
        scopes: Set<IconScope> = setOf(IconScope.Account),
        logo: String? = null,
        position: Int = 0,
        active: Boolean = true,
    ) = LedgerIcon(
        id = id,
        code = code,
        iconName = iconName,
        style = style,
        labelRu = labelRu,
        scopes = scopes,
        logo = logo,
        position = position,
        active = active,
    )

    fun account(
        id: String,
        name: String = id,
        currency: String = RUB,
        value: Double = 0.0,
        position: Int = 0,
        subtype: String = "",
        rawType: String = "purse",
        icon: String = "",
    ) = Category(
        id = id,
        name = name,
        rawType = rawType,
        color = "",
        currency = currency,
        icon = icon,
        subtype = subtype,
        value = value,
        position = position,
    )

    fun expenseCategory(
        id: String,
        name: String = id,
        value: Double = 0.0,
        showInReport: Boolean = true,
        position: Int = 0,
    ) = Category(
        id = id,
        name = name,
        rawType = "expense",
        color = "",
        currency = RUB,
        value = value,
        showInReport = showInReport,
        position = position,
    )

    fun incomeCategory(id: String, name: String = id, currency: String = RUB) = Category(
        id = id,
        name = name,
        rawType = "profit",
        color = "",
        currency = currency,
    )

    fun target(
        id: String,
        name: String = id,
        goal: Double = 0.0,
        rawType: String = "target",
    ) = Category(
        id = id,
        name = name,
        rawType = rawType,
        color = "",
        currency = RUB,
        value = goal,
    )

    fun debt(id: String, name: String = id) = Category(
        id = id,
        name = name,
        rawType = "debt",
        color = "",
        currency = RUB,
    )

    @Suppress("LongParameterList")
    fun tx(
        id: String,
        rawType: String = "purse",
        categoryId: String = "e1",
        accountId: String = "a1",
        amount: Double,
        amountRub: Double = amount,
        currency: String = RUB,
        date: String = "2026-10-10",
        time: String = "12:00:00",
        status: Int = 1,
        uid: String = id,
        child: String = "0",
        description: String = "",
        idSplit: String = "0",
        subcategoryId: String = "",
    ) = Transaction(
        id = id,
        rawType = rawType,
        categoryId = categoryId,
        accountId = accountId,
        subcategoryId = subcategoryId,
        amount = amount,
        amountRub = amountRub,
        currency = currency,
        description = description,
        date = date,
        time = time,
        status = status,
        uid = uid,
        child = child,
        idSplit = idSplit,
    )

    /** JWT с нужным `exp` (секунды) для тестов PocketBase-сессии. */
    fun jwt(expiresAtSeconds: Long, userId: String = "u1"): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".toByteArray())
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"id\":\"$userId\",\"exp\":$expiresAtSeconds}".toByteArray())
        return "$header.$payload.signature"
    }
}

/** In-memory реализация репозитория без Room: проверяет сценарии use case. */
class FakeLedgerRepository(
    categories: List<Category> = emptyList(),
    transactions: List<Transaction> = emptyList(),
    budgets: List<Budget> = emptyList(),
    subcategories: List<Subcategory> = emptyList(),
    tags: List<Tag> = emptyList(),
    icons: List<LedgerIcon> = emptyList(),
) : LedgerRepository {

    private val categoryFlow = MutableStateFlow(categories)
    private val iconList = icons
    private val transactionFlow = MutableStateFlow(transactions)
    private val subcategoryFlow = MutableStateFlow(subcategories)

    var budgets: List<Budget> = budgets
    var currentUid: String = "u1"
    var createCounter: Int = 0

    /** Имитация сбоя записи: use case должен вернуть `Failed`, а не уронить экран. */
    var updateAccountFails: Boolean = false

    /** Имитация сбоя чтения счётчика: настройки обязаны показать Error, а не зависнуть в Loading. */
    var countTransactionsFails: Boolean = false

    val saved: List<Transaction> get() = transactionFlow.value
    val tagIds: MutableMap<String, Set<String>> = mutableMapOf()
    private val availableTags: MutableList<Tag> = tags.toMutableList()

    override fun observeTransactions(month: MonthKey): Flow<List<Transaction>> =
        MutableStateFlow(transactionFlow.value.filter { it.date.startsWith(month.value) })

    override fun observeCategories(): Flow<List<Category>> = categoryFlow

    override fun observeSubcategories(): Flow<List<Subcategory>> = subcategoryFlow

    override suspend fun transactionsSnapshot(): List<Transaction> = transactionFlow.value

    override suspend fun splitPurchase(groupId: String): List<Transaction> =
        transactionFlow.value.filter { it.isActive && it.idSplit == groupId }

    override suspend fun categoriesSnapshot(): List<Category> = categoryFlow.value

    override suspend fun iconsSnapshot(): List<LedgerIcon> = iconList

    override suspend fun updateAccountPositions(positions: Map<String, Int>) {
        categoryFlow.value = categoryFlow.value.map { category ->
            positions[category.id]?.let { category.copy(position = it) } ?: category
        }
    }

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
        if (updateAccountFails) error("db is locked")
        categoryFlow.value = categoryFlow.value.map { category ->
            if (category.id == id) {
                category.copy(
                    name = name,
                    subtype = kind,
                    icon = iconId,
                    currency = currency,
                    value = openingBalanceMinor / 100.0,
                    rawType = if (includeInBalance) "purse" else "purse_done",
                    showInReport = showInReport,
                )
            } else {
                category
            }
        }
    }

    override suspend fun budgetsSnapshot(): List<Budget> = budgets

    override suspend fun subcategoriesSnapshot(categoryId: String): List<Subcategory> =
        subcategoryFlow.value.filter { it.categoryId == categoryId }

    override suspend fun allSubcategories(): List<Subcategory> = subcategoryFlow.value

    override suspend fun tagsSnapshot(): List<Tag> = availableTags

    override suspend fun tagIdsForTransaction(transactionId: String): Set<String> =
        tagIds[transactionId].orEmpty()

    override suspend fun tagNamesFor(operationIds: Collection<String>): Map<String, List<String>> =
        operationIds.mapNotNull { id ->
            val names = tagIds[id].orEmpty()
                .mapNotNull { tagId -> availableTags.firstOrNull { it.id == tagId }?.name }
                .sorted()
            if (names.isEmpty()) null else id to names
        }.toMap()

    override suspend fun replaceTagLinks(transactionId: String, tagIds: Set<String>) {
        this.tagIds[transactionId] = tagIds
    }

    override suspend fun createTag(name: String): Tag {
        val tag = Tag(id = "tag-${availableTags.size + 1}", name = name)
        availableTags += tag
        return tag
    }

    override suspend fun transaction(id: String): Transaction? =
        transactionFlow.value.firstOrNull { it.id == id }

    override suspend fun save(transaction: Transaction) {
        transactionFlow.value = transactionFlow.value
            .filterNot { it.id == transaction.id } + transaction
    }

    override suspend fun create(transaction: Transaction): String {
        val id = "created-${++createCounter}"
        transactionFlow.value = transactionFlow.value +
            transaction.copy(id = id, uid = transaction.uid.ifBlank { currentUid })
        return id
    }

    override suspend fun createAll(transactions: List<Transaction>): List<String> =
        transactions.map { create(it) }

    override suspend fun softDelete(id: String) {
        transactionFlow.value = transactionFlow.value.map {
            if (it.id == id) it.copy(status = 0) else it
        }
    }

    override suspend fun countTransactions(): Int {
        if (countTransactionsFails) error("ledger is broken")
        return transactionFlow.value.count { it.isActive }
    }
}

/**
 * Замок без DataStore. Итерации PBKDF2 снижены: тест проверяет логику, а не стоимость KDF.
 */
class FakeAppLockRepository(
    initial: AppLockSettings = AppLockSettings(),
) : AppLockRepository {

    private val state = MutableStateFlow(initial)

    override val settings: Flow<AppLockSettings> = state

    /** Тестовый доступ к настройкам: в порту [AppLockRepository] метода нет. */
    suspend fun current(): AppLockSettings = state.value

    override suspend fun enable(pin: String, biometricEnabled: Boolean) {
        val salt = PinHasher.newSalt()
        state.value = AppLockSettings(
            enabled = true,
            pinHash = PinHasher.hash(pin, salt, TEST_ITERATIONS),
            salt = salt,
            pinLength = pin.length,
            iterations = TEST_ITERATIONS,
            biometricEnabled = biometricEnabled,
        )
    }

    override suspend fun disable() {
        state.value = AppLockSettings()
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        state.value = state.value.copy(biometricEnabled = enabled)
    }

    override suspend fun verify(pin: String): Boolean {
        val current = state.value
        if (!current.hasPin) return false
        return PinHasher.matches(pin, current.salt, current.pinHash, current.iterations)
    }

    private companion object {
        const val TEST_ITERATIONS = 1_000
    }
}