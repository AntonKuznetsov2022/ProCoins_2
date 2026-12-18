# Duplication-check kit — ProCoins 2 (переносимый комплект)

**Источник:** Marathon Karting Manager (Android / Compose / Kotlin).
**В ProCoins 2 гейт — Gradle:** дубли-гейт встроен в `checkRules`, самотест сигнатур —
`checkDuplicationSignatures` (`dev/checks/root-checks.gradle.kts`), один вердикт на Linux и
Windows. Этот каталог — portable-вариант движка (PowerShell/Cursor): в ProCoins он служит
Windows/Cursor fast-path (хук на правку) и остаётся переносимым комплектом для других приложений.

## Состав

```
hooks/lib/common.ps1                  # общие хелперы (repo root, git changed/untracked, фильтр Kotlin)
hooks/scan-ui-duplication.ps1         # движок; сигнатуры заполнены юнитами ProCoins 2
hooks/test-scan-ui-duplication.ps1    # самотест на канонических фикстурах dev/checks/fixtures/ui-duplication
hooks/flag-ui-duplication-on-edit.ps1 # postToolUse-хук Cursor: гоняет сканер на каждой правке .kt
hooks/scan-cpd.ps1                    # portable-аудит PMD CPD; в ProCoins — Gradle-задача cpdAudit
```

Язык сканеров — PowerShell (Windows). Все `.ps1` **только ASCII**: Windows PowerShell читает их
как ANSI, не-ASCII ломает токенизатор. На Linux-машине PowerShell нет (AGENTS.md §2) — там
работает только Gradle-контур.

## Два контура — один вердикт

| Контур | Команды |
|---|---|
| Гейт (канон, Linux + Windows) | `./gradlew checkRules` (включает `checkDuplicationSignatures`), `./gradlew cpdAudit` |
| Fast-path (Windows/Cursor, опционально) | `scan-ui-duplication.ps1 -GitDiff`, `flag-ui-duplication-on-edit.ps1` через `postToolUse` |

**Сигнатуры живут в двух местах и правятся только вместе:**
1. канон — `dev/checks/root-checks.gradle.kts`, `val dupSignatures` (влияет на вердикт гейта);
2. копия — `hooks/scan-ui-duplication.ps1`, `$script:DuplicateSignatures` (тот же id, те же
   регулярки, те же allowlist-пути и причины).

Правка сигнатуры без зелёного `./gradlew checkDuplicationSignatures` (и
`test-scan-ui-duplication.ps1` на Windows) — не готова: самотест проверяет, что у каждой
сигнатуры есть позитивная фикстура, каждая фикстура даёт ровно ожидаемые id, а каждый путь в
`Allow` существует.

## Сигнатуры ProCoins 2

| Id | Kind | Что ловит | Общий юнит |
|---|---|---|---|
| `screen-shell-clone` | fun | `Scaffold` + `topBar =` в одной функции | `AppScreenScaffold` |
| `tab-shell-clone` | fun | `Scaffold` + `WindowInsets(0)` + `consumeWindowInsets` | `MainScaffold` (`AppNav.kt`) |
| `ime-insets-inline` | text | `inner.calculateTop/BottomPadding() + …` | `appContentPadding` / `tabContentPadding` |
| `labeled-field-clone` | fun | `FieldLabel` + `BasicTextField` в одной функции | `AppTextField` |
| `chip-row-clone` | fun | `FilterChip(` в экране | `AppChipRow` |
| `search-field-clone` | fun | иконка `Icons.*.Search` + `BasicTextField` | `AppSearchField` |

Механика полей: `Kind = 'text'` — `Re` по всему файлу без комментариев/импортов (строки и
символьные литералы не трогаются, переносы строк сохраняются); `Kind = 'fun'` — `Require`
(все присутствуют) + `Forbid` (ни одного) в пределах **одной top-level функции**. `Allow` —
путь файла, где общий юнит **определён**, + письменная причина; экран с дополнительным слотом —
не клон, его отличие кодируется в `Forbid`, а не в `Allow`.

## Фикстуры

Канонические фикстуры — `dev/checks/fixtures/ui-duplication/*.kt.txt` (суффикс `.txt` не
даёт Gradle и хуку считать их кодом приложения). Первая строка — ожидание:
`// expect: <id>[,<id>]` или `// expect: none`. Их проверяют оба самотеста (Gradle и `.ps1`).
На каждую сигнатуру: позитивная фикстура с канонической формой клона + легальная форма в
соседней функции — если сканер сработает и на легальной форме, самотест увидит лишний id и упадёт.

## Запуск (ProCoins 2)

```powershell
# гейт: правила + дубли-гейт + самотест сигнатур (Linux и Windows)
./gradlew checkRules
# самотест сигнатур отдельно
./gradlew checkDuplicationSignatures
# копипаст-аудит по токенам (PMD CPD, pmd-dist 7.30.0, кэш в ~/.gradle);
# -PcpdFailOnHits валит сборку для CI; -PcpdSourceDir / -PcpdMinTokens / -PcpdTop / -PcpdExclude
./gradlew cpdAudit
# Windows fast-path (если настроен Cursor с hooks.json):
powershell -NoProfile -ExecutionPolicy Bypass -File dev/tools/duplication-kit/hooks/scan-ui-duplication.ps1 -GitDiff
powershell -NoProfile -ExecutionPolicy Bypass -File dev/tools/duplication-kit/hooks/test-scan-ui-duplication.ps1
```

Код выхода сканера: `0` — чисто, `1` — есть попадания. Строка попадания:

```
path/File.kt:42 - [ime-insets-inline] <сообщение>                     # text-сигнатура, есть номер строки
path/File.kt (fun SomeScreen) - [screen-shell-clone] <сообщение>      # fun-сигнатура
```

## Хук на правку (опционально, Windows/Cursor)

Если `.cursor/hooks.json` пуст или не заведён — добавить (команда от корня репозитория):

```json
{
  "version": 1,
  "hooks": {
    "postToolUse": [
      {
        "command": "powershell -NoProfile -ExecutionPolicy Bypass -File dev/tools/duplication-kit/hooks/flag-ui-duplication-on-edit.ps1",
        "matcher": "Write|StrReplace",
        "timeout": 15
      }
    ]
  }
}
```

Если `postToolUse` уже занят другим хуком — не подключать второй: добавить в существующий
`. (Join-Path $PSScriptRoot "scan-ui-duplication.ps1")` и `$hits += @(Scan-UiDuplicationFiles @($relNorm))`
вместо нового матчера.

Хук на `StrReplace` фильтрует text-попадания по вставленным строкам, а fun-попадания
(`(fun X)`) не фильтрует: правка, завершающая клон каркаса, может быть в любой его строке.

## Как работать с находками (правило трёх)

- 1-е использование — сразу строить в общем слое (`ui/components/`, `ui/sheets/`, `domain/usecase/`), а не внутри экрана.
- 2-е использование — выносить **сейчас**: две реализации = общий компонент, которому не дали имя.
- 3-е использование — запрещено: значит вторую пропустили.
- Вынос идёт **до** подключения нового вызывающего.
- Allowlist ослабляет защиту: причина должна быть реальной структурной разницей («IS the shared shell»), а не «сканер мешал».
- Неизвестные клоны ищут аудитом: `./gradlew cpdAudit` (PMD CPD по токенам). Найденный кластер → вынос по правилу трёх; если это копия уже существующего общего юнита → новая сигнатура + фикстура (в обоих контурах).

## Ограничения

- Сканер ловит только формы, описанные сигнатурами; произвольный копипаст — задача `cpdAudit`.
- `.ps1` на Linux-машине не запускаются (PowerShell нет): проверяются на Windows; вердикт гейта от них не зависит.
- `Test-IsProdKotlin` считает production-кодом файлы с `/src/main/` (любой модуль) или `app/src/main/`; для других структур модулей править одну функцию в `lib/common.ps1`.
- `scan-cpd.ps1` остаётся portable-вариантом (скачивает PMD в `%LOCALAPPDATA%\pmd`); в ProCoins его заменяет `./gradlew cpdAudit`.
