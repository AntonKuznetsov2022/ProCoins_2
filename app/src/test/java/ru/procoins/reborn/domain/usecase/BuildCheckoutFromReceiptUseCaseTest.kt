package ru.procoins.reborn.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptItem

/** Позиции чека → строки разнесения: суммы в рублях, статьи по умолчанию, названия для формы. */
class BuildCheckoutFromReceiptUseCaseTest {

    private val build = BuildCheckoutFromReceiptUseCase()

    @Test
    fun `каждая позиция становится отдельной строкой`() {
        val receipt = Receipt(
            shop = "Магнит",
            total = 200.0,
            items = listOf(
                ReceiptItem("Молоко", price = 89.9, quantity = 1.0, sum = 89.9),
                ReceiptItem("Сыр", price = 220.0, quantity = 0.5, sum = 110.1),
            ),
        )

        val entries = build(receipt, "e1")

        assertEquals(2, entries.size)
        assertEquals(listOf("Молоко", "Сыр"), entries.map { it.title })
        assertEquals(listOf(89.9, 110.1), entries.map { it.amount })
        assertTrue(entries.all { it.categoryId == "e1" })
    }

    @Test
    fun `суммой строки считается sum, а не price на количество`() {
        // В чеке скидка: 2 по 100 с минус 50 в сумме строки.
        val receipt = Receipt(
            shop = "",
            total = 150.0,
            items = listOf(ReceiptItem("Кофе", price = 100.0, quantity = 2.0, sum = 150.0)),
        )

        assertEquals(150.0, build(receipt, "e1").single().amount, DELTA)
    }

    @Test
    fun `скидки и нулевые строки не разносятся`() {
        val receipt = Receipt(
            shop = "",
            total = 100.0,
            items = listOf(
                ReceiptItem("Хлеб", price = 100.0, quantity = 1.0, sum = 100.0),
                ReceiptItem("Скидка по карте", price = 0.0, quantity = 1.0, sum = -10.0),
                ReceiptItem("Пустая строка", price = 0.0, quantity = 1.0, sum = 0.0),
            ),
        )

        val entries = build(receipt, "e1")

        assertEquals(1, entries.size)
        assertEquals("Хлеб", entries.single().title)
    }

    @Test
    fun `пустой чек даёт пустой список строк`() {
        val receipt = Receipt(shop = "", total = 0.0, items = emptyList())

        assertTrue(build(receipt, "e1").isEmpty())
    }

    @Test
    fun `длинное название обрезается под описание операции`() {
        val receipt = Receipt(
            shop = "",
            total = 10.0,
            items = listOf(ReceiptItem("я".repeat(300), price = 10.0, quantity = 1.0, sum = 10.0)),
        )

        assertEquals(120, build(receipt, "e1").single().title.length)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
