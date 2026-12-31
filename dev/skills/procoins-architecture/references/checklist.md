# Чек-лист гейтов

## До кода

- [ ] Функционал не помещается в существующий экран или блок? Если помещается — расширяем существующий, новый экран не заводим.
- [ ] Пройден поиск по [reuse-map.md](reuse-map.md); выписан список готовых блоков, экранов и use case'ов, которые берём.
- [ ] Новый компонент, use case или экран обоснован: аналога нет. Новый компонент попал в `ui/components` и в [procoins-design-system](../../procoins-design-system/SKILL.md).
- [ ] Строки — в `strings.xml`, размеры — в `dimens.xml`, кегль — `AppType`, текст состояния — `UiText`. Новых инлайновых значений нет.
- [ ] Зависимости — существующие; в `AppContainer` добавлено только то, чего там не было. Hilt, kapt, Navigation 3, Retrofit, kotlinx.serialization, Firebase не добавляются.

## После кода — порядок

1. **Правила.** `./gradlew checkRules` (полный; один файл — `./gradlew checkRules -PrulesPath=<файл>`). 0 нарушений, включая `checkRulesDoc`: ссылки и пути в документах резолвятся.
2. **Точечная проверка.** `dev/tools/quick-check.sh --tests "<Класс>"` — правила, ресурсы, компиляция и указанные тесты. Для нового ViewModel/экрана — соответствующие `*ViewModelTest` / `*ScreenTest`. Затем `./gradlew :app:testDebugUnitTest` — 100 % passed, 0 skipped (AGENTS.md §10).
3. **Сверка с прототипом.** Если UI менялся: обнови [прототип](../../procoins-html-mockup/prototype/) тем же change-set'ом, открой `prototype/index.html`, сравни Light/Dark и состояния (Loading, Error, Empty, Content, disabled) с Compose. Скриншоты и результат — в задачу. Без этой сверки UI-задача в Done не уходит.
4. **Дубли.** `dev/tools/scan-ui-duplication.sh` — гейт: каждый hit чинится. `./gradlew cpdAudit` — кандидаты на копипаст (не гейт без `-PcpdFailOnHits`).
5. **Бюджет.** `./gradlew checkChangeBudget` до коммита; тема коммита — `<тип>: #<номер> <суть>` (AGENTS.md §9).
6. **Полный набор на границе сдачи.** `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleRelease` (если менялись R8, Room, ML Kit или `org.json`), `checkRules`, `checkChangeBudget`, `:app:checkCoverage` — критерии в AGENTS.md §10.

## Ручной прогон на устройстве

Нужен, если менялись вёрстка, insets, системные бары, шрифты, анимации, камера/QR или биометрия. Порядок и команды — `dev/DEVICE.md`. Compose-тесты на JVM это не заменяют.

## Проверка самого шаблона

Копию фрагмента из references положи под `app/src/main/java/ru/procoins/reborn/ui/...`, прогони `./gradlew checkRules -PrulesPath=<файл>`, затем удали пробный файл. Так проверяется, что шаблон не нарушает механические правила (в том числе `viewmodel-catch` для файла `*ViewModel.kt`).
