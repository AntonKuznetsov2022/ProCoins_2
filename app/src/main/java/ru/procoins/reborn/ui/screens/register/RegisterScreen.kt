package ru.procoins.reborn.ui.screens.register

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.appViewModelWithState
import ru.procoins.reborn.ui.components.AppButton
import ru.procoins.reborn.ui.components.AppPasswordField
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppTextField
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.resolve
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme

@Composable
fun RegisterScreen(
    onBack: () -> Unit,
    onRegistered: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: RegisterViewModel = appViewModelWithState { container, savedState ->
        RegisterViewModel(savedStateHandle = savedState, register = container.register)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is RegisterUiEffect.Registered) onRegistered()
    }

    RegisterContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun RegisterContent(
    state: RegisterUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (RegisterUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScreenScaffold(
        title = stringResource(R.string.register_title),
        onBack = onBack,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = dimensionResource(R.dimen.screen_padding_horizontal),
                    vertical = dimensionResource(R.dimen.space_lg),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
        ) {
            AppTextField(
                value = state.email,
                onValueChange = { onEvent(RegisterUiEvent.EmailChanged(it)) },
                label = stringResource(R.string.email_label),
                enabled = !state.loading,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                testTag = "field_register_email",
            )
            state.emailError?.let { FieldError(it, "register_error_email") }

            AppPasswordField(
                value = state.password,
                onValueChange = { onEvent(RegisterUiEvent.PasswordChanged(it)) },
                label = stringResource(R.string.login_password),
                visible = state.passwordVisible,
                onVisibilityToggle = { onEvent(RegisterUiEvent.PasswordVisibilityToggled) },
                enabled = !state.loading,
                testTag = "field_register_password",
                toggleTestTag = "action_toggle_register_password",
            )
            state.passwordError?.let { FieldError(it, "register_error_password") }

            AppPasswordField(
                value = state.passwordConfirm,
                onValueChange = { onEvent(RegisterUiEvent.PasswordConfirmChanged(it)) },
                label = stringResource(R.string.register_password_confirm),
                visible = state.passwordConfirmVisible,
                onVisibilityToggle = {
                    onEvent(RegisterUiEvent.PasswordConfirmVisibilityToggled)
                },
                enabled = !state.loading,
                testTag = "field_register_password_confirm",
                toggleTestTag = "action_toggle_register_password_confirm",
            )
            state.passwordConfirmError?.let {
                FieldError(it, "register_error_password_confirm")
            }

            AppTextField(
                value = state.name,
                onValueChange = { onEvent(RegisterUiEvent.NameChanged(it)) },
                label = stringResource(R.string.register_name),
                enabled = !state.loading,
                testTag = "field_register_name",
            )

            state.error?.let { FieldError(it, "register_error") }

            AppButton(
                text = stringResource(R.string.register_submit),
                onClick = { onEvent(RegisterUiEvent.Submit) },
                enabled = state.canSubmit,
                loading = state.loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("action_register_submit"),
            )
        }
    }
}

@Composable
private fun FieldError(text: UiText, testTag: String) {
    val context = LocalContext.current
    Text(
        text = text.resolve(context),
        color = MaterialTheme.colorScheme.error,
        style = AppType.supporting,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    )
}

@Preview(name = "Register · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Register · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RegisterContentPreview() {
    ProCoinsTheme {
        RegisterContent(
            state = RegisterUiState.Content(
                email = "new@gopinkmoney.ru",
                password = "secret12",
                passwordConfirm = "secret12",
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onBack = {},
        )
    }
}

@Preview(name = "Register · Errors", showBackground = true)
@Composable
private fun RegisterErrorPreview() {
    ProCoinsTheme {
        RegisterContent(
            state = RegisterUiState.Content(
                email = "new@gopinkmoney.ru",
                password = "secret1",
                passwordConfirm = "secret2",
                passwordError = UiText.Res(R.string.register_error_password_short),
                passwordConfirmError = UiText.Res(R.string.register_error_password_mismatch),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onBack = {},
        )
    }
}
