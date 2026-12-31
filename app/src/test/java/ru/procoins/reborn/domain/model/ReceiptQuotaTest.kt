package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Границы суточного лимита чеков: квота приходит с сервера, а локальная копия
 * сбрасывается в московскую полночь и не зависит от пояса устройства.
 */
class ReceiptQuotaTest {

    private val noonMsk = Instant.parse("2026-10-26T09:00:00Z") // 12:00 МСК
    private val resetAt = Instant.parse("2026-10-26T21:00:00Z") // 27.10 00:00 МСК

    @Test
    fun `лимит обновляется в полночь по Москве`() {
        assertEquals(resetAt, ReceiptQuotaDay.resetsAt(noonMsk))
        // За минуту до полуночи обнуление всё ещё наступающее.
        assertEquals(
            resetAt,
            ReceiptQuotaDay.resetsAt(Instant.parse("2026-10-26T20:59:00Z")),
        )
    }

    @Test
    fun `остаток и подсветка считаются от серверной квоты`() {
        val used3 = receiptQuotaAt(15, 3, resetAt, null, noonMsk)
        assertEquals(12, used3.remaining)
        assertFalse(used3.exhausted)
        assertFalse(used3.low)

        val used12 = receiptQuotaAt(15, 12, resetAt, null, noonMsk)
        assertEquals(3, used12.remaining)
        assertTrue(used12.low)

        val used15 = receiptQuotaAt(15, 15, resetAt, null, noonMsk)
        assertEquals(0, used15.remaining)
        assertTrue(used15.exhausted)
    }

    @Test
    fun `после resets_at счётчик начинается с нуля`() {
        val nextDay = Instant.parse("2026-10-26T21:05:00Z")
        val quota = receiptQuotaAt(15, 15, resetAt, null, nextDay)

        assertEquals(0, quota.used)
        assertEquals(15, quota.remaining)
        assertFalse(quota.exhausted)
        assertEquals(ReceiptQuotaDay.resetsAt(nextDay), quota.resetsAt)
    }

    @Test
    fun `демо-режим не расходует лимит`() {
        val quota = ReceiptQuota(
            limit = 15,
            used = 15,
            resetsAt = ReceiptQuotaDay.resetsAt(noonMsk),
            checkedAt = null,
            demo = true,
        )

        assertFalse(quota.exhausted)
        assertFalse(quota.low)
    }
}
