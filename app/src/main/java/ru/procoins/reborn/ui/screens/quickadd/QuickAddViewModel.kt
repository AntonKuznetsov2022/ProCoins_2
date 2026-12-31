package ru.procoins.reborn.ui.screens.quickadd

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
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
import ru.procoins.reborn.domain.model.IconScope
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.StatPeriod
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.usecase.BuildAccountCardUseCase
import ru.procoins.reborn.domain.usecase.BuildAccountsUseCase
import ru.procoins.reborn.domain.usecase.BuildPeriodRangeUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddCellsUseCase
import ru.procoins.reborn.domain.usecase.BuildQuickAddIncomesUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.domain.usecase.LocalSnapshot
import ru.procoins.reborn.domain.usecase.ObserveDefaultAccountUseCase
import ru.procoins.reborn.domain.usecase.QuickAddPrefill
import ru.procoins.reborn.domain.usecase.SetDefaultAccountUseCase
import ru.procoins.reborn.domain.usecase.resolveQuickAdd
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.icon.AccountIconImages
import ru.procoins.reborn.ui.model.AccountIconUi
import ru.procoins.reborn.ui.model.AccountRowUi
import ru.procoins.reborn.ui.model.toAccountIconUi
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.IncomeSourceUi
import ru.procoins.reborn.ui.model.QuickAddBoardUi
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

sealed interface QuickAddUiState {
    data object Loading : QuickAddUiState

    @Immutable
    data class Content(
        val board: QuickAddBoardUi,
        /** id счёта по умолчанию; пусто — звёзд-маркеров на плитках нет. */
        val defaultAccountId: String = "",
    ) : QuickAddUiState

    data class Error(val message: UiText) : QuickAddUiState
}

sealed interface QuickAddUiEvent {
    data object Retry : QuickAddUiEvent

    /** Дроп плитки на цель: валидная пара открывает форму, невалидная игнорируется. */
    data class QuickAdd(val sourceId: String, val targetId: String) : QuickAddUiEvent

    /** Тап по счёту открывает существующую шторку счёта; выбор счёта тапом не производится. */
    data class OpenAccount(val id: String) : QuickAddUiEvent
    data object CloseAccount : QuickAddUiEvent

    /** Звезда счёта в шторке: сделать счёт по умолчанию либо снять выбор. */
    data class ToggleDefaultAccount(val id: String) : QuickAddUiEvent

    /** Тап по поступлению сразу открывает форму дохода с предзаполненной статьёй. */
    data class TapIncome(val id: String) : QuickAddUiEvent

    /** Тап по статье расхода открывает форму расхода с предзаполненной статьёй. */
    data class TapExpense(val id: String) : QuickAddUiEvent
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
    private val observeDefaultAccount: ObserveDefaultAccountUseCase,
    private val setDefaultAccount: SetDefaultAccountUseCase,
    private val accountIconImages: AccountIconImages = AccountIconImages { emptyMap() },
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

    /** Иконки счетов для шторки: из справочника tb_icon с закэшированными логотипами. */
    private val _accountIcons = MutableStateFlow<List<AccountIconUi>>(emptyList())
    val accountIcons: StateFlow<List<AccountIconUi>> = _accountIcons.asStateFlow()

    /** Версия снимка, из которой построен текущий экран: одну и ту же не пересчитываем. */
    private var renderedVersion = -1L

    private var categories: List<Category> = emptyList()
    private var transactions: List<Transaction> = emptyList()
    private var rates: Map<String, Double> = mapOf(Money.BASE_CURRENCY to 1.0)
    private var defaultAccountId = ""
    private var iconLogos: Map<String, ImageBitmap> = emptyMap()
    private var iconSignature: String? = null
    private var iconJob: Job? = null

    init {
        viewModelScope.launch {
            observeDefaultAccount().collect { id ->
                defaultAccountId = id.orEmpty()
                val current = _uiState.value
                if (current is QuickAddUiState.Content) {
                    _uiState.value = current.copy(defaultAccountId = defaultAccountId)
                }
            }
        }
        viewModelScope.launch {
            // Локальную правку (счёт, статья) экран правки отдаёт снимком до возврата на
            // доску: пересобираем её, не дожидаясь появления подписчика.
            snapshotCache.localSnapshots.collect { event -> applyLocalSnapshot(event) }
        }
        viewModelScope.launch {
            // Правка счёта не меняет операции, поэтому обновляем только одну плитку — без
            // перечитки базы и без пересчёта всей доски.
            snapshotCache.accountEdits.collect { account -> applyAccountEdit(account) }
        }
        viewModelScope.launch {
            // Сигналы снимка обрабатываются по очереди: новый не отменяет идущий пересчёт,
            // иначе запись в базу откладывала бы показ правки до конца фоновой синхронизации.
            combine(snapshotCache.version, _uiState.subscriptionCount) { version, subscribers ->
                version to (subscribers > 0)
            }
                .distinctUntilChanged()
                .collect { (version, visible) ->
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
            is QuickAddUiEvent.ToggleDefaultAccount -> toggleDefaultAccount(event.id)
            is QuickAddUiEvent.TapIncome -> openIncomeForm(event.id)
            is QuickAddUiEvent.TapExpense -> openExpenseForm(event.id)
        }
    }

    /** Невалидные пары сюда дойти не должны, но и здесь они не создают форму. */
    private fun resolvePair(sourceId: String, targetId: String) {
        val source = categories.firstOrNull { it.id == sourceId } ?: return
        val target = categories.firstOrNull { it.id == targetId } ?: return
        val prefill = resolveQuickAdd(source, target) ?: return
        viewModelScope.launch { _uiEffect.emit(QuickAddUiEffect.OpenForm(prefill)) }
    }

    /**
     * Тап по поступлению: статья дохода предзаполнена, счёт форма подставит сама по умолчанию.
     * Счёт в быстром вводе выбирается только перетаскиванием, тап по счёту его не выбирает.
     */
    private fun openIncomeForm(id: String) {
        val source = categories.firstOrNull { it.id == id && it.isIncome } ?: return
        val prefill = QuickAddPrefill(
            kind = TransactionKind.Income,
            categoryId = source.id,
            accountId = "",
            destinationId = "",
        )
        viewModelScope.launch { _uiEffect.emit(QuickAddUiEffect.OpenForm(prefill)) }
    }

    /** Тап по статье расхода: статья предзаполнена, счёт форма подставит сама по умолчанию. */
    private fun openExpenseForm(id: String) {
        val target = categories.firstOrNull { it.id == id && it.isExpense } ?: return
        val prefill = QuickAddPrefill(
            kind = TransactionKind.Expense,
            categoryId = target.id,
            accountId = "",
            destinationId = "",
        )
        viewModelScope.launch { _uiEffect.emit(QuickAddUiEffect.OpenForm(prefill)) }
    }

    /** Карточка счёта собирается из уже загруженного снимка: отдельного чтения базы нет. */
    private fun openAccount(id: String) {
        val account = categories.firstOrNull { it.id == id && it.isAccount } ?: return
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

    /**
     * Переключатель счёта по умолчанию в шапке шторки: выбран — «выбран по умолчанию»,
     * снят — «перестал быть по умолчанию». Плитка показывает только маркер выбранного счёта.
     */
    private fun toggleDefaultAccount(id: String) {
        val account = categories.firstOrNull { it.id == id && it.isAccount } ?: return
        val cleared = defaultAccountId == account.id
        val next = if (cleared) null else account.id
        viewModelScope.launch {
            try {
                setDefaultAccount(next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitMessage(AppError.Unexpected(e.message).toUiText())
                return@launch
            }
            defaultAccountId = next.orEmpty()
            val current = _uiState.value
            if (current is QuickAddUiState.Content) {
                _uiState.value = current.copy(defaultAccountId = defaultAccountId)
            }
            emitMessage(
                UiText.Res(
                    if (cleared) R.string.account_default_cleared else R.string.account_default_selected,
                    listOf(account.name),
                ),
            )
        }
    }

    private fun emitMessage(text: UiText) {
        viewModelScope.launch { _uiEffect.emit(QuickAddUiEffect.ShowMessage(text)) }
    }

    /**
     * Правка из формы приходит готовым снимком, пока доска скрыта. Доска пересобирается
     * сразу и подтверждает правке, что данные показаны: к возврату плитки и кольца уже
     * актуальны, без скачка значений первым кадром.
     */
    private suspend fun applyLocalSnapshot(local: LocalSnapshot) {
        try {
            val current = _uiState.value as? QuickAddUiState.Content ?: return
            val snapshot = local.snapshot
            val icons = snapshot.icons
                .filter { it.active && it.hasScope(IconScope.Account) }
                .sortedBy { it.position }
            _accountIcons.value = icons.map { it.toAccountIconUi(iconLogos[it.id]) }
            val iconsById = snapshot.icons
                .filter { it.active }
                .associate { it.id to it.toAccountIconUi(iconLogos[it.id]) }
            val board = withContext(Dispatchers.Default) { buildBoard(snapshot, iconsById) }
            renderedVersion = local.version
            categories = snapshot.categories
            transactions = snapshot.transactions
            rates = snapshot.rates
            _uiState.value = current.copy(board = board, defaultAccountId = defaultAccountId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Сбой пересчёта не роняет доску: при возврате её обновит обычная перечитка снимка.
        } finally {
            local.markApplied()
        }
    }

    /**
     * Точечная правка счёта: пересчитывается только его остаток, остальная доска не трогается.
     * Позиции счетов уникальны, поэтому смена имени не меняет порядок плиток.
     */
    private fun applyAccountEdit(account: Category) {
        val current = _uiState.value as? QuickAddUiState.Content ?: return
        categories = categories.map {
            if (it.id == account.id && it.isAccount) account else it
        }
        val balance = buildAccounts(
            transactions = transactions,
            categories = listOf(account),
            displayCurrency = Money.BASE_CURRENCY,
            rates = rates,
        ).single().balance
        val row = AccountRowUi(
            id = account.id,
            name = account.name,
            icon = _accountIcons.value.firstOrNull { it.id == account.icon },
            balance = balance,
            currency = account.currency,
        )
        val accounts = current.board.accounts.map { if (it.id == account.id) row else it }
        renderedVersion = snapshotCache.version.value
        _uiState.value = current.copy(board = current.board.copy(accounts = accounts))
    }

    /** Пересчёт по текущей версии снимка; если версия сменилась, следующий проход перечитает его. */
    private suspend fun reload() {
        // Спиннер только до первого контента: обновление не должно гасить готовый экран.
        if (_uiState.value !is QuickAddUiState.Content) {
            _uiState.value = QuickAddUiState.Loading
        }
        try {
            // Версия до чтения: если база изменится во время загрузки, следующий проход
            // заметит это по версии и перечитает снимок, а не пропустит изменение.
            val version = snapshotCache.version.value
            val snapshot = snapshotCache.get()
            val icons = snapshot.icons
                .filter { it.active && it.hasScope(IconScope.Account) }
                .sortedBy { it.position }
            val iconUis = icons.map { it.toAccountIconUi(iconLogos[it.id]) }
            _accountIcons.value = iconUis
            // Иконки статей (id tb_icon из tb_category) тоже разрешаются через справочник.
            val iconsById = snapshot.icons
                .filter { it.active }
                .associate { it.id to it.toAccountIconUi(iconLogos[it.id]) }
            // Доска считается по всей базе: на main это рвёт кадры.
            val board = withContext(Dispatchers.Default) { buildBoard(snapshot, iconsById) }
            renderedVersion = version
            categories = snapshot.categories
            transactions = snapshot.transactions
            rates = snapshot.rates
            _uiState.value = QuickAddUiState.Content(board, defaultAccountId)
            loadIconLogosIfNeeded(icons)
        } catch (e: CancellationException) {
            // Отмена — это закрытие ViewModel, а не сбой экрана.
            throw e
        } catch (e: Exception) {
            _uiState.value = QuickAddUiState.Error(AppError.Unexpected(e.message).toUiText())
        }
    }

    /**
     * Плитки в порядке `POSITION`, затем по имени. У статей без лимита и у поступлений
     * остаётся только светлый трек кольца: заливка — только у расходов с лимитом.
     */
    private fun buildBoard(
        snapshot: LedgerSnapshot,
        iconsById: Map<String, AccountIconUi>,
    ): QuickAddBoardUi {
        val todayDate = LocalDate.now()
        val today = Dates.format(todayDate)
        val periodStart = buildPeriodRange(StatPeriod.Month, todayDate).current.from
        val categoriesById = snapshot.categories.associateBy { it.id }
        val accounts = buildAccounts(
            snapshot.transactions,
            snapshot.categories,
            Money.BASE_CURRENCY,
            snapshot.rates,
        ).map { it.toUi(iconsById[it.account.icon]) }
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
                    iconUi = iconsById[income.category.icon],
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
            ).map { line ->
                val iconCode = categoriesById[line.categoryId]?.icon.orEmpty()
                line.toUi(icon = iconCode, iconUi = iconsById[iconCode])
            },
        )
    }

    private fun AccountBalance.toUi(icon: AccountIconUi?) = AccountRowUi(
        id = account.id,
        name = account.name,
        icon = icon,
        balance = balance,
        currency = account.currency,
    )

    /**
     * Логотипы банков грузятся отдельно от снимка: сеть не блокирует первый кадр доски.
     * Пока их нет, плитка показывает Material-иконку; когда картинки пришли — обновляем
     * и доску, и список для выбора в шторке.
     */
    private fun loadIconLogosIfNeeded(icons: List<LedgerIcon>) {
        val signature = icons.joinToString("|") { "${it.id}:${it.iconName}:${it.logo.orEmpty()}" }
        if (signature == iconSignature) return
        iconSignature = signature
        iconJob?.cancel()
        iconJob = viewModelScope.launch {
            val logos = try {
                accountIconImages.load(icons)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyMap()
            }
            if (iconSignature != signature) return@launch
            iconLogos = logos
            val iconUis = icons.map { it.toAccountIconUi(logos[it.id]) }
            _accountIcons.value = iconUis
            val current = _uiState.value
            if (current is QuickAddUiState.Content) {
                val byId = iconUis.associateBy { it.id }
                _uiState.value = current.copy(
                    board = current.board.copy(
                        accounts = current.board.accounts.map { row ->
                            val iconId = row.icon?.id ?: return@map row
                            row.copy(icon = byId[iconId] ?: row.icon)
                        },
                    ),
                )
            }
        }
    }

    private fun BudgetLine.toUi(icon: String, iconUi: AccountIconUi?) = BudgetRowUi(
        categoryId = categoryId,
        name = name,
        color = color,
        plan = plan,
        fact = fact,
        remaining = remaining,
        progress = progress,
        overspent = overspent,
        icon = icon,
        iconUi = iconUi,
    )

    private companion object {
        const val EFFECT_BUFFER = 1
    }
}
