package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {

    @Test
    fun `пустое значение из хранилища означает как в системе`() {
        assertEquals(ThemeMode.System, ThemeMode.ofStored(null))
        assertEquals(ThemeMode.System, ThemeMode.ofStored(""))
    }

    @Test
    fun `сохранённое имя enum читается обратно`() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(mode, ThemeMode.ofStored(mode.name))
        }
    }

    @Test
    fun `неизвестное значение не роняет тему`() {
        assertEquals(ThemeMode.System, ThemeMode.ofStored("sepia"))
        assertEquals(ThemeMode.System, ThemeMode.ofStored("light "))
    }
}
