package ru.procoins.reborn.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.fragment.app.FragmentActivity

/**
 * Ближайшая Activity из контекста Compose-вью: окно, insets и системные API требуют её.
 * `LocalView.current.context` бывает обёрнут темой — идём по цепочке `baseContext`.
 */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** Ближайшая `FragmentActivity` — для `BiometricPrompt` и `BiometricManager`. */
fun Context.findFragmentActivity(): FragmentActivity? = findActivity() as? FragmentActivity
