# Jetpack Compose: structure, state, performance

In GoPinkMoney the route gets its ViewModel from `appViewModel { }`, not `hiltViewModel()`.
Sizes come from `dimens.xml` (`checkRules` rejects an inline `.dp` other than `0.dp`).
The `16.dp` in the generic notes below is the idea of a token, not a literal to paste.

Compose is a declarative UI toolkit: a composable describes *what* the screen looks like for
a given state, and the runtime decides *when* to re-run it. Almost every real bug is one of
three things — state that is not hoisted, work that runs on every recomposition, or a read
in composition that forces recomposition of too much of the tree.

## Structuring a screen

Three levels, always:

```kotlin
// 1. Route: stateful. Owns the ViewModel wiring and navigation callbacks.
@Composable
fun OrdersRoute(
    onOpenOrder: (OrderId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = appViewModel { container -> OrdersViewModel(container.observeOrders) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    OrdersScreen(
        state = state,
        onOpenOrder = onOpenOrder,
        onEvent = viewModel::handleEvent,
        modifier = modifier,
    )
}

// 2. Screen: stateless, previewable, testable. Takes state + lambdas, returns Unit.
@Composable
fun OrdersScreen(
    state: OrdersUiState,
    onOpenOrder: (OrderId) -> Unit,
    onEvent: (OrdersUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        OrdersUiState.Loading -> LoadingContent(modifier)
        is OrdersUiState.Error -> ErrorContent(state.message, { onEvent(OrdersUiEvent.Retry) }, modifier)
        is OrdersUiState.Content -> OrdersList(state.orders, onOpenOrder, modifier)
    }
}
```

Rules that follow from this shape:

- A composable either **owns state** (route/state holder) or **renders state** (screen), never
  both. Only routes may touch a `ViewModel`.
- Name composables as **nouns**, not verbs: `NameTag`, not `RenderNameTag` or `drawNameTag`.
  A composable that returns a value uses normal `camelCase` (`defaultStyle()`), and a factory
  that remembers and returns an object is `rememberX` (`rememberCoroutineScope`).
- Every element composable has exactly **one** `modifier: Modifier = Modifier` in the first
  optional parameter slot. Pass it to the root node and append your own modifiers *after* it:
  `modifier.padding(16.dp)`. Never a second `modifier`/`contentModifier` pair.
- Callbacks are named `onX` and take the smallest payload they need (`(OrderId) -> Unit`, not
  `(Order) -> Unit` when only the id is used).
- `@Preview` composables render the stateless screen with hand-built states — including
  loading, error, empty, and long-text.

## State

| Need | Use |
|---|---|
| Value survives recomposition | `remember { }` |
| Value survives rotation/process death | `rememberSaveable { }` (+ `Saver` for custom types) |
| Value derived from other state, recompute only on change | `derivedStateOf { }` |
| State in a ViewModel | `StateFlow<UiState>` + `collectAsStateWithLifecycle()` |
| Complex screen logic (scroll + selection + gestures) | plain state-holder class + `remember` |

- Hoist state: pass value in, `onValueChange` out. A composable that owns mutable state cannot
  be reused, previewed with a fixed state, or tested. The exception is genuinely local UI state
  that nobody else observes (`expanded` of a single dropdown).
- `remember` is not `rememberSaveable`. Anything the user typed or scrolled must survive
  rotation and process death; use `rememberSaveable` and a `Saver` for non-primitive types.
- `derivedStateOf` is for *reducing* the frequency of changes (e.g. "is the list scrolled past
  the header"), not for caching expensive computation — for that, use `remember(key) { }`.
  Do not use it to combine two ordinary states (`"$first $last"` is a plain `val`), and never
  use the derived value as the `remember` key. Compose Runtime 1.13+ adds `computedStateOf`
  for cheap derivations; with Compose BOM 2026.09.00 (Compose 1.12.x) stay on `derivedStateOf`.
- Never expose `MutableState` from a ViewModel. Expose `StateFlow<UiState>`; the screen reads
  it with lifecycle awareness so collection stops below `STARTED`.

```kotlin
// Bad: state collected below STARTED and never paused; also exposes mutability.
class Vm : ViewModel() { val state = MutableStateFlow(UiState()) }
@Composable fun Screen(vm: Vm) { val s by vm.state.collectAsState() }

// Good: lifecycle-aware collection of a read-only flow.
@Composable fun Screen(vm: Vm) { val s by vm.uiState.collectAsStateWithLifecycle() }
```

## Effects

- `LaunchedEffect(key)` runs suspend work tied to composition; **always pass a meaningful
  key**. `LaunchedEffect(Unit)` means "once per composition entry" — correct for a one-shot
  load, wrong for anything depending on an argument.
- `DisposableEffect(key)` for registering/unregistering listeners; it must release in
  `onDispose`.
- `rememberCoroutineScope()` for work started by a click handler (it is cancelled when the
  composable leaves).
- `produceState` converts a callback API into state; `snapshotFlow { }` converts state into a
  flow (e.g. to drive analytics or paging).
- No side effects at the top level of a composable body — no IO, no analytics, no state writes
  that feed back into composition ("backwards write" → infinite recomposition).

## Lists and layout

- `LazyColumn`/`LazyRow` items need a **stable, unique, Bundle-saveable `key`**
  (`Int`/`Long`/`String`/enum/`Parcelable`) — never the list index and never `hashCode()`.
  Add `contentType` when a list mixes row types so slots are only reused between same-shaped
  items. Use `itemsIndexed` instead of `list.indexOf(item)` inside an item (that is O(n²)).
- Never nest a vertically scrolling `LazyColumn` inside another vertically scrolling
  container — give the inner list a fixed height or use a single list with headers.
- `Row`/`Column` + `forEach` is fine for a bounded list (≲10 items); lazy layouts are for
  unbounded or unknown-length content.
- Prefer `Scaffold` + `WindowInsets` handling over manual padding math. With edge-to-edge
  enabled, consume insets once at the scaffold/content level; double-applying
  `systemBarsPadding()` on nested containers is the usual "why is there a gap" bug.
- Heavy composables take a `modifier` and use `Modifier.offset { }` / `graphicsLayer { }`
  (lambda variants) so scroll-driven changes skip recomposition and only re-layout/draw.

## Adaptive layouts

- Branch on the **window**, not the device: `currentWindowAdaptiveInfo().windowSizeClass` from
  `androidx.compose.material3.adaptive`. `isTablet` / `smallestScreenWidthDp` are wrong in
  multi-window, foldables, and desktop mode.
- Width breakpoints: compact < 600dp, medium 600–840, expanded 840–1200, large 1200–1600,
  xlarge ≥ 1600. Height: compact < 480, medium 480–900, expanded ≥ 900.
- Compute the size class once near the root and pass it down as state; use the canonical
  list-detail / supporting-pane / feed layouts and `NavigationSuiteScaffold` instead of
  hand-rolled `if (isWide)` branches.
- UI state must survive resize, fold, and rotation; preview compact, medium, and expanded.

## Performance rules that actually matter

1. **Stability, with strong skipping in mind.** Since Kotlin 2.0.20 the Compose compiler uses
   *strong skipping*: restartable composables are skippable even with unstable parameters, and
   unstable arguments are compared by identity (`===`), lambdas are memoized automatically.
   `List`/`Set`/`Map` are still unstable types, but you do **not** need to wrap every one in
   `ImmutableList`. Annotate `@Immutable`/`@Stable` only when the class comes from a
   non-Compose module, `equals()` is cheap, and equal-valued instances are re-created often —
   a lying annotation produces stale UI.
2. **Read state as late as possible.** Read a scroll offset inside a lambda modifier, not in
   the composable body, so only the layout phase re-runs.
3. **Don't allocate in composition** — no `SimpleDateFormat`, no `List.map`, no regex compile
   in the body; wrap in `remember(key)`.
4. **Keep composables small.** Recomposition scope is the nearest enclosing composable
   (often a `Row`/`Column` lambda); a fat top-level composable invalidates everything.
5. **No `Modifier.composed` in hot paths** — use `Modifier.Node` for custom modifiers.
6. Verify with the Layout Inspector recomposition counts and a Macrobenchmark before
   optimizing on a hunch.

## Theming and resources

- Material 3 (`androidx.compose.material3`), theme from `MaterialTheme`, dynamic color on
  Android 12+ when the product allows it.
- No hardcoded colors, dimensions, or strings: `MaterialTheme.colorScheme.*`,
  `MaterialTheme.typography.*`, `stringResource(R.string.x)`, `pluralStringResource(...)`.
- Typography in `sp`, layout in `dp`, never the reverse.
- Support dark theme and RTL from the start (`start`/`end`, not `left`/`right`; no hardcoded
  `textDirection`).

## Accessibility checklist

- Every `Icon`/`Image` that conveys meaning has a `contentDescription`; purely decorative ones
  pass `null`.
- Custom-drawn components expose `semantics { }` (role, state description, click action).
- Touch targets ≥ 48dp even when the visual is smaller (`Modifier.minimumInteractiveComponentSize`).
- Text scales to 200% without clipping — no fixed-height text containers.
- Color is never the only signal (error state also has an icon/text).

## Anti-patterns

| Smell | Why it hurts | Fix |
|---|---|---|
| `viewModel` passed into a leaf composable | Untestable, un-previewable | Pass state + lambdas |
| `collectAsState()` | Keeps collecting off-screen | `collectAsStateWithLifecycle()` |
| Business logic in a composable | Runs on every recomposition | ViewModel / use case |
| `LaunchedEffect(Unit)` reading a changing param | Stale capture, never re-runs | Key the effect on the param |
| `mutableStateOf` inside a ViewModel | Not observable outside Compose, not lifecycle-aware | `StateFlow` |
| `Modifier` defaulted again in a nested composable | Overrides caller's modifier | Accept and forward `modifier` |
| `items(list)` without `key` | Wrong item state after reorder/delete | `key = { it.id }` |
