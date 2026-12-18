# Review checklist and release gate

Use this as the definition of done. Section 1 is the routine PR pass; section 2 is what a
reviewer who knows Android looks for and a compiler does not catch; section 3 is the release
gate.

## 1. PR checklist (every change)

**Correctness**
- [ ] Compiles: `./gradlew :app:assembleDebug`
- [ ] Unit tests pass — use the project's task, not a guessed one:
      `./gradlew :app:tasks --all | grep -i test` (a custom `testBuildType` means there is no
      `testDebugUnitTest`)
- [ ] Lint has no new errors: `./gradlew :app:lintDebug`
- [ ] New behavior has a test that would fail without the change
- [ ] No `TODO`, commented-out code, or debug logging left behind

**Architecture**
- [ ] Business logic is in a ViewModel/use case, not in a `@Composable`, Activity, or Fragment
- [ ] State has exactly one owner; no duplicated source of truth between ViewModel and composable
- [ ] New dependencies are injected, not constructed inside a class
- [ ] No layer inversion (`data` importing `ui`, `domain` importing `android.*`)

**Compose**
- [ ] State hoisted; screens are stateless and previewable
- [ ] `collectAsStateWithLifecycle()`, not `collectAsState()`
- [ ] `LazyColumn`/`LazyRow` items have a stable `key`
- [ ] `LaunchedEffect` keys are correct (no `Unit` while reading a changing value)
- [ ] `modifier: Modifier = Modifier` accepted and forwarded
- [ ] No heavy allocation or IO in composition

**Resources and access**
- [ ] No hardcoded user-visible strings; all in `strings.xml`
- [ ] Raw values (`Color(0x…)`, `fontSize`, `dp`) appear **only** in the token/theme layer
      (`ui/theme`, `Type.kt`, `dimens.xml`) and nowhere in screens
- [ ] Content descriptions on meaningful icons/images; decorative ones `null`
- [ ] Works in dark theme, RTL, and 200% font scale
- [ ] Touch targets ≥ 48dp

**Kotlin**
- [ ] No `!!`; nullability handled explicitly
- [ ] No `GlobalScope`, no unowned coroutines
- [ ] No `Thread.sleep`, no `SharingStarted.Eagerly`, no `observeX().first()` prefetch
- [ ] Cancellation is not swallowed (`CancellationException` rethrown); no `runCatching` around
      a `suspend` call
- [ ] Exposed collections and state are read-only types
- [ ] No wildcard imports; explicit types and KDoc on public API of library modules
- [ ] No inline `fontSize`/`FontWeight`/`FontFamily` — typography comes from the theme

## 1b. Static gates

Run the gates the project actually has — do not install a new tool inside a feature task, and
do not grow a baseline silently. Treat new violations of an existing gate as blockers.

- **ktlint** (`ktlintCheck`) — formatting only: wildcard imports, import order, filename,
  line length, modifier order, trailing commas.
- **detekt** *if the project has it* (optional, many repos do not) — with type resolution
  (`detektMain`, `detektTest`) the coroutines rules are the valuable ones:
  `GlobalCoroutineUsage`, `SuspendFunSwallowedCancellation`, `InjectDispatcher`,
  `SleepInsteadOfDelay`; plus `UnsafeCallOnNullableType`, `SwallowedException`,
  `TooGenericExceptionCaught`, `IgnoredReturnValue`.
- **Android Lint** (`lint { abortOnError = true; checkDependencies = true }`) —
  `HardcodedText`, `ContentDescription`, `NewApi`, `MissingTranslation`, `StaticFieldLeak`,
  plus the Compose checks: `ModifierParameter`, `ComposableNaming`, `UnrememberedMutableState`,
  `CoroutineCreationDuringComposition`, `StateFlowValueCalledInComposition`,
  `FrequentlyChangedStateReadInComposition`.
- **CI order:** `ktlintCheck detekt lintDebug` → `testDebugUnitTest` → screenshot validation
  (host-side) → managed-device tests on PR/nightly → macrobenchmark nightly.

## 2. What an Android reviewer catches

| Smell | Consequence | Correct approach |
|---|---|---|
| IO on the main thread | Jank, then ANR | `suspend` + injected dispatcher |
| State in a `companion object` / top-level `var` | Leaks, cross-screen contamination | ViewModel/repository |
| `Context` in a singleton | Memory leak | `@ApplicationContext` only |
| `Fragment` + `ViewModel` sharing via `activityViewModels()` for screen state | Stale data on back navigation | Share only genuinely app-wide state |
| `SavedStateHandle` ignored for user input | Input lost on process death | Store draft state there |
| Navigation decided inside the ViewModel | Couples VM to the graph, double-navigates | `onNavigate` lambdas in the screen + `dropUnlessResumed` |
| A one-shot `Channel<Event>` where state would do | Lost events, replay bugs, untestable | `userMessage` in state + acknowledgement |
| `sealed class` with `object` children in a state that carries data | Impossible states | `data class`/`data object` per state |
| `enum` for an open set from the server | Crash on unknown value | `sealed interface` + `Unknown` fallback |
| `runCatching` around suspend calls | Swallows cancellation | `try/catch` + rethrow `CancellationException` |
| `remember` without keys inside a list item | Wrong item state after scroll | `key` + `remember(key)` |
| Broad `catch (e: Exception)` in the ViewModel | Hides bugs, breaks cancellation | Catch the specific expected failures |
| `Log.d` with user data | Privacy/PII leak | Structured logging, no PII |
| Permissions requested at startup | Play policy + UX rejection | Request in context, with rationale |
| `exported=true` without need | Security exposure | `android:exported="false"` unless required |
| Implicit intents with `file://` | `FileUriExposedException`/security | `FileProvider` |
| `allowBackup` left default with secrets | Data exfiltration via adb backup | Explicit backup rules |
| Navigation logic in a composable | Untestable, double-navigation | Events → route collects once |

## 3. Release gate

**Build**
- [ ] `minifyEnabled = true` and `shrinkResources = true` for release; app verified after R8
- [ ] Release keystore configured via `signingConfigs` from environment/keystore properties,
      never committed
- [ ] `versionCode`/`versionName` bumped; `versionCode` monotonic across tracks
- [ ] `debuggable false`, no `debugImplementation`-only code paths in release

**Compatibility**
- [ ] `targetSdk` at the level Google Play currently requires (see `gradle-setup.md`)
- [ ] 16 KB page size compatible: no outdated NDK, no unaligned native libs, no `mmap` assumptions
- [ ] Edge-to-edge rendering correct (Android 15+ enforces it): no content under system bars
- [ ] Predictive back works (no `onBackPressed` override that swallows it)
- [ ] Runtime permissions handle "denied permanently" and "limited" states
- [ ] Works on the smallest supported width, on tablets/foldables, and in split-screen

**Performance**
- [ ] Baseline profile shipped (`baseline-prof.txt` in the APK/AAB)
- [ ] Cold start measured on a low-end device, not just a flagship
- [ ] No main-thread disk IO (StrictMode in debug at minimum)
- [ ] APK/AAB size reviewed when adding assets or native libs

**Play readiness**
- [ ] Data safety form matches what the app actually collects and sends
- [ ] Privacy policy URL present if any personal data is handled
- [ ] Every declared permission is used and justified in-app
- [ ] Target API level requirement met for the release date
- [ ] Content/ads declarations accurate; no unapproved SDK behavior

**Observability**
- [ ] Crash reporting wired (Play Console / Crashlytics / Sentry) before the first release
- [ ] Non-fatal errors from `Outcome.Failure` reported without PII
- [ ] Version/build type visible in a debug screen or user-agent
