package ru.procoins.reborn.ui.screens.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AppLockResult
import ru.procoins.reborn.domain.model.PinCode
import ru.procoins.reborn.domain.usecase.CheckBiometricAvailabilityUseCase
import ru.procoins.reborn.domain.usecase.LogoutUseCase
import ru.procoins.reborn.domain.usecase.ObserveAppLockUseCase
import ru.procoins.reborn.domain.usecase.PrepareAfterUnlockUseCase
import ru.procoins.reborn.domain.usecase.UnlockSessionUseCase
import ru.procoins.reborn.domain.usecase.VerifyPinUseCase
import ru.procoins.reborn.ui.components.REJECT_ANIMATION_MILLIS
import ru.procoins.reborn.ui.components.UNLOCK_ANIMATION_MILLIS
import ru.procoins.reborn.ui.model.UiText

sealed interface AppLockUiState {
    data object Loading : AppLockUiState

    data class Content(
        val pinLength: Int,
        val entered: String,
        val error: UiText?,
        val cooldownSeconds: Int,
        val biometricEnabled: Boolean,
        val biometricAvailable: Boolean,
        /** Вход уже разрешён: идёт анимация точек, данные готовятся, ввод заблокирован. */
        val unlocking: Boolean,
        /** Код неверный: точки подсвечены ошибкой и плавно сбрасываются, ввод заблокирован. */
        val rejected: Boolean = false,
    ) : AppLockUiState
}

sealed interface AppLockUiEvent {
    data class Digit(val value: String) : AppLockUiEvent
    data object Backspace : AppLockUiEvent
    data object BiometricSucceeded : AppLockUiEvent
    data object BiometricFailed : AppLockUiEvent
    data object BiometricCancelled : AppLockUiEvent
    data object ForgotPin : AppLockUiEvent
}

class AppLockViewModel(
    observeAppLock: ObserveAppLockUseCase,
    private val verifyPin: VerifyPinUseCase,
    private val prepareAfterUnlock: PrepareAfterUnlockUseCase,
    private val unlockSession: UnlockSessionUseCase,
    private val logout: LogoutUseCase,
    private val checkBiometricAvailability: CheckBiometricAvailabilityUseCase,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _uiState = MutableStateFlow<AppLockUiState>(AppLockUiState.Loading)
    val uiState: StateFlow<AppLockUiState> = _uiState.asStateFlow()

    private var pinLength = PinCode.LENGTH
    private var entered = ""
    private var error: UiText? = null
    private var attemptsLeft = MAX_ATTEMPTS
    private var cooldownUntil = 0L
    private var cooldownJob: Job? = null
    private var checking = false
    private var unlocking = false
    private var rejected = false
    private var rejectJob: Job? = null
    private var biometricEnabled = false
    private var biometricAvailable = false
    private var settingsLoaded = false

    init {
        viewModelScope.launch {
            biometricAvailable = checkBiometricAvailability()
            if (settingsLoaded) publish()
        }
        viewModelScope.launch {
            observeAppLock().collect { settings ->
                // Длина из хранилища: новые коды всегда 4, старые 5–6 всё ещё открываются.
                pinLength = settings.pinLength
                    .takeIf { settings.hasPin && it >= PinCode.LENGTH }
                    ?: PinCode.LENGTH
                biometricEnabled = settings.biometricEnabled
                settingsLoaded = true
                publish()
            }
        }
    }

    fun handleEvent(event: AppLockUiEvent) {
        when (event) {
            is AppLockUiEvent.Digit -> digit(event.value)
            AppLockUiEvent.Backspace -> backspace()
            AppLockUiEvent.BiometricSucceeded -> startUnlocking()
            AppLockUiEvent.BiometricFailed -> {
                error = UiText.Res(R.string.lock_error_biometric)
                publish()
            }
            AppLockUiEvent.BiometricCancelled -> {
                error = null
                publish()
            }
            AppLockUiEvent.ForgotPin -> viewModelScope.launch { logout() }
        }
    }

    private fun digit(value: String) {
        if (unlocking || checking || rejected || cooldownSeconds() > 0) return
        if (entered.length >= pinLength) return
        error = null
        entered += value
        if (entered.length == pinLength) {
            verify(entered)
        } else {
            publish()
        }
    }

    private fun backspace() {
        if (unlocking || checking || rejected || entered.isEmpty()) return
        error = null
        entered = entered.dropLast(1)
        publish()
    }

    private fun verify(pin: String) {
        checking = true
        // Введённые точки остаются на экране, пока проверяется код: при успехе их сменяет
        // анимация входа, при ошибке — красная подсветка и плавный сброс.
        publish()
        viewModelScope.launch {
            val result = verifyPin(pin)
            checking = false
            if (result is AppLockResult.Ok) {
                startUnlocking()
            } else {
                rejectPin()
            }
        }
    }

    /**
     * Вход разрешён кодом или отпечатком: сначала готовим данные и только потом снимаем
     * блокировку. Пока идёт подготовка, идёт анимация точек, а ввод и отпечаток заблокированы.
     * Анимация входа не обрывается: если данные готовы раньше неё, замок досматривает её.
     */
    private fun startUnlocking() {
        if (unlocking) return
        rejectJob?.cancel()
        rejected = false
        unlocking = true
        error = null
        entered = ""
        publish()
        viewModelScope.launch {
            val startedAt = now()
            prepareAfterUnlock()
            val remaining = UNLOCK_ANIMATION_MILLIS - (now() - startedAt)
            if (remaining > 0) delay(remaining)
            unlockSession()
            unlocking = false
            publish()
        }
    }

    /**
     * Код неверный: точки остаются заполненными, подсвечиваются ошибкой и через
     * [REJECT_ANIMATION_MILLIS] плавно сбрасываются в пустой формат ввода. Ввод на это время
     * заблокирован; сообщение об ошибке и счётчик попыток остаются на экране.
     * Пять промахов подряд — пауза, чтобы код нельзя было перебрать вручную.
     */
    private fun rejectPin() {
        rejected = true
        attemptsLeft = (attemptsLeft - 1).coerceAtLeast(0)
        if (attemptsLeft == 0) {
            cooldownUntil = now() + COOLDOWN_MILLIS
            attemptsLeft = MAX_ATTEMPTS
            startCooldown()
        } else {
            error = UiText.Res(R.string.lock_error_wrong, listOf(attemptsLeft))
            publish()
        }
        rejectJob?.cancel()
        rejectJob = viewModelScope.launch {
            delay(REJECT_ANIMATION_MILLIS.toLong())
            rejected = false
            entered = ""
            publish()
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            // Конец паузы считается тиками `delay`, а не системными часами: перевод времени
            // не может сократить блокировку. Показываемые секунды берутся из `now()` —
            // это только отображение остатка.
            repeat(COOLDOWN_SECONDS) {
                publish()
                delay(TICK_MILLIS)
            }
            cooldownUntil = 0
            error = null
            publish()
        }
    }

    private fun cooldownSeconds(): Int =
        (((cooldownUntil - now()).coerceAtLeast(0) + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()

    private fun publish() {
        val seconds = cooldownSeconds()
        _uiState.value = AppLockUiState.Content(
            pinLength = pinLength,
            entered = entered,
            error = if (seconds > 0) {
                UiText.Res(R.string.lock_error_cooldown, listOf(seconds))
            } else {
                error
            },
            cooldownSeconds = seconds,
            biometricEnabled = biometricEnabled,
            biometricAvailable = biometricAvailable,
            unlocking = unlocking,
            rejected = rejected,
        )
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
        const val COOLDOWN_SECONDS = 30
        const val COOLDOWN_MILLIS = COOLDOWN_SECONDS * 1_000L
        const val TICK_MILLIS = 1_000L
        const val MILLIS_PER_SECOND = 1_000L
    }
}
