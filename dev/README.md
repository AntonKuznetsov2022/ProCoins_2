# dev — правила, документация, дизайн и проверки GoPinkMoney

Здесь собрано всё, что не входит в APK и не является исходниками приложения.
В корне проекта остались только Android-модули (`app/`, `baselineprofile/`), Gradle-файлы
и обёртки. Раньше эти материалы лежали в корне: `.agents/`, `.dsh/`, `docs/`, `design/`,
`device-shots/`, `AGENTS.md`, `APK.md`, `app/brd-*.md`.

## Карта

| Путь | Назначение | Влияет на сборку APK |
|---|---|---|
| `AGENTS.md` | правила проекта (перенесены из корня); спецификации каркаса и палитры — в скиле `procoins-design-system` | нет |
| `APK.md` | сборка и отдача APK, baseline-профиль | нет |
| `DEVICE.md` | установка на телефон, debug-сессия, эмулятор (вынесено из `AGENTS.md` §2) | нет |
| `VIKUNJA.md` | процесс доски Task Agent (вынесено из `AGENTS.md` §13) | нет |
| `brd/` | BRD-документы (перенесены из `app/brd-*.md`) | нет |
| `docs/` | аудит M3, TO-BE процесс, миграции Room, стенд тестов, переносимый аудит-кит, демо-материалы | нет |
| `design/` | изображения модели экранов | нет |
| `device-shots/` | скриншоты с реального устройства | нет |
| `skills/` | скилы агентов, дизайн-система, HTML-прототип | нет |
| `tools/` | обёртки проверок и отдачи APK | нет |
| `checks/` | Gradle-задачи проверок (правила + самотест на фикстурах, дубли-гейт + самотест сигнатур, бюджет change-set, CPD-аудит, аудит мёртвого кода) и ProGuard-правила аудита | да, только конфигурация сборки |

`dev/checks/*.gradle.kts` обязательны для конфигурации Gradle: корневой `build.gradle.kts`
подключает `root-checks.gradle.kts`, а `app/build.gradle.kts` — `app-checks.gradle.kts`.
Без этой папки проект не сконфигурируется. Остальное содержимое `dev/` (документы, дизайн,
скриншоты, скилы, обёртки) на сборку и работу приложения не влияет.

## Точки входа в корне

- `AGENTS.md` — короткий указатель на `dev/AGENTS.md`: его автоматически читают агенты.
- `.dsh/skills` и `.agents/skills` — скрытые симлинки на `dev/skills/`: через них скилы
  автоматически подхватываются агентами (DSH, Codex, Copilot и др.). На Windows для этого
  нужен `git config core.symlinks true` и поддержка симлинков в системе.
- `.github/workflows/ci.yml` — GitHub Actions. GitHub читает workflow только из `.github/`,
  поэтому файл оставлен на месте; он запускает те же Gradle-задачи, что и локальные проверки.

Карта скилов и прототипа — [README-skills.md](README-skills.md).

## Команды (из корня репозитория)

```bash
./gradlew checkRules                 # механические правила проекта
./gradlew checkRulesDoc              # сверка документов правил с кодом (входит в checkRules)
./gradlew checkRules -PrulesPath=app/src/main/java/.../Foo.kt  # один файл
dev/tools/quick-check.sh             # правила + ресурсы + компиляция (Linux/macOS)
dev/tools/quick-check.sh --tests "ru.procoins.reborn.domain.model.LedgerMathTest"
dev/tools/check-contour.sh            # контур проверок по диффу (§10): сам выбирает и запускает; --dry-run — план
./gradlew deadCodeAudit deadChecks   # аудит мёртвого кода и мёртвых проверок (кандидаты; -PdeadCodeFailOnHits / -PdeadChecksFailOnHits — гейт CI)
./gradlew stdlibAudit                # самописное вместо stdlib/JDK (-PstdlibFailOnHits — гейт CI)
./gradlew qualityReport              # отчёт по четырём классам дефектов: build/reports/quality/report.md
./gradlew cpdAudit                   # копипаст по токенам, PMD CPD 7.30.0 (кандидаты; -PcpdFailOnHits — гейт CI)
dev/tools/scan-ui-duplication.sh     # дубли общих UI-юнитов (Linux; таблица — dev/checks/ui-duplication-signatures.json)
dev/tools/install-hooks.sh           # включить гит-хуки (core.hooksPath = dev/githooks)
dev/tools/commit-msg-selftest.sh     # самотест commit-msg-хука
./gradlew :app:checkCoverage         # line-покрытие по слоям
./gradlew checkChangeBudget          # бюджет change-set (AGENTS.md §9)
dev/tools/apk-drop.sh                # сборка и раздача APK по tailnet
```

### Четыре класса дефектов — итог командами

Одной командой: `./gradlew qualityReport` — гоняет гейты ниже, не падает на нарушениях и пишет
`build/reports/quality/report.md` в форме §16 (скил `procoins-quality-report`). Каждый гейт кладёт свои
строки в `build/reports/quality/<задача>.txt`. Гейт — то, что валит CI, остальное — кандидаты на ревью.

| Класс | Команда | Гейт | Кандидаты и ручное |
|---|---|---|---|
| самописное вместо stdlib/JDK | `./gradlew stdlibAudit -PstdlibFailOnHits` | эквивалентные замены (`size == 0`, `filter{}.count()`, `Math.max`, `java.util.Date` …), §9 | замены, не сводимые к шаблону, — ревью |
| лишние проверки | `./gradlew :app:compileDebugKotlin`, `./gradlew deadChecks -PdeadChecksFailOnHits` | компилятор (`allWarningsAsErrors`: лишние `?.`, `!!`, elvis, `is`, cast; флаг сверяет `checkRulesDoc`) и `deadChecks` | дубль валидации по слоям — ревью |
| мёртвый код | `./gradlew deadCodeAudit -PdeadCodeFailOnHits` | объявление без ссылок; ссылки только из тестов без KDoc «test seam» (§9) | поля dto/entity, PREVIEW-ONLY, DEAD-API, ресурсы (Lint `UnusedResources`), R8 (`:app:deadCodeAuditMarker -PdeadCodeAudit`) |
| архитектура | `./gradlew checkRules`, `dev/tools/scan-ui-duplication.sh`, `./gradlew cpdAudit -PcpdFailOnHits` | слои (`domain-import`, `data-imports-ui`, `ui-imports-data`), стек, MVI (`mvi-shape`, `mutable-flow-public`, `statein-policy`, `viewmodel-catch`), новый use case без теста (`checkChangeBudget`), навигация (`navigate-literal`, `banned-nav`), `xml-layout`, дубли общих UI-юнитов (`dup-ui`), CPD | дубль use case'а по смыслу, расчёты в `ui` — ревью |

Фикстуры и самотесты: `dev/checks/fixtures/rules/` (`checkRulesSelfTest`), `dev/checks/fixtures/ui-duplication/`
(`checkDuplicationSignatures`), `dev/checks/fixtures/audit/` (`checkAuditPatternsSelfTest`, входит в `deadChecks`
и `stdlibAudit`), `dev/checks/fixtures/dead-code/` (`checkDeadCodeSelfTest`, входит в `deadCodeAudit`),
`dev/checks/fixtures/schema/` (схема Room, в `checkRulesSelfTest`), `checkChangeBudgetSelfTest`,
`checkQualityReportSelfTest`. Полный `checkRules` тянет все самотесты — это контур правки `dev/checks/**` (§10).

В Windows те же обёртки лежат в `dev\tools\` (`.ps1`), например
`.\dev\tools\quick-check.ps1 -Tests "ru.procoins.reborn.domain.model.LedgerMathTest"`.

## Гит-хуки

Хуки лежат в `dev/githooks/` и подключаются одной командой `dev/tools/install-hooks.sh`
(ставит `git config core.hooksPath dev/githooks`; один раз на клон, путь относительный —
работает и из подкаталогов).

- `commit-msg` — тема коммита обязана содержать номер задачи Vikunja: `<тип>: #<номер> <суть>`,
  например `dev: #271 храповик покрытия`. Без номера коммит отклоняется с примером формата;
  merge-коммиты не проверяются; правило — AGENTS.md §9; обход для владельца —
  `git commit --no-verify`. Проверка — самодостаточный POSIX sh: она обязана быть мгновенной
  на каждый коммит, поэтому не ходит в Gradle (принцип «регулярные выражения живут только
  в Gradle» — про механические правила кода в `checkRules`). Хук отклонит и переписывание
  старых коммитов без номеров (rebase, cherry-pick) — на время такой работы хуки отключают:
  `git config --unset core.hooksPath`.
- `dev/tools/commit-msg-selftest.sh` — самотест хука на реальных коммитах во временном
  репозитории: темы с номером и без, коммит из подкаталога, merge, `--no-verify`.
  Запущен шагом в CI (.github/workflows/ci.yml); на Windows — в Git Bash.

## Что куда переехало

| Было | Стало |
|---|---|
| `.dsh/tools/` | `dev/tools/` |
| `.dsh/skills/`, `.agents/skills/` | `dev/skills/` |
| `.agents/README.md` | `dev/README-skills.md` |
| `AGENTS.md` | `dev/AGENTS.md` (в корне остался указатель) |
| `APK.md` | `dev/APK.md` |
| `docs/` | `dev/docs/` |
| `design/` | `dev/design/` |
| `device-shots/` | `dev/device-shots/` |
| `app/brd-*.md` | `dev/brd/` |
| `app/proguard-dead-code-audit.pro` | `dev/checks/proguard-dead-code-audit.pro` |
| `checkRules`, `deadCodeAudit`, `deadChecks` из корневого `build.gradle.kts` | `dev/checks/root-checks.gradle.kts` |
| `checkCoverage`, `deadCodeAuditMarker` из `app/build.gradle.kts` | `dev/checks/app-checks.gradle.kts` |

## Что удалено как генерируемое

`build/`, `app/build/`, `.gradle/`, `.kotlin/`, `.idea/`, `node_modules/` в скиле M3,
`app/src/release/generated/baselineProfiles/`. Всё это пересоздаётся Gradle и Android Studio:

- `node_modules` — командой `npm install` в `dev/skills/m3-mobile-design/`;
- baseline-профили — задачей `:app:generateBaselineProfile` на подключённом устройстве;
- `local.properties` оставлен на месте: он нужен локальной сборке и не коммитится.
