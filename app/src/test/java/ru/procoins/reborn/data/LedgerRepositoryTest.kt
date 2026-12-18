package ru.procoins.reborn.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.repository.LedgerRepositoryImpl
import ru.procoins.reborn.data.repository.SessionExpiredException
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.Transaction

/** Репозиторий ledger поверх настоящей in-memory Room: маппинг, правки, удаление, метки. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LedgerRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var session: FakeSessionRepository
    private lateinit var repo: LedgerRepositoryImpl

    @Before
    fun setUp() {
        db = roomDatabase()
        session = FakeSessionRepository()
        repo = LedgerRepositoryImpl(db, session)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `месячный поток отдаёт только активные строки своих границ`() = runBlocking {
        db.transactions().upsert(
            listOf(
                txEntity(id = "sep", data = "2026-09-30", time = "23:59:59"),
                txEntity(id = "oct1", data = "2026-10-01", time = "00:00:00"),
                txEntity(id = "oct31", data = "2026-10-31", time = "23:59:59"),
                txEntity(id = "nov", data = "2026-11-01", time = "00:00:00"),
                txEntity(id = "deleted", data = "2026-10-15", status = 0),
                txEntity(id = "dec", data = "2026-12-31", time = "23:59:59"),
                txEntity(id = "jan", data = "2027-01-01", time = "00:00:00"),
            ),
        )

        val october = repo.observeTransactions(MonthKey("2026-10")).first()
        assertEquals(listOf("oct31", "oct1"), october.map { it.id })
        assertEquals("e1", october.first().categoryId)
        assertEquals("a1", october.first().accountId)

        val december = repo.observeTransactions(MonthKey("2026-12")).first()
        assertEquals(listOf("dec"), december.map { it.id })
    }

    @Test
    fun `потоки справочников возвращают активные строки по порядку`() = runBlocking {
        db.categories().upsert(
            listOf(
                categoryEntity(id = "c2", name = "Вторая", position = 2),
                categoryEntity(id = "c1", name = "Первая", position = 1),
                categoryEntity(id = "c3", name = "Скрытая", position = 3, status = 0),
            ),
        )
        db.subcategories().upsert(
            listOf(
                subcategoryEntity(id = "s2", name = "Вторая", position = 2),
                subcategoryEntity(id = "s1", name = "Первая", position = 1),
                subcategoryEntity(id = "s3", name = "Скрытая", position = 3, status = 0),
            ),
        )

        assertEquals(listOf("c1", "c2"), repo.observeCategories().first().map { it.id })
        assertEquals(listOf("s1", "s2"), repo.observeSubcategories().first().map { it.id })
    }

    @Test
    fun `снимки таблиц отдают доменные модели`() = runBlocking {
        db.transactions().upsert(
            listOf(
                txEntity(
                    id = "t1",
                    value = 150.0,
                    valueCurrency = 140.0,
                    period = 4,
                    iteration = "3",
                    imageUri = "img",
                    data2 = "d2",
                    child = "parent",
                    idSplit = "split-1",
                ),
                txEntity(id = "t2", status = 0, idSplit = "split-1"),
                txEntity(id = "t3", idSplit = "split-1"),
            ),
        )
        db.categories().upsert(listOf(categoryEntity(id = "e1", name = "Еда", position = 1)))
        db.subcategories().upsert(
            listOf(
                subcategoryEntity(id = "s1", name = "Кофе", categoryId = "e1"),
                subcategoryEntity(id = "s2", name = "Дом", categoryId = "e2"),
            ),
        )
        db.budgets().upsert(listOf(budgetEntity(id = "b1", value = 700.0, date = "2026-10-01")))
        db.tags().upsert(listOf(tagEntity(id = "tag1", name = "Дом")))

        assertEquals(listOf("t1", "t3"), repo.transactionsSnapshot().map { it.id })
        val saved = repo.transactionsSnapshot().first { it.id == "t1" }
        assertEquals(150.0, saved.amount, DELTA)
        assertEquals(140.0, saved.amountRub, DELTA)
        assertEquals(4, saved.period)
        assertEquals("3", saved.iteration)
        assertEquals("img", saved.imageUri)
        assertEquals("d2", saved.data2)
        assertEquals("parent", saved.child)
        assertEquals("split-1", saved.idSplit)
        assertEquals(listOf("t1", "t3"), repo.splitPurchase("split-1").map { it.id })

        assertEquals(listOf("e1"), repo.categoriesSnapshot().map { it.id })
        assertEquals(listOf("s1", "s2"), repo.allSubcategories().map { it.id })
        assertEquals(listOf("s1"), repo.subcategoriesSnapshot("e1").map { it.id })
        assertEquals(listOf("b1"), repo.budgetsSnapshot().map { it.id })
        assertEquals(700.0, repo.budgetsSnapshot().single().value, DELTA)
        assertEquals(listOf("tag1"), repo.tagsSnapshot().map { it.id })
        assertEquals("e1", repo.transaction("t1")?.categoryId)
        assertNull(repo.transaction("missing"))
        assertEquals(2, repo.countTransactions())
    }

    @Test
    fun `save и create сохраняют скрытые поля, uid и время`() = runBlocking {
        val incoming = Transaction(
            id = "saved",
            rawType = "purse",
            categoryId = "e1",
            accountId = "a1",
            subcategoryId = "s1",
            amount = 42.0,
            amountRub = 42.0,
            currency = "RUB",
            description = "ручная",
            date = "2026-10-10",
            time = "",
            status = 1,
            period = 5,
            iteration = "2",
            imageUri = "content://photo",
            data2 = "d2",
            child = "ch",
            idSplit = "split",
        )
        repo.save(incoming)

        val stored = repo.transaction("saved")!!
        assertEquals("u1", stored.uid)
        assertEquals("", stored.time)
        assertEquals(5, stored.period)
        assertEquals("2", stored.iteration)
        assertEquals("content://photo", stored.imageUri)
        assertEquals("d2", stored.data2)
        assertEquals("ch", stored.child)
        assertEquals("split", stored.idSplit)
        assertEquals("", db.transactions().byId("saved")!!.dataUp)

        val blank = incoming.copy(id = "", time = "", uid = "")
        val id = repo.create(blank)
        assertTrue(id.isNotBlank())
        val created = repo.transaction(id)!!
        assertEquals(id, created.id)
        assertEquals("u1", created.uid)
        assertTrue(created.time.matches(Regex("""\d{2}:\d{2}:\d{2}""")))
        assertEquals("content://photo", created.imageUri)

        val explicit = incoming.copy(id = "explicit", time = "08:30:00", uid = "u2")
        assertEquals("explicit", repo.create(explicit))
        assertEquals("u2", repo.transaction("explicit")!!.uid)

        val ids = repo.createAll(listOf(incoming.copy(id = "a"), incoming.copy(id = "b")))
        assertEquals(listOf("a", "b"), ids)
        assertNotNull(repo.transaction("a"))
        assertNotNull(repo.transaction("b"))
        assertTrue(repo.createAll(emptyList()).isEmpty())
    }

    @Test
    fun `без сессии запись и метки падают SessionExpiredException`() = runBlocking {
        val noSession = LedgerRepositoryImpl(db, FakeSessionRepository(null))
        assertThrows(SessionExpiredException::class.java) {
            runBlocking { noSession.save(sample()) }
        }
        assertThrows(SessionExpiredException::class.java) {
            runBlocking { noSession.create(sample()) }
        }
        assertThrows(SessionExpiredException::class.java) {
            runBlocking { noSession.createTag("Дом") }
        }
        assertThrows(SessionExpiredException::class.java) {
            runBlocking { noSession.replaceTagLinks("op1", setOf("tag1")) }
        }
        assertTrue(noSession.createAll(emptyList()).isEmpty())
    }

    @Test
    fun `мягкое удаление и восстановление меняют статус и data_up`() = runBlocking {
        repo.save(sample(id = "t1"))
        assertEquals(1, repo.countTransactions())

        repo.softDelete("t1")
        val deleted = db.transactions().byId("t1")!!
        assertEquals(0, deleted.status)
        assertEquals("", deleted.dataUp)
        assertEquals(1, deleted.period)
        assertEquals("it", deleted.iteration)
        assertEquals(0, repo.countTransactions())
        assertTrue(repo.observeTransactions(MonthKey("2026-10")).first().isEmpty())

        repo.softDelete("missing")
        repo.save(repo.transaction("t1")!!.copy(status = 0, description = "удалено"))
        repo.softDelete("t1")
        assertEquals(0, db.transactions().byId("t1")!!.status)

        repo.save(repo.transaction("t1")!!.copy(status = 1))
        assertEquals(1, repo.countTransactions())
        assertEquals("", db.transactions().byId("t1")!!.dataUp)
    }

    @Test
    fun `позиции счетов меняются транзакцией и становятся грязными`() = runBlocking {
        db.categories().upsert(
            listOf(
                categoryEntity(id = "c1", position = 0, dataUp = "2026-10-01 00:00:00"),
                categoryEntity(id = "c2", position = 1, dataUp = "2026-10-01 00:00:00"),
            ),
        )

        repo.updateAccountPositions(mapOf("c1" to 5, "c2" to 0))

        val active = repo.categoriesSnapshot()
        assertEquals(listOf("c2", "c1"), active.map { it.id })
        assertEquals(listOf(0, 5), active.map { it.position })
        assertTrue(db.categories().dirty().map { it.id }.containsAll(listOf("c1", "c2")))
        repo.updateAccountPositions(emptyMap())
        assertEquals(listOf("c2", "c1"), repo.categoriesSnapshot().map { it.id })
    }

    @Test
    fun `правка счёта обновляет поля, сохраняет скрытые и не трогает совпавшую строку`() = runBlocking {
        db.categories().upsert(
            listOf(
                categoryEntity(
                    id = "c1",
                    name = "Старое",
                    color = "#111111",
                    icon = "old",
                    currency = "RUB",
                    value = 10.0,
                    type = "purse",
                    colorFalse = "#222222",
                    phone = "phone",
                    position = 4,
                    showInReport = 0,
                    subtype = "bank_card",
                    valueLimit = 99.0,
                    multicurrency = "1",
                    dataUp = "2026-10-01 00:00:00",
                ),
            ),
        )

        repo.updateAccount("c1", "Новое", "#333333", "new", "USD", 25.0, "purse_done")
        val updated = db.categories().active().single()
        assertEquals("Новое", updated.name)
        assertEquals("#333333", updated.color)
        assertEquals("new", updated.icon)
        assertEquals("USD", updated.currency)
        assertEquals(25.0, updated.value, DELTA)
        assertEquals("purse_done", updated.type)
        assertEquals("", updated.dataUp)
        assertEquals("#222222", updated.colorFalse)
        assertEquals("phone", updated.phone)
        assertEquals(4, updated.position)
        assertEquals(0, updated.showInReport)
        assertEquals("bank_card", updated.subtype)
        assertEquals(99.0, updated.valueLimit, DELTA)
        assertEquals("1", updated.multicurrency)

        db.categories().markPushed("c1", "2026-10-02 00:00:00")
        repo.updateAccount("c1", "Новое", "#333333", "new", "USD", 25.0, "purse_done")
        assertEquals("2026-10-02 00:00:00", db.categories().active().first { it.id == "c1" }.dataUp)

        repo.updateAccount("missing", "x", "", "", "RUB", 0.0, "purse")
        assertEquals(1, db.categories().active().size)
    }

    @Test
    fun `метки создаются, связи заменяются и читаются по операциям`() = runBlocking {
        val tagA = repo.createTag("Дом")
        val tagB = repo.createTag("Работа")
        assertTrue(tagA.id.isNotBlank())
        assertEquals("u1", db.tags().byId(tagA.id)!!.uid)
        assertEquals("", db.tags().byId(tagA.id)!!.dataUp)
        assertEquals(2, repo.tagsSnapshot().size)

        db.tags().upsert(listOf(tagEntity(id = "z", name = "Аптека"), tagEntity(id = "a", name = "Банк")))
        db.tagLinks().upsert(
            listOf(tagLinkEntity(id = "old", operationId = "op1", tagId = tagA.id, status = 1)),
        )

        repo.replaceTagLinks("op1", setOf(tagB.id, "z"))
        assertEquals(setOf(tagB.id, "z"), repo.tagIdsForTransaction("op1"))
        assertEquals(listOf("Аптека", "Работа"), repo.tagNamesFor(listOf("op1"))["op1"])
        assertEquals(mapOf("op1" to listOf("Аптека", "Работа")), repo.tagNamesFor(listOf("op1", "op1")))
        assertEquals(emptyMap<String, List<String>>(), repo.tagNamesFor(emptyList()))

        val old = db.tagLinks().dirty().first { it.id == "old" }
        assertEquals(0, old.status)
        assertEquals("", old.dataUp)
        assertTrue(db.tagLinks().dirty().any { it.tagId == tagB.id && it.status == 1 && it.dataUp == "" })
        assertEquals(2, db.tagLinks().dirty().count { it.operationId == "op1" && it.status == 1 })

        repo.replaceTagLinks("op1", emptySet())
        assertEquals(emptySet<String>(), repo.tagIdsForTransaction("op1"))
        assertEquals(0, db.tagLinks().dirty().count { it.operationId == "op1" && it.status == 1 })

        // Пачки по 400 id: репозиторий режет IN-запрос, не передавая SQLite слишком много аргументов.
        assertTrue(repo.tagNamesFor((1..401).map { "op-$it" }).isEmpty())
    }

    private fun sample(id: String = "sample") = Transaction(
        id = id,
        rawType = "purse",
        categoryId = "e1",
        accountId = "a1",
        subcategoryId = "",
        amount = 50.0,
        amountRub = 50.0,
        currency = "RUB",
        description = "",
        date = "2026-10-10",
        time = "12:00:00",
        status = 1,
        period = 1,
        iteration = "it",
    )

    private companion object {
        const val DELTA = 0.0001
    }
}
