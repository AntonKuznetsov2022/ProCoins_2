package ru.procoins.reborn.domain.model

/** Правила формы регистрации: одинаковые для ViewModel и use case. */
object RegistrationRules {

    const val MIN_PASSWORD_LENGTH = 8

    fun emailError(email: String): AppError? =
        if (email.isBlank()) AppError.EmailRequired else null

    fun passwordError(password: String): AppError? =
        if (password.length < MIN_PASSWORD_LENGTH) AppError.PasswordTooShort else null

    fun confirmationError(password: String, confirmation: String): AppError? =
        if (password != confirmation) AppError.PasswordsMismatch else null

    fun firstError(email: String, password: String, confirmation: String): AppError? =
        emailError(email) ?: passwordError(password) ?: confirmationError(password, confirmation)
}
