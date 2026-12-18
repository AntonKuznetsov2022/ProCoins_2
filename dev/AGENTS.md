# AGENTS.md — правила проекта ProCoins 2

Нормативный документ для любого, кто меняет код, ресурсы или требования. BRD (`dev/brd/brd-0*.md`)
описывают **что** делает продукт; этот файл описывает **как** он устроен и что нельзя ломать.
Если правило здесь противоречит коду — правило главнее, а расхождение чинится в change-set.
Документ живёт вместе с кодом: правило меняется тем же change-set'ом, что и код, к которому
относится; счётчики §1–§2 (экраны, стек) обновляются там же, где изменились. Правка правил
без кода — отдельная задача.

## 1. Что за проект

| | |
|---|---|
| Приложение | ProCoins 2 — Android-клиент личного учёта |
| Package / namespace | `ru.procoins.reborn` |
| Точка входа | `.MainActivity` (`FragmentActivity` — требование `androidx.biometric`) |
| Модули | `:app` и `:baselineprofile` (генератор Baseline-профиля, `com.android.test`) |
| Источник данных | Room; сервер `procoins.ru` — только через синхронизацию |
| Язык интерфейса | русский; все строки в `strings.xml` |
| Экранов | 12: бюджет (первая вкладка), быстрый ввод (главная вкладка), операции, счета (заглушка), аналитика, планы, настройки, уведомления (заглушка), форма операции, вход, замок, создание кода |

Исходники: `app/src/main/java/ru/procoins/reborn/{domain,data,ui,di}`. Тесты — только JVM
в `app/src/test`, `androidTest` нет; Compose-вёрстка тестируется Compose UI-тестами на JVM
через Robolectric (§14).

## 2. Инструменты и команды

Стек фиксируется в `gradle/libs.versions.toml`; обновление — отдельная задача (§9).
Версионирование — git: репозиторий в корне проекта, один change-set — один коммит (§9).

| | |
|---|---|
| AGP | 9.5.3 — Kotlin компилирует сам, `org.jetbrains.kotlin.android` **не применяется** |
| Kotlin | 2.4.21 (плагин `kotlin.plugin.compose`), `kotlinOptions {}` не существует |
| Gradle | 9.9.4 (wrapper) |
| Compose | BOM 2026.09.00, Material 3 |
| SDK | compileSdk 37 · targetSdk 37 · minSdk 26 · JDK 17 (на этой машине — JBR 25 из Android Studio) |
| Хранилище | Room 2.8.5 (KSP 2.3.13, схема экспортируется в `app/schemas`) · DataStore 1.3.0 |
| Сеть | OkHttp 5.5.1 + `org.json`, без Retrofit и kotlinx.serialization |
| DI / навигация | ручной `AppContainer` + `LocalContainer` · Navigation Compose 2.10.2 |
| Тесты | JUnit4 · Robolectric 4.18.1 · Compose UI Test из BOM 2026.09.00 · androidx.test:core 1.7.0 / ext:junit 1.3.0 / Espresso 3.7.0 (in-memory Room/DataStore/WorkManager и Compose-экраны в JVM) · фейки (§14) |
| Покрытие | JaCoCo 0.8.16 — JVM-тесты `debug` (`enableUnitTestCoverage`), отчёт и line-пороги по слоям `:app:checkCoverage` |

```bash
./gradlew :app:assembleDebug            # сборка
./gradlew :app:testDebugUnitTest        # все JVM-тесты проекта
./gradlew :app:createDebugUnitTestCoverageReport  # покрытие JVM-тестов: запускает testDebugUnitTest, HTML/XML в app/build/reports/coverage/test/debug
./gradlew :app:checkCoverage          # line-пороги по слоям: domain ≥ 92,4 %, ui ≥ 81,8 % (без ui/theme и Compose-лямбд), data ≥ 93,6 %
./gradlew :app:lintDebug                # линт (0 error — обязательное условие)
./gradlew :app:assembleRelease          # R8 + shrinkResources
./gradlew :app:testDebugUnitTest --tests "ru.procoins.reborn.domain.model.LedgerMathTest"
./gradlew :app:testDebugUnitTest --tests "ru.procoins.reborn.ui.screens.quickadd.QuickAddScreenTest"  # Compose UI-тест на JVM (Robolectric, @Config(sdk = [35]))

# механические правила (список ниже): 0 нарушений
./gradlew checkRules

# быстрый контур небольшой правки: правила + ресурсы + компиляция, без APK, линта и R8
dev/tools/quick-check.sh
dev/tools/quick-check.sh --tests "ru.procoins.reborn.domain.model.LedgerMathTest"

# аудит мёртвого кода и мёртвых проверок: отчёт кандидатов, не гейт
./gradlew deadCodeAudit deadChecks

# R8-отчёт: release без оптимизаций, затем повторный аудит
./gradlew :app:deadCodeAuditMarker -PdeadCodeAudit
./gradlew deadCodeAudit

# аудит копипаста по токенам (PMD CPD): кластеры-кандидаты, не гейт;
# -PcpdFailOnHits валит сборку (CI), -PcpdSourceDir/-PcpdMinTokens/-PcpdTop/-PcpdExclude
./gradlew cpdAudit

# самотест сигнатур дубли-гейта (фикстуры dev/checks/fixtures/ui-duplication)
./gradlew checkDuplicationSignatures
```

В Windows те же задачи запускаются через `.\gradlew.bat`; обёртки `dev/tools/check-rules.ps1`
и `dev/tools/quick-check.ps1` (с параметром `-Tests`) вызывают те же Gradle-задачи, поэтому вердикт
на Windows и Linux один.

**Отдача APK.** `dev/tools/apk-drop.sh` собирает `:app:assembleDebug` и отдаёт каталог
сборки по ссылке в tailnet: страница с QR, версией и sha, пересборка видна без перезапуска
сервера. `--perf` собирает вместо этого `:app:assembleRelease -PdebugSign` — ту же release
с R8 и Baseline-профилем, но с debug-подписью: вчетверо быстрее debug по холодному старту
и вдвое меньше, ставится поверх без потери данных. Профиль генерирует
`:app:generateBaselineProfile`. Что считается проверенным, как отдавать и что делать
с красной сборкой — `dev/APK.md`.

**Сборка — это отдача.** Просьба «собери APK», «собери версию» или любая пересборка для
устройства — задача отдачи, а не запуск Gradle: прямой `./gradlew assemble*` здесь только
внутренний шаг. Результат — ссылка в tailnet вместе с версией, временем сборки и sha, причём
`/status` на странице совпадает с только что собранным файлом (`dev/APK.md` §4, §7). Ответ с путём
к APK и без ссылки — незавершённая задача; на красной сборке ссылка не обновляется и называется,
что именно красное.

Правила живут в Gradle-задаче `checkRules` (`dev/checks/root-checks.gradle.kts`), а `.ps1`/`.sh`
в `dev/tools/` — только обёртки: PowerShell на Linux-машине нет, а две копии регулярных выражений
разъехались бы в вердикте. На Windows `.ps1` по-прежнему запускается с `-ExecutionPolicy Bypass`:
при политике `Restricted` иначе файл не загрузится. Какой контур положен какому изменению — §10.

Задача проверяет только то, что честно решается статически: hex-`Color` вне `ui/theme` ·
инлайновые `fontSize`/`FontWeight`/`FontFamily` вне `ui/theme` · `MaterialTheme.typography`
внутри `ui` · инлайновый `.dp` (кроме `0.dp`) · `GlobalScope`/`runBlocking`/`collectAsState()` ·
`TODO`/`FIXME`/`HACK` · `android.*`-импорты в `domain` · `Text("…")`-литерал (кроме `·`/`›`
и `$`-шаблонов) · `LiveData`/`findViewById` · `catch (Exception)` в ViewModel без проброса
`CancellationException` · файл длиннее 1000 строк · `!!`/`SharingStarted.Eagerly`/
`Thread.sleep` · инлайновый дубль общего UI-юнита (сигнатуры дубли-гейта, самотест
`checkDuplicationSignatures`, фикстуры `dev/checks/fixtures/ui-duplication`) · схема Room
(`VERSION` ↔ `app/schemas` ↔ цепочка миграций). Остальное (мёртвые API,
поведение на устройстве) — ревью по §5–§7.

Портативный PowerShell-кит тех же сигнатур (fast-path для Windows/Cursor и перенос в другие
приложения) — `dev/tools/duplication-kit/`; сигнатуры правятся только вместе с каноном в
`dev/checks/root-checks.gradle.kts` и проверяются фикстурами. Копипаст-аудит по токенам —
`./gradlew cpdAudit` (PMD CPD, pmd-dist 7.30.0 из Maven Central, кэш в `~/.gradle`).

Ручной прогон: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
Сессию для проверки синхронизации можно подставить только в debug-сборке:
`adb shell am start -n ru.procoins.reborn/.MainActivity --es debug_uid … --es debug_ssid … --es debug_sspc … --es debug_email …`.

**Куда ставить (правило агента).** Задача «поставь актуальную версию» выполняется сразу, без
вопросов: `adb devices -l` → берём **физическое** устройство (`emulator-*` не считается),
приоритет — OnePlus 8T (`1accbcdb`, KB2003), иначе любой подключённый телефон; ставим
`adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk`. Поднимать эмулятор
вместо подключённого телефона нельзя. Если физических устройств нет — спросить, куда ставить:
на AVD `Pixel_8_Pro` или ждать телефон, — и только после ответа запускать эмулятор.

Gradle пишет в `~/.gradle` (в Windows — `%USERPROFILE%\.gradle`), то есть вне папки проекта:
в песочнице DSH сборка требует полного доступа к диску — его запрашивают сразу, а не после
отказа на lock-файле (попытка в `workspace-write` падает и стоит лишнего цикла).

На этой машине `JAVA_HOME` (JBR из Android Studio) и пути к `platform-tools`/`emulator`
прописаны в `~/.profile` и `~/.bashrc`, а `gradlew` исполняемый; без этого `./gradlew`
падает с `JAVA_HOME is not set`.

**Эмулятор для ручных прогонов.** AVD `Pixel_8_Pro` (образ `android-37.2`, Android 17 / API 37,
1344×2992, 480 dpi); PIN с устройства снят, пользователь 0 загружается `RUNNING_UNLOCKED`:

```bash
# видимое окно на рабочем столе (для ручной проверки пользователем)
emulator -avd Pixel_8_Pro -no-audio -no-boot-anim -gpu swiftshader_indirect
# без окна — только для фоновых автоматических прогонов
emulator -avd Pixel_8_Pro -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect
```

`-no-window` оставляет эмулятор без окна на рабочем столе: Android Studio подключится к уже
запущенному headless-экземпляру, и пользователь не увидит экран. Для ручной проверки запускать
без `-no-window` в графической сессии; после фоновых прогонов headless-экземпляр лучше заменить
оконным.

Первый холодный старт — до 13 минут на software-рендере, дальше быстрее. После загрузки снять
keyguard: `adb shell input swipe 540 2000 540 500 250`. Экранные проверки без сервера:
выключить сеть (`adb shell svc wifi disable`), затем подставить debug-сессию — с живой сетью
сервер отвечает «сессия истекла» и приложение уходит на экран входа.

## 3. Слои и зависимости

`ui → domain → data`, одно направление. Обратных импортов нет.

- `domain` не импортирует `android.*` и `androidx.*`; только Kotlin/`kotlinx.coroutines` и
  JDK-пакеты `java.time`, `java.security`, `java.util`, `javax.crypto` (без `java.io`, сетей и Android).
- `domain` не знает про Room, OkHttp и `Context`. Деньги считает `LedgerMath`, сборку серверной
  записи — `TransactionFactory`, всё остальное — use case'ы в `domain/usecase`.
- `data` реализует порты из `domain/repository`; мапперы — `data/mapper`.
- `ui` не содержит расчётов: экран получает готовую read-модель (§4).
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

- Только Compose + Material 3. XML-разметок, `findViewById` и `LiveData` нет.
- Каркас экрана один — `AppScreenScaffold` (топбар, отступы, insets). Шапка — `app_bar_height`
  (56, через `expandedHeight`, не `Modifier.height`): по согласованному макету «Пульс» (M3 small —
  64, девиация D3′, audit §10); заголовок — `AppType.topBarTitle` (titleLarge 22/28),
  подзаголовок — `meta` 12/16; две строки помещаются.
  На вкладках шапка — бренд «ProCoins 2» с колоколом (открывает пустой экран уведомлений) и
  аватаром → «Настройки»; «Настройки» — дочерний экран с «Назад», в панель вкладок не входит.
  Вкладок шесть: Бюджет (первая), Быстрый ввод, Операции, Счета, Аналитика, Планы; «Счета» пока —
  пустой экран-заглушка (содержимое отдельной задачей). Иконки вкладок — Material Symbols Outlined
  (векторные drawable) без подписей, подпись — в `contentDescription`; остальные иконки —
  Material Icons Filled/Outlined/AutoMirrored (осознанное исключение D11, см. audit §10). Панель вкладок живёт
  в `MainScaffold` и это плавающий M3-тулбар `HorizontalFloatingToolbar` поверх контента:
  полосы-подложки под ним нет, список скроллится под таблеткой (`tabContentPadding`), а пара
  «таблетка + кнопка» центрируется целиком. Высота пары — `floating_toolbar_height`; у таблетки
  скругление `floating_toolbar_corner` (32), у FAB — `floating_corner` (20), размер FAB —
  `floating_fab_size`, индикатор выбранной вкладки — круг `floating_toolbar_indicator_size`,
  иконка вкладки — `floating_toolbar_icon_size`. Тень `floating_toolbar_elevation` и волосяной
  контур `floating_toolbar_border`, чтобы панель не сливалась с текстом, который уходит под неё.
  В светлой теме контейнер — `surfaceContainerLowest` (белый, как на макете) с контуром
  `outlineVariant`; в тёмной — `surfaceContainerHigh` и контур `outline` (`outlineVariant` там
  не читается). Нажатие вкладки красится ровно в `secondaryContainer` (тот же цвет, что у
  активного круглого индикатора), без полупрозрачного ripple. Рядом — обычный
  `FloatingActionButton`, который открывает форму операции и доступен на **каждой** вкладке.
  FAB-меню с тулбаром не сочетается (гайдлайн M3), поэтому его нет; `NavigationBar`
  и `DockedToolbar` не используются, кнопка добавления принадлежит каркасу. Пара из 388 dp
  (`floating_bar_pair_width`) на экранах уже 388 dp переходит в компакт: FAB 56,
  горизонтальный padding тулбара 4 (`floating_fab_size_compact`, `floating_toolbar_padding_horizontal_compact`),
  при ширине меньше 360 dp (`floating_bar_compact_width`) ряд прокручивается по горизонтали —
  тач-цели 48 dp не сжимаются.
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
  читается по движению точек (четыре зелёные сходятся в одну) и индикатору, подписи нет.
- Edge-to-edge обязателен: `enableEdgeToEdge`, `window.isNavigationBarContrastEnforced = false`
  (API 29+), нижний отступ из `dimens.xml`, а не «на глаз».
- Системный масштаб шрифта принудительно `1f` в `MainActivity.attachBaseContext`: кегль задаёт
  `AppType`, поэтому вёрстка не проверяется на 130 % — проверяется, что она не «поехала» при
  смене токена. Это осознанное решение владельца проекта (девиация D8 в
  `dev/docs/m3-audit-2026-12-17.md` §10), не задача на исправление.

## 6. Палитра и типографика

- `ui/theme` (`Theme.kt`, `AppColors.kt`) — единственное место, где есть `Color(0x…)`: все
  48 ролей `ColorScheme` в двух темах плюс семантические `AppColors`. Незаданная роль молча
  падает в baseline (фиолетовую) — это дефект, а не мелочь.
- Палитра «Пульс» воспроизводится из входов material-color-utilities 0.2.6 (офлайн, дата
  2026-12-17): primary-семейство и нейтрали — Fidelity, seed `#FF692D`, contrast 0, Match выкл.;
  secondary — кастомная тональная палитра от `#FFD7C4`, chroma 16; tertiary — от `#00A2C7`,
  chroma 24; error — от `#CE2C31`, chroma 84 (blend off). Fixed-роли primary — из Fidelity,
  secondary/tertiary — из своих палитр (тона 90/80/10/30). Входы, версия и дата записаны KDoc'ом
  в шапке `Theme.kt`; сверка — согласованный прототип «Пульс» (`m3-scheme.json`, `styles.css`) и
  канонический HTML-прототип `dev/skills/procoins-html-mockup/prototype/`. Прежние teal-входы
  (`#005C55`/`#005F29`/`#FCFCFF`, Tonal Spot) устарели. Руками hex не подкручивать; новых
  зависимостей для генерации не добавлять (у скила свой package.json).
- Семантика сумм (D1'): доход (суммы, легенда, столбцы, кольцо) → `AppColors.success`; расход →
  `error`; бренд-заливки (CTA, FAB, выбранные чипы) → `primaryContainer`/`onPrimaryContainer`;
  тонкая графика (прогресс, кольца, столбцы) → `primary`, на `inverseSurface` — `inversePrimary`
  (контраст не-текстовой графики ≥3:1); ошибки, перерасход и удаление → `error`/`errorContainer`;
  текстовые ссылки и иконки-акценты на светлом → `primary`; метаданные (метки) →
  `onSurfaceVariant`; `tertiary` — только циан-декор (D2), анимация успеха замка →
  `AppColors.success`. Запрещено: `primaryContainer` как цвет текста или мелкой иконки на
  светлом фоне и белый текст на `primaryContainer` (только `onPrimaryContainer`); hex вне
  `ui/theme`.
- `ui/theme/AppColors.kt` — расширение вне 48 ролей M3: `success`/`onSuccess`/
  `successContainer`/`onSuccessContainer` (доход и успех), доступ через
  `MaterialTheme.appColors`. Seed `#2B9A66`, chroma 40, тона 40/80, контейнеры 90/30; роли
  `ColorScheme` не заменяются. Все четыре роли — контракт палитры: производство сейчас читает
  только `success`, остальные закреплены `AppColorsTest` и не удаляются как мёртвые.
- `ui/theme/Type.kt` — единственное место, где есть `fontSize`, `FontWeight` и `FontFamily`.
  Шкала — 6 базовых размеров / 8 слотов плюс `S7TopBar` 22/28 для стандартной шапки M3 (слот
  `Typography.titleLarge`); слоты M3 не переименовываются, поглощённые повторяют победителя.
  Новые размеры под конкретный экран не заводятся (BRD-05 §3.3, AC-10).
- Экран берёт роль из `AppType` (`amountPrimary`, `amountField`,
  `amountRow`, `amountEmphasis`, `sectionHeader`, `cardHeader`, `bodyEmphasis`, `body`,
  `supporting`, `meta`, `metaNumeric`, `topBarTitle`, `dialogTitle`, `dialogButton`, `fieldLabel`,
  `field`, `cta`); `MaterialTheme.typography.*` в экранах запрещён.
- Expressive-ядро: тема — `MaterialExpressiveTheme` с `MotionScheme.expressive()` (пружины вместо
  `tween` по умолчанию), Expressive-слоты `Typography` повторяют базовый стиль,
  индикатор загрузки — `LoadingIndicator` в `LoadingState`, переключатель вида операции в форме —
  общий `AppChipRow` (`FilterChip`), как фильтры на других экранах (выбранный —
  `primaryContainer`/`onPrimaryContainer`), поиск — `AppSearchField` (пилюля
  без рамки на `surfaceContainerHigh`, высота `search_field_height` → `search_field_height_focused`
  по фокусу). Шкала 6 базовых кеглей + `S7TopBar` и существующие роли `AppType` не меняются:
  новые размеры и стили текста под задачу не заводятся; новые Expressive-компоненты добавляются
  только через компонент в `ui/components`, не в экранах.
- Цвет и иконка категории приходят из данных (`CategoryColorDot`, `CategoryIcons`) и вне схемы;
  контраст точки к `surface` не нормируется — это декоративный маркер, тач-цель — вся строка.
  Иконка категории подмешивает `onSurface` (`categoryIconTint`), чтобы читаться на заливке 16 %
  в обеих темах; точку это правило не касается.
- Геометрия (D3'): желоб экрана 16 (`screen_padding_horizontal`), карточка 20, строка/поле/
  кнопка 14, кнопка 52, топбар 56, прогресс 5, тулбар 32, FAB 20. Стандарт — согласованный
  прототип «Пульс»; `dimens.xml` остаётся единственным источником, данные и поведение экранов
  не меняются. Карточки: светлая тема — `surfaceContainerLowest`, тёмная — `surfaceContainerLow`
  с контуром `outlineVariant` (в тёмной `lowest` темнее `surface` и проваливается в фон).

## 7. Данные, протокол и синхронизация

- Room — источник истины для UI. Сеть не блокирует первый кадр; экран читает базу.
- Снимок базы один на приложение (`LedgerSnapshotCache`), сбрасывается `InvalidationTracker`'ом
  и синхронизацией. Второй `SELECT *` на экран не добавляется.
- Скрытые поля протокола (`UID`, `PERIOD`, `ITERATION`, `IMAGE_URI`, `DATA2`, `CHILD`, `ID_SPLIT`)
  домен не интерпретирует, но обязан сохранить при правке.
- Любая локальная правка обнуляет `DATA_UP`; удаление мягкое (`STATUS = 0`, `DATA_UP = ''`).
  Серверный `ID` при правке не перегенерируется.
- `VALUE` — сумма в валюте источника, `VALUE_CURRENCY` — в валюте приёмника, `CURRENCY` — валюта
  `VALUE_CURRENCY`. Повторно не пересчитывать.
- В форме валюту ввода можно выбрать (`₽`/`$`/`€`) в hero-карточке суммы; по умолчанию у дохода
  она берётся из статьи, у расхода и перевода — из счёта. При выборе показываются курс и сумма
  в рублях; сохранение пересчитывает по выбранной валюте. Доменные правила `VALUE`/`VALUE_CURRENCY`
  при этом не меняются.
- Неизвестный `TYPE` не выбрасывает операцию: сохраняются все поля, в отчётах — `Other`.
- Валюта отображения фиксирована `RUB` (Phase 2 — выбор). Неизвестный курс = `1.0`, не `0`.
- Схема Room: `fallbackToDestructiveMigration` не включается, `DROP TABLE` в миграции — тоже:
  потеря данных не лечится пересозданием базы. Новая версия — новая миграция в
  `AppMigrations.ALL` и обновлённый `app/schemas/…json`, обе правки в одном change-set.
- Порядок правки схемы: свойство в `@Entity` → `AppDatabase.VERSION + 1` → приватная
  `Vn_TO_m` в `AppMigrations` рядом с существующими и регистрация в `ALL` → сборка сама
  экспортирует `app/schemas/…/{m}.json`. Шаг версии не перескакивается: один
  `Migration(from, to)` — между соседними версиями, `ALL` — единственное место регистрации.
- Добавление столбца — `ADD COLUMN` (идентификаторы в кавычках, как в `createSql`), тип,
  `NOT NULL` и `DEFAULT` совпадают с `createSql` экспортированной схемы: identityHash Room
  считает по схеме и на расхождении падает при первом открытии базы, а не при сборке.
  `NOT NULL` без `DEFAULT` SQLite в непустую таблицу не добавит, поэтому значение по умолчанию
  задаётся и в SQL, и в свойстве сущности — `null` из миграции в домен не протекает.
  Индекс под новый столбец — `CREATE INDEX IF NOT EXISTS` в той же миграции.
- Смысловой столбец получает backfill в той же миграции (`UPDATE … WHERE …`). Осознанное
  «пусто = нет значения» записывается KDoc'ом миграции, иначе это неотличимо от забытого `UPDATE`.
- Переименование и удаление — не втихую: в одной миграции новая колонка, перенос значений,
  удаление старой. `data_up` миграция не обнуляет — это отправило бы в push всю базу.
- Скрытые поля протокола миграция сохраняет; новый протокольный столбец заводится тем же
  правилом — домен не интерпретирует, но не теряет.
- `checkRules` ловит забытое: `VERSION` ≠ последней экспортированной схеме · дыра в
  `app/schemas` · шаг версии без `Migration(from, to)` · миграция не в `ALL` · столбец схемы
  не упомянут в миграции · схема текущей версии изменилась без подъёма `VERSION`.
- Апгрейд с данными проверяется на устройстве (§2, §10): `adb install -r` старой сборки →
  данные → `adb install -r` новой: база открылась, строки на месте.
- Синхронизация: сначала push «грязных» (`DATA_UP = ''`) по таблицам через серверные теги
  (`category.insert`, `subcategory.insert`, `budget.insert`, `transaction.insert`, `tags.insert`,
  `tags_link.insert`), затем инкрементальный pull по `DATA_UP`. Автосинхронизация — WorkManager,
  не `Application.onCreate`.
- Курсы валют кэшируются в DataStore; `RUB` = 1.0.

## 8. Безопасность и приватность

- `android:allowBackup="false"` и `res/xml/data_extraction_rules.xml`: `ssid`/`sspc` сессии и
  PBKDF2-хеш кода блокировки не покидают устройство. Включать бэкап обратно нельзя.
- Код блокировки: PBKDF2-HMAC-SHA256, 60 000 итераций, соль 16 байт, сравнение за постоянное
  время. Открытый код не хранится и не логируется.
- Токен провайдера чеков (`receipt.token` в `local.properties`) попадает в `BuildConfig` и в APK.
  Это **временная** схема: в целевой архитектуре проверка чека уходит на сервер/прокси
  (BRD-06 §9), и токен из приложения убирается. В логи и в `UiText` токен не попадает.
- В логи не пишутся суммы, email, `ssid`/`sspc`, тело ответов сервера.
- Проект не пишет в Logcat вовсе: временный отладочный вывод удаляется до сдачи, постоянное
  логирование в репозиторий не добавляется.
- Пользователю показывается текст из `strings.xml` по типу `AppError`, а не тело ответа.

## 9. Бюджет изменений

- Один change-set — одна тема и один коммит: ≤ 12 файлов (код и ресурсы вместе), ≤ 400 строк
  по `git diff --stat HEAD~1` (добавленные + удалённые), ≤ 4 новых `.kt`. Сгенерированные
  `app/schemas/*.json` в лимиты не входят.
- Файл длиннее 1000 строк делится — лимит механически проверяет задача `checkRules`.
- Новый use case, маппер, правило в `TransactionKind`/`Protocol`, разбор протокола или QR —
  с JVM-тестом в том же change-set; ViewModel — тест при нетривиальной логике `handleEvent`.
- Новая зависимость добавляется только под задачу, которую нельзя решить существующими
  средствами, и фиксируется в `libs.versions.toml`.
- Апгрейд версий (AGP, Kotlin, Compose, AndroidX) — отдельная задача со своим прогоном
  сборки, тестов и линта. Внутри фичи версии не поднимаются.
- Форматирование держат `.editorconfig` (IDE) и `checkRules`; ktlint/detekt не добавляются.
- Удалять код, а не комментировать: мёртвых `// TODO` и «на будущее» в проекте нет.
  Готовый домен без экрана (например, статистика) помечается KDoc'ом «test seam» и имеет тест.
- Второе использование → вынести в компонент/функцию; третье — копия запрещена.

## 10. Гейты качества

Полный набор зелёный на **границе сдачи** — перед коммитом в основную ветку и перед релизной
сборкой. Пока правка идёт, гоняется только то, что она может сломать.

| Гейт | Проверка | Критерий |
|---|---|---|
| Сборка | `:app:assembleDebug` | успех; 0 предупреждений — включён `allWarningsAsErrors` (`app/build.gradle.kts`) |
| Тесты | `:app:testDebugUnitTest` | 100 % passed, 0 skipped (пропуски видны в отчёте `app/build/reports/tests/`) |
| Линт | `:app:lintDebug` | 0 error; warning — только напоминания об обновлении версий |
| Release | `:app:assembleRelease` | успех; R8 не ломает Room, `org.json` и ML Kit |
| Приватность | манифест | `allowBackup="false"` + `dataExtractionRules` на месте |
| Правила | `./gradlew checkRules` (`dev/tools/check-rules.*`) | 0 нарушений; остальное — ревью по §5–§7 |
| Покрытие | `./gradlew :app:checkCoverage` (зависит от `:app:createDebugUnitTestCoverageReport`, читает `app/build/reports/coverage/test/debug/report.xml`) | line-покрытие слоёв не ниже порогов: domain ≥ 92,4 %, ui ≥ 81,8 % (без `ui/theme` и сгенерированных Compose-лямбд), data ≥ 93,6 %; ниже любого порога — BUILD FAILED |

**Контур по размеру правки.** Соразмерность здесь не про экономию: `assembleRelease` на этой
машине идёт около восьми минут, и почти всё это время не проверяет ничего из того, что меняется
в Compose-экране, — а дерево в этот момент может быть ещё не готово.

| Что меняется | Контур | Почему не полный набор |
|---|---|---|
| комментарий, KDoc, `strings.xml`, `dimens.xml` | `./gradlew checkRules` | кода нет, ломаться нечему |
| `ui` (Compose) без новых зависимостей и API | `dev/tools/quick-check.sh --tests "<класс>"` / `.ps1 -Tests` | ViewModel, read-модели и Compose-тесты — JVM, точечный тест дешевле всего набора (ниже) |
| `domain`/`data`, use case, маппер, DAO, миграция, протокол | `dev/tools/quick-check.sh --tests "<класс>"` / `.ps1 -Tests` | точечный тест дешевле всего набора |
| `proguard-rules.pro`, Room, ML Kit, `org.json`, shrink ресурсов | `:app:assembleRelease` — обязателен | ломает именно R8 |
| insets, системные бары, шрифты, камера/QR, биометрия, реальные анимации | ручной прогон (§2) | Compose-ветви покрывает Robolectric (§14), но нативное окружение на JVM не воспроизводится |

`quick-check` (обёртки `dev/tools/quick-check.*`) — правила, `processDebugResources` и
`compileDebugKotlin`: ресурсы валидны, `allWarningsAsErrors` и KSP отработали, APK не
упаковывается. Замеры на этой машине (инкрементально, один изменённый `.kt`): `checkRules`
~4 с · `quick-check` — десятки секунд после правки файла (28 с на `assembleDebug` с двумя
изменёнными файлами, включая dex и упаковку) · `testDebugUnitTest` + `lintDebug` — минуты на
первом прогоне · `assembleRelease` — 3–8 минут (кеш/холодный старт). Первый прогон после простоя дольше:
поднимается демон Gradle.

Полный набор на границе запускается только по дереву, которое действительно собирается:
красная сборка из чужой незакоммиченной правки — не повод гонять её ещё раз.

Compose-вёрстка покрывается Compose UI-тестами на JVM через Robolectric (§14); для insets,
системных баров, шрифтов, реальных анимаций, камеры/QR и биометрии остаётся ручной прогон
на устройстве (§2).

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
9. `google-services`/Firebase/сторонней аналитики нет и не добавляется.
10. `Password`/`sspc` уходят на сервер в base64, как в оригинале; менять протокол нельзя —
    клиент должен оставаться совместимым с `ru.var.procoins.app`.
11. `BasicTextField(String)` на внешнюю замену текста сохраняет прежнюю Selection, а у поля,
    которого касался только код, она нулевая: каретка остаётся в начале подставленного текста.
    Текст, приходящий извне (адрес из аккаунта Google), проводим через `TextFieldValue` —
    в проекте это `AppTextField(..., caretAtEnd = true)` (`ui/components/AppFields.kt`).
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
17. Не рисовать свой переключатель вида операции: только общий `AppChipRow` (`FilterChip`),
    иначе высота и цвета разойдутся с фильтрами других экранов.
18. В полях суммы — только число: кнопки «+» и разбора выражений («150+200») в форме нет,
    это решение владельца; не возвращать механизм.

Ловушка, найденная при отладке, вписывается в этот список тем же change-set'ом: §11 растёт
из практики, а не по плану.

## 12. Как писать BRD

- Файл: `dev/brd/brd-0N-<тема>.md`, язык — русский, стиль — существующих BRD, без воды.
- Обязательные разделы: Overview (с `Out of scope`), User Stories, Domain Model, Use Cases,
  Screens & UX, NFR, Acceptance Criteria (Given/When/Then), Test Matrix, Допущения и риски.
- В BRD **не задаются** размеры в `dp`, цвета в hex и кегли: это `dimens.xml`, `Theme.kt`,
  `Type.kt`. Пишется «отступ из `dimens.xml`», а не «12dp».
- Все числа (лимиты, таймауты, формулы) берутся из кода или конфигурации, а не придумываются.
- Acceptance Criteria должны быть проверяемы, а `Test Matrix` — ссылаться на реально
  существующие тесты.
- BRD не описывает будущее как сделанное: то, чего нет, живёт в `Phase 2/3` или в отдельном
  разделе «Целевая архитектура».
- Поведение изменилось — соответствующий BRD и его `Test Matrix` обновляются тем же
  change-set'ом; BRD не расходится с кодом.

## 13. Доска Task Agent (Vikunja)

Рабочее место агента — проект **ProCoins 2 (Task Agent)** в Vikunja (вложен в «Pro Coins 2»),
канбан: `Backlog → TO-DO → Progress → Question / Testing → Done`.

- **UI-задачи** помечаются меткой `UI` в дополнение к типу `доработка`; метка означает,
  что нужен дизайн и обязательна сверка UI с HTML. Тип задачи — одна метка из `доработка`,
  `вопрос`, `тест`; для UI-правок — `доработка` + `UI`.
- **UI-дизайн до кода.** Для UI-задачи агент сначала обновляет канонический HTML-прототип
  `dev/skills/procoins-html-mockup/prototype/` (карточка `prototype` в DSH
  «Дизайн-студии»), показывает изменение владельцу и переводит задачу в **Question**.
  Пока владелец не согласовал макет в DSH-сессии задачи, Compose-код UI не меняется.
  После согласования задача возвращается в **Progress**.
- **Один HTML-дизайн, синхронно с кодом.** Любое изменение UI одновременно вносится в
  `app/` и в тот же HTML-прототип. HTML не замораживается после реализации; при
  расхождении правятся оба слоя. Других HTML-прототипов приложения не заводим.
- **Testing: UI ↔ HTML.** На этапе Testing агент отдельно сверяет Compose-UI с HTML-прототипом
  (светлая/тёмная темы, все затронутые состояния): текст, геометрию, токены, шрифты, отступы,
  компоненты. Результат и скриншоты/ссылки — в комментарий задачи. При расхождении задача
  возвращается в Progress; без этой сверки в Done не переводится.

- Новые задачи агент создаёт сам и кладёт в **Backlog**; в **TO-DO** их переводит владелец.
  Задача в **TO-DO** — сигнал брать в работу: она переезжает в **Progress**, разбивается
  на подзадачи под агентов и выполняется; на первом этапе — последовательно, без параллельности.
- Вопрос по задаче — комментарий в самой задаче, задача ждёт в **Question**. Пока ответа нет,
  агент берёт следующую задачу. Ответ получен — в работу возвращается **эта** задача, а не новая
  из TO-DO.
- Комментарий владельца, содержащий вопрос или уточнение, оставляет задачу в **Question**:
  агент отвечает развёрнуто (факты, варианты, рекомендация) и ждёт решения владельца. Закрывать
  задачу с открытым вопросом нельзя — дальше её двигает только решение владельца.
- Новые задачи в **TO-DO** отслеживает сторож — **бесконечная** фоновая задача (проверка раз
  в 10 секунд): пока ждёт, токенов не тратит; появилась задача — она сразу берётся в работу,
  отдельный агент запускается под эту задачу.
- После рестарта dsh сторожа поднимает **расписание раз в 15 минут** (delivery в ведущую
  сессию): пусто — расписание проверяет, что сторож жив, и завершается; есть задача — берёт
  в работу. Расписание создаётся один раз и живёт между сессиями.
- Каждая задача выполняется **отдельным агентом**: ведущая сессия берёт задачу из TO-DO,
  фиксирует бриф комментарием и запускает агента только под эту задачу; по завершении агент
  отчитывается, ведущая сессия проверяет результат и двигает задачу дальше.
- Реализованный функционал обязан иметь автотесты (JVM, `app/src/test`, §9, §14):
  ViewModel/read-модели — JVM-тестами, Compose-экраны и компоненты — Compose UI-тестами на JVM
  через Robolectric, слой данных — тестами DAO/репозиториев. Insets, шрифты, реальные анимации,
  камера и биометрия по-прежнему проверяются прогоном на AVD (§2, §10). Задача не закрывается,
  пока автотесты не написаны, не прогнаны и покрытие не зафиксировано в комментарии.
- **Testing** — не только прогон: здесь пишутся недостающие автотесты на новую доработку (§14),
  прогоняется весь набор, снимается отчёт покрытия (`:app:createDebugUnitTestCoverageReport`)
  и проверяется виртуальное устройство (AVD `Pixel_8_Pro`, §2), если менялись вёрстка, insets
  или нативное поведение; результат фиксируется комментарием в задаче, затем задача уходит
  в **Done**.
- По завершении работ — комментарий: что сделано, какие тесты прогнаны и с каким результатом,
  при необходимости — скриншоты. Скриншоты в задаче — входные данные для анализа.

## 14. Автотесты на этапе Testing

База этапа **Testing** — написанные автотесты на новую доработку, а не только прогон
существующих. Задача не уходит в **Done**, пока тесты не написаны, не прогнаны и результат
покрытия не зафиксирован в комментарии (§13). Тесты — только JVM в `app/src/test`,
`androidTest` не заводится.

| Слой | Что покрывается | Где и чем |
|---|---|---|
| `domain` | use case, модели, мапперы, протокол, парсеры | JUnit4, фейки, `StandardTestDispatcher` |
| Логика UI | ViewModel (`handleEvent`, состояния, эффекты), read-модели, форматтеры, layout-хелперы | JUnit4 без Android UI |
| Compose | экраны и компоненты: ветви `UiState`, основные действия и ввод, тексты из `strings.xml`, `contentDescription` | Compose UI Test на JVM через Robolectric: `createComposeRule()` (v2, `ComposeTestBase`), прямые state+лямбды `*Content` или фейковый `LocalContainer`, `@Config(sdk = [35])` |
| `data` | DAO/Room и миграции, репозитории, синхронизация, CSV | in-memory Room + Robolectric 4.18.1, фейковый HTTP (`ProCoinsRemote`), DataStore на временном файле, `WorkManagerTestInitHelper` |

- Compose-тесты проверяют поведение, а не пиксель. Insets, системные бары, шрифты и fontScale,
  реальные анимации, камера/QR и биометрия остаются ручным прогоном на AVD `Pixel_8_Pro` (§2)
  со скриншотами.
- Стенд Compose-тестов подключён: Robolectric 4.18.1, Compose UI Test из BOM 2026.09.00,
  `androidx.test:core 1.7.0`, `androidx.test.ext:junit 1.3.0`, Espresso 3.7.0 (пин: младше
  3.7.0 падает на compileSdk 37), `ui-test-manifest` в `debugImplementation`,
  `isIncludeAndroidResources = true`; SDK 35 (`@Config(sdk = [35])`), JDK 17. Общая обвязка —
  `ui/ComposeTestBase.kt` (тема, экран телефона, строки из `strings.xml`) и `ui/UiTestFixtures.kt`
  (фейковые контейнер, репозитории и строки). Экраны тестируются через `*Content(state, onEvent)`;
  `AppRoot` — через `CompositionLocalProvider(LocalContainer provides fake)` (`AppContainer` открыт
  для переопределения). Новые UI-задачи без Compose-тестов не считаются протестированными.
  Версии тестовых инструментов фиксируются в `gradle/libs.versions.toml`; Robolectric не должен
  требовать JDK выше проектного. Robolectric загружает классы своим загрузчиком без SourceFile,
  поэтому в `app/build.gradle.kts` тестовым задачам JaCoCo включён `includeNoLocationClasses` —
  без него data-тесты дают 0 % в отчёте.
- Тесты пишутся на новое и изменённое поведение: счастливый путь, ошибки, пустые и граничные
  состояния, сохранение скрытых полей протокола (§7). Проверка приватных деталей и снимки
  не заменяют поведенческие тесты; переиспользуются фейки и фабрики (`domain/Fixtures.kt`).
- В комментарии Testing: какие сценарии и сколько тестов добавлено, результат
  `:app:testDebugUnitTest` (passed / failed / skipped), результат
  `:app:createDebugUnitTestCoverageReport` и покрытие строк по слоям и затронутым пакетам
  до и после (из `report.xml`); ручная проверка AVD — если менялись вёрстка/insets/нативное
  поведение.
- Общий процент по всему приложению — ориентир, а не гейт: его размывают константы темы,
  сгенерированные Compose-лямбды и непокрытые UI-пакеты. Гейт — задача `:app:checkCoverage`
  (в CI и в полном наборе на границе сдачи), порядок слоёв `domain` → `ui` → `data`,
  line-пороги: `domain ≥ 92,4 %`, `ui ≥ 81,8 %`, `data ≥ 93,6 %` (baseline этого дерева,
  `:app:createDebugUnitTestCoverageReport`). Из UI-метрики исключены пакет `ui/theme`
  (константы темы) и сгенерированные Compose-лямбды (`ComposableSingletons*`, методы с `lambda`
  в имени). `domain`/`data` считаются по line-счётчикам пакетов из `report.xml`; падение ниже
  любого порога — ошибка сборки. При росте покрытия порог поднимается вместе с тестами тем же
  change-set'ом; всегда обязательны зелёный `:app:testDebugUnitTest` с 0 skipped и отсутствие
  регрессии покрытия по изменённым слоям.

## 15. Скилы, прототип и процесс дизайна (dev/skills/)

- Активный HTML-дизайн — канонический прототип `dev/skills/procoins-html-mockup/prototype/`
  (карточка `prototype` в DSH «Дизайн-студии»). Он обновляется при каждом UI-изменении
  вместе с Compose и сверяется на Testing (§13). Отдельные HTML-прототипы не создаём.
  В Studio он открывается как приложение 420×888 (режим «только приложение»); Web 1440×1000
  остаётся для панели выбора экранов, тем и состояний.

Карта блока — `dev/README-skills.md⟧. Всё перечисленное вне `app/⟧: в APK не попадает,
код приложения не засоряет.

- Скилы проекта (`dev/skills/⟧):
  - `m3-mobile-design⟧ — каноны M3 (48 ролей, типографика, компоненты, иконки, UX,
    генератор схемы `scripts/make-scheme.mjs⟧, fetch-icons);
  - `procoins-design-system⟧ — проектные токены, `AppType⟧, геометрия, компоненты
    `ui/components⟧, актуальный реестр осознанных девиаций (audit §10);
  - `procoins-html-mockup⟧ — кликабельный прототип 1:1 (`prototype/⟧, 16 состояний) и
    скрипты превью;
  - `design-workflow⟧ — процесс (`PROCESS.md⟧ v2, `SKILLS.md⟧), панели процесса.
- Вендоренные скилы compose-ai-tools: `compose-catalog⟧, `compose-design-review⟧,
  `compose-preview⟧, `compose-ui-builder⟧ (копии глобальных `~/.agents/skills/⟧).
- Отчёт о расхождениях: `dev/docs/m3-audit-2026-12-17.md⟧ (девиации от M3 — только из
  реестра §10; бэклог §9).
- Целевой процесс: `dev/docs/m3-design-process-tobe.md⟧ (конвейер 0–8, гейты, DoD).
- Прототип живёт в `dev/skills/procoins-html-mockup/prototype/⟧ — отдельно от кода
  приложения (в репозитории, вне `app/⟧).
- Гейты: `quick-check⟧, тесты, coverage, lint; ATF — `compose-render check a11y⟧; после
  семантических правок без смены пикселей сбросить `build/compose-previews/{data,renders}⟧
  (см. audit §7).