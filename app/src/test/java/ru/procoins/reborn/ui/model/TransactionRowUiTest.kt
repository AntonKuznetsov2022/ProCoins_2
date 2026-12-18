package ru.procoins.reborn.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.Subcategory

/** Строка операции и строка позиции покупки: заголовок, подпись, сумма и признаки правки. */
class TransactionRowUiTest {

    private val account = Fixtures.account("a1", "Карта")
    private val category = Fixtures.expenseCategory("e1", "Продукты")
    private val subcategory = Subcategory("s1", "Молочные", "e1")
    private val categories = mapOf(account.id to account, category.id to category)
    private val subcategories = mapOf(subcategory.id to subcategory)

    @Test
    fun `строка операции заполняет заголовок, подпись и сумму`() {
        val transaction = Fixtures.tx(
            id = "t1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            description = "",
            subcategoryId = "s1",
        )

        val row = transaction.toRowUi(categories, subcategories, "RUB", Fixtures.rates)

        assertEquals("Продукты", row.title)
        assertEquals("Молочные · Карта", row.subtitle)
        assertEquals("Продукты", row.categoryName)
        assertEquals("Карта", row.accountName)
        assertEquals("Молочные", row.subcategoryName)
        assertEquals("", row.categoryColor)
        assertEquals("", row.categoryIcon)
        assertEquals(100.0, row.amount, DELTA)
        assertEquals("RUB", row.currency)
        assertEquals(100.0, row.operationAmount, DELTA)
        assertEquals(100.0, row.rubAmount, DELTA)
        assertTrue(row.editable)
        assertFalse(row.isSplit)
        assertEquals(1, row.operationCount)
    }

    @Test
    fun `без счета и неизвестных справочников строка остается пустой, но читаемой`() {
        val transaction = Fixtures.tx(
            id = "t1",
            categoryId = "gone",
            accountId = "gone",
            amount = 100.0,
            description = "",
            subcategoryId = "gone",
        )

        val row = transaction.toRowUi(
            categories = emptyMap(),
            subcategories = emptyMap(),
            displayCurrency = "RUB",
            rates = Fixtures.rates,
            showAccount = false,
        )

        assertNull(row.title)
        assertEquals("", row.subtitle)
        assertNull(row.categoryName)
        assertEquals("", row.categoryColor)
        assertEquals("", row.categoryIcon)
        assertNull(row.accountName)
        assertNull(row.subcategoryName)
        assertTrue(row.editable)
    }

    @Test
    fun `долг и неизвестный вид не редактируются`() {
        val debt = Fixtures.tx(id = "t1", rawType = "debt", amount = 100.0)
            .toRowUi(emptyMap(), emptyMap(), "RUB", Fixtures.rates)
        val other = Fixtures.tx(id = "t2", rawType = "mystery", amount = 100.0)
            .toRowUi(emptyMap(), emptyMap(), "RUB", Fixtures.rates)

        assertFalse(debt.editable)
        assertFalse(other.editable)
    }

    @Test
    fun `позиция покупки ставит подкатегорию в заголовок и не дублирует ее в подписи`() {
        val withSubcategory = Fixtures.tx(
            id = "t1",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            description = "Молоко",
            subcategoryId = "s1",
        ).toSplitChildRowUi(categories, subcategories, "RUB", Fixtures.rates)
        val withDescription = Fixtures.tx(
            id = "t2",
            categoryId = "e1",
            accountId = "a1",
            amount = 100.0,
            description = "Молоко",
        ).toSplitChildRowUi(categories, subcategories, "RUB", Fixtures.rates)
        val empty = Fixtures.tx(
            id = "t3",
            categoryId = "gone",
            accountId = "a1",
            amount = 100.0,
            description = "",
        ).toSplitChildRowUi(emptyMap(), emptyMap(), "RUB", Fixtures.rates)

        assertEquals("Молочные", withSubcategory.title)
        assertEquals("Продукты · Молоко", withSubcategory.subtitle)
        assertEquals("Карта", withSubcategory.accountName)
        assertEquals("Молочные", withSubcategory.subcategoryName)
        assertEquals("Молоко", withDescription.title)
        assertEquals("Продукты", withDescription.subtitle)
        assertEquals("", empty.title)
        assertEquals("", empty.subtitle)
    }

    @Test
    fun `группа операций считает детей и число операций`() {
        val child = Fixtures.tx(id = "t1", amount = 100.0)
            .toRowUi(categories, subcategories, "RUB", Fixtures.rates)
        val parent = child.copy(id = "split:g", children = listOf(child, child))

        assertTrue(parent.isSplit)
        assertEquals(2, parent.operationCount)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
