package ru.procoins.reborn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Семантические цвета вне 48 ролей M3: доход (success). Seed #2B9A66,
 * тональная палитра chroma 40, M3-тона: 40/80 — success, 90/30 — контейнеры.
 * Контраст: light 6.49/13.22, dark 7.68/7.20 (см. BRD-05 §6).
 *
 * Все четыре роли — контракт семантической палитры (§6 `AGENTS.md`): производство сейчас
 * читает только `success`, остальные закреплены `AppColorsTest` и не считаются мёртвыми.
 */
@Immutable
data class AppColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
)

private val LightAppColors = AppColors(
    success = Color(0xFF1A6B46),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFA5F3C3),
    onSuccessContainer = Color(0xFF002111),
)

private val DarkAppColors = AppColors(
    success = Color(0xFF89D7A8),
    onSuccess = Color(0xFF003921),
    successContainer = Color(0xFF005231),
    onSuccessContainer = Color(0xFFA5F3C3),
)

internal val LocalAppColors = staticCompositionLocalOf { LightAppColors }

internal fun appColorsFor(darkTheme: Boolean): AppColors = if (darkTheme) DarkAppColors else LightAppColors

/** Доступ из экранов: `MaterialTheme.appColors.success`. */
val MaterialTheme.appColors: AppColors
    @Composable
    @ReadOnlyComposable
    get() = LocalAppColors.current
