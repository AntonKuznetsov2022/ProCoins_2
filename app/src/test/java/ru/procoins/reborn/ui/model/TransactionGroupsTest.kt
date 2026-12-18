package ru.procoins.reborn.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.Subcategory

/** Список операций: покупка, разнесённая по статьям (`ID_SPLIT`), — одна строка с детьми. */
class TransactionGroupsTest {

    private val categories = listOf(
        Fixtures.account("a1", name = "Карта"),
        Fixtures.expenseCategory("e1", name = "Продукты"),
        Fixtures.expenseCategory("e2", name = "Хозтовары"),
    ).associateBy { it.id }

    private val subcategories = listOf(
        Subcategory("s1", "Интернет домашний", "e1"),
        Subcategory("s2", "Телефон Москва", "e2"),
    ).associateBy { it.id }

    @Test
    fun `одиночная операция остаётся одной строкой без детей`() {
        val rows = listOf(Fixtures.tx("t1", amount = 100.0)).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        assertEquals(1, rows.count)
        val row = rows.groups.single().rows.single()
        assertEquals("t1", row.id)
        assertTrue(!row.isSplit)
        assertEquals(emptyList<TransactionRowUi>(), row.children)
    }

    @Test
    fun `в списке операций нет счёта списания`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 100.0, subcategoryId = "s1"),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val row = rows.groups.single().rows.single()
        assertEquals("Интернет домашний", row.subtitle)
        assertTrue(!row.subtitle.contains("Карта"))
    }

    @Test
    fun `заголовок покупки — категория, у детей подкатегория и серая категория`() {
        val rows = listOf(
            Fixtures.tx(
                "t1",
                amount = 300.0,
                description = "Молоко 3,2%",
                subcategoryId = "s1",
                idSplit = "s1",
            ),
            Fixtures.tx(
                "t2",
                amount = 200.0,
                categoryId = "e2",
                subcategoryId = "s2",
                idSplit = "s1",
            ),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val purchase = rows.groups.single().rows.single()
        assertEquals("Продукты, Хозтовары", purchase.title)
        assertEquals("Интернет домашний", purchase.children[0].title)
        assertEquals("Продукты · Молоко 3,2%", purchase.children[0].subtitle)
        assertEquals("Телефон Москва", purchase.children[1].title)
        assertEquals("Хозтовары", purchase.children[1].subtitle)
    }

    @Test
    fun `одна категория называется в заголовке один раз`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 300.0, subcategoryId = "s1", idSplit = "s1"),
            Fixtures.tx("t2", amount = 200.0, subcategoryId = "s2", idSplit = "s1"),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val purchase = rows.groups.single().rows.single()
        assertEquals("Продукты", purchase.title)
        assertEquals(listOf("Продукты", "Продукты"), purchase.children.map { it.subtitle })
    }

    @Test
    fun `операции одного split схлопываются в строку покупки`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 300.0, idSplit = "s1"),
            Fixtures.tx("t2", amount = 200.0, categoryId = "e2", idSplit = "s1"),
            Fixtures.tx("t3", amount = 50.0),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val dayRows = rows.groups.single().rows
        assertEquals(2, dayRows.size)
        val purchase = dayRows.first { it.isSplit }
        assertEquals("split:s1", purchase.id)
        assertEquals(listOf("t1", "t2"), purchase.children.map { it.id })
        assertEquals(500.0, purchase.amount, DELTA)
        assertEquals("RUB", purchase.currency)
        assertEquals(3, rows.count)
    }

    @Test
    fun `split из одной операции показывается обычной строкой`() {
        val rows = listOf(Fixtures.tx("t1", amount = 300.0, idSplit = "s1")).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val row = rows.groups.single().rows.single()
        assertEquals("t1", row.id)
        assertTrue(!row.isSplit)
    }

    @Test
    fun `нулевой и пустой split не группирует операции`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 100.0, idSplit = "0"),
            Fixtures.tx("t2", amount = 100.0, idSplit = ""),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        assertEquals(2, rows.groups.single().rows.size)
        assertEquals(2, rows.count)
    }

    @Test
    fun `поиск по одной строке показывает покупку целиком`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 300.0, description = "Молоко", idSplit = "s1"),
            Fixtures.tx("t2", amount = 700.0, categoryId = "e2", description = "Порошок", idSplit = "s1"),
            Fixtures.tx("t3", amount = 50.0, description = "Кофе"),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "молоко",
        )

        val dayRows = rows.groups.single().rows
        assertEquals(1, dayRows.size)
        assertEquals(listOf("t1", "t2"), dayRows.single().children.map { it.id })
        assertEquals(1_000.0, rows.groups.single().expense, DELTA)
        assertEquals(2, rows.count)
    }

    @Test
    fun `совпавшая обычная операция показывается без покупок`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 300.0, description = "Молоко", idSplit = "s1"),
            Fixtures.tx("t2", amount = 700.0, categoryId = "e2", description = "Порошок", idSplit = "s1"),
            Fixtures.tx("t3", amount = 50.0, description = "Кофе"),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "кофе",
        )

        val dayRows = rows.groups.single().rows
        assertEquals(listOf("t3"), dayRows.map { it.id })
    }

    @Test
    fun `покупка не переносится через день`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 300.0, date = "2026-10-24", idSplit = "s1"),
            Fixtures.tx("t2", amount = 700.0, date = "2026-10-25", idSplit = "s1"),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        assertEquals(listOf("2026-10-25", "2026-10-24"), rows.groups.map { it.date })
        assertTrue(rows.groups.all { group -> !group.rows.single().isSplit })
    }

    @Test
    fun `валютный расход в списке показан в рублях, а сумма в валюте — отдельно для шторки`() {
        val withUsd = categories + ("a2" to Fixtures.account("a2", name = "Доллары", currency = Fixtures.USD))
        val rows = listOf(
            Fixtures.tx(
                "t1",
                categoryId = "e1",
                accountId = "a2",
                amount = 600.0,
                amountRub = 54_000.0,
                currency = Fixtures.RUB,
            ),
        ).toMonthRows(
            categories = withUsd,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val row = rows.groups.single().rows.single()
        assertEquals(54_000.0, row.amount, DELTA)
        assertEquals(Fixtures.RUB, row.currency)
        assertEquals(600.0, row.operationAmount, DELTA)
        assertEquals(Fixtures.USD, row.operationCurrency)
        assertEquals(90.0, row.exchangeRate ?: 0.0, DELTA)
        assertEquals(54_000.0, row.rubAmount, DELTA)
        assertEquals(54_000.0, rows.groups.single().expense, DELTA)
    }

    @Test
    fun `покупка с валютного счёта показывается в рублях`() {
        val withUsd = categories + ("a2" to Fixtures.account("a2", name = "Доллары", currency = Fixtures.USD))
        val rows = listOf(
            Fixtures.tx(
                "t1",
                categoryId = "e1",
                accountId = "a2",
                amount = 100.0,
                amountRub = 9_000.0,
                currency = Fixtures.RUB,
                idSplit = "s1",
            ),
            Fixtures.tx(
                "t2",
                categoryId = "e2",
                accountId = "a2",
                amount = 200.0,
                amountRub = 18_000.0,
                currency = Fixtures.RUB,
                idSplit = "s1",
            ),
        ).toMonthRows(
            categories = withUsd,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val purchase = rows.groups.single().rows.single()
        assertEquals(27_000.0, purchase.amount, DELTA)
        assertEquals(Fixtures.RUB, purchase.currency)
        assertEquals(listOf(9_000.0, 18_000.0), purchase.children.map { it.amount })
    }

    @Test
    fun `доход на валютный счёт в списке показан в рублях`() {
        val withUsd = categories + mapOf(
            "a2" to Fixtures.account("a2", name = "Доллары", currency = Fixtures.USD),
            "i1" to Fixtures.incomeCategory("i1", name = "Зарплата"),
        )
        val rows = listOf(
            Fixtures.tx(
                "t1",
                rawType = "profit",
                categoryId = "a2",
                accountId = "i1",
                amount = 9_000.0,
                amountRub = 100.0,
                currency = Fixtures.USD,
            ),
        ).toMonthRows(
            categories = withUsd,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val row = rows.groups.single().rows.single()
        assertEquals(9_000.0, row.amount, DELTA)
        assertEquals(Fixtures.RUB, row.currency)
        assertEquals(100.0, row.operationAmount, DELTA)
        assertEquals(Fixtures.USD, row.operationCurrency)
        assertEquals(90.0, row.exchangeRate ?: 0.0, DELTA)
        assertEquals(9_000.0, row.rubAmount, DELTA)
    }

    @Test
    fun `разные валюты детей переводятся в валюту отображения`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 100.0, currency = Fixtures.RUB, idSplit = "s1"),
            Fixtures.tx(
                "t2",
                amount = 10.0,
                amountRub = 900.0,
                currency = Fixtures.USD,
                categoryId = "e2",
                idSplit = "s1",
            ),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val purchase = rows.groups.single().rows.single()
        assertEquals(1_000.0, purchase.amount, DELTA)
        assertEquals(Fixtures.RUB, purchase.currency)
    }

    @Test
    fun `метки покупки видны у каждой строки и у самой покупки`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 300.0, idSplit = "s1"),
            Fixtures.tx("t2", amount = 200.0, categoryId = "e2", idSplit = "s1"),
            Fixtures.tx("t3", amount = 50.0),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
            tags = mapOf(
                "t1" to listOf("Командировка"),
                "t2" to listOf("Командировка"),
                "t3" to listOf("Личное"),
            ),
        )

        val dayRows = rows.groups.single().rows
        val purchase = dayRows.first { it.isSplit }
        assertEquals(listOf("Командировка"), purchase.tags)
        assertTrue(purchase.children.all { it.tags == listOf("Командировка") })
        assertEquals(listOf("Личное"), dayRows.first { !it.isSplit }.tags)
    }

    @Test
    fun `поиск находит операцию по метке`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 100.0, description = "Wifi адаптер"),
            Fixtures.tx("t2", amount = 50.0, description = "Проезд"),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "ozon",
            tags = mapOf("t1" to listOf("Ozon")),
        )

        assertEquals(1, rows.count)
        assertEquals("t1", rows.groups.single().rows.single().id)
    }

    @Test
    fun `поиск находит операцию по подкатегории`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 100.0, subcategoryId = "s1"),
            Fixtures.tx("t2", amount = 50.0, subcategoryId = "s2"),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "интернет",
        )

        assertEquals(1, rows.count)
        assertEquals("t1", rows.groups.single().rows.single().id)
    }

    @Test
    fun `совпадение метки в одной строке показывает покупку целиком`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 300.0, idSplit = "s1"),
            Fixtures.tx("t2", amount = 200.0, categoryId = "e2", idSplit = "s1"),
            Fixtures.tx("t3", amount = 50.0),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "командировка",
            tags = mapOf("t2" to listOf("Командировка")),
        )

        val dayRows = rows.groups.single().rows
        assertEquals(1, dayRows.size)
        val purchase = dayRows.single()
        assertTrue(purchase.isSplit)
        assertEquals(listOf("t1", "t2"), purchase.children.map { it.id })
    }

    @Test
    fun `поиск находит операцию по названию статьи`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 100.0, description = ""),
            Fixtures.tx("t2", categoryId = "e2", amount = 50.0, description = "Проезд"),
        ).toMonthRows(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "продукт",
        )

        assertEquals(1, rows.count)
        assertEquals("t1", rows.groups.single().rows.single().id)
    }

    @Test
    fun `покупка без известных статей остается без заголовка`() {
        val rows = listOf(
            Fixtures.tx("t1", amount = 100.0, categoryId = "gone", idSplit = "g"),
            Fixtures.tx("t2", amount = 200.0, categoryId = "gone2", idSplit = "g"),
        ).toMonthRows(
            categories = emptyMap(),
            subcategories = emptyMap(),
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            query = "",
        )

        val purchase = rows.groups.single().rows.single()
        assertEquals("split:g", purchase.id)
        assertNull(purchase.title)
        assertNull(purchase.categoryName)
        assertEquals("", purchase.categoryColor)
        assertEquals("", purchase.categoryIcon)
        assertEquals("", purchase.subtitle)
        assertFalse(purchase.editable)
        assertTrue(purchase.isSplit)
        assertEquals(listOf("t1", "t2"), purchase.children.map { it.id })
    }

    private companion object {
        const val DELTA = 0.0001
    }
}