package ru.procoins.reborn.di

import android.content.Context
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.procoins.reborn.BuildConfig
import ru.procoins.reborn.data.biometric.BiometricAuthenticatorImpl
import ru.procoins.reborn.data.export.CsvExporterImpl
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.prefs.AppLockStore
import ru.procoins.reborn.data.prefs.ReceiptQuotaStore
import ru.procoins.reborn.data.prefs.SessionStore
import ru.procoins.reborn.data.receipt.DemoReceiptSource
import ru.procoins.reborn.data.remote.ProCoinsApi
import ru.procoins.reborn.data.remote.ProverkaChekaReceiptSource
import ru.procoins.reborn.data.repository.LedgerRepositoryImpl
import ru.procoins.reborn.data.repository.SyncRepositoryImpl
import ru.procoins.reborn.data.sync.WorkManagerAutoSyncScheduler
import ru.procoins.reborn.domain.model.AppLockSession
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.AutoSyncScheduler
import ru.procoins.reborn.domain.repository.BiometricAuthenticator
import ru.procoins.reborn.domain.repository.BiometricStatus
import ru.procoins.reborn.domain.repository.CsvExporter
import ru.procoins.reborn.domain.repository.LedgerRepository
import ru.procoins.reborn.domain.repository.ReceiptQuotaRepository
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
import ru.procoins.reborn.domain.usecase.CreateTagUseCase
import ru.procoins.reborn.domain.usecase.DeleteSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.DeleteTransactionUseCase
import ru.procoins.reborn.domain.usecase.DisableAppLockUseCase
import ru.procoins.reborn.domain.usecase.EnableAppLockUseCase
import ru.procoins.reborn.domain.usecase.ExportCsvUseCase
import ru.procoins.reborn.domain.usecase.FetchReceiptUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.LoadAllSubcategoriesUseCase
import ru.procoins.reborn.domain.usecase.LoadLedgerSnapshotUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.domain.usecase.LoadOperationTagsUseCase
import ru.procoins.reborn.domain.usecase.LoadTransactionFormUseCase
import ru.procoins.reborn.domain.usecase.LoginUseCase
import ru.procoins.reborn.domain.usecase.LogoutUseCase
import ru.procoins.reborn.domain.usecase.ObserveAppLockUseCase
import ru.procoins.reborn.domain.usecase.ObserveCategoriesUseCase
import ru.procoins.reborn.domain.usecase.ObserveEmailUseCase
import ru.procoins.reborn.domain.usecase.ObserveLastSyncUseCase
import ru.procoins.reborn.domain.usecase.ObserveAutoSyncUseCase
import ru.procoins.reborn.domain.usecase.ObserveThemeModeUseCase
import ru.procoins.reborn.domain.usecase.ObserveMonthTransactionsUseCase
import ru.procoins.reborn.domain.usecase.ObserveReceiptQuotaUseCase
import ru.procoins.reborn.domain.usecase.ObserveSubcategoriesUseCase
import ru.procoins.reborn.domain.usecase.PrepareAfterUnlockUseCase
import ru.procoins.reborn.domain.usecase.SaveCheckoutUseCase
import ru.procoins.reborn.domain.usecase.SaveSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.SaveTransactionUseCase
import ru.procoins.reborn.domain.usecase.SetAutoSyncUseCase
import ru.procoins.reborn.domain.usecase.SetBiometricUseCase
import ru.procoins.reborn.domain.usecase.SetThemeModeUseCase
import ru.procoins.reborn.domain.usecase.SynchronizeUseCase
import ru.procoins.reborn.domain.usecase.SyncOnEntryUseCase
import ru.procoins.reborn.domain.usecase.UnlockSessionUseCase
import ru.procoins.reborn.domain.usecase.UpdateAccountUseCase
import ru.procoins.reborn.domain.usecase.VerifyPinUseCase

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
            .createFlow("transactions", "categories", "subcategories", "budgets", emitInitialState = false)
            .map { }

    private val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    private val api: ProCoinsApi by lazy { ProCoinsApi() }

    // Открыто для Compose-стенда (§14): AppRoot подменяет гейт сессии и замка фейками.
    open val sessionRepository: SessionRepository by lazy { SessionStore(appContext) }

    open val appLockRepository: AppLockRepository by lazy { AppLockStore(appContext) }

    /** Флаг разблокировки живёт в процессе: после перезапуска код спрашивается снова. */
    val appLockSession: AppLockSession = AppLockSession()

    open val syncRepository: SyncRepository by lazy {
        SyncRepositoryImpl(database, api, sessionRepository)
    }

    val ledgerRepository: LedgerRepository by lazy {
        LedgerRepositoryImpl(database, sessionRepository)
    }

    val csvExporter: CsvExporter by lazy {
        CsvExporterImpl(appContext, database, sessionRepository)
    }

    val autoSyncScheduler: AutoSyncScheduler by lazy {
        WorkManagerAutoSyncScheduler(appContext)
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

    val setAutoSync: SetAutoSyncUseCase by lazy {
        SetAutoSyncUseCase(sessionRepository, autoSyncScheduler)
    }

    val countTransactions: CountTransactionsUseCase by lazy { CountTransactionsUseCase(ledgerRepository) }

    val observeAutoSync: ObserveAutoSyncUseCase by lazy { ObserveAutoSyncUseCase(sessionRepository) }

    val observeThemeMode: ObserveThemeModeUseCase by lazy { ObserveThemeModeUseCase(sessionRepository) }

    val setThemeMode: SetThemeModeUseCase by lazy { SetThemeModeUseCase(sessionRepository) }

    val loadTransactionForm: LoadTransactionFormUseCase by lazy {
        LoadTransactionFormUseCase(ledgerRepository)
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
     * Позиции чека. Пока токен провайдера не задан, источник локальный (демо): сценарий
     * проверяется на устройстве без сети и без оплаты запросов.
     */
    val receiptSource: ReceiptSource by lazy {
        val token = BuildConfig.RECEIPT_TOKEN
        if (token.isBlank()) {
            DemoReceiptSource()
        } else {
            ProverkaChekaReceiptSource(token, receiptQuotaRepository, BuildConfig.RECEIPT_API_URL)
        }
    }

    /**
     * Суточный лимит провайдера чеков. В демо-режиме счётчик показывается, но не расходуется:
     * запросов в сеть нет.
     */
    val receiptQuotaRepository: ReceiptQuotaRepository by lazy {
        ReceiptQuotaStore(
            context = appContext,
            limit = BuildConfig.RECEIPT_DAILY_LIMIT,
            demo = BuildConfig.RECEIPT_TOKEN.isBlank(),
        )
    }

    val observeReceiptQuota: ObserveReceiptQuotaUseCase by lazy {
        ObserveReceiptQuotaUseCase(receiptQuotaRepository)
    }

    val buildCheckoutFromReceipt: BuildCheckoutFromReceiptUseCase by lazy {
        BuildCheckoutFromReceiptUseCase()
    }

    val fetchReceipt: FetchReceiptUseCase by lazy { FetchReceiptUseCase(receiptSource) }

    val deleteTransaction: DeleteTransactionUseCase by lazy { DeleteTransactionUseCase(ledgerRepository) }

    val copyTransaction: CopyTransactionUseCase by lazy { CopyTransactionUseCase(ledgerRepository) }

    val synchronize: SynchronizeUseCase by lazy {
        // Синк мог обновить только курсы — без сброса кэша экраны остались бы на старом снимке.
        SynchronizeUseCase(syncRepository, onSynced = { ledgerSnapshotCache.invalidate() })
    }

    /** Синхронизация при входе: один раз за жизнь процесса, её зовут и замок, и каркас. */
    val syncOnEntry: SyncOnEntryUseCase by lazy { SyncOnEntryUseCase(synchronize) }

    val login: LoginUseCase by lazy { LoginUseCase(syncRepository) }

    val logout: LogoutUseCase by lazy {
        LogoutUseCase(syncRepository, sessionRepository, autoSyncScheduler, appLockRepository)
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
        PrepareAfterUnlockUseCase(
            syncOnEntry = syncOnEntry,
            snapshotCache = ledgerSnapshotCache,
            scope = appScope,
        )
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
