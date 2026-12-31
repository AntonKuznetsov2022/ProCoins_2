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
    fun `снимок отдаёт счета из tb_account и активные иконки tb_icon`() = runBlocking {
        db.categories().upsert(listOf(categoryEntity(id = "e1", name = "Еда")))
        db.accounts().upsert(
            listOf(
                accountEntity(
                    id = "a1",
                    name = "Карта",
                    kind = "card",
                    openingBalanceMinor = 12_345L,
                    includeInBalance = false,
                    showInReport = false,
                    iconId = "i1",
                    position = 3,
                ),
                accountEntity(id = "a2", archived = true),
                accountEntity(id = "a3", deletedAt = "2026-12-30"),
            ),
        )
        db.icons().upsert(
            listOf(
                iconEntity(id = "i2", position = 2, active = false),
                iconEntity(id = "i1", position = 1),
            ),
        )

        val all = repo.categoriesSnapshot()
        assertEquals(setOf("e1", "a1"), all.map { it.id }.toSet())
        val account = all.first { it.id == "a1" }
        assertEquals("purse_done", account.rawType)
        assertEquals("card", account.subtype)
        assertEquals(123.45, account.value, DELTA)
        assertEquals("i1", account.icon)
        assertTrue(account.color.isEmpty())
        assertTrue(!account.showInReport)

        assertEquals(listOf("i1"), repo.iconsSnapshot().map { it.id })
        assertEquals(listOf("e1", "a1"), repo.observeCategories().first().map { it.id })
    }

    @Test
    fun `позиции счетов меняются транзакцией и становятся грязными`() = runBlocking {
        db.accounts().upsert(
            listOf(
                accountEntity(id = "c1", position = 0),
                accountEntity(id = "c2", position = 1),
            ),
        )

        repo.updateAccountPositions(mapOf("c1" to 5, "c2" to 0))

        val active = repo.categoriesSnapshot()
        assertEquals(listOf("c2", "c1"), active.map { it.id })
        assertEquals(listOf(0, 5), active.map { it.position })
        assertTrue(db.accounts().dirty().map { it.id }.containsAll(listOf("c1", "c2")))
        repo.updateAccountPositions(emptyMap())
        assertEquals(listOf("c2", "c1"), repo.categoriesSnapshot().map { it.id })
    }

    @Test
    fun `правка счёта обновляет поля и вид, сохраняет версию и не трогает совпавшую строку`() =
        runBlocking {
            db.accounts().upsert(
                listOf(
                    accountEntity(
                        id = "c1",
                        name = "Старое",
                        kind = "card",
                        currency = "RUB",
                        openingBalanceMinor = 1_000L,
                        position = 4,
                        archived = false,
                        includeInBalance = true,
                        showInReport = true,
                        iconId = "old",
                        version = 7,
                        owner = "u1",
                        deletedAt = "",
                        dirty = false,
                    ),
                ),
            )

            repo.updateAccount("c1", "Новое", "saving", "new", "USD", 2_500L, false, false)
            val updated = db.accounts().byId("c1")!!
            assertEquals("Новое", updated.name)
            assertEquals("saving", updated.kind)
            assertEquals("new", updated.iconId)
            assertEquals("USD", updated.currency)
            assertEquals(2_500L, updated.openingBalanceMinor)
            assertEquals(false, updated.includeInBalance)
            assertEquals(false, updated.showInReport)
            assertEquals(true, updated.dirty)
            assertEquals(4, updated.position)
            assertEquals(7, updated.version)
            assertEquals("u1", updated.owner)

            db.accounts().upsert(listOf(updated.copy(dirty = false)))
            repo.updateAccount("c1", "Новое", "saving", "new", "USD", 2_500L, false, false)
            assertEquals(false, db.accounts().byId("c1")!!.dirty)

            repo.updateAccount("missing", "x", "other", "", "RUB", 0L, true, true)
            assertEquals(1, db.accounts().all().size)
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

    @Test
    fun `связи меток разных позиций не перетирают друг друга`() = runBlocking {
        val tagA = repo.createTag("Дом")
        val tagB = repo.createTag("Работа")
        val operations = (1..20).map { "op-$it" }

        // Позиции покупки сохраняются подряд, в одну миллисекунду: ID связей должны быть разными.
        val fixedClock = LedgerRepositoryImpl(db, session, clock = { 1_000L })
        operations.forEach { op ->
            fixedClock.replaceTagLinks(op, setOf(tagA.id, tagB.id))
        }

        operations.forEach { op ->
            assertEquals(setOf(tagA.id, tagB.id), repo.tagIdsForTransaction(op))
        }
        val active = db.tagLinks().dirty().filter { it.status == 1 }
        assertEquals(operations.size * 2, active.size)
        assertEquals(active.size, active.map { it.id }.distinct().size)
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
