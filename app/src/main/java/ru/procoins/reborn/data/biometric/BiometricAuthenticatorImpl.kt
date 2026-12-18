package ru.procoins.reborn.data.biometric

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import ru.procoins.reborn.domain.repository.BiometricAuthenticator
import ru.procoins.reborn.domain.repository.BiometricOutcome
import ru.procoins.reborn.domain.repository.BiometricRequest
import ru.procoins.reborn.domain.repository.BiometricStatus
import kotlin.coroutines.resume

/**
 * Системный диалог биометрии. Создаётся на Activity (а не в `AppContainer`): `BiometricPrompt`
 * привязан к её жизненному циклу и не переживает пересоздание.
 *
 * Проверяется `BIOMETRIC_WEAK`, чтобы работали и слабые сканеры (дешёвые устройства, лицо),
 * и не требовался `CryptoObject`.
 */
class BiometricAuthenticatorImpl(
    private val activity: FragmentActivity,
) : BiometricAuthenticator {

    override suspend fun authenticate(request: BiometricRequest): BiometricOutcome =
        suspendCancellableCoroutine { continuation ->
            val prompt = BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult,
                    ) {
                        if (continuation.isActive) continuation.resume(BiometricOutcome.Success)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (!continuation.isActive) return
                        continuation.resume(
                            if (errorCode in CANCEL_CODES) {
                                BiometricOutcome.Cancelled
                            } else {
                                BiometricOutcome.Failed
                            }
                        )
                    }
                },
            )
            continuation.invokeOnCancellation { prompt.cancelAuthentication() }
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(request.title)
                    .setSubtitle(request.subtitle)
                    .setNegativeButtonText(request.cancelLabel)
                    .setAllowedAuthenticators(AUTHENTICATORS)
                    .build()
            )
        }

    companion object {
        private const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_WEAK

        /** Пользователь сам закрыл диалог — это не «отпечаток не распознан». */
        private val CANCEL_CODES = setOf(
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_CANCELED,
        )

        /**
         * Проверка «есть сканер и он настроен» без Activity: `BiometricManager` работает от
         * любого `Context`. Это binder-вызов, поэтому экран не должен делать его в композиции —
         * только из ViewModel на фоновом диспетчере.
         */
        fun statusOf(context: Context): BiometricStatus =
            when (BiometricManager.from(context).canAuthenticate(AUTHENTICATORS)) {
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.Available
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.NoHardware
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NotEnrolled
                else -> BiometricStatus.Unavailable
            }
    }
}
