package ru.procoins.reborn.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.local.entity.InvestmentEntity
import ru.procoins.reborn.data.local.entity.InvestmentSyncStateEntity
import ru.procoins.reborn.data.local.entity.QuoteEntity
import ru.procoins.reborn.data.local.entity.SecurityEntity

/** DAO обновляет существующие строки рынка, инвестиций и курсора без потери ключей. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InvestDaoTest {

    @Test
    fun `upsert обновляет бумагу, котировку, инвестицию и курсор`() = runBlocking {
        val db = roomDatabase()
        try {
            val security = SecurityEntity(
                secid = "SBER",
                shortName = "Сбербанк",
                secName = "Сбербанк России",
                type = "stock",
                board = "TQBR",
                instrId = "",
                faceUnit = "",
                bondType = "",
                status = 1,
                updated = "2026-12-25 11:00:00.000Z",
            )
            db.markets().upsertSecurities(listOf(security))
            db.markets().upsertSecurities(listOf(security.copy(shortName = "Сбербанк обновлён")))
            assertEquals(
                "Сбербанк обновлён",
                db.markets().observeActiveSecurities().first().single().shortName,
            )

            val quote = QuoteEntity(
                secid = "SBER",
                type = "stock",
                value = 277.98,
                change = 3.2,
                changePct = 1.16,
                last = 277.98,
                marketPrice = 277.0,
                accruedInt = 0.0,
                currentValue = 277.98,
                lastChangePrc = 1.16,
                lastChange = 3.2,
                updatedAt = "2026-12-25 11:30:00.000Z",
            )
            db.markets().upsertQuotes(listOf(quote))
            db.markets().upsertQuotes(listOf(quote.copy(value = 280.0)))
            assertEquals(280.0, db.markets().observeQuotes().first().single().value, 0.0)

            val investment = InvestmentEntity(
                owner = "owner-1",
                clientId = "cid-1",
                serverId = null,
                type = "buy",
                security = "SBER",
                account = "Брокерский",
                qty = 10.0,
                price = 270.0,
                value = 2700.0,
                data = "2026-12-12",
                time = "14:30",
                status = 1,
                updated = null,
                dirty = true,
            )
            db.investments().upsert(investment)
            db.investments().upsert(
                investment.copy(serverId = "srv-1", updated = "2026-12-12 11:00:00.000Z", dirty = false)
            )
            db.investments().upsertAll(
                listOf(investment.copy(account = "ИИС", value = 3000.0))
            )
            val stored = db.investments().byClientId("owner-1", "cid-1")
            assertEquals("ИИС", stored?.account)
            assertEquals(3000.0, stored?.value ?: 0.0, 0.0)
            assertEquals(null, stored?.serverId)

            db.investments().saveCursor(InvestmentSyncStateEntity("owner-1", "2026-12-12 10:00:00.000Z", "srv-1"))
            db.investments().saveCursor(InvestmentSyncStateEntity("owner-1", "2026-12-12 11:00:00.000Z", "srv-2"))
            assertEquals("srv-2", db.investments().cursor("owner-1")?.lastId)
        } finally {
            db.close()
        }
    }
}
