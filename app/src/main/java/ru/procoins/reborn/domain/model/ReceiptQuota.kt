package ru.procoins.reborn.domain.model

import java.time.Instant
import java.time.ZoneId

/**
 * Суточная квота проверок чека у провайдера.
 *
 * Бесплатный тариф proverkacheka — 15 запросов в сутки. Своих лимитов API не отдаёт
 * (в ответе нет ни остатка, ни заголовков), поэтому счётчик ведётся локально.
 * Сутки считаются по Москве, как у провайдера: иначе на телефоне в другом поясе
 * локальный счётчик и реальный лимит разъезжались бы на несколько часов.
 */
data class ReceiptQuota(
    val limit: Int,
    val used: Int,
    /** Момент, когда провайдер обнулит счётчик. */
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

    fun key(at: Instant): String = at.atZone(ZONE).toLocalDate().toString()

    /**
     * `LocalDate.ofInstant` — API 34, а `minSdk` проекта 26: на Android 8.0–13 вызов падал бы
     * `NoSuchMethodError` при открытии настроек и формы. `atZone(...).toLocalDate()` есть с 26
     * и даёт тот же результат — дату по Москве.
     */
    fun resetsAt(at: Instant): Instant =
        at.atZone(ZONE).toLocalDate().plusDays(1).atStartOfDay(ZONE).toInstant()
}

/**
 * Пересчёт сохранённого счётчика на момент [now]: если сутки сменились, остаток обнуляется.
 * Чистая функция — проверяется тестом без DataStore и без сети.
 */
fun receiptQuotaAt(
    limit: Int,
    demo: Boolean,
    savedDay: String?,
    savedUsed: Int,
    checkedAt: Long?,
    now: Instant,
): ReceiptQuota = ReceiptQuota(
    limit = limit,
    used = if (savedDay == ReceiptQuotaDay.key(now)) savedUsed else 0,
    resetsAt = ReceiptQuotaDay.resetsAt(now),
    checkedAt = checkedAt?.let(Instant::ofEpochMilli),
    demo = demo,
)
