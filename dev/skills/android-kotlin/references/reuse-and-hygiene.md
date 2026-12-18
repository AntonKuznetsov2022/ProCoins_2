# Reuse, duplication and code hygiene

Most of the code an agent produces is not wrong — it is *duplicated*. These rules are about not
growing the codebase while adding a feature.

## Reuse before you write

Before creating a composable, use case, mapper, formatter, error type or dialog:

1. Search for an existing one (`grep` the concept, not the name you invented).
2. If it is 80% there, **extend it** rather than forking a sibling.
3. If it lives in a screen and is needed twice, move it to the shared layer *in the same change*.

A new abstraction is justified by the second caller, not by the first.

## Duplication gate

- 1st use: build it where it is used.
- 2nd use: extract **now** into the shared layer (`ui/components/`, `domain/usecase/`,
  `data/mapper/`, shared dialogs/errors).
- 3rd use: the copy is forbidden — the second use was the miss.

**Structural copies count.** A screen shell, an insets chain, a label+field row, a confirm
dialog — rebuilt by hand — is a duplicate even if no single function could be reused. If the
project has a shared scaffold, use it; if it does not, create one before the second screen.

## Stdlib and libraries before hand-rolled code

Order of preference: **stdlib → declared dependency → own code**.

| Do not hand-roll | Use |
|---|---|
| Date/time arithmetic | `java.time` (`Instant`, `Duration`, `Clock`) |
| Elapsed time measurement | `TimeSource.Monotonic` / `kotlin.time.Duration` |
| Retry / debounce / polling loops | `Flow` operators (`retryWhen`, `debounce`, `flatMapLatest`) |
| Collection grouping, sorting, chunking | `groupBy`, `sortedWith`, `chunked`, `windowed` |
| Null/blank checks | `isNullOrBlank`, `takeIf`, `takeUnless`, `requireNotNull` |
| String joining/formatting | `joinToString`, `buildString`, `String.format` with a `Locale` |
| Simple parsing | `kotlinx.serialization`, `java.time` parsers — not regex + `substring` |
| Synchronization primitives | `Mutex`, `StateFlow`/`SharedFlow`, `atomicfu` if already present |

Hand-rolling is allowed only for a measured hot path (allocate-free, no boxing) — and then with
a comment saying why the stdlib version was rejected.

## Change budget

Before a non-trivial change, state the cost: files touched, new types, new public API, migration
or not, test impact. If the change adds a persistence path, a new interface, or a new module for
something that one screen uses once — stop and pick the smaller shape.

A "small fix" that touches >10 files or adds a new layer is a design change; get agreement first.

## Dead code

When a feature is removed or replaced, sweep the whole chain in the same change-set:
UI → ViewModel → use case → repository → DAO → entity → mapper → strings/dimens/typography
tokens → tests.

- No unused public API "for later".
- No `@Suppress("unused")` or keep-rules to silence a finding.
- No destructive Room fallback to avoid writing a migration — write the migration.
- Deletions are not mixed with feature work; one change-set, one purpose.

## API availability

Before using an API you "remember", check it exists in the project's versions: the resolved
Compose/AndroidX/Room version, or the compileSdk level (`@RequiresApi`, `Build.VERSION.SDK_INT`).
If it is absent, say so as a limitation — do not silently write a look-alike substitute.

## One source per ban

Each banned pattern lives in exactly one place (the skill's rule list or the checker), and other
documents link to it. Duplicated bans drift and then contradict each other.
