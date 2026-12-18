package ru.procoins.reborn.domain.model

/**
 * Режим оформления, выбранный пользователем в настройках.
 *
 * Это не системная настройка: приложение само решает, какую схему взять. `System` — единственный
 * режим, который читает ночной режим Android; `Light`/`Dark` его игнорируют (в том числе для
 * цвета иконок системных полос — `MainActivity`).
 */
enum class ThemeMode {
    System,
    Light,
    Dark,
    ;

    companion object {
        val DEFAULT = System

        /** Неизвестное или пустое значение из хранилища трактуем как «как в системе». */
        fun ofStored(raw: String?): ThemeMode = entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}
