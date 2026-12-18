package ru.procoins.reborn.data.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.local.entity.BudgetEntity
import ru.procoins.reborn.data.local.entity.CategoryEntity
import ru.procoins.reborn.data.local.entity.TransactionEntity
import ru.procoins.reborn.domain.model.CategoryKind

class LocalMappersTest {

    @Test
    fun `операция переживает round-trip без потери скрытых полей`() {
        val entity = TransactionEntity(
            id = "t1",
            type = "transfer",
            categoryId = "a2",
            fromCategoryId = "a1",
            subcategoryId = "s1",
            value = 900.0,
            valueCurrency = 10.0,
            currency = "USD",
            description = "обмен",
            status = 1,
            period = 7,
            iteration = "3",
            imageUri = "content://photo",
            data = "2026-10-24",
            time = "12:30:00",
            data2 = "extra",
            child = "parent-9",
            idSplit = "2",
            dataUp = "2026-10-24 12:31:00",
            uid = "u1",
        )

        val domain = entity.toDomain()

        assertEquals("t1", domain.id)
        assertEquals("transfer", domain.rawType)
        assertEquals("a2", domain.categoryId)
        assertEquals("a1", domain.accountId)
        assertEquals("s1", domain.subcategoryId)
        assertEquals(900.0, domain.amount, DELTA)
        assertEquals(10.0, domain.amountRub, DELTA)
        assertEquals("USD", domain.currency)
        assertEquals("обмен", domain.description)
        assertEquals("2026-10-24", domain.date)
        assertEquals(7, domain.period)
        assertEquals("3", domain.iteration)
        assertEquals("content://photo", domain.imageUri)
        assertEquals("extra", domain.data2)
        assertEquals("parent-9", domain.child)
        assertEquals("2", domain.idSplit)
        assertEquals("u1", domain.uid)
        assertTrue(domain.isTransfer)
    }

    @Test
    fun `правка операции всегда помечается как грязная`() {
        val domain = TransactionEntity(
            id = "t1",
            type = "purse",
            categoryId = "e1",
            fromCategoryId = "a1",
            subcategoryId = "",
            value = 100.0,
            valueCurrency = 100.0,
            currency = "RUB",
            description = "",
            status = 1,
            period = 0,
            iteration = "",
            imageUri = "",
            data = "2026-10-24",
            time = "",
            data2 = "",
            child = "0",
            idSplit = "0",
            dataUp = "2026-10-24 12:00:00",
            uid = "u1",
        ).toDomain()

        val entity = domain.copy(description = "правка").toEntity()

        assertEquals("", entity.dataUp)
        assertEquals("правка", entity.description)
        assertEquals("u1", entity.uid)
    }

    @Test
    fun `категория сохраняет тип отчёта и лимит`() {
        val entity = CategoryEntity(
            id = "c1",
            type = "expense",
            icon = "food",
            value = 100.0,
            currency = "RUB",
            status = 1,
            name = "Продукты",
            color = "#AA0000",
            colorFalse = "#FFFFFF",
            phone = "",
            position = 4,
            showInReport = 0,
            subtype = "1",
            valueLimit = 5000.0,
            multicurrency = "0",
            dataUp = "",
            uid = "u1",
        )

        val domain = entity.toDomain()

        assertFalse(domain.showInReport)
        assertFalse(domain.isReportable)
        assertTrue(domain.isExpense)
        assertEquals(5000.0, domain.valueLimit, DELTA)
        assertEquals(4, domain.position)
    }

    @Test
    fun `закрытая цель определяется по типу`() {
        val entity = CategoryEntity(
            id = "t1",
            type = "target_done",
            icon = "",
            value = 100000.0,
            currency = "RUB",
            status = 1,
            name = "Отпуск",
            color = "",
            colorFalse = "",
            phone = "",
            position = 0,
            showInReport = 1,
            subtype = "",
            valueLimit = 0.0,
            multicurrency = "0",
            dataUp = "",
            uid = "u1",
        )

        val domain = entity.toDomain()

        assertTrue(domain.isTarget)
        assertTrue(domain.isClosedTarget)
        assertFalse(domain.isReportable)
    }

    @Test
    fun `бюджет маппится с датой и статусом`() {
        val domain = BudgetEntity(
            id = "b1",
            categoryId = "e1",
            value = 10000.0,
            date = "2026-10-01",
            status = 1,
            dataUp = "",
            uid = "u1",
        ).toDomain()

        assertEquals("e1", domain.categoryId)
        assertEquals(10000.0, domain.value, DELTA)
        assertEquals("2026-10-01", domain.date)
        assertEquals(1, domain.status)
    }

    @Test
    fun `своя категория переживает серверный round-trip`() {
        // JSON, который вернул бы pull: своя статья с нестандартным SUBTYPE.
        val server = JSONObject()
            .put("ID", "c-custom")
            .put("UID", "u1")
            .put("TYPE", "expense")
            .put("SUBTYPE", "my_custom")
            .put("NAME", "Моя категория")
            .put("CURRENCY", "RUB")
            .put("POSITION", 7)
            .put("STATUS", 1)
            .put("DATA_UP", "2026-11-06 12:00:00")

        val entity = RemoteMappers.category(server)
        val domain = entity.toDomain()
        val pushed = RemoteMappers.categoryJson(entity)

        assertEquals("expense", domain.rawType)
        assertEquals("my_custom", domain.subtype)
        assertEquals("Моя категория", domain.name)
        assertEquals("expense", pushed.getString("TYPE"))
        assertEquals("my_custom", pushed.getString("SUBTYPE"))
        assertEquals("Моя категория", pushed.getString("NAME"))
        assertEquals(7, pushed.getInt("POSITION"))
    }

    @Test
    fun `неизвестный TYPE категории сохраняется, но не притворяется статьёй`() {
        val entity = RemoteMappers.category(
            JSONObject()
                .put("ID", "c-custom")
                .put("TYPE", "custom_bucket")
                .put("NAME", "Своя группа")
                .put("STATUS", 1)
        )
        val domain = entity.toDomain()

        assertEquals("custom_bucket", domain.rawType)
        assertEquals(CategoryKind.Other, domain.kind)
        assertFalse(domain.isExpense)
        assertFalse(domain.isAccount)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
