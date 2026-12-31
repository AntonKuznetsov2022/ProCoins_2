package ru.procoins.reborn.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.TransactionKind
import java.time.Instant

/** Форматтеры сумм, дат и квоты: чистые функции без Compose и ресурсов. */
class FormattersTest {

    @Test
    fun `сумма из домена форматируется для поля ввода без лишних нулей`() {
        assertEquals("1234,5", formatAmountInput(1234.5))
        assertEquals("0", formatAmountInput(0.0))
        assertEquals("1234,57", formatAmountInput(1234.567))
        assertEquals("-7,25", formatAmountInput(-7.25))
        assertEquals("100", formatAmountInput(100.0))
    }

    @Test
    fun `ввод суммы оставляет цифры одну запятую и два знака после неё`() {
        assertEquals("1234,5", sanitizeAmountInput("1 234,5 руб"))
        assertEquals("12,34", sanitizeAmountInput("12,345"))
        assertEquals("12,34", sanitizeAmountInput("12.3.4"))
        assertEquals("12,39", sanitizeAmountInput("12,3,9"))
        assertEquals("100", sanitizeAmountInput("1 00"))
        assertEquals("", sanitizeAmountInput("abc"))
        assertEquals("0", sanitizeAmountInput("0"))
        assertEquals("12,", sanitizeAmountInput("12,"))
    }

    @Test
    fun `знак операции и итог зависят от вида`() {
        assertEquals("+100 ₽", signedAmount(100.0, TransactionKind.Income))
        assertEquals("−100 ₽", signedAmount(100.0, TransactionKind.Expense))
        assertEquals("100 ₽", signedAmount(100.0, TransactionKind.Transfer))
        assertEquals("+100 $", signedAmount(100.0, TransactionKind.Income, "USD"))

        assertEquals("+100 ₽", signedTotal(100.0))
        assertEquals("0 ₽", signedTotal(0.0))
        assertEquals("−50 ₽", signedTotal(-50.0))
    }

    @Test
    fun `календарная сумма округляется и сокращается на всех границах`() {
        assertEquals("187 ₽", calendarAmount(186.93, "тыс", "млн"))
        assertEquals("9 тыс₽", calendarAmount(9_001.0, "тыс", "млн"))
        assertEquals("99,9 тыс₽", calendarAmount(99_949.0, "тыс", "млн"))
        assertEquals("100 тыс₽", calendarAmount(99_950.0, "тыс", "млн"))
        assertEquals("189 тыс₽", calendarAmount(189_000.0, "тыс", "млн"))
        assertEquals("999 тыс₽", calendarAmount(999_499.0, "тыс", "млн"))
        assertEquals("100 млн₽", calendarAmount(99_950_000.0, "тыс", "млн"))
        assertEquals("100 млн₽", calendarAmount(100_000_000.0, "тыс", "млн"))
        assertEquals("−10,3 тыс₽", calendarAmount(-10_300.0, "тыс", "млн"))
        assertEquals("−1,2 млн₽", calendarAmount(-1_200_000.0, "тыс", "млн"))
        assertEquals("0 ₽", calendarAmount(-0.4, "тыс", "млн"))
    }

    @Test
    fun `дата формы и чека переводится в пользовательский вид`() {
        assertEquals("25.10.2026", formDate("2026-10-25"))
        assertEquals("не дата", formDate("не дата"))

        val receipt = receipt(date = "2026-10-25", time = "14:05")
        assertEquals("25.10.2026 14:05", receiptStamp(receipt, "dd.MM.yyyy HH:mm"))
        assertEquals("bad", receiptStamp(receipt(date = "bad", time = "14:05"), "dd.MM.yyyy HH:mm"))
        assertEquals("2026-10-25", receiptStamp(receipt(date = "2026-10-25", time = "bad"), "dd.MM.yyyy HH:mm"))
    }

    @Test
    fun `момент квоты показывается по Москве`() {
        assertEquals("26.10.2026 23:59", quotaMoment(Instant.parse("2026-10-26T20:59:00Z")))
        assertEquals("27.10.2026 00:00", quotaMoment(Instant.parse("2026-10-26T21:00:00Z")))
    }

    private fun receipt(date: String, time: String) = ReceiptQr(
        date = date,
        time = time,
        total = 100.0,
        fiscalNumber = "fn",
        fiscalDocument = "i",
        fiscalSign = "fp",
        operationType = "1",
        raw = "",
    )
}
