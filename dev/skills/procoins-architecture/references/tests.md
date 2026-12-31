# Скелеты тестов

Тесты — только JVM в `app/src/test`; `androidTest` не заводится. Обвязка — [ComposeTestSupport.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/ComposeTestSupport.kt), [UiTestFixtures.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/UiTestFixtures.kt), [ViewModelTestSupport.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/ViewModelTestSupport.kt), данные — [Fixtures.kt](../../../../app/src/test/java/ru/procoins/reborn/domain/Fixtures.kt). Подробности стенда — [testing.md](../../../docs/testing.md). Живые образцы: [SettingsViewModelTest.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/screens/settings/SettingsViewModelTest.kt), [SettingsScreenTest.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/screens/settings/SettingsScreenTest.kt), [PlanningViewModelTest.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/screens/planning/PlanningViewModelTest.kt), [PlanningScreenTest.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/screens/planning/PlanningScreenTest.kt).

## JVM: ViewModel

Скопируй в `ExampleViewModelTest.kt` рядом с ViewModel. `FakeExampleSource` и `ObserveExampleUseCase` — замени на существующий use case и фейк из `Fixtures.kt`; не заводи новый тестовый фреймворк и Turbine (их нет в зависимостях).

```kotlin
package ru.procoins.reborn.ui.screens.example

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.keepCollected
import ru.procoins.reborn.ui.model.UiText

@OptIn(ExperimentalCoroutinesApi::class)
class ExampleViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `загружает Content и обрабатывает Retry`() = runTest(dispatcher) {
        val source = FakeExampleSource(items = listOf(ExampleItemUi("1", "Продукты")))
        val viewModel = ExampleViewModel(ObserveExampleUseCase(source))
        keepCollected(viewModel.uiState)

        val content = awaitState(viewModel.uiState) { it is ExampleUiState.Content } as ExampleUiState.Content
        assertEquals(listOf("1"), content.items.map { it.id })

        viewModel.handleEvent(ExampleUiEvent.Retry)
        advanceUntilIdle()
        assertEquals(2, source.calls)
    }

    @Test
    fun `ошибка загрузки показывает Error и Retry повторяет чтение`() = runTest(dispatcher) {
        val source = FakeExampleSource(fail = true)
        val viewModel = ExampleViewModel(ObserveExampleUseCase(source))
        keepCollected(viewModel.uiState)

        val error = awaitState(viewModel.uiState) { it is ExampleUiState.Error } as ExampleUiState.Error
        assertEquals(UiText.Res(R.string.error_unexpected), error.message)

        source.fail = false
        viewModel.handleEvent(ExampleUiEvent.Retry)
        awaitState(viewModel.uiState) { it is ExampleUiState.Content }
        assertEquals(2, source.calls)
    }

    @Test
    fun `событие отдаёт UiEffect`() = runTest(dispatcher) {
        val viewModel = ExampleViewModel(ObserveExampleUseCase(FakeExampleSource()))
        val effect = backgroundScope.async { viewModel.uiEffect.first() }

        viewModel.handleEvent(ExampleUiEvent.ItemSelected("1"))
        advanceUntilIdle()

        assertEquals(
            ExampleUiEffect.ShowMessage(UiText.Res(R.string.example_item_selected, "1")),
            effect.await(),
        )
    }
}
```

Правила:

- `Dispatchers.setMain(StandardTestDispatcher())` в `@Before`, `resetMain()` в `@After`; тест — `runTest(dispatcher)`.
- `StateFlow` ждём через `awaitState { ... }`; если ViewModel считает экран видимым только при подписчике (Planning, Analytics, Budget), держи подписку через `keepCollected(viewModel.uiState)`, иначе состояние не загрузится.
- Эффект проверяем один раз: `backgroundScope.async { viewModel.uiEffect.first() }` до действия, затем `advanceUntilIdle()` и `await()`. Для серии — `take(n).toList()`.
- `FakeExampleSource` с `calls`/переключением ошибки показывает, что Retry реально повторил чтение. Счастливый путь, ошибка, пустое состояние и `handleEvent` — обязательные сценарии.

## Compose: экран

Скопируй в `ExampleScreenTest.kt`. Тест проверяет ветви `UiState`, действия и тексты, а не пиксели.

```kotlin
package ru.procoins.reborn.ui.screens.example

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.ComposeTestBase
import ru.procoins.reborn.ui.model.UiText

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class ExampleScreenTest : ComposeTestBase() {

    private fun content(
        state: ExampleUiState,
        onEvent: (ExampleUiEvent) -> Unit = {},
    ) {
        setContent {
            ExampleContent(
                state = state,
                snackbarHostState = SnackbarHostState(),
                onEvent = onEvent,
                onBack = {},
            )
        }
    }

    @Test
    fun loadingShowsIndicator() {
        content(ExampleUiState.Loading)
        compose.onNodeWithTag("loading_indicator").assertIsDisplayed()
    }

    @Test
    fun errorShowsMessageAndRetryEmitsEvent() {
        val events = mutableListOf<ExampleUiEvent>()
        content(
            state = ExampleUiState.Error(UiText.Res(R.string.error_network)),
            onEvent = { events += it },
        )
        compose.onNodeWithText(text(R.string.error_network)).assertIsDisplayed()
        compose.onNodeWithTag("action_retry").performClick()
        assertEquals(listOf<ExampleUiEvent>(ExampleUiEvent.Retry), events)
    }
}
```

Правила:

- `ComposeTestBase` уже содержит `@get:Rule` с v2 `createComposeRule()` (`androidx.compose.ui.test.junit4.v2.createComposeRule`). Наследуйся от него. **Не импортируй** `junit4.createComposeRule` из v1: он deprecated, а `allWarningsAsErrors` роняет компиляцию тестов (ловушка 15 §11). Если правило нужно вне базы — импорт только из `...junit4.v2`.
- Robolectric по умолчанию в LEGACY-режиме рисует заглушки Bitmap. Тестам, где есть `procoins_icons.webp` (например, шторка счёта), нужен `@GraphicsMode(GraphicsMode.Mode.NATIVE)` над классом (ловушка 16 §11).
- `setContent` из базы даёт тему и экран телефона; для `*Screen` с контейнером переопределяй `LocalContainer` (см. `AppRootTest`), для `*Content` — прямой state + лямбды.
- Строки сверяй через `text(R.string.…)`, а не хардкодом; проверяй `contentDescription` у иконочных кнопок. Покрывай `Loading`, `Error` с Retry, `Content`, пустое состояние и основные действия.
- Insets, системные бары, шрифты, реальные анимации, камера/QR и биометрия — ручной прогон на устройстве (`dev/DEVICE.md`), не Compose-тест.
