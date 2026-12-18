package ru.procoins.reborn.ui.screens.planning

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
import ru.procoins.reborn.domain.model.BudgetLine
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.DebtDirection
import ru.procoins.reborn.domain.model.DebtSummary
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.StatPeriod
import ru.procoins.reborn.domain.model.TargetProgress
import ru.procoins.reborn.domain.usecase.BuildBudgetsUseCase
import ru.procoins.reborn.domain.usecase.BuildDebtsUseCase
import ru.procoins.reborn.domain.usecase.BuildPeriodRangeUseCase
import ru.procoins.reborn.domain.usecase.BuildTargetsUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.ui.model.BudgetRowUi
import ru.procoins.reborn.ui.model.DebtRowUi
import ru.procoins.reborn.ui.model.TargetRowUi
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

sealed interface PlanningUiState {
    data object Loading : PlanningUiState

    @Immutable
    data class Content(
        val budgets: List<BudgetRowUi>,
        val targets: List<TargetRowUi>,
        val debts: List<DebtRowUi>,
    ) : PlanningUiState

    data class Error(val message: UiText) : PlanningUiState
}

sealed interface PlanningUiEvent {
    data object Retry : PlanningUiEvent
}

class PlanningViewModel(
    private val snapshotCache: LedgerSnapshotCache,
    private val buildBudgets: BuildBudgetsUseCase,
    private val buildTargets: BuildTargetsUseCase,
    private val buildDebts: BuildDebtsUseCase,
    private val buildPeriodRange: BuildPeriodRangeUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow<PlanningUiState>(PlanningUiState.Loading)
    val uiState: StateFlow<PlanningUiState> = _uiState.asStateFlow()

    /** Версия снимка, из которой построен текущий экран: одну и ту же не пересчитываем. */
    private var renderedVersion = -1L

    init {
        // Версия снимка растёт при изменении базы: планы пересчитываются сами, а не живут
        // на данных, прочитанных при первом заходе во вкладку. Подписка экрана — сигнал
        // видимости: пока Планы в back stack, пересчёт не съедает кадры у активной вкладки.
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

    fun handleEvent(event: PlanningUiEvent) {
        when (event) {
            PlanningUiEvent.Retry -> load()
        }
    }

    private fun load() {
        viewModelScope.launch { reload() }
    }

    /** Пересчёт по текущей версии снимка; новая версия отменяет незаконченный прогон. */
    private suspend fun reload() {
        // Спиннер только до первого контента: обновление не должно гасить готовый экран.
        if (_uiState.value !is PlanningUiState.Content) {
            _uiState.value = PlanningUiState.Loading
        }
        try {
            val snapshot = snapshotCache.get()
            // Бюджеты/цели/долги пересчитываются по всей базе: на main это рвёт кадры.
            val content = withContext(Dispatchers.Default) {
                buildPlanningContent(snapshot)
            }
            renderedVersion = snapshotCache.version.value
            _uiState.value = content
        } catch (e: CancellationException) {
            // Отмена — это пришедшая более новая версия снимка, а не сбой экрана.
            throw e
        } catch (e: Exception) {
            _uiState.value = PlanningUiState.Error(AppError.Unexpected(e.message).toUiText())
        }
    }

    private fun buildPlanningContent(snapshot: LedgerSnapshot): PlanningUiState.Content {
        val todayDate = java.time.LocalDate.now()
        val today = Dates.format(todayDate)
        val periodStart = buildPeriodRange(StatPeriod.Month, todayDate).current.from
        return PlanningUiState.Content(
            budgets = buildBudgets(
                transactions = snapshot.transactions,
                categories = snapshot.categories,
                budgets = snapshot.budgets,
                periodStart = periodStart,
                today = today,
                displayCurrency = Money.BASE_CURRENCY,
                rates = snapshot.rates,
            ).filter { it.hasLimit }.map { it.toUi() },
            targets = buildTargets(
                transactions = snapshot.transactions,
                categories = snapshot.categories,
                displayCurrency = Money.BASE_CURRENCY,
                rates = snapshot.rates,
            ).map { it.toUi() },
            debts = buildDebts(
                transactions = snapshot.transactions,
                categories = snapshot.categories,
                displayCurrency = Money.BASE_CURRENCY,
                rates = snapshot.rates,
            ).map { it.toUi() },
        )
    }

    private fun BudgetLine.toUi() = BudgetRowUi(
        categoryId = categoryId,
        name = name,
        color = color,
        plan = plan,
        fact = fact,
        remaining = remaining,
        progress = progress,
        overspent = overspent,
    )

    private fun TargetProgress.toUi() = TargetRowUi(
        targetId = targetId,
        name = name,
        color = color,
        goal = goal,
        accumulated = accumulated,
        remaining = remaining,
        progress = progress,
        done = done,
    )

    private fun DebtSummary.toUi() = DebtRowUi(
        debtId = debtId,
        name = name,
        principal = principal,
        repaid = repaid,
        remaining = remaining,
        owedToMe = direction == DebtDirection.OwedToMe,
    )
}
