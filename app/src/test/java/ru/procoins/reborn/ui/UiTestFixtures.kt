package ru.procoins.reborn.ui

import ru.procoins.reborn.domain.model.AccountCard
import ru.procoins.reborn.domain.model.AccountDayGroup
import ru.procoins.reborn.domain.model.AccountOperation
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.Category
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.emptyFlow
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.SyncReport
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.SyncRepository
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.ui.model.TransactionRowUi

/** Строка операции для Compose-тестов: только значимые поля, остальное — разумные дефолты. */
internal fun uiRow(
    id: String = "1",
    title: String? = "Кофе",
    subtitle: String = "Кафе",
    amount: Double = 100.0,
    currency: String = "RUB",
    kind: TransactionKind = TransactionKind.Expense,
    categoryId: String = "c1",
    categoryColor: String = "",
    categoryName: String? = "Кафе",
    categoryIcon: String = "",
    editable: Boolean = true,
    tags: List<String> = emptyList(),
    children: List<TransactionRowUi> = emptyList(),
    date: String = "",
    comment: String = "",
    accountName: String? = null,
    subcategoryName: String? = null,
    splitId: String? = null,
    operationAmount: Double = amount,
    operationCurrency: String = currency,
    exchangeRate: Double? = null,
    rubAmount: Double = amount,
): TransactionRowUi = TransactionRowUi(
    id = id,
    title = title,
    subtitle = subtitle,
    amount = amount,
    currency = currency,
    kind = kind,
    categoryId = categoryId,
    categoryColor = categoryColor,
    categoryName = categoryName,
    categoryIcon = categoryIcon,
    editable = editable,
    tags = tags,
    children = children,
    date = date,
    comment = comment,
    accountName = accountName,
    subcategoryName = subcategoryName,
    splitId = splitId,
    operationAmount = operationAmount,
    operationCurrency = operationCurrency,
    exchangeRate = exchangeRate,
    rubAmount = rubAmount,
)

/** Счёт-категория: `rawType` задаёт группу и признак «учитывать в балансе». */
internal fun uiAccount(
    id: String = "a1",
    name: String = "Карта",
    rawType: String = "purse",
    color: String = "#3F51B5",
    currency: String = "RUB",
    icon: String = "a1",
): Category = Category(
    id = id,
    name = name,
    rawType = rawType,
    color = color,
    currency = currency,
    icon = icon,
)

/** Пустая карточка счёта; дни и операции добавляет сам тест. */
internal fun uiAccountCard(
    account: Category = uiAccount(),
    balance: Double = 1_500.0,
    days: List<AccountDayGroup> = emptyList(),
    hasOperations: Boolean = true,
): AccountCard = AccountCard(
    account = account,
    balance = balance,
    days = days,
    hasOperations = hasOperations,
)

internal fun uiAccountDay(
    date: String = "2026-10-24",
    total: Double = -100.0,
    operations: List<AccountOperation> = listOf(
        AccountOperation(
            id = "t1",
            title = "Кофе",
            subtitle = "Кафе",
            amount = 100.0,
            incoming = false,
            date = date,
            time = "12:00",
        ),
    ),
): AccountDayGroup = AccountDayGroup(date = date, total = total, operations = operations)

/** Фейковый HTTP-слой синхронизации: без сети, результат задаёт тест. */
internal class FakeSyncRepository(
    var loginResult: ApiResult<Unit> = ApiResult.Ok(Unit),
    var syncResult: ApiResult<SyncReport> = ApiResult.Ok(SyncReport(0, 0, 0, 0L)),
) : SyncRepository {

    var logins = 0
    var syncs = 0
    var logouts = 0

    override suspend fun login(email: String, password: String): ApiResult<Unit> {
        logins++
        return loginResult
    }

    override suspend fun sync(): ApiResult<SyncReport> {
        syncs++
        return syncResult
    }

    override suspend fun logout() {
        logouts++
    }
}

/** Фейковый замок приложения: настройки в памяти, без DataStore и PBKDF2. */
internal class FakeAppLockRepository(
    initial: AppLockSettings = AppLockSettings(),
) : AppLockRepository {

    private val state = kotlinx.coroutines.flow.MutableStateFlow(initial)
    override val settings: kotlinx.coroutines.flow.Flow<AppLockSettings> = state

    override suspend fun enable(pin: String, biometricEnabled: Boolean) {
        state.value = AppLockSettings(
            enabled = true,
            pinHash = "hash",
            salt = "salt",
            pinLength = pin.length,
            biometricEnabled = biometricEnabled,
        )
    }

    override suspend fun disable() {
        state.value = AppLockSettings()
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        state.value = state.value.copy(biometricEnabled = enabled)
    }

    override suspend fun verify(pin: String): Boolean = false
}

/** Сессия для тестов AppRoot без DataStore. */
internal fun uiSession(email: String = "user@example.com"): Session =
    Session(uid = "u1", ssid = "ssid", sspc = "sspc", email = email)
/** Пустой снимок базы без Room: версия растёт только при invalidate от фейкового синка. */
internal fun testSnapshotCache(): LedgerSnapshotCache = LedgerSnapshotCache(
    load = {
        LedgerSnapshot(
            transactions = emptyList(),
            categories = emptyList(),
            subcategories = emptyList(),
            rates = mapOf(Money.BASE_CURRENCY to 1.0),
        )
    },
    changes = emptyFlow(),
    scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
)
