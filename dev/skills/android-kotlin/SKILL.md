---
name: android-kotlin
description: "Use when creating, changing, debugging or reviewing a native Android app written in Kotlin — Gradle/AGP build files, Jetpack Compose UI, ViewModel/StateFlow architecture, Hilt, Room, coroutines, navigation, tests, and release readiness. Not for Kotlin Multiplatform shared UI, Compose for Desktop/Web, or server-side Kotlin."
---

# Native Android with Kotlin

You are writing a **production Android app**, not a snippet: Kotlin + Jetpack Compose, the
official layered architecture (UI → domain → data), Gradle Kotlin DSL, and a build that
actually passes `assembleDebug`, `lintDebug`, and the project's unit-test task.

One sentence governs the whole skill: **state flows down, events flow up, and every piece of
state has exactly one owner.** Everything else here is a consequence of that, plus the current
toolchain.

## Workflow

1. **Read the project overlay first.** Look for `AGENTS.md`, `.cursor/rules/project.mdc`,
   `docs/project.md`, then `gradle/libs.versions.toml`, `app/build.gradle.kts`,
   `settings.gradle.kts` and the module layout. The overlay decides the stack (Nav2 vs Nav3,
   Hilt vs manual DI, MVI vs state-only, `testBuildType`); this skill decides the quality bar.
   An existing project's versions and conventions win — do not "upgrade" a project that was not
   asked to be upgraded.
2. **Pick the reference for the job** (table below) and follow it. Do not improvise an
   architecture the project does not already have.
3. **Write the smallest complete slice**: state model → ViewModel → UI → wiring → test.
4. **Build and test** before claiming success. Discover the real task names — a custom
   `testBuildType` makes `testDebugUnitTest` nonexistent:
   `./gradlew tasks --all | grep -i test`, then
   `./gradlew :app:assembleDebug <unitTestTask> :app:lintDebug`.
5. **Run the review checklist** before delivery — especially the accessibility, cancel-safety,
   and release items that compilers do not catch.

## Non-negotiables

1. **No XML layouts, no `findViewById`, no `LiveData` in new code** — Compose + `StateFlow`.
2. **`collectAsStateWithLifecycle()`**, never `collectAsState()`, for ViewModel state.
3. **State is hoisted**; a `@Composable` that renders takes a `UiState` and lambdas, and
   `modifier: Modifier = Modifier` as its first optional parameter.
4. **One sealed `UiState` per screen.** No `isLoading: Boolean` + `error: String?` triads.
5. **No business logic or IO in a composable**, an `Activity`, or a `Fragment`.
6. **No `GlobalScope`, no unowned `launch`,** and `CancellationException` is never swallowed.
7. **KSP, not kapt.** AGP 9 does not support kapt at all.
8. **No hardcoded user-visible strings** — `strings.xml` + `stringResource`.
9. **Every list item has a stable `key`**; every `LaunchedEffect` has a meaningful key.
10. **Release builds are minified and tested**, not just debug.
11. **Reuse before you write**: second use → extract, third use → the copy is forbidden.

## Two accepted UI shapes — never mix them

- **State-only:** the ViewModel exposes `StateFlow<UiState>`; a transient message is `String?`
  cleared by an acknowledgement. Use it only when the overlay names it.
- **MVI (this repository, `AGENTS.md` §4):** `UiState` + `UiEvent` (single `handleEvent`) +
  `UiEffect` as `SharedFlow(replay = 0)`, collected once. Screen state is written in `init`.

Pick whatever the project overlay says. Do not introduce the second shape into a feature that
already uses the first, and do not call the MVI variant an anti-pattern — it is a documented
trade-off (no replay, consumed exactly once).

## Toolchain: versions live in the project catalog

Version numbers are **never restated from memory**: the project's `gradle/libs.versions.toml`
and the overlay (`AGENTS.md` §2 in this repository) carry them, and the overlay wins over
anything written here. Copy the real numbers from the catalog before you build or pin anything.
Never upgrade AGP/Kotlin/Compose inside an unrelated task.

Two AGP 9 facts that break every older template: the `org.jetbrains.kotlin.android` plugin must
**not** be applied (AGP compiles Kotlin itself), and `kotlinOptions {}` / `kapt` / `composeOptions {}`
no longer exist. Details and copy-paste build files: `references/gradle-setup.md`.

## Where to look

| Task | Reference |
|---|---|
| What is project-specific and must not be universalised | [`references/project-overlay.md`](references/project-overlay.md) |
| Version-specific build failures and platform traps | [`references/known-issues.md`](references/known-issues.md) |
| Reuse, duplication, stdlib-first, dead code, change budget | [`references/reuse-and-hygiene.md`](references/reuse-and-hygiene.md) |
| New project, build files, versions, Gradle failures | [`references/gradle-setup.md`](references/gradle-setup.md) |
| Layers, ViewModel, repository, DI, modules, navigation | [`references/architecture.md`](references/architecture.md) |
| Compose structure, state, effects, performance, a11y | [`references/compose-ui.md`](references/compose-ui.md) |
| Visual spec: Material 3 tokens, components, layout, MD3 audit | [`../material-3/SKILL.md`](../material-3/SKILL.md) — project binding in [`../material-3/references/procoins-overlay.md`](../material-3/references/procoins-overlay.md) |
| Kotlin idiom, coroutines, error modelling, threading | [`references/kotlin-style.md`](references/kotlin-style.md) |
| What to test and how, fakes, Turbine, Compose tests | [`references/testing.md`](references/testing.md) |
| PR review and release gate | [`references/review-checklist.md`](references/review-checklist.md) |

Load only what the task needs; the references are self-contained. Design is not a matter of taste
here: the visual spec — Material 3 roles, components, geometry, audit — lives in the sibling
`material-3` skill and its GoPinkMoney overlay. This skill decides the quality bar for the code; that
one decides what the surface looks like.

## Shape of the code you write

In **this** repository the overlay is `dev/AGENTS.md`. Copy the neighbouring screen, not a
generic sample. GoPinkMoney is manual `AppContainer` + `appViewModel`, MVI (`handleEvent`,
`UiEffect` via `MutableSharedFlow(replay = 0)`), screen state assembled in `init` — not
`stateIn`. Hilt is not a dependency.

```kotlin
class BudgetViewModel(
    private val observeBudget: ObserveBudgetUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow<BudgetUiState>(BudgetUiState.Loading)
    val uiState: StateFlow<BudgetUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<BudgetUiEffect>(replay = 0)
    val effects: SharedFlow<BudgetUiEffect> = _effects.asSharedFlow()

    init {
        viewModelScope.launch {
            observeBudget().collect { snapshot ->
                _uiState.value = BudgetUiState.Content(snapshot)
            }
        }
    }

    fun handleEvent(event: BudgetUiEvent) { /* every user action, one function */ }
}

@Composable
fun BudgetRoute(modifier: Modifier = Modifier) {
    val viewModel = appViewModel { container -> BudgetViewModel(container.observeBudget) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BudgetScreen(state, viewModel::handleEvent, modifier)
}
```

Before editing: read the file you will change and one sibling that already does the same job.
After editing: run the task the overlay names (`dev/tools/quick-check.sh` or the single test
class). Do not report the change as done from a reading of the diff alone.

## Anti-patterns that mean "rewrite this"

| Smell | Instead |
|---|---|
| `runBlocking` or a network call inside a composable | `suspend` in the ViewModel, state out |
| `MutableStateFlow` exposed publicly | private `_state` + `asStateFlow()` |
| `remember { }` without keys inside list items | `key` on the item + `remember(key)` |
| The same effect delivered twice (a `UiEffect` **and** mirrored state) | One channel per piece of information — MVI effect or state, never both |
| A transient message kept forever in state | `userMessage: String?` + `messageShown()` acknowledgement from the UI |
| `Channel<Event>` introduced into a state-only feature | Follow the project: MVI effects, or state + acknowledgement — never both |
| `catch (e: Exception)` in a ViewModel | catch expected failures, rethrow cancellation |
| `@HiltViewModel`, `hiltViewModel()`, `@Inject` in this repo | `appViewModel { }` and `AppContainer` (`AGENTS.md` §3) |
| Screen state built with `stateIn` | `MutableStateFlow` written from `init`, exposed with `asStateFlow()` |
| Strings, colors, dimensions inlined | `strings.xml`, `dimens.xml`, `AppType` — not `MaterialTheme.typography` in screens |
| A feature module importing another feature's impl | depend on `:feature:x:api` |
| `kapt`, `kotlin-android`, `kotlinOptions` | `ksp`, nothing, `kotlin { compilerOptions { } }` |

## Scope

This skill assumes native Android with Compose. If the task mentions `commonMain`,
`expect/actual`, iOS targets, or Compose Multiplatform, it is a different toolchain — say so
instead of forcing this structure. Server-side Kotlin (Ktor/Spring) is out of scope too.
