# Маршрут detail-экрана

Файл — [AppNav.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/navigation/AppNav.kt). Маршрут — только константа из `AppRoutes`; строковых литералов в `navigate(...)` нет.

1. Добавь константу в `AppRoutes`:

```kotlin
const val EXAMPLE = "example"
```

2. Добавь `composable` в `NavHost` и передай колбэк закрытия:

```kotlin
composable(AppRoutes.EXAMPLE) {
    ExampleScreen(onBack = { navController.popBackStack() })
}
```

3. Внеси detail-маршрут в `DETAIL_ROUTES` — он уже `private` в том же файле:

```kotlin
private val DETAIL_ROUTES = setOf(
    AppRoutes.FORM_PATTERN,
    AppRoutes.PIN_SETUP,
    AppRoutes.SETTINGS,
    AppRoutes.NOTIFICATIONS,
    AppRoutes.EXAMPLE,
)
```

Detail-экран открывается поверх вкладки слайдом и закрывается назад. Если функционал — новая вкладка, маршрут добавляется в `TABS`, экран рисует `tabTopBar = true`, а в `DETAIL_ROUTES` не вносится.

## Аргументы

- Экран не парсит строку маршрута. Если нужны аргументы, добавь фабрику в `AppRoutes` (по образцу `form(...)`) и хелпер разбора (по образцу `transactionIdOf`, `kindOf`); `composable` принимает аргументы и передаёт их в экран.
- Для состояния, которое должно пережить смерть процесса, используй `SavedStateHandle` и `appViewModelWithState { }`, а не аргументы строкой.

Переноси маршрут по [checklist.md](checklist.md) и проверяй существующие навигационные тесты (`AppRoutesTest`, `AppRootTest`).
