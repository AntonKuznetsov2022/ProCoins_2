package ru.procoins.reborn.domain.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Состояние разблокировки в пределах жизни процесса. На диск не пишется:
 * после перезапуска приложения код спрашивается снова.
 *
 * Возврат из фона разблокирует без кода, только если пользователь отсутствовал меньше
 * [grace] — системный диалог отпечатка и переход в другое приложение не должны
 * выбивать из приложения на каждом шаге.
 */
class AppLockSession(
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val grace: Duration = GRACE,
) {

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    private var backgroundedAt: TimeMark? = null

    fun unlock() {
        backgroundedAt = null
        _unlocked.value = true
    }

    fun onBackground() {
        backgroundedAt = timeSource.markNow()
    }

    /** Возврат в приложение: блокируем, если пауза длиннее grace-периода. */
    fun onForeground() {
        val leftAt = backgroundedAt ?: return
        backgroundedAt = null
        if (leftAt.elapsedNow() >= grace) _unlocked.value = false
    }

    companion object {
        val GRACE: Duration = 30.seconds
    }
}
