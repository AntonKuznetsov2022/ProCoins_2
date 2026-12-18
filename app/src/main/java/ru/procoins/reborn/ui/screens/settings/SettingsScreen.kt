package ru.procoins.reborn.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppButton
import ru.procoins.reborn.ui.components.AppCard
import ru.procoins.reborn.ui.components.AppChipRow
import ru.procoins.reborn.ui.components.AppConfirmDialog
import ru.procoins.reborn.ui.components.AppOutlinedButton
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppSwitchRow
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.KeyValueRow
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.SectionHeader
import ru.procoins.reborn.ui.components.tabContentPadding
import ru.procoins.reborn.ui.format.quotaMoment
import ru.procoins.reborn.ui.format.syncStatus
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import java.io.File
import java.time.Instant

@Composable
fun SettingsScreen(
    onSetupPin: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = appViewModel {
        SettingsViewModel(
            observeEmail = it.observeEmail,
            observeAutoSync = it.observeAutoSync,
            observeLastSync = it.observeLastSync,
            countTransactions = it.countTransactions,
            synchronize = it.synchronize,
            exportCsv = it.exportCsv,
            logoutUseCase = it.logout,
            setAutoSyncUseCase = it.setAutoSync,
            observeAppLock = it.observeAppLock,
            disableAppLock = it.disableAppLock,
            setBiometric = it.setBiometric,
            observeReceiptQuota = it.observeReceiptQuota,
            observeThemeMode = it.observeThemeMode,
            setThemeMode = it.setThemeMode,
            // Проверку делает use case на фоновом диспетчере, а не первый кадр вкладки.
            checkBiometricAvailability = it.checkBiometricAvailability,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is SettingsUiEffect.ShareFile) {
            shareCsv(context, effect.file)
        }
    }

    SettingsContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onSetupPin = onSetupPin,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun SettingsContent(
    state: SettingsUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (SettingsUiEvent) -> Unit,
    onSetupPin: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var confirmLockDisable by rememberSaveable { mutableStateOf(false) }

    AppScreenScaffold(
        title = stringResource(R.string.nav_settings),
        onBack = onBack,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    ) { inner ->
        when (state) {
            SettingsUiState.Loading -> LoadingState()
            is SettingsUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(SettingsUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is SettingsUiState.Content -> SettingsList(
                state = state,
                inner = inner,
                onEvent = onEvent,
                onLogoutRequested = { confirmLogout = true },
                onAppLockEnableRequested = onSetupPin,
                onAppLockDisableRequested = { confirmLockDisable = true },
            )
        }
    }

    if (confirmLogout) {
        AppConfirmDialog(
            title = stringResource(R.string.settings_logout_title),
            message = stringResource(R.string.settings_logout_message),
            confirmLabel = stringResource(R.string.action_logout),
            destructive = true,
            onConfirm = {
                confirmLogout = false
                onEvent(SettingsUiEvent.Logout)
            },
            onDismiss = { confirmLogout = false },
        )
    }

    if (confirmLockDisable) {
        AppConfirmDialog(
            title = stringResource(R.string.settings_app_lock_disable_title),
            message = stringResource(R.string.settings_app_lock_disable_message),
            confirmLabel = stringResource(R.string.settings_app_lock_disable_confirm),
            destructive = true,
            onConfirm = {
                confirmLockDisable = false
                onEvent(SettingsUiEvent.AppLockDisable)
            },
            onDismiss = { confirmLockDisable = false },
        )
    }
}

@Composable
private fun SettingsList(
    state: SettingsUiState.Content,
    inner: androidx.compose.foundation.layout.PaddingValues,
    onEvent: (SettingsUiEvent) -> Unit,
    onLogoutRequested: () -> Unit,
    onAppLockEnableRequested: () -> Unit,
    onAppLockDisableRequested: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = tabContentPadding(inner),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        item(key = "account") {
            AppCard(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.settings_account))
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                KeyValueRow(
                    label = stringResource(R.string.email_label),
                    value = state.email.ifBlank { stringResource(R.string.settings_value_empty) },
                )
                KeyValueRow(
                    label = stringResource(R.string.settings_last_sync),
                    value = if (state.lastSyncAt == null) {
                        stringResource(R.string.settings_never_synced)
                    } else {
                        syncStatus(state.lastSyncAt)
                    },
                )
                KeyValueRow(
                    label = stringResource(R.string.settings_local_operations),
                    value = state.localOperations.toString(),
                )
            }
        }

        item(key = "appearance") {
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Spacer(Modifier.size(dimensionResource(R.dimen.space_sm)))
                    SectionHeader(stringResource(R.string.settings_appearance))
                }
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                ThemeModeRow(
                    selected = state.themeMode,
                    onSelect = { onEvent(SettingsUiEvent.ThemeModeChanged(it)) },
                )
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                Text(
                    text = stringResource(R.string.settings_theme_hint),
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "receipts") {
            val quota = state.receiptQuota
            AppCard(
                Modifier
                    .fillMaxWidth()
                    .testTag("settings_receipt_quota"),
            ) {
                SectionHeader(stringResource(R.string.settings_receipts))
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                KeyValueRow(
                    label = stringResource(R.string.settings_receipt_quota_used),
                    value = stringResource(
                        R.string.settings_receipt_quota_used_value,
                        quota.used,
                        quota.limit,
                    ),
                    valueColor = quotaColor(quota),
                )
                KeyValueRow(
                    label = stringResource(R.string.settings_receipt_quota_left),
                    value = quota.remaining.toString(),
                    valueColor = quotaColor(quota),
                )
                KeyValueRow(
                    label = stringResource(R.string.settings_receipt_quota_reset),
                    value = quotaMoment(quota.resetsAt),
                )
                KeyValueRow(
                    label = stringResource(R.string.settings_receipt_quota_checked),
                    value = quota.checkedAt?.let { quotaMoment(it) }
                        ?: stringResource(R.string.settings_receipt_quota_never),
                )
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                Text(
                    text = if (quota.demo) {
                        stringResource(R.string.settings_receipt_quota_demo)
                    } else {
                        pluralStringResource(
                            R.plurals.settings_receipt_quota_hint_limit,
                            quota.limit,
                            quota.limit,
                        )
                    },
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "security") {
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Spacer(Modifier.size(dimensionResource(R.dimen.space_sm)))
                    SectionHeader(stringResource(R.string.settings_security))
                }
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                AppSwitchRow(
                    title = stringResource(R.string.settings_app_lock),
                    hint = stringResource(R.string.settings_app_lock_hint),
                    checked = state.appLockEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) onAppLockEnableRequested() else onAppLockDisableRequested()
                    },
                    switchTag = "switch_app_lock",
                )
                if (state.appLockEnabled) {
                    Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                    AppSwitchRow(
                        title = stringResource(R.string.settings_biometric),
                        hint = stringResource(
                            if (state.biometricAvailable) {
                                R.string.settings_biometric_hint
                            } else {
                                R.string.settings_biometric_unavailable
                            }
                        ),
                        checked = state.biometricEnabled && state.biometricAvailable,
                        onCheckedChange = { onEvent(SettingsUiEvent.BiometricChanged(it)) },
                        enabled = state.biometricAvailable,
                        switchTag = "switch_biometric",
                    )
                }
            }
        }

        item(key = "auto_sync") {
            AppCard(Modifier.fillMaxWidth()) {
                AppSwitchRow(
                    title = stringResource(R.string.settings_auto_sync),
                    hint = stringResource(R.string.settings_auto_sync_hint),
                    checked = state.autoSync,
                    onCheckedChange = { onEvent(SettingsUiEvent.AutoSyncChanged(it)) },
                    switchTag = "switch_auto_sync",
                )
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                AppButton(
                    text = stringResource(R.string.settings_sync_now),
                    onClick = { onEvent(SettingsUiEvent.SyncNow) },
                    enabled = !state.busy,
                    loading = state.busy,
                    icon = Icons.Filled.Refresh,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "data") {
            AppCard(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.settings_data))
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                AppOutlinedButton(
                    text = stringResource(R.string.settings_export_csv),
                    onClick = { onEvent(SettingsUiEvent.ExportCsv) },
                    enabled = !state.busy,
                    icon = Icons.Filled.Download,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "compatibility") {
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Spacer(Modifier.size(dimensionResource(R.dimen.space_sm)))
                    SectionHeader(stringResource(R.string.settings_compatibility))
                }
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                Text(
                    text = stringResource(R.string.settings_compatibility_body),
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "logout") {
            AppOutlinedButton(
                text = stringResource(R.string.settings_logout),
                onClick = onLogoutRequested,
                icon = Icons.AutoMirrored.Filled.Logout,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("action_logout"),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
            )
        }
    }
}

/** Выбор темы: один ряд `AppChipRow`, тот же, что у фильтров и периодов (`AGENTS.md` §9). */
@Composable
private fun ThemeModeRow(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    AppChipRow(
        items = ThemeMode.entries,
        isSelected = { it == selected },
        onSelect = onSelect,
        wrap = true,
        testTag = { "theme_${it.name.lowercase()}" },
        label = { stringResource(it.labelRes()) },
    )
}

@StringRes
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.System -> R.string.settings_theme_system
    ThemeMode.Light -> R.string.settings_theme_light
    ThemeMode.Dark -> R.string.settings_theme_dark
}

/** Остаток подсвечиваем заранее: и «мало», и «ноль» — предупреждение о лимите (§6), не декор. */
@Composable
private fun quotaColor(quota: ReceiptQuota): Color = when {
    quota.exhausted || quota.low -> MaterialTheme.colorScheme.error
    else -> Color.Unspecified
}

private fun shareCsv(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.settings_share_csv)))
}

@Preview(name = "Settings · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Settings · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsContentPreview() {
    ProCoinsTheme {
        SettingsContent(
            state = SettingsUiState.Content(
                email = "user@example.com",
                autoSync = true,
                lastSyncAt = 1_761_303_600_000L,
                localOperations = 128,
                busy = false,
                appLockEnabled = true,
                biometricEnabled = true,
                biometricAvailable = true,
                themeMode = ThemeMode.System,
                receiptQuota = ReceiptQuota(
                    limit = 15,
                    used = 3,
                    resetsAt = Instant.parse("2026-10-26T21:00:00Z"),
                    checkedAt = Instant.parse("2026-10-26T09:14:00Z"),
                ),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onSetupPin = {},
        )
    }
}

/**
 * Error-состояние (P1 #4 аудита): тот же [ErrorState], что у остальных экранов —
 * текст причины и «Повторить». Раньше сбой загрузки оставлял экран в Loading навсегда.
 */
@Preview(name = "Settings · Error · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Settings · Error · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsErrorPreview() {
    ProCoinsTheme {
        SettingsContent(
            state = SettingsUiState.Error(UiText.Res(R.string.error_network)),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onSetupPin = {},
        )
    }
}