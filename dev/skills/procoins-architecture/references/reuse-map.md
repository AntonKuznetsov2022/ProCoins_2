# Карта переиспользования

Перед кодом — поиск. Цель: новый функционал собирается из существующих блоков, а новый блок появляется только когда аналога нет.

## Где искать

| Что нужно | Сначала смотри | Если не нашёл |
|---|---|---|
| Каркас экрана, загрузка, ошибка, пустое состояние | [AppScreenScaffold.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/components/AppScreenScaffold.kt), `LoadingState`, `ErrorState`, `EmptyState` в [AppComponents.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/components/AppComponents.kt) и [ErrorState.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/components/ErrorState.kt) | не собирай свой `Scaffold`; расширь общий компонент в `ui/components` |
| Кнопки, поля, чипы, поиск, переключатели, карточки, шторки | `app/src/main/java/ru/procoins/reborn/ui/components/` и список в [procoins-design-system](../../procoins-design-system/SKILL.md) | новый компонент в `ui/components` и запись в дизайн-систему |
| Связка ViewModel с экраном и DI | [AppViewModel.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/AppViewModel.kt), [AppContainer.kt](../../../../app/src/main/java/ru/procoins/reborn/di/AppContainer.kt) | добавь зависимость в `AppContainer` (не Hilt) |
| Одноразовые эффекты и snackbar | [CollectUiEffects.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/components/CollectUiEffects.kt) | `UiEffect` / `MessageEffect` уже там; новый эффект — в свой `sealed interface` |
| Текст в состоянии и ошибки | [UiText.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/model/UiText.kt), `AppError.toUiText()` | добавь строку в `strings.xml` и `UiText.Res` |
| Расчёты и операции | `app/src/main/java/ru/procoins/reborn/domain/usecase/`, готовые use cases в `AppContainer` | новый use case с JVM-тестом; экран не считает сам |
| Типографика | `AppType` в [Type.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/theme/Type.kt) | не заводи новый кегль; возьми существующий слот |
| Размеры | `app/src/main/res/values/dimens.xml` | новый dimen — только если роли правда нет; инлайновый `.dp` запрещён |
| Строки | `app/src/main/res/values/strings.xml` | новая строка в ресурсах; `Text("…")` запрещён |
| Маршруты | [AppNav.kt](../../../../app/src/main/java/ru/procoins/reborn/ui/navigation/AppNav.kt) (`AppRoutes`, `DETAIL_ROUTES`, `TABS`) | константа или фабрика в `AppRoutes` по [navigation.md](navigation.md) |
| Тесты | [ComposeTestSupport.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/ComposeTestSupport.kt), [UiTestFixtures.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/UiTestFixtures.kt), [ViewModelTestSupport.kt](../../../../app/src/test/java/ru/procoins/reborn/ui/ViewModelTestSupport.kt), `app/src/test/java/ru/procoins/reborn/domain/Fixtures.kt` | новый фреймворк не заводи; используй JUnit4, coroutines-test и Robolectric |
| Макет | [прототип](../../procoins-html-mockup/prototype/) | открой `index.html`; отдельные HTML-макеты не заводи |

## Решение

1. Функционал помещается в существующий экран или блок → **расширяй существующий**; новый экран не нужен.
2. Есть готовый компонент или use case → **используй как есть**.
3. Похожий, но не хватает параметра → **расширь существующий**, не копируй.
4. Один и тот же блок нужен во втором месте → **вынеси в общий** (`ui/components`, use case).
5. Аналога нет → новый блок по шаблону из references; если это компонент — добавь в `ui/components` и список [procoins-design-system](../../procoins-design-system/SKILL.md).
6. Третье использование одного и того же куска — копия запрещена (`AGENTS.md` §9).

## Проверки дублей

- Перед новым компонентом — поиск по `ui/components`, дизайн-системе, прототипу и (для готовых M3-компонентов) `compose-catalog`.
- После UI-правки — `dev/tools/scan-ui-duplication.sh`; это гейт, каждый hit чинится.
- Кандидаты на копипаст — `./gradlew cpdAudit` (не гейт без `-PcpdFailOnHits`).
- Перед созданием нового расчёта — поиск по `domain/usecase`; второй экран зовёт тот же use case.
