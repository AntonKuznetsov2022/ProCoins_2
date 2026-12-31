package ru.procoins.reborn.domain.usecase

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.procoins.reborn.domain.FakeLedgerRepository
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountGroupKind
import ru.procoins.reborn.domain.model.AccountSyncReport
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.repository.AccountSyncRepository

class AccountUseCasesTest {

    private val buildAccounts = BuildAccountsUseCase()
    private val buildGroups = BuildAccountGroupsUseCase()
    private val buildAccountCard = BuildAccountCardUseCase()

    @Test
    fun `счета сортируются по позиции и не включают статьи`() {
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a2", amount = 500.0),
        )
        val categories = listOf(
            Fixtures.expenseCategory("e1", position = 0),
            Fixtures.account("a2", name = "Наличные", value = 2000.0, position = 2),
            Fixtures.account("a1", name = "Карта", value = 1000.0, position = 1),
        )

        val actual = buildAccounts(transactions, categories, "RUB", Fixtures.rates)

        assertEquals(listOf("a1", "a2"), actual.map { it.account.id })
        assertEquals(1000.0, actual[0].balance, DELTA)
        assertEquals(1500.0, actual[1].balance, DELTA)
        assertEquals(1, actual[1].operationCount)
    }

    @Test
    fun `отрицательный остаток сохраняется`() {
        val categories = listOf(Fixtures.account("a1", value = 100.0))
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 600.0),
        )

        val actual = buildAccounts(transactions, categories, "RUB", Fixtures.rates)

        assertEquals(-500.0, actual.single().balance, DELTA)
        assertEquals(-500.0, actual.single().balanceDisplay, DELTA)
    }

    @Test
    fun `неизвестный курс не обнуляет валютный счёт`() {
        val categories = listOf(Fixtures.account("a1", currency = "KZT", value = 1000.0))

        val actual = buildAccounts(emptyList(), categories, "RUB", Fixtures.rates)

        assertEquals(1000.0, actual.single().balanceDisplay, DELTA)
        assertTrue(actual.single().balance > 0.0)
    }

    @Test
    fun `пустой список счетов возвращает пустой результат`() {
        val categories = listOf(Fixtures.expenseCategory("e1"))

        val actual = buildAccounts(emptyList(), categories, "RUB", Fixtures.rates)

        assertTrue(actual.isEmpty())
    }

    @Test
    fun `счета группируются по KIND и сортируются внутри группы`() {
        val categories = listOf(
            Fixtures.account("a1", name = "Наличные", value = 100.0, position = 5, subtype = "cash"),
            Fixtures.account("a2", name = "Карта", subtype = "card", position = 2),
            Fixtures.account("a3", name = "Кошелёк", value = 200.0, position = 1, subtype = "cash"),
        )

        val groups = buildGroups(buildAccounts(emptyList(), categories, "RUB", Fixtures.rates))

        assertEquals(listOf(AccountGroupKind.CardsAndAccounts), groups.map { it.kind })
        assertEquals(listOf("a3", "a2", "a1"), groups.single().accounts.map { it.account.id })
        assertEquals(300.0, groups.single().totalDisplay, DELTA)
    }

    @Test
    fun `наличные карты и общие счета сведены в одну группу`() {
        val categories = listOf(
            Fixtures.account("a1", subtype = "cash"),
            Fixtures.account("a2", subtype = "card"),
            Fixtures.account("a3", subtype = "bank"),
        )

        val groups = buildGroups(buildAccounts(emptyList(), categories, "RUB", Fixtures.rates))

        assertEquals(AccountGroupKind.CardsAndAccounts, groups.single().kind)
    }

    @Test
    fun `неизвестный KIND не теряет счёт`() {
        val categories = listOf(Fixtures.account("a1", subtype = "1"))

        val groups = buildGroups(buildAccounts(emptyList(), categories, "RUB", Fixtures.rates))

        assertEquals(AccountGroupKind.Other, groups.single().kind)
        assertEquals("a1", groups.single().accounts.single().account.id)
    }

    @Test
    fun `все известные KIND получают свою группу в фиксированном порядке`() {
        val categories = listOf(
            Fixtures.account("a1", subtype = "credit", position = 1),
            Fixtures.account("a2", subtype = "saving", position = 2),
            Fixtures.account("a3", subtype = "bank", position = 3),
            Fixtures.account("a4", subtype = "card", position = 4),
            Fixtures.account("a5", subtype = "cash", position = 5),
            Fixtures.account("a6", subtype = "", position = 6),
            Fixtures.account("a7", subtype = "broker", position = 7),
            Fixtures.account("a8", subtype = "asset", position = 8),
        )

        val groups = buildGroups(buildAccounts(emptyList(), categories, "RUB", Fixtures.rates))

        assertEquals(
            listOf(
                AccountGroupKind.CardsAndAccounts,
                AccountGroupKind.Saving,
                AccountGroupKind.Credit,
                AccountGroupKind.Other,
            ),
            groups.map { it.kind },
        )
        assertEquals(listOf("a3", "a4", "a5"), groups[0].accounts.map { it.account.id })
        assertEquals(listOf("a6", "a7", "a8"), groups[3].accounts.map { it.account.id })
        assertEquals(
            listOf(
                "cash", "card", "bank", "broker", "saving", "credit", "asset", "other",
            ),
            AccountType.entries.map { it.code },
        )
    }

    @Test
    fun `перемещение меняет POSITION только двух соседей внутри группы`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(
                Fixtures.account("a1", name = "Наличные", subtype = "cash", position = 1),
                Fixtures.account("a2", name = "Кошелёк", subtype = "cash", position = 2),
                Fixtures.account("a3", name = "Карта", subtype = "card", position = 3),
            ),
        )
        val move = MoveAccountUseCase(repository)
        val groups = buildGroups(
            buildAccounts(emptyList(), repository.categoriesSnapshot(), "RUB", Fixtures.rates)
        )

        assertTrue(move(groups, "a2", 0))

        val positions = repository.categoriesSnapshot().associate { it.id to it.position }
        assertEquals(2, positions["a1"])
        assertEquals(1, positions["a2"])
        assertEquals(3, positions["a3"])
    }

    @Test
    fun `перемещение не выходит на соседнюю группу`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(
                Fixtures.account("a1", name = "Наличные", subtype = "cash", position = 1),
                Fixtures.account("a2", name = "Кошелёк", subtype = "cash", position = 2),
                Fixtures.account("a3", name = "Подушка", subtype = "saving", position = 3),
            ),
        )
        val move = MoveAccountUseCase(repository)
        val groups = buildGroups(
            buildAccounts(emptyList(), repository.categoriesSnapshot(), "RUB", Fixtures.rates)
        )

        assertFalse(move(groups, "a1", -1))
        assertFalse(move(groups, "a2", 2))

        val positions = repository.categoriesSnapshot().associate { it.id to it.position }
        assertEquals(1, positions["a1"])
        assertEquals(2, positions["a2"])
    }

    @Test
    fun `одинаковые POSITION группы перенумеровываются по порядку`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(
                Fixtures.account("a1", name = "A", subtype = "cash", position = 5),
                Fixtures.account("a2", name = "B", subtype = "cash", position = 5),
                Fixtures.account("a3", name = "C", subtype = "cash", position = 5),
            ),
        )
        val move = MoveAccountUseCase(repository)
        val groups = buildGroups(
            buildAccounts(emptyList(), repository.categoriesSnapshot(), "RUB", Fixtures.rates)
        )

        assertTrue(move(groups, "a3", 1))

        val rebuilt = buildGroups(
            buildAccounts(emptyList(), repository.categoriesSnapshot(), "RUB", Fixtures.rates)
        )
        assertEquals(listOf("A", "C", "B"), rebuilt.single().accounts.map { it.account.name })
        assertEquals(listOf(0, 1, 2), rebuilt.single().accounts.map { it.account.position })
    }

    @Test
    fun `перетаскивание переносит счёт на несколько позиций`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(
                Fixtures.account("a1", name = "A", subtype = "cash", position = 1),
                Fixtures.account("a2", name = "B", subtype = "cash", position = 2),
                Fixtures.account("a3", name = "C", subtype = "cash", position = 3),
            ),
        )
        val move = MoveAccountUseCase(repository)
        val groups = buildGroups(
            buildAccounts(emptyList(), repository.categoriesSnapshot(), "RUB", Fixtures.rates)
        )

        assertTrue(move(groups, "a1", 2))

        val positions = repository.categoriesSnapshot().associate { it.id to it.position }
        assertEquals(1, positions["a2"])
        assertEquals(2, positions["a3"])
        assertEquals(3, positions["a1"])
        val rebuilt = buildGroups(
            buildAccounts(emptyList(), repository.categoriesSnapshot(), "RUB", Fixtures.rates)
        )
        assertEquals(listOf("B", "C", "A"), rebuilt.single().accounts.map { it.account.name })
    }

    @Test
    fun `карточка счёта различает приход и расход и считает нетто дня`() {
        val account = Fixtures.account("a1", name = "Карта", value = 1000.0)
        val categories = listOf(
            account,
            Fixtures.account("a2", name = "Вклад"),
            Fixtures.expenseCategory("e1", name = "Продукты"),
            Fixtures.incomeCategory("i1", name = "Зарплата"),
        )
        val transactions = listOf(
            Fixtures.tx(
                id = "1",
                categoryId = "e1",
                accountId = "a1",
                amount = 500.0,
                date = "2026-10-10",
            ),
            Fixtures.tx(
                id = "2",
                rawType = "profit",
                categoryId = "a1",
                accountId = "i1",
                amount = 3000.0,
                date = "2026-10-11",
                time = "09:00:00",
                description = "Зарплата за октябрь",
            ),
            Fixtures.tx(
                id = "3",
                rawType = "transfer",
                categoryId = "a2",
                accountId = "a1",
                amount = 200.0,
                date = "2026-10-11",
                time = "18:00:00",
            ),
        )

        val card = buildAccountCard(
            account = account,
            transactions = transactions,
            categories = categories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            today = LocalDate.of(2026, 10, 15),
        )

        assertEquals(listOf("2026-10-11", "2026-10-10"), card.days.map { it.date })
        assertEquals(listOf("3", "2"), card.days.first().operations.map { it.id })
        assertEquals(2800.0, card.days.first().total, DELTA)
        assertEquals(3300.0, card.balance, DELTA)
        val income = card.days.first().operations.last()
        assertEquals("Зарплата за октябрь", income.title)
        assertEquals("Зарплата", income.subtitle)
        assertTrue(income.incoming)
        assertFalse(card.days.first().operations.first().incoming)
    }

    @Test
    fun `карточка счёта берёт только последние операции и пропускает удалённые`() {
        val account = Fixtures.account("a1", name = "Карта")
        val categories = listOf(account, Fixtures.expenseCategory("e1", name = "Продукты"))
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 100.0, date = "2026-10-10"),
            Fixtures.tx(id = "2", categoryId = "e1", accountId = "a1", amount = 200.0, date = "2026-10-11"),
            Fixtures.tx(
                id = "3",
                categoryId = "e1",
                accountId = "a1",
                amount = 300.0,
                date = "2026-10-12",
                status = 0,
            ),
        )

        val card = buildAccountCard(
            account = account,
            transactions = transactions,
            categories = categories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            today = LocalDate.of(2026, 10, 15),
            limit = 1,
        )

        assertEquals(1, card.days.sumOf { it.operations.size })
        assertEquals("2026-10-11", card.days.single().date)
    }

    @Test
    fun `карточка счёта показывает только операции текущего месяца`() {
        val account = Fixtures.account("a1", name = "Карта")
        val categories = listOf(account, Fixtures.expenseCategory("e1", name = "Продукты"))
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 100.0, date = "2026-09-30"),
            Fixtures.tx(id = "2", categoryId = "e1", accountId = "a1", amount = 200.0, date = "2026-10-01"),
            Fixtures.tx(id = "3", categoryId = "e1", accountId = "a1", amount = 300.0, date = "2026-10-31"),
            Fixtures.tx(id = "4", categoryId = "e1", accountId = "a1", amount = 400.0, date = "2026-11-01"),
        )

        val card = buildAccountCard(
            account = account,
            transactions = transactions,
            categories = categories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            today = LocalDate.of(2026, 10, 15),
        )

        assertEquals(listOf("2026-10-31", "2026-10-01"), card.days.map { it.date })
        assertTrue(card.hasOperations)
    }

    @Test
    fun `карточка счёта без операций месяца пуста, но помнит о прошлых`() {
        val account = Fixtures.account("a1", name = "Карта")
        val categories = listOf(account, Fixtures.expenseCategory("e1", name = "Продукты"))
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 100.0, date = "2026-09-30"),
        )

        val card = buildAccountCard(
            account = account,
            transactions = transactions,
            categories = categories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            today = LocalDate.of(2026, 10, 15),
        )

        assertTrue(card.days.isEmpty())
        assertTrue(card.hasOperations)
    }

    @Test
    fun `карточка счёта без операций не предлагает все операции`() {
        val account = Fixtures.account("a1", name = "Карта")

        val card = buildAccountCard(
            account = account,
            transactions = emptyList(),
            categories = listOf(account),
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
            today = LocalDate.of(2026, 10, 15),
        )

        assertTrue(card.days.isEmpty())
        assertFalse(card.hasOperations)
    }

    @Test
    fun `правка счёта обрезает имя, меняет иконку и отчётность`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(Fixtures.account("a1", name = "Карта")),
        )
        val update = UpdateAccountUseCase(repository)
        val edit = AccountEdit(
            name = "  Основная карта  ",
            kind = AccountType.Saving,
            iconId = "b11",
            currency = "RUB",
            balance = 0.0,
            includeInBalance = true,
            showInReport = false,
        )

        val result = update("a1", edit, emptyList())
        assertTrue(result is AccountUpdateResult.Saved)
        val updated = (result as AccountUpdateResult.Saved).account
        assertEquals("Основная карта", updated?.name)
        assertEquals("saving", updated?.subtype)
        assertEquals("b11", updated?.icon)
        assertFalse(updated?.showInReport ?: true)

        val saved = repository.categoriesSnapshot().single()
        assertEquals("Основная карта", saved.name)
        assertEquals("saving", saved.subtype)
        assertEquals("b11", saved.icon)
        assertFalse(saved.showInReport)
    }

    @Test
    fun `правка счёта меняет тип из KIND`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(Fixtures.account("a1", name = "Карта", subtype = "card")),
        )
        val update = UpdateAccountUseCase(repository)
        val edit = AccountEdit(
            name = "Карта",
            kind = AccountType.Broker,
            iconId = "",
            currency = "RUB",
            balance = 0.0,
            includeInBalance = true,
            showInReport = true,
        )

        assertTrue(update("a1", edit, emptyList()) is AccountUpdateResult.Saved)
        assertEquals("broker", repository.categoriesSnapshot().single().subtype)
    }

    @Test
    fun `правка текущего баланса меняет только начальный остаток`() = runTest {
        val account = Fixtures.account("a1", name = "Карта", value = 1000.0)
        val transactions = listOf(
            Fixtures.tx(id = "1", categoryId = "e1", accountId = "a1", amount = 200.0),
        )
        val repository = FakeLedgerRepository(categories = listOf(account))
        val update = UpdateAccountUseCase(repository)
        val edit = AccountEdit(
            name = "Карта",
            kind = AccountType.Cash,
            iconId = "b11",
            currency = "USD",
            balance = 1500.0,
            includeInBalance = false,
            showInReport = true,
        )

        val result = update("a1", edit, transactions)
        assertTrue(result is AccountUpdateResult.Saved)
        val updated = (result as AccountUpdateResult.Saved).account
        assertEquals(1700.0, updated?.value ?: -1.0, DELTA)
        assertEquals("USD", updated?.currency)
        assertEquals("cash", updated?.subtype)
        assertEquals("b11", updated?.icon)
        assertEquals("purse_done", updated?.rawType)

        val saved = repository.categoriesSnapshot().single()
        assertEquals(1700.0, saved.value, DELTA)
        assertEquals("USD", saved.currency)
        assertEquals("cash", saved.subtype)
        assertEquals("b11", saved.icon)
        assertEquals("purse_done", saved.rawType)
    }

    @Test
    fun `итоговый баланс не учитывает счета выключенные из баланса`() {
        val categories = listOf(
            Fixtures.account("a1", value = 1000.0),
            Fixtures.account("a2", value = 500.0, rawType = "purse_done"),
        )

        val summary = BuildMonthSummaryUseCase()(
            monthTransactions = emptyList(),
            allTransactions = emptyList(),
            categories = categories,
            displayCurrency = Fixtures.RUB,
            rates = Fixtures.rates,
        )

        assertEquals(1000.0, summary.totalBalance, DELTA)
    }

    @Test
    fun `пустое имя не меняет счёт`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(Fixtures.account("a1", name = "Карта")),
        )
        val update = UpdateAccountUseCase(repository)
        val edit = AccountEdit(
            name = "   ",
            kind = AccountType.Saving,
            iconId = "b11",
            currency = "RUB",
            balance = 0.0,
            includeInBalance = true,
            showInReport = true,
        )

        assertEquals(AccountUpdateResult.InvalidName, update("a1", edit, emptyList()))
        assertEquals("Карта", repository.categoriesSnapshot().single().name)
        assertEquals("", repository.categoriesSnapshot().single().subtype)
    }

    @Test
    fun `нечисловой баланс не меняет счёт`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(Fixtures.account("a1", name = "Карта")),
        )
        val update = UpdateAccountUseCase(repository)
        val edit = AccountEdit(
            name = "Новая карта",
            kind = AccountType.Saving,
            iconId = "b11",
            currency = "RUB",
            balance = Double.NaN,
            includeInBalance = true,
            showInReport = true,
        )

        assertEquals(AccountUpdateResult.InvalidBalance, update("a1", edit, emptyList()))
        assertEquals("Карта", repository.categoriesSnapshot().single().name)
    }

    @Test
    fun `сбой записи возвращается как Failed`() = runTest {
        val repository = FakeLedgerRepository(
            categories = listOf(Fixtures.account("a1", name = "Карта")),
        )
        repository.updateAccountFails = true
        val update = UpdateAccountUseCase(repository)
        val edit = AccountEdit(
            name = "Новая карта",
            kind = AccountType.Saving,
            iconId = "b11",
            currency = "RUB",
            balance = 0.0,
            includeInBalance = true,
            showInReport = true,
        )

        assertTrue(update("a1", edit, emptyList()) is AccountUpdateResult.Failed)
    }

    @Test
    fun `создание счёта передаёт нормализованные поля в репозиторий`() = runTest {
        val repository = FakeAccountSyncRepository()
        val create = CreateAccountUseCase(repository)
        val draft = AccountDraft(
            name = "  Основная карта  ",
            kind = AccountType.BankCard,
            iconId = "wallet",
            currency = " rub ",
            balance = 1_500.0,
            includeInBalance = true,
            showInReport = false,
        )

        assertTrue(create(draft) is AccountUpdateResult.Saved)
        val sent = repository.created.single()
        assertEquals("Основная карта", sent.name)
        assertEquals("RUB", sent.currency)
        assertEquals(AccountType.BankCard, sent.kind)
        assertEquals("wallet", sent.iconId)
        assertFalse(sent.showInReport)
    }

    @Test
    fun `создание счёта проверяет имя, баланс и валюту до сервера`() = runTest {
        val repository = FakeAccountSyncRepository()
        val create = CreateAccountUseCase(repository)
        val base = AccountDraft(
            name = "Карта",
            kind = AccountType.BankCard,
            iconId = "wallet",
            currency = "RUB",
            balance = 0.0,
            includeInBalance = true,
            showInReport = true,
        )

        assertEquals(AccountUpdateResult.InvalidName, create(base.copy(name = "  ")))
        assertEquals(AccountUpdateResult.InvalidBalance, create(base.copy(balance = Double.NaN)))
        assertEquals(AccountUpdateResult.InvalidCurrency, create(base.copy(currency = "")))
        assertTrue(repository.created.isEmpty())
    }

    @Test
    fun `ошибка сервера при создании счёта возвращается как Failed`() = runTest {
        val repository = FakeAccountSyncRepository()
        repository.result = ApiResult.Failure(AppError.Network)
        val create = CreateAccountUseCase(repository)
        val draft = AccountDraft(
            name = "Карта",
            kind = AccountType.BankCard,
            iconId = "",
            currency = "RUB",
            balance = 0.0,
            includeInBalance = true,
            showInReport = true,
        )

        assertEquals(AccountUpdateResult.Failed(AppError.Network), create(draft))
    }

    private class FakeAccountSyncRepository : AccountSyncRepository {
        val created = mutableListOf<AccountDraft>()
        var result: ApiResult<Unit> = ApiResult.Ok(Unit)

        override suspend fun sync(): ApiResult<AccountSyncReport> = ApiResult.Ok(AccountSyncReport())

        override suspend fun create(draft: AccountDraft): ApiResult<Unit> {
            created += draft
            return result
        }
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
