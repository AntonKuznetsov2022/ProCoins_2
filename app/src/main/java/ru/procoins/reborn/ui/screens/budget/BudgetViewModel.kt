package ru.procoins.reborn.ui.screens.budget

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.BudgetMonthOverview
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.usecase.BuildBudgetMonthUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText
import java.time.LocalDate

sealed interface BudgetUiState {
    data object Loading : BudgetUiState

    @Immutable
    data class Content(val overview: BudgetMonthOverview) : BudgetUiState

    data class Error(val message: UiText) : BudgetUiState
}

sealed interface BudgetUiEvent {
    data object Retry : BudgetUiEvent
    data class MonthSelected(val month: MonthKey) : BudgetUiEvent
    data object PreviousMonth : BudgetUiEvent
    data object NextMonth : BudgetUiEvent
}

/**
 * Экран «Бюджет», вкладка 1. Данные читает из общего снимка базы и пересчитывает месяц только
 * пока экран виден: переключение вкладок не должно тратить кадр на скрытый экран.
 *
 * Выбранный месяц живёт в [selectedMonth]; смена месяца отменяет предыдущий расчёт через
 * `collectLatest`, поэтому быстрые свайпы по ленте не дают гонки состояний.
 */
class BudgetViewModel(
    private val snapshotCache: LedgerSnapshotCache,
    private val buildBudgetMonth: BuildBudgetMonthUseCase,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private val _uiState = MutableStateFlow<BudgetUiState>(BudgetUiState.Loading)
    val uiState: StateFlow<BudgetUiState> = _uiState.asStateFlow()

    private val selectedMonth = MutableStateFlow(MonthKey.of(today()))

    /** Версия снимка и месяц, из которых построен текущий Content: их не пересчитываем. */
    private var renderedVersion = -1L
    private var renderedMonth: MonthKey? = null

    init {
        viewModelScope.launch {
            combine(
                snapshotCache.version,
                _uiState.subscriptionCount,
                selectedMonth,
            ) { version, subscribers, month -> Triple(version, subscribers, month) }
                .distinctUntilChanged()
                .collectLatest { (version, subscribers, month) ->
                    if (subscribers > 0 && (version != renderedVersion || month != renderedMonth)) {
                        reload(month)
                    }
                }
        }
    }

    fun handleEvent(event: BudgetUiEvent) {
        when (event) {
            BudgetUiEvent.Retry -> viewModelScope.launch { reload(selectedMonth.value) }
            is BudgetUiEvent.MonthSelected -> selectedMonth.value = event.month
            BudgetUiEvent.PreviousMonth -> selectedMonth.value = selectedMonth.value.previous()
            BudgetUiEvent.NextMonth -> selectedMonth.value = selectedMonth.value.next()
        }
    }

    /** Расчёт месяца; при уже показанном контенте месяц меняется без мигания спиннером. */
    private suspend fun reload(month: MonthKey) {
        if (_uiState.value !is BudgetUiState.Content) {
            _uiState.value = BudgetUiState.Loading
        }
        try {
            val snapshot = snapshotCache.get()
            val todayDate = today()
            val overview = withContext(Dispatchers.Default) {
                buildBudgetMonth(
                    transactions = snapshot.transactions,
                    categories = snapshot.categories,
                    budgets = snapshot.budgets,
                    month = month,
                    today = todayDate,
                    displayCurrency = Money.BASE_CURRENCY,
                    rates = snapshot.rates,
                )
            }
            renderedVersion = snapshotCache.version.value
            renderedMonth = month
            _uiState.value = BudgetUiState.Content(overview)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.value = BudgetUiState.Error(AppError.Unexpected(e.message).toUiText())
        }
    }
}
