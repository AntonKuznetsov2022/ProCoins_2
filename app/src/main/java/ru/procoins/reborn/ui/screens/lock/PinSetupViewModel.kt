package ru.procoins.reborn.ui.screens.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.procoins.reborn.domain.model.AppLockResult
import ru.procoins.reborn.domain.model.PinCode
import ru.procoins.reborn.domain.model.PinError
import ru.procoins.reborn.domain.usecase.CheckBiometricAvailabilityUseCase
import ru.procoins.reborn.domain.usecase.EnableAppLockUseCase
import ru.procoins.reborn.domain.usecase.SetBiometricUseCase
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

/** Два шага создания кода: придумать и повторить. Оба — на одном экране со слайдом. */
enum class PinSetupStep {
    Create,
    Confirm,
}

sealed interface PinSetupUiState {
    data class Content(
        val step: PinSetupStep,
        val entered: String,
        val pinLength: Int,
        val error: UiText?,
        val saving: Boolean,
    ) : PinSetupUiState
}

sealed interface PinSetupUiEvent {
    data class Digit(val value: String) : PinSetupUiEvent
    data object Backspace : PinSetupUiEvent
    data object EditCode : PinSetupUiEvent
    data object BiometricSucceeded : PinSetupUiEvent
    data object BiometricSkipped : PinSetupUiEvent
}

sealed interface PinSetupUiEffect : UiEffect {
    /** Код сохранён — показать системный диалог Google BiometricPrompt. */
    data object OfferBiometric : PinSetupUiEffect

    /** Поток закончен (с биометрией или без) — закрыть экран. */
    data object Done : PinSetupUiEffect
}

/**
 * Создание кода: «Введите 4 цифры» → «Введите код ещё раз» → опционально отпечаток.
 * Кнопки «Далее» нет: четвёртая цифра сама переводит на следующий шаг.
 */
class PinSetupViewModel(
    private val enableAppLock: EnableAppLockUseCase,
    private val setBiometric: SetBiometricUseCase,
    private val checkBiometricAvailability: CheckBiometricAvailabilityUseCase,
) : ViewModel() {

    private var step = PinSetupStep.Create
    private var entered = ""
    private var pin = ""
    private var error: UiText? = null
    private var saving = false

    private val _uiState = MutableStateFlow(state())
    val uiState: StateFlow<PinSetupUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<PinSetupUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<PinSetupUiEffect> = _uiEffect.asSharedFlow()

    fun handleEvent(event: PinSetupUiEvent) {
        when (event) {
            is PinSetupUiEvent.Digit -> digit(event.value)
            PinSetupUiEvent.Backspace -> backspace()
            PinSetupUiEvent.EditCode -> editCode()
            PinSetupUiEvent.BiometricSucceeded -> finishWithBiometric(enabled = true)
            PinSetupUiEvent.BiometricSkipped -> finishWithBiometric(enabled = false)
        }
    }

    private fun digit(value: String) {
        if (saving) return
        if (entered.length >= PinCode.LENGTH) return
        val next = PinCode.sanitize(entered + value)
        if (next == entered) return
        entered = next
        error = null
        if (entered.length == PinCode.LENGTH) {
            if (step == PinSetupStep.Create) advance() else confirm()
        } else {
            publish()
        }
    }

    private fun backspace() {
        if (saving || entered.isEmpty()) return
        error = null
        entered = entered.dropLast(1)
        publish()
    }

    private fun advance() {
        pin = entered
        step = PinSetupStep.Confirm
        entered = ""
        error = null
        publish()
    }

    /**
     * Возврат на первый шаг очищает введённые цифры целиком: код набирается заново,
     * без подсказки из прежнего ввода.
     */
    private fun editCode() {
        if (saving) return
        step = PinSetupStep.Create
        entered = ""
        pin = ""
        error = null
        publish()
    }

    private fun confirm() {
        if (tryConfirm()) return
        entered = ""
        error = PinError.Mismatch.toUiText()
        publish()
    }

    /** Сравнение пары и запись кода: повтор не совпал — `false`. */
    private fun tryConfirm(): Boolean {
        if (PinCode.validate(pin, entered) != null) return false
        saving = true
        publish()
        viewModelScope.launch {
            val result = enableAppLock(pin, pin)
            saving = false
            when (result) {
                is AppLockResult.Ok -> {
                    entered = ""
                    error = null
                    publish()
                    _uiEffect.emit(
                        if (checkBiometricAvailability()) {
                            PinSetupUiEffect.OfferBiometric
                        } else {
                            PinSetupUiEffect.Done
                        }
                    )
                }

                is AppLockResult.Invalid -> {
                    error = result.reason.toUiText()
                    publish()
                }
            }
        }
        return true
    }

    private fun finishWithBiometric(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) setBiometric(true)
            _uiEffect.emit(PinSetupUiEffect.Done)
        }
    }

    private fun publish() {
        _uiState.value = state()
    }

    private fun state() = PinSetupUiState.Content(
        step = step,
        entered = entered,
        pinLength = PinCode.LENGTH,
        error = error,
        saving = saving,
    )

    private companion object {
        const val EFFECT_BUFFER = 1
    }
}
