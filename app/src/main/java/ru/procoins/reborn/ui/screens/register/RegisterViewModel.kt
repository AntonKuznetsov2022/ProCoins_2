package ru.procoins.reborn.ui.screens.register

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.RegistrationRules
import ru.procoins.reborn.domain.usecase.RegisterUseCase
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

sealed interface RegisterUiState {
    val email: String
    val password: String
    val passwordConfirm: String
    val name: String
    val passwordVisible: Boolean
    val passwordConfirmVisible: Boolean
    val loading: Boolean
    val emailError: UiText?
    val passwordError: UiText?
    val passwordConfirmError: UiText?
    val error: UiText?
    val canSubmit: Boolean get() = !loading

    @Immutable
    data class Content(
        override val email: String = "",
        override val password: String = "",
        override val passwordConfirm: String = "",
        override val name: String = "",
        override val passwordVisible: Boolean = false,
        override val passwordConfirmVisible: Boolean = false,
        override val loading: Boolean = false,
        override val emailError: UiText? = null,
        override val passwordError: UiText? = null,
        override val passwordConfirmError: UiText? = null,
        override val error: UiText? = null,
    ) : RegisterUiState
}

sealed interface RegisterUiEvent {
    data class EmailChanged(val value: String) : RegisterUiEvent
    data class PasswordChanged(val value: String) : RegisterUiEvent
    data class PasswordConfirmChanged(val value: String) : RegisterUiEvent
    data class NameChanged(val value: String) : RegisterUiEvent
    data object PasswordVisibilityToggled : RegisterUiEvent
    data object PasswordConfirmVisibilityToggled : RegisterUiEvent
    data object Submit : RegisterUiEvent
}

sealed interface RegisterUiEffect : UiEffect {
    data object Registered : RegisterUiEffect
}

/** Форма регистрации: ошибка показывается под своим полем во время ввода. */
class RegisterViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val register: RegisterUseCase,
) : ViewModel() {

    private var emailTouched = false
    private var passwordTouched = false
    private var confirmTouched = false
    private var submitted = false

    private val _uiState = MutableStateFlow(
        RegisterUiState.Content(
            email = savedStateHandle[KEY_EMAIL] ?: "",
            name = savedStateHandle[KEY_NAME] ?: "",
        )
    )
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<RegisterUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<RegisterUiEffect> = _uiEffect.asSharedFlow()

    fun handleEvent(event: RegisterUiEvent) {
        when (event) {
            is RegisterUiEvent.EmailChanged -> {
                emailTouched = true
                savedStateHandle[KEY_EMAIL] = event.value
                _uiState.update { current ->
                    val next = current.copy(email = event.value, error = null)
                    next.copy(emailError = liveEmailError(next)?.toUiText())
                }
            }
            is RegisterUiEvent.PasswordChanged -> {
                passwordTouched = true
                _uiState.update { current ->
                    val next = current.copy(password = event.value, error = null)
                    next.copy(
                        passwordError = livePasswordError(next)?.toUiText(),
                        passwordConfirmError = liveConfirmError(next)?.toUiText(),
                    )
                }
            }
            is RegisterUiEvent.PasswordConfirmChanged -> {
                confirmTouched = true
                _uiState.update { current ->
                    val next = current.copy(passwordConfirm = event.value, error = null)
                    next.copy(passwordConfirmError = liveConfirmError(next)?.toUiText())
                }
            }
            is RegisterUiEvent.NameChanged -> {
                savedStateHandle[KEY_NAME] = event.value
                _uiState.update { it.copy(name = event.value) }
            }
            RegisterUiEvent.PasswordVisibilityToggled -> _uiState.update {
                it.copy(passwordVisible = !it.passwordVisible)
            }
            RegisterUiEvent.PasswordConfirmVisibilityToggled -> _uiState.update {
                it.copy(passwordConfirmVisible = !it.passwordConfirmVisible)
            }
            RegisterUiEvent.Submit -> submit()
        }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.loading) return
        submitted = true
        val emailError = liveEmailError(state)
        val passwordError = livePasswordError(state)
        val confirmError = liveConfirmError(state)
        if (emailError != null || passwordError != null || confirmError != null) {
            _uiState.update {
                it.copy(
                    emailError = emailError?.toUiText(),
                    passwordError = passwordError?.toUiText(),
                    passwordConfirmError = confirmError?.toUiText(),
                    error = null,
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                loading = true,
                emailError = null,
                passwordError = null,
                passwordConfirmError = null,
                error = null,
            )
        }
        viewModelScope.launch {
            when (val result = register(state.email, state.password, state.passwordConfirm, state.name)) {
                is ApiResult.Ok -> {
                    _uiState.update { it.copy(loading = false, password = "", passwordConfirm = "") }
                    _uiEffect.emit(RegisterUiEffect.Registered)
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(loading = false).withFailure(result.error)
                }
            }
        }
    }

    private fun RegisterUiState.Content.withFailure(error: AppError): RegisterUiState.Content =
        when (error) {
            AppError.EmailRequired, AppError.InvalidEmail, AppError.EmailTaken ->
                copy(emailError = error.toUiText(), error = null)
            AppError.PasswordTooShort ->
                copy(passwordError = error.toUiText(), error = null)
            AppError.PasswordsMismatch ->
                copy(passwordConfirmError = error.toUiText(), error = null)
            else -> copy(error = error.toUiText())
        }

    private fun liveEmailError(state: RegisterUiState): AppError? =
        if (emailTouched || submitted) RegistrationRules.emailError(state.email) else null

    private fun livePasswordError(state: RegisterUiState): AppError? =
        if (passwordTouched || submitted) RegistrationRules.passwordError(state.password) else null

    private fun liveConfirmError(state: RegisterUiState): AppError? =
        if (confirmTouched || submitted) {
            RegistrationRules.confirmationError(state.password, state.passwordConfirm)
        } else {
            null
        }

    private companion object {
        const val KEY_EMAIL = "register_email"
        const val KEY_NAME = "register_name"
        const val EFFECT_BUFFER = 1
    }
}
