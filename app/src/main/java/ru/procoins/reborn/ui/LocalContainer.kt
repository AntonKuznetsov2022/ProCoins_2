package ru.procoins.reborn.ui

import androidx.compose.runtime.staticCompositionLocalOf
import ru.procoins.reborn.di.AppContainer

val LocalContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer не предоставлен")
}
