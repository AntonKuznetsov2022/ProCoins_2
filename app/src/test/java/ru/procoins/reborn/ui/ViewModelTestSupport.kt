package ru.procoins.reborn.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import java.util.concurrent.TimeUnit

/** Снимок базы для JVM-тестов ViewModel: загрузчик и поток инвалидации задаёт тест. */
internal fun testSnapshotCache(
    load: suspend () -> LedgerSnapshot,
    changes: Flow<Unit> = emptyFlow(),
    scope: CoroutineScope,
): LedgerSnapshotCache = LedgerSnapshotCache(load = load, changes = changes, scope = scope)

/**
 * Ждёт нужное состояние ViewModel, попутно прокачивая тестовый планировщик. Фоновые расчёты
 * (например, доска и аналитика на `Dispatchers.Default`) завершаются в реальном времени,
 * поэтому одного `advanceUntilIdle` недостаточно: между прогонами планировщика даём потоку
 * время и снова прокачиваем очередь продолжений на Main.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> TestScope.awaitState(
    flow: StateFlow<T>,
    predicate: (T) -> Boolean,
): T {
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
    while (System.nanoTime() < deadline) {
        advanceUntilIdle()
        val value = flow.value
        if (predicate(value)) return value
        Thread.sleep(5)
    }
    error("Состояние не дождалось условию: ${flow.value}")
}

/** Держит подписку на StateFlow: ViewModel считает экран видимым только при подписчике. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.keepCollected(flow: StateFlow<*>) {
    backgroundScope.launch { flow.collect {} }
    runCurrent()
}
