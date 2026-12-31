package ru.procoins.reborn.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.procoins.reborn.domain.model.TransactionKind

/** Маршруты и аргументы формы: сборка строки, разбор значений и соответствие шаблону. */
class AppRoutesTest {

    @Test
    fun newFormBuildsDefaultRoute() {
        assertEquals("form/new?kind=", AppRoutes.form())
    }

    @Test
    fun formRouteEncodesKindScanSplitAndPrefill() {
        val route = AppRoutes.form(
            kind = TransactionKind.Transfer,
            scan = true,
            splitId = "s1",
            account = "a1",
            category = "c1",
            destination = "d1",
        )
        assertEquals(
            "form/new?kind=Transfer&scan=true&split=s1&account=a1&category=c1&destination=d1",
            route,
        )
        val edit = AppRoutes.form(transactionId = "t42")
        assertEquals("form/t42?kind=", edit)
    }

    @Test
    fun formRouteEncodesReservedCharacters() {
        val route = AppRoutes.form(
            transactionId = "t/1?x=1&y=2#z",
            account = "a b&c=d",
        )

        assertEquals(
            "form/t%2F1%3Fx%3D1%26y%3D2%23z?kind=&account=a%20b%26c%3Dd",
            route,
        )
    }

    @Test
    fun helpersParseTransactionIdKindAndSplit() {
        assertNull(AppRoutes.transactionIdOf("new"))
        assertEquals("t42", AppRoutes.transactionIdOf("t42"))
        assertNull(AppRoutes.transactionIdOf(null))
        assertNull(AppRoutes.kindOf(""))
        assertNull(AppRoutes.kindOf("Bogus"))
        assertEquals(TransactionKind.Expense, AppRoutes.kindOf("Expense"))
        assertNull(AppRoutes.splitIdOf(""))
        assertNull(AppRoutes.splitIdOf("   "))
        assertEquals("s1", AppRoutes.splitIdOf("s1"))
    }

    @Test
    fun accountEditRouteBuildsIdAndArguments() {
        assertEquals("account_edit/a1", AppRoutes.accountEdit("a1"))
        assertEquals("account_edit/a%2Fb", AppRoutes.accountEdit("a/b"))
        assertEquals("a1", AppRoutes.accountIdOf("a1"))
        assertNull(AppRoutes.accountIdOf(" "))
        assertNull(AppRoutes.accountIdOf(null))
        assertEquals(
            "account_edit/{${AppRoutes.ARG_ACCOUNT_ID}}",
            AppRoutes.ACCOUNT_EDIT_PATTERN,
        )
        assertEquals(
            listOf(AppRoutes.ARG_ACCOUNT_ID),
            AppRoutes.accountEditArguments.map { it.name },
        )
    }

    @Test
    fun formArgumentsMatchRoutePattern() {
        val names = AppRoutes.formArguments.map { it.name }
        assertEquals(
            listOf(
                AppRoutes.ARG_TRANSACTION_ID,
                AppRoutes.ARG_KIND,
                AppRoutes.ARG_SCAN,
                AppRoutes.ARG_SPLIT,
                AppRoutes.ARG_ACCOUNT,
                AppRoutes.ARG_CATEGORY,
                AppRoutes.ARG_DESTINATION,
            ),
            names,
        )
        val args = AppRoutes.formArguments.associateBy { it.name }
        assertEquals("new", args.getValue(AppRoutes.ARG_TRANSACTION_ID).argument.defaultValue)
        assertEquals("", args.getValue(AppRoutes.ARG_KIND).argument.defaultValue)
        assertEquals(false, args.getValue(AppRoutes.ARG_SCAN).argument.defaultValue)
        assertNull(args.getValue(AppRoutes.ARG_SPLIT).argument.defaultValue)
    }
}