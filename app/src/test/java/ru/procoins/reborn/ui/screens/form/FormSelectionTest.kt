package ru.procoins.reborn.ui.screens.form

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.format.parseAmountInput

class FormSelectionTest {

    private val accounts = listOf(
        Fixtures.account("a1", "Наличные"),
        Fixtures.account("a2", "Зарплатный счет"),
    )
    private val expenseCategories = listOf(
        Fixtures.expenseCategory("e1", "Ипотека, Аренда"),
        Fixtures.expenseCategory("e2", "Продукты"),
    )
    private val incomeCategories = listOf(
        Fixtures.incomeCategory("i1", "Зарплата"),
        Fixtures.incomeCategory("i2", "Проценты"),
    )

    @Test
    fun `expense edit keeps original category and account`() {
        val original = Fixtures.tx(id = "t1", categoryId = "e2", accountId = "a2", amount = 100.0)

        val selection = resolveFormSelection(
            kind = TransactionKind.Expense,
            originalKind = TransactionKind.Expense,
            transaction = original,
            accounts = accounts,
            categories = expenseCategories,
            destinations = accounts,
        )

        assertEquals("e2", selection.categoryId)
        assertEquals("a2", selection.accountId)
    }

    @Test
    fun `income edit maps article and account back to form fields`() {
        // У дохода серверное CATEGORY — счёт, а FROMCATEGORY — статья.
        val original = Fixtures.tx(id = "t1", rawType = "profit", categoryId = "a2", accountId = "i2", amount = 100.0)

        val selection = resolveFormSelection(
            kind = TransactionKind.Income,
            originalKind = TransactionKind.Income,
            transaction = original,
            accounts = accounts,
            categories = incomeCategories,
            destinations = accounts,
        )

        assertEquals("i2", selection.categoryId)
        assertEquals("a2", selection.destinationId)
    }

    @Test
    fun `transfer edit keeps source and destination`() {
        val original = Fixtures.tx(id = "t1", rawType = "transfer", categoryId = "a2", accountId = "a1", amount = 100.0)

        val selection = resolveFormSelection(
            kind = TransactionKind.Transfer,
            originalKind = TransactionKind.Transfer,
            transaction = original,
            accounts = accounts,
            categories = emptyList(),
            destinations = accounts,
        )

        assertEquals("a1", selection.accountId)
        assertEquals("a2", selection.destinationId)
        assertEquals("", selection.categoryId)
    }

    @Test
    fun `restored state wins over original transaction`() {
        val original = Fixtures.tx(id = "t1", categoryId = "e2", accountId = "a2", amount = 100.0)

        val selection = resolveFormSelection(
            kind = TransactionKind.Expense,
            originalKind = TransactionKind.Expense,
            transaction = original,
            accounts = accounts,
            categories = expenseCategories,
            destinations = accounts,
            restoredCategory = "e1",
            restoredAccount = "a1",
        )

        assertEquals("e1", selection.categoryId)
        assertEquals("a1", selection.accountId)
    }

    @Test
    fun `changed kind ignores original transaction`() {
        val original = Fixtures.tx(id = "t1", categoryId = "e2", accountId = "a2", amount = 100.0)

        val selection = resolveFormSelection(
            kind = TransactionKind.Income,
            originalKind = TransactionKind.Expense,
            transaction = original,
            accounts = accounts,
            categories = incomeCategories,
            destinations = accounts,
        )

        assertEquals("i1", selection.categoryId)
        assertEquals("a1", selection.destinationId)
    }

    @Test
    fun `missing original references fall back to first list items`() {
        val original = Fixtures.tx(id = "t1", categoryId = "gone", accountId = "gone", amount = 100.0)

        val selection = resolveFormSelection(
            kind = TransactionKind.Expense,
            originalKind = TransactionKind.Expense,
            transaction = original,
            accounts = accounts,
            categories = expenseCategories,
            destinations = accounts,
        )

        assertEquals("e1", selection.categoryId)
        assertEquals("a1", selection.accountId)
    }

    @Test
    fun `transfer destination never equals source`() {
        val selection = resolveFormSelection(
            kind = TransactionKind.Transfer,
            originalKind = TransactionKind.Transfer,
            transaction = null,
            accounts = accounts,
            categories = emptyList(),
            destinations = accounts,
            restoredAccount = "a1",
            restoredDestination = "a1",
        )

        assertEquals("a1", selection.accountId)
        assertEquals("a2", selection.destinationId)
    }

    @Test
    fun `expense prefill wins over first items`() {
        val selection = resolveFormSelection(
            kind = TransactionKind.Expense,
            originalKind = TransactionKind.Expense,
            transaction = null,
            accounts = accounts,
            categories = expenseCategories,
            destinations = accounts,
            restoredAccount = "a2",
            restoredCategory = "e2",
        )

        assertEquals("a2", selection.accountId)
        assertEquals("e2", selection.categoryId)
    }

    @Test
    fun `income prefill maps source to article and account to destination`() {
        val selection = resolveFormSelection(
            kind = TransactionKind.Income,
            originalKind = TransactionKind.Expense,
            transaction = null,
            accounts = accounts,
            categories = incomeCategories,
            destinations = accounts,
            restoredCategory = "i2",
            restoredDestination = "a2",
        )

        assertEquals("i2", selection.categoryId)
        assertEquals("a2", selection.destinationId)
    }

    @Test
    fun `unknown prefill falls back to first items`() {
        val selection = resolveFormSelection(
            kind = TransactionKind.Expense,
            originalKind = TransactionKind.Expense,
            transaction = null,
            accounts = accounts,
            categories = expenseCategories,
            destinations = accounts,
            restoredAccount = "gone",
            restoredCategory = "gone",
        )

        assertEquals("a1", selection.accountId)
        assertEquals("e1", selection.categoryId)
    }
    @Test
    fun `new expense uses default account when it is set`() {
        val selection = resolveFormSelection(
            kind = TransactionKind.Expense,
            originalKind = TransactionKind.Expense,
            transaction = null,
            accounts = accounts,
            categories = expenseCategories,
            destinations = accounts,
            defaultAccountId = "a2",
        )

        assertEquals("a2", selection.accountId)
    }

    @Test
    fun `new income puts default account into destination`() {
        val selection = resolveFormSelection(
            kind = TransactionKind.Income,
            originalKind = TransactionKind.Expense,
            transaction = null,
            accounts = accounts,
            categories = incomeCategories,
            destinations = accounts,
            defaultAccountId = "a2",
        )

        assertEquals("a2", selection.destinationId)
    }

    @Test
    fun `invalid default account falls back to first account`() {
        val selection = resolveFormSelection(
            kind = TransactionKind.Expense,
            originalKind = TransactionKind.Expense,
            transaction = null,
            accounts = accounts,
            categories = expenseCategories,
            destinations = accounts,
            defaultAccountId = "gone",
        )

        assertEquals("a1", selection.accountId)
    }

    @Test
    fun `edit keeps original account instead of default`() {
        val original = Fixtures.tx(id = "t1", categoryId = "e2", accountId = "a2", amount = 100.0)
        val selection = resolveFormSelection(
            kind = TransactionKind.Expense,
            originalKind = TransactionKind.Expense,
            transaction = original,
            accounts = accounts,
            categories = expenseCategories,
            destinations = accounts,
            defaultAccountId = "a1",
        )

        assertEquals("a2", selection.accountId)
    }

    @Test
    fun transferWithoutSecondAccountKeepsDestinationEmpty() {
        val only = listOf(Fixtures.account("a1", "Наличные"))
        assertEquals("", defaultDestination(TransactionKind.Transfer, only, "a1"))
    }

}

class ParseAmountInputTest {

    @Test
    fun `принимает запятую, точку и пробелы`() {
        assertEquals(1234.5, parseAmountInput("1 234,5")!!, 0.0001)
        assertEquals(1234.5, parseAmountInput("1\u00A0234.5")!!, 0.0001)
        assertEquals(12.0, parseAmountInput("12")!!, 0.0001)
        assertEquals(-7.25, parseAmountInput(" -7,25 ")!!, 0.0001)
    }

    @Test
    fun `мусорный ввод не превращается в ноль`() {
        assertNull(parseAmountInput(""))
        assertNull(parseAmountInput("12,3,4"))
        assertNull(parseAmountInput("abc"))
    }
}
