# Architecture: layers, state, data, DI

GoPinkMoney already chose its shape in `dev/AGENTS.md` §3–§4: manual `AppContainer`,
`appViewModel`, MVI with one `handleEvent` and `UiEffect`. Hilt modules and
`@Serializable` routes appear later only as the shape of a different project. Do not copy
them here and do not add Hilt, Koin, or kotlinx.serialization to match them.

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

This repository (`dev/AGENTS.md` §4): manual constructor, screen state written in `init`,
one `handleEvent`, one-shot effects on `MutableSharedFlow(replay = 0)`. Do not paste
`@HiltViewModel` or assemble the screen with `stateIn`.

```kotlin
sealed interface OrdersUiState {
    data object Loading : OrdersUiState
    data class Content(val orders: List<Order>) : OrdersUiState
    data class Error(val reason: ErrorReason) : OrdersUiState
}

class OrdersViewModel(
    private val observeOrders: ObserveOrdersUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow<OrdersUiState>(OrdersUiState.Loading)
    val uiState: StateFlow<OrdersUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<OrdersUiEffect>(replay = 0)
    val uiEffect: SharedFlow<OrdersUiEffect> = _uiEffect.asSharedFlow()

    init {
        viewModelScope.launch {
            observeOrders().collect { orders ->
                _uiState.value = OrdersUiState.Content(orders)
            }
        }
    }

    fun handleEvent(event: OrdersUiEvent) { /* every user action enters here */ }
}
```

- Keep `MutableStateFlow` private; expose `StateFlow` via `asStateFlow()`.
- One-shot UI (snackbar, navigation) is `UiEffect` on `SharedFlow(replay = 0)`, collected once
  (`CollectUiEffects` / `LaunchedEffect(Unit)`). Do not also put the same fact in `UiState`.
- Screen state is built in `init`. `stateIn(..., WhileSubscribed(5_000), ...)` is only for a
  simple derived flow, never for the screen's sealed state.
- Actions are `handleEvent`. Do not expose `suspend fun`s for user actions.
- User-visible text in state is `UiText`, not a raw `String`.
- Arguments that must survive process death go in `SavedStateHandle`.
- Do not inject `Context` into a ViewModel.

A project whose overlay says **state-only** keeps a transient message as `String?` in state and
clears it with `onUserMessageShown()`, and does not open an effect stream. Do not bring that
shape into a screen that already has `UiEffect`.

## Data layer

This repository keeps data in Room and talks to the network with OkHttp and `org.json`.
Do not add Retrofit, Ktor, Paging, or `@Serializable` because the notes below mention them.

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

This repository wires dependencies by hand in `di/AppContainer`. A screen reads it through
`LocalContainer` and `appViewModel { }`. Do not add Hilt, Koin, `@Inject`, or a qualifier
annotation to match the sample below.

The modules are the shape for a project whose overlay already says Hilt:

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

Those three points apply only when the overlay already says Hilt. They are not a task for
this repository:

- Constructor injection for everything you own; `@Provides`/`@Binds` only for interfaces and
  third-party types.
- Qualify dispatchers (`@IoDispatcher`, `@DefaultDispatcher`) so tests can replace them.
- A `@HiltAndroidTest` that injects the repository catches a missing binding before runtime.
  Koin trades that for a runtime crash. Neither is used here.

## Modules

This repository is `:app` plus `:baselineprofile`. Do not split it into `:core` / `:feature`
inside an unrelated task. The tree below is how a larger app is cut once a boundary is proven:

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

This repository uses Navigation Compose 2.10.2 and has no `kotlinx.serialization`. Do not add
the plugin or `@Serializable` routes to match the sample, and do not migrate to Navigation 3.

The sample is for a project that already serializes its routes:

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
