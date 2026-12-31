package ru.procoins.reborn.ui.screens.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText
import java.time.Instant

/** Настройки: Loading/Content, тема, квота, переключатели, подтверждения выхода и замка. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class SettingsScreenTest : ComposeTestBase() {

    private fun state(
        busy: Boolean = false,
        appLockEnabled: Boolean = false,
        biometricEnabled: Boolean = false,
        biometricAvailable: Boolean = true,
        themeMode: ThemeMode = ThemeMode.System,
    ) = SettingsUiState.Content(
        email = "user@example.com",
        lastSyncAt = null,
        localOperations = 5,
        busy = busy,
        appLockEnabled = appLockEnabled,
        biometricEnabled = biometricEnabled,
        biometricAvailable = biometricAvailable,
        receiptQuota = ReceiptQuota(
            limit = 15,
            used = 3,
            resetsAt = Instant.parse("2026-12-16T00:00:00Z"),
            checkedAt = null,
            demo = true,
        ),
        themeMode = themeMode,
    )

    private fun content(
        value: SettingsUiState = state(),
        events: MutableList<SettingsUiEvent> = mutableListOf(),
        onSetupPin: () -> Unit = {},
    ) {
        setContent {
            SettingsContent(
                state = value,
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onEvent = { events += it },
                onSetupPin = onSetupPin,
            )
        }
    }

    @Test
    fun loadingShowsIndicator() {
        content(SettingsUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
        compose.onNodeWithText("Настройки").assertIsDisplayed()
    }

    @Test
    fun detailBackButtonEmitsBack() {
        var backs = 0
        setContent {
            SettingsContent(
                state = SettingsUiState.Loading,
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onEvent = {},
                onSetupPin = {},
                onBack = { backs++ },
            )
        }
        compose.onNodeWithTag("action_back").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun contentShowsAccountAppearanceQuotaAndSecurity() {
        content()
        compose.onNodeWithText("АККАУНТ").assertIsDisplayed()
        compose.onNodeWithText("user@example.com").assertIsDisplayed()
        compose.onNodeWithText("ОФОРМЛЕНИЕ").assertExists()
        compose.onNodeWithTag("theme_system").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_receipt_quota"))
        compose.onNodeWithText(text(R.string.settings_receipt_quota_demo)).assertExists()
        compose.onNodeWithText(text(R.string.settings_receipt_quota_used_value, 3, 15)).assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_sync_now"))
        compose.onNodeWithTag("settings_sync_now").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("action_logout"))
        compose.onNodeWithTag("action_logout").assertExists()
    }

    @Test
    fun syncNowButtonEmitsEvent() {
        val events = mutableListOf<SettingsUiEvent>()
        content(events = events)
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_sync_now"))
        compose.onNodeWithTag("settings_sync_now").performClick()
        assertEquals(listOf<SettingsUiEvent>(SettingsUiEvent.SyncNow), events)
    }

    @Test
    fun syncNowButtonIsDisabledWhileBusy() {
        content(value = state(busy = true))
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_sync_now"))
        compose.onNodeWithTag("settings_sync_now").assertIsNotEnabled()
    }

    @Test
    fun autoSyncSwitchAndHintAreGone() {
        content()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("action_logout"))
        compose.onNodeWithTag("switch_auto_sync").assertDoesNotExist()
        compose.onNodeWithText("Автосинхронизация").assertDoesNotExist()
        compose.onNodeWithText("Каждые 6 часов при наличии сети").assertDoesNotExist()
    }

    @Test
    fun themeChipEmitsThemeModeChanged() {
        val events = mutableListOf<SettingsUiEvent>()
        content(events = events)
        compose.onNodeWithTag("theme_dark").performClick()
        assertEquals(listOf<SettingsUiEvent>(SettingsUiEvent.ThemeModeChanged(ThemeMode.Dark)), events)
    }

    @Test
    fun appLockSwitchOffStateRequestsPinSetup() {
        var setupPin = 0
        content(onSetupPin = { setupPin++ })
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("switch_app_lock"))
        compose.onNodeWithTag("switch_app_lock").performClick()
        assertEquals(1, setupPin)
    }

    @Test
    fun enabledLockShowsBiometricAndDisablingAsksForConfirmation() {
        val events = mutableListOf<SettingsUiEvent>()
        content(
            value = state(appLockEnabled = true, biometricEnabled = true),
            events = events,
        )
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("switch_biometric"))
        compose.onNodeWithText(text(R.string.settings_biometric)).assertExists()
        compose.onNodeWithTag("switch_biometric").performClick()
        assertEquals(SettingsUiEvent.BiometricChanged(false), events.last())

        compose.onNodeWithTag("switch_app_lock").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.settings_app_lock_disable_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_app_lock_disable_confirm)).performClick()
        assertEquals(SettingsUiEvent.AppLockDisable, events.last())
    }

    @Test
    fun logoutAsksForConfirmationAndEmitsLogout() {
        val events = mutableListOf<SettingsUiEvent>()
        content(events = events)
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("action_logout"))
        compose.onNodeWithTag("action_logout").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.settings_logout_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_logout_message)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        assertTrue(events.isEmpty())
        compose.onNodeWithTag("action_logout").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.action_logout)).performClick()
        assertEquals(listOf<SettingsUiEvent>(SettingsUiEvent.Logout), events)
    }
    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<SettingsUiEvent>()
        content(SettingsUiState.Error(UiText.Res(R.string.error_unexpected)), events)
        compose.onNodeWithText(text(R.string.error_unexpected)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<SettingsUiEvent>(SettingsUiEvent.Retry), events)
    }

}