package ru.procoins.reborn.ui.screens.lock

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.repository.BiometricAuthenticator
import ru.procoins.reborn.domain.repository.BiometricOutcome
import ru.procoins.reborn.domain.repository.BiometricRequest
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppConfirmDialog
import ru.procoins.reborn.ui.components.AppTextButton
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.PinScreenLayout
import ru.procoins.reborn.ui.components.rememberBiometricAuthenticator
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.resolve
import ru.procoins.reborn.ui.theme.ProCoinsTheme

@Composable
fun AppLockScreen(modifier: Modifier = Modifier) {
    val authenticator: BiometricAuthenticator? = rememberBiometricAuthenticator()

    val viewModel: AppLockViewModel = appViewModel {
        AppLockViewModel(
            observeAppLock = it.observeAppLock,
            verifyPin = it.verifyPin,
            prepareAfterUnlock = it.prepareAfterUnlock,
            unlockSession = it.unlockSession,
            logout = it.logout,
            checkBiometricAvailability = it.checkBiometricAvailability,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val request = BiometricRequest(
        title = stringResource(R.string.lock_biometric_title),
        subtitle = stringResource(R.string.lock_biometric_subtitle),
        cancelLabel = stringResource(R.string.lock_enter_pin),
    )
    val scope = rememberCoroutineScope()

    // Отпечаток спрашиваем сразу при показе экрана — это и есть «вход по отпечатку».
    var biometricPrompted by rememberSaveable { mutableStateOf(false) }
    val content = state as? AppLockUiState.Content
    val runBiometric: () -> Unit = {
        if (authenticator == null) {
            viewModel.handleEvent(AppLockUiEvent.BiometricFailed)
        } else {
            scope.launch {
                val outcome = authenticator.authenticate(request)
                viewModel.handleEvent(
                    when (outcome) {
                        BiometricOutcome.Success -> AppLockUiEvent.BiometricSucceeded
                        BiometricOutcome.Failed -> AppLockUiEvent.BiometricFailed
                        BiometricOutcome.Cancelled -> AppLockUiEvent.BiometricCancelled
                    }
                )
            }
        }
    }

    LaunchedEffect(content?.biometricEnabled, content?.biometricAvailable) {
        if (!biometricPrompted && content?.biometricEnabled == true && content.biometricAvailable) {
            biometricPrompted = true
            runBiometric()
        }
    }

    var confirmForgot by rememberSaveable { mutableStateOf(false) }

    if (state is AppLockUiState.Loading) {
        LoadingState(modifier)
        return
    }

    AppLockContent(
        state = state,
        onEvent = viewModel::handleEvent,
        onBiometric = runBiometric,
        onForgotPin = { confirmForgot = true },
        modifier = modifier,
    )

    if (confirmForgot) {
        AppConfirmDialog(
            title = stringResource(R.string.lock_forgot_title),
            message = stringResource(R.string.lock_forgot_message),
            confirmLabel = stringResource(R.string.lock_forgot_confirm),
            destructive = true,
            onConfirm = {
                confirmForgot = false
                viewModel.handleEvent(AppLockUiEvent.ForgotPin)
            },
            onDismiss = { confirmForgot = false },
        )
    }
}

@Composable
fun AppLockContent(
    state: AppLockUiState,
    onEvent: (AppLockUiEvent) -> Unit,
    onBiometric: () -> Unit,
    onForgotPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = state as? AppLockUiState.Content ?: return
    val context = LocalContext.current
    val unlocking = content.unlocking

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        PinScreenLayout(
            modifier = Modifier.safeDrawingPadding(),
            title = stringResource(R.string.lock_title),
            subtitle = stringResource(R.string.lock_subtitle),
            entered = content.entered.length,
            total = content.pinLength,
            error = content.error?.resolve(context).orEmpty(),
            onDigit = { onEvent(AppLockUiEvent.Digit(it)) },
            onBackspace = { onEvent(AppLockUiEvent.Backspace) },
            keypadEnabled = content.cooldownSeconds == 0 && !unlocking,
            unlocking = unlocking,
            leftSlot = if (content.biometricEnabled && content.biometricAvailable && !unlocking) {
                {
                    IconButton(
                        onClick = onBiometric,
                        modifier = Modifier.testTag("lock_action_biometric"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = stringResource(R.string.lock_biometric),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else {
                null
            },
            footer = {
                if (!unlocking) {
                    AppTextButton(
                        text = stringResource(R.string.lock_forgot),
                        onClick = onForgotPin,
                        modifier = Modifier.testTag("lock_action_forgot"),
                    )
                }
            },
        )
    }
}

@Preview(name = "Lock · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Lock · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppLockContentPreview() {
    ProCoinsTheme {
        AppLockContent(
            state = AppLockUiState.Content(
                pinLength = 4,
                entered = "12",
                error = UiText.Res(R.string.lock_error_wrong, listOf(2)),
                attemptsLeft = 2,
                cooldownSeconds = 0,
                biometricEnabled = true,
                biometricAvailable = true,
                unlocking = false,
            ),
            onEvent = {},
            onBiometric = {},
            onForgotPin = {},
        )
    }
}

@Preview(name = "Lock · Unlocking", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun AppLockContentUnlockingPreview() {
    ProCoinsTheme {
        AppLockContent(
            state = AppLockUiState.Content(
                pinLength = 4,
                entered = "",
                error = null,
                attemptsLeft = 5,
                cooldownSeconds = 0,
                biometricEnabled = true,
                biometricAvailable = true,
                unlocking = true,
            ),
            onEvent = {},
            onBiometric = {},
            onForgotPin = {},
        )
    }
}
