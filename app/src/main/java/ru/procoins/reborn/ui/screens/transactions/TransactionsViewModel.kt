package ru.procoins.reborn.ui.screens.transactions

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.usecase.CopyTransactionUseCase
import ru.procoins.reborn.domain.usecase.DeleteSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.DeleteTransactionUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.LoadOperationTagsUseCase
import ru.procoins.reborn.domain.usecase.ObserveCategoriesUseCase
import ru.procoins.reborn.domain.usecase.ObserveMonthTransactionsUseCase
import ru.procoins.reborn.domain.usecase.ObserveSubcategoriesUseCase
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.model.CalendarMonthUi
import ru.procoins.reborn.ui.model.DayGroupUi
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.calendarMonth
import ru.procoins.reborn.ui.model.toMonthRows
import ru.procoins.reborn.ui.model.toUiText
import java.time.LocalDate

/**
 * Ключ фильтра по счёту в `SavedStateHandle` вкладки «Операции». Вкладка не получает навигационных
 * аргументов (маршрут вкладки стабилен для `restoreState`), поэтому «Показать все операции»
 * из карточки счёта кладёт id сюда, а ViewModel читает его как состояние.
 */
const val TRANSACTIONS_ACCOUNT_FILTER = "transactions_account"

internal const val TRANSACTIONS_MONTH = "transactions_month"
internal const val TRANSACTIONS_VIEW_MODE = "transactions_view_mode"
internal const val TRANSACTIONS_SELECTED_DATE = "transactions_selected_date"

/**
 * Фильтр списка по виду операции: чипы над списком. `All` — без фильтра; состояние переживает
 * поворот через `SavedStateHandle`.
 */
enum class TransactionsFilter {
    All,
    Expense,
    Income,
    Transfer,
    ;

    fun accepts(kind: TransactionKind): Boolean = when (this) {
        All -> true
        Expense -> kind == TransactionKind.Expense || kind == TransactionKind.Debt
        Income -> kind == TransactionKind.Income
        Transfer -> kind == TransactionKind.Transfer
    }

    companion object {
        fun of(raw: String?): TransactionsFilter =
            entries.firstOrNull { it.name == raw } ?: All
    }
}

/** Представление месяца в «Операциях»: список по дням или календарная сетка. */
enum class TransactionsViewMode {
    List,
    Calendar,
    ;

    companion object {
        fun of(raw: String?): TransactionsViewMode =
            entries.firstOrNull { it.name == raw } ?: List
    }
}

/**
 * Вход на вкладку «Операции» всегда начинается списком текущего месяца. Месяц и вид переживают
 * поворот и возврат из формы, но не переключение вкладок: навигация зовёт сброс при каждом входе
 * на вкладку, а ViewModel получает новые значения через [SavedStateHandle]. Выбранный в календаре
 * день очищается вместе с видом, чтобы после возврата в календарь не открылась чужая шторка дня.
 */
internal fun resetTransactionsTabToDefaults(
    savedStateHandle: SavedStateHandle,
    currentMonth: MonthKey = MonthKey.current(),
) {
    savedStateHandle[TRANSACTIONS_MONTH] = currentMonth.value
    savedStateHandle[TRANSACTIONS_VIEW_MODE] = TransactionsViewMode.List.name
    savedStateHandle[TRANSACTIONS_SELECTED_DATE] = null
}

sealed interface TransactionsUiState {
    data object Loading : TransactionsUiState

    @Immutable
    data class Content(
        val month: MonthKey,
        val groups: List<DayGroupUi>,
        /** Календарь того же отфильтрованного месяца: сетка пн–вс с итогами дня. */
        val calendar: CalendarMonthUi = calendarMonth(month, groups),
        val count: Int,
        val query: String,
        val filter: TransactionsFilter,
        /** Название счёта, по которому включён фильтр; `null` — фильтра нет. */
        val accountFilterName: String? = null,
        /** Выбранное представление месяца; переживает поворот через SavedStateHandle. */
        val viewMode: TransactionsViewMode = TransactionsViewMode.List,
        /** Выбранный в календаре день (ISO); `null` — день не выбран. */
        val selectedDate: String? = null,
    ) : TransactionsUiState

    data class Error(val message: UiText) : TransactionsUiState
}

sealed interface TransactionsUiEvent {
    data object PreviousMonth : TransactionsUiEvent
    data object NextMonth : TransactionsUiEvent
    data class MonthSelected(val month: MonthKey) : TransactionsUiEvent
    data class QueryChanged(val value: String) : TransactionsUiEvent
    data class FilterChanged(val filter: TransactionsFilter) : TransactionsUiEvent
    data class Delete(val id: String) : TransactionsUiEvent
    data class DeleteSplit(val splitId: String) : TransactionsUiEvent
    data class Copy(val id: String) : TransactionsUiEvent
    data object Retry : TransactionsUiEvent
    data object ClearAccountFilter : TransactionsUiEvent
    data object ToggleViewMode : TransactionsUiEvent
    data class DaySelected(val date: String) : TransactionsUiEvent
    data object DayDismissed : TransactionsUiEvent
}

sealed interface TransactionsUiEffect : UiEffect {
    data class ShowMessage(override val text: UiText) : TransactionsUiEffect, MessageEffect
}

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val observeMonth: ObserveMonthTransactionsUseCase,
    private val observeCategories: ObserveCategoriesUseCase,
    private val observeSubcategories: ObserveSubcategoriesUseCase,
    private val loadOperationTags: LoadOperationTagsUseCase,
    private val getRates: GetRatesUseCase,
    private val deleteTransaction: DeleteTransactionUseCase,
    private val deleteSplitPurchase: DeleteSplitPurchaseUseCase,
    private val copyTransaction: CopyTransactionUseCase,
) : ViewModel() {

    private val month = savedStateHandle
        .getStateFlow(TRANSACTIONS_MONTH, MonthKey.current().value)
        .map { raw -> MonthKey.of(raw) ?: MonthKey.current() }
        .distinctUntilChanged()
    private val query = savedStateHandle.getStateFlow(KEY_QUERY, "")
    private val filter = savedStateHandle.getStateFlow(KEY_FILTER, TransactionsFilter.All.name)
    private val viewMode = savedStateHandle.getStateFlow(
        TRANSACTIONS_VIEW_MODE,
        TransactionsViewMode.List.name,
    )
    private val selectedDate = savedStateHandle.getStateFlow<String?>(TRANSACTIONS_SELECTED_DATE, null)

    /** Счёт, по которому отфильтрован список: выставляется карточкой счёта на Обзоре. */
    private val accountFilter = savedStateHandle.getStateFlow<String?>(TRANSACTIONS_ACCOUNT_FILTER, null)

    /**
     * Курсы — часть входа расчёта, а не побочное поле: раньше они загружались асинхронно и их
     * приход не вызывал пересчёт, поэтому до первой инвалидации базы суммы в валюте считались
     * по курсу 1.0.
     */
    private val rates = MutableStateFlow(mapOf(BASE_CURRENCY to 1.0))

    private val _uiState = MutableStateFlow<TransactionsUiState>(TransactionsUiState.Loading)
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<TransactionsUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<TransactionsUiEffect> = _uiEffect.asSharedFlow()

    init {
        observe()
    }

    fun handleEvent(event: TransactionsUiEvent) {
        when (event) {
            TransactionsUiEvent.PreviousMonth -> setMonth(currentMonth().previous())
            TransactionsUiEvent.NextMonth -> setMonth(currentMonth().next())
            is TransactionsUiEvent.MonthSelected -> setMonth(event.month)
            is TransactionsUiEvent.QueryChanged -> savedStateHandle[KEY_QUERY] = event.value
            is TransactionsUiEvent.FilterChanged -> savedStateHandle[KEY_FILTER] = event.filter.name
            is TransactionsUiEvent.Delete -> delete(event.id)
            is TransactionsUiEvent.DeleteSplit -> deleteSplit(event.splitId)
            is TransactionsUiEvent.Copy -> copy(event.id)
            TransactionsUiEvent.ClearAccountFilter ->
                savedStateHandle[TRANSACTIONS_ACCOUNT_FILTER] = null
            TransactionsUiEvent.ToggleViewMode -> {
                val raw = savedStateHandle.get<String>(TRANSACTIONS_VIEW_MODE)
                val next = if (TransactionsViewMode.of(raw) == TransactionsViewMode.Calendar) {
                    TransactionsViewMode.List
                } else {
                    TransactionsViewMode.Calendar
                }
                savedStateHandle[TRANSACTIONS_VIEW_MODE] = next.name
            }
            is TransactionsUiEvent.DaySelected -> setSelectedDate(event.date)
            TransactionsUiEvent.DayDismissed -> setSelectedDate(null)
            TransactionsUiEvent.Retry -> {
                _uiState.value = TransactionsUiState.Loading
                observe()
            }
        }
    }

    private fun currentMonth(): MonthKey =
        savedStateHandle.get<String>(TRANSACTIONS_MONTH)?.let(MonthKey::of) ?: MonthKey.current()

    private fun setMonth(value: MonthKey) {
        if (currentMonth() != value) {
            // День старого месяца в новой сетке не существует: выбор сбрасывается.
            savedStateHandle[TRANSACTIONS_SELECTED_DATE] = null
        }
        savedStateHandle[TRANSACTIONS_MONTH] = value.value
    }

    private fun setSelectedDate(value: String?) {
        savedStateHandle[TRANSACTIONS_SELECTED_DATE] = value
        (_uiState.value as? TransactionsUiState.Content)?.let {
            _uiState.value = it.copy(selectedDate = value)
        }
    }

    private fun observe() {
        viewModelScope.launch {
            rates.value = getRates()
        }
        viewModelScope.launch {
            val monthTransactions = month.flatMapLatest { monthKey ->
                observeMonth(monthKey).map { transactions -> monthKey to transactions }
            }
            combine(
                monthTransactions,
                observeCategories(),
                observeSubcategories(),
                query,
                combine(filter, rates, accountFilter, viewMode) { filterName, rateMap, accountId, mode ->
                    TransactionsFilterInput(
                        filter = TransactionsFilter.of(filterName),
                        rates = rateMap,
                        accountId = accountId,
                        viewMode = TransactionsViewMode.of(mode),
                    )
                },
            ) { monthWithTransactions, categories, subcategories, needle, filters ->
                TransactionsInput(
                    month = monthWithTransactions.first,
                    transactions = monthWithTransactions.second,
                    categories = categories,
                    subcategories = subcategories,
                    query = needle,
                    filter = filters.filter,
                    rates = filters.rates,
                    accountId = filters.accountId,
                    viewMode = filters.viewMode,
                )
            }
                .catch { error ->
                    _uiState.value = TransactionsUiState.Error(
                        AppError.Unexpected(error.message).toUiText()
                    )
                }
                .collect { input -> render(input) }
        }
    }

    private suspend fun render(input: TransactionsInput) {
        val needle = input.query.trim()
        val monthKey = input.month
        val rateMap = input.rates
        // Счёт мог исчезнуть (мягкое удаление): фильтр по нему снимается сам, иначе список
        // остался бы пустым без чипа, которым фильтр закрывают.
        val accountId = input.accountId?.takeIf { id -> input.categories.any { it.id == id } }

        // Группировка, суммы и календарь месяца — вне main: иначе смена вкладки дёргается.
        val (rows, calendar) = withContext(Dispatchers.Default) {
            // Фильтры применяются до группировки: итоги дня считаются по показанным строкам,
            // поэтому заголовок дня сходится с чипами. Счёт участвует с двух сторон: как
            // `CATEGORY` у дохода и как `FROMCATEGORY` у расхода и перевода.
            val visible = input.transactions.filter { transaction ->
                input.filter.accepts(transaction.kind) &&
                    (
                        accountId == null ||
                            transaction.categoryId == accountId ||
                            transaction.accountId == accountId
                        )
            }
            // Метки нужны строкам того же месяца: один запрос на весь список, не на строку.
            val tags = loadOperationTags(visible.map { it.id })
            val rows = visible.toMonthRows(
                categories = input.categories.associateBy { it.id },
                subcategories = input.subcategories.associateBy { it.id },
                displayCurrency = BASE_CURRENCY,
                rates = rateMap,
                query = needle,
                tags = tags,
            )
            rows to calendarMonth(monthKey, rows.groups, LocalDate.now())
        }

        _uiState.value = TransactionsUiState.Content(
            month = monthKey,
            groups = rows.groups,
            calendar = calendar,
            count = rows.count,
            query = input.query,
            filter = input.filter,
            accountFilterName = accountId?.let { id ->
                input.categories.firstOrNull { it.id == id }?.name
            },
            viewMode = input.viewMode,
            selectedDate = selectedDate.value,
        )
    }

    private fun delete(id: String) {
        viewModelScope.launch {
            when (val result = deleteTransaction(id)) {
                is ApiResult.Ok -> emitMessage(UiText.Res(R.string.transaction_deleted))
                is ApiResult.Failure -> emitMessage(result.error.toUiText())
            }
        }
    }

    /** Удаление покупки: мягко снимаются все её позиции разом. */
    private fun deleteSplit(splitId: String) {
        viewModelScope.launch {
            when (val result = deleteSplitPurchase(splitId)) {
                is ApiResult.Ok -> emitMessage(UiText.Res(R.string.transaction_split_deleted))
                is ApiResult.Failure -> emitMessage(result.error.toUiText())
            }
        }
    }

    /** Копия создаётся на сегодня — «повторить операцию» без открытия формы. */
    private fun copy(id: String) {
        viewModelScope.launch {
            when (val result = copyTransaction(id)) {
                is ApiResult.Ok -> emitMessage(UiText.Res(R.string.transaction_copied))
                is ApiResult.Failure -> emitMessage(result.error.toUiText())
            }
        }
    }

    private fun emitMessage(text: UiText) {
        viewModelScope.launch { _uiEffect.emit(TransactionsUiEffect.ShowMessage(text)) }
    }

    private data class TransactionsInput(
        val month: MonthKey,
        val transactions: List<Transaction>,
        val categories: List<Category>,
        val subcategories: List<Subcategory>,
        val query: String,
        val filter: TransactionsFilter,
        val rates: Map<String, Double>,
        val accountId: String?,
        val viewMode: TransactionsViewMode,
    )

    private data class TransactionsFilterInput(
        val filter: TransactionsFilter,
        val rates: Map<String, Double>,
        val accountId: String?,
        val viewMode: TransactionsViewMode,
    )

    private companion object {
        const val KEY_QUERY = "transactions_query"
        const val KEY_FILTER = "transactions_filter"
        const val EFFECT_BUFFER = 1
        const val BASE_CURRENCY = "RUB"
    }
}
