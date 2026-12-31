package ru.procoins.reborn.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.repository.IconLogoRepositoryImpl
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.AppError

/** Кэш логотипов tb_icon: файловый токен, повтор при сбое и чтение с диска. */
class IconLogoRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var remote: FakeGopinkRemote
    private lateinit var sessions: FakeSessionRepository
    private lateinit var repository: IconLogoRepositoryImpl

    @Before
    fun setUp() {
        remote = FakeGopinkRemote()
        sessions = FakeSessionRepository()
        repository = IconLogoRepositoryImpl(
            api = remote,
            sessions = sessions,
            directory = temp.root.resolve("icon-logos"),
        )
    }

    @Test
    fun `логотипы скачиваются один раз и затем читаются из кэша`() = runBlocking {
        val icons = listOf(
            Fixtures.icon(id = "i1", logo = "sberbank.png"),
            Fixtures.icon(id = "i2", logo = null),
            Fixtures.icon(id = "i3", logo = "tbank.png"),
        )
        remote.logoHandler = { _, id, _ -> byteArrayOf(id.substring(1).toInt().toByte()) }

        val first = repository.logos(icons)

        assertEquals(setOf("i1", "i3"), first.keys)
        assertArrayEquals(byteArrayOf(1), first["i1"])
        assertArrayEquals(byteArrayOf(3), first["i3"])
        assertEquals(listOf("token"), remote.fileTokenRequests)
        assertEquals(2, remote.logoRequests.size)

        remote.logoHandler = { _, _, _ -> error("кэш не должен скачиваться повторно") }
        val second = repository.logos(icons)

        assertEquals(setOf("i1", "i3"), second.keys)
        assertEquals(1, remote.fileTokenRequests.size)
        assertEquals(2, remote.logoRequests.size)
    }

    @Test
    fun `без сессии логотипы не запрашиваются`() = runBlocking {
        sessions.clearSession()
        remote.logoHandler = { _, _, _ -> error("без сессии скачивать нельзя") }

        val result = repository.logos(listOf(Fixtures.icon(id = "i1", logo = "sberbank.png")))

        assertTrue(result.isEmpty())
        assertTrue(remote.logoRequests.isEmpty())
        assertTrue(remote.fileTokenRequests.isEmpty())
    }

    @Test
    fun `сбой скачивания повторяется с новым файловым токеном`() = runBlocking {
        val icon = Fixtures.icon(id = "i1", logo = "sberbank.png")
        var calls = 0
        remote.logoHandler = { _, _, _ ->
            calls++
            if (calls == 1) throw ApiErrorException(AppError.Network)
            byteArrayOf(7)
        }

        val result = repository.logos(listOf(icon))

        assertArrayEquals(byteArrayOf(7), result["i1"])
        assertEquals(2, remote.logoRequests.size)
        assertEquals(2, remote.fileTokenRequests.size)
    }
}
