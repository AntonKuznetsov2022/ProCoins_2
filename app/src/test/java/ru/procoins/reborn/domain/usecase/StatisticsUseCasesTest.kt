package ru.procoins.reborn.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.PeriodRange
import ru.procoins.reborn.domain.model.StatPeriod
import java.time.LocalDate

class StatisticsUseCasesTest {

    private val buildRange = BuildPeriodRangeUseCase()
    private val buildStatistics = BuildStatisticsUseCase(BuildCategoryStructureUseCase())

    private val today = LocalDate.of(2026, 10, 24)

    @Test
    fun `день сравнивается с предыдущим днем`() {
        val actual = buildRange(StatPeriod.Day, today)

        assertEquals(PeriodRange("2026-10-24", "2026-10-24"), actual.current)
        assertEquals(PeriodRange("2026-10-23", "2026-10-23"), actual.previous)
    }

    @Test
    fun `неделя начинается с понедельника`() {
        val actual = buildRange(StatPeriod.Week, today, firstDayOfWeek = 1)

        assertEquals(PeriodRange("2026-10-19", "2026-10-24"), actual.current)
        assertEquals(PeriodRange("2026-10-12", "2026-10-18"), actual.previous)
    }

    @Test
    fun `месяц и квартал считаются от первого дня`() {
        val month = buildRange(StatPeriod.Month, today)
        val quarter = buildRange(StatPeriod.Quarter, today)

        assertEquals(PeriodRange("2026-10-01", "2026-10-24"), month.current)
        assertEquals(PeriodRange("2026-09-01", "2026-09-30"), month.previous)
        assertEquals(PeriodRange("2026-10-01", "2026-10-24"), quarter.current)
        assertEquals(PeriodRange("2026-07-01", "2026-09-30"), quarter.previous)
    }

    @Test
    fun `год и все время не имеют ложных границ`() {
        val year = buildRange(StatPeriod.Year, today)
        val allTime = buildRange(StatPeriod.AllTime, today)

        assertEquals(PeriodRange("2026-01-01", "2026-10-24"), year.current)
        assertEquals(PeriodRange("2025-01-01", "2025-12-31"), year.previous)
        assertEquals(PeriodRange("2000-01-01", "2026-10-24"), allTime.current)
        assertNull(allTime.previous)
    }

    @Test
    fun `свой период сравнивается с таким же по длине`() {
        val actual = buildRange(
            period = StatPeriod.Custom,
            today = today,
            customFrom = "2026-10-10",
            customTo = "2026-10-20",
        )

        assertEquals(PeriodRange("2026-10-10", "2026-10-20"), actual.current)
        assertEquals(PeriodRange("2026-09-29", "2026-10-09"), actual.previous)
    }

    @Test
    fun `некорректные границы своего периода заменяются сегодняшним днем`() {
        val actual = buildRange(
            period = StatPeriod.Custom,
            today = today,
            customFrom = "not-a-date",
            customTo = null,
        )

        assertEquals(PeriodRange("2026-10-24", "2026-10-24"), actual.current)
        assertEquals(PeriodRange("2026-10-23", "2026-10-23"), actual.previous)
    }

    @Test
    fun `статистика считает доходы расходы и дельту к прошлому периоду`() {
        val transactions = listOf(
            Fixtures.tx(id = "1", rawType = "profit", categoryId = "a1", accountId = "i1", amount = 1000.0, date = "2026-10-05"),
            Fixtures.tx(id = "2", categoryId = "e1", accountId = "a1", amount = 300.0, date = "2026-10-06"),
            Fixtures.tx(
                id = "3",
                rawType = "transfer",
                categoryId = "a1",
                accountId = "a2",
                amount = 500.0,
                date = "2026-10-07",
            ),
            Fixtures.tx(id = "4", categoryId = "e1", accountId = "a1", amount = 999.0, status = 0),
            Fixtures.tx(id = "5", rawType = "profit", categoryId = "a1", accountId = "i1", amount = 800.0, date = "2026-09-05"),
            Fixtures.tx(id = "6", categoryId = "e1", accountId = "a1", amount = 200.0, date = "2026-09-06"),
            Fixtures.tx(id = "7", categoryId = "e1", accountId = "a1", amount = 5000.0, date = "2026-08-01"),
        )
        val categories = listOf(
            Fixtures.account("a1"),
            Fixtures.account("a2"),
            Fixtures.expenseCategory("e1"),
            Fixtures.incomeCategory("i1"),
        )
        val range = PeriodRangeWithPrevious(
            current = PeriodRange("2026-10-01", "2026-10-31"),
            previous = PeriodRange("2026-09-01", "2026-09-30"),
        )

        val actual = buildStatistics(transactions, categories, "RUB", Fixtures.rates, StatPeriod.Month, range)

        assertEquals(1000.0, actual.income, DELTA)
        assertEquals(300.0, actual.expense, DELTA)
        assertEquals(700.0, actual.balance, DELTA)
        assertEquals(800.0, actual.previous?.income ?: 0.0, DELTA)
        assertEquals(200.0, actual.previous?.expense ?: 0.0, DELTA)
        assertEquals(200.0, actual.previous?.incomeDelta ?: 0.0, DELTA)
        assertEquals(100.0, actual.previous?.expenseDelta ?: 0.0, DELTA)
        assertEquals("2026-10-01", actual.from)
        assertEquals("2026-10-31", actual.to)
        assertEquals(300.0, actual.categories.sumOf { it.amount }, DELTA)
    }

    @Test
    fun `период без операций сравнивается с прошлым`() {
        val categories = listOf(Fixtures.account("a1"), Fixtures.expenseCategory("e1"), Fixtures.incomeCategory("i1"))
        val range = PeriodRangeWithPrevious(
            current = PeriodRange("2026-10-01", "2026-10-31"),
            previous = PeriodRange("2026-09-01", "2026-09-30"),
        )

        val actual = buildStatistics(emptyList(), categories, "RUB", Fixtures.rates, StatPeriod.Month, range)

        assertEquals(0.0, actual.income, DELTA)
        assertEquals(0.0, actual.expense, DELTA)
        assertEquals(0.0, actual.previous?.incomeDelta ?: 0.0, DELTA)
        assertEquals(0.0, actual.previous?.expenseDelta ?: 0.0, DELTA)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
