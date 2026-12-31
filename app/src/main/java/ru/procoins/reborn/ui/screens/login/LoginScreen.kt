package ru.procoins.reborn.ui.screens.login

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.appViewModelWithState
import ru.procoins.reborn.ui.components.AppLoginForm
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppTextButton
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.theme.ProCoinsTheme

@Composable
fun LoginScreen(
    onLoggedIn: () -> Unit,
    onRegister: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LoginViewModel = appViewModelWithState { container, savedState ->
        LoginViewModel(savedStateHandle = savedState, login = container.login)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is LoginUiEffect.LoggedIn) onLoggedIn()
    }

    LoginContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onRegister = onRegister,
        modifier = modifier,
    )
}

@Composable
fun LoginContent(
    state: LoginUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (LoginUiEvent) -> Unit,
    onRegister: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScreenScaffold(
        title = stringResource(R.string.app_name),
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    ) { inner ->
        AppLoginForm(
            email = state.email,
            password = state.password,
            passwordVisible = state.passwordVisible,
            loading = state.loading,
            error = state.error,
            submitEnabled = state.canSubmit,
            emailLabel = stringResource(R.string.email_label),
            onEmailChange = { onEvent(LoginUiEvent.EmailChanged(it)) },
            onPasswordChange = { onEvent(LoginUiEvent.PasswordChanged(it)) },
            onPasswordVisibilityToggle = { onEvent(LoginUiEvent.PasswordVisibilityToggled) },
            onSubmit = { onEvent(LoginUiEvent.Submit) },
            inner = inner,
            emailTestTag = "field_email",
            passwordTestTag = "field_password",
            passwordToggleTestTag = "action_toggle_password",
            submitTestTag = "action_login",
            errorTestTag = "login_error",
            footer = {
                AppTextButton(
                    text = stringResource(R.string.login_register),
                    onClick = onRegister,
                    enabled = !state.loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("action_register"),
                )
            },
        )
    }
}

@Preview(name = "Login · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Login · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LoginContentPreview() {
    ProCoinsTheme {
        LoginContent(
            state = LoginUiState(
                email = "demo@gopinkmoney.ru",
                password = "secret",
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onRegister = {},
        )
    }
}
