package ru.procoins.reborn.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.resolve

/** Маркер one-shot эффекта экрана. */
interface UiEffect

/** Эффект, который показывается snackbar'ом; остальные обрабатывает экран. */
interface MessageEffect : UiEffect {
    val text: UiText
}

/**
 * Единая точка сбора `uiEffect`: snackbar + делегирование навигации/шаринга экрану.
 * Новое сообщение сразу сменяет предыдущее: старый snackbar закрывается, сбор эффектов
 * не ждёт, пока он сам доиграет.
 */
@Composable
fun <E : UiEffect> CollectUiEffects(
    effects: SharedFlow<E>,
    snackbarHostState: SnackbarHostState,
    onEffect: (E) -> Unit = {},
) {
    val context = LocalContext.current
    val currentOnEffect by rememberUpdatedState(onEffect)

    LaunchedEffect(effects, snackbarHostState) {
        effects.collectLatest { effect ->
            if (effect is MessageEffect) {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(effect.text.resolve(context))
            } else {
                currentOnEffect(effect)
            }
        }
    }
}
