package ru.procoins.reborn.domain.model

import java.util.Base64

/**
 * Сессия PocketBase GoPinkMoney: запись users и JWT. Срок жизни токена — из его поля `exp`;
 * сервер выдаёт 14 суток и продлевает токен до истечения через auth-refresh.
 */
data class Session(
    val userId: String,
    val email: String,
    val token: String,
    val expiresAt: Long,
) {
    fun isExpired(now: Long): Boolean = now >= expiresAt

    /** Действующий токен, которому осталось меньше половины срока (7 суток из 14). */
    fun needsRefresh(now: Long): Boolean = !isExpired(now) && expiresAt - now < REFRESH_THRESHOLD_MS

    companion object {
        /** Срок токена PocketBase на сервере: 14 суток. */
        const val TOKEN_LIFETIME_SECONDS = 1_209_600L

        /** Половина срока: раньше этого момента токен пора продлить. */
        const val REFRESH_THRESHOLD_MS = TOKEN_LIFETIME_SECONDS * 1_000L / 2
    }
}

/** `exp` JWT в миллисекундах; null, если токен не похож на JWT или в нём нет срока. */
fun jwtExpiresAt(token: String): Long? {
    val payload = token.split('.').getOrNull(1) ?: return null
    val json = try {
        String(Base64.getUrlDecoder().decode(payload), Charsets.UTF_8)
    } catch (_: IllegalArgumentException) {
        return null
    }
    val seconds = Regex("\"exp\"\\s*:\\s*(\\d+)")
        .find(json)
        ?.groupValues
        ?.get(1)
        ?.toLongOrNull()
        ?: return null
    return seconds * 1_000L
}
