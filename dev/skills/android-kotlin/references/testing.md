# Testing an Android app

GoPinkMoney tests are JUnit4 on the JVM (`app/src/test`). Compose UI tests use Robolectric
and `createComposeRule()` from `androidx.compose.ui.test.junit4.v2` (`AGENTS.md` §14).
Turbine is not a dependency — do not add it to match the sample; assert the `StateFlow`
the way the neighbouring ViewModel test already does.

The Android test pyramid is the normal one, with one twist: **instrumented tests are slow and
flaky, so push everything you can onto the JVM.** A test that needs an emulator should be
testing something only an emulator can answer (real rendering, real permissions, a real
database file, cross-process behavior).

| Layer | Runs on | Tooling | What belongs here |
|---|---|---|---|
| Unit | JVM, ms | JUnit4, `kotlinx-coroutines-test`, fakes | ViewModel state machines, use cases, mappers, formatters |
| Robolectric | JVM, ~100 ms | Robolectric + Android resources | Anything touching `Context`, `Resources`, `SharedPreferences`, Room in-memory DAO |
| Compose UI | JVM (Robolectric) or device | `createComposeRule`, semantics | A screen renders the right thing and emits the right events |
| Screenshot | JVM | Preview screenshot testing, Roborazzi, Paparazzi | Design-system components, visual regressions |
| Instrumented | Emulator/device | `androidx.test`, Compose test | Navigation flows, permissions, real SQLite, DI graph sanity |

## Rules

- **Test behavior, not implementation.** Assert on `UiState` and emitted events, never on how
  many times a collaborator was called, unless the call *is* the behavior.
- **Prefer fakes to mocks.** A hand-written `FakeOrdersRepository` with an in-memory list is
  readable, reusable, and survives refactors. MockK/Mockito are for verifying interactions at
  architectural boundaries only.
- **Deterministic time and dispatchers.** Inject `TestDispatcher`; never `Thread.sleep`,
  never real delay, never `Dispatchers.Main` directly in a test.
- One behavior per test, name it as a sentence: `` `shows error state when refresh fails` ``.
- No assertions on log output, no snapshotting the whole object graph.
- A bug fix ships with a regression test that fails before the fix.

## Unit-testing a ViewModel

```kotlin
class MainDispatcherRule(
    private val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeOrdersRepository()

    @Test
    fun `emits Success when repository returns orders`() = runTest {
        repository.orders = listOf(Order(id = "1", title = "Coffee"))

        val viewModel = OrdersViewModel(observeOrders = { flowOf(repository.orders) })

        advanceUntilIdle()
        assertEquals(
            OrdersUiState.Content(listOf(Order(id = "1", title = "Coffee"))),
            viewModel.uiState.value,
        )
    }
}
```

Notes that prevent flaky tests:

- `runTest` and the injected `StandardTestDispatcher(testScheduler)` must share one scheduler,
  otherwise `advanceUntilIdle()` does not drive the ViewModel.
- Read `uiState.value` after `advanceUntilIdle()`. Turbine is not on the classpath; do not add
  `app.cash.turbine:turbine` so a sample's `.test { }` compiles.
- `backgroundScope` inside `runTest` is for collectors that never end; a bare `launch { }` that
  collects forever makes `runTest` hang.

## Flow assertions

Assert the current value. A cold flow that must be collected uses `backgroundScope` inside
`runTest`, the same way the neighbouring test already does.

## Compose UI tests

```kotlin
@get:Rule val composeRule = createComposeRule()

@Test
fun `clicking retry emits onRetry`() {
    var retried = false
    composeRule.setContent {
        AppTheme {
            ErrorContent(message = "Offline", onRetry = { retried = true })
        }
    }

    composeRule.onNodeWithText("Retry").performClick()
    assertTrue(retried)
}
```

- Query by **text or semantics**, not by internal structure. Add `Modifier.testTag("...")` only
  for elements with no accessible label.
- For a custom component, assert semantics: `onNodeWithContentDescription`, `assertIsSelected`,
  `assertHasClickAction`.
- `createAndroidComposeRule<ComponentActivity>()` when the test needs an Activity (insets,
  permissions, back handling). Robolectric-backed Compose tests run on the JVM when configured
  with `testOptions.unitTests.isIncludeAndroidResources = true`.

## Room and DataStore

- Room DAO tests are cheap with an in-memory database:
  `Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()`.
  Run them as Robolectric tests or instrumented tests — either is fine, pick one per project.
- Test the repository contract (offline-first: emit cached value first, then refresh) with a
  fake DAO and a fake API, not with real network.

## Screenshot tests

- The official path in 2026 is **AGP test suites** (AGP 9.5+): annotate `@Preview`s with
  `@PreviewTest` in `src/screenshotTest/`, then `updateDebugScreenshotTest` to record and
  `validateDebugScreenshotTest` to verify — host-side, no emulator. The older standalone
  `com.android.compose.screenshot` plugin is no longer maintained.
- Third-party alternatives stay viable: **Roborazzi** (Robolectric-based, real Compose UI,
  interaction support) and **Paparazzi** (LayoutLib rendering, no device). Pick one; both are
  external, so pin versions.
- Cover rendering only — never assert logic through a screenshot. Write a preview per
  meaningful state: loading, empty, error, long text, dark theme, RTL, 200% font scale,
  compact and expanded.
- Keep reference images in VCS, review diffs in PRs, and run validation in CI.

## What to test, by code type

| Code | Test it with | Assert |
|---|---|---|
| ViewModel | JVM + coroutine test | state sequence, emitted events |
| Use case | JVM | branching logic, error mapping |
| Repository | JVM + fakes | offline-first ordering, cache write-through |
| Mapper/DTO | JVM | field mapping, unknown enum fallback |
| Formatter | JVM | locale and edge cases (0, negative, huge) |
| Screen | Compose semantics | visible content, callbacks, loading/error/empty |
| Navigation | instrumented | back stack, deep link args |

## CI commands

Task names are **not** universal. A module with `testBuildType = "uiTest"` (or a flavor) has no
`testDebugUnitTest`; it exposes `testUiTestUnitTest` and an aggregate `:app:test`. Discover them
before scripting:

```bash
./gradlew :app:tasks --all | grep -i test
```

Then the usual gate:

```bash
./gradlew :app:assembleDebug          # compiles, catches wiring errors
./gradlew :app:testDebugUnitTest      # debug unit tests — ONLY if this task exists
./gradlew :app:lintDebug              # Android Lint
# optional, needs a device or Gradle Managed Devices:
./gradlew :app:connectedDebugAndroidTest
```

`--tests` is an option of the concrete `AndroidUnitTest` task, not of the aggregate `:app:test`
lifecycle task — put the filter on `:app:testXxxUnitTest`. The unit-test task is the gate that
must be green before a PR is reviewable; instrumented tests run nightly when no managed device
is configured.
