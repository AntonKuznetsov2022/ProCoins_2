package ru.procoins.reborn.ui.screens.login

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
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.usecase.LoginUseCase
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

/**
 * Состояние формы входа. Исключение §4 `AGENTS.md`: загрузки экрана нет, поля, отправка и
 * ошибка формы живут в одном состоянии — отдельные Loading/Error форме входа не нужны.
 */
@Immutable
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val loading: Boolean = false,
    val error: UiText? = null,
    val googleAccounts: List<String>? = null,
    val googleHint: UiText? = null,
) {
    val canSubmit: Boolean get() = !loading
}

sealed interface LoginUiEvent {
    data class EmailChanged(val value: String) : LoginUiEvent
    data class PasswordChanged(val value: String) : LoginUiEvent
    data object PasswordVisibilityToggled : LoginUiEvent
    data object Submit : LoginUiEvent
    data class GoogleAccountsLoaded(val accounts: List<String>) : LoginUiEvent
    data object GoogleAccountPickCancelled : LoginUiEvent
    data class GoogleAccountPicked(val email: String) : LoginUiEvent
    data object GoogleAccountsDialogDismissed : LoginUiEvent
}

sealed interface LoginUiEffect : UiEffect {
    data object LoggedIn : LoginUiEffect
}

class LoginViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val login: LoginUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LoginUiState(email = savedStateHandle[KEY_EMAIL] ?: "")
    )
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<LoginUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<LoginUiEffect> = _uiEffect.asSharedFlow()

    fun handleEvent(event: LoginUiEvent) {
        when (event) {
            is LoginUiEvent.EmailChanged -> {
                savedStateHandle[KEY_EMAIL] = event.value
                _uiState.update { it.copy(email = event.value, error = null) }
            }
            is LoginUiEvent.PasswordChanged -> _uiState.update {
                it.copy(password = event.value, error = null)
            }
            LoginUiEvent.PasswordVisibilityToggled -> _uiState.update {
                it.copy(passwordVisible = !it.passwordVisible)
            }
            LoginUiEvent.Submit -> submit()
            is LoginUiEvent.GoogleAccountsLoaded -> _uiState.update {
                if (event.accounts.isEmpty()) {
                    it.copy(googleAccounts = null, googleHint = UiText.Res(R.string.login_no_accounts))
                } else {
                    it.copy(googleAccounts = event.accounts, googleHint = null)
                }
            }
            LoginUiEvent.GoogleAccountPickCancelled -> _uiState.update {
                it.copy(googleHint = null)
            }
            is LoginUiEvent.GoogleAccountPicked -> {
                savedStateHandle[KEY_EMAIL] = event.email
                _uiState.update {
                    it.copy(email = event.email, googleAccounts = null, error = null)
                }
            }
            LoginUiEvent.GoogleAccountsDialogDismissed -> _uiState.update {
                it.copy(googleAccounts = null)
            }
        }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.loading) return
        if (state.email.isBlank() || state.password.isBlank()) {
            _uiState.update { it.copy(error = UiText.Res(R.string.login_error_empty)) }
            return
        }
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            when (val result = login(state.email, state.password)) {
                is ApiResult.Ok -> {
                    _uiState.update { it.copy(loading = false, password = "") }
                    _uiEffect.emit(LoginUiEffect.LoggedIn)
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(loading = false, error = result.error.toUiText())
                }
            }
        }
    }

    private companion object {
        const val KEY_EMAIL = "login_email"
        const val EFFECT_BUFFER = 1
    }
}
