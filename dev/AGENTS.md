# AGENTS.md — правила проекта GoPinkMoney

Нормативный документ для любого, кто меняет код, ресурсы или требования. BRD (`dev/brd/brd-0*.md`)
описывают **что** делает продукт; этот файл описывает **как** он устроен и что нельзя ломать.
Если правило здесь противоречит коду — правило главнее, а расхождение чинится в change-set.
Документ живёт вместе с кодом: правило меняется тем же change-set'ом, что и код, к которому
относится; счётчики §1–§2 (экраны, стек) обновляются там же, где изменились. Правка правил
без кода — отдельная задача.

Номера §1–§16 не менялись: на них ссылаются код, BRD и скилы. Длинные спецификации вынесены
и здесь не повторяются. Они часть тех же правил: расхождение с кодом чинится так же.

| Куда | Что |
|---|---|
| скил `procoins-design-system` | каркас, плавающий тулбар, входы палитры «Пульс», геометрия, `AppType` |
| `dev/docs/room-migrations.md` | порядок правки схемы Room |
| `dev/docs/testing.md` | стенд JVM-тестов, JaCoCo, комментарий Testing |
| `dev/DEVICE.md` | телефон, debug, эмулятор |
| `dev/VIKUNJA.md` | доска Task Agent |
| `dev/APK.md` | отдача сборки |
| `dev/README.md` | каталог команд |

## Карточка (читать первой)

Выжимка. Если карточка и раздел ниже расходятся, раздел главнее.

**Стек.** Модули `:app` и `:baselineprofile`, пакет `ru.procoins.reborn`. Compose + Material 3, Room, ручной `AppContainer`. Не добавлять Hilt, kapt, `kotlinOptions`, Retrofit, kotlinx.serialization, Navigation 3, Firebase. Палитра — «Пульс» из `Theme.kt`, не teal из общих скилов.

**Запреты.** Слои `ui → domain → data`. MVI: `UiState` / `UiEvent` / `handleEvent` / `UiEffect`. Состояние — `collectAsStateWithLifecycle()`, не `collectAsState()`. Строки — `strings.xml`, размеры — `dimens.xml` (`0.dp` можно). Цвет и кегль — только `ui/theme`. Экран берёт слот `AppType`, не `MaterialTheme.typography`. Общий UI — `ui/components` (`AppChipRow`, `AppSearchField`, `AppScreenScaffold`), не собирать заново.
Перед новым компонентом — поиск по `ui/components` и списку в `procoins-design-system`.
Выбор значения из поля — нижняя шторка, не выпадающий список.

**Команды.**

```bash
./gradlew checkRules
./gradlew checkRules -PrulesPath=<файл.kt>   # один файл, хук правки DSH
dev/tools/quick-check.sh
dev/tools/quick-check.sh --tests "ru.procoins.reborn.domain.model.LedgerMathTest"
./gradlew checkChangeBudget
dev/tools/apk-drop.sh                         # отдача APK, не голый assembleDebug
```

**Контур.** Комментарий, `strings.xml`, `dimens.xml` — `checkRules`. Compose или domain/data — `quick-check.sh --tests <класс>`. R8, Room, ML Kit — `:app:assembleRelease`. Сдача в main — полный набор §10. Бюджет change-set: ≤ 12 файлов, ≤ 400 строк, ≤ 4 новых `.kt` (схемы, `*.md` и `dev/` кроме `checks`/`tools` не считаются).

**Скилы.** Перед правкой UI — `procoins-design-system` и этот файл, не учебный пример Hilt из `android-kotlin` / `material-3`. Макет до кода — HTML-прототип `dev/skills/procoins-html-mockup/prototype/`.

**DSH.** После правки `.kt` хук гоняет `checkRules` на этот файл; нарушения он показывает красным контуром — с ними ход не заканчивается. Перед «готово» — `quick-check`; полный прогон — не чаще двух раз за сессию (повторный красный — чинить, а не перезапускать). Gradle пишет в `~/.gradle`: в песочнице сразу полный доступ к диску (§2).

## 1. Что за проект

| | |
|---|---|
| Приложение | GoPinkMoney — Android-клиент личного учёта |
| Package / namespace | `ru.procoins.reborn` |
| Точка входа | `.MainActivity` (`FragmentActivity` — требование `androidx.biometric`) |
| Модули | `:app` и `:baselineprofile` (генератор Baseline-профиля, `com.android.test`) |
| Источник данных | Room; вход — PocketBase `gopinkmoney.ru`; счета, статьи и инвестиции синхронизируются по кнопке и при входе в приложение, таблицы бюджета — Phase 2 |
| Язык интерфейса | русский; все строки в `strings.xml` |
| Экранов | 17: бюджет (первый в таб-ряду), быстрый ввод (стартовый), операции, счета (заглушка), аналитика, планы, настройки, уведомления (заглушка), форма операции, правка счёта, новая статья (расход/поступление), новый счёт, инвестиции, вход, регистрация, замок, создание кода |

Исходники: `app/src/main/java/ru/procoins/reborn/{domain,data,ui,di}`. Тесты — только JVM
в `app/src/test`, `androidTest` нет (§14, стенд — `dev/docs/testing.md`).

## 2. Инструменты и команды

Стек фиксируется в `gradle/libs.versions.toml`; обновление — отдельная задача (§9).
Версионирование — git: репозиторий в корне проекта, один change-set — один коммит (§9).

| | |
|---|---|
| AGP | 9.5.3 — Kotlin компилирует сам, `org.jetbrains.kotlin.android` **не применяется** |
| Kotlin | 2.4.21 (плагин `kotlin.plugin.compose`), `kotlinOptions {}` не существует |
| Gradle | 9.9.4 (wrapper) |
| Compose | BOM 2026.09.00; Material 3 1.5.0-rc01 поверх BOM (Expressive-компоненты; пин — `libs.versions.toml`) |
| SDK | compileSdk 37 · targetSdk 37 · minSdk 26 · целевой JDK 17 (CI: temurin 17; на этой машине Gradle исполняет JBR 25 из Android Studio) |
| Хранилище | Room 2.8.5 (KSP 2.3.13, схема экспортируется в `app/schemas`) · DataStore 1.3.0 |
| Сеть | OkHttp 5.5.1 + `org.json`, без Retrofit и kotlinx.serialization |
| DI / навигация | ручной `AppContainer` + `LocalContainer` · Navigation Compose 2.10.2 |
| Тесты | JUnit4 · Robolectric · Compose UI Test на JVM · фейки. Версии и обвязка — `dev/docs/testing.md` |
| Покрытие | JaCoCo 0.8.16, JVM-тесты `debug`. Пороги — §10 |

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:checkCoverage            # пороги §10
./gradlew :app:lintDebug                # 0 error
./gradlew :app:assembleRelease          # R8 + shrinkResources
./gradlew checkRules
./gradlew checkChangeBudget             # §9; -PbudgetBase=origin/main
dev/tools/quick-check.sh --tests "<класс>"
dev/tools/apk-drop.sh
```

Каталог остальных команд (точечный тест, `deadCodeAudit`, `cpdAudit`, самотесты) — `dev/README.md`.
В Windows те же задачи — `.\gradlew.bat` и обёртки `dev/tools/*.ps1` (`-ExecutionPolicy Bypass`,
иначе при `Restricted` файл не загрузится). Вердикт на Windows и Linux один: регулярные
выражения живут только в Gradle.

**Отдача APK.** «Собери APK» / «собери версию» — задача отдачи, не голый `./gradlew assemble*`.
`dev/tools/apk-drop.sh` собирает debug и отдаёт ссылку в tailnet (QR, версия, sha; `/status`
совпадает с файлом). `--perf` — release с R8 и Baseline-профилем, но с debug-подписью.
Ответ с путём к APK и без ссылки — незавершённая задача. На красной сборке ссылка не
обновляется и называется, что именно красное. Подробности — `dev/APK.md`.

**checkRules** (`dev/checks/root-checks.gradle.kts`) — единственная реализация механических
правил; `.ps1`/`.sh` только обёртки. Новое правило добавляется в `RuleGate`
(построчное, файловое или отдельная проверка вроде манифеста) вместе с фикстурой
в `dev/checks/fixtures/rules/`, иначе `checkRulesSelfTest` красный. Что не ловится
статически (мёртвые API, поведение на устройстве) — ревью по §5–§7. Список проверок — в самой
задаче: она пишет, что именно нарушено. Какой контур положен какому изменению — §10. Сами
правила проверяет `checkRulesDoc` (входит в полный `checkRules`): версии, пороги покрытия
и бюджет из документов сверяются с `libs.versions.toml`, wrapper'ом и константами
Gradle-задач, а ссылки и пути в `dev/**/*.md` обязаны резолвиться.

**Устройство** — `dev/DEVICE.md`. «Поставь актуальную версию» выполняется сразу на физический
телефон (приоритет OnePlus 8T, `1accbcdb`). Эмулятор вместо подключённого телефона не
поднимается; без телефона агент сначала спрашивает, куда ставить.

Gradle пишет в `~/.gradle` (в Windows — `%USERPROFILE%\.gradle`), вне папки проекта.
В песочнице DSH сборка требует полного доступа к диску — его запрашивают сразу, а не после
отказа на lock-файле. На этой машине `JAVA_HOME` (JBR из Android Studio) и пути к
`platform-tools`/`emulator` прописаны в `~/.profile` и `~/.bashrc`, `gradlew` исполняемый;
без этого `./gradlew` падает с `JAVA_HOME is not set`.

## 3. Слои и зависимости

Скилы `android-kotlin` и `material-3` держат общий учебный пример: Hilt, `hiltViewModel`,
`@Inject`, сборка экрана через `stateIn`, Turbine, старые teal-сиды. В этом репозитории
сначала ищем готовые блоки и сверяемся со скилом `procoins-architecture` (живой образец —
`SettingsScreen`/`SettingsViewModel` и этот файл), а не копируем случайный соседний экран.
Первый блок кода модель копирует буквально, поэтому Hilt, `kapt`, `kotlinOptions`,
`collectAsState()`, Navigation 3, Retrofit, kotlinx.serialization и любую новую зависимость
не добавлять. Палитра — «Пульс» из `Theme.kt` (§6), не `#005C55`.

`ui → domain → data`, одно направление. Обратных импортов нет.

- `domain` не импортирует `android.*` и `androidx.*`; только Kotlin/`kotlinx.coroutines` и
  JDK-пакеты `java.time`, `java.security`, `java.util`, `javax.crypto` (без `java.io`, сетей и Android).
- `domain` не знает про Room, OkHttp и `Context`. Деньги считает `LedgerMath`, сборку серверной
  записи — `TransactionFactory`, всё остальное — use case'ы в `domain/usecase`.
- `data` реализует порты из `domain/repository`; мапперы — `data/mapper`.
- `ui` не содержит расчётов: экран получает готовую read-модель (§4).
- `ui` не импортирует `data`: экран получает данные через use case'ы из `AppContainer`
  (`checkRules`, правило `ui-imports-data`).
- Ручной DI: зависимости собираются в `di/AppContainer`, экран берёт контейнер из
  `LocalContainer` и создаёт ViewModel через `appViewModel { }` / `appViewModelWithState { }`.
  Hilt не добавляется.
- Одна бизнес-операция — один use case. Если второй экран нуждается в том же расчёте,
  вызывается существующий use case, а не копируется формула.

## 4. Состояние, события и эффекты

UI-shape проекта — **MVI**, одинаковый на всех экранах:

- `sealed interface XxxUiState` (`Loading` / `Content` / `Error`) — одно состояние на экран,
  без пары `isLoading + error`. Исключение — форма входа (`LoginUiState`): у неё нет
  асинхронной загрузки экрана, поэтому поля, признак отправки и ошибка живут в одном состоянии.
- `sealed interface XxxUiEvent` — все действия пользователя, один `handleEvent`.
  Форму объявлений и наличие `handleEvent` проверяет `checkRules` (правило `mvi-shape`).
- `sealed interface XxxUiEffect : UiEffect` — одноразовые события, `MutableSharedFlow(replay = 0)`;
  UI собирает их один раз (`CollectUiEffects`). Не дублировать эффект состоянием.
- Наружу отдаётся `StateFlow`/`SharedFlow`; `MutableStateFlow` — только приватный, через `asStateFlow()`.
- Читать состояние — `collectAsStateWithLifecycle()`, никогда `collectAsState()`.
- Состояние экрана строится в `init` ViewModel'а: потоки домена собираются в `viewModelScope`
  и пишут в приватный `MutableStateFlow` (события обрабатываются `handleEvent`); наружу —
  `asStateFlow()`.
- `stateIn` разрешён только для простых derived-потоков, если они появятся: обязательно
  `SharingStarted.WhileSubscribed(5_000)`; сложные MVI-состояния через `stateIn` не собираются.
- Пользовательский текст — `UiText` (`Res`), не строка в стейте. Тексты сервера не показываются.
- `CancellationException` пробрасывается. Широкий `catch (e: Exception)` в ViewModel допустим
  только каноническим паттерном: `catch (e: CancellationException) { throw e }` непосредственно
  перед ним — иначе сбой экрана не отличить от отмены. Паттерн проверяет `checkRules`.
- Никаких `GlobalScope`, `runBlocking` и IO в композаблах.

## 5. Вёрстка и компоненты

Спецификация каркаса, тулбара и токенов — скил `procoins-design-system`. Здесь — запреты.

- Только Compose + Material 3. XML-разметок, `findViewById` и `LiveData` нет.
- Общий UI живёт в `ui/components`. Перед созданием нового компонента — поиск
  по `ui/components`, списку в скиле `procoins-design-system` и прототипу: существующий
  расширяется, новый заводится только при отсутствии аналога.
- Выпадающих списков нет: выбор из поля (счёт, статья, подкатегория, метки, тип счёта,
  валюта) всегда открывает нижнюю шторку `ModalBottomSheet` (`FormPickerSheet`) с подсветкой
  выбранного. `ExposedDropdownMenu`, `DropdownMenu`, `DropdownMenuItem` и `AppSelectField`
  не используются; поле выбора — `AppPickerField` (40) или `FormSelectField` (52).
- Каркас экрана один — `AppScreenScaffold`. Шапка — `app_bar_height` (56) через `expandedHeight`,
  не `Modifier.height`. На вкладках шапка — бренд «GoPinkMoney» (`app_name`), колокол (пустой экран уведомлений)
  и аватар → «Настройки». «Настройки» — дочерний экран с «Назад», в панель вкладок не входит.
  Вкладок шесть: Бюджет (первая в таб-ряду), Быстрый ввод, Операции, Счета (заглушка),
  Аналитика, Планы. Стартовый маршрут — Быстрый ввод (`startDestination = AppRoutes.QUICKADD`):
  при запуске открывается он, а не первая вкладка.
- Панель вкладок — плавающий `HorizontalFloatingToolbar` в `MainScaffold` плюс `FloatingActionButton`
  формы операции на **каждой** вкладке. `NavigationBar`, `DockedToolbar` и FAB-меню нет.
  Иконки вкладок — Material Symbols Outlined без подписей (подпись в `contentDescription`);
  остальные — Material Icons (девиация D11).
- Навигация: маршрут — только константа из `AppRoutes` (`ui/navigation/AppNav.kt`), строковых
  литералов в `navigate(...)` нет. Аргументы дочернего экрана собирает фабрика
  (`AppRoutes.form(...)`) и разбирают хелперы (`transactionIdOf`, `kindOf`) — экран не парсит
  route сам. Вкладки переключает `navigateToTab` (`popUpTo(saveState)` + `launchSingleTop` +
  `restoreState`), без анимации; дочерний экран открывается поверх вкладки слайдом и вносится
  в `DETAIL_ROUTES`.
- Строки — только `strings.xml` (`stringResource`). Literal в `Text("…")` запрещён, кроме
  знаков-разделителей (`·`, `›`).
- Размеры — только `dimens.xml`. Инлайновый `.dp` в экранах запрещён; исключение — `0.dp`.
- Состояние поднимается: `@Composable` получает `UiState` и лямбды, `modifier: Modifier = Modifier` —
  первый необязательный параметр.
- Списки — `LazyColumn` с устойчивым `key`; каждый `LaunchedEffect` имеет осмысленный ключ.
- Тач-цель ≥ 48×48 dp, у иконочных кнопок есть `contentDescription`, ошибка показывается текстом,
  а не только цветом. Прогресс дублируется подписью; исключение — вход на замке: состояние
  читается по движению точек и индикатору, подписи нет.
- Edge-to-edge обязателен: `enableEdgeToEdge`, `window.isNavigationBarContrastEnforced = false`
  (API 29+), нижний отступ из `dimens.xml`, а не «на глаз».
- Системный масштаб шрифта принудительно `1f` в `MainActivity.attachBaseContext`: кегль задаёт
  `AppType`, поэтому вёрстка не проверяется на 130 % — проверяется, что она не «поехала» при
  смене токена. Осознанное решение владельца (девиация D8, audit §10), не задача на исправление.

## 6. Палитра и типографика

Входы генерации, роли и геометрия — скил `procoins-design-system` и KDoc `Theme.kt`.
Здесь — запреты. Руками hex не подкручивать и новых зависимостей для генерации не добавлять.

- `ui/theme` (`Theme.kt`, `AppColors.kt`) — единственное место, где есть `Color(0x…)`.
  Незаданная роль `ColorScheme` молча падает в baseline — это дефект.
- Палитра «Пульс». Прежние teal-входы (`#005C55` / `#005F29` / `#FCFCFF`) устарели.
- Семантика сумм (D1'): доход → `AppColors.success`; расход → `error`; бренд-заливки
  (CTA, FAB, выбранные чипы) → `primaryContainer` / `onPrimaryContainer`; тонкая графика →
  `primary`, на `inverseSurface` — `inversePrimary` (контраст не-текстовой графики ≥ 3:1);
  ошибки, перерасход и удаление → `error` / `errorContainer`; ссылки и иконки-акценты на светлом →
  `primary`; метки → `onSurfaceVariant`; `tertiary` — только циан-декор (D2), анимация успеха замка →
  `AppColors.success`. Запрещено:
  `primaryContainer` как цвет текста или мелкой иконки на светлом и белый текст на
  `primaryContainer` (только `onPrimaryContainer`).
- `AppColors` — четыре роли `success` вне 48 ролей M3, доступ через `MaterialTheme.appColors`.
  Все четыре — контракт палитры: производство читает `success`, остальные закреплены
  `AppColorsTest` и не удаляются как мёртвые. Роли `ColorScheme` они не заменяют.
- `Type.kt` — единственное место `fontSize`, `FontWeight` и `FontFamily`. Шкала — 6 базовых
  размеров / 8 слотов плюс `S6-small` (caption 10/12 для меты плитки) и `S7TopBar`. Новые
  размеры под экран не заводятся (BRD-05 §3.3, AC-10). Экран берёт роль из `AppType`;
  `MaterialTheme.typography.*` в экранах запрещён.
- Expressive: `MaterialExpressiveTheme` и `MotionScheme.expressive()`. Новые Expressive-компоненты —
  только через `ui/components`. Переключатель вида операции — M3 Expressive connected button
  group (`ToggleButton` + `ButtonGroupDefaults.connected*ButtonShapes`, один выбор, без иконок,
  выбранная — `primaryContainer` / `onPrimaryContainer`), поиск — `AppSearchField`.
  Шкала и роли `AppType` под задачу не меняются.
- Цвет и иконка категории приходят из данных (`CategoryColorDot`, `CategoryIcons`) и вне схемы.
  Контраст точки к `surface` не нормируется. Иконка подмешивает `onSurface` (`categoryIconTint`);
  точку это правило не касается.
- Геометрия — только `dimens.xml` (D3', прототип «Пульс»). Данные и поведение экранов от смены
  токенов не меняются. Карточки: светлая тема — `surfaceContainerLowest`, тёмная —
  `surfaceContainerLow` с контуром `outlineVariant`.

## 7. Данные, протокол и синхронизация

Порядок правки схемы — `dev/docs/room-migrations.md`.

- Room — источник истины для UI. Сеть не блокирует первый кадр; экран читает базу.
- Снимок базы один на приложение (`LedgerSnapshotCache`), сбрасывается `InvalidationTracker`'ом
  и синхронизацией. Второй `SELECT *` на экран не добавляется.
- Скрытые поля протокола (`UID`, `PERIOD`, `ITERATION`, `IMAGE_URI`, `DATA2`, `CHILD`, `ID_SPLIT`)
  домен не интерпретирует, но обязан сохранить при правке.
- Любая локальная правка обнуляет `DATA_UP`; удаление мягкое (`STATUS = 0`, `DATA_UP = ''`).
  Серверный `ID` при правке не перегенерируется.
- `VALUE` — сумма в валюте источника, `VALUE_CURRENCY` — в валюте приёмника, `CURRENCY` — валюта
  `VALUE_CURRENCY`. Повторно не пересчитывать.
- В форме валюту ввода можно выбрать (`₽` / `$` / `€`) в hero-карточке суммы; по умолчанию у дохода
  она берётся из статьи, у расхода и перевода — из счёта. При выборе показываются курс и сумма
  в рублях; сохранение пересчитывает по выбранной валюте. Доменные правила `VALUE` / `VALUE_CURRENCY`
  при этом не меняются.
- Неизвестный `TYPE` не выбрасывает операцию: сохраняются все поля, в отчётах — `Other`.
- Валюта отображения фиксирована `RUB` (Phase 2 — выбор). Неизвестный курс = `1.0`, не `0`.
- `fallbackToDestructiveMigration` и `DROP TABLE` в миграции не включаются. Новая версия —
  новая миграция в `AppMigrations.ALL` и обновлённая схема, обе правки в одном change-set.
  Шаг версии не перескакивается. `checkRules` ловит дыры `VERSION` / схем / миграций.
  Апгрейд с данными — `dev/DEVICE.md`.
- Синхронизация счетов, статей и инвестиций (`SyncAllUseCase`) запускается только по кнопке
  «Синхронизировать сейчас» в настройках и при входе в приложение — на первом запуске и каждом
  возврате из фона. В остальных случаях изменения живут только в Room; фоновой автосинхронизации
  нет. Новые счета и статьи создаются локально и уходят на сервер при синхронизации (POST с
  `client_id`, серверный id сохраняется в `server_id`); правки счетов — PATCH с `version + 1`.
  Операции, бюджеты и метки на PocketBase пока не переносятся: легаси-протокол
  (`ProCoinsApi`, `Protocol`, `SyncRepositoryImpl`) сохранён до отдельной задачи Phase 2.
- Курсы валют кэшируются в DataStore; `RUB` = 1.0.

## 8. Безопасность и приватность

- `android:allowBackup="false"` и `res/xml/data_extraction_rules.xml`: токен PocketBase-сессии
  и PBKDF2-хеш кода блокировки не покидают устройство. Включать бэкап обратно нельзя.
- Код блокировки: PBKDF2-HMAC-SHA256, 60 000 итераций, соль 16 байт, сравнение за постоянное
  время. Открытый код не хранится и не логируется.
- Токен провайдера чеков живёт только в серверном env и в APK не попадает. Приложение
  отправляет строку QR на свой сервер `/v2/receipts/check` с токеном сессии PocketBase
  и отдельно запрашивает остаток квоты по `GET /v2/receipts/quota` (BRD-06 §9, BRD-09 §3.4);
  в логи и в `UiText` токен не попадает.
- В логи не пишутся суммы, email, токен, пароль и тело ответов сервера.
- Проект не пишет в Logcat вовсе: временный отладочный вывод удаляется до сдачи, постоянное
  логирование в репозиторий не добавляется.
- Пользователю показывается текст из `strings.xml` по типу `AppError`, а не тело ответа.

## 9. Бюджет изменений

- Один change-set — одна тема и один коммит: ≤ 12 файлов (код и ресурсы вместе), ≤ 400 строк
  по `git diff --stat HEAD~1` (добавленные + удалённые), ≤ 4 новых `.kt`. Сгенерированные
  `app/schemas/*.json`, `*.md` и материалы `dev/` (кроме `dev/checks`, `dev/tools`) в лимиты
  не входят. Проверяет `./gradlew checkChangeBudget` — до коммита и на границе сдачи.
- Тема коммита — `<тип>: #<номер> <суть>` (номер задачи Vikunja, например `dev: #271 храповик
  покрытия`); проверяет хук `dev/githooks/commit-msg`, установка — `dev/tools/install-hooks.sh`;
  обход — `git commit --no-verify`.
- Файл длиннее 1000 строк делится — лимит механически проверяет задача `checkRules`.
- Новый use case, маппер, правило в `TransactionKind` / `Protocol`, разбор протокола или QR —
  с JVM-тестом в том же change-set; ViewModel — тест при нетривиальной логике `handleEvent`.
- Новая зависимость добавляется только под задачу, которую нельзя решить существующими
  средствами, и фиксируется в `libs.versions.toml`.
- Апгрейд версий (AGP, Kotlin, Compose, AndroidX) — отдельная задача со своим прогоном
  сборки, тестов и линта. Внутри фичи версии не поднимаются.
- Форматирование держат `.editorconfig` (IDE) и `checkRules`; ktlint/detekt не добавляются.
- Стандартная библиотека Kotlin/JDK вместо самописного: `isEmpty()`, `count {}`, `maxOf`,
  `java.time` и т. п. Эквивалентные замены ловит гейт CI `./gradlew stdlibAudit -PstdlibFailOnHits`;
  остальное — ревью.
- Удалять код, а не комментировать: мёртвых `// TODO` и «на будущее» в проекте нет.
  Готовый домен без экрана помечается KDoc'ом «test seam» и имеет тест (гейт CI —
  `./gradlew deadCodeAudit -PdeadCodeFailOnHits`).
- Перед созданием нового UI-компонента — поиск готового (`ui/components`, скил
  `procoins-design-system`, прототип, `compose-catalog` для M3); новый — только если
  аналога нет; дубли после правки ловит `scan-ui-duplication`.
- Второе использование → вынести в компонент/функцию; третье — копия запрещена.

## 10. Гейты качества

Полный набор зелёный на **границе сдачи** — перед коммитом в основную ветку и перед релизной
сборкой. Пока правка идёт, гоняется только то, что она может сломать.

| Гейт | Проверка | Критерий |
|---|---|---|
| Сборка | `:app:assembleDebug` | успех; 0 предупреждений — включён `allWarningsAsErrors` (`app/build.gradle.kts`) |
| Тесты | `:app:testDebugUnitTest` | 100 % passed, 0 skipped |
| Линт | `:app:lintDebug` | 0 error; новые warning'и не добавляются — допустимы только напоминания о версиях (сверка — ревью по lint-отчёту) |
| Release | `:app:assembleRelease` | успех; R8 не ломает Room, `org.json` и ML Kit |
| Приватность | манифест | `allowBackup="false"` + `dataExtractionRules` на месте — проверяет `checkRules` (`manifest-privacy`) |
| Правила | `./gradlew checkRules` | 0 нарушений (включая `checkRulesDoc`: документы не разошлись с кодом); остальное — ревью по §5–§7 |
| Бюджет | `./gradlew checkChangeBudget` | change-set в лимитах §9 |
| Покрытие | `./gradlew :app:checkCoverage` | domain ≥ 96,3 %, ui ≥ 87,1 % (без `ui/theme` и Compose-лямбд), data ≥ 94,6 %; ниже — BUILD FAILED; выше порога больше чем на 1 п.п. — BUILD FAILED с требованием поднять порог |

| Что меняется | Контур | Почему не полный набор |
|---|---|---|
| комментарий, KDoc, `strings.xml`, `dimens.xml` | `./gradlew checkRules` | кода нет, ломаться нечему |
| `dev/checks/**` (правила, фикстуры, аудиты) | `./gradlew checkRules` | полный прогон тянет все самотесты механики; приложение не меняется |
| `ui` (Compose) без новых зависимостей и API | `dev/tools/quick-check.sh --tests "<класс>"` | точечный тест дешевле всего набора |
| `domain` / `data`, use case, маппер, DAO, миграция, протокол | `dev/tools/quick-check.sh --tests "<класс>"` | то же |
| `proguard-rules.pro`, Room, ML Kit, `org.json`, shrink ресурсов | `:app:assembleRelease` | ломает именно R8 |
| insets, системные бары, шрифты, камера/QR, биометрия, реальные анимации | ручной прогон (`dev/DEVICE.md`) | нативное окружение на JVM не воспроизводится (§14) |

`quick-check` — правила, `processDebugResources` и `compileDebugKotlin`, без упаковки APK.
`assembleRelease` на этой машине 3–8 минут и почти не проверяет правку Compose-экрана.
Полный набор запускается только по дереву, которое собирается: красная сборка из чужой
незакоммиченной правки — не повод гонять её ещё раз.

## 11. Ловушки проекта

1. `debt_purse` — **расход**, а не долг: порядок проверок в `TransactionKind.of` важен.
2. `target_done` исключается из отчётов, но остаётся в остатках счетов.
3. Пополнение цели — расход (как в оригинале); перевод — ни доход, ни расход.
4. `LocalDate.ofInstant` — API 34 при `minSdk` 26; дату по поясу даёт
   `instant.atZone(zone).toLocalDate()` (пример — `ReceiptQuota.kt`).
5. `MainActivity` обязана быть `FragmentActivity`: иначе `BiometricPrompt` не запускается.
6. `androidx.fragment` пинится на 1.9.1: 1.2.5 из `biometric` отвергает requestCode с битами
   выше 16-го и роняет ActivityResult-контракты.
7. R8: ML Kit требует keep-правил из `proguard-rules.pro`, иначе после shrink сканер падает.
8. `fontScale` = 1 принудительно; не «починить» это — значит разъехать вёрстку.
9. `google-services` / Firebase / сторонней аналитики нет и не добавляется.
10. Вход в приложении — PocketBase (`auth-with-password`, JWT в DataStore); легаси
    `ProCoinsApi` / `Protocol` / `SyncRepositoryImpl` оставлены для переноса синхронизации,
    `ssid` / `sspc` в сессии не хранятся. Старые сессии procoins.ru не переносятся — нужен
    повторный вход.
11. `BasicTextField(String)` на внешнюю замену текста сохраняет прежнюю Selection, а у поля,
    которого касался только код, она нулевая: каретка остаётся в начале подставленного текста.
    Текст, приходящий извне, проводим через `TextFieldValue` — в проекте это
    `AppTextField` (`ui/components/AppFields.kt`).
12. Сумма операции — это `Σ lines` (`FormUiState.Content.total`), а не отдельное поле
    `amount`; `amount` живёт только у перевода. Поле суммы в шапке формы редактирует
    единственную строку; при двух и более строках это read-only итог, а суммы правятся
    в строках. Не возвращать отдельное поле суммы для расхода/дохода: позиции и сверка
    с чеком перестанут сходиться с операцией.
13. `value = 0` у статьи расхода — это «без лимита», а не нулевой бюджет: такие статьи
    не попадают в «Планы» и не получают заливку кольца и процент на быстром вводе; общее
    кольцо-обрамление у них остаётся, факт месяца виден. `BudgetLine.hasLimit` —
    единственный признак лимита.
14. У кликабельной Compose-ячейки подпись и `selected` — в одном `clearAndSetSemantics`
    после `clickable`: `contentDescription` во вложенном элементе даёт TalkBack два узла
    (кликабельный без подписи и подпись без действия).
15. В Compose 1.12 `createComposeRule()` из `junit4` помечен deprecated, а `allWarningsAsErrors`
    роняет тест-компиляцию: в тестах импортируется v2 — `androidx.compose.ui.test.junit4.v2.createComposeRule`.
16. Robolectric по умолчанию в LEGACY-режиме рисует заглушки Bitmap, и `procoins_icons.webp`
    отдаёт нулевой размер — `BitmapPainter` падает в шторке счёта. Тестам с этой иконкой
    нужен `@GraphicsMode(GraphicsMode.Mode.NATIVE)`.
17. Не рисовать свой переключатель вида операции: только M3 Expressive connected button group
    (`ToggleButton` + `ButtonGroupDefaults.connected*ButtonShapes`, без иконок); `AppChipRow`
    (`FilterChip`) остаётся фильтрам и меткам, `AppTagChip` — метке-чипу для показа.
18. В полях суммы — только число: кнопки «+» и разбора выражений («150+200») в форме нет,
    это решение владельца; не возвращать механизм.
19. `checkRulesDoc` читает пороги покрытия из `dev/checks/app-checks.gradle.kts` регуляркой
    `"слой" to число` по всему файлу. Литерал такого вида в самотесте (например,
    `mapOf("domain" to 95.3)`) подменяет порог и ломает сверку с §10; в самотесте проверяйте
    поля карты по отдельности, а не сравнивайте её с `mapOf("domain" to …)`.

Ловушка, найденная при отладке, вписывается в этот список тем же change-set'ом: §11 растёт
из практики, а не по плану.

## 12. Как писать BRD

- Файл: `dev/brd/brd-0N-<тема>.md`, язык — русский, стиль — существующих BRD, без воды.
- Обязательные разделы: Overview (с `Out of scope`), User Stories, Domain Model, Use Cases,
  Screens & UX, NFR, Acceptance Criteria (Given/When/Then), Test Matrix, Допущения и риски.
- В BRD не задаются размеры в `dp`, цвета в hex и кегли: это `dimens.xml`, `Theme.kt`,
  `Type.kt`. Пишется «отступ из `dimens.xml`», а не «12dp».
- Все числа (лимиты, таймауты, формулы) берутся из кода или конфигурации, а не придумываются.
- Acceptance Criteria должны быть проверяемы, а `Test Matrix` — ссылаться на реально
  существующие тесты.
- BRD не описывает будущее как сделанное: то, чего нет, живёт в `Phase 2/3` или в отдельном
  разделе «Целевая архитектура».
- Поведение изменилось — соответствующий BRD и его `Test Matrix` обновляются тем же
  change-set'ом; BRD не расходится с кодом.

## 13. Доска Task Agent (Vikunja)

Процесс доски — `dev/VIKUNJA.md`. Обязательное из него:

- **UI-дизайн до кода.** У задачи с меткой `UI` сначала обновляется HTML-прототип
  `dev/skills/procoins-html-mockup/prototype/` и согласуется с владельцем (задача ждёт в **Question**);
  до согласования Compose-код UI не меняется. Дальше UI правится в `app/` и в прототипе синхронно.
- **Testing** — написать недостающие автотесты (§14), прогнать весь набор, снять покрытие, сверить
  Compose-UI с прототипом (светлая и тёмная темы) и, если менялись вёрстка, insets или нативное
  поведение, проверить на устройстве (`dev/DEVICE.md`). Без этого задача в **Done** не уходит.
- Вопрос владельца оставляет задачу в **Question**: закрывать задачу с открытым вопросом нельзя.

## 14. Автотесты на этапе Testing

База этапа **Testing** — новые тесты на доработку, а не только прогон существующих. Задача
не уходит в **Done**, пока тесты не написаны, не прогнаны и покрытие не зафиксировано
в комментарии (§13). Тесты — только JVM в `app/src/test`, `androidTest` не заводится.

Пороги line-покрытия — таблица §10. При росте покрытия порог поднимается тем же change-set'ом;
храповик проверяет `:app:checkCoverage`: факт выше порога больше чем на 1 п.п. — BUILD FAILED.
Стенд (Robolectric, обвязка, JaCoCo, что писать в комментарий) — `dev/docs/testing.md`.
Ручной прогон нативного окружения — `dev/DEVICE.md`.

## 15. Скилы, прототип и процесс дизайна

Карта — `dev/README-skills.md`. Всё это вне `app/` и в APK не попадает.

- Канонический прототип — `dev/skills/procoins-html-mockup/prototype/`. Обновляется при каждом
  UI-изменении вместе с Compose и сверяется на Testing (§13). Отдельные HTML-прототипы не создаём.
  В Studio — приложение 420×888; Web 1440×1000 — панель выбора экранов, тем и состояний.
- Скилы проекта (`dev/skills/`): `m3-mobile-design` (канон M3 и генератор схемы),
  `procoins-design-system` (токены, каркас, реестр девиаций), `procoins-architecture`
  (переиспользование блоков, MVI-шаблон экрана и тестов), `procoins-html-mockup`,
  `design-workflow` (`PROCESS.md`, `SKILLS.md`), `procoins-quality-report` (аудит качества
  командой `qualityReport`, §16).
- `compose-catalog`, `compose-design-review`, `compose-preview`, `compose-ui-builder`
  в репозитории не лежат: они ставятся в `~/.agents/skills/`.
- Расхождения с M3 — `dev/docs/m3-audit-2026-12-17.md` (девиации только из реестра §10).
  Целевой процесс — `dev/docs/m3-design-process-tobe.md`.
- Гейты: `quick-check`, тесты, coverage, lint; ATF — `compose-preview check a11y --fail-on
  warnings` (как в CI; отдельный бинарь `compose-render` есть не в каждой версии CLI). После
  семантических правок без смены пикселей сбросить `build/compose-previews/{data,renders}`
  (audit §7).

## 16. Язык и форма ответов агента

Правило действует для всех ответов и отчётов агента: в чате, в комментариях Vikunja (§13),
в отчётах задач.

- Язык ответа — язык собеседника: владелец пишет по-русски — ответ по-русски, обычным
  разговорным языком. Простые короткие предложения, без канцелярита; англицизм или жаргон —
  только если нормального русского слова нет или это техническое имя (файлы, классы,
  команды, задачи, метки остаются как есть: «сборка», а не «билд»; «проверка», а не «чек»).
- Отчёт о сделанном — всегда по одной схеме, сначала главное:
  1. **Что сделано** — по пунктам, обычными словами, без деталей реализации.
  2. **Как проверить** — что открыть, запустить или посмотреть, чтобы убедиться самому.
  3. **Что дальше / что не сделано** — недоделанное называется честно и явно.
- Общий аудит качества — `./gradlew qualityReport` (скил `procoins-quality-report`): он гоняет
  гейты четырёх классов дефектов и пишет `build/reports/quality/report.md`. Ответ пересказывает
  этот отчёт по схеме ниже и не добавляет своих находок.
- Прогон `qualityReport`, `cpdAudit`, `deadCodeAudit`, `deadChecks` или `scan-ui-duplication` отвечает так.
  Схема «что сделано / как проверить / что дальше» остаётся, но вместо списка находок — вердикт.
  Сначала одно-два предложения: сколько случаев «Править», сколько «Оставить» и коротко почему
  оставленные трогать не надо. Дальше таблица, по строке на каждый случай, и только после чтения
  кода, не по числу токенов:

  | Где | Что совпало | Вердикт | Что сделать |
  |---|---|---|---|

  «Где» — файл, функция и строка. «Что совпало» — своими словами, какой это общий кусок.
  «Вердикт» — только «Править» или «Оставить». «Что сделать» — конкретное действие или причина
  оставить. Число токенов, порог и путь к отчёту — под «Как проверить». «Что дальше» говорит,
  менялся ли код. Кандидат аудита сам по себе не задача. У `scan-ui-duplication` каждый hit —
  «Править»: это гейт.
- Логи, трассы и диффы в ответ не вставляются — только по запросу или ссылкой на файл.
- Что-то не получилось — так и пишется: что именно, почему и что с этим делать.
  «Всё готово» без проверки не пишется: каждая проверка в отчёте реально прогнана (§10, §13).
- Ссылки на файлы и команды оформляются как в остальном тексте этого файла.
