# Architecture: layers, state, data, DI

The official Android architecture is a layered, unidirectional one. The point is not
Clean Architecture for its own sake — it is that a screen must be a pure function of state,
and state must have exactly one owner, so that rotation, process death, retries, and tests
all behave predictably.

```text
┌──────────────── UI layer ────────────────┐
│ @Composable (stateless)                  │  renders UiState
│        ▲ state down   events up ▼        │
│ ViewModel  ── StateFlow<UiState> ──┐     │  survives config change
└────────────────────────────────────┼─────┘
                                     │ calls
┌──────────────── domain (optional) ──▼────┐
│ UseCase: only when logic spans repos      │  pure Kotlin, no Android imports
└────────────────────────────────────┬─────┘
                                     │ calls
┌──────────────── data layer ─────────▼────┐
│ Repository (interface in domain)         │  single source of truth
│   ├── local: Room/DataStore → Flow       │
│   └── remote: Retrofit/Ktor → suspend    │  writes into local
└──────────────────────────────────────────┘
```

Dependency direction is one-way: `ui → domain → data`. Data never imports UI types; domain
never imports Android framework types. Enforce it with module boundaries, not discipline.

## The five invariants

1. **Single source of truth.** For any piece of data the UI shows, exactly one component owns
   it. For offline-first apps that is the database; the network writes into the database and
   the UI observes the database.
2. **Unidirectional data flow.** State flows down as immutable values; events flow up as
   lambdas. A child never mutates a parent's state.
3. **UI is a pure function of state.** `render(state)` — no business logic, no IO, no
   branching on "what happened before".
4. **State is modelled so impossible states cannot be represented.** One sealed `UiState`,
   not `isLoading: Boolean` + `error: String?` + `data: List<T>?`.
5. **Every coroutine has an owner.** `viewModelScope` for UI work, repository-injected scope
   for work that must outlive a screen.

## ViewModel contract

```kotlin
sealed interface OrdersUiState {
    data object Loading : OrdersUiState
    data object Empty : OrdersUiState
    data class Content(val orders: List<Order>, val isRefreshing: Boolean = false) : OrdersUiState
    data class Error(val reason: ErrorReason) : OrdersUiState
}

@HiltViewModel
class OrdersViewModel @Inject constructor(
    private val observeOrders: ObserveOrdersUseCase,
    private val refreshOrders: RefreshOrdersUseCase,
) : ViewModel() {

    val uiState: StateFlow<OrdersUiState> = observeOrders()
        .map { orders -> if (orders.isEmpty()) OrdersUiState.Empty else OrdersUiState.Content(orders) }
        .catch { emit(OrdersUiState.Error(ErrorReason.from(it))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OrdersUiState.Loading)

    // A transient message is state, not an event: the UI shows it, then acknowledges it.
    private val _userMessage = MutableStateFlow<Int?>(null)
    val userMessage: StateFlow<Int?> = _userMessage.asStateFlow()

    fun onRefresh() {
        viewModelScope.launch {
            when (refreshOrders()) {
                is Outcome.Failure -> _userMessage.value = R.string.refresh_failed
                is Outcome.Success -> Unit
            }
        }
    }

    fun onUserMessageShown() {
        _userMessage.value = null
    }
}
```

- Keep `MutableStateFlow` private; expose `StateFlow` via `asStateFlow()`.
- **ViewModel-to-UI communication is state.** Do not open a `Channel<Event>` for one-shot
  effects: it is not replayable, is lost across configuration changes unless re-modelled, and
  breaks with several collectors. A transient message is `String?`/`Int?` in state plus an
  acknowledgement (`onUserMessageShown()`); the UI shows the snackbar and clears it.
- **Navigation is UI logic.** The ViewModel exposes data and `onX` callbacks; the screen decides
  where to navigate. Guard rapid clicks with `dropUnlessResumed { onOpenOrder(id) }`, and keep a
  UI-owned "navigating" flag when the destination stays on the back stack.
- Actions are ordinary functions that launch in `viewModelScope`; do not expose `suspend fun`s
  for user actions (they force the UI to own a scope and to handle exceptions).
- `SharingStarted.WhileSubscribed(5_000)` keeps the pipeline alive across a rotation but shuts
  it down when the user really leaves.
- Some existing codebases use the older `Channel<Event>` → `Flow` pattern for one-shot effects.
  If the project already does that, match it for consistency and never mix both in one feature
  — but for new code prefer the state-based approach above, which is what current official
  guidance recommends.
- Arguments and transient UI state that must survive process death go in `SavedStateHandle`.
- Do not inject `Context` into a ViewModel — inject a repository or an application-scoped
  resource provider.

### MVI variant (only if the project already uses it)

Some codebases model user intent and one-shot effects explicitly instead of the state-only shape:

```kotlin
sealed interface OrdersUiEvent {
    data object Load : OrdersUiEvent
    data class OpenOrder(val id: OrderId) : OrdersUiEvent
}

sealed interface OrdersUiEffect {
    data class ShowMessage(@StringRes val messageRes: Int) : OrdersUiEffect
}

class OrdersViewModel : ViewModel() {
    private val _uiEffect = MutableSharedFlow<OrdersUiEffect>(replay = 0)
    val uiEffect: SharedFlow<OrdersUiEffect> = _uiEffect.asSharedFlow()

    fun handleEvent(event: OrdersUiEvent) { /* one entry point */ }
}
```

Rules that keep it honest:

- `SharedFlow(replay = 0)` or a `Channel`, collected once in `LaunchedEffect(Unit)` on the
  screen — never re-collected on every recomposition.
- An effect is consumed exactly once. Never emit an effect *and* set equivalent state: pick one
  channel per piece of information.
- Keep the single `handleEvent` entry point; thin public methods are acceptable on legacy screens.
- Do not mix this shape with state-only in the same feature — that is how duplicate snackbars
  and double navigation appear.

## Data layer

- Repository **interface** lives where its consumers live (domain, or data for a small app);
  the implementation lives in data.
- Map at the boundaries: `Dto` (wire) ≠ `Entity` (database) ≠ domain `Model`. Mapping functions
  are pure and unit-tested. Do not annotate one class with both `@Serializable` and `@Entity`
  unless the schema genuinely is identical — it never stays identical.
- Offline-first read path: `dao.observe().map { it.toDomain() }`. Refresh path:
  `api.fetch() → dao.upsert(...)`. The UI never awaits the network to see data.
- Errors are values: `suspend fun refresh(): Outcome<Unit>`, not a thrown `IOException` that
  the ViewModel has to know about.
- Paging: Paging 3 `Pager` + `RemoteMediator` for network-backed lists with a local cache.
- Preferences and small flags: DataStore (Proto or Preferences), never `SharedPreferences` in
  new code.

## Dependency injection

Default to **Hilt** for a new app: it is the official recommendation, integrates with
`ViewModel`, `WorkManager`, and `Navigation`, and is what most Android codebases expect.

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton
    fun provideDb(@ApplicationContext context: Context): AppDatabase = ...
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun bindOrdersRepository(impl: OrdersRepositoryImpl): OrdersRepository
}
```

- Constructor injection for everything you own; `@Provides`/`@Binds` only for interfaces and
  third-party types.
- Qualify dispatchers (`@IoDispatcher`, `@DefaultDispatcher`) so tests can replace them.
- The DI graph must be constructible in a test: a `@HiltAndroidTest` that injects the
  repository catches missing bindings before runtime.
- Koin is acceptable if the team prefers it, but it trades compile-time safety for speed —
  a missing binding becomes a runtime crash.

## Modules

Start with a single `:app` module. Split when a boundary is proven, not in advance:

```text
:app                     wiring, MainActivity, navigation host
:core:model              pure Kotlin data types, no Android deps
:core:common             dispatchers, Result/Outcome, utils
:core:designsystem       theme, colors, typography, shared components
:core:ui                 shared composables (scaffold, empty/error states)
:core:data               repositories, Room, network, DataStore
:core:database           Room entities/DAOs (optional split)
:core:network            Retrofit/Ktor services, DTOs (optional split)
:feature:orders:api      navigation keys/routes and the entry point only
:feature:orders:impl     the actual feature (screens, ViewModels)
```

- `:feature:*:api` holds **only** navigation keys and the entry function — never screen code.
  An `impl` may depend on another feature's `api`, never on its `impl`; an `api` depends on no
  other feature module at all.
- `:app` depends on feature impls and wires navigation.
- Build logic (`build-logic/` with convention plugins) once you have 5+ modules; before that,
  duplicated `android { }` blocks are cheaper than a plugin.
- Version catalog (`gradle/libs.versions.toml`) from day one — see `gradle-setup.md`.

## Navigation

Type-safe routes with `kotlinx.serialization` (Navigation 2.8+):

```kotlin
@Serializable data object OrdersRoute
@Serializable data class OrderDetailRoute(val id: String)

NavHost(navController, startDestination = OrdersRoute) {
    composable<OrdersRoute> {
        OrdersRouteScreen(onOpenOrder = { navController.navigate(OrderDetailRoute(it.value)) })
    }
    composable<OrderDetailRoute> { entry ->
        OrderDetailScreen(orderId = entry.toRoute<OrderDetailRoute>().id)
    }
}
```

- No string routes, no manual `navArgument` parsing.
- Pass ids, not models. The destination loads its own data from the repository.
- Deep links declare the same serializable type — one source of truth for arguments.
- Navigation 3 (`androidx.navigation3`, stable at 1.2.0) is the newer back-stack-as-state API;
  Navigation 2.10.x is still supported and is what most existing apps use. Follow the project;
  do not migrate a working navigation graph just to be modern.

## Background work

- `WorkManager` for deferrable, guaranteed work (sync, upload, cleanup) with constraints and
  unique work names.
- Foreground service only for user-visible ongoing work (playback, navigation, call) with a
  correct `foregroundServiceType` — Android 14+ enforces the declared type and the Play policy.
- `AlarmManager`/exact alarms only with a user-facing reason and the right permission.
- No `Service` for "do a quick thing in background" — use `WorkManager` or `applicationScope`.
