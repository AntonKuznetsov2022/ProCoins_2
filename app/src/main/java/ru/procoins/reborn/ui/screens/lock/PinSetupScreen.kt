package ru.procoins.reborn.ui.screens.lock

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.PinCode
import ru.procoins.reborn.domain.repository.BiometricAuthenticator
import ru.procoins.reborn.domain.repository.BiometricOutcome
import ru.procoins.reborn.domain.repository.BiometricRequest
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppTextButton
import ru.procoins.reborn.ui.components.PinScreenLayout
import ru.procoins.reborn.ui.components.rememberBiometricAuthenticator
import ru.procoins.reborn.ui.model.resolve
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme

/**
 * Создание кода: «Введите 4 цифры» → «Введите код ещё раз» (слайд) → системный диалог отпечатка.
 * Четыре цифры — автопереход, кнопки «Далее» нет.
 */
@Composable
fun PinSetupScreen(
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    onSkip: (() -> Unit)? = null,
) {
    val authenticator: BiometricAuthenticator? = rememberBiometricAuthenticator()

    val viewModel: PinSetupViewModel = appViewModel {
        PinSetupViewModel(
            enableAppLock = it.enableAppLock,
            setBiometric = it.setBiometric,
            checkBiometricAvailability = it.checkBiometricAvailability,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val biometricRequest = BiometricRequest(
        title = stringResource(R.string.pin_setup_biometric_title),
        subtitle = stringResource(R.string.pin_setup_biometric_subtitle),
        cancelLabel = stringResource(R.string.pin_setup_biometric_skip),
    )

    LaunchedEffect(viewModel) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                PinSetupUiEffect.OfferBiometric -> {
                    val outcome = if (authenticator == null) {
                        BiometricOutcome.Cancelled
                    } else {
                        authenticator.authenticate(biometricRequest)
                    }
                    viewModel.handleEvent(
                        when (outcome) {
                            BiometricOutcome.Success -> PinSetupUiEvent.BiometricSucceeded
                            BiometricOutcome.Failed,
                            BiometricOutcome.Cancelled,
                            -> PinSetupUiEvent.BiometricSkipped
                        }
                    )
                }

                PinSetupUiEffect.Done -> onSaved()
            }
        }
    }

    PinSetupContent(
        state = state,
        onEvent = viewModel::handleEvent,
        onCancel = onCancel,
        modifier = modifier,
        onSkip = onSkip,
    )
}

@Composable
fun PinSetupContent(
    state: PinSetupUiState,
    onEvent: (PinSetupUiEvent) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onSkip: (() -> Unit)? = null,
) {
    val content = state as? PinSetupUiState.Content ?: return
    val context = LocalContext.current

    // Системное «назад» на подтверждении ведёт себя как стрелка: возвращает к вводу
    // с одной сброшенной цифрой, а не закрывает настройку кода.
    BackHandler(enabled = content.step == PinSetupStep.Confirm && !content.saving) {
        onEvent(PinSetupUiEvent.EditCode)
    }
    // После входа стрелки «Назад» нет: отказ от настройки — это «Пропустить».
    BackHandler(enabled = content.step == PinSetupStep.Create && !content.saving && onSkip != null) {
        onSkip?.invoke()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (onSkip == null) {
                IconButton(
                    onClick = {
                        if (content.step == PinSetupStep.Confirm && !content.saving) {
                            onEvent(PinSetupUiEvent.EditCode)
                        } else {
                            onCancel()
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(dimensionResource(R.dimen.space_sm))
                        .testTag("pin_setup_action_back"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
            } else {
                AppTextButton(
                    text = stringResource(R.string.pin_setup_skip),
                    onClick = onSkip,
                    enabled = !content.saving,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(dimensionResource(R.dimen.space_sm))
                        .testTag("pin_setup_action_skip"),
                )
            }

            AnimatedContent(
                targetState = content.step,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val slide = tween<IntOffset>(STEP_SLIDE_MILLIS, easing = FastOutSlowInEasing)
                    if (targetState == PinSetupStep.Confirm) {
                        slideInHorizontally(slide) { it } togetherWith
                            slideOutHorizontally(slide) { -it }
                    } else {
                        slideInHorizontally(slide) { -it } togetherWith
                            slideOutHorizontally(slide) { it }
                    }
                },
                label = "pin_setup_step",
            ) { step ->
                val creating = step == PinSetupStep.Create
                PinScreenLayout(
                    title = stringResource(
                        if (creating) {
                            R.string.pin_setup_title_create
                        } else {
                            R.string.pin_setup_title_confirm
                        }
                    ),
                    entered = content.entered.length,
                    total = content.pinLength,
                    error = content.error?.resolve(context).orEmpty(),
                    onDigit = { onEvent(PinSetupUiEvent.Digit(it)) },
                    onBackspace = { onEvent(PinSetupUiEvent.Backspace) },
                    dotsTag = "pin_setup_dots",
                    errorTag = "pin_setup_error",
                    keypadPrefix = "pin_setup",
                    keypadEnabled = !content.saving,
                    titleTag = "pin_setup_title",
                    footer = {
                        if (content.saving) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(dimensionResource(R.dimen.progress_indicator_size)),
                                    strokeWidth = dimensionResource(R.dimen.progress_stroke_width),
                                )
                                Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                                Text(
                                    text = stringResource(R.string.pin_setup_saving),
                                    style = AppType.meta,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (!creating) {
                            AppTextButton(
                                text = stringResource(R.string.pin_setup_edit),
                                onClick = { onEvent(PinSetupUiEvent.EditCode) },
                                modifier = Modifier.testTag("pin_setup_action_edit"),
                            )
                        }
                    },
                )
            }
        }
    }
}

@Preview(
    name = "Pin setup · After login · Light",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "Pin setup · After login · Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PinSetupAfterLoginPreview() {
    ProCoinsTheme {
        PinSetupContent(
            state = PinSetupUiState.Content(
                step = PinSetupStep.Create,
                entered = "",
                pinLength = PinCode.LENGTH,
                error = null,
                saving = false,
            ),
            onEvent = {},
            onCancel = {},
            onSkip = {},
        )
    }
}

private const val STEP_SLIDE_MILLIS = 240

@Preview(name = "Pin setup · Create", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Pin setup · Confirm", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PinSetupContentPreview() {
    ProCoinsTheme {
        PinSetupContent(
            state = PinSetupUiState.Content(
                step = PinSetupStep.Create,
                entered = "12",
                pinLength = PinCode.LENGTH,
                error = null,
                saving = false,
            ),
            onEvent = {},
            onCancel = {},
        )
    }
}
