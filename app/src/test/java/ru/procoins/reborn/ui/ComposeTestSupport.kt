package ru.procoins.reborn.ui

import android.content.Context
import androidx.annotation.ArrayRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import ru.procoins.reborn.ui.theme.ProCoinsTheme

/**
 * Общая обвязка Compose UI-тестов на JVM (§14): тема приложения, экран телефона по умолчанию
 * и доступ к строкам из `strings.xml`. Тесты поведения, без проверки пикселей.
 */
abstract class ComposeTestBase {

    @get:Rule
    val compose: ComposeContentTestRule = createComposeRule()

    protected fun setContent(content: @Composable () -> Unit) {
        compose.setContent {
            ProCoinsTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize()) {
                    content()
                }
            }
        }
    }

    protected fun text(@StringRes id: Int, vararg args: Any): String =
        context().getString(id, *args)

    protected fun plural(@PluralsRes id: Int, quantity: Int, vararg args: Any): String =
        context().resources.getQuantityString(id, quantity, *args)

    protected fun strings(@ArrayRes id: Int): Array<String> =
        context().resources.getStringArray(id)

    private fun context(): Context = ApplicationProvider.getApplicationContext()
}
