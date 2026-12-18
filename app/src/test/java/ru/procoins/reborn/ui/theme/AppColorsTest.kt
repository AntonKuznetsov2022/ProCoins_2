package ru.procoins.reborn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.ui.ComposeTestBase

/** «Пульс»: ключевые роли палитры и семантика success из темы приложения. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppColorsTest : ComposeTestBase() {

    @Test
    fun lightThemeExposesPulseRolesAndSuccess() {
        val snapshot = themeSnapshot(darkTheme = false)
        assertEquals(Color(0xFFAA3700), snapshot.scheme.primary)
        assertEquals(Color(0xFFFF692D), snapshot.scheme.primaryContainer)
        assertEquals(Color(0xFFFFF8F6), snapshot.scheme.surface)
        assertEquals(Color(0xFFBA1823), snapshot.scheme.error)
        assertEquals(
            AppColors(
                success = Color(0xFF1A6B46),
                onSuccess = Color(0xFFFFFFFF),
                successContainer = Color(0xFFA5F3C3),
                onSuccessContainer = Color(0xFF002111),
            ),
            snapshot.appColors,
        )
    }

    @Test
    fun darkThemeExposesPulseRolesAndSuccess() {
        val snapshot = themeSnapshot(darkTheme = true)
        assertEquals(Color(0xFFFFB59B), snapshot.scheme.primary)
        assertEquals(Color(0xFFFF692D), snapshot.scheme.primaryContainer)
        assertEquals(Color(0xFF1D100C), snapshot.scheme.surface)
        assertEquals(Color(0xFFFFB3AE), snapshot.scheme.error)
        assertEquals(
            AppColors(
                success = Color(0xFF89D7A8),
                onSuccess = Color(0xFF003921),
                successContainer = Color(0xFF005231),
                onSuccessContainer = Color(0xFFA5F3C3),
            ),
            snapshot.appColors,
        )
    }

    private fun themeSnapshot(darkTheme: Boolean): Snapshot {
        var snapshot: Snapshot? = null
        compose.setContent {
            ProCoinsTheme(darkTheme = darkTheme) {
                snapshot = Snapshot(MaterialTheme.colorScheme, MaterialTheme.appColors)
            }
        }
        compose.waitForIdle()
        return checkNotNull(snapshot) { "ProCoinsTheme не выполнил content" }
    }

    private data class Snapshot(
        val scheme: androidx.compose.material3.ColorScheme,
        val appColors: AppColors,
    )
}
