package ru.procoins.reborn.domain.usecase

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Общий снимок базы: одна загрузка на все экраны и перечитка после изменения данных.
 * Именно это убирает тройное чтение 19 тысяч операций при первом заходе во вкладки.
 */
class LedgerSnapshotCacheTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `снимок читается один раз на всех потребителей`() = runBlocking {
        var loads = 0
        val cache = cache(load = { snapshot(++loads) })

        val first = cache.get()
        val second = cache.get()

        assertEquals(1, loads)
        assertSame(first, second)
        assertEquals(0L, cache.version.value)
    }

    @Test
    fun `invalidate заставляет перечитать базу и поднимает версию`() = runBlocking {
        var loads = 0
        val cache = cache(load = { snapshot(++loads) })

        cache.get()
        cache.invalidate()
        val reloaded = cache.get()

        assertEquals(2, loads)
        assertEquals(2.0, reloaded.rates.getValue("RUB"), 0.0)
        assertEquals(1L, cache.version.value)
    }

    @Test
    fun `refreshLocal отдаёт свежий снимок подписчикам до возврата на экран`() = runBlocking {
        var loads = 0
        val cache = cache(load = { snapshot(++loads) })
        cache.get()
        val received = async(start = CoroutineStart.UNDISPATCHED) {
            cache.localSnapshots.first().also { it.markApplied() }
        }

        val fresh = cache.refreshLocal()

        assertSame(fresh, received.await().snapshot)
        assertEquals(2, loads)
        assertEquals(2.0, fresh.rates.getValue("RUB"), 0.0)
        assertEquals(1L, cache.version.value)
    }

    @Test
    fun `изменение таблиц из Room сбрасывает снимок`() = runBlocking {
        var loads = 0
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val cache = LedgerSnapshotCache(
            load = { snapshot(++loads) },
            changes = changes,
            scope = scope,
        )

        cache.get()
        awaitSubscriber(changes)
        changes.emit(Unit)
        awaitVersion(cache, 1L)
        cache.get()

        assertEquals(2, loads)
    }

    @Test
    fun `ошибка загрузки не кэшируется`() = runBlocking {
        var attempts = 0
        val cache = cache(
            load = {
                attempts++
                if (attempts == 1) error("база недоступна") else snapshot(attempts)
            },
        )

        runCatching { cache.get() }
        val recovered = cache.get()

        assertEquals(2, attempts)
        assertEquals(2.0, recovered.rates.getValue("RUB"), 0.0)
    }

    private fun cache(load: suspend () -> LedgerSnapshot) = LedgerSnapshotCache(
        load = load,
        changes = MutableSharedFlow(),
        scope = scope,
    )

    /** Метка загрузки в курсах: по ней видно, какой экземпляр снимка вернулся. */
    private fun snapshot(loads: Int) = LedgerSnapshot(
        transactions = emptyList(),
        categories = emptyList(),
        subcategories = emptyList(),
        rates = mapOf("RUB" to loads.toDouble()),
    )

    private suspend fun awaitVersion(cache: LedgerSnapshotCache, expected: Long) {
        repeat(100) {
            if (cache.version.value == expected) return
            delay(10)
        }
        error("версия не обновилась: ${cache.version.value}")
    }

    /** `MutableSharedFlow` без replay теряет эмит до подписки — ждём, пока кэш подпишется. */
    private suspend fun awaitSubscriber(changes: MutableSharedFlow<Unit>) {
        repeat(100) {
            if (changes.subscriptionCount.value > 0) return
            delay(10)
        }
        error("кэш не подписался на изменения")
    }
}
