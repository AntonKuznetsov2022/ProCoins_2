package ru.procoins.reborn

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.mapper.RemoteMappers
import ru.procoins.reborn.data.remote.Protocol

/**
 * Защита от регрессий в протоколе procoins.ru.
 * Контракт восстановлен из app-release.apk 1.13.3-beta.
 */
class ProtocolTest {

    @Test
    fun `берёт первый объект из склеенного ответа сервера`() {
        val raw = "\uFEFF{\"tag\":\"a\",\"value\":1}{\"tag\":\"a\",\"value\":2}"

        val parsed = Protocol.firstJsonObject(raw)

        assertEquals("a", parsed.getString("tag"))
        assertEquals(1, parsed.getInt("value"))
    }

    @Test
    fun `корректно разбирает json со скобками внутри строк`() {
        val raw = """{"error":false,"error_msg":"скобки } и { внутри"}{"error":true}"""

        val parsed = Protocol.firstJsonObject(raw)

        assertEquals(false, parsed.getBoolean("error"))
        assertEquals("скобки } и { внутри", parsed.getString("error_msg"))
    }

    @Test
    fun `login-запрос повторяет контракт приложения`() {
        val body = Protocol.loginBody("user@example.com", "secret")

        assertEquals("user.login", body.getString("tag"))
        assertEquals("user@example.com", body.getString("email"))
        assertEquals("c2VjcmV0", body.getString("password"))
        assertEquals("1.2.9", body.getString("VERS"))
        Protocol.LOGIN_DATE_FIELDS.forEach { field ->
            assertEquals("2000-01-01 12:12:12", body.getString(field))
        }
    }

    @Test
    fun `sync-запрос подставляет даты и сессию`() {
        val since = mapOf("transaction_data_up" to "2026-10-01")

        val body = Protocol.syncBody("42", "ssid-1", "sspc-1", since)

        assertEquals("synchronization", body.getString("tag"))
        assertEquals("42", body.getString("UID"))
        assertEquals("ssid-1", body.getString("session_id"))
        assertEquals("sspc-1", body.getString("session_pc"))
        assertEquals("2026-10-01", body.getString("transaction_data_up"))
        assertEquals("2000-01-01", body.getString("category_data_up"))
        assertEquals("RUB", body.getJSONObject("settings").getString("currency"))
        // Курсор связей меток должен уходить в каждом sync-запросе: без него сервер не отдаёт
        // метки на другие устройства, и они выглядят потерянными.
        Protocol.LOGIN_DATE_FIELDS.forEach { field ->
            assertTrue("нет курсора $field", body.has(field))
        }
        assertEquals("2000-01-01", body.getString("tags_link_data_up"))
    }

    @Test
    fun `sync-запрос передаёт курсор связей меток`() {
        val body = Protocol.syncBody(
            "42",
            "ssid-1",
            "sspc-1",
            mapOf("tags_link_data_up" to "2026-12-24"),
        )

        assertEquals("2026-12-24", body.getString("tags_link_data_up"))
    }

    @Test
    fun `связь метки без STATUS считается активной`() {
        // Сервер procoins.ru не присылает STATUS у tags_link; без значения по умолчанию
        // метки на другом устройстве выглядели бы снятыми.
        val link = RemoteMappers.tagLink(
            JSONObject()
                .put("ID", "l1")
                .put("ID_OPERATION", "t1")
                .put("ID_TAG", "g1")
                .put("DATA_UP", "2026-12-24 10:00:00")
                .put("UID", "5188")
        )

        assertEquals("l1", link.id)
        assertEquals("t1", link.operationId)
        assertEquals(1, link.status)
    }

    @Test
    fun `KEY и HMAC непустые и заданного размера`() {
        val key = Protocol.clientKey()

        assertEquals(32, key.length)
        val hmac = Protocol.hmacSha256("123", key)
        assertTrue(hmac.isNotEmpty())
        assertEquals(44, hmac.length)
    }

    @Test
    fun `операция переживает сериализацию и обратный разбор`() {
        val json = JSONObject()
            .put("ID", "123")
            .put("TYPE", "purse")
            .put("CATEGORY", "10")
            .put("FROMCATEGORY", "1")
            .put("SUBCATEGORY", "5")
            .put("VALUE", 150.5)
            .put("VALUE_CURRENCY", 150.5)
            .put("CURRENCY", "RUB")
            .put("DESCRIPTION", "Кофе")
            .put("STATUS", 1)
            .put("DATA", "2026-10-24")
            .put("TIME", "12:30:00")
            .put("DATA_UP", "")
            .put("UID", "42")

        val entity = RemoteMappers.transaction(json)
        val restored = RemoteMappers.transactionJson(entity)

        assertEquals("123", restored.getString("ID"))
        assertEquals("purse", restored.getString("TYPE"))
        assertEquals("10", restored.getString("CATEGORY"))
        assertEquals(150.5, restored.getDouble("VALUE"), 0.001)
        assertEquals("2026-10-24", restored.getString("DATA"))
        assertEquals("42", restored.getString("UID"))
    }
}
