package ru.procoins.reborn.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.procoins.reborn.domain.model.TransactionKind

/**
 * Иконка строки выбирается по смыслу статьи: список из двадцати расходов не должен состоять из
 * одного пакета. Проверяем границы правил — частное вперёд общего, серверная иконка и вид
 * операции как запасные источники.
 */
class CategoryIconsTest {

    private fun iconOf(
        category: String?,
        content: String = "",
        serverIcon: String = "",
        kind: TransactionKind = TransactionKind.Expense,
    ): String = categoryIcon(
        categoryName = category,
        categoryIcon = serverIcon,
        content = content,
        kind = kind,
    ).name

    @Test
    fun `кафе по подкатегории узнаётся по чашке`() {
        assertEquals(
            "Outlined.LocalCafe",
            iconOf("Рестораны/Бары/Кофейни", content = "Кофейня"),
        )
    }

    @Test
    fun `заправка важнее общего авто`() {
        assertEquals("Outlined.LocalGasStation", iconOf("Авто", content = "АЗС Лукойл"))
        assertEquals("Outlined.DirectionsCar", iconOf("Авто", content = "Мойка"))
    }

    @Test
    fun `аттракционы важнее общего досуга`() {
        assertEquals("Outlined.Attractions", iconOf("Досуг", content = "Аттракционы"))
    }

    @Test
    fun `аптека важнее общего здоровья`() {
        assertEquals("Outlined.LocalPharmacy", iconOf("Здоровье", content = "Аптека Столички"))
        assertEquals("Outlined.MedicalServices", iconOf("Здоровье", content = "Стоматология"))
    }

    @Test
    fun `копилка не читается как зарплата`() {
        assertEquals("Outlined.Savings", iconOf("Копилка", content = "Перевод в копилку"))
    }

    @Test
    fun `серверная иконка — когда название не опознано`() {
        assertEquals(
            "Outlined.LocalGroceryStore",
            iconOf("Статья 42", serverIcon = "ic_food"),
        )
    }

    @Test
    fun `неизвестная статья падает на вид операции`() {
        assertEquals("Outlined.Receipt", iconOf("Статья 42"))
        assertEquals(
            "Outlined.Payments",
            iconOf("Статья 42", kind = TransactionKind.Income),
        )
        assertEquals(
            "Outlined.SyncAlt",
            iconOf("Статья 42", kind = TransactionKind.Transfer),
        )
    }
}
