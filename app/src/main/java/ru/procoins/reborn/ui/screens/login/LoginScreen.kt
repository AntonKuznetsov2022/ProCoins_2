package ru.procoins.reborn.ui.screens.login

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.appViewModelWithState
import ru.procoins.reborn.ui.components.AppButton
import ru.procoins.reborn.ui.components.AppDivider
import ru.procoins.reborn.ui.components.AppOutlinedButton
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.AppTextField
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.resolve
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme

@Composable
fun LoginScreen(
    onLoggedIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LoginViewModel = appViewModelWithState { container, savedState ->
        LoginViewModel(savedStateHandle = savedState, login = container.login)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val accountPicker = remember(context) { GoogleAccountPicker(context) }

    val accountPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val email = accountPicker.emailFrom(result.resultCode, result.data)
        if (email != null) {
            viewModel.handleEvent(LoginUiEvent.GoogleAccountPicked(email))
        } else {
            viewModel.handleEvent(LoginUiEvent.GoogleAccountPickCancelled)
        }
    }

    fun showVisibleAccounts() {
        // Play services недоступны — показываем список, который видит AccountManager.
        viewModel.handleEvent(LoginUiEvent.GoogleAccountsLoaded(accountPicker.visibleAccounts()))
    }

    fun pickGoogleAccount() {
        if (accountPicker.isAvailable()) {
            runCatching { accountPickerLauncher.launch(accountPicker.chooseAccountIntent()) }
                .onFailure { showVisibleAccounts() }
        } else {
            showVisibleAccounts()
        }
    }

    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        if (effect is LoginUiEffect.LoggedIn) onLoggedIn()
    }

    LoginContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onGoogleAccountsRequested = ::pickGoogleAccount,
        modifier = modifier,
    )
}

@Composable
fun LoginContent(
    state: LoginUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (LoginUiEvent) -> Unit,
    onGoogleAccountsRequested: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    AppScreenScaffold(
        title = stringResource(R.string.app_name),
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
            Text(
                text = stringResource(R.string.login_subtitle),
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            AppTextField(
                value = state.email,
                onValueChange = { onEvent(LoginUiEvent.EmailChanged(it)) },
                label = stringResource(R.string.email_label),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                // Адрес подставляется кнопкой аккаунта Google: каретка встаёт в конец адреса,
                // а не в начало пустого поля, каким оно было до подстановки.
                caretAtEnd = true,
                testTag = "field_email",
            )

            AppTextField(
                value = state.password,
                onValueChange = { onEvent(LoginUiEvent.PasswordChanged(it)) },
                label = stringResource(R.string.login_password),
                visualTransformation = if (state.passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    // Тач-цель 48 в ширину при иконке 20: поле остаётся 40 высотой, но палец
                    // попадает в действие без прицеливания — `IconButton` 48×48 сюда не влезает.
                    // Подпись действия — на самой кликабельной области: без неё кнопка была
                    // «немой» для экранного читателя (ATF: SpeakableTextPresentCheck).
                    val toggleLabel = stringResource(
                        if (state.passwordVisible) {
                            R.string.login_hide_password
                        } else {
                            R.string.login_show_password
                        }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(dimensionResource(R.dimen.touch_target))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = toggleLabel,
                                onClick = { onEvent(LoginUiEvent.PasswordVisibilityToggled) },
                            )
                            .semantics { contentDescription = toggleLabel }
                            .testTag("action_toggle_password"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (state.passwordVisible) {
                                Icons.Filled.VisibilityOff
                            } else {
                                Icons.Filled.Visibility
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                        )
                    }
                },
                testTag = "field_password",
            )

            state.error?.let { error ->
                Text(
                    text = error.resolve(context),
                    color = MaterialTheme.colorScheme.error,
                    style = AppType.supporting,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AppButton(
                text = stringResource(R.string.login_submit),
                onClick = { onEvent(LoginUiEvent.Submit) },
                enabled = state.canSubmit,
                loading = state.loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("action_login"),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AppDivider(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.login_or),
                    style = AppType.meta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.space_md)),
                )
                AppDivider(Modifier.weight(1f))
            }

            AppOutlinedButton(
                text = stringResource(R.string.login_google),
                onClick = onGoogleAccountsRequested,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("action_google_account"),
            )

            state.googleHint?.let { hint ->
                Text(
                    text = hint.resolve(context),
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))

            Text(
                text = stringResource(R.string.login_disclaimer),
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }

    state.googleAccounts?.let { accounts ->
        AlertDialog(
            onDismissRequest = { onEvent(LoginUiEvent.GoogleAccountsDialogDismissed) },
            title = { Text(stringResource(R.string.login_google_accounts), style = AppType.dialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs))) {
                    accounts.forEach { account ->
                        TextButton(
                            onClick = { onEvent(LoginUiEvent.GoogleAccountPicked(account)) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = account,
                                style = AppType.body,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Start,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onEvent(LoginUiEvent.GoogleAccountsDialogDismissed) }) {
                    Text(stringResource(R.string.action_cancel), style = AppType.dialogButton)
                }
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
                email = "demo@procoins.ru",
                password = "secret",
                error = UiText.Res(R.string.error_login),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
            onGoogleAccountsRequested = {},
        )
    }
}