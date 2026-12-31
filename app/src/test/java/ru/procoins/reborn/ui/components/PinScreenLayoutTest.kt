package ru.procoins.reborn.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.ui.ComposeTestBase

/**
 * Единый каркас экранов с кодом: слоты подсказки и футера зарезервированы, поэтому смена
 * заголовка, появление подсказки/кнопки и ожидание входа не двигают точки и клавиатуру.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1000dp-xxhdpi")
class PinScreenLayoutTest : ComposeTestBase() {

    @Test
    fun keypadAndDotsDoNotShiftBetweenStates() {
        var title by mutableStateOf("Введите 4 цифры")
        var subtitle by mutableStateOf("")
        var footerVisible by mutableStateOf(false)
        setContent {
            PinScreenLayout(
                title = title,
                subtitle = subtitle,
                entered = 1,
                total = 4,
                error = "",
                onDigit = {},
                onBackspace = {},
                footer = {
                    if (footerVisible) Text("Кнопка")
                },
            )
        }

        val baseKeyTop = keyTop()
        val baseDotsTop = dotsTop()

        compose.runOnIdle {
            title = "Введите код ещё раз"
            subtitle = "Данные на этом устройстве защищены"
            footerVisible = true
        }
        compose.waitForIdle()
        assertEquals(baseKeyTop, keyTop(), EPSILON)
        assertEquals(baseDotsTop, dotsTop(), EPSILON)

        compose.runOnIdle {
            title = "Введите код"
            subtitle = ""
            footerVisible = false
        }
        compose.waitForIdle()
        assertEquals(baseKeyTop, keyTop(), EPSILON)
        assertEquals(baseDotsTop, dotsTop(), EPSILON)
    }

    private fun keyTop(): Float =
        compose.onNodeWithTag("lock_key_1").fetchSemanticsNode().boundsInRoot.top

    private fun dotsTop(): Float =
        compose.onNodeWithTag("lock_pin_dots").fetchSemanticsNode().boundsInRoot.top

    private companion object {
        const val EPSILON = 0.5f
    }
}
