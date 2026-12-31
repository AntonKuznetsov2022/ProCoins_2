---
name: procoins-architecture
description: "Архитектура нового функционала GoPinkMoney: сначала переиспользовать готовые блоки (ui/components, use cases, AppScreenScaffold, UiText, AppType, dimens/strings, AppRoutes, тестовая обвязка), потом собрать экран по каноническому MVI-шаблону и скелетам JVM/Compose-тестов. Использовать перед созданием или расширением экрана или блока, чтобы не заводить новое вместо существующего и не тащить Hilt, stateIn и запрещённый стек."
---

# Архитектура нового функционала GoPinkMoney

Сначала отвечаем на вопрос «что уже есть в приложении и из чего это собрать», и только потом пишем недостающее. Шаблон экрана — последний шаг, а не первый. Правила — [AGENTS.md](../../AGENTS.md) §3–§5; дизайн и токены — [procoins-design-system](../procoins-design-system/SKILL.md); макет — [procoins-html-mockup](../procoins-html-mockup/SKILL.md).

## Когда использовать

- Новый функционал: экран, вкладка, секция, блок или действие в существующем экране.
- Нужно добавить ViewModel / экран / маршрут / тесты в `app/` — и нужно понять, что взять готовым.
- Ревью правки: не изобретает ли она то, что уже есть.

Не использовать для дизайна (это `m3-mobile-design` и `procoins-design-system`) и для сверки готового экрана с макетом.

## Сначала переиспользование, потом код

1. **Проверь, куда это кладётся.** Если функционал помещается в существующий экран или блок — расширяй его (новое событие, состояние, секцию или строку), новый экран не заводи. Новый экран — только если нужны отдельный маршрут и своя загрузка/ошибка.
2. **Найди готовое** по [references/reuse-map.md](references/reuse-map.md): `ui/components`, готовые экраны, use cases, `UiText`, `AppType`, `dimens.xml`, `strings.xml`, `AppRoutes`, тестовая обвязка.
3. **Выбери действие:** есть аналог — бери его; близкий — расширь параметром; нужен в двух местах — вынеси в общий блок; новый компонент — только если аналога нет. Перед новым компонентом — поиск по `ui/components`, [procoins-design-system](../procoins-design-system/SKILL.md) и прототипу.
4. **Данные и расчёты — существующими use case'ами** из `domain/usecase` и `AppContainer`; экран получает готовую read-модель. Второй экран не копирует формулу, а зовёт тот же use case.
5. **Собери склейку по шаблону** из references и замени `Example*` на реальные типы. Шаблон не вводит новых зависимостей, Hilt, `stateIn`, `collectAsState()` и свои каркасы.
6. **Пройди гейты** по [references/checklist.md](references/checklist.md): `checkRules` → `quick-check --tests` → сверка с прототипом.

## Канонический экран

Обязательный минимум нового экрана:

- `sealed interface XxxUiState` (`Loading` / `Content` / `Error`), один `sealed interface XxxUiEvent`, один `sealed interface XxxUiEffect : UiEffect`;
- ViewModel: состояние собирается в `init` в `viewModelScope` и пишется в приватный `MutableStateFlow`; эффекты — `MutableSharedFlow(replay = 0)`; наружу — `asStateFlow()` / `asSharedFlow()`; один `handleEvent`; канонический `catch (e: CancellationException) { throw e }` непосредственно перед широким `catch (Exception)`;
- `XxxContent(state, ...)` без ViewModel: состояние и лямбды, `modifier: Modifier = Modifier` — первый необязательный параметр;
- `AppScreenScaffold`, чтение состояния через `collectAsStateWithLifecycle()`, сбор эффектов через `CollectUiEffects`;
- ViewModel создаётся через `appViewModel { }` или `appViewModelWithState { }`; зависимости — из `LocalContainer`, без Hilt;
- маршрут — константа `AppRoutes`; detail-экран вносится в `DETAIL_ROUTES`; экран не парсит строку маршрута;
- тесты — JVM-тест ViewModel и Compose-тест через `ComposeTestBase` (v2 `createComposeRule`).

Живой образец — [SettingsViewModel.kt](../../../app/src/main/java/ru/procoins/reborn/ui/screens/settings/SettingsViewModel.kt) и [SettingsScreen.kt](../../../app/src/main/java/ru/procoins/reborn/ui/screens/settings/SettingsScreen.kt): единственный detail-экран с полным набором (эффекты, `CollectUiEffects`, `AppScreenScaffold`, `appViewModel`, `DETAIL_ROUTES`). Смотри его как проверку формы, а не копируй целиком. Простой пример без эффектов — [PlanningViewModel.kt](../../../app/src/main/java/ru/procoins/reborn/ui/screens/planning/PlanningViewModel.kt). Живые тесты — [SettingsViewModelTest.kt](../../../app/src/test/java/ru/procoins/reborn/ui/screens/settings/SettingsViewModelTest.kt) и [SettingsScreenTest.kt](../../../app/src/test/java/ru/procoins/reborn/ui/screens/settings/SettingsScreenTest.kt).

## Когда что копировать

| Что делаешь | Что берёшь | Откуда |
|---|---|---|
| Ищешь готовый блок или решаешь «переиспользовать / расширить / вынести / завести новый» | карта блоков и правило трёх | [references/reuse-map.md](references/reuse-map.md) |
| Новый экран | `UiState` / `UiEvent` / `UiEffect` + ViewModel + канонический `catch` | [references/viewmodel.md](references/viewmodel.md) |
| UI экрана | `XxxContent(state, onEvent)`, `AppScreenScaffold`, состояния | [references/screen.md](references/screen.md) |
| Маршрут detail-экрана | константа `AppRoutes`, `composable`, `DETAIL_ROUTES` | [references/navigation.md](references/navigation.md) |
| Тесты | JVM ViewModel + Compose `*Content` | [references/tests.md](references/tests.md) |
| Сдача | `checkRules` → `quick-check --tests` → прототип | [references/checklist.md](references/checklist.md) |

## Запреты

- Hilt, `hiltViewModel`, `@Inject`, `kapt`, `kotlinOptions`, Retrofit, kotlinx.serialization, Navigation 3, Firebase и любые новые зависимости.
- `collectAsState()` вместо `collectAsStateWithLifecycle()`; `stateIn` для экранного MVI-состояния; `GlobalScope`, `runBlocking`, IO в композаблах.
- Свои `Scaffold`, `NavigationBar`, кнопки, поля и чипы вместо `ui/components`; свои размеры, цвета, кегли и строки вместо `dimens.xml`, `ui/theme`, `strings.xml`.
- `Text("…")` с пользовательским текстом, `navigate("…")` строкой, `!!`, `Thread.sleep`, `Log.*`.
- Новый экран в `app/` ради этого скила, моки и демо-данные из прототипа в приложении.

## Проверка шаблонов

Фрагменты из references должны проходить правила проекта. Копию фрагмента положи под `app/src/main/java/ru/procoins/reborn/ui/...` (для ViewModel имя файла — `*ViewModel.kt`: от него зависит правило `viewmodel-catch`), прогони `./gradlew checkRules -PrulesPath=<файл>` и удали пробный файл. Полная проверка документов и ссылок — `./gradlew checkRules` (включает `checkRulesDoc`).
