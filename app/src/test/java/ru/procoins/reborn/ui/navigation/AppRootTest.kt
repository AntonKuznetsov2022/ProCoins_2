package ru.procoins.reborn.ui.navigation

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.di.AppContainer
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSyncReport
import ru.procoins.reborn.domain.model.SecurityQuote
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.AuthRepository
import ru.procoins.reborn.domain.repository.InvestmentRepository
import ru.procoins.reborn.domain.repository.MarketRepository
import ru.procoins.reborn.domain.repository.SessionRepository
import ru.procoins.reborn.domain.repository.SyncRepository
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.FakeAppLockRepository
import ru.procoins.reborn.ui.FakeAuthRepository
import ru.procoins.reborn.ui.FakeSyncRepository
import ru.procoins.reborn.ui.LocalContainer
import ru.procoins.reborn.ui.testSnapshotCache
import ru.procoins.reborn.ui.uiSession

/** Навигационный корень: гейт сессии/замка и каркас вкладок с фейковым контейнером. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class AppRootTest : ComposeTestBase() {

    private class TestContainer(
        context: Context,
        session: SessionRepository,
        lock: AppLockRepository,
        sync: SyncRepository,
        auth: AuthRepository = FakeAuthRepository(),
    ) : AppContainer(context) {
        override val sessionRepository: SessionRepository = session
        override val authRepository: AuthRepository = auth
        override val appLockRepository: AppLockRepository = lock
        override val syncRepository: SyncRepository = sync
        override val ledgerSnapshotCache = testSnapshotCache()
        override val marketRepository: MarketRepository = FakeInvestMarketRepository()
        override val investmentRepository: InvestmentRepository = FakeInvestRepository()

        override suspend fun warmMarketData() = Unit
    }

    private fun root(
        session: Session?,
        lock: AppLockSettings = AppLockSettings(),
        sync: FakeSyncRepository = FakeSyncRepository(),
        auth: AuthRepository = FakeAuthRepository(),
        setupRequested: Boolean = false,
    ): TestContainer {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = TestContainer(
            context = context,
            session = FakeSessionRepository(session),
            lock = FakeAppLockRepository(lock),
            sync = sync,
            auth = auth,
        )
        if (setupRequested) container.appLockSession.requestSetup()
        setContent {
            CompositionLocalProvider(LocalContainer provides container) {
                AppRoot()
            }
        }
        return container
    }

    @Test
    fun loadingGateShowsProgress() {
        val delegate = FakeSessionRepository(uiSession())
        val pending = object : SessionRepository by delegate {
            override val session: Flow<Session?> = emptyFlow()
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        setContent {
            CompositionLocalProvider(
                LocalContainer provides TestContainer(
                    context = context,
                    session = pending,
                    lock = FakeAppLockRepository(),
                    sync = FakeSyncRepository(),
                ),
            ) {
                AppRoot()
            }
        }
        compose.waitForIdle()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.loading)).assertIsDisplayed()
        compose.onNodeWithTag("field_email").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun tabsAndFabRemainVisibleOnNarrowScreen() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes)).fetchSemanticsNodes().isNotEmpty()
        }
        listOf(
            R.string.nav_budget,
            R.string.quickadd_title,
            R.string.nav_transactions,
            R.string.nav_accounts,
            R.string.nav_analytics,
            R.string.nav_planning,
        ).forEach { label ->
            compose.onNodeWithContentDescription(text(label)).assertIsDisplayed()
        }
        compose.onNodeWithContentDescription(text(R.string.action_add_transaction)).assertIsDisplayed()
    }

    @Test
    fun withoutSessionShowsLogin() {
        root(null)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.login_submit).uppercase()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("field_email").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.login_submit).uppercase()).assertIsDisplayed()
        compose.onNodeWithTag("action_register").assertIsDisplayed()
    }

    @Test
    fun loginOpensRegisterAndBackReturns() {
        root(null)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.login_submit).uppercase()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action_register").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.register_title)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.register_title)).assertIsDisplayed()
        compose.onNodeWithTag("field_register_email").assertIsDisplayed()
        compose.onNodeWithTag("action_back").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.login_submit).uppercase()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("field_email").assertIsDisplayed()
    }

    @Test
    fun lockedSessionShowsLockScreen() {
        root(
            session = uiSession(),
            lock = AppLockSettings(
                enabled = true,
                pinHash = "hash",
                salt = "salt",
                pinLength = 4,
            ),
        )
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.lock_title)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.lock_title)).assertIsDisplayed()
    }

    @Test
    fun signInRequestShowsCodeSetupWithSkip() {
        root(
            session = uiSession(),
            lock = AppLockSettings(
                enabled = true,
                pinHash = "hash",
                salt = "salt",
                pinLength = 4,
            ),
            setupRequested = true,
        )
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.pin_setup_title_create))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.pin_setup_title_create)).assertIsDisplayed()
        compose.onNodeWithTag("pin_setup_action_skip").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.lock_title)).assertDoesNotExist()
    }

    @Test
    fun skipCodeSetupAfterSignInOpensMain() {
        val container = root(
            session = uiSession(),
            lock = AppLockSettings(
                enabled = true,
                pinHash = "hash",
                salt = "salt",
                pinLength = 4,
            ),
            setupRequested = true,
        )
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("pin_setup_action_skip")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("pin_setup_action_skip").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.quickadd_block_incomes)).assertIsDisplayed()
        assertFalse(container.appLockSession.setupRequested.value)
    }

    @Test
    fun unlockedSessionShowsMainScaffoldWithTabsAndFab() {
        val sync = FakeSyncRepository()
        root(session = uiSession(), sync = sync)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.quickadd_block_incomes)).assertIsDisplayed()
        listOf(
            R.string.nav_budget,
            R.string.quickadd_title,
            R.string.nav_transactions,
            R.string.nav_accounts,
            R.string.nav_analytics,
            R.string.nav_planning,
        ).forEach { label ->
            compose.onAllNodesWithContentDescription(text(label)).fetchSemanticsNodes().let { nodes ->
                assertEquals(1, nodes.size)
            }
        }
        compose.onNodeWithTag("action_notifications").assertExists()
        compose.onNodeWithTag("action_settings").assertExists()
        compose.onNodeWithContentDescription(text(R.string.action_add_transaction)).assertExists()
        assertEquals(0, sync.syncs)
    }

    @Test
    fun tappingBudgetTabOpensBudgetScreen() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription(text(R.string.nav_budget)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(text(R.string.nav_budget)).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.budget_empty_hint)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.budget_empty_hint)).assertIsDisplayed()
        compose.onNodeWithTag("budget_month_strip").assertExists()
    }

    @Test
    fun avatarOpensSettingsDetailAndBackReturnsToTab() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action_settings").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.nav_settings)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.nav_settings)).assertIsDisplayed()
        compose.onNodeWithTag("action_back").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.quickadd_block_incomes)).assertIsDisplayed()
    }

    @Test
    fun notificationsBellOpensEmptyNotificationsScreenAndBackReturns() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action_notifications").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.notifications_title)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.notifications_title)).assertIsDisplayed()
        compose.onNodeWithTag("action_back").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.quickadd_block_incomes)).assertIsDisplayed()
    }

    @Test
    fun tappingAccountsTabOpensEmptyPlaceholder() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription(text(R.string.nav_accounts))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(text(R.string.nav_accounts)).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes)).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithContentDescription(text(R.string.nav_accounts)).assertIsSelected()
        compose.onNodeWithText(text(R.string.quickadd_block_incomes)).assertDoesNotExist()
        // «Счета» — вкладка: док и tab-топбар остаются, стрелки «Назад» нет.
        compose.onNodeWithTag("action_notifications").assertExists()
        compose.onNodeWithTag("action_settings").assertExists()
        compose.onNodeWithTag("action_back").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.nav_budget)).assertExists()
    }

    @Test
    fun settingsInvestmentsCardOpensInvestmentsAndBackReturns() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action_settings").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.nav_settings)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_investments"))
        compose.onNodeWithTag("settings_investments").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.invest_no_securities)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.invest_no_securities)).assertIsDisplayed()
        compose.onNodeWithTag("invest_login_login").assertDoesNotExist()

        compose.onNodeWithTag("action_back").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.nav_settings)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.nav_settings)).assertIsDisplayed()
    }

    @Test
    fun tappingAnalyticsTabNavigatesToAnalyticsScreen() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription(text(R.string.nav_analytics)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(text(R.string.nav_analytics)).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.analytics_period_3)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.analytics_period_3)).assertIsDisplayed()
    }

    @Test
    fun addTilesOpenNewExpenseIncomeAndAccountScreens() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes))
                .fetchSemanticsNodes().isNotEmpty()
        }

        assertEquals(
            R.string.quickadd_create_expense_title,
            openAddScreen("quickadd_add_expense"),
        )
        assertEquals(
            R.string.quickadd_create_income_title,
            openAddScreen("quickadd_add_income"),
        )
        assertEquals(
            R.string.quickadd_create_account_title,
            openAddScreen("quickadd_add_account"),
        )
    }

    private fun openAddScreen(tag: String): Int {
        compose.onNodeWithTag(tag).performClick()
        val titles = listOf(
            R.string.quickadd_create_expense_title,
            R.string.quickadd_create_income_title,
            R.string.quickadd_create_account_title,
        )
        compose.waitUntil(5_000) {
            titles.any { id ->
                compose.onAllNodesWithText(text(id)).fetchSemanticsNodes().isNotEmpty()
            }
        }
        val title = titles.first { id ->
            compose.onAllNodesWithText(text(id)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(title)).assertIsDisplayed()
        compose.onNodeWithTag("action_back").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_block_incomes))
                .fetchSemanticsNodes().isNotEmpty()
        }
        return title
    }

    private class FakeInvestMarketRepository : MarketRepository {
        private val securities = MutableStateFlow<List<SecurityQuote>>(emptyList())
        override fun observeSecurities(): Flow<List<SecurityQuote>> = securities
        override suspend fun refresh(): ApiResult<Unit> = ApiResult.Ok(Unit)
    }

    private class FakeInvestRepository : InvestmentRepository {
        override fun observeInvestments(): Flow<List<Investment>> = MutableStateFlow(emptyList())
        override suspend fun save(draft: InvestmentDraft): ApiResult<Unit> = ApiResult.Ok(Unit)
        override suspend fun delete(clientId: String): ApiResult<Unit> = ApiResult.Ok(Unit)
        override suspend fun sync(): ApiResult<InvestmentSyncReport> = ApiResult.Ok(InvestmentSyncReport())
        override suspend fun pull(): ApiResult<Int> = ApiResult.Ok(0)
    }
}