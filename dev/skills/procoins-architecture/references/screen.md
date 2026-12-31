# Экран и Content

Скопируй в `XxxScreen.kt` и замени `Example*` на реальные типы. Каркас только склеивает готовые блоки: `AppScreenScaffold`, `LoadingState`, `ErrorState`, `EmptyState`, `AppCard`, `AppType`, `dimens.xml`, `strings.xml`. Живой образец — [SettingsScreen.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/screens/settings/SettingsScreen.kt) и [PlanningScreen.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/screens/planning/PlanningScreen.kt).

```kotlin
package ru.procoins.reborn.ui.screens.example

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.appViewModel
import ru.procoins.reborn.ui.components.AppCard
import ru.procoins.reborn.ui.components.AppScreenScaffold
import ru.procoins.reborn.ui.components.CollectUiEffects
import ru.procoins.reborn.ui.components.EmptyState
import ru.procoins.reborn.ui.components.ErrorState
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.theme.AppType

@Composable
fun ExampleScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: ExampleViewModel = appViewModel { container ->
        ExampleViewModel(container.observeExample)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectUiEffects(viewModel.uiEffect, snackbarHostState) { effect ->
        when (effect) {
            // ShowMessage показывает CollectUiEffects сам; навигацию и шаринг —
            // в ветках других эффектов через параметр onEffect.
            is ExampleUiEffect.ShowMessage -> Unit
        }
    }

    ExampleContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEvent = viewModel::handleEvent,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun ExampleContent(
    state: ExampleUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (ExampleUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScreenScaffold(
        title = stringResource(R.string.example_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { inner ->
        when (state) {
            ExampleUiState.Loading -> LoadingState(Modifier.padding(inner))
            is ExampleUiState.Error -> ErrorState(
                text = state.message,
                onRetry = { onEvent(ExampleUiEvent.Retry) },
                modifier = Modifier.padding(inner),
            )
            is ExampleUiState.Content -> if (state.items.isEmpty()) {
                EmptyState(
                    text = stringResource(R.string.example_empty),
                    hint = stringResource(R.string.example_empty_hint),
                    modifier = Modifier.padding(inner),
                )
            } else {
                ExampleList(state, inner, onEvent)
            }
        }
    }
}

@Composable
private fun ExampleList(
    state: ExampleUiState.Content,
    inner: PaddingValues,
    onEvent: (ExampleUiEvent) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(inner),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.section_gap)),
    ) {
        items(state.items, key = { it.id }) { item ->
            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEvent(ExampleUiEvent.ItemSelected(item.id)) },
            ) {
                Text(
                    text = item.title,
                    style = AppType.body,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
```

## Правила

- `*Content` получает состояние и лямбды, не создаёт ViewModel и не знает про `LocalContainer`. `modifier: Modifier = Modifier` — первый необязательный параметр.
- Состояние читается только `collectAsStateWithLifecycle()`, не `collectAsState()`. Эффекты собираются один раз через `CollectUiEffects`; второй `collect` на тот же поток не заводится.
- Каркас — только `AppScreenScaffold`. Свой `Scaffold` не собирай. Для вкладки — `tabTopBar = true` без `onBack`; для detail-экрана — `onBack` и маршрут в `DETAIL_ROUTES` (см. [navigation.md](navigation.md)).
- Состояния `Loading`, `Error`, `Content` и пустое состояние показывают готовые `LoadingState`, `ErrorState`, `EmptyState`; не рисуй вместо них свои `Column`/индикаторы. Ошибка показывается текстом, прогресс дублируется подписью.
- Строки — `stringResource` / `strings.xml`, размеры — `dimensionResource` / `dimens.xml`, кегль — `AppType`, цвета — роли `MaterialTheme.colorScheme`. Инлайновые `.dp`, `Color(0x…)`, `fontSize` и `MaterialTheme.typography` в экране запрещены.
- Списки — `LazyColumn` с устойчивым `key`; у каждого `LaunchedEffect` осмысленный ключ. Никаких расчётов и IO в композаблах.
- Переиспользуй существующие блоки из `ui/components`: кнопки, поля, чипы, карточки, шторки. Новый компонент — только если аналога нет, и он добавляется в `ui/components` и дизайн-систему.
- Для таба используй `tabContentPadding(inner)` как в Planning/Settings; тема и состояния — `@Preview` Light/Dark по образцу существующих экранов.
- Если UI меняется, тот же экран/состояние правятся в [прототипе](../../procoins-html-mockup/prototype/index.html), а на Testing Compose сверяется с ним в обеих темах.
