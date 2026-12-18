import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.baselineprofile)
}

// Задачи проверок (покрытие по слоям, маркер R8-аудита) вынесены в dev/checks.
apply(from = rootProject.file("dev/checks/app-checks.gradle.kts"))

/**
 * Токен proverkacheka берётся из `local.properties` (файл не коммитится), чтобы временная схема
 * «всё в APK» работала без правки кода. Пустое значение включает демо-позиции вместо сети.
 */
val localProperties: Properties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

val receiptToken: String = localProperties.getProperty("receipt.token", "").trim()

/** Бесплатный тариф провайдера — 15 чеков в сутки; можно изменить в `local.properties`. */
val receiptDailyLimit: Int = localProperties.getProperty("receipt.daily.limit", "")
    .trim()
    .toIntOrNull()
    ?: 15

/** `-PdeadCodeAudit`: release без оптимизаций и `usage.txt` для аудита мёртвого кода. */
val deadCodeAudit = providers.gradleProperty("deadCodeAudit").isPresent

android {
    namespace = "ru.procoins.reborn"
    compileSdk = 37

    defaultConfig {
        applicationId = "ru.procoins.reborn"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        // Пустой токен → приложение берёт демо-позиции и не ходит в сеть.
        buildConfigField("String", "RECEIPT_TOKEN", "\"$receiptToken\"")
        buildConfigField(
            "String",
            "RECEIPT_API_URL",
            "\"https://proverkacheka.com/api/v1/check/get\"",
        )
        // Суточный лимит провайдера: приложение само не даёт уйти лишнему запросу.
        buildConfigField("int", "RECEIPT_DAILY_LIMIT", receiptDailyLimit.toString())
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // Покрытие JVM-тестов: отчёт собирает createDebugUnitTestCoverageReport.
            enableUnitTestCoverage = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Аудит мёртвого кода: без оптимизаций R8 не встраивает и не сливает члены,
            // поэтому usage.txt перечисляет только действительно недостижимое.
            if (deadCodeAudit) {
                proguardFiles(rootProject.file("dev/checks/proguard-dead-code-audit.pro"))
            }
            // Локальная сборка для телефона: без релизного ключа APK не установить, а заводить
            // ключ ради повседневной версии незачем. С `-PdebugSign` release подписывается
            // debug-ключом: та же подпись, что у debug, поэтому ставится поверх без потери базы.
            // Без флага (публикационная сборка) остаётся неподписанной, как раньше.
            if (providers.gradleProperty("debugSign").isPresent) {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    // Версия инструмента покрытия задаётся в libs.versions.toml и применяется к агенту и отчёту.
    testCoverage {
        jacocoVersion = libs.versions.jacoco.get()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }

    testOptions {
        unitTests {
            // Room in-memory в JVM-тестах слоя данных открывает настоящую SQLite через Robolectric.
            isIncludeAndroidResources = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        // Гейт качества (AGENTS.md §10): предупреждение компилятора — ошибка сборки.
        allWarningsAsErrors.set(true)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Robolectric загружает классы приложения своим sandbox-загрузчиком без SourceFile; по умолчанию
// JaCoCo пропускает такие классы, и тесты слоя данных не попадают в отчёт (0 %). Включаем
// инструментирование классов без location и отсекаем классы JDK, которые нам не принадлежат.
afterEvaluate {
    tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
        extensions.findByType(org.gradle.testing.jacoco.plugins.JacocoTaskExtension::class.java)?.apply {
            isIncludeNoLocationClasses = true
            excludes = listOf("jdk.internal.*")
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    // Fragment пинится явно: biometric 1.1.0 тянет fragment 1.2.5, а он отвергает любые
    // requestCode с битами выше 16-го. Activity 1.13.0 генерирует коды начиная с 0x10000,
    // из-за чего падал запуск ActivityResult-контрактов из FragmentActivity (кнопка Google).
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)
    // Пустая Activity для createComposeRule() в JVM-тестах (androidTest в проекте нет).
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.biometric)
    implementation(libs.play.services.base)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)

    // Сканер QR чека: CameraX для превью, ML Kit — офлайн-распознавание штрихкодов.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)

    // Профиль ставится на устройстве при установке, на API < 33 его ставит эта библиотека.
    implementation(libs.androidx.profileinstaller)
    // Генератор Baseline-профиля (модуль :baselineprofile), см. dev/APK.md.
    baselineProfile(project(":baselineprofile"))

    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)

    // Compose UI-тесты экранов и компонентов на JVM через Robolectric (AGENTS.md §14).
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    // Пин Espresso ≥ 3.7.0: иначе Compose-тесты падают на compileSdk 37.
    testImplementation(libs.androidx.espresso.core)
}
