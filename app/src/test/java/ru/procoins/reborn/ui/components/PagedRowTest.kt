package ru.procoins.reborn.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Формула текущей страницы [PagedRow]: точка переключается на половине страницы в обе
 * стороны, а не на границе `firstVisibleItemIndex`. Сама прокрутка — ручной прогон (§10),
 * здесь проверяется арифметика порога и защита от пустых ограничений.
 */
class PagedRowTest {

    @Test
    fun `до половины страницы точка стоит на первой`() {
        assertEquals(0, pagedRowPage(0, 0, PAGE_WIDTH, 3))
        assertEquals(0, pagedRowPage(0, PAGE_WIDTH / 2 - 1, PAGE_WIDTH, 3))
    }

    @Test
    fun `на половине страницы точка переходит вперёд`() {
        assertEquals(1, pagedRowPage(0, PAGE_WIDTH / 2, PAGE_WIDTH, 3))
        assertEquals(1, pagedRowPage(0, PAGE_WIDTH - 1, PAGE_WIDTH, 3))
    }

    @Test
    fun `назад точка возвращается на половине, а не в начале жеста`() {
        assertEquals(1, pagedRowPage(0, PAGE_WIDTH, PAGE_WIDTH, 4))
        assertEquals(1, pagedRowPage(0, PAGE_WIDTH / 2 + 1, PAGE_WIDTH, 4))
        assertEquals(0, pagedRowPage(0, PAGE_WIDTH / 2 - 1, PAGE_WIDTH, 4))
    }

    @Test
    fun `следующая страница считается от своего индекса`() {
        assertEquals(1, pagedRowPage(1, 0, PAGE_WIDTH, 3))
        assertEquals(1, pagedRowPage(1, PAGE_WIDTH / 2 - 1, PAGE_WIDTH, 3))
        assertEquals(2, pagedRowPage(1, PAGE_WIDTH / 2, PAGE_WIDTH, 3))
    }

    @Test
    fun `последняя страница не уезжает за границу`() {
        assertEquals(2, pagedRowPage(2, PAGE_WIDTH, PAGE_WIDTH, 3))
        assertEquals(2, pagedRowPage(3, 0, PAGE_WIDTH, 3))
    }

    @Test
    fun `нулевая ширина не делит на ноль`() {
        assertEquals(0, pagedRowPage(0, 100, 0, 3))
        assertEquals(2, pagedRowPage(2, 100, 0, 3))
        assertEquals(2, pagedRowPage(5, 100, 0, 3))
    }

    @Test
    fun `пустой блок не даёт страницы`() {
        assertEquals(0, pagedRowPage(0, 100, PAGE_WIDTH, 0))
    }

    @Test
    fun `быстрый толчок листает только одну страницу`() {
        assertEquals(1, pagedRowFlingTarget(0f, 5_000f, 6, 1_000f))
        assertEquals(2, pagedRowFlingTarget(1.4f, 5_000f, 6, 1_000f))
        assertEquals(0, pagedRowFlingTarget(0f, -5_000f, 6, 1_000f))
        assertEquals(1, pagedRowFlingTarget(1.4f, -5_000f, 6, 1_000f))
    }

    @Test
    fun `медленный толчок возвращает к ближайшей странице`() {
        assertEquals(0, pagedRowFlingTarget(0.3f, 100f, 6, 1_000f))
        assertEquals(1, pagedRowFlingTarget(0.7f, 100f, 6, 1_000f))
        assertEquals(1, pagedRowFlingTarget(0.7f, -100f, 6, 1_000f))
    }

    @Test
    fun `флинг не уезжает за последнюю страницу`() {
        assertEquals(5, pagedRowFlingTarget(5f, 9_000f, 6, 1_000f))
        assertEquals(0, pagedRowFlingTarget(0f, -9_000f, 6, 1_000f))
        assertEquals(0, pagedRowFlingTarget(0f, 9_000f, 1, 1_000f))
        assertEquals(0, pagedRowFlingTarget(0f, 9_000f, 0, 1_000f))
    }

    private companion object {
        const val PAGE_WIDTH = 300
    }
}
