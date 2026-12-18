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

    private companion object {
        const val PAGE_WIDTH = 300
    }
}
