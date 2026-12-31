# Хуки DSH — правила на правке и перед «готово»

Конфиг: `.dsh/hooks.json` (формат Claude Code). Профиль `web` читает его один раз
при старте (`configPath` + `projectDir` в `~/.dsh/profiles/web/cordis.patch.yml`):
после смены конфига нужен перезапуск DSH.

| Событие | Скрипт | Что делает |
|---|---|---|
| `PostToolUse` (`write`, `edit`, `apply_patch`, `str_replace_editor`) | `flag-ui-duplication-on-edit.py` | `checkRules -PrulesPath` на правленном `.kt`; попадание — `additionalContext`, правка не откатывается. Ставит флаг `need_check` для Stop. Файл вне этого репозитория пропускается. |
| `Stop` | `flag-stop-quick-check.py` | Если была правка кода — `dev/tools/quick-check.sh`. Красный контур блокирует остановку (ещё один ход модели), не больше двух раз за сессию. |

Движок правил — Gradle (`checkRules`, таблица `dev/checks/ui-duplication-signatures.json`).
На Linux PowerShell нет. Windows: `flag-ui-duplication-on-edit.ps1` (`gradlew.bat checkRules
-PrulesPath`) и `scan-ui-duplication.ps1` (`gradlew.bat scanUiDuplication`) — тонкие обёртки,
своих регулярок нет (§2). Аудит копипаста — `./gradlew cpdAudit`, не отдельный скрипт.

Фикстуры: `dev/checks/fixtures/rules/`, `dev/checks/fixtures/ui-duplication/`.

| Где | Команда |
|---|---|
| Linux, все правила | `./gradlew checkRules` / `dev/tools/check-rules.sh` |
| Linux, один файл | `dev/tools/check-rules.sh --path app/src/main/java/.../Foo.kt` |
| Linux, только дубли UI | `dev/tools/scan-ui-duplication.sh` |
| Гейт вместе с компиляцией | `dev/tools/quick-check.sh` |
| Windows, дубли UI | `powershell -NoProfile -ExecutionPolicy Bypass -File .dsh/hooks/scan-ui-duplication.ps1 -All` |
| Самотест сигнатур | `./gradlew checkDuplicationSignatures` |

Сканеров `scan-dead-code`, `scan-bloat`, `scan-dead-checks`, `scan-banned-ui`, `scan-anti-jank`
в комплекте нет. Их роль: `deadCodeAudit`, `deadChecks`, `cpdAudit` и запреты внутри `checkRules`.
