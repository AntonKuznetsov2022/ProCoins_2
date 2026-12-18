plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.androidx.baselineprofile)
}

/**
 * Генератор Baseline-профиля. Гоняет приложение на подключённом устройстве и записывает
 * правила в `app/src/benchmark/generated/baselineProfiles`; дальше их потребляет R8 при
 * сборке release и benchmark. Запуск: `./gradlew :app:generateBaselineProfile`.
 */
android {
    namespace = "ru.procoins.reborn.baselineprofile"
    compileSdk = 37

    defaultConfig {
        minSdk = 29
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Профиль снимается с :app; устройство — подключённый телефон с API 33+ (root не нужен).
    targetProjectPath = ":app"
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.benchmark.macro.junit4)
    implementation(libs.junit)
}
