# Known platform traps (dated)

Facts that cannot be derived from the docs: they come from a build failing in a specific
version combination. Each entry is **symptom → cause → fix**, verified on the date shown.

Add an entry only after reproducing it. When a fix makes the entry obsolete, delete it instead
of keeping "historical" notes.

---

## 1. Compose UI tests crash on compileSdk 37 with Espresso < 3.7.0

**Symptom:** every Compose UI test dies in `Espresso.onIdle` / `androidx.test.espresso` init;
instrumented run aborts before the first assertion.
**Cause:** Espresso ≤ 3.6.1 resolves `InputManager.getInstance()` reflectively; the hidden method
is gone on Android 16/17 (API 36/37).
**Fix:** pin `androidx.test.espresso:espresso-core:3.7.0+` in the catalog (and make sure the BOM
or `ui-test-junit4` does not drag an older one transitively). Verified 2026-11.

## 2. `Task 'lintVitalAnalyzeBenchmark' not found` / "Selection failed"

**Symptom:** `./gradlew :app:assembleBenchmark -x lintVitalAnalyzeBenchmark` fails before
compiling.
**Cause:** AGP 9.4+ does not register that task, and `-x` on a missing task is a hard error.
**Fix:** drop the `-x`; if you need to skip lint, exclude an existing task or disable it in the
DSL. Verified 2026-11 (AGP 9.4.0).

## 3. `Task 'testDebugUnitTest' not found`

**Symptom:** the standard test command fails, although tests exist.
**Cause:** `android.testBuildType = "uiTest"` (or a flavor) renames the unit-test task; the
aggregate is `:app:test`, the concrete one is `:app:testUiTestUnitTest`.
**Fix:** discover with `./gradlew :app:tasks --all | grep -i test`; `--tests` only works on the
concrete `AndroidUnitTest` task, never on `:app:test`.

## 4. `Dependency 'androidx.compose.*' requires compileSdk 37`

**Symptom:** build fails while compiling resources/Compose with compileSdk 36.
**Cause:** Compose 1.12+ (BOM 2026.08+) requires API 37.
**Fix:** `compileSdk = 37` (or the block DSL with a minor level). `targetSdk` can stay at the
Play floor (36) — raising `compileSdk` does not force a `targetSdk` bump.

## 5. `The 'org.jetbrains.kotlin.android' plugin is no longer required…`

**Symptom:** sync fails immediately after adding the Kotlin Android plugin.
**Cause:** AGP 9 compiles Kotlin itself.
**Fix:** remove the plugin from the root build file, module and catalog. Do not "fix" this by
pinning an older AGP.

## 6. KSP version mismatch after upgrading Kotlin

**Symptom:** `ksp-2.4.21-x.y.z` cannot be resolved.
**Cause:** KSP moved to independent semver at 2.3.0 — the `<kotlin>-<ksp>` scheme is gone.
**Fix:** use a plain KSP version (`2.3.13`), not one derived from the Kotlin version.

## 7. R8 strips constructors after a keep rule

**Symptom:** `NoSuchMethodException: <init>()` in release only, class present in the APK.
**Cause:** AGP 9 / R8 full mode no longer implies `<init>()` when a class is kept.
**Fix:** `-keep class com.example.Foo { <init>(); }`, and verify with `assembleRelease`, not
only debug.

## 8. Room schema files disappear between builds

**Symptom:** `exportSchema = true` but no `schemas/` directory in the repo; migration tests
cannot find a schema.
**Cause:** the schema is written into a build directory that gets cleaned.
**Fix:** apply the `androidx.room` Gradle plugin and set
`room { schemaDirectory("$projectDir/schemas") }`; commit the folder.

## 9. `compileSdk = 37.1` does not compile

**Symptom:** unresolved `minorApiLevel`, or an `Int` expected error.
**Cause:** the SDK minor level is not an `Int` property.
**Fix:** the block DSL (AGP 9.3+):
`compileSdk { version = release(37) { minorApiLevel = 1 } }`. `targetSdk` has no minor level.

## 10. Navigation route API does not exist

**Symptom:** `composable<T>` / `toRoute<T>()` unresolved, or `NavDisplay` unresolved.
**Cause:** Nav2 and Nav3 are different libraries with different route APIs (`NavHost` +
`composable<T>` vs `NavDisplay` + back stack).
**Fix:** check which one the project uses before writing navigation code; the route helpers do
not transfer between them.
