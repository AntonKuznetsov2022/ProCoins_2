package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Границы суточного лимита чеков: счётчик живёт по Москве, поэтому проверяем переход суток
 * по МСК независимо от пояса устройства.
 */
class ReceiptQuotaTest {

    private val noonMsk = Instant.parse("2026-10-26T09:00:00Z") // 12:00 МСК

    @Test
    fun `сутки считаются по Москве`() {
        assertEquals("2026-10-26", ReceiptQuotaDay.key(noonMsk))
        // 23:30 UTC — это уже 27 октября по Москве.
        assertEquals("2026-10-27", ReceiptQuotaDay.key(Instant.parse("2026-10-26T23:30:00Z")))
    }

    @Test
    fun `лимит обновляется в полночь по Москве`() {
        assertEquals(
            Instant.parse("2026-10-26T21:00:00Z"), // 27.10 00:00 МСК
            ReceiptQuotaDay.resetsAt(noonMsk),
        )
        // За минуту до полуночи обнуление всё ещё наступающее.
        assertEquals(
            Instant.parse("2026-10-26T21:00:00Z"),
            ReceiptQuotaDay.resetsAt(Instant.parse("2026-10-26T20:59:00Z")),
        )
    }

    @Test
    fun `остаток и подсветка считаются от лимита`() {
        val used3 = receiptQuotaAt(15, false, "2026-10-26", 3, null, noonMsk)
        assertEquals(12, used3.remaining)
        assertFalse(used3.exhausted)
        assertFalse(used3.low)

        val used12 = receiptQuotaAt(15, false, "2026-10-26", 12, null, noonMsk)
        assertEquals(3, used12.remaining)
        assertTrue(used12.low)

        val used15 = receiptQuotaAt(15, false, "2026-10-26", 15, null, noonMsk)
        assertEquals(0, used15.remaining)
        assertTrue(used15.exhausted)
    }

    @Test
    fun `в новые сутки счётчик начинается с нуля`() {
        val nextDay = Instant.parse("2026-10-26T21:05:00Z")
        val quota = receiptQuotaAt(15, false, "2026-10-26", 15, null, nextDay)

        assertEquals(0, quota.used)
        assertEquals(15, quota.remaining)
        assertFalse(quota.exhausted)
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
