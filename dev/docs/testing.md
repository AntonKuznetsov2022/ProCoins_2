# Стенд автотестов

Обвязка JVM-тестов, вынесенная из `AGENTS.md` §14. Обязанность писать тесты на новую
доработку и пороги покрытия остаются в §10 и §14. Расхождение с кодом чинится тем же
change-set'ом, что и правило в `AGENTS.md`.

## Что чем покрывается

| Слой | Что покрывается | Где и чем |
|---|---|---|
| `domain` | use case, модели, мапперы, протокол, парсеры | JUnit4, фейки, `StandardTestDispatcher` |
| Логика UI | ViewModel (`handleEvent`, состояния, эффекты), read-модели, форматтеры, layout-хелперы | JUnit4 без Android UI |
| Compose | экраны и компоненты: ветви `UiState`, основные действия и ввод, тексты из `strings.xml`, `contentDescription` | Compose UI Test на JVM через Robolectric: `createComposeRule()` (v2, `ComposeTestBase`), прямые state+лямбды `*Content` или фейковый `LocalContainer`, `@Config(sdk = [35])` |
| `data` | DAO/Room и миграции, репозитории, синхронизация, CSV | in-memory Room + Robolectric 4.18.1, фейковый HTTP (`ProCoinsRemote`), DataStore на временном файле |

Тесты — только JVM в `app/src/test`. `androidTest` не заводится.

Тесты пишутся на новое и изменённое поведение: счастливый путь, ошибки, пустые и граничные
состояния, сохранение скрытых полей протокола (`AGENTS.md` §7). Проверка приватных деталей
и снимки не заменяют поведенческие тесты. Фейки и фабрики переиспользуются
(`domain/Fixtures.kt`).

Compose-тесты проверяют поведение, а не пиксель. Insets, системные бары, шрифты и fontScale,
реальные анимации, камера/QR и биометрия остаются ручным прогоном на устройстве
(`dev/DEVICE.md`) со скриншотами.

## Стенд

Robolectric 4.18.1, Compose UI Test из BOM 2026.09.00, `androidx.test:core 1.7.0`,
`androidx.test.ext:junit 1.3.0`, Espresso 3.7.0 (пин: младше 3.7.0 падает на compileSdk 37),
`ui-test-manifest` в `debugImplementation`, `isIncludeAndroidResources = true`. SDK 35
(`@Config(sdk = [35])`), JDK 17.

Общая обвязка — `ui/ComposeTestSupport.kt` (тема, экран телефона, строки из `strings.xml`) и
`ui/UiTestFixtures.kt` (фейковые контейнер, репозитории и строки). Экраны тестируются через
`*Content(state, onEvent)`. `AppRoot` — через `CompositionLocalProvider(LocalContainer provides fake)`
(`AppContainer` открыт для переопределения). Новые UI-задачи без Compose-тестов не считаются
протестированными.

Версии тестовых инструментов фиксируются в `gradle/libs.versions.toml`. Robolectric не должен
требовать JDK выше проектного.

В Compose 1.12 `createComposeRule()` из `junit4` помечен deprecated, а `allWarningsAsErrors`
роняет тест-компиляцию: в тестах импортируется v2 —
`androidx.compose.ui.test.junit4.v2.createComposeRule` (ловушка 15 в `AGENTS.md` §11).

Robolectric по умолчанию в LEGACY-режиме рисует заглушки Bitmap, и `procoins_icons.webp`
отдаёт нулевой размер — `BitmapPainter` падает в шторке счёта. Тестам с этой иконкой нужен
`@GraphicsMode(GraphicsMode.Mode.NATIVE)` (ловушка 16).

## JaCoCo

Покрытие — JaCoCo 0.8.16, JVM-тесты `debug` (`enableUnitTestCoverage`). Отчёт:
`:app:createDebugUnitTestCoverageReport` (запускает `testDebugUnitTest`, HTML/XML в
`app/build/reports/coverage/test/debug`). Гейт — `:app:checkCoverage`, пороги в `AGENTS.md` §10.

Robolectric загружает классы своим загрузчиком без SourceFile, поэтому в `app/build.gradle.kts`
тестовым задачам JaCoCo включён `includeNoLocationClasses` — без него data-тесты дают 0 %
в отчёте.

Общий процент по всему приложению — ориентир, а не гейт: его размывают константы темы,
сгенерированные Compose-лямбды и непокрытые UI-пакеты. Порядок слоёв `domain` → `ui` → `data`.
Из UI-метрики исключены пакет `ui/theme` и сгенерированные Compose-лямбды
(`ComposableSingletons*`, методы с `lambda` в имени). `domain`/`data` считаются по
line-счётчикам пакетов из `report.xml`. Падение ниже любого порога — ошибка сборки. Факт выше
порога больше чем на 1 п.п. — тоже ошибка: `:app:checkCoverage` требует поднять порог в
`AGENTS.md` §10 и показывает оба числа (главный — §10, копия — в `dev/checks/app-checks.gradle.kts`).
Границы и формат сообщения проверяет `:app:checkCoverageSelfTest` (входит в `:app:checkCoverage`).
При росте покрытия порог поднимается вместе с тестами тем же change-set'ом. Всегда обязательны
зелёный `:app:testDebugUnitTest` с 0 skipped и отсутствие регрессии покрытия по изменённым слоям.

## Комментарий на этапе Testing

Какие сценарии и сколько тестов добавлено. Результат `:app:testDebugUnitTest`
(passed / failed / skipped). Результат `:app:createDebugUnitTestCoverageReport` и покрытие
строк по слоям и затронутым пакетам до и после (из `report.xml`). Ручная проверка устройства —
если менялись вёрстка, insets или нативное поведение.
