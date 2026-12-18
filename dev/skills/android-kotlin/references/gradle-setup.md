# Gradle, AGP and toolchain setup

The catalog and the `build.gradle.kts` blocks below are a generic 2026 stack, including Hilt,
Navigation 3 and `targetSdk 36`. This repository does not use them. Versions, plugins and the
test task come from `gradle/libs.versions.toml` and `dev/AGENTS.md` §1–§2. Do not paste Hilt,
kapt, or a new dependency into `:app` to match a block here.

Verified against stable releases as of **2026-11-03**. Toolchain versions move fast and
AGP/Kotlin/Compose must move together — re-check the table before locking a new project
(`./gradlew --version`, and the AGP metadata at
<https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml>).

## Version baseline

| Piece | Version | Note |
|---|---|---|
| Android Gradle Plugin | **9.5.0** | 9.x line; `9.6.0-alpha02` is the newest preview |
| Gradle | **9.8.2** | AGP 9.5 requires ≥ 9.6.0 |
| Kotlin | **2.4.21** | K2 only; 2.5.0 planned for Dec 2026 |
| Compose compiler | = Kotlin version | plugin `org.jetbrains.kotlin.plugin.compose` |
| Compose BOM | **2026.09.00** | Compose 1.12.1, Material3 1.4.0 |
| KSP | **2.3.13** | semver since 2.3.0 — no longer `<kotlin>-<ksp>` |
| JDK (build) | **17** | AGP requires and defaults to 17 |
| compileSdk | **37** | Android 17; Compose 1.12 requires it |
| targetSdk | **36** | Google Play floor since 2026-08-31 |
| minSdk | **24** (26 pragmatic) | AndroidX baseline is 24 |
| kotlinx-coroutines | 1.11.0 | |
| Hilt / androidx.hilt | 2.60.1 / 1.4.0 | KSP-based |
| Room | 2.8.5 (Room 3: `androidx.room3` 3.0.3) | |
| Navigation | 2.10.2 / Navigation 3 1.2.0 | Nav3 is stable, not preview |
| WorkManager / DataStore / Paging | 2.12.0 / 1.3.0 / 3.5.3 | |

**Compile/target split.** Compose 1.12 needs `compileSdk = 37`, but Play still only requires
`targetSdk = 36`. Set both explicitly — do not rely on AGP 9's new default where `targetSdk`
follows `compileSdk`.

## Hard rules for AGP 9 (this is where old tutorials fail)

1. **Do not apply `org.jetbrains.kotlin.android`.** AGP 9 compiles Kotlin itself; applying the
   plugin fails with *"The 'org.jetbrains.kotlin.android' plugin is no longer required for
   Kotlin support since AGP 9.0."* Remove it from the root build file, the module, and the
   version catalog.
2. **No `kotlinOptions {}`, no `composeOptions {}`, no `kotlinCompilerExtensionVersion`.**
   Use the top-level `kotlin { compilerOptions { } }` block if you need compiler flags;
   `jvmTarget` is inherited from `android.compileOptions.targetCompatibility`.
3. **Do not use `kotlin-kapt`.** The Kotlin kapt plugin is incompatible with built-in Kotlin.
   Use KSP for Room, Hilt and anything else annotation-processed. A legacy module can keep kapt
   temporarily through AGP's bridge plugin `com.android.legacy-kapt` (versioned with AGP), but a
   new module must not introduce it.
4. **`buildFeatures { compose = true }` is still required**, in addition to applying the
   compose compiler plugin.
5. **AGP 9 default changes to remember:** new DSL only (no `applicationVariants`), resource
   shrinking folded into R8, `getDefaultProguardFile()` accepts only
   `proguard-android-optimize.txt`, `resValues`/`shaders` build features off, R8 `-keep class`
   no longer implies keeping the constructor.
6. **Release builds must be minified and shrunk.** Debug-only R8 verification is how shrinker
   crashes reach production.
7. **Minor SDK levels use the block DSL** (AGP 9.3+). `compileSdk = 37` still works, but a
   `.1` minor is expressed as:

   ```kotlin
   android {
       compileSdk { version = release(37) { minorApiLevel = 1 } }
   }
   ```

   `targetSdk` has no minor-level DSL yet — set the major value.
8. **Room schemas need the Room Gradle plugin** (`androidx.room`), otherwise `exportSchema`
   writes into a build directory that gets wiped:

   ```kotlin
   plugins { alias(libs.plugins.room) }
   room { schemaDirectory("$projectDir/schemas") }
   ```

## Files to emit for a new single-module app

### `gradle/libs.versions.toml`

```toml
[versions]
agp = "9.5.0"
kotlin = "2.4.21"
ksp = "2.3.13"
composeBom = "2026.09.00"
coreKtx = "1.19.1"
activityCompose = "1.13.0"
lifecycle = "2.11.0"
navigation = "2.10.2"
room = "2.8.5"
work = "2.12.0"
datastore = "1.3.0"
paging = "3.5.3"
hilt = "2.60.1"
androidxHilt = "1.4.0"
coroutines = "1.11.0"
serialization = "1.12.0"
junit = "4.13.2"
turbine = "1.2.1"
androidxTestExt = "1.3.0"
# Espresso < 3.7.0 reflects on InputManager.getInstance(), removed in Android 16/17:
# every Compose UI test dies in Espresso.onIdle on compileSdk 37. Pin 3.7.0+.
espresso = "3.7.0"
robolectric = "4.17"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-compose-ui-test-junit4 = { group = "androidx.compose.ui", name = "ui-test-junit4" }
androidx-compose-ui-test-manifest = { group = "androidx.compose.ui", name = "ui-test-manifest" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigation" }
androidx-room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
androidx-room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
androidx-room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
androidx-work-runtime-ktx = { group = "androidx.work", name = "work-runtime-ktx", version.ref = "work" }
androidx-datastore = { group = "androidx.datastore", name = "datastore", version.ref = "datastore" }
androidx-paging-runtime = { group = "androidx.paging", name = "paging-runtime", version.ref = "paging" }
hilt-android = { group = "com.google.dagger", name = "hilt-android", version.ref = "hilt" }
hilt-compiler = { group = "com.google.dagger", name = "hilt-compiler", version.ref = "hilt" }
androidx-hilt-navigation-compose = { group = "androidx.hilt", name = "hilt-navigation-compose", version.ref = "androidxHilt" }
kotlinx-coroutines-android = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutines" }
kotlinx-serialization-json = { group = "org.jetbrains.kotlinx", name = "kotlinx-serialization-json", version.ref = "serialization" }
junit = { module = "junit:junit", version.ref = "junit" }
turbine = { group = "app.cash.turbine", name = "turbine", version.ref = "turbine" }
androidx-test-ext-junit = { group = "androidx.test.ext", name = "junit-ktx", version.ref = "androidxTestExt" }
androidx-espresso-core = { group = "androidx.test.espresso", name = "espresso-core", version.ref = "espresso" }
robolectric = { group = "org.robolectric", name = "robolectric", version.ref = "robolectric" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
android-library = { id = "com.android.library", version.ref = "agp" }
compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
hilt = { id = "com.google.dagger.hilt.android", version.ref = "hilt" }
room = { id = "androidx.room", version.ref = "room" }
```

Note there is deliberately no `kotlin-android` entry.

### `settings.gradle.kts`

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "MyApp"
include(":app")
```

### Root `build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
```

### `app/build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

android {
    namespace = "com.example.myapp"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.myapp"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            // AGP 9 folds resource shrinking into R8. On AGP versions that still expose
            // the flag, add: isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
```

### `gradle.properties`

```properties
org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8
org.gradle.parallel=true
org.gradle.caching=true
org.gradle.configuration-cache=true
android.useAndroidX=true
```

Do not add `android.nonTransitiveRClass=true`, `android.builtInKotlin=true`, or
`android.newDsl=true` in a new AGP 9 project — those are already the defaults.

### `app/proguard-rules.pro`

```proguard
# R8 full mode is the default. AGP 9 no longer keeps a class's <init>() implicitly:
#   -keep class com.example.Foo            ->  -keep class com.example.Foo { <init>(); }
# Room, Hilt, kotlinx.serialization and Compose ship consumer rules — do not copy them.
# Only app-specific reflection targets belong here.
```

### Wrapper

`gradle/wrapper/gradle-wrapper.properties` must point at `gradle-9.8.2-bin.zip`
(AGP 9.5 requires Gradle ≥ 9.6.0). Generate it with
`gradle wrapper --gradle-version 9.8.2 --distribution-type bin`.

## Verification without Android Studio

A machine with JDK 17+, `ANDROID_HOME` (or `local.properties` with `sdk.dir`) and the platform
installed can build and test headlessly:

```bash
./gradlew --version                       # JDK and Gradle actually in use
./gradlew :app:assembleDebug              # compiles Kotlin/Compose/resources
./gradlew :app:testDebugUnitTest          # JVM unit tests
./gradlew :app:lintDebug                  # report: app/build/reports/lint-results-debug.html
./gradlew :app:assembleRelease            # proves R8 + keep rules
./gradlew :app:dependencies --configuration debugRuntimeClasspath   # version conflicts
```

Installing what is missing (the SDK CLI is migrating to `android sdk ...`, but `sdkmanager`
still works):

```bash
sdkmanager --sdk_root="$ANDROID_HOME" "platform-tools" "platforms;android-37" "build-tools;36.0.0"
yes | sdkmanager --licenses
```

## Failure → cause

| Symptom | Cause / fix |
|---|---|
| `SDK location not found` | No `ANDROID_HOME`/`ANDROID_SDK_ROOT` and no `local.properties` `sdk.dir`. |
| `Failed to find target with hash string 'android-37'` | Platform 37 not installed — `sdkmanager "platforms;android-37"`. |
| `Android Gradle plugin requires Java 17` / `Unsupported class file major version` | Daemon running on an older JDK — set `JAVA_HOME` or `org.gradle.java.home`. |
| `The 'org.jetbrains.kotlin.android' plugin is no longer required…` | Remove the kotlin-android plugin everywhere (root, module, catalog). |
| `Compose Compiler plugin is required` / no `Composer` found | Missing `org.jetbrains.kotlin.plugin.compose`, or its version differs from Kotlin. |
| Annotation processor never runs | Declared with `kapt(...)`/`annotationProcessor(...)` instead of `ksp(...)`. |
| `Unsupported metadata version` in R8 | AGP/R8 older than the Kotlin version — move AGP to the matching minor. |
| No Kotlin compile task for a module | Module has no Kotlin sources, or `enableKotlin = false`. |
| `Cannot resolve symbol` only in release | Missing keep rule, or a `debugImplementation`-only dependency used in `main`. |
| `Task 'testDebugUnitTest' not found` | A custom `testBuildType`/flavor — use `:app:test` or the concrete `:app:testXxxUnitTest`; `--tests` only works on the concrete task. |
| `Selection failed… Task 'lintVitalAnalyzeBenchmark' not found` | AGP 9.4+ does not register that task — drop `-x lintVitalAnalyzeBenchmark` instead of excluding it. |
| `No matching tests found` / filter ignored | `--tests` was put on the `:app:test` lifecycle task instead of the unit-test task. |

## Multi-module and CI extras

- **Version catalog** from day one. **Convention plugins** in `build-logic/` (included build)
  once there are 5+ modules — see the Now in Android repository for the canonical layout.
- **Baseline profiles**: `androidx.benchmark:benchmark-macro-junit4` + `profileinstaller`,
  generated with `./gradlew :app:generateBaselineProfile` from a non-minified variant.
- **Dependency verification** for CI: `./gradlew --write-verification-metadata sha256 help`.
- **Configuration cache** is on; a build that breaks it is a build that will be slow forever.
- **CI order**: `assembleDebug` → `testDebugUnitTest` → `lintDebug` → `assembleRelease`
  (the last one catches shrinker/keep-rule errors that debug never sees).
