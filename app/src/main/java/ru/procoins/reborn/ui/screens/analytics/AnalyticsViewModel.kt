package ru.procoins.reborn.ui.screens.analytics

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
import ru.procoins.reborn.domain.model.AnalyticsSnapshot
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.MonthKey
import ru.procoins.reborn.domain.usecase.BuildAnalyticsUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText
import java.time.LocalDate

sealed interface AnalyticsUiState {
    data object Loading : AnalyticsUiState

    @Immutable
    data class Content(
        /** `null` — выбран произвольный диапазон дат, а не календарный период. */
        val period: AnalyticsPeriod?,
        val range: AnalyticsRange,
        val snapshot: AnalyticsSnapshot,
    ) : AnalyticsUiState

    data class Error(val message: UiText) : AnalyticsUiState
}

sealed interface AnalyticsUiEvent {
    data class PeriodSelected(val period: AnalyticsPeriod) : AnalyticsUiEvent
    data class RangeSelected(val from: LocalDate, val to: LocalDate) : AnalyticsUiEvent

    /** Тап по столбцу графика: показываем выбранный месяц целиком. */
    data class MonthSelected(val month: MonthKey) : AnalyticsUiEvent

    data object Retry : AnalyticsUiEvent
}

class AnalyticsViewModel(
    private val snapshotCache: LedgerSnapshotCache,
    private val buildAnalytics: BuildAnalyticsUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow<AnalyticsUiState>(AnalyticsUiState.Loading)
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

    private var ledger: LedgerSnapshot? = null
    private val today: LocalDate = LocalDate.now()
    private var period: AnalyticsPeriod? = DEFAULT_PERIOD
    private var range: AnalyticsRange = DEFAULT_PERIOD.rangeIn(today.year)

    /** Версия снимка, из которой построен текущий экран: одну и ту же не пересчитываем. */
    private var renderedVersion = -1L

    init {
        // Снимок базы общий с Обзором и Планами; его версия растёт при изменении таблиц, поэтому
        // экран обновляется сам, а не показывает цифры на момент первого открытия вкладки.
        // Подписка экрана — сигнал видимости: пока Аналитика в back stack, пересчёт по всей базе
        // не запускается и не отнимает кадры у той вкладки, которую пользователь видит.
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

    fun handleEvent(event: AnalyticsUiEvent) {
        when (event) {
            is AnalyticsUiEvent.PeriodSelected -> {
                if (period == event.period) return
                period = event.period
                range = event.period.rangeIn(today.year)
                recompute()
            }

            is AnalyticsUiEvent.RangeSelected -> {
                val from = minOf(event.from, event.to)
                val to = maxOf(event.from, event.to)
                if (period == null && range == AnalyticsRange(from, to)) return
                period = null
                range = AnalyticsRange(from = from, to = to)
                recompute()
            }

            is AnalyticsUiEvent.MonthSelected -> {
                val month = monthRange(event.month)
                if (period == null && range == month) return
                period = null
                range = month
                recompute()
            }

            AnalyticsUiEvent.Retry -> load()
        }
    }

    private fun load() {
        viewModelScope.launch { reload() }
    }

    /** Пересчёт по текущей версии снимка; новая версия отменяет незаконченный прогон. */
    private suspend fun reload() {
        // Спиннер только до первого контента: обновление данных не должно гасить готовый экран.
        if (_uiState.value !is AnalyticsUiState.Content) {
            _uiState.value = AnalyticsUiState.Loading
        }
        try {
            val data = snapshotCache.get()
            ledger = data
            renderedVersion = snapshotCache.version.value
            render(data)
        } catch (e: CancellationException) {
            // Отмена — это пришедшая более новая версия снимка, а не сбой экрана.
            throw e
        } catch (e: Exception) {
            _uiState.value = AnalyticsUiState.Error(AppError.Unexpected(e.message).toUiText())
        }
    }

    /** Смена периода пересчитывает уже загруженный снимок — без повторного чтения базы. */
    private fun recompute() {
        val data = ledger ?: return load()
        viewModelScope.launch { render(data) }
    }

    /** Расчёты по всей базе — на `Dispatchers.Default`, чтобы не рвать кадры анимации. */
    private suspend fun render(data: LedgerSnapshot) {
        // Явный запрос диапазона: месяцы берём из него, а не из текущей даты, поэтому
        // «3 месяца» — это январь–март, а не последние три месяца.
        val requestedRange = range
        val months = requestedRange.months.map(MonthKey::of)
        val requestedPeriod = period

        val snapshot = withContext(Dispatchers.Default) {
            buildAnalytics(
                transactions = data.transactions,
                categories = data.categories,
                displayCurrency = BASE_CURRENCY,
                rates = data.rates,
                months = months,
                from = requestedRange.from,
                to = requestedRange.to,
            )
        }

        // Период мог смениться, пока считали: не перетираем более новый выбор старым расчётом.
        if (requestedRange != range) return

        _uiState.value = AnalyticsUiState.Content(
            period = requestedPeriod,
            range = requestedRange,
            snapshot = snapshot,
        )
    }

    private companion object {
        val DEFAULT_PERIOD = AnalyticsPeriod.Half
        const val BASE_CURRENCY = "RUB"
    }
}
