package ru.procoins.reborn.domain.repository

/** Доступность биометрии на устройстве. */
enum class BiometricStatus {
    Available,
    NoHardware,
    NotEnrolled,
    Unavailable,
}

/** Тексты системного диалога приходят из UI-слоя: домен не знает о ресурсах. */
data class BiometricRequest(
    val title: String,
    val subtitle: String,
    val cancelLabel: String,
)

/** Итог системного диалога: отмена пользователем — не ошибка распознавания. */
enum class BiometricOutcome {
    Success,
    Failed,
    Cancelled,
}

/**
 * Системный диалог отпечатка/лица. Порт в `domain`, реализация — в `data/biometric`.
 */
interface BiometricAuthenticator {

    suspend fun authenticate(request: BiometricRequest): BiometricOutcome
}
