package ru.procoins.reborn.domain.model

import java.time.Instant
import java.time.ZoneId

/**
 * Суточная квота проверок чека. Лимит, использованное число и момент сброса приходят
 * с сервера отдельным запросом квоты; приложение хранит последний ответ как подсказку
 * для настроек и не считает запросы само.
 */
data class ReceiptQuota(
    val limit: Int,
    val used: Int,
    /** Момент, когда сервер обнулит счётчик. */
    val resetsAt: Instant,
    /** Время последнего ответа API; `null`, пока запросов не было. */
    val checkedAt: Instant?,
    /** Демо-режим: сеть не используется, лимит не расходуется. */
    val demo: Boolean = false,
) {
    val remaining: Int get() = (limit - used).coerceAtLeast(0)

    val exhausted: Boolean get() = !demo && remaining == 0

    val low: Boolean get() = !demo && !exhausted && remaining <= LOW_THRESHOLD

    companion object {
        /** Порог, с которого остаток подсвечивается как предупреждение. */
        const val LOW_THRESHOLD = 3
    }
}

/** Границы суток лимита: полночь по Москве, независимо от пояса устройства. */
object ReceiptQuotaDay {

    val ZONE: ZoneId = ZoneId.of("Europe/Moscow")

    /**
     * `LocalDate.ofInstant` — API 34, а `minSdk` проекта 26: на Android 8.0–13 вызов падал бы
     * `NoSuchMethodError` при открытии настроек и формы. `atZone(...).toLocalDate()` есть с 26
     * и даёт тот же результат — дату по Москве.
     */
    fun resetsAt(at: Instant): Instant =
        at.atZone(ZONE).toLocalDate().plusDays(1).atStartOfDay(ZONE).toInstant()
}

/**
 * Пересчёт последней известной квоты на момент [now]: после [resetsAt] счётчик начинается
 * с нуля, а следующие сутки снова заканчиваются в московскую полночь. Чистая функция —
 * проверяется тестом без DataStore и без сети.
 */
fun receiptQuotaAt(
    limit: Int,
    used: Int,
    resetsAt: Instant?,
    checkedAt: Long?,
    now: Instant,
    demo: Boolean = false,
): ReceiptQuota = ReceiptQuota(
    limit = limit,
    used = if (resetsAt != null && now >= resetsAt) 0 else used,
    resetsAt = resetsAt?.takeIf { now < it } ?: ReceiptQuotaDay.resetsAt(now),
    checkedAt = checkedAt?.let(Instant::ofEpochMilli),
    demo = demo,
)
