package ru.procoins.reborn.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор ответа proverkacheka: `data.json` — тот же JSON, что отдаёт ФНС, суммы в копейках.
 */
class ProverkaChekaReceiptParsingTest {

    private val response = """
        {
          "code": 1,
          "data": {
            "json": {
              "retailPlace": "Магнит",
              "user": "ООО «Ромашка»",
              "totalSum": 31490,
              "items": [
                {"name": "Молоко 3,2%", "price": 8990, "quantity": 1, "sum": 8990},
                {"name": "Сыр «Российский»", "price": 45000, "quantity": 0.5, "sum": 22500}
              ]
            }
          }
        }
    """.trimIndent()

    @Test
    fun `позиции и итог переводятся из копеек в рубли`() {
        val receipt = parseReceipt(response)!!

        assertEquals("Магнит", receipt.shop)
        assertEquals(314.90, receipt.total, DELTA)
        assertEquals(2, receipt.items.size)
        assertEquals("Молоко 3,2%", receipt.items[0].name)
        assertEquals(89.90, receipt.items[0].price, DELTA)
        assertEquals(1.0, receipt.items[0].quantity, DELTA)
        assertEquals(89.90, receipt.items[0].sum, DELTA)
        assertEquals(0.5, receipt.items[1].quantity, DELTA)
        assertEquals(225.00, receipt.items[1].sum, DELTA)
    }

    @Test
    fun `весовой товар без поля sum считается по цене и количеству`() {
        val json = """
            {"data":{"json":{"totalSum":10000,"items":[
              {"name":"Яблоки","price":19990,"quantity":0.5}
            ]}}}
        """.trimIndent()

        val receipt = parseReceipt(json)!!

        assertEquals(99.95, receipt.items.single().sum, DELTA)
    }

    @Test
    fun `без названия магазина берётся организация`() {
        val json = """
            {"data":{"json":{"user":"ООО «Ромашка»","retailPlace":"","totalSum":1000,"items":[
              {"name":"Хлеб","price":1000,"quantity":1,"sum":1000}
            ]}}}
        """.trimIndent()

        assertEquals("ООО «Ромашка»", parseReceipt(json)!!.shop)
    }

    @Test
    fun `итог без поля totalSum складывается из позиций`() {
        val json = """
            {"data":{"json":{"items":[
              {"name":"Хлеб","price":5000,"quantity":1,"sum":5000},
              {"name":"Соль","price":2000,"quantity":1,"sum":2000}
            ]}}}
        """.trimIndent()

        assertEquals(70.0, parseReceipt(json)!!.total, DELTA)
    }

    @Test
    fun `json как строка тоже разбирается`() {
        val json = """
            {"data":{"json":"{\"totalSum\":500,\"items\":[{\"name\":\"Сок\",\"price\":500,\"quantity\":1,\"sum\":500}]}"}}
        """.trimIndent()

        assertEquals("Сок", parseReceipt(json)!!.items.single().name)
    }

    @Test
    fun `чек без позиций считается ненайденным`() {
        assertNull(parseReceipt("""{"code":1,"data":{"json":{"totalSum":1000,"items":[]}}}"""))
    }

    @Test
    fun `ошибка провайдера без data — чек не найден`() {
        assertNull(parseReceipt("""{"code":3,"data":null}"""))
    }

    @Test
    fun `не JSON — чек не найден`() {
        assertNull(parseReceipt("<html>502 Bad Gateway</html>"))
    }

    @Test
    fun `строка без названия пропускается, остальные остаются`() {
        val json = """
            {"data":{"json":{"totalSum":1000,"items":[
              {"name":"","price":300,"quantity":1,"sum":300},
              {"name":"Хлеб","price":1000,"quantity":1,"sum":1000}
            ]}}}
        """.trimIndent()

        val receipt = parseReceipt(json)!!
        assertEquals(1, receipt.items.size)
        assertTrue(receipt.items.single().name == "Хлеб")
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
