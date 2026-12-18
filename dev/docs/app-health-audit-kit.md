# App Health Audit Kit — portable transfer pack

**Source:** Marathon Karting Manager (Android / Compose / Room / Kotlin)  
**Purpose:** one file to hand to another Android app so an agent/human can recreate the same “dead / hand-rolled / holes” audit loop.

> **ProCoins 2:** этот контур уже реализован нативно (Gradle) — карта «раздел kit → где живёт» в конце файла.  
**Language of scanners:** PowerShell (Windows). Messages in `.ps1` must stay **ASCII-only** (Windows PS reads scripts as ANSI).

Three themes are **never mixed in one change-set**:
1. **Deletion** (dead code / tokens / resources)
2. **Speed** (perf / anti-jank)
3. **Coverage** (tests / JaCoCo gaps)

Scanners only print **candidates**. Deletion needs proof (two independent signals + false-positive check).

---

## 0. What is on disk

Playbooks `.mdc` were not in the transfer pack. The method is the sections of this file.
`scan-dead-code.ps1`, `scan-bloat.ps1`, `scan-dead-checks.ps1`, `scan-banned-ui.ps1` and
`scan-anti-jank.ps1` were not in the pack either. Do not recreate them and do not look for a
`.cursor/` tree. Their job in this repo is the Gradle tasks in the map at the end.

```
.dsh/hooks/lib/common.ps1                  # shared helpers; three levels below the repo root
.dsh/hooks/scan-ui-duplication.ps1         # structural copies; the only signature table is the JSON below
.dsh/hooks/flag-ui-duplication-on-edit.py  # DSH/Linux: Gradle checkRules -PrulesPath
.dsh/hooks/flag-ui-duplication-on-edit.ps1 # same gate for Windows (duplication only)
.dsh/hooks/flag-stop-quick-check.py        # DSH Stop: quick-check before «готово»
.dsh/hooks/test-scan-ui-duplication.ps1
.dsh/hooks.json                            # DSH PostToolUse + Stop
dev/checks/ui-duplication-signatures.json  # the only copy of the duplication regexes
```

The hook returns `additionalContext` and does not reject the edit. A path outside this
repository is ignored, because the web profile loads one config for the whole process.

### C. Gradle R8 audit signal (required for strong dead-code proof)

In the app module `build.gradle.kts`, support `-PdeadCodeAudit` on a **minified** build type (here: `Benchmark`):

```kotlin
val deadCodeAudit = providers.gradleProperty("deadCodeAudit").isPresent
val auditUsageFile = layout.buildDirectory.file("outputs/mapping/<minifyVariant>/usage-audit.txt")

androidComponents {
    // or buildTypes { getByName("<minifyVariant>") { … } }
}
// Idea: when -PdeadCodeAudit is set, append R8 rules:
 //   -printusage <absolute-path-to-usage-audit.txt>
 //   -dontoptimize
 // Do NOT use the default AGP usage.txt (with optimize on) as a deletion signal —
 // it also lists inlined/merged members.
```

Replace `<minifyVariant>` with the target app’s release-like type (`release`, `benchmark`, …).

---

## 1. One-shot “holes” recipe (placeholders)

```powershell
# From the new app's repo root. Create .tmpdb once.
New-Item -ItemType Directory -Force -Path .tmpdb | Out-Null

# 1) R8 unreachable report (strong signal; needs minify + -PdeadCodeAudit)
.\gradlew.bat :<module>:assemble<MinifyVariant> -PdeadCodeAudit

# 2) Fresh compiler "never used" lines (UP-TO-DATE prints nothing)
.\gradlew.bat :<module>:compile<DebugVariant>Kotlin --rerun --console=plain *> .tmpdb\compile.log

# 3) Dead-code candidates. There is no scan-dead-code.ps1 here.
./gradlew deadCodeAudit

# 4) Lint unused resources (one variant; full :lint is slow)
.\gradlew.bat :<module>:lint<DebugVariant>

# 5) Bloat + clones. There is no scan-bloat.ps1 here.
./gradlew cpdAudit

# 6) Dead / tautological checks (candidates — read context before delete)
./gradlew deadChecks

# 7) Restore optimized minify APK before any perf work
.\gradlew.bat :<module>:assemble<MinifyVariant>

# 8) Regression shield
.\gradlew.bat :<module>:<unitTestTask>
# Optional JaCoCo / instrumented — fill from dev/AGENTS.md §2 and §14
```

Edit-time (if hooks wired):

```text
dev/tools/scan-ui-duplication.sh --git-diff
./gradlew checkRules
```

`scan-banned-ui.ps1` and `scan-anti-jank.ps1` are not in this repo. Those bans are `checkRules`.
The edit hook is `.dsh/hooks.json` (`PostToolUse`, tools `write` / `edit` / `apply_patch`).

---

## 2. Dead code audit (method)

### Hard rules
1. Deletion is its **own** change-set (no feature/perf in the same diff).
2. Every deletion needs **two** independent non-usage signals + false-positive check.
3. Do not delete symbols that may be reached via generated/reflective callers (Room, serialization, Manifest, `@Preview`, `getIdentifier`).
4. Feature removal = full stack: UI → VM → UseCase → Repo → DAO → Entity (+ Migration) → mapper → strings/dimens/type tokens → tests → BRD.
5. No `@Suppress("unused")` / keep-rules to silence findings.
6. Test-only API → `@VisibleForTesting` + reason, or delete and move convenience into test fixtures.

### Phase 0 — Inventory table (show before any delete)

| Symbol / resource | Kind | Declared in | Referenced from | Tool signal | Verdict | Action |

### Scanner sections (`scan-dead-code.ps1`)
| Section | Meaning |
|---|---|
| `UNREFERENCED` | Name only appears at declaration in main |
| `TEST-ONLY` | Only tests/androidTest reference it |
| `PREVIEW-ONLY` | Only `@Preview` bodies |
| `TEST-SEAM` | `CompositionLocal` provided only from tests |
| `DEAD-API` | DAO / repository member with no caller (receiver-aware) |
| `R8` | Removed under `-PdeadCodeAudit` (`-dontoptimize`) |
| `COMPILER` | “never used” from compile log |
| `RES-UNUSED` / `RES-TEST-ONLY` | Exact `R.<type>.<name>` / `@<type>/<name>` absent |

Name counting cannot split overloads / same-named members → a clean `UNREFERENCED` alone is **not** proof. Prefer R8 + `rg` + Lint.

### False positives (never bulk-delete)
- Room `@Dao` / `@Entity` / `@TypeConverter`
- kotlinx.serialization properties
- `@Preview` + preview fixtures
- Manifest / Application / receivers / services
- Documented test seams (`@VisibleForTesting` + KDoc)
- String aliases kept as `@string/other` on purpose
- R8 noise: `const val` (inlined), enum `getEntries()`, `*Kt` inline facades, write-only getters still used by `equals`/`copy`
- Delegation `Repo.foo() = dao.foo()` keeps DAO alive but does **not** prove `Repo.foo` has a caller

### Token debt
Removing a usage means remove: resource/token **and** map row **and** design-token artifact entry.  
`RES-UNUSED` + zero Kotlin refs to `AppType.*` / dimen names → dead token.

### Delete & verify
Leaf-first; Room → Migration (never destructive fallback in production); re-run unit tests + Lint; update BRD / known-issues if leftover of a bugfix.

### Report must include
Was/became counts; kept-but-suspicious with reasons; **Not covered** (every Phase 0 signal not run — an omitted section must not look “clean”).

---

## 3. Bloat audit (method)

`scan-bloat.ps1` is not in this repo. File length over 1000 lines is `checkRules`.
Clone clusters are `./gradlew cpdAudit`.

| Section | Accuracy | Caveat |
|---|---|---|
| File sizes | exact | — |
| Function length | approximate | brace count ignores string braces |
| Clone clusters | heuristic | window of normalized lines; hit = candidate |
| Duplicate string values | exact | same word may mean different UI roles |

**Triage order (effect / risk):**
1. Clone clusters with a **third** caller (rule of three already broken)
2. Duplicated factories / DI glue
3. Giant files with >1 responsibility (signal ≈ >600 lines **and** multiple reasons to change)

Unused resources ≠ this playbook → dead-code audit.

**One-shot rule:** every cluster found → add a signature to `dev/checks/ui-duplication-signatures.json` so the next edit catches it live. Do not keep a second copy of the regex in a script.

---

## 4. Stdlib-first & dead checks (hand-rolled code)

### Order before writing anything
1. Kotlin stdlib / `kotlin.time`
2. JDK available at minSdk
3. Already in `gradle/libs.versions.toml`
4. Already in repo shared layers (`ui/components`, usecases, mappers, dialogs, JSON helpers)
5. Only then hand-roll — one-line justification

### Named smells → replacements (abbrev.)
| Smell | Prefer |
|---|---|
| manual `for` + accumulator | `sumOf` / `fold` / `maxOfOrNull` / … |
| `StringBuilder` + separators | `joinToString` |
| ms arithmetic / stopwatch | `Duration` / `TimeSource.Monotonic` |
| own debounce/retry/poll | `Flow.debounce` / `retryWhen` / `stateIn(WhileSubscribed(5_000))` |
| own JSON/HTTP/DB glue | serialization / HTTP client / Room |
| field-by-field map ×3 | one mapper in `data/mapper/` |

### Dead checks (delete only if zero behavior change)
| Pattern | Delete when | Keep when |
|---|---|---|
| `if (c.isEmpty()) return emptyList()` before pure `map`/`filter`/… | transforms already yield empty | skips I/O / heavy CPU |
| `x != null` / `requireNotNull` / `.orEmpty()` | type already non-null | nullable / Java boundary |
| same validation in VM + UseCase + Repo | duplicate below single domain entry | UI pre-check only |

`scan-dead-checks.ps1` is not in this repo. Candidates are `./gradlew deadChecks`.

**Do not** hard-ban these in edit hooks — too many legitimate short-circuits.

### Grep self-check (examples)
```
rg "for \(.* in .*\) \{" --type kotlin -g '!*Test.kt'
rg "System\.(nano|current)Time" --type kotlin
rg "while \(true\)|while \(isActive\)|Job\? = null" --type kotlin
rg "String\.format\([^)]*\"%d\"" --type kotlin
rg "\d+L? \* 60L? \* (60L? \* )?1_?000L?" --type kotlin
rg "delay\(\d" --type kotlin
rg "if\s*\([^)]*\.isEmpty\(\)\s*\)\s*return\s+empty(List|Map|Set)\(\)" --type kotlin
```
Hit ≠ bug; hit must be **justified**. Report which files were read in full vs grepped only.

---

## 5. Duplication gate (structural copies)

### Rule of three
- **1st use** → build in the shared layer (`ui/components`, sheets, usecase, mapper)
- **2nd use** → extract **now** (two copies = unnamed shared unit)
- **3rd use** → forbidden (the 2nd extract was missed)

Extract **before** wiring the new caller.

### Clone units to teach the new app’s scanner
Replace Marathon-specific names with this app’s shared units, then encode them in `dev/checks/ui-duplication-signatures.json`:

1. Screen shell (Scaffold + top bar + snackbar host + content insets)
2. Screen prelude (BackHandler → DI → VM factory → collect → snackbar effects)
3. Content insets chain (`fillMaxSize` + innerPadding + IME exclude → padding helper)
4. Label + field slot
5. Any leaf already marked “single implementation” in the component map

Task phrasing «сделай как `<экран>`» / “mirror `<screen>`” names a **reuse target** — read what that screen *calls*, not how it *looks*.

Allowlist entries need a structural reason (“IS the shared shell”, “has bottomBar”), never “scanner was annoying”.

---

## 6. Coverage / “holes” in behavior

Separate change-set from deletion/perf.

1. Inventory tests in `test` + `androidTest` and what they cover  
2. List public UseCases, key VMs, DAO/Repo APIs, screen `Content` composables  
3. Gap matrix:

| AC/EC id | Behavior | Layer | Existing test? | P0/P1/P2 | Action |

4. Run unit tests; instrumented if a device exists  
5. **Show matrix before writing tests**  
6. P0 = Must-Have / EC from the new app’s acceptance BRD (replace the source app’s list)  
7. Pyramid ~ Unit 70% / Room+UseCase 20% / Compose smoke 10%  
8. Do not “fix” product bugs inside a coverage task — `@Ignore("BUG: …")` or report them

---

## 7. Edit-time bans (optional but high leverage)

The edit hook is `.dsh/hooks.json`: `PostToolUse` on `write`, `edit` and `apply_patch` runs `flag-ui-duplication-on-edit.py`. It scans the edited `.kt` and returns `additionalContext`. It does not block the tool.

Typical `scan-banned-ui` / `scan-anti-jank` families (adapt paths/allowlists):
- inline `fontSize` / `FontWeight` / `FontFamily` / `Color(0x…)` / `Text("literal")`
- `collectAsState()` → prefer `collectAsStateWithLifecycle()`
- `NavController` inside feature screens
- `!!`, `Thread.sleep`, `runBlocking`, `GlobalScope`, `SharingStarted.Eagerly`
- `observeX().first()` for one-shot DB reads
- `fallbackToDestructiveMigration(`
- high-frequency clock / `nowMs` in `UiState` / screen root / LazyColumn parent

Keep allowlists tiny; each entry must name the **mechanism**, not convenience.

---

## 8. Adaptation checklist (new app)

- [x] Hooks live in `.dsh/hooks/` (three levels below the repo root). There is no `.cursor/hooks`
- [x] Duplication signatures are `dev/checks/ui-duplication-signatures.json`, not a second table in the script
- [x] `-PdeadCodeAudit` is `:app:deadCodeAuditMarker`; the report is read by `deadCodeAudit`
- [x] Edit hook is `.dsh/hooks.json` (DSH `PostToolUse`)
- [x] Unit tests are `./gradlew :app:testDebugUnitTest`
- [ ] First run of a deletion audit: inventory table only — no deletes until two signals per row  

---

## 9. Agent operating contract (paste into the new app’s AGENTS.md / rules)

```
When asked to clean unused / hand-rolled code or audit holes:
1. Run the one-shot recipe (section 1); do not invent ad-hoc scanners under .tmpdb.
2. Show the inventory / gap matrix BEFORE edits.
3. One theme per change-set: delete OR speed OR coverage.
4. Every deletion: two signals + false-positive list; no Suppress/keep-rules.
5. Clones: extract on 2nd use; forbid 3rd; extend scan-ui-duplication signatures.
6. Dead-check hits are candidates — keep I/O short-circuits.
7. Report "Not covered" for every skipped signal.
```

---

## 10. Files that exist

```
.dsh/hooks.json
.dsh/hooks/lib/common.ps1
.dsh/hooks/scan-ui-duplication.ps1
.dsh/hooks/flag-ui-duplication-on-edit.py
.dsh/hooks/flag-ui-duplication-on-edit.ps1
.dsh/hooks/flag-stop-quick-check.py
.dsh/hooks/test-scan-ui-duplication.ps1
dev/checks/ui-duplication-signatures.json
dev/checks/root-checks.gradle.kts    # checkRules, deadCodeAudit, deadChecks, cpdAudit, scanUiDuplication
dev/checks/app-checks.gradle.kts     # deadCodeAuditMarker
dev/tools/scan-ui-duplication.sh
```

This file is the method. The implementations are the files above. There is no `.cursor/` tree and no `.mdc` playbook to copy.

---

## ProCoins 2: карта на существующие механизмы

Этот файл — метод + опись для переноса в другое приложение. В переданном комплекте были
только этот манифест и `duplication-kit`. Сканеров `scan-dead-code`, `scan-bloat`,
`scan-dead-checks`, `scan-banned-ui`, `scan-anti-jank` и плейбуков `.mdc` в комплекте не было,
в репозиторий они не копировались. Ниже — чем их роль закрыта здесь. Сигнатуры дублей живут
в одном файле, скрипты комплекта — в `.dsh/hooks/` (три уровня до корня, как требует `Get-RepoRoot`).

| Раздел kit | Где в ProCoins 2 |
|---|---|
| 1. One-shot recipe | `./gradlew deadCodeAudit deadChecks` + `./gradlew cpdAudit` + `:app:deadCodeAuditMarker -PdeadCodeAudit` |
| 2. Dead code audit | Gradle-задача `deadCodeAudit` (`dev/checks/root-checks.gradle.kts`): секции UNREFERENCED / TEST-ONLY / PREVIEW-ONLY / TEST-SEAM / DEAD-API / R8 / RES-UNUSED / RES-TEST-ONLY; правила §2 — `dev/AGENTS.md` §9 |
| C. R8 audit signal | `:app:deadCodeAuditMarker -PdeadCodeAudit` (`dev/checks/app-checks.gradle.kts`); аудиторская сборка проверяется маркером в `deadCodeAudit` |
| 3. Bloat audit | файл длиннее 1000 строк — `checkRules`; кластеры клонов — `cpdAudit` (PMD CPD); длина функций — ревью |
| 4. Stdlib-first & dead checks | `deadChecks` (кандидаты); порядок выбора реализации — ревью по `dev/AGENTS.md` §5–§9 |
| 5. Duplication gate | таблица `dev/checks/ui-duplication-signatures.json`; гейт `checkRules` / `scanUiDuplication`; самотест `checkDuplicationSignatures` (фикстуры `dev/checks/fixtures/ui-duplication`); скрипты `.dsh/hooks/`; на Linux `dev/tools/scan-ui-duplication.sh`; хук `.dsh/hooks.json` (DSH, PostToolUse + Stop) |
| 6. Coverage holes | gap-matrix на этапе Testing (§13), пороги `:app:checkCoverage` по слоям (§14) |
| 7. Edit-time bans | `checkRules`: hex-`Color`, `fontSize`/`FontWeight`/`FontFamily`, `.dp`, `Text("…")`, `GlobalScope`/`runBlocking`/`collectAsState()`, `TODO`/`FIXME`/`HACK`, `LiveData`/`findViewById`, `catch (Exception)`, `!!`/`SharingStarted.Eagerly`/`Thread.sleep`; самотест `checkRulesSelfTest` (фикстуры `dev/checks/fixtures/rules`); хук на правку `.kt` — `.dsh/hooks.json` → `checkRules -PrulesPath` |
| 8. Adaptation checklist | выполнено — карта выше и `dev/AGENTS.md` §2 |
| 9. Operating contract | `dev/AGENTS.md` §5–§10 (темы change-set, правило трёх, гейты) |

Разделение тем «deletion / speed / coverage» на отдельные change-set'ы — `dev/AGENTS.md` §9.
Остальное из kit, что не перечислено выше, остаётся методом ревью, а не механикой.

