# Демо-пример: «Настройки → ошибка загрузки» сквозь процесс

Дата: 17.12.2026. Цель — показать на реальном кейсе из аудита (P1 №4), как работает
блок `dev/skills/` и конвейер: канон → дизайн-система → макет → код → рендер → ATF → сверка.

## Что запущено

- HTML-прототип открыт в дизайн-воркбенче (`preview_page`) и в браузере:
  `dev/skills/procoins-html-mockup/prototype/index.html` — 12 экранов, панель слева
  (экраны, Content/Empty/Error, тема). Вход: `demo@procoins.ru` / `secret`, PIN `1234`.
- Скриншоты примера: `proto-settings-error-light.png`, `proto-settings-error-dark.png`,
  `settings-error-compare.png` (макет ↔ приложение, light/dark).
- Рендеры приложения: `app/build/compose-previews/renders/SettingsErrorPreview_*.png`.

## Шаги примера

0. **Вход (аудит, P1 №4).** До правок: при сбое загрузки Settings оставался в `Loading`
   навсегда (`collect` падал молча). В макете вариант Error уже был.
1. **Канон — `m3-mobile-design`.** Ошибка — не пустота: текст причины + действие
   «Повторить»; состояния loading/empty/error/disabled обязательны (references/ux-canons.md,
   checklist.md); `ErrorState` — единый компонент, свой `Column` в экране не собирать.
2. **Проектная ДС — `procoins-design-system`.** `ui/components/ErrorState.kt`: текст
   `AppType.body` 14/20 на `surface`, `onSurfaceVariant`, отступ 24, кнопка `AppButton`
   (filled, 40/8), `testTag("action_retry")`. Токены — из `Theme.kt`/`dimens.xml`.
3. **Макет — `procoins-html-mockup`.** «Настройки» → вариант Error: тот же `ErrorState`
   (`.state-block`). При сверке нашлось расхождение: в макете были свои тексты ошибок
   («Не удалось загрузить настройки»), в приложении — `AppError` («Нет связи с сервером.
   Проверьте интернет и повторите.»). Тексты Error-вариантов выровнены с `error_network`.
4. **Код.** `SettingsViewModel`: `SettingsUiState.Error(UiText)` + `SettingsUiEvent.Retry`,
   загрузка вынесена в `load()` с `try/catch` (`CancellationException` пробрасывается).
   `SettingsScreen`: ветка `Error → ErrorState(onRetry = Retry)`. Тесты:
   `SettingsViewModelTest` (Error + Retry из Content/после сбоя), `SettingsScreenTest`
   (текст + кнопка → событие Retry).
5. **Демо-добавка (этот прогон).** У Error-состояния не было `@Preview` — добавили
   `SettingsErrorPreview` (Light/Dark) по правилам: строки из `strings.xml` (нет,
   `UiText.Res(R.string.error_network)`), тема `ProCoinsTheme`, превью в файле экрана.
   Рендер: `compose-render render --filter "SettingsErrorPreview"` → 2 PNG.
6. **Проверка — ATF.** `compose-preview check a11y --filter "Settings"` → **0 ERROR**;
   2 WARNING `DuplicateSpeakableTextCheck` у Content-превью — известный бэклог (п. 3
   объяснения аудита, не в этой итерации). Новые Error-превью чистые.
7. **Гейты.** `checkRules` — 0; `testDebugUnitTest` — зелёный; `checkCoverage` — domain
   95.82 %, ui **81.83 %** (порог 81.8), data 93.65 %; `lintDebug` — ок. Превью добавило 3
   непокрытые строки, поэтому добавлены 2 осмысленных теста: `AppFieldBox(singleLine=false)`
   (многострочное поле) и `defaultDestination` (fallback без второго счёта) — покрытие
   вернулось выше порога.
8. **Сверка.** `settings-error-compare.png`: макет и приложение совпадают в обеих темах —
   заголовок `titleLarge` 22/28, текст ошибки, кнопка `filled`, центрирование `ErrorState`.

## Как повторить

    # макет (живой)
    #   открыть dev/skills/procoins-html-mockup/prototype/index.html
    # рендер и ATF
    compose-render render --filter "SettingsErrorPreview"
    compose-preview check a11y --filter "Settings"
    # гейты
    dev/tools/quick-check.sh
    ./gradlew :app:testDebugUnitTest :app:checkCoverage checkRules :app:lintDebug
    # превью макета
    node dev/skills/procoins-html-mockup/scripts/capture-preview.js --out /tmp/shots
    python3 dev/skills/procoins-html-mockup/scripts/make-preview-montage.py --shots /tmp/shots

Напоминание: после семантических правок без изменения пикселей ATF-данные кешируются —
сбросить `app/build/compose-previews/{data,renders}` и прогнать `check a11y` заново.

## Что осталось

- Закоммитить изменение (`SettingsScreen.kt`, 2 теста, `app.js`/README макета, docs).
- Бэклог: дубликаты speakable (4 WARNING + 12 INFO), ATF в CI, easings/fade-through.
