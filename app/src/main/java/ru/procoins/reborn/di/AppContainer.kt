package ru.procoins.reborn.di

import android.content.Context
import androidx.fragment.app.FragmentActivity
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import ru.procoins.reborn.BuildConfig
import ru.procoins.reborn.data.biometric.BiometricAuthenticatorImpl
import ru.procoins.reborn.data.export.CsvExporterImpl
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.prefs.AppLockStore
import ru.procoins.reborn.data.prefs.ReceiptQuotaStore
import ru.procoins.reborn.data.prefs.SessionStore
import ru.procoins.reborn.data.remote.GopinkMoneyApi
import ru.procoins.reborn.data.remote.GopinkMoneyRemote
import ru.procoins.reborn.data.remote.PocketBaseHttp
import ru.procoins.reborn.data.remote.ProCoinsApi
import ru.procoins.reborn.data.remote.ProxyReceiptQuotaSource
import ru.procoins.reborn.data.remote.ProxyReceiptSource
import ru.procoins.reborn.data.repository.AccountSyncRepositoryImpl
import ru.procoins.reborn.data.repository.AuthRepositoryImpl
import ru.procoins.reborn.data.repository.CategorySyncRepositoryImpl
import ru.procoins.reborn.data.repository.IconLogoRepositoryImpl
import ru.procoins.reborn.data.repository.InvestmentRepositoryImpl
import ru.procoins.reborn.data.repository.LedgerRepositoryImpl
import ru.procoins.reborn.data.repository.MarketRepositoryImpl
import ru.procoins.reborn.data.repository.SyncRepositoryImpl
import ru.procoins.reborn.domain.model.AppLockSession
import ru.procoins.reborn.domain.repository.AccountSyncRepository
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.AuthRepository
import ru.procoins.reborn.domain.repository.CategorySyncRepository
import ru.procoins.reborn.domain.repository.BiometricAuthenticator
import ru.procoins.reborn.domain.repository.BiometricStatus
import ru.procoins.reborn.domain.repository.CsvExporter
import ru.procoins.reborn.domain.repository.IconLogoRepository
import ru.procoins.reborn.domain.repository.InvestmentRepository
import ru.procoins.reborn.domain.repository.LedgerRepository
import ru.procoins.reborn.domain.repository.MarketRepository
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository
import ru.procoins.reborn.domain.repository.ReceiptQuotaSource
import ru.procoins.reborn.domain.repository.ReceiptSource
import ru.procoins.reborn.domain.repository.SessionRepository
import ru.procoins.reborn.domain.repository.SyncRepository
import ru.procoins.reborn.domain.usecase.BuildAccountCardUseCase
import ru.procoins.reborn.domain.usecase.BuildAccountsUseCase
import ru.procoins.reborn.domain.usecase.BuildAnalyticsUseCase
import ru.procoins.reborn.domain.usecase.BuildBudgetMonthUseCase
import ru.procoins.reborn.domain.usecase.BuildBudgetsUseCase
import ru.procoins.reborn.domain.usecase.BuildCategoryStructureUseCase
import ru.procoins.reborn.domain.usecase.BuildCheckoutFromReceiptUseCase
import ru.procoins.reborn.domain.usecase.BuildDebtsUseCase
import ru.procoins.reborn.domain.usecase.BuildPeriodRangeUseCase
import ru.procoins.reborn.domain.usecase.BuildStatisticsUseCase
import ru.procoins.reborn.domain.usecase.BuildTargetsUseCase
import ru.procoins.reborn.domain.usecase.CheckBiometricAvailabilityUseCase
import ru.procoins.reborn.domain.usecase.CopyTransactionUseCase
import ru.procoins.reborn.domain.usecase.CountTransactionsUseCase
import ru.procoins.reborn.domain.usecase.CreateAccountUseCase
import ru.procoins.reborn.domain.usecase.CreateCategoryUseCase
import ru.procoins.reborn.domain.usecase.CreateTagUseCase
import ru.procoins.reborn.domain.usecase.DeleteInvestmentUseCase
import ru.procoins.reborn.domain.usecase.DeleteSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.DeleteTransactionUseCase
import ru.procoins.reborn.domain.usecase.DisableAppLockUseCase
import ru.procoins.reborn.domain.usecase.EnableAppLockUseCase
import ru.procoins.reborn.domain.usecase.EnsureSessionUseCase
import ru.procoins.reborn.domain.usecase.ExportCsvUseCase
import ru.procoins.reborn.domain.usecase.FetchReceiptUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.LoadAllSubcategoriesUseCase
import ru.procoins.reborn.domain.usecase.LoadIconLogosUseCase
import ru.procoins.reborn.domain.usecase.LoadLedgerSnapshotUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.domain.usecase.LoadOperationTagsUseCase
import ru.procoins.reborn.domain.usecase.LoadTransactionFormUseCase
import ru.procoins.reborn.domain.usecase.LoginUseCase
import ru.procoins.reborn.domain.usecase.LogoutUseCase
import ru.procoins.reborn.domain.usecase.ObserveAppLockUseCase
import ru.procoins.reborn.domain.usecase.ObserveCategoriesUseCase
import ru.procoins.reborn.domain.usecase.ObserveEmailUseCase
import ru.procoins.reborn.domain.usecase.ObserveForegroundSyncUseCase
import ru.procoins.reborn.domain.usecase.ObserveLastSyncUseCase
import ru.procoins.reborn.domain.usecase.ObserveDefaultAccountUseCase
import ru.procoins.reborn.domain.usecase.ObserveInvestmentsUseCase
import ru.procoins.reborn.domain.usecase.ObserveSecuritiesUseCase
import ru.procoins.reborn.domain.usecase.ObserveThemeModeUseCase
import ru.procoins.reborn.domain.usecase.ObserveMonthTransactionsUseCase
import ru.procoins.reborn.domain.usecase.ObserveReceiptQuotaUseCase
import ru.procoins.reborn.domain.usecase.ObserveSubcategoriesUseCase
import ru.procoins.reborn.domain.usecase.PrepareAfterUnlockUseCase
import ru.procoins.reborn.domain.usecase.RefreshMarketDataUseCase
import ru.procoins.reborn.domain.usecase.RefreshReceiptQuotaUseCase
import ru.procoins.reborn.domain.usecase.RefreshTokenUseCase
import ru.procoins.reborn.domain.usecase.RegisterUseCase
import ru.procoins.reborn.domain.usecase.SaveCheckoutUseCase
import ru.procoins.reborn.domain.usecase.SaveInvestmentUseCase
import ru.procoins.reborn.domain.usecase.SaveSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.RefreshInvestmentsUseCase
import ru.procoins.reborn.domain.usecase.SaveTransactionUseCase
import ru.procoins.reborn.domain.usecase.SetBiometricUseCase
import ru.procoins.reborn.domain.usecase.SetDefaultAccountUseCase
import ru.procoins.reborn.domain.usecase.SetThemeModeUseCase
import ru.procoins.reborn.domain.usecase.SyncAllUseCase
import ru.procoins.reborn.domain.usecase.UnlockSessionUseCase
import ru.procoins.reborn.domain.usecase.UpdateAccountUseCase
import ru.procoins.reborn.domain.usecase.VerifyPinUseCase
import ru.procoins.reborn.ui.icon.AccountIconImages
import ru.procoins.reborn.ui.icon.AccountIconImagesImpl

/**
 * Ручной DI-контейнер (Hilt в проекте не используется — см. `AGENTS.md` §3).
 * Всё ленивое: первый экран не платит за неиспользуемые зависимости.
 */
open class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    /** Скоуп приложения для долгоживущих подписок и фоновых работ контейнера. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Изменения таблиц, из которых собран снимок. `InvalidationTracker` — тот же механизм,
     * что питает `Flow` из DAO, поэтому кэш не может разъехаться с базой.
     *
     * `emitInitialState = false`: сам факт подписки не означает, что данные изменились.
     * Иначе на старте кэш инвалидировался сразу после первой загрузки и снимок читался дважды.
     */
    private fun ledgerTableChanges(): Flow<Unit> =
        database.invalidationTracker
            .createFlow("transactions", "categories", "accounts", "icons", "subcategories", "budgets", emitInitialState = false)
            .map { }

    private val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    private val api: ProCoinsApi by lazy { ProCoinsApi() }

    private val gopinkMoneyApi: GopinkMoneyRemote by lazy {
        GopinkMoneyApi(PocketBaseHttp(BuildConfig.GOPINKMONEY_URL))
    }

    open val marketRepository: MarketRepository by lazy {
        MarketRepositoryImpl(database, gopinkMoneyApi, sessionRepository)
    }

    open val investmentRepository: InvestmentRepository by lazy {
        InvestmentRepositoryImpl(database, gopinkMoneyApi, sessionRepository, authRepository)
    }

    // Открыто для Compose-стенда (§14): AppRoot подменяет гейт сессии и замка фейками.
    open val sessionRepository: SessionRepository by lazy { SessionStore(appContext) }

    open val authRepository: AuthRepository by lazy {
        AuthRepositoryImpl(
            api = gopinkMoneyApi,
            sessions = sessionRepository,
            database = database,
            onSignedIn = appLockSession::requestSetup,
        )
    }

    open val appLockRepository: AppLockRepository by lazy { AppLockStore(appContext) }

    /** Флаг разблокировки живёт в процессе: после перезапуска код спрашивается снова. */
    val appLockSession: AppLockSession = AppLockSession()

    val accountSyncRepository: AccountSyncRepository by lazy {
        AccountSyncRepositoryImpl(database, gopinkMoneyApi, sessionRepository, authRepository)
    }

    val categorySyncRepository: CategorySyncRepository by lazy {
        CategorySyncRepositoryImpl(database, gopinkMoneyApi, sessionRepository, authRepository)
    }

    /** Защищённые логотипы tb_icon кэшируются в файлах приложения. */
    val iconLogoRepository: IconLogoRepository by lazy {
        IconLogoRepositoryImpl(
            api = gopinkMoneyApi,
            sessions = sessionRepository,
            directory = File(appContext.filesDir, "icon-logos"),
        )
    }

    val loadIconLogos: LoadIconLogosUseCase by lazy { LoadIconLogosUseCase(iconLogoRepository) }

    /** Логотипы для Compose: доменный use case + декодирование в UI-слое. */
    val accountIconImages: AccountIconImages by lazy { AccountIconImagesImpl(loadIconLogos) }

    /**
     * Легаси-синхронизация до Phase 2 (`AGENTS.md` §7), в продакшене не вызывается.
     * Test seam (`AGENTS.md` §9): подменяется в тестах навигации (`AppRootTest`).
     */
    open val syncRepository: SyncRepository by lazy {
        SyncRepositoryImpl(database, api, sessionRepository)
    }

    val ledgerRepository: LedgerRepository by lazy {
        LedgerRepositoryImpl(database, sessionRepository)
    }

    val csvExporter: CsvExporter by lazy {
        CsvExporterImpl(appContext, database, sessionRepository)
    }

    // ------------------------------------------------------------------ usecases

    private val buildStructure: BuildCategoryStructureUseCase by lazy { BuildCategoryStructureUseCase() }

    val observeMonthTransactions: ObserveMonthTransactionsUseCase by lazy {
        ObserveMonthTransactionsUseCase(ledgerRepository)
    }

    val observeCategories: ObserveCategoriesUseCase by lazy { ObserveCategoriesUseCase(ledgerRepository) }

    val observeSubcategories: ObserveSubcategoriesUseCase by lazy {
        ObserveSubcategoriesUseCase(ledgerRepository)
    }

    val loadOperationTags: LoadOperationTagsUseCase by lazy {
        LoadOperationTagsUseCase(ledgerRepository)
    }

    val loadLedgerSnapshot: LoadLedgerSnapshotUseCase by lazy {
        LoadLedgerSnapshotUseCase(ledgerRepository, sessionRepository)
    }

    /**
     * Один снимок базы на приложение. Обзор, Аналитика и Планы раньше читали по своей копии
     * `SELECT *` — это три полных чтения 19 тысяч операций и тройная нагрузка на GC.
     * Снимок сбрасывается самим Room'ом при изменении таблиц и синхронизацией.
     */
    open val ledgerSnapshotCache: LedgerSnapshotCache by lazy {
        LedgerSnapshotCache(
            load = { loadLedgerSnapshot() },
            changes = ledgerTableChanges(),
            scope = appScope,
        )
    }

    /**
     * Доступность сканера не требует Activity: `BiometricManager` работает от application context.
     * Спрашиваем каждый раз: пользователь может завести отпечаток уже после запуска приложения,
     * и закэшированное на весь процесс значение врало бы до перезапуска.
     */
    fun biometricStatus(): BiometricStatus = BiometricAuthenticatorImpl.statusOf(appContext)

    /** Общий путь проверки сканера для всех экранов: binder-вызов уходит с main. */
    val checkBiometricAvailability: CheckBiometricAvailabilityUseCase by lazy {
        CheckBiometricAvailabilityUseCase(status = { biometricStatus() })
    }

    val buildAnalytics: BuildAnalyticsUseCase by lazy { BuildAnalyticsUseCase(buildStructure) }

    val buildAccounts: BuildAccountsUseCase by lazy { BuildAccountsUseCase() }

    val buildAccountCard: BuildAccountCardUseCase by lazy { BuildAccountCardUseCase() }

    val updateAccount: UpdateAccountUseCase by lazy { UpdateAccountUseCase(ledgerRepository) }

    val createAccount: CreateAccountUseCase by lazy { CreateAccountUseCase(accountSyncRepository) }

    val createCategory: CreateCategoryUseCase by lazy { CreateCategoryUseCase(categorySyncRepository) }

    val buildBudgets: BuildBudgetsUseCase by lazy { BuildBudgetsUseCase() }

    val buildBudgetMonth: BuildBudgetMonthUseCase by lazy {
        BuildBudgetMonthUseCase(buildBudgets)
    }

    val buildTargets: BuildTargetsUseCase by lazy { BuildTargetsUseCase() }

    val buildDebts: BuildDebtsUseCase by lazy { BuildDebtsUseCase() }

    val buildPeriodRange: BuildPeriodRangeUseCase by lazy { BuildPeriodRangeUseCase() }

    /** Test seam — экрана статистики пока нет; подробности в KDoc `BuildStatisticsUseCase`. */
    val buildStatistics: BuildStatisticsUseCase by lazy { BuildStatisticsUseCase(buildStructure) }

    val getRates: GetRatesUseCase by lazy { GetRatesUseCase(sessionRepository) }

    val observeLastSync: ObserveLastSyncUseCase by lazy { ObserveLastSyncUseCase(sessionRepository) }

    val observeEmail: ObserveEmailUseCase by lazy { ObserveEmailUseCase(sessionRepository) }

    val countTransactions: CountTransactionsUseCase by lazy { CountTransactionsUseCase(ledgerRepository) }

    val observeThemeMode: ObserveThemeModeUseCase by lazy { ObserveThemeModeUseCase(sessionRepository) }

    val setThemeMode: SetThemeModeUseCase by lazy { SetThemeModeUseCase(sessionRepository) }

    val observeDefaultAccount: ObserveDefaultAccountUseCase by lazy {
        ObserveDefaultAccountUseCase(sessionRepository)
    }

    val setDefaultAccount: SetDefaultAccountUseCase by lazy {
        SetDefaultAccountUseCase(sessionRepository)
    }

    val loadTransactionForm: LoadTransactionFormUseCase by lazy {
        LoadTransactionFormUseCase(
            ledgerRepository,
            loadDefaultAccountId = { sessionRepository.defaultAccountId.first() },
        )
    }

    val loadAllSubcategories: LoadAllSubcategoriesUseCase by lazy {
        LoadAllSubcategoriesUseCase(ledgerRepository)
    }

    val saveTransaction: SaveTransactionUseCase by lazy { SaveTransactionUseCase(ledgerRepository) }

    val createTag: CreateTagUseCase by lazy { CreateTagUseCase(ledgerRepository) }

    val saveCheckout: SaveCheckoutUseCase by lazy { SaveCheckoutUseCase(ledgerRepository) }

    val saveSplitPurchase: SaveSplitPurchaseUseCase by lazy {
        SaveSplitPurchaseUseCase(ledgerRepository)
    }

    val deleteSplitPurchase: DeleteSplitPurchaseUseCase by lazy {
        DeleteSplitPurchaseUseCase(ledgerRepository)
    }

    /**
     * Позиции чека через наш сервер. Запрос уходит с токеном сессии PocketBase; приложение
     * больше не знает адрес и токен провайдера.
     */
    val receiptSource: ReceiptSource by lazy {
        ProxyReceiptSource(
            sessions = sessionRepository,
            quota = receiptQuotaRepository,
            baseUrl = BuildConfig.GOPINKMONEY_URL,
        )
    }

    /** Квота проверок отдельным запросом; сервер не вызывает провайдера и не тратит лимит. */
    val receiptQuotaSource: ReceiptQuotaSource by lazy {
        ProxyReceiptQuotaSource(
            sessions = sessionRepository,
            baseUrl = BuildConfig.GOPINKMONEY_URL,
        )
    }

    /** Последняя квота проверок, которую сообщил сервер; только подсказка для настроек. */
    val receiptQuotaRepository: ReceiptQuotaRepository by lazy {
        ReceiptQuotaStore(appContext)
    }

    val observeReceiptQuota: ObserveReceiptQuotaUseCase by lazy {
        ObserveReceiptQuotaUseCase(receiptQuotaRepository)
    }

    val refreshReceiptQuota: RefreshReceiptQuotaUseCase by lazy {
        RefreshReceiptQuotaUseCase(receiptQuotaSource, receiptQuotaRepository)
    }

    val buildCheckoutFromReceipt: BuildCheckoutFromReceiptUseCase by lazy {
        BuildCheckoutFromReceiptUseCase()
    }

    val fetchReceipt: FetchReceiptUseCase by lazy { FetchReceiptUseCase(receiptSource) }

    val deleteTransaction: DeleteTransactionUseCase by lazy { DeleteTransactionUseCase(ledgerRepository) }

    val copyTransaction: CopyTransactionUseCase by lazy { CopyTransactionUseCase(ledgerRepository) }

    /** Подписка Activity: синхронизация на первом запуске и каждом возврате из фона. */
    val observeForegroundSync: ObserveForegroundSyncUseCase by lazy {
        ObserveForegroundSyncUseCase(sessionRepository) { synchronize() }
    }

    /** Единая синхронизация: счета, статьи и инвестиции. Кнопка в настройках и вход в приложение. */
    val synchronize: SyncAllUseCase by lazy {
        SyncAllUseCase(
            accounts = accountSyncRepository,
            categories = categorySyncRepository,
            investments = investmentRepository,
            session = sessionRepository,
        )
    }

    val login: LoginUseCase by lazy { LoginUseCase(authRepository) }

    val register: RegisterUseCase by lazy { RegisterUseCase(authRepository) }

    val refreshToken: RefreshTokenUseCase by lazy { RefreshTokenUseCase(authRepository) }

    val ensureSession: EnsureSessionUseCase by lazy {
        EnsureSessionUseCase(sessionRepository, refreshToken, authRepository)
    }

    val logout: LogoutUseCase by lazy {
        LogoutUseCase(authRepository, sessionRepository, appLockRepository)
    }

    // ------------------------------------------------------------------ goPinkMoney

    val refreshMarketData: RefreshMarketDataUseCase by lazy {
        RefreshMarketDataUseCase(marketRepository)
    }

    /** Прогрев публичного кэша на входе; тестовый контейнер может отключить его. */
    open suspend fun warmMarketData() {
        refreshMarketData()
    }

    val observeSecurities: ObserveSecuritiesUseCase by lazy {
        ObserveSecuritiesUseCase(marketRepository)
    }

    val observeInvestments: ObserveInvestmentsUseCase by lazy {
        ObserveInvestmentsUseCase(investmentRepository)
    }

    val saveInvestment: SaveInvestmentUseCase by lazy {
        SaveInvestmentUseCase(investmentRepository)
    }

    val deleteInvestment: DeleteInvestmentUseCase by lazy {
        DeleteInvestmentUseCase(investmentRepository)
    }

    val refreshInvestments: RefreshInvestmentsUseCase by lazy {
        RefreshInvestmentsUseCase(investmentRepository)
    }

    val exportCsv: ExportCsvUseCase by lazy { ExportCsvUseCase(csvExporter) }

    // ------------------------------------------------------------------ app lock

    val observeAppLock: ObserveAppLockUseCase by lazy { ObserveAppLockUseCase(appLockRepository) }

    val enableAppLock: EnableAppLockUseCase by lazy {
        EnableAppLockUseCase(appLockRepository, appLockSession)
    }

    val disableAppLock: DisableAppLockUseCase by lazy {
        DisableAppLockUseCase(appLockRepository, appLockSession)
    }

    val verifyPin: VerifyPinUseCase by lazy { VerifyPinUseCase(appLockRepository) }

    /**
     * Подготовка данных на входе: синк (если включён автосинк) и прогрев снимка. Синк живёт
     * в [appScope], поэтому медленная сеть не держит замок дольше гейта в use case.
     */
    val prepareAfterUnlock: PrepareAfterUnlockUseCase by lazy {
        PrepareAfterUnlockUseCase(snapshotCache = ledgerSnapshotCache)
    }

    val unlockSession: UnlockSessionUseCase by lazy { UnlockSessionUseCase(appLockSession) }

    val setBiometric: SetBiometricUseCase by lazy { SetBiometricUseCase(appLockRepository) }

    /**
     * `BiometricPrompt` привязан к Activity, поэтому authenticator создаётся на экран,
     * а не хранится в контейнере. UI получает доменный порт и не импортирует `data`.
     */
    fun biometricAuthenticator(activity: FragmentActivity): BiometricAuthenticator =
        BiometricAuthenticatorImpl(activity)
}
