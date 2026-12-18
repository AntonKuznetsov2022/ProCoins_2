package ru.procoins.reborn.ui.screens.form

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Перенос позиции чека в другую статью. Правило одно: своя статья строки важнее статьи покупки,
 * а перенос в статью покупки снова делает строку наследующей — иначе после смены статьи покупки
 * позиция осталась бы в прежней.
 */
class FormLinesTest {

    @Test
    fun `строка без своей статьи наследует статью покупки`() {
        val line = FormLineUi(key = "line-1", subcategoryId = "s1", amount = "100")

        assertEquals("e1", lineCategoryId(line, purchaseCategoryId = "e1"))
    }

    @Test
    fun `перенесённая строка помнит свою статью`() {
        val line = FormLineUi(key = "line-1", subcategoryId = "", amount = "100")
            .movedTo(categoryId = "e2", subcategoryId = "s3", purchaseCategoryId = "e1")

        assertEquals("e2", line.categoryId)
        assertEquals("s3", line.subcategoryId)
        assertEquals("e2", lineCategoryId(line, purchaseCategoryId = "e1"))
    }

    @Test
    fun `перенос в статью покупки снова делает строку наследующей`() {
        val moved = FormLineUi(key = "line-1", categoryId = "e2", subcategoryId = "s3", amount = "100")
            .movedTo(categoryId = "e1", subcategoryId = "s2", purchaseCategoryId = "e1")

        assertEquals("", moved.categoryId)
        assertEquals("s2", moved.subcategoryId)
        // Смена статьи покупки после такого переноса уводит строку вместе с покупкой.
        assertEquals("e9", lineCategoryId(moved, purchaseCategoryId = "e9"))
    }

    @Test
    fun `строка без подкатегории остаётся в статье и не теряет перенос`() {
        val moved = FormLineUi(key = "line-1", subcategoryId = "s1", amount = "100")
            .movedTo(categoryId = "e2", subcategoryId = "", purchaseCategoryId = "e1")

        assertEquals("e2", moved.categoryId)
        assertEquals("", moved.subcategoryId)
    }
}
