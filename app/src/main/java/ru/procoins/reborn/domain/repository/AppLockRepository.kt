package ru.procoins.reborn.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.procoins.reborn.domain.model.AppLockSettings

/** Настройки локального замка: код (PIN) и биометрия. Хранятся только на устройстве. */
interface AppLockRepository {

    val settings: Flow<AppLockSettings>

    /** Задаёт код и включает замок. Хеш считается здесь, открытый код не сохраняется. */
    suspend fun enable(pin: String, biometricEnabled: Boolean = false)

    suspend fun disable()

    suspend fun setBiometricEnabled(enabled: Boolean)

    suspend fun verify(pin: String): Boolean
}
