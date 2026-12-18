package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * QR ФНС: строка `t=20261025T1400&s=1234.56&fn=...&i=...&fp=...&n=1`.
 * Позиций в ней нет — только реквизиты запроса к ОФД.
 */
class ReceiptQrTest {

    private val valid =
        "t=20261025T1400&s=1234.56&fn=9960440301234567&i=12345&fp=3527837872&n=1"

    @Test
    fun `обычный QR разбирается в дату, итог и реквизиты`() {
        val qr = ReceiptQr.parse(valid)!!

        assertEquals("2026-10-25", qr.date)
        assertEquals("14:00", qr.time)
        assertEquals(1234.56, qr.total!!, 0.001)
        assertEquals("9960440301234567", qr.fiscalNumber)
        assertEquals("12345", qr.fiscalDocument)
        assertEquals("3527837872", qr.fiscalSign)
        assertEquals("1", qr.operationType)
        assertEquals(valid, qr.raw)
    }

    @Test
    fun `QR в виде ссылки разбирается так же`() {
        val qr = ReceiptQr.parse("https://check.nalog.ru/receipt/?$valid")

        assertEquals("2026-10-25", qr?.date)
    }

    @Test
    fun `секунды в метке времени допускаются`() {
        val qr = ReceiptQr.parse(valid.replace("20261025T1400", "20261025T140030"))

        assertEquals("14:00", qr?.time)
    }

    @Test
    fun `сумма с запятой и пробелом между разрядами`() {
        val qr = ReceiptQr.parse(valid.replace("s=1234.56", "s=1\u00A0234,56"))

        assertEquals(1_234.56, qr!!.total!!, 0.001)
    }

    @Test
    fun `признак расчёта по умолчанию — приход`() {
        val qr = ReceiptQr.parse(valid.replace("&n=1", ""))

        assertEquals("1", qr!!.operationType)
    }

    @Test
    fun `без фискального признака чек не найти — QR отклоняется`() {
        assertNull(ReceiptQr.parse(valid.replace("&fp=3527837872", "")))
    }

    @Test
    fun `без номера документа QR отклоняется`() {
        assertNull(ReceiptQr.parse(valid.replace("&i=12345", "")))
    }

    @Test
    fun `несуществующая дата отклоняется`() {
        assertNull(ReceiptQr.parse(valid.replace("20261025", "20260230")))
    }

    @Test
    fun `некорректное время отклоняется`() {
        assertNull(ReceiptQr.parse(valid.replace("T1400", "T2460")))
    }

    @Test
    fun `мусор вместо QR отклоняется`() {
        assertNull(ReceiptQr.parse(""))
        assertNull(ReceiptQr.parse("https://example.com/"))
        assertNull(ReceiptQr.parse("просто текст"))
    }

    @Test
    fun `порядок и регистр ключей не важны`() {
        val qr = ReceiptQr.parse("FN=9960440301234567 & I=12345 & FP=3527837872 & T=20261025T1400 & S=100")

        assertEquals("2026-10-25", qr?.date)
        assertEquals(100.0, qr!!.total!!, 0.001)
    }
}
