package ru.procoins.reborn.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ru.procoins.reborn.di.AppContainer

/**
 * Единая точка создания ViewModel вручную (Hilt в проекте нет — см. `AGENTS.md` §3).
 * Убирает повтор `viewModelFactory { initializer { … } }` из каждого экрана.
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalContainer.current
    return viewModel(
        key = key,
        factory = viewModelFactory { initializer { create(container) } },
    )
}

/** То же, но с [SavedStateHandle] — для состояния, которое должно пережить смерть процесса. */
@Composable
inline fun <reified VM : ViewModel> appViewModelWithState(
    key: String? = null,
    crossinline create: (AppContainer, SavedStateHandle) -> VM,
): VM {
    val container = LocalContainer.current
    return viewModel(
        key = key,
        factory = viewModelFactory {
            initializer {
                create(container, createSavedStateHandle())
            }
        },
    )
}
