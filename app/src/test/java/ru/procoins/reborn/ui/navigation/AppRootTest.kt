package ru.procoins.reborn.ui.navigation

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.data.FakeSessionRepository
import ru.procoins.reborn.di.AppContainer
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.repository.AppLockRepository
import ru.procoins.reborn.domain.repository.SessionRepository
import ru.procoins.reborn.domain.repository.SyncRepository
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.FakeAppLockRepository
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
    ) : AppContainer(context) {
        override val sessionRepository: SessionRepository = session
        override val appLockRepository: AppLockRepository = lock
        override val syncRepository: SyncRepository = sync
        override val ledgerSnapshotCache = testSnapshotCache()
    }

    private fun root(
        session: Session?,
        lock: AppLockSettings = AppLockSettings(),
        sync: FakeSyncRepository = FakeSyncRepository(),
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = TestContainer(
            context = context,
            session = FakeSessionRepository(session),
            lock = FakeAppLockRepository(lock),
            sync = sync,
        )
        setContent {
            CompositionLocalProvider(LocalContainer provides container) {
                AppRoot()
            }
        }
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
        compose.onNodeWithText(text(R.string.login_subtitle)).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun tabsAndFabRemainVisibleOnNarrowScreen() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_empty)).fetchSemanticsNodes().isNotEmpty()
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
            compose.onAllNodesWithText(text(R.string.login_subtitle)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.login_subtitle)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.login_submit).uppercase()).assertIsDisplayed()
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
        compose.onNodeWithText(text(R.string.lock_subtitle)).assertIsDisplayed()
    }

    @Test
    fun unlockedSessionShowsMainScaffoldWithTabsAndFab() {
        val sync = FakeSyncRepository()
        root(session = uiSession(), sync = sync)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_empty)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.quickadd_empty)).assertIsDisplayed()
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
        assertEquals(1, sync.syncs)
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
        compose.onNodeWithContentDescription(text(R.string.budget_previous_month)).assertExists()
        compose.onNodeWithContentDescription(text(R.string.budget_next_month)).assertExists()
    }

    @Test
    fun avatarOpensSettingsDetailAndBackReturnsToTab() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_empty)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action_settings").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.nav_settings)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.nav_settings)).assertIsDisplayed()
        compose.onNodeWithTag("action_back").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_empty)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.quickadd_empty)).assertIsDisplayed()
    }

    @Test
    fun notificationsBellOpensEmptyNotificationsScreenAndBackReturns() {
        root(session = uiSession())
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_empty)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action_notifications").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.notifications_title)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.notifications_title)).assertIsDisplayed()
        compose.onNodeWithTag("action_back").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text(R.string.quickadd_empty)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.quickadd_empty)).assertIsDisplayed()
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
            compose.onAllNodesWithText(text(R.string.quickadd_empty)).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithContentDescription(text(R.string.nav_accounts)).assertIsSelected()
        compose.onNodeWithText(text(R.string.quickadd_empty)).assertDoesNotExist()
        // «Счета» — вкладка: док и tab-топбар остаются, стрелки «Назад» нет.
        compose.onNodeWithTag("action_notifications").assertExists()
        compose.onNodeWithTag("action_settings").assertExists()
        compose.onNodeWithTag("action_back").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.nav_budget)).assertExists()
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
}