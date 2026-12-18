package ru.procoins.reborn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * M3-схема ProCoins «Пульс» из material-color-utilities 0.2.6 (офлайн-генерация).
 * Дата генерации: 2026-12-17.
 *
 * Входы:
 * - primary-семейство и нейтрали — вариант Fidelity, seed #FF692D, contrastLevel=0,
 *   Match=выкл., blend off;
 * - secondary — кастомная тональная палитра от #FFD7C4, chroma 16 (blend off);
 * - tertiary — кастомная тональная палитра от #00A2C7, chroma 24 (blend off);
 * - error — кастомная тональная палитра от #CE2C31, chroma 84 (blend off).
 * Fixed-роли primary взяты из Fidelity, secondary/tertiary — из своих палитр
 * (тона 90/80/10/30).
 *
 * Сверено с согласованным прототипом «Пульс» (m3-scheme.json, styles.css) и
 * синхронизировано с каноническим HTML-прототипом
 * `dev/skills/procoins-html-mockup/prototype/styles.css`. Значения — результат
 * генерации: руками hex не подкручивать, новых зависимостей для генерации не добавлять.
 * Заданы **все 48 ролей** `ColorScheme` в обеих темах: незаданная роль молча падает в
 * baseline Material (фиолетовую), и её подхватывают `FilterChip`, `NavigationBar`,
 * `AlertDialog`, `Snackbar`, `HorizontalDivider`, `Switch`, `surfaceTint`.
 *
 * Семантика D1': доход → `AppColors.success`, бренд-заливки → `primaryContainer`,
 * расход и ошибки → `error`, `tertiary` — циан-декор. `AppColors` — расширение вне 48
 * ролей M3: success-роли не заменяют роли схемы.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFFAA3700),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFF692D),
    onPrimaryContainer = Color(0xFF5C1A00),
    inversePrimary = Color(0xFFFFB59B),
    secondary = Color(0xFF765848),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCA),
    onSecondaryContainer = Color(0xFF2B160A),
    tertiary = Color(0xFF3C6472),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC0E9FA),
    onTertiaryContainer = Color(0xFF001F28),
    background = Color(0xFFFFF8F6),
    onBackground = Color(0xFF261814),
    surface = Color(0xFFFFF8F6),
    onSurface = Color(0xFF261814),
    surfaceVariant = Color(0xFFFFDBCF),
    onSurfaceVariant = Color(0xFF5A4139),
    surfaceTint = Color(0xFFAA3700),
    inverseSurface = Color(0xFF3D2D28),
    inverseOnSurface = Color(0xFFFFEDE8),
    error = Color(0xFFBA1823),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD7),
    onErrorContainer = Color(0xFF410004),
    outline = Color(0xFF8E7167),
    outlineVariant = Color(0xFFE2BFB4),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFF8F6),
    surfaceDim = Color(0xFFEED5CC),
    surfaceContainer = Color(0xFFFFE9E3),
    surfaceContainerHigh = Color(0xFFFDE3DA),
    surfaceContainerHighest = Color(0xFFF7DDD5),
    surfaceContainerLow = Color(0xFFFFF1EC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    primaryFixed = Color(0xFFFFDBCF),
    primaryFixedDim = Color(0xFFFFB59B),
    onPrimaryFixed = Color(0xFF380D00),
    onPrimaryFixedVariant = Color(0xFF822800),
    secondaryFixed = Color(0xFFFFDBCA),
    secondaryFixedDim = Color(0xFFE6BEAB),
    onSecondaryFixed = Color(0xFF2B160A),
    onSecondaryFixedVariant = Color(0xFF5C4032),
    tertiaryFixed = Color(0xFFC0E9FA),
    tertiaryFixedDim = Color(0xFFA4CDDD),
    onTertiaryFixed = Color(0xFF001F28),
    onTertiaryFixedVariant = Color(0xFF234C5A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB59B),
    onPrimary = Color(0xFF5C1A00),
    primaryContainer = Color(0xFFFF692D),
    onPrimaryContainer = Color(0xFF5C1A00),
    inversePrimary = Color(0xFFAA3700),
    secondary = Color(0xFFE6BEAB),
    onSecondary = Color(0xFF432B1D),
    secondaryContainer = Color(0xFF5C4032),
    onSecondaryContainer = Color(0xFFFFDBCA),
    tertiary = Color(0xFFA4CDDD),
    onTertiary = Color(0xFF053542),
    tertiaryContainer = Color(0xFF234C5A),
    onTertiaryContainer = Color(0xFFC0E9FA),
    background = Color(0xFF1D100C),
    onBackground = Color(0xFFF7DDD5),
    surface = Color(0xFF1D100C),
    onSurface = Color(0xFFF7DDD5),
    surfaceVariant = Color(0xFF5A4139),
    onSurfaceVariant = Color(0xFFE2BFB4),
    surfaceTint = Color(0xFFFFB59B),
    inverseSurface = Color(0xFFF7DDD5),
    inverseOnSurface = Color(0xFF3D2D28),
    error = Color(0xFFFFB3AE),
    onError = Color(0xFF68000B),
    errorContainer = Color(0xFF930014),
    onErrorContainer = Color(0xFFFFDAD7),
    outline = Color(0xFFA98A80),
    outlineVariant = Color(0xFF5A4139),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF463530),
    surfaceDim = Color(0xFF1D100C),
    surfaceContainer = Color(0xFF2A1C17),
    surfaceContainerHigh = Color(0xFF362721),
    surfaceContainerHighest = Color(0xFF41312C),
    surfaceContainerLow = Color(0xFF261814),
    surfaceContainerLowest = Color(0xFF170B07),
    primaryFixed = Color(0xFFFFDBCF),
    primaryFixedDim = Color(0xFFFFB59B),
    onPrimaryFixed = Color(0xFF380D00),
    onPrimaryFixedVariant = Color(0xFF822800),
    secondaryFixed = Color(0xFFFFDBCA),
    secondaryFixedDim = Color(0xFFE6BEAB),
    onSecondaryFixed = Color(0xFF2B160A),
    onSecondaryFixedVariant = Color(0xFF5C4032),
    tertiaryFixed = Color(0xFFC0E9FA),
    tertiaryFixedDim = Color(0xFFA4CDDD),
    onTertiaryFixed = Color(0xFF001F28),
    onTertiaryFixedVariant = Color(0xFF234C5A),
)

@Composable
fun ProCoinsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Expressive-ядро (AGENTS.md §6): пружинная физика `MotionScheme.expressive()` вместо
    // фиксированных tween по умолчанию. Палитра, типографика и геометрия — проектные.
    CompositionLocalProvider(LocalAppColors provides appColorsFor(darkTheme)) {
        MaterialExpressiveTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            motionScheme = MotionScheme.expressive(),
            shapes = Shapes(),
            typography = AppTypography,
            content = content,
        )
    }
}
