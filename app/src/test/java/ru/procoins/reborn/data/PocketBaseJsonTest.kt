package ru.procoins.reborn.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.data.mapper.PocketBaseMappers
import ru.procoins.reborn.data.mapper.toDomain
import ru.procoins.reborn.data.remote.PocketBaseJson
import ru.procoins.reborn.data.remote.RateDto
import ru.procoins.reborn.data.remote.SubscriptionDto
import ru.procoins.reborn.domain.model.SecurityType
import ru.procoins.reborn.domain.model.SubscriptionStatus
import ru.procoins.reborn.domain.model.SubscriptionTier

/** Разбор JSON PocketBase и перевод DTO в домен. */
class PocketBaseJsonTest {

    @Test
    fun `курс читается, а нулевой и нечисловой отбрасываются`() {
        val rate = PocketBaseJson.rate(JSONObject("""{"NAME":"usd","VALUE":82.0458}"""))
        assertNotNull(rate)
        assertEquals("usd", rate!!.name)
        assertEquals(82.0458, rate.value, 0.00001)

        assertNull(PocketBaseJson.rate(JSONObject("""{"NAME":"BAD","VALUE":0}""")))
        assertNull(PocketBaseJson.rate(JSONObject("""{"NAME":"BAD","VALUE":"oops"}""")))
        assertNull(PocketBaseJson.rate(JSONObject("""{"NAME":"","VALUE":1}""")))

        val mapped = PocketBaseMappers.rates(
            listOf(
                RateDto("usd", 82.0458),
                RateDto("eur", 87.6085),
                RateDto("bad", 0.0),
            )
        )
        assertEquals(mapOf("USD" to 82.0458, "EUR" to 87.6085), mapped)
    }

    @Test
    fun `бумага получает все поля и тип, неизвестный тип не теряется`() {
        val dto = PocketBaseJson.security(
            JSONObject(
                """
                {"SECID":"SBER","SHORTNAME":"Сбербанк","SECNAME":"Сбербанк России ПАО",
                 "TYPE":"stock","BOARD":"TQBR","INSTRID":"EQIN","FACEUNIT":"SUR",
                 "BOND_TYPE":"","STATUS":1,"updated":"2026-12-25 11:13:46.110Z"}
                """.trimIndent()
            )
        )
        assertEquals("SBER", dto.secid)
        assertEquals("Сбербанк", dto.shortName)
        assertEquals("stock", dto.type)
        assertEquals("TQBR", dto.board)
        assertEquals(1, dto.status)
        assertEquals("2026-12-25 11:13:46.110Z", dto.updated)

        val domain = PocketBaseMappers.security(PocketBaseMappers.securityEntity(dto))
        assertEquals(SecurityType.Stock, domain.type)

        val unknown = PocketBaseJson.security(JSONObject("""{"SECID":"X1","TYPE":"future","STATUS":1}"""))
        val unknownDomain = PocketBaseMappers.security(PocketBaseMappers.securityEntity(unknown))
        assertEquals(SecurityType.Other, unknownDomain.type)
    }

    @Test
    fun `котировка читает семантику index и null-числа как ноль`() {
        val dto = PocketBaseJson.quote(
            JSONObject(
                """
                {"SECID":"IMOEX","TYPE":"index","VALUE":2206.22,"CHANGE":24.45,
                 "CHANGE_PCT":1.12,"LAST":0,"MARKETPRICE":0,"ACCRUEDINT":0,
                 "CURRENTVALUE":2206.22,"LASTCHANGEPRC":1.12,"LASTCHANGE":24.45,
                 "UPDATE_AT":"2026-12-25 11:36:52.035Z"}
                """.trimIndent()
            )
        )
        assertEquals("IMOEX", dto.secid)
        assertEquals(2206.22, dto.currentValue, 0.00001)
        assertEquals(24.45, dto.lastChange, 0.00001)
        assertEquals(SecurityType.Index, PocketBaseMappers.quote(PocketBaseMappers.quoteEntity(dto)).type)
        assertEquals("2026-12-25 11:36:52.035Z", dto.updatedAt)

        val sparse = PocketBaseJson.quote(JSONObject("""{"SECID":"SBER","TYPE":"stock","VALUE":null}"""))
        assertEquals(0.0, sparse.value, 0.0)
        assertEquals(0.0, sparse.changePct, 0.0)
    }

    @Test
    fun `инвестиция читается и получает владельца из сессии`() {
        val dto = PocketBaseJson.investment(
            JSONObject(
                """
                {"id":"srv-1","owner":"remote-owner","client_id":"cid-1","TYPE":"buy",
                 "SECURITY":"SBER","ACCOUNT":"Брокерский","QTY":10,"PRICE":270,
                 "VALUE":2700,"DATA":"2026-12-12","TIME":"14:30","STATUS":1,
                 "updated":"2026-12-12 11:00:00.000Z"}
                """.trimIndent()
            )
        )
        assertEquals("srv-1", dto.id)
        assertEquals("cid-1", dto.clientId)
        assertEquals(2700.0, dto.value, 0.0)

        val entity = PocketBaseMappers.investmentEntity(dto, "owner-session")
        assertEquals("owner-session", entity.owner)
        assertEquals(false, entity.dirty)
        assertEquals("2026-12-12 11:00:00.000Z", entity.updated)

        val body = PocketBaseMappers.createInvestmentBody(entity)
        assertEquals("owner-session", body.getString("owner"))
        assertEquals("cid-1", body.getString("client_id"))
        assertEquals("SBER", body.getString("SECURITY"))
        val patch = PocketBaseMappers.updateInvestmentBody(entity)
        assertTrue(!patch.has("owner"))
        assertTrue(!patch.has("client_id"))
        assertEquals("buy", patch.getString("TYPE"))
    }

    @Test
    fun `auth-ответ и отсутствие обязательных полей`() {
        val auth = PocketBaseJson.auth(
            JSONObject("""{"token":"tok","record":{"id":"u1","email":"user@gopinkmoney.ru"}}""")
        )
        assertEquals("tok", auth.token)
        assertEquals("u1", auth.recordId)
        assertEquals("user@gopinkmoney.ru", auth.email)

        try {
            PocketBaseJson.security(JSONObject("""{"SHORTNAME":"Без тикера"}"""))
            error("Ожидалась ошибка разбора")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("SECID"))
        }
        try {
            PocketBaseJson.investment(JSONObject("""{"id":"srv","client_id":""}"""))
            error("Ожидалась ошибка разбора")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("client_id"))
        }
    }

    @Test
    fun `коды ошибок валидации читаются по полям, текст ответа не нужен`() {
        val codes = PocketBaseJson.errorCodes(
            """
            {"status":400,"message":"Failed to create record.",
             "data":{"email":{"code":"validation_not_unique","message":"Already used."},
                     "password":{"code":"validation_min_text_constraint","message":"Too short."}}}
            """.trimIndent()
        )
        assertEquals(
            mapOf(
                "email" to "validation_not_unique",
                "password" to "validation_min_text_constraint",
            ),
            codes,
        )
        assertTrue(PocketBaseJson.errorCodes("not-json").isEmpty())
        assertTrue(PocketBaseJson.errorCodes("""{"data":{}}""").isEmpty())
    }

    @Test
    fun `подписка разбирается в домен, неизвестный tier не превращается в free`() {
        val dto = PocketBaseJson.subscription(
            JSONObject(
                """
                {"tier":"pro","status":"active","paid_until":"2026-12-31 23:59:59.000Z"}
                """.trimIndent()
            )
        )
        assertEquals("pro", dto.tier)
        assertEquals("active", dto.status)
        val domain = PocketBaseMappers.subscription(dto)
        assertEquals(SubscriptionTier.PRO, domain.tier)
        assertEquals(SubscriptionStatus.ACTIVE, domain.status)
        assertEquals(
            java.time.Instant.parse("2026-12-31T23:59:59Z").toEpochMilli(),
            domain.paidUntil,
        )

        val free = PocketBaseMappers.subscription(SubscriptionDto("free", "canceled", null))
        assertEquals(SubscriptionTier.FREE, free.tier)
        assertEquals(SubscriptionStatus.CANCELED, free.status)
        assertNull(free.paidUntil)

        try {
            PocketBaseMappers.subscription(SubscriptionDto("gold", "active", null))
            error("Ожидалась ошибка разбора")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("tier"))
        }
        try {
            PocketBaseMappers.subscription(SubscriptionDto("pro", "active", "bad-date"))
            error("Ожидалась ошибка разбора")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("дата"))
        }
    }

    @Test
    fun `иконка tb_icon разбирается со scopes, логотипом и стилем`() {
        val dto = PocketBaseJson.icon(
            JSONObject(
                """
                {"id":"i1","CODE":"bank_sberbank","ICON_NAME":"AccountBalance",
                 "STYLE":"outlined","LABEL_RU":"СберБанк","SCOPES":["account","expense"],
                 "LOGO":"sberbank.png","POSITION":1010,"ACTIVE":true}
                """.trimIndent()
            )
        )
        assertEquals("i1", dto.id)
        assertEquals("bank_sberbank", dto.code)
        assertEquals("AccountBalance", dto.iconName)
        assertEquals("outlined", dto.style)
        assertEquals(listOf("account", "expense"), dto.scopes)
        assertEquals("sberbank.png", dto.logo)
        val entity = PocketBaseMappers.iconEntity(dto)
        assertEquals("account,expense", entity.scopes)
        val domain = entity.toDomain()
        assertEquals(ru.procoins.reborn.domain.model.IconStyle.Outlined, domain.style)
        assertEquals(
            setOf(
                ru.procoins.reborn.domain.model.IconScope.Account,
                ru.procoins.reborn.domain.model.IconScope.Expense,
            ),
            domain.scopes,
        )
        assertEquals("sberbank.png", domain.logo)

        val emptyLogo = PocketBaseJson.icon(
            JSONObject("""{"id":"i2","ICON_NAME":"CreditCard","STYLE":"outlined","ACTIVE":true}""")
        )
        assertNull(emptyLogo.logo)
        assertTrue(PocketBaseMappers.iconEntity(emptyLogo).logo.isEmpty())
    }

    @Test
    fun `счёт tb_account разбирается и PATCH шлёт version+1`() {
        val dto = PocketBaseJson.account(
            JSONObject(
                """
                {"id":"a1","NAME":"Карта","KIND":"card","CURRENCY":"RUB",
                 "OPENING_BALANCE_MINOR":4500000,"POSITION":10,"ARCHIVED":false,
                 "INCLUDE_IN_BALANCE":true,"SHOW_IN_REPORT":false,"ICON":"i1",
                 "version":3,"owner":"u1","deleted_at":""}
                """.trimIndent()
            )
        )
        assertEquals("a1", dto.id)
        assertEquals(4_500_000L, dto.openingBalanceMinor)
        assertEquals("i1", dto.iconId)
        assertEquals(3, dto.version)
        val entity = PocketBaseMappers.accountEntity(dto)
        assertEquals(false, entity.showInReport)
        assertEquals(false, entity.dirty)
        val category = entity.toDomain()
        assertEquals("purse", category.rawType)
        assertEquals("card", category.subtype)
        assertEquals(45_000.0, category.value, 0.0001)
        assertEquals("i1", category.icon)
        assertTrue(category.color.isEmpty())
        assertTrue(category.showInReport.not())

        val body = PocketBaseMappers.accountUpdateBody(entity.copy(dirty = true))
        assertEquals("Карта", body.getString("NAME"))
        assertEquals("card", body.getString("KIND"))
        assertEquals(4_500_000L, body.getLong("OPENING_BALANCE_MINOR"))
        assertEquals("i1", body.getString("ICON"))
        assertEquals(4, body.getInt("version"))
        assertTrue(body.has("SHOW_IN_REPORT"))
        assertTrue(!body.has("owner"))
    }
}
