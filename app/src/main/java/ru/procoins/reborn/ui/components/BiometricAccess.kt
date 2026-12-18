package ru.procoins.reborn.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import ru.procoins.reborn.domain.repository.BiometricAuthenticator
import ru.procoins.reborn.ui.LocalContainer

/**
 * Биометрия привязана к Activity (`BiometricPrompt` живёт в её жизненном цикле), поэтому
 * authenticator создаётся на экран. Реализацию знает `AppContainer`: экран работает
 * только с доменным портом и не импортирует `data`.
 */
@Composable
fun rememberBiometricAuthenticator(): BiometricAuthenticator? {
    val context = LocalContext.current
    val container = LocalContainer.current
    val activity = remember(context) { context.findFragmentActivity() }
    return remember(activity, container) { activity?.let(container::biometricAuthenticator) }
}
