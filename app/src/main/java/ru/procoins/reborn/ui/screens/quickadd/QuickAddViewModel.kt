package ru.procoins.reborn.ui.screens.quickadd

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AccountBalance
import ru.procoins.reborn.domain.model.AccountCard
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.BudgetLine
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.StatPeriod
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.usecase.AccountEdit
import ru.procoins.reborn.domain.usecase.AccountUpdateResult
import ru.procoins.reborn.domain.usecase.BuildAccountCardUseCase
import ru.procoins.reborn.domain.usecase.BuildAccountsUseCase
import ru.procoins.reborn.domain.usecase.BuildPeriodRangeUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddCellsUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddIncomesUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.domain.usecase.QuickAddPrefill
import ru.procoins.reborn.domain.usecase.UpdateAccountUseCase
import ru.procoins.reborn.domain.usecase.resolveQuickAdd
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.model.AccountRowUi
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.IncomeSourceUi
import ru.procoins.reborn.ui.model.QuickAddBoardUi
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

sealed interface QuickAddUiState {
    data object Loading : QuickAddUiState

    @Immutable
    data class Content(val board: QuickAddBoardUi) : QuickAddUiState

    data class Error(val message: UiText) : QuickAddUiState
}

sealed interface QuickAddUiEvent {
    data object Retry : QuickAddUiEvent

    /** Дроп плитки на цель: валидная пара открывает форму, невалидная игнорируется. */
    data class QuickAdd(val sourceId: String, val targetId: String) : QuickAddUiEvent

    /**
     * Тап по счёту: счёт становится выбранным для следующей статьи расхода и открывается
     * существующая шторка счёта. Выбор сохраняется после закрытия шторки.
     */
    data class OpenAccount(val id: String) : QuickAddUiEvent
    data object CloseAccount : QuickAddUiEvent
    data class SaveAccount(val edit: AccountEdit) : QuickAddUiEvent

    /** Тап по поступлению сразу открывает форму дохода с предзаполненной статьёй. */
    data class TapIncome(val id: String) : QuickAddUiEvent

    /** Тап по статье расхода открывает форму расхода (с выбранным счётом или без). */
    data class TapExpense(val id: String) : QuickAddUiEvent

    /** «Отмена» в подсказке выбранного счёта. */
    data object CancelSelection : QuickAddUiEvent
}

sealed interface QuickAddUiEffect : UiEffect {

    /** Валидная пара «источник → цель»: открыть форму операции с предзаполнением. */
    data class OpenForm(val prefill: QuickAddPrefill) : QuickAddUiEffect
    data class ShowMessage(override val text: UiText) : QuickAddUiEffect, MessageEffect
}

/**
 * Доска быстрого ввода — главный экран. Данные читает из одного снимка базы и пересчитывает
 * при его изменении (как Планы): пересчёт только пока экран виден, иначе он съедал бы кадры
 * у активной вкладки. Сохранение здесь не происходит: жест или тап даёт предзаполнение,
 * а сумму вводит и сохраняет существующая форма операции.
 */
class QuickAddViewModel(
    private val snapshotCache: LedgerSnapshotCache,
    private val buildAccounts: BuildAccountsUseCase,
    private val buildCells: BuildQuickAddCellsUseCase,
    private val buildIncomes: BuildQuickAddIncomesUseCase,
    private val buildPeriodRange: BuildPeriodRangeUseCase,
    private val buildAccountCard: BuildAccountCardUseCase,
    private val updateAccount: UpdateAccountUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow<QuickAddUiState>(QuickAddUiState.Loading)
    val uiState: StateFlow<QuickAddUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<QuickAddUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<QuickAddUiEffect> = _uiEffect.asSharedFlow()

    /**
     * Открытая шторка счёта — наложение поверх доски, поэтому живёт отдельно от
     * [QuickAddUiState.Content]: пересчёт бюджета не должен её пересоздавать.
     */
    private val _accountCard = MutableStateFlow<AccountCard?>(null)
    val accountCard: StateFlow<AccountCard?> = _accountCard.asStateFlow()

    /** Версия снимка, из которой построен текущий экран: одну и ту же не пересчитываем. */
    private var renderedVersion = -1L

    private var categories: List<Category> = emptyList()
    private var transactions: List<Transaction> = emptyList()
    private var rates: Map<String, Double> = mapOf(Money.BASE_CURRENCY to 1.0)

    init {
        viewModelScope.launch {
            combine(snapshotCache.version, _uiState.subscriptionCount) { version, subscribers ->
                version to (subscribers > 0)
            }
                .distinctUntilChanged()
                .collectLatest { (version, visible) ->
                    if (visible && version != renderedVersion) reload()
                }
        }
    }

    fun handleEvent(event: QuickAddUiEvent) {
        when (event) {
            QuickAddUiEvent.Retry -> viewModelScope.launch { reload() }
            is QuickAddUiEvent.QuickAdd -> resolvePair(event.sourceId, event.targetId)
            is QuickAddUiEvent.OpenAccount -> openAccount(event.id)
            QuickAddUiEvent.CloseAccount -> _accountCard.value = null
            is QuickAddUiEvent.SaveAccount -> saveAccount(event.edit)
            is QuickAddUiEvent.TapIncome -> openIncomeForm(event.id)
            is QuickAddUiEvent.TapExpense -> openExpenseForm(event.id)
            QuickAddUiEvent.CancelSelection -> updateSelection(null)
        }
    }

    /** Невалидные пары сюда дойти не должны, но и здесь они не создают форму. */
    private fun resolvePair(sourceId: String, targetId: String) {
        val source = categories.firstOrNull { it.id == sourceId } ?: return
        val target = categories.firstOrNull { it.id == targetId } ?: return
        val prefill = resolveQuickAdd(source, target) ?: return
        updateSelection(null)
        viewModelScope.launch { _uiEffect.emit(QuickAddUiEffect.OpenForm(prefill)) }
    }

    /**
     * Тап по поступлению: доход пишется на выбранный счёт, если он есть, иначе форма сама
     * подставит первый доступный счёт. Статья дохода предзаполнена.
     */
    private fun openIncomeForm(id: String) {
        val source = categories.firstOrNull { it.id == id && it.isIncome } ?: return
        val selected = (_uiState.value as? QuickAddUiState.Content)?.board?.selectedAccountId.orEmpty()
        val prefill = QuickAddPrefill(
            kind = TransactionKind.Income,
            categoryId = source.id,
            accountId = "",
            destinationId = selected,
        )
        updateSelection(null)
        viewModelScope.launch { _uiEffect.emit(QuickAddUiEffect.OpenForm(prefill)) }
    }

    /** Тап по статье расхода: счёт — выбранный тапом, если пользователь его указал. */
    private fun openExpenseForm(id: String) {
        val target = categories.firstOrNull { it.id == id && it.isExpense } ?: return
        val selected = (_uiState.value as? QuickAddUiState.Content)?.board?.selectedAccountId.orEmpty()
        val prefill = QuickAddPrefill(
            kind = TransactionKind.Expense,
            categoryId = target.id,
            accountId = selected,
            destinationId = "",
        )
        updateSelection(null)
        viewModelScope.launch { _uiEffect.emit(QuickAddUiEffect.OpenForm(prefill)) }
    }

    /** Карточка счёта собирается из уже загруженного снимка: отдельного чтения базы нет. */
    private fun openAccount(id: String) {
        val account = categories.firstOrNull { it.id == id && it.isAccount } ?: return
        updateSelection(id)
        val snapshotTransactions = transactions
        val categoryList = categories
        val rateMap = rates
        viewModelScope.launch {
            val card = withContext(Dispatchers.Default) {
                buildAccountCard(
                    account = account,
                    transactions = snapshotTransactions,
                    categories = categoryList,
                    displayCurrency = Money.BASE_CURRENCY,
                    rates = rateMap,
                    today = LocalDate.now(),
                )
            }
            _accountCard.value = card
        }
    }

    /** Выбранный счёт — поле доски: подсказка и подсветка читают его из состояния. */
    private fun updateSelection(id: String?) {
        val content = _uiState.value as? QuickAddUiState.Content ?: return
        if (content.board.selectedAccountId == id) return
        _uiState.value = content.copy(board = content.board.copy(selectedAccountId = id))
    }

    /**
     * Правка счёта пишется в базу; шторка закрывается только после успеха. Отказы валидации
     * (пустое имя, нечисловой баланс) до сюда не доходят — их ловят поля, а результаты
     * use case остаются страховкой.
     */
    private fun saveAccount(edit: AccountEdit) {
        val card = _accountCard.value ?: return
        val accountTransactions = transactions
        viewModelScope.launch {
            when (val result = updateAccount(card.account.id, edit, accountTransactions)) {
                AccountUpdateResult.Saved -> {
                    _accountCard.value = null
                    emitMessage(UiText.Res(R.string.account_sheet_saved))
                }
                AccountUpdateResult.InvalidName,
                AccountUpdateResult.InvalidBalance,
                AccountUpdateResult.InvalidCurrency,
                -> Unit
                is AccountUpdateResult.Failed -> {
                    _accountCard.value = null
                    emitMessage(result.error.toUiText())
                }
            }
        }
    }

    private fun emitMessage(text: UiText) {
        viewModelScope.launch { _uiEffect.emit(QuickAddUiEffect.ShowMessage(text)) }
    }

    /** Пересчёт по текущей версии снимка; новая версия отменяет незаконченный прогон. */
    private suspend fun reload() {
        // Спиннер только до первого контента: обновление не должно гасить готовый экран.
        if (_uiState.value !is QuickAddUiState.Content) {
            _uiState.value = QuickAddUiState.Loading
        }
        try {
            val snapshot = snapshotCache.get()
            val selection = (_uiState.value as? QuickAddUiState.Content)?.board?.selectedAccountId
            // Доска считается по всей базе: на main это рвёт кадры.
            val board = withContext(Dispatchers.Default) { buildBoard(snapshot, selection) }
            renderedVersion = snapshotCache.version.value
            categories = snapshot.categories
            transactions = snapshot.transactions
            rates = snapshot.rates
            _uiState.value = QuickAddUiState.Content(board)
        } catch (e: CancellationException) {
            // Отмена — это пришедшая более новая версия снимка, а не сбой экрана.
            throw e
        } catch (e: Exception) {
            _uiState.value = QuickAddUiState.Error(AppError.Unexpected(e.message).toUiText())
        }
    }

    /**
     * Плитки в порядке `POSITION`, затем по имени. У статей без лимита и у поступлений
     * остаётся только светлый трек кольца: заливка — только у расходов с лимитом.
     * Выбранный счёт сохраняется, только пока он ещё есть на доске.
     */
    private fun buildBoard(snapshot: LedgerSnapshot, selectedAccountId: String?): QuickAddBoardUi {
        val todayDate = LocalDate.now()
        val today = Dates.format(todayDate)
        val periodStart = buildPeriodRange(StatPeriod.Month, todayDate).current.from
        val categoriesById = snapshot.categories.associateBy { it.id }
        val accounts = buildAccounts(
            snapshot.transactions,
            snapshot.categories,
            Money.BASE_CURRENCY,
            snapshot.rates,
        ).map { it.toUi() }
        return QuickAddBoardUi(
            accounts = accounts,
            incomes = buildIncomes(
                transactions = snapshot.transactions,
                categories = snapshot.categories,
                periodStart = periodStart,
                today = today,
                displayCurrency = Money.BASE_CURRENCY,
                rates = snapshot.rates,
            ).map { income ->
                IncomeSourceUi(
                    id = income.category.id,
                    name = income.category.name,
                    color = income.category.color,
                    amount = income.amount,
                    icon = income.category.icon,
                )
            },
            cells = buildCells(
                transactions = snapshot.transactions,
                categories = snapshot.categories,
                budgets = snapshot.budgets,
                periodStart = periodStart,
                today = today,
                displayCurrency = Money.BASE_CURRENCY,
                rates = snapshot.rates,
            ).map { line -> line.toUi(icon = categoriesById[line.categoryId]?.icon.orEmpty()) },
            selectedAccountId = selectedAccountId?.takeIf { id -> accounts.any { it.id == id } },
        )
    }

    private fun AccountBalance.toUi() = AccountRowUi(
        id = account.id,
        name = account.name,
        color = account.color,
        icon = account.icon,
        balance = balance,
        currency = account.currency,
    )

    private fun BudgetLine.toUi(icon: String) = BudgetRowUi(
        categoryId = categoryId,
        name = name,
        color = color,
        plan = plan,
        fact = fact,
        remaining = remaining,
        progress = progress,
        overspent = overspent,
        icon = icon,
    )

    private companion object {
        const val EFFECT_BUFFER = 1
    }
}
