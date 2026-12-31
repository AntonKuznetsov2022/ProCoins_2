package ru.procoins.reborn.data

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.remote.LegacySession
import ru.procoins.reborn.data.repository.LedgerRepositoryImpl
import ru.procoins.reborn.data.repository.SyncRepositoryImpl
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.CheckoutEntry
import ru.procoins.reborn.domain.model.CheckoutSaveResult
import ru.procoins.reborn.domain.usecase.LoadTransactionFormUseCase
import ru.procoins.reborn.domain.usecase.SaveCheckoutUseCase
import ru.procoins.reborn.domain.usecase.SaveSplitPurchaseUseCase

/** Сохранение покупки из нескольких позиций с меткой поверх настоящей in-memory Room. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CheckoutTagsRoomTest {

    private lateinit var db: AppDatabase
    private lateinit var session: FakeSessionRepository
    private lateinit var repo: LedgerRepositoryImpl

    @Before
    fun setUp() {
        db = roomDatabase()
        session = FakeSessionRepository()
        // Фиксированные часы: позиции покупки сохраняются подряд в одну миллисекунду.
        repo = LedgerRepositoryImpl(db, session, clock = { 1_000L })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `метка покупки ставится на каждую позицию`() = runBlocking {
        db.accounts().upsert(listOf(accountEntity(id = "a1", name = "Кошелёк")))
        db.categories().upsert(
            listOf(
                categoryEntity(id = "e1"),
                categoryEntity(id = "e2"),
            ),
        )
        val tag = repo.createTag("Продукты")

        val result = SaveCheckoutUseCase(repo)(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 100.0),
                CheckoutEntry("e2", "", 200.0),
            ),
            rates = mapOf("RUB" to 1.0),
            tagIds = setOf(tag.id),
        )

        val saved = result as CheckoutSaveResult.Saved
        assertEquals(2, saved.ids.size)
        saved.ids.forEach { id -> assertEquals(setOf(tag.id), repo.tagIdsForTransaction(id)) }
    }

    @Test
    fun `правка покупки видит и сохраняет метку, стоящую не на первой позиции`() = runBlocking {
        db.accounts().upsert(listOf(accountEntity(id = "a1", name = "Кошелёк")))
        db.categories().upsert(
            listOf(
                categoryEntity(id = "e1"),
                categoryEntity(id = "e2"),
            ),
        )
        val tag = repo.createTag("Продукты")
        val created = SaveCheckoutUseCase(repo)(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 100.0),
                CheckoutEntry("e2", "", 200.0),
            ),
            rates = mapOf("RUB" to 1.0),
        ) as CheckoutSaveResult.Saved
        // Так выглядела покупка, сохранённая до исправления ID связей меток: метка есть
        // только у второй позиции.
        repo.replaceTagLinks(created.ids[1], setOf(tag.id))

        val form = LoadTransactionFormUseCase(repo)(transactionId = null, splitId = created.groupId)
        assertEquals(setOf(tag.id), form.selectedTagIds)

        val result = SaveSplitPurchaseUseCase(repo)(
            groupId = created.groupId,
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = form.parts.map { part ->
                CheckoutEntry(
                    categoryId = part.categoryId,
                    subcategoryId = part.subcategoryId,
                    amount = part.amount,
                    id = part.id,
                    comment = part.description,
                )
            },
            rates = mapOf("RUB" to 1.0),
            tagIds = form.selectedTagIds,
        ) as CheckoutSaveResult.Saved

        assertEquals(2, result.ids.size)
        result.ids.forEach { id -> assertEquals(setOf(tag.id), repo.tagIdsForTransaction(id)) }
    }

    @Test
    fun `метки покупки уходят в синхронизацию вместе со связями`() = runBlocking {
        db.accounts().upsert(listOf(accountEntity(id = "a1", name = "Кошелёк")))
        db.categories().upsert(
            listOf(
                categoryEntity(id = "e1"),
                categoryEntity(id = "e2"),
            ),
        )
        val tag = repo.createTag("Продукты")
        val saved = SaveCheckoutUseCase(repo)(
            accountId = "a1",
            date = "2026-10-24",
            description = "",
            currency = "RUB",
            entries = listOf(
                CheckoutEntry("e1", "", 100.0),
                CheckoutEntry("e2", "", 200.0),
            ),
            rates = mapOf("RUB" to 1.0),
            tagIds = setOf(tag.id),
        ) as CheckoutSaveResult.Saved
        val api = FakeRemoteApi()

        val report = SyncRepositoryImpl(
            db,
            api,
            session,
            LegacySession("u1", "ssid", "sspc"),
        ).sync() as ApiResult.Ok

        assertTrue(report.value.pushed >= 3)
        assertEquals(listOf(tag.id), api.pushed["tags.insert"]!!.map { it.getString("ID") })
        val links = api.pushed["tags_link.insert"]!!
        assertEquals(saved.ids.toSet(), links.map { it.getString("ID_OPERATION") }.toSet())
        assertEquals(listOf(tag.id), links.map { it.getString("ID_TAG") }.distinct())
        assertEquals(listOf(1), links.map { it.getInt("STATUS") }.distinct())
    }
}
