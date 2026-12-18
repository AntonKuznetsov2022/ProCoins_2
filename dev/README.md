# dev — правила, документация, дизайн и проверки ProCoins 2

Здесь собрано всё, что не входит в APK и не является исходниками приложения.
В корне проекта остались только Android-модули (`app/`, `baselineprofile/`), Gradle-файлы
и обёртки. Раньше эти материалы лежали в корне: `.agents/`, `.dsh/`, `docs/`, `design/`,
`device-shots/`, `AGENTS.md`, `APK.md`, `app/brd-*.md`.

## Карта

| Путь | Назначение | Влияет на сборку APK |
|---|---|---|
| `AGENTS.md` | правила проекта (перенесены из корня) | нет |
| `APK.md` | сборка и отдача APK, baseline-профиль | нет |
| `brd/` | BRD-документы (перенесены из `app/brd-*.md`) | нет |
| `docs/` | аудит M3, TO-BE процесс, переносимый аудит-кит (с картой на ProCoins), демо-материалы | нет |
| `design/` | изображения модели экранов | нет |
| `device-shots/` | скриншоты с реального устройства | нет |
| `skills/` | скилы агентов, дизайн-система, HTML-прототип | нет |
| `tools/` | обёртки проверок и отдачи APK, duplication-kit (portable-кит дублей UI) | нет |
| `checks/` | Gradle-задачи проверок (правила, дубли-гейт + самотест сигнатур, CPD-аудит, аудит мёртвого кода) и ProGuard-правила аудита | да, только конфигурация сборки |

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
dev/tools/quick-check.sh             # правила + ресурсы + компиляция (Linux/macOS)
dev/tools/quick-check.sh --tests "ru.procoins.reborn.domain.model.LedgerMathTest"
./gradlew deadCodeAudit deadChecks   # аудит мёртвого кода и мёртвых проверок (кандидаты)
./gradlew cpdAudit                   # аудит копипаста по токенам, PMD CPD (кандидаты)
./gradlew :app:checkCoverage         # line-покрытие по слоям
dev/tools/apk-drop.sh                # сборка и раздача APK по tailnet
```

В Windows те же обёртки лежат в `dev\tools\` (`.ps1`), например
`.\dev\tools\quick-check.ps1 -Tests "ru.procoins.reborn.domain.model.LedgerMathTest"`.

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
