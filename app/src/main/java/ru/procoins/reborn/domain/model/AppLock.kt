package ru.procoins.reborn.domain.model

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Локальный замок приложения: код (PIN) и разрешение на биометрию.
 * Замок не связан с аккаунтом procoins.ru — он защищает данные на конкретном устройстве.
 */
data class AppLockSettings(
    val enabled: Boolean = false,
    val pinHash: String = "",
    val salt: String = "",
    val pinLength: Int = 0,
    val iterations: Int = PinHasher.DEFAULT_ITERATIONS,
    val biometricEnabled: Boolean = false,
) {
    /** Код задан и включён — приложение спрашивает код или отпечаток при запуске. */
    val hasPin: Boolean get() = enabled && pinHash.isNotBlank() && salt.isNotBlank()
}

/** Почему код не принят. Текст выбирает UI-слой (`UiText`). */
enum class PinError {
    TooShort,
    Mismatch,
    Wrong,
}

sealed interface AppLockResult {
    data object Ok : AppLockResult

    data class Invalid(val reason: PinError) : AppLockResult
}

/** Правила кода: ровно 4 цифры. */
object PinCode {

    const val LENGTH = 4

    /** Оставляет только цифры и обрезает до длины кода — для ввода с клавиатуры. */
    fun sanitize(input: String): String =
        input.filter { it.isDigit() }.take(LENGTH)

    fun isComplete(pin: String): Boolean =
        pin.length == LENGTH && pin.all { it.isDigit() }

    /** Проверка пары «код + повтор». `null` — пара валидна. */
    fun validate(pin: String, confirmation: String): PinError? = when {
        !isComplete(pin) -> PinError.TooShort
        pin != confirmation -> PinError.Mismatch
        else -> null
    }
}

/**
 * Хеширование кода: PBKDF2-HMAC-SHA256 со случайной солью.
 * Простой SHA-256 от 4-значного кода перебирается мгновенно, поэтому используется KDF.
 */
object PinHasher {

    const val DEFAULT_ITERATIONS = 60_000

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    fun newSalt(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun hash(pin: String, salt: String, iterations: Int = DEFAULT_ITERATIONS): String {
        val spec = PBEKeySpec(pin.toCharArray(), Base64.getDecoder().decode(salt), iterations, KEY_BITS)
        return try {
            val secret = SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec)
            Base64.getEncoder().encodeToString(secret.encoded)
        } finally {
            spec.clearPassword()
        }
    }

    /** Сравнение за постоянное время: не даёт подбирать код по времени ответа. */
    fun matches(
        pin: String,
        salt: String,
        expectedHash: String,
        iterations: Int = DEFAULT_ITERATIONS,
    ): Boolean = try {
        MessageDigest.isEqual(
            hash(pin, salt, iterations).toByteArray(),
            expectedHash.toByteArray(),
        )
    } catch (_: Exception) {
        false
    }
}
