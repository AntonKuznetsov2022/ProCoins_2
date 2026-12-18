package ru.procoins.reborn.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.domain.usecase.CheckBiometricAvailabilityUseCase
import ru.procoins.reborn.domain.usecase.CountTransactionsUseCase
import ru.procoins.reborn.domain.usecase.DisableAppLockUseCase
import ru.procoins.reborn.domain.usecase.ExportCsvUseCase
import ru.procoins.reborn.domain.usecase.LogoutUseCase
import ru.procoins.reborn.domain.usecase.ObserveAppLockUseCase
import ru.procoins.reborn.domain.usecase.ObserveAutoSyncUseCase
import ru.procoins.reborn.domain.usecase.ObserveEmailUseCase
import ru.procoins.reborn.domain.usecase.ObserveLastSyncUseCase
import ru.procoins.reborn.domain.usecase.ObserveReceiptQuotaUseCase
import ru.procoins.reborn.domain.usecase.ObserveThemeModeUseCase
import ru.procoins.reborn.domain.usecase.SetAutoSyncUseCase
import ru.procoins.reborn.domain.usecase.SetBiometricUseCase
import ru.procoins.reborn.domain.usecase.SetThemeModeUseCase
import ru.procoins.reborn.domain.usecase.SynchronizeUseCase
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText
import java.io.File

sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    /** Загрузка не удалась: экран показывает текст и кнопку повтора. */
    data class Error(val message: UiText) : SettingsUiState

    data class Content(
        val email: String,
        val autoSync: Boolean,
        val lastSyncAt: Long?,
        val localOperations: Int,
        val busy: Boolean,
        val appLockEnabled: Boolean,
        val biometricEnabled: Boolean,
        val biometricAvailable: Boolean,
        val receiptQuota: ReceiptQuota,
        val themeMode: ThemeMode,
    ) : SettingsUiState
}

sealed interface SettingsUiEvent {
    data object Retry : SettingsUiEvent
    data class AutoSyncChanged(val enabled: Boolean) : SettingsUiEvent
    data object SyncNow : SettingsUiEvent
    data object ExportCsv : SettingsUiEvent
    data object Logout : SettingsUiEvent
    data object AppLockDisable : SettingsUiEvent
    data class BiometricChanged(val enabled: Boolean) : SettingsUiEvent
    data class ThemeModeChanged(val mode: ThemeMode) : SettingsUiEvent
}

sealed interface SettingsUiEffect : UiEffect {
    data class ShowMessage(override val text: UiText) : SettingsUiEffect, MessageEffect
    data class ShareFile(val file: File) : SettingsUiEffect
}

class SettingsViewModel(
    private val observeEmail: ObserveEmailUseCase,
    private val observeAutoSync: ObserveAutoSyncUseCase,
    private val observeLastSync: ObserveLastSyncUseCase,
    private val countTransactions: CountTransactionsUseCase,
    private val synchronize: SynchronizeUseCase,
    private val exportCsv: ExportCsvUseCase,
    private val logoutUseCase: LogoutUseCase,
    private val setAutoSyncUseCase: SetAutoSyncUseCase,
    private val observeAppLock: ObserveAppLockUseCase,
    private val disableAppLock: DisableAppLockUseCase,
    private val setBiometric: SetBiometricUseCase,
    private val observeReceiptQuota: ObserveReceiptQuotaUseCase,
    private val observeThemeMode: ObserveThemeModeUseCase,
    private val setThemeMode: SetThemeModeUseCase,
    /** Доступность сканера: binder-вызов уходит на фоновый диспетчер внутри use case. */
    private val checkBiometricAvailability: CheckBiometricAvailabilityUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow<SettingsUiState>(SettingsUiState.Loading)
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<SettingsUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<SettingsUiEffect> = _uiEffect.asSharedFlow()

    private val biometricAvailable = MutableStateFlow(false)

    private var busy = false
    private var localOperations = 0
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            biometricAvailable.value = checkBiometricAvailability()
        }
        load()
    }

    /**
     * Загрузка настроек из потоков сессии. Сбой любого из них — экран ошибки с повтором,
     * а не вечная загрузка: раньше `collect` падал молча и состояние оставалось Loading.
     */
    private fun load() {
        loadJob?.cancel()
        _uiState.value = SettingsUiState.Loading
        loadJob = viewModelScope.launch {
            try {
                localOperations = countTransactions()
                combine(
                    observeEmail(),
                    observeAutoSync(),
                    observeLastSync(),
                    observeAppLock(),
                    // combine типизирован до 5 потоков: остальные сводим в тройку заранее.
                    combine(
                        observeReceiptQuota(),
                        observeThemeMode(),
                        biometricAvailable,
                    ) { quota, theme, available -> Triple(quota, theme, available) },
                ) { email, autoSync, lastSync, lock, extra ->
                    SettingsInput(
                        email = email,
                        autoSync = autoSync,
                        lastSyncAt = lastSync,
                        appLockEnabled = lock.hasPin,
                        biometricEnabled = lock.biometricEnabled,
                        receiptQuota = extra.first,
                        themeMode = extra.second,
                        biometricAvailable = extra.third,
                    )
                }.collect { input ->
                    _uiState.value = SettingsUiState.Content(
                        email = input.email,
                        autoSync = input.autoSync,
                        lastSyncAt = input.lastSyncAt,
                        localOperations = localOperations,
                        busy = busy,
                        appLockEnabled = input.appLockEnabled,
                        biometricEnabled = input.biometricEnabled,
                        biometricAvailable = input.biometricAvailable,
                        receiptQuota = input.receiptQuota,
                        themeMode = input.themeMode,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = SettingsUiState.Error(AppError.Unexpected(e.message).toUiText())
            }
        }
    }

    fun handleEvent(event: SettingsUiEvent) {
        when (event) {
            SettingsUiEvent.Retry -> load()
            is SettingsUiEvent.AutoSyncChanged -> setAutoSync(event.enabled)
            SettingsUiEvent.SyncNow -> syncNow()
            SettingsUiEvent.ExportCsv -> export()
            SettingsUiEvent.Logout -> logout()
            SettingsUiEvent.AppLockDisable -> disableLock()
            is SettingsUiEvent.BiometricChanged -> changeBiometric(event.enabled)
            is SettingsUiEvent.ThemeModeChanged -> viewModelScope.launch { setThemeMode(event.mode) }
        }
    }

    private fun disableLock() {
        viewModelScope.launch {
            disableAppLock()
            emitMessage(UiText.Res(R.string.settings_app_lock_disabled))
        }
    }

    private fun changeBiometric(enabled: Boolean) {
        if (enabled && !biometricAvailable.value) {
            emitMessage(UiText.Res(R.string.settings_biometric_unavailable))
            return
        }
        viewModelScope.launch {
            setBiometric(enabled)
            emitMessage(
                UiText.Res(
                    if (enabled) {
                        R.string.settings_biometric_enabled
                    } else {
                        R.string.settings_biometric_disabled
                    }
                )
            )
        }
    }

    private fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch { setAutoSyncUseCase(enabled) }
    }

    private fun syncNow() {
        if (busy) return
        updateBusy(true)
        viewModelScope.launch {
            emitMessage(synchronize().toUiText())
            refreshCounters()
            updateBusy(false)
        }
    }

    private fun export() {
        if (busy) return
        updateBusy(true)
        viewModelScope.launch {
            when (val result = exportCsv()) {
                is ApiResult.Ok -> {
                    _uiEffect.emit(SettingsUiEffect.ShareFile(File(result.value.path)))
                    emitMessage(UiText.Res(R.string.settings_csv_ready))
                }
                is ApiResult.Failure -> emitMessage(UiText.Res(R.string.error_export))
            }
            updateBusy(false)
        }
    }

    private fun logout() {
        viewModelScope.launch { logoutUseCase() }
    }

    private suspend fun refreshCounters() {
        localOperations = countTransactions()
        val current = _uiState.value
        if (current is SettingsUiState.Content) {
            _uiState.value = current.copy(localOperations = localOperations)
        }
    }

    private fun updateBusy(value: Boolean) {
        busy = value
        val current = _uiState.value
        if (current is SettingsUiState.Content) {
            _uiState.value = current.copy(busy = value)
        }
    }

    private fun emitMessage(text: UiText) {
        viewModelScope.launch { _uiEffect.emit(SettingsUiEffect.ShowMessage(text)) }
    }

    private data class SettingsInput(
        val email: String,
        val autoSync: Boolean,
        val lastSyncAt: Long?,
        val appLockEnabled: Boolean,
        val biometricEnabled: Boolean,
        val receiptQuota: ReceiptQuota,
        val themeMode: ThemeMode,
        val biometricAvailable: Boolean,
    )

    private companion object {
        const val EFFECT_BUFFER = 1
    }
}