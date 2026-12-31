# ViewModel экрана

Скопируй в новый `XxxViewModel.kt` рядом с экраном и замени `Example*` на реальные типы. Это минимальный MVI-каркас; данные и операции — только существующие use cases. Живой образец полной формы — [SettingsViewModel.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/screens/settings/SettingsViewModel.kt), короткий пример без эффектов — [PlanningViewModel.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/screens/planning/PlanningViewModel.kt).

```kotlin
package ru.procoins.reborn.ui.screens.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

sealed interface ExampleUiState {
    data object Loading : ExampleUiState
    data class Content(val items: List<ExampleItemUi>) : ExampleUiState
    data class Error(val message: UiText) : ExampleUiState
}

sealed interface ExampleUiEvent {
    data object Retry : ExampleUiEvent
    data class ItemSelected(val id: String) : ExampleUiEvent
}

sealed interface ExampleUiEffect : UiEffect {
    data class ShowMessage(override val text: UiText) : ExampleUiEffect, MessageEffect
}

class ExampleViewModel(
    private val observeExample: ObserveExampleUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ExampleUiState>(ExampleUiState.Loading)
    val uiState: StateFlow<ExampleUiState> = _uiState.asStateFlow()

    // replay = 0: эффект не повторяется после поворота.
    // extraBufferCapacity = 1: emit не ждёт подписчика, как в SettingsViewModel.
    private val _uiEffect = MutableSharedFlow<ExampleUiEffect>(
        replay = 0,
        extraBufferCapacity = 1,
    )
    val uiEffect: SharedFlow<ExampleUiEffect> = _uiEffect.asSharedFlow()

    init {
        viewModelScope.launch { load() }
    }

    fun handleEvent(event: ExampleUiEvent) {
        when (event) {
            ExampleUiEvent.Retry -> viewModelScope.launch { load() }
            is ExampleUiEvent.ItemSelected -> select(event.id)
        }
    }

    private fun select(id: String) {
        viewModelScope.launch {
            _uiEffect.emit(
                ExampleUiEffect.ShowMessage(UiText.Res(R.string.example_item_selected, id))
            )
        }
    }

    private suspend fun load() {
        if (_uiState.value !is ExampleUiState.Content) {
            _uiState.value = ExampleUiState.Loading
        }
        try {
            // ObserveExampleUseCase — существующий use case из domain/usecase.
            _uiState.value = ExampleUiState.Content(observeExample())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.value = ExampleUiState.Error(AppError.Unexpected(e.message).toUiText())
        }
    }
}
```

## Правила

- Состояние экрана собирается в `init` (или в действии `handleEvent`) в `viewModelScope`; наружу отдаётся только `StateFlow` через `asStateFlow()`. `stateIn` для экранного MVI-состояния не используется; `SharingStarted.WhileSubscribed(5_000)` — только для простого derived-потока, если он появится.
- `MutableStateFlow` и `MutableSharedFlow` остаются приватными. Эффект не дублируется в состоянии: одноразовое событие — только эффект.
- `handleEvent` — единственная точка входа пользовательских действий. Действие запускает корутину в `viewModelScope`; не отдавай из ViewModel `suspend`-функции для UI.
- `UiEffect` объявляется как `sealed interface XxxUiEffect : UiEffect`; `MessageEffect` показывает snackbar через `CollectUiEffects`, остальные эффекты обрабатывает экран.
- Отмена пробрасывается: `catch (e: CancellationException) { throw e }` стоит непосредственно перед широким `catch (e: Exception)`. Широкий `catch` без этой пары запрещён `checkRules`.
- Пользовательский текст — `UiText` (`Res`), ошибки — через `AppError` и `toUiText()`; тексты сервера не показываются.
- Расчёты — в use case'ах `domain/usecase`; экран получает готовую read-модель. Второй экран зовёт существующий use case, а не копирует формулу. Зависимости добавляются в [AppContainer.kt](../../../../app/src/main/java/ru/procoins/reborn/di/AppContainer.kt), не в Hilt.
- Аргументы, которые должны пережить смерть процесса, — через `SavedStateHandle` и `appViewModelWithState { }`; `Context` в ViewModel не передаётся.
- Если данные приходят потоком, собирай его в `init` в `viewModelScope`; при обновлении не гаси готовый `Content` спиннером (см. Planning/Budget).
