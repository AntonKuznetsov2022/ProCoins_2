package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.model.Tag

class CreateTagUseCaseTest {

    @Test
    fun `новая метка создаётся с очищенным именем`() = runBlocking {
        val ledger = FakeLedgerRepository()
        val create = CreateTagUseCase(ledger)

        val tag = create("  Поездка   на дачу  ")

        assertEquals("Поездка на дачу", tag?.name)
        assertEquals(listOf("Поездка на дачу"), ledger.tagsSnapshot().map { it.name })
    }

    @Test
    fun `существующая метка переиспользуется вместо дубля`() = runBlocking {
        val ledger = FakeLedgerRepository(tags = listOf(Tag("t1", "Поездка")))
        val create = CreateTagUseCase(ledger)

        val tag = create("поездка")

        assertEquals("t1", tag?.id)
        assertEquals(1, ledger.tagsSnapshot().size)
    }

    @Test
    fun `пустое имя не создаёт метку`() = runBlocking {
        val ledger = FakeLedgerRepository()
        val create = CreateTagUseCase(ledger)

        assertNull(create("   "))
        assertNull(create(""))
        assertTrue(ledger.tagsSnapshot().isEmpty())
    }

    @Test
    fun `слишком длинное имя обрезается по лимиту`() = runBlocking {
        val ledger = FakeLedgerRepository()
        val create = CreateTagUseCase(ledger)

        val tag = create("я".repeat(TAG_NAME_LIMIT + 15))

        assertEquals(TAG_NAME_LIMIT, tag?.name?.length)
    }

    @Test
    fun `поиск метки не зависит от регистра и буквы ё`() {
        val tag = Tag("t1", "Поездка в Ельце")

        assertTrue(tag.matchesQuery("поездка"))
        assertTrue(tag.matchesQuery("ЕЛЬЦЕ"))
        assertTrue(tag.matchesQuery("ё"))
        assertTrue(tag.matchesQuery(""))
        assertTrue(!tag.matchesQuery("отпуск"))
    }
}
