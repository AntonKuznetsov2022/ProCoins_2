package ru.procoins.reborn.ui.screens.form

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.Subcategory

/** Опции статьи строки: подкатегории принадлежат своей статье, порядок сохраняется. */
class FormLineItemTest {

    @Test
    fun `опции строки собирают подкатегории своей статьи`() {
        val first = Fixtures.expenseCategory("e1", "Продукты")
        val second = Fixtures.expenseCategory("e2", "Транспорт")
        val options = lineCategoryOptions(
            categories = listOf(first, second),
            allSubcategories = listOf(
                Subcategory("s1", "Молочные", "e1"),
                Subcategory("s2", "Такси", "e2"),
                Subcategory("s3", "Бакалея", "e1"),
            ),
        )

        assertEquals(listOf("e1", "e2"), options.map { it.id })
        assertEquals(listOf("Продукты", "Транспорт"), options.map { it.name })
        assertEquals(listOf("s1", "s3"), options[0].subcategories.map { it.id })
        assertEquals(listOf("Молочные", "Бакалея"), options[0].subcategories.map { it.name })
        assertEquals(listOf("s2"), options[1].subcategories.map { it.id })
    }

    @Test
    fun `без статей и подкатегорий список пуст`() {
        assertTrue(lineCategoryOptions(emptyList(), emptyList()).isEmpty())
        val options = lineCategoryOptions(
            categories = listOf(Fixtures.expenseCategory("e1", "Продукты")),
            allSubcategories = emptyList(),
        )
        assertEquals(listOf("e1"), options.map { it.id })
        assertTrue(options.single().subcategories.isEmpty())
    }
}
