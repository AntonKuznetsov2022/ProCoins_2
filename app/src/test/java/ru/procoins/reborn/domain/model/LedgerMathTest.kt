package ru.procoins.reborn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures

class LedgerMathTest {

    private val account = Fixtures.account("a1", currency = "RUB", value = 1000.0)
    private val usdAccount = Fixtures.account("a2", currency = "USD")
    private val expense = Fixtures.expenseCategory("e1")
    private val hiddenExpense = Fixtures.expenseCategory("e2", showInReport = false)
    private val income = Fixtures.incomeCategory("i1")
    private val categories = listOf(account, usdAccount, expense, hiddenExpense, income)
        .associateBy { it.id }

    @Test
    fun `доход и расход считаются в валюте отображения`() {
        val expenseTx = Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 2000.0)
        val incomeTx = Fixtures.tx(
            id = "2",
            rawType = "profit",
            categoryId = "a1",
            accountId = "i1",
            amount = 5000.0,
        )

        assertEquals(2000.0, LedgerMath.expense(listOf(expenseTx), categories, "RUB", Fixtures.rates), DELTA)
        assertEquals(5000.0, LedgerMath.income(listOf(incomeTx), categories, "RUB", Fixtures.rates), DELTA)
    }

    @Test
    fun `валютный расход пересчитывается по курсу`() {
        val transaction = Fixtures.tx(
            id = "1",
            categoryId = "e1",
            accountId = "a2",
            amount = 10.0,
            amountRub = 900.0,
            currency = "RUB",
        )

        assertEquals(900.0, LedgerMath.displayAmount(transaction, categories, "RUB", Fixtures.rates), DELTA)
        assertEquals(-10.0, LedgerMath.balance(usdAccount, listOf(transaction)), DELTA)
    }

    @Test
    fun `валютный расход раскладывается на валюту, курс и рубли`() {
        val transaction = Fixtures.tx(
            id = "1",
            categoryId = "e1",
            accountId = "a2",
            amount = 600.0,
            amountRub = 54_000.0,
            currency = "RUB",
        )

        val details = LedgerMath.amounts(transaction, categories, "RUB", Fixtures.rates)

        assertEquals(54_000.0, details.displayAmount, DELTA)
        assertEquals("RUB", details.displayCurrency)
        assertEquals(600.0, details.operationAmount, DELTA)
        assertEquals("USD", details.operationCurrency)
        assertEquals(90.0, details.exchangeRate ?: 0.0, DELTA)
        assertEquals(54_000.0, details.rubAmount, DELTA)
    }

    @Test
    fun `доход на валютный счёт раскладывается на валюту счёта, курс и рубли`() {
        val transaction = Fixtures.tx(
            id = "1",
            rawType = "profit",
            categoryId = "a2",
            accountId = "i1",
            amount = 9_000.0,
            amountRub = 100.0,
            currency = "USD",
        )

        val details = LedgerMath.amounts(transaction, categories, "RUB", Fixtures.rates)

        assertEquals(9_000.0, details.displayAmount, DELTA)
        assertEquals(100.0, details.operationAmount, DELTA)
        assertEquals("USD", details.operationCurrency)
        assertEquals(90.0, details.exchangeRate ?: 0.0, DELTA)
        assertEquals(9_000.0, details.rubAmount, DELTA)
    }

    @Test
    fun `рублёвая операция показывает курс один и ту же сумму в рублях`() {
        val transaction = Fixtures.tx(
            id = "1",
            categoryId = "e1",
            accountId = "a1",
            amount = 2_000.0,
        )

        val details = LedgerMath.amounts(transaction, categories, "RUB", Fixtures.rates)

        assertEquals(2_000.0, details.operationAmount, DELTA)
        assertEquals("RUB", details.operationCurrency)
        assertEquals(1.0, details.exchangeRate ?: 0.0, DELTA)
        assertEquals(2_000.0, details.rubAmount, DELTA)
    }

    @Test
    fun `доход в валюте счёта пересчитывается в рубли`() {
        val transaction = Fixtures.tx(
            id = "1",
            rawType = "profit",
            categoryId = "a2",
            accountId = "i1",
            amount = 9000.0,
            amountRub = 100.0,
            currency = "USD",
        )

        assertEquals(9000.0, LedgerMath.income(listOf(transaction), categories, "RUB", Fixtures.rates), DELTA)
        assertEquals(100.0, LedgerMath.balance(usdAccount, listOf(transaction)), DELTA)
    }

    @Test
    fun `неизвестная валюта пересчитывается по сохранённому рублёвому значению`() {
        val foreign = Category(
            id = "x",
            name = "Foreign",
            rawType = "expense",
            color = "",
            currency = "USD",
        )
        val withForeign = categories + ("x" to foreign)
        val transaction = Fixtures.tx(
            id = "1",
            categoryId = "x",
            accountId = "x",
            amount = 10.0,
            amountRub = 100.0,
            currency = "USD",
        )

        assertEquals(9000.0, LedgerMath.displayAmount(transaction, withForeign, "RUB", Fixtures.rates), DELTA)
    }

    @Test
    fun `переводы не попадают в доходы и расходы`() {
        val transfer = Fixtures.tx(
            id = "1",
            rawType = "transfer",
            categoryId = "a1",
            accountId = "a2",
            amount = 10.0,
            amountRub = 900.0,
            currency = "RUB",
        )

        assertTrue(transfer.isTransfer)
        assertEquals(0.0, LedgerMath.income(listOf(transfer), categories, "RUB", Fixtures.rates), DELTA)
        assertEquals(0.0, LedgerMath.expense(listOf(transfer), categories, "RUB", Fixtures.rates), DELTA)
        assertEquals(900.0, LedgerMath.balance(account, listOf(transfer)) - account.value, DELTA)
        assertEquals(-10.0, LedgerMath.balance(usdAccount, listOf(transfer)), DELTA)
    }

    @Test
    fun `операции скрытых и закрытых категорий не учитываются в отчётах`() {
        val hidden = Fixtures.tx(id = "1", categoryId = "e2", accountId = "a1", amount = 100.0)
        val closedTarget = Fixtures.tx(
            id = "2",
            rawType = "profit",
            categoryId = "t1",
            accountId = "i1",
            amount = 100.0,
        )
        val categoriesWithClosed = categories + ("t1" to Fixtures.target("t1", rawType = "target_done"))

        assertFalse(LedgerMath.isReportable(hidden, categories))
        assertEquals(0.0, LedgerMath.expense(listOf(hidden), categories, "RUB", Fixtures.rates), DELTA)
        assertFalse(LedgerMath.isReportable(closedTarget, categoriesWithClosed))
        assertEquals(0.0, LedgerMath.income(listOf(closedTarget), categoriesWithClosed, "RUB", Fixtures.rates), DELTA)
    }

    @Test
    fun `удалённая операция не влияет на остаток и отчёты`() {
        val deleted = Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 500.0, status = 0)

        assertEquals(0.0, LedgerMath.expense(listOf(deleted), categories, "RUB", Fixtures.rates), DELTA)
        assertEquals(account.value, LedgerMath.balance(account, listOf(deleted)), DELTA)
    }

    @Test
    fun `остаток счёта учитывает начальное значение и операции`() {
        val expenseTx = Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 2000.0)
        val incomeTx = Fixtures.tx(
            id = "2",
            rawType = "profit",
            categoryId = "a1",
            accountId = "i1",
            amount = 5000.0,
        )

        assertEquals(4000.0, LedgerMath.balance(account, listOf(expenseTx, incomeTx)), DELTA)
        assertEquals(2, LedgerMath.operationCount("a1", listOf(expenseTx, incomeTx)))
    }

    @Test
    fun `накопление цели считается без начального значения`() {
        val target = Fixtures.target("t1", goal = 50000.0)
        val incoming = Fixtures.tx(
            id = "1",
            rawType = "profit",
            categoryId = "t1",
            accountId = "i1",
            amount = 30000.0,
        )
        val outgoing = Fixtures.tx(
            id = "2",
            rawType = "transfer",
            categoryId = "a1",
            accountId = "t1",
            amount = 5000.0,
        )

        assertEquals(
            25000.0,
            LedgerMath.targetAccumulated("t1", listOf(incoming, outgoing)),
            DELTA,
        )
    }

    @Test
    fun `факт бюджета учитывает только отчётные расходы выбранной статьи`() {
        val target = Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 4000.0)
        val other = Fixtures.tx(id = "2", categoryId = "e2", accountId = "a1", amount = 1000.0)
        val transfer = Fixtures.tx(
            id = "3",
            rawType = "transfer",
            categoryId = "e1",
            accountId = "a1",
            amount = 1000.0,
        )

        assertEquals(
            4000.0,
            LedgerMath.budgetFact("e1", listOf(target, other, transfer), categories, "RUB", Fixtures.rates),
            DELTA,
        )
    }

    @Test
    fun `долг я должен уменьшается на погашения`() {
        val debt = Fixtures.debt("d1")
        val allCategories = categories + ("d1" to debt)
        val parent = Fixtures.tx(
            id = "1",
            rawType = "debt_purse",
            categoryId = "d1",
            accountId = "a1",
            amount = 5000.0,
            uid = "p1",
        )
        val payment = Fixtures.tx(
            id = "2",
            rawType = "debt_child_purse",
            categoryId = "d1",
            accountId = "a1",
            amount = 1000.0,
            uid = "p2",
            child = "p1",
        )

        val summary = LedgerMath.debtSummary(debt, listOf(parent, payment), allCategories, "RUB", Fixtures.rates)

        assertEquals(DebtDirection.IOwe, summary.direction)
        assertEquals(5000.0, summary.principal, DELTA)
        assertEquals(1000.0, summary.repaid, DELTA)
        assertEquals(4000.0, summary.remaining, DELTA)
    }

    @Test
    fun `долг мне должны определяется типом родительской операции`() {
        val debt = Fixtures.debt("d2")
        val allCategories = categories + ("d2" to debt)
        val parent = Fixtures.tx(
            id = "1",
            rawType = "debt_profit",
            categoryId = "d2",
            accountId = "a1",
            amount = 7000.0,
            uid = "p1",
        )

        val summary = LedgerMath.debtSummary(debt, listOf(parent), allCategories, "RUB", Fixtures.rates)

        assertEquals(DebtDirection.OwedToMe, summary.direction)
        assertEquals(7000.0, summary.remaining, DELTA)
    }

    @Test
    fun `погашение без родителя не уменьшает долг`() {
        val debt = Fixtures.debt("d1")
        val allCategories = categories + ("d1" to debt)
        val orphan = Fixtures.tx(
            id = "1",
            rawType = "debt_child_purse",
            categoryId = "d1",
            accountId = "a1",
            amount = 1000.0,
            child = "missing",
        )

        val summary = LedgerMath.debtSummary(debt, listOf(orphan), allCategories, "RUB", Fixtures.rates)

        assertEquals(0.0, summary.principal, DELTA)
        assertEquals(0.0, summary.repaid, DELTA)
    }

    @Test
    fun `поступления месяца группируются по источнику дохода`() {
        // У дохода источник — accountId, счёт-приёмник — categoryId: группировка по accountId.
        val first = Fixtures.tx(
            id = "1",
            rawType = "profit",
            categoryId = "a1",
            accountId = "i1",
            amount = 3000.0,
        )
        val second = Fixtures.tx(
            id = "2",
            rawType = "profit",
            categoryId = "a1",
            accountId = "i1",
            amount = 2000.0,
        )
        val otherSource = Fixtures.tx(
            id = "3",
            rawType = "profit",
            categoryId = "a1",
            accountId = "i2",
            amount = 9000.0,
        )

        val transactions = listOf(first, second, otherSource)

        assertEquals(5000.0, LedgerMath.incomeFact("i1", transactions, categories, "RUB", Fixtures.rates), DELTA)
        assertEquals(9000.0, LedgerMath.incomeFact("i2", transactions, categories, "RUB", Fixtures.rates), DELTA)
    }

    @Test
    fun `перевод и скрытый источник не попадают в сумму поступлений`() {
        val transfer = Fixtures.tx(
            id = "1",
            rawType = "transfer",
            categoryId = "a2",
            accountId = "i1",
            amount = 5000.0,
        )
        val hidden = Fixtures.tx(
            id = "2",
            rawType = "profit",
            categoryId = "a1",
            accountId = "i1",
            amount = 7000.0,
            status = 0,
        )

        val transactions = listOf(transfer, hidden)

        assertEquals(0.0, LedgerMath.incomeFact("i1", transactions, categories, "RUB", Fixtures.rates), DELTA)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
