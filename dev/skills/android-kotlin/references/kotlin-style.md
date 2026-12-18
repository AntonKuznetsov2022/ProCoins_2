# Kotlin style, coroutines, errors

Rules for the Kotlin code itself. Everything here is either an official Kotlin/Android
convention or a hard-earned Android-specific one. When a project already has a formatter
config, the project wins for cosmetics — never for correctness rules.

## Formatting and naming

- 4-space indent, no tabs, no semicolons, 100-column soft limit. Let `ktlint`/`spotless`
  enforce it instead of arguing in review.
- Files: `PascalCase.kt`, named after the primary top-level declaration. A file with one
  class named `Foo` is `Foo.kt`, not `foo.kt` or `FooView.kt` while the class is `Foo`.
- Packages are all lowercase with no underscores (`com.example.deepspace`, not `deep_space`).
- Imports: one ASCII-sorted list, **no wildcard imports**. `import androidx.compose.foundation.layout.*`
  is a review failure, not a style preference.
- Types and composables: `PascalCase`. Functions, properties, locals: `camelCase`.
  Constants (`const val`, `val` of immutable object with no custom getter): `UPPER_SNAKE_CASE`.
  Backing `private val _uiState` for a public `uiState` — leading underscore only for backing
  properties, never for public API.
- Acronyms are words, not shouting: `HtmlParser`, `urlBuilder`, `userId` (not `ID`, `URL`).
- Test method names may be backticked sentences: `` fun `emits error when repository fails`() ``.
- Ordering inside a class: properties, init blocks, secondary constructors, public functions,
  internal, protected, private, then companion object. Related overloads stay together.

## API design

- Declare visibility explicitly. A multi-module app defaults to `internal` and widens only
  when another module truly needs the symbol.
- Prefer `data class` for state and models, `sealed interface` for closed sets of states or
  outcomes, `value class` for domain identifiers (`value class UserId(val raw: String)`).
- Default arguments beat overload chains. Keep the default in one place.
- A function that can fail should say so in its type (`suspend fun load(): Outcome<T>` or
  `Result<T>`), not in a KDoc comment.
- Never leak mutable types across a boundary: return `List<T>`, not `MutableList<T>`; expose
  `StateFlow`, not `MutableStateFlow`; expose `val`, not `var`.
- Avoid `!!`. If non-nullness is an invariant, encode it in the type or fail loudly with a
  message: `requireNotNull(intent.getStringExtra(EXTRA_ID)) { "EXTRA_ID missing" }`.
- Do not return `null` to mean "error" — that collapses "empty" and "failed" into one branch.
- `operator fun` and extension functions are fine, but an extension that mutates receiver
  state or hides IO is a trap; extensions should be pure and obvious.

## Idioms worth using

```kotlin
// Guard clauses beat nesting.
fun bind(item: Item?) {
    val value = item ?: return
    ...
}

// when over a sealed type is exhaustive without else.
val label = when (state) {
    is UiState.Loading -> "Loading"
    is UiState.Success -> state.title
    is UiState.Error -> "Error"
}

// copy with named arguments, never positional.
val next = state.copy(isRefreshing = true)

// takeIf / takeUnless for cheap preconditions instead of if-else assignment.
val token = prefs.token?.takeIf { it.isNotBlank() }
```

Avoid `?.let { }` chains that nest two or more levels — they read as inverted control flow.
Prefer an early return or a local `val`.

## Coroutines

- Structured concurrency only. Every coroutine has an owner: `viewModelScope`,
  `lifecycleScope`, `rememberCoroutineScope`, or an injected `CoroutineScope` for
  application-wide work. `GlobalScope` is banned — it outlives the screen and cannot be
  cancelled.
- Inject dispatchers, do not hardcode them. This repository has no Hilt and no
  `@IoDispatcher`: take the dispatcher the way `AppContainer` already passes dependencies,
  or a constructor parameter a test can replace. Do not add Hilt to get a qualifier.
- A `suspend` function must be main-safe: it may be called from `Dispatchers.Main` and must
  move blocking work itself (`withContext(io)`), rather than requiring callers to know.
- `withContext` for a blocking boundary (disk, network, cursor). `flowOn` to move a whole
  flow's upstream, never `withContext` inside a `flow { }` builder around `emit`.
- `StateFlow` for current-value state, cold `Flow` for streams. In this repository a one-shot
  UI effect is `UiEffect` on `MutableSharedFlow(replay = 0)`, not a nullable message in state
  and not a `Channel`. Do not mix the two in one screen.
- A screen's sealed state is written in `init` and exposed with `asStateFlow()`.
  `stateIn(..., WhileSubscribed(5_000), ...)` is only for a simple derived flow.
  Collect in Compose with `collectAsStateWithLifecycle()`.
- Cancellation is cooperative: no `while (true)` without `ensureActive()` or a suspending
  call; never swallow `CancellationException`.

```kotlin
// Bad: runCatching catches CancellationException and breaks structured concurrency,
// and it hides the error type from the caller.
suspend fun load(): List<Item> = runCatching { api.items() }.getOrDefault(emptyList())

// Good: errors modelled, cancellation rethrown, caller decides.
suspend fun load(): Outcome<List<Item>> = try {
    Outcome.Success(api.items())
} catch (e: CancellationException) {
    throw e
} catch (e: IOException) {
    Outcome.Failure(Outcome.Error.Network(e))
}
```

## Errors and results

Two accepted shapes — pick one per boundary, never both:

- **Official default:** the data layer throws typed exceptions (`IOException`,
  `UserNotAuthenticatedException`); suspend callers wrap in `try/catch`, `Flow` callers use
  `.catch { }`, and the ViewModel maps the failure into `UiState.Error`.
- **Result type:** a `sealed interface Outcome<out T>` (`Success` / `Failure(Outcome.Error)`)
  returned from suspend functions. This is what Now in Android does in `:core:common`; it makes
  failure part of the signature and is easy to assert in tests.

Rules that apply either way:

- Never throw across a layer boundary and also return a `Result` for the same call — one error
  channel per boundary. Do not wrap every `Flow` emission in a `Result` *and* add `.catch`.
- One error type per layer: `IOException` in data, `Outcome.Error`/domain error in the middle,
  a resource id or formatted message in the UI. The UI must not catch `IOException` itself.
- Log once, where the failure is handled. No `println`, no tokens, emails, or message bodies in
  logs.
- `require`/`check` are for programmer errors (fail fast, crash in debug); network/disk/auth
  failures are expected runtime states and must not crash.

## Threading and lifecycle

- No disk, network, database, or `SharedPreferences` read on the main thread. Blocking main
  work surfaces as jank first, ANR later.
- Never hold a `Context`, `Activity`, `View`, or `Fragment` in a singleton, `object`, or a
  `ViewModel` field. Application context only, and only where a library demands it.
- `ViewModel` outlives configuration changes but not the process: keep durable data in the
  repository/disk, not in ViewModel fields.
