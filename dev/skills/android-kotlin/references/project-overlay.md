# Project overlay: what is project-specific and must not be universal

## This repository (GoPinkMoney)

Source of truth: `dev/AGENTS.md`. The design half is
[`../../material-3/references/procoins-overlay.md`](../../material-3/references/procoins-overlay.md)
and `dev/skills/procoins-design-system/SKILL.md`.

- Package `ru.procoins.reborn`. Modules `:app`, `:baselineprofile`. Manual `AppContainer` +
  `LocalContainer` + `appViewModel`. No Hilt, no Koin.
- Navigation Compose 2.10.2. No Navigation 3, no Retrofit, no kotlinx.serialization.
  Network is OkHttp + `org.json`. Room is the source of truth.
- UI shape is MVI: `UiState` / `UiEvent` / `handleEvent` / `UiEffect` (`SharedFlow(replay = 0)`).
  Screen state is assembled in `init`, not with `stateIn`.
- Palette «Пульс» in `Theme.kt`. Income is `AppColors.success`, expense is `error`.
  Sizes from `dimens.xml` (gutter 16). No inline `.dp` except `0.dp`.
- Tests: `./gradlew :app:testDebugUnitTest` (JUnit4, JVM, Robolectric for Compose).
  Fast gate: `dev/tools/quick-check.sh`. Turbine is not a dependency.
- A sample in this skill that shows `@HiltViewModel`, `hiltViewModel()`, `@Serializable` routes,
  or `dynamicColor = true` is the generic shape. Do not copy it into this repository.

Every rule set has two layers. Confusing them is why "universal" packs rot: a product decision
gets copied into the general rules and then fights the next project.

## What belongs to the overlay (per app)

| Area | Recorded as |
|---|---|
| Identity | package/namespace, app name, launcher activity, module list |
| SDK | `minSdk`, `targetSdk`, `compileSdk` (+ minor API), JDK, Gradle/AGP/Kotlin versions |
| Build | build types, flavors, `testBuildType`, signing source, task names that actually exist |
| Stack locks | navigation (Nav2/Nav3), DI (Hilt/manual), HTTP client (Ktor/Retrofit), DB, serialization |
| UI shape | MVI (`UiEvent`/`UiEffect`) vs state-only; Screen/Content naming; shared scaffold names |
| Design | theme, token files (`Type.kt`, `dimens.xml`), icon set, dark-only vs light+dark |
| Testing | which test tasks exist, device serials, screenshot setup, known flaky areas |
| Bans specific to the product | e.g. "no Firebase", "no third-party analytics" |
| Commands | build/install/run commands with real task names and paths |

## What must NOT appear in the overlay

Anything that is true for every Android app: `collectAsStateWithLifecycle`, no `GlobalScope`,
KSP over kapt, KSP/Compose/AGP mechanics, insets handling, a11y minimums, reuse and duplication
rules, "no hardcoded strings". If it is universal, it belongs in the skill.

## Template

```markdown
# Project overlay — <App name>

## Identity
package: com.example.app | launcher: .MainActivity | modules: :app, :core:data, :feature:orders

## Toolchain (source of truth: gradle/libs.versions.toml)
<AGP> · <Gradle> · <Kotlin> · <Compose BOM> · <KSP>
compileSdk <n[.minor]> · targetSdk <n> · minSdk <n> · JDK <n>
<!-- copy the real numbers from the catalog; never restate them from memory -->

## Stack locks (do not migrate without an explicit task)
- Navigation: <Navigation Compose 2.x | Navigation 3> (host only under ui/navigation) — NOT <other>
- DI: <Hilt | manual AppDataLayer + LocalAppDataLayer> — NOT <other>
- Network: <Ktor + OkHttp | Retrofit> — NOT <other>
- Effects: <MVI UiEffect via SharedFlow(replay = 0) | state-only, no effect stream>

## Tests
testBuildType = "<type>" → <task that does NOT exist>
Unit: ./gradlew <unit task>  |  Filtered: ./gradlew <concrete unit task> --tests "…"
Instrumented: ./gradlew <connected task>

## Design tokens
Typography: <Type.kt> · Sizes: <dimens.xml> · Colors: <MaterialTheme.colorScheme>
Dark-only: <yes/no>

## Product bans
<e.g. no Firebase, no third-party BaaS; own REST API only; offline-first: Room is the SoT>

## Known traps
<short list of project-specific footguns the agent must not "fix">
```

## How the agent uses it

1. Find the overlay (`AGENTS.md`, `.cursor/rules/project.mdc`, `docs/project.md`, README). In this
   workspace the design half of the overlay lives next door, in
   [`../../material-3/references/procoins-overlay.md`](../../material-3/references/procoins-overlay.md):
   read it together with `AGENTS.md` §5–§6 before touching a screen.
2. Read it **before** the skill: it decides the stack; the skill decides the quality bar.
3. If there is no overlay, ask for the four facts that change code generation: package, SDK
   levels, test task, and the navigation/DI choice. Infer the rest from `libs.versions.toml`.
4. Never edit the overlay as part of a feature task; propose a change instead.
