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

## 0. What to copy from the source repo

### A. Playbooks (method — adapt product names)

| File | Role |
|---|---|
| `.cursor/rules/dead-code-audit.mdc` | Dead code / resources / tokens; feature-removal sweep |
| `.cursor/rules/bloat-audit.mdc` | Oversized files, long functions, clone clusters |
| `.cursor/rules/stdlib-first.mdc` | Ban hand-rolled stdlib/`java.time`/Flow; dead-check table |
| `.cursor/rules/duplication-gate.mdc` | Rule of three; UI structural clones |
| `.cursor/rules/test-coverage-audit.mdc` | Gap matrix vs Must-Have / EC (replace Phase 1 P0 list) |
| `.cursor/rules/resource-dedup.mdc` | Canonical string keys / aliases (optional) |
| `.cursor/rules/00-reuse-guide.mdc` | How to split universal vs product overlays |

### B. Scanners (tooling — copy folder, then rewrite product paths/signatures)

```
.cursor/hooks/lib/common.ps1          # shared helpers — required by every scanner
.cursor/hooks/scan-dead-code.ps1      # unused symbols / RES / R8 / compiler
.cursor/hooks/scan-bloat.ps1          # size + clones + duplicate string values
.cursor/hooks/scan-dead-checks.ps1    # tautological empty/null guards (candidates)
.cursor/hooks/scan-ui-duplication.ps1 # structural copies of shared UI units
.cursor/hooks/scan-banned-ui.ps1      # inline sp/Color/Text("…")/NavController in screens
.cursor/hooks/scan-anti-jank.ps1      # Eagerly, !!, observeX().first(), clocks in UiState, …
.cursor/hooks/flag-banned-on-edit.ps1 # postToolUse: runs banned-ui + anti-jank + ui-duplication
```

Optional wiring: `.cursor/hooks.json` (`postToolUse` → `flag-banned-on-edit.ps1`).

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

# 3) Dead-code candidates
powershell -NoProfile -ExecutionPolicy Bypass -File .cursor/hooks/scan-dead-code.ps1 `
  -CompilerLog .tmpdb\compile.log `
  -R8Report app/build/outputs/mapping/<minifyVariant>/usage-audit.txt

# 4) Lint unused resources (one variant; full :lint is slow)
.\gradlew.bat :<module>:lint<DebugVariant>

# 5) Bloat + clones
powershell -NoProfile -ExecutionPolicy Bypass -File .cursor/hooks/scan-bloat.ps1 -Fuzzy

# 6) Dead / tautological checks (candidates — read context before delete)
powershell -NoProfile -ExecutionPolicy Bypass -File .cursor/hooks/scan-dead-checks.ps1

# 7) Restore optimized minify APK before any perf work
.\gradlew.bat :<module>:assemble<MinifyVariant>

# 8) Regression shield
.\gradlew.bat :<module>:<unitTestTask>
# Optional JaCoCo / instrumented — fill from the new project's project.mdc
```

Edit-time (if hooks wired):

```powershell
powershell -File .cursor/hooks/scan-banned-ui.ps1 -GitDiff
powershell -File .cursor/hooks/scan-anti-jank.ps1 -GitDiff
powershell -File .cursor/hooks/scan-ui-duplication.ps1 -GitDiff
```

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

```powershell
powershell -File .cursor/hooks/scan-bloat.ps1
powershell -File .cursor/hooks/scan-bloat.ps1 -Fuzzy   # renamed locals/literals
powershell -File .cursor/hooks/scan-bloat.ps1 -Json
```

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

**One-shot rule:** every cluster found → add a signature to `scan-ui-duplication.ps1` (or equivalent) so the next edit catches it live.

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

```powershell
powershell -File .cursor/hooks/scan-dead-checks.ps1
powershell -File .cursor/hooks/scan-dead-checks.ps1 -GitDiff
```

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
Replace Marathon-specific names with the target app’s shared units, then encode as signatures in `scan-ui-duplication.ps1`:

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

Wire `postToolUse` → `flag-banned-on-edit.ps1` so every `Write`/`StrReplace` scans the edited lines.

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

- [ ] Copy `.cursor/hooks/lib/common.ps1` + chosen scanners  
- [ ] Rewrite default roots (`app/src`, package paths, minify variant name)  
- [ ] Replace `scan-ui-duplication` signatures with **this** app’s shared components  
- [ ] Replace `scan-anti-jank` / `scan-banned-ui` allowlists  
- [ ] Add `-PdeadCodeAudit` → `-printusage` + `-dontoptimize` on a minify build type  
- [ ] Point `scan-dead-code.ps1 -R8Report` at the new `usage-audit.txt` path  
- [ ] Drop product-only false positives (MaterialSymbols, RaceDash, …); keep Room/serialization/Preview  
- [ ] Fill `test-coverage-audit` Phase 1 P0 from **this** app’s acceptance criteria  
- [ ] Document unit-test Gradle task name (`testDebugUnitTest` vs `test` / `testUiTestUnitTest`, …)  
- [ ] Optionally wire `.cursor/hooks.json`  
- [ ] First run: inventory table only — no deletes until two signals per row  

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

## 10. Source paths (copy these next)

From the Marathon repo root:

```
.cursor/rules/dead-code-audit.mdc
.cursor/rules/bloat-audit.mdc
.cursor/rules/stdlib-first.mdc
.cursor/rules/duplication-gate.mdc
.cursor/rules/test-coverage-audit.mdc
.cursor/rules/resource-dedup.mdc
.cursor/rules/00-reuse-guide.mdc
.cursor/hooks/lib/common.ps1
.cursor/hooks/scan-dead-code.ps1
.cursor/hooks/scan-bloat.ps1
.cursor/hooks/scan-dead-checks.ps1
.cursor/hooks/scan-ui-duplication.ps1
.cursor/hooks/scan-banned-ui.ps1
.cursor/hooks/scan-anti-jank.ps1
.cursor/hooks/flag-banned-on-edit.ps1
.cursor/hooks.json
app/build.gradle.kts          # search: deadCodeAudit / usage-audit / dontoptimize
```

This file is the **method + manifest**. The `.ps1` / `.mdc` files above are the **implementations** to copy alongside it.

---

## ProCoins 2: карта на существующие механизмы

Этот файл — метод + опись для переноса в другое приложение. В ProCoins 2 контур уже
реализован нативно (Gradle, один вердикт на Linux/Windows — `dev/AGENTS.md` §2); ниже карта,
что где живёт, чтобы не заводить вторую реализацию.

| Раздел kit | Где в ProCoins 2 |
|---|---|
| 1. One-shot recipe | `./gradlew deadCodeAudit deadChecks` + `./gradlew cpdAudit` + `:app:deadCodeAuditMarker -PdeadCodeAudit` |
| 2. Dead code audit | Gradle-задача `deadCodeAudit` (`dev/checks/root-checks.gradle.kts`): секции UNREFERENCED / TEST-ONLY / PREVIEW-ONLY / TEST-SEAM / DEAD-API / R8 / RES-UNUSED / RES-TEST-ONLY; правила §2 — `dev/AGENTS.md` §9 |
| C. R8 audit signal | `:app:deadCodeAuditMarker -PdeadCodeAudit` (`dev/checks/app-checks.gradle.kts`); аудиторская сборка проверяется маркером в `deadCodeAudit` |
| 3. Bloat audit | файл длиннее 1000 строк — `checkRules`; кластеры клонов — `cpdAudit` (PMD CPD); длина функций — ревью |
| 4. Stdlib-first & dead checks | `deadChecks` (кандидаты); порядок выбора реализации — ревью по `dev/AGENTS.md` §5–§9 |
| 5. Duplication gate | `checkRules`, секция дубли-гейта: сигнатуры клонов общих юнитов + самотест `checkDuplicationSignatures` (фикстуры `dev/checks/fixtures/ui-duplication`); portable .ps1 — `dev/tools/duplication-kit` |
| 6. Coverage holes | gap-matrix на этапе Testing (§13), пороги `:app:checkCoverage` по слоям (§14) |
| 7. Edit-time bans | `checkRules`: hex-`Color`, `fontSize`/`FontWeight`/`FontFamily`, `.dp`, `Text("…")`, `GlobalScope`/`runBlocking`/`collectAsState()`, `TODO`/`FIXME`/`HACK`, `LiveData`/`findViewById`, `catch (Exception)`, `!!`/`SharingStarted.Eagerly`/`Thread.sleep`; Cursor-хуки — `dev/tools/duplication-kit/hooks` |
| 8. Adaptation checklist | выполнено — карта выше и `dev/AGENTS.md` §2 |
| 9. Operating contract | `dev/AGENTS.md` §5–§10 (темы change-set, правило трёх, гейты) |

Разделение тем «deletion / speed / coverage» на отдельные change-set'ы — `dev/AGENTS.md` §9.
Остальное из kit, что не перечислено выше, остаётся методом ревью, а не механикой.

