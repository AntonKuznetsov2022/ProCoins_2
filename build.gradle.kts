plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.androidx.baselineprofile) apply false
}

// Механические правила проекта, аудит мёртвого кода и мёртвых проверок вынесены сюда.
apply(from = "dev/checks/root-checks.gradle.kts")
