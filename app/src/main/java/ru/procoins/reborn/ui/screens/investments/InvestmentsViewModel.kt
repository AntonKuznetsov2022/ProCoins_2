package ru.procoins.reborn.ui.screens.investments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Investment
import ru.procoins.reborn.domain.model.InvestmentDraft
import ru.procoins.reborn.domain.model.InvestmentSaveResult
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.SecurityQuote
import ru.procoins.reborn.domain.model.SecurityType
import ru.procoins.reborn.domain.usecase.DeleteInvestmentUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.ObserveInvestmentsUseCase
import ru.procoins.reborn.domain.usecase.ObserveSecuritiesUseCase
import ru.procoins.reborn.domain.usecase.RefreshInvestmentsUseCase
import ru.procoins.reborn.domain.usecase.RefreshMarketDataUseCase
import ru.procoins.reborn.domain.usecase.SaveInvestmentUseCase
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.format.formatAmountInput
import ru.procoins.reborn.ui.format.parseAmountInput
import ru.procoins.reborn.ui.format.sanitizeAmountInput
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

enum class InvestmentsTab { Securities, Rates, Operations }

enum class InvestmentsMode { List, Form }

data class InvestmentRateRow(val code: String, val value: Double)

data class InvestmentSecurityRow(
    val secid: String,
    val shortName: String,
    val type: SecurityType,
    val price: Double?,
    val change: Double?,
    val changePct: Double?,
    val bondType: String,
    val accruedInt: Double?,
)

data class InvestmentRow(
    val clientId: String,
    val type: String,
    val security: String,
    val account: String,
    val qty: Double,
    val price: Double,
    val value: Double,
    val data: String,
    val time: String,
)

data class InvestmentFormState(
    val clientId: String? = null,
    val type: String = "buy",
    val security: String = "",
    val account: String = "",
    val qty: String = "",
    val price: String = "",
    val value: String = "",
    val data: String = "",
    val time: String = "",
    val error: UiText? = null,
    val saving: Boolean = false,
)

sealed interface InvestmentsUiState {
    data object Loading : InvestmentsUiState
    data class Error(val message: UiText) : InvestmentsUiState
    data class Content(
        val mode: InvestmentsMode,
        val tab: InvestmentsTab = InvestmentsTab.Securities,
        val query: String = "",
        val typeFilter: SecurityType? = null,
        val rates: List<InvestmentRateRow> = emptyList(),
        val securities: List<InvestmentSecurityRow> = emptyList(),
        val allSecurities: List<InvestmentSecurityRow> = emptyList(),
        val operations: List<InvestmentRow> = emptyList(),
        val selectedSecurity: InvestmentSecurityRow? = null,
        val form: InvestmentFormState? = null,
        val refreshError: UiText? = null,
    ) : InvestmentsUiState
}

sealed interface InvestmentsUiEvent {
    data object Retry : InvestmentsUiEvent
    data class TabSelected(val tab: InvestmentsTab) : InvestmentsUiEvent
    data class QueryChanged(val value: String) : InvestmentsUiEvent
    data class TypeFilterChanged(val type: SecurityType?) : InvestmentsUiEvent
    data class SecurityOpen(val secid: String) : InvestmentsUiEvent
    data object SecurityDismiss : InvestmentsUiEvent
    data object AddOperation : InvestmentsUiEvent
    data class OperationOpen(val clientId: String) : InvestmentsUiEvent
    data class FormTypeChanged(val type: String) : InvestmentsUiEvent
    data class FormSecurityChanged(val secid: String) : InvestmentsUiEvent
    data class FormAccountChanged(val value: String) : InvestmentsUiEvent
    data class FormQtyChanged(val value: String) : InvestmentsUiEvent
    data class FormPriceChanged(val value: String) : InvestmentsUiEvent
    data class FormValueChanged(val value: String) : InvestmentsUiEvent
    data class FormDateChanged(val value: String) : InvestmentsUiEvent
    data class FormTimeChanged(val value: String) : InvestmentsUiEvent
    data object FormSave : InvestmentsUiEvent
    data object FormBack : InvestmentsUiEvent
    data object FormDelete : InvestmentsUiEvent
}

sealed interface InvestmentsUiEffect : UiEffect {
    data class Message(override val text: UiText) : InvestmentsUiEffect, MessageEffect
}

/**
 * Состояние одного экрана «Инвестиции»: список бумаг/курсов, операции,
 * карточка бумаги и форма операции. Сеть не вызывается из UI напрямую.
 */
class InvestmentsViewModel(
    private val getRates: GetRatesUseCase,
    private val observeSecurities: ObserveSecuritiesUseCase,
    private val observeInvestments: ObserveInvestmentsUseCase,
    private val refreshMarketData: RefreshMarketDataUseCase,
    private val saveInvestment: SaveInvestmentUseCase,
    private val deleteInvestment: DeleteInvestmentUseCase,
    private val refreshInvestments: RefreshInvestmentsUseCase,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel() {

    private val _uiState = MutableStateFlow<InvestmentsUiState>(InvestmentsUiState.Loading)
    val uiState: StateFlow<InvestmentsUiState> = _uiState.asStateFlow()

    private val _uiEffects = MutableSharedFlow<InvestmentsUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffects: SharedFlow<InvestmentsUiEffect> = _uiEffects.asSharedFlow()

    private var loadJob: Job? = null

    init {
        start()
    }

    fun handleEvent(event: InvestmentsUiEvent) {
        when (event) {
            InvestmentsUiEvent.Retry -> start()
            is InvestmentsUiEvent.TabSelected -> updateContent {
                it.copy(tab = event.tab, mode = InvestmentsMode.List, selectedSecurity = null, form = null)
            }
            is InvestmentsUiEvent.QueryChanged -> updateContent { content ->
                content.copy(
                    query = event.value,
                    securities = visible(content.allSecurities, event.value, content.typeFilter),
                )
            }
            is InvestmentsUiEvent.TypeFilterChanged -> updateContent { content ->
                content.copy(
                    typeFilter = event.type,
                    securities = visible(content.allSecurities, content.query, event.type),
                )
            }
            is InvestmentsUiEvent.SecurityOpen -> openSecurity(event.secid)
            InvestmentsUiEvent.SecurityDismiss -> updateContent {
                it.copy(selectedSecurity = null)
            }
            InvestmentsUiEvent.AddOperation -> openNewForm()
            is InvestmentsUiEvent.OperationOpen -> openEditForm(event.clientId)
            is InvestmentsUiEvent.FormTypeChanged -> updateForm { it.copy(type = event.type, error = null) }
            is InvestmentsUiEvent.FormSecurityChanged -> updateForm {
                it.copy(security = event.secid, error = null)
            }
            is InvestmentsUiEvent.FormAccountChanged -> updateForm { it.copy(account = event.value, error = null) }
            is InvestmentsUiEvent.FormQtyChanged -> updateForm {
                it.copy(qty = sanitizeAmountInput(event.value), error = null)
            }
            is InvestmentsUiEvent.FormPriceChanged -> updateForm {
                it.copy(price = sanitizeAmountInput(event.value), error = null)
            }
            is InvestmentsUiEvent.FormValueChanged -> updateForm {
                it.copy(value = sanitizeAmountInput(event.value), error = null)
            }
            is InvestmentsUiEvent.FormDateChanged -> updateForm { it.copy(data = event.value, error = null) }
            is InvestmentsUiEvent.FormTimeChanged -> updateForm {
                it.copy(time = sanitizeTime(event.value), error = null)
            }
            InvestmentsUiEvent.FormSave -> saveForm()
            InvestmentsUiEvent.FormBack -> closeForm()
            InvestmentsUiEvent.FormDelete -> deleteForm()
        }
    }

    private fun start() {
        loadJob?.cancel()
        _uiState.value = InvestmentsUiState.Loading
        loadJob = viewModelScope.launch {
            try {
                val initialRates = getRates()
                _uiState.value = InvestmentsUiState.Content(
                    mode = InvestmentsMode.List,
                    rates = ratesRows(initialRates),
                )
                launch {
                    observeSecurities().catch { }.collect(::onSecurities)
                }
                launch {
                    observeInvestments().catch { }.collect(::onInvestments)
                }
                launch { refreshPublic() }
                launch { refreshInvestments() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = InvestmentsUiState.Error(AppError.Unexpected(e.message).toUiText())
            }
        }
    }

    private fun onSecurities(list: List<SecurityQuote>) {
        val rows = list.map { quote ->
            InvestmentSecurityRow(
                secid = quote.security.secid,
                shortName = quote.security.shortName,
                type = quote.security.type,
                price = quote.quote?.value,
                change = quote.quote?.change,
                changePct = quote.quote?.changePct,
                bondType = quote.security.bondType,
                accruedInt = quote.quote?.accruedInt,
            )
        }
        updateContent { content ->
            val selected = content.selectedSecurity?.let { old ->
                rows.firstOrNull { it.secid == old.secid }
            }
            content.copy(
                securities = visible(rows, content.query, content.typeFilter),
                allSecurities = rows,
                selectedSecurity = selected,
            )
        }
    }

    private fun onInvestments(list: List<Investment>) {
        val rows = list.map {
            InvestmentRow(
                clientId = it.clientId,
                type = it.type,
                security = it.security,
                account = it.account,
                qty = it.qty,
                price = it.price,
                value = it.value,
                data = it.data,
                time = it.time,
            )
        }
        updateContent { it.copy(operations = rows) }
    }

    private suspend fun refreshPublic() {
        when (val result = refreshMarketData()) {
            is ApiResult.Ok -> {
                val fresh = getRates()
                updateContent { it.copy(rates = ratesRows(fresh), refreshError = null) }
            }
            is ApiResult.Failure -> updateContent { it.copy(refreshError = result.error.toUiText()) }
        }
    }

    private fun openSecurity(secid: String) {
        updateContent { content ->
            val row = content.allSecurities.firstOrNull { it.secid == secid } ?: return@updateContent content
            content.copy(selectedSecurity = row)
        }
    }

    private fun openNewForm() {
        val moment = now()
        val form = InvestmentFormState(
            type = "buy",
            data = moment.toLocalDate().toString(),
            time = moment.toLocalTime().format(TIME_FORMAT),
        )
        updateContent {
            it.copy(
                mode = InvestmentsMode.Form,
                form = form,
                tab = InvestmentsTab.Operations,
                selectedSecurity = null,
            )
        }
    }

    private fun openEditForm(clientId: String) {
        val row = currentContent()?.operations?.firstOrNull { it.clientId == clientId } ?: return
        val form = InvestmentFormState(
            clientId = row.clientId,
            type = row.type,
            security = row.security,
            account = row.account,
            qty = formatAmountInput(row.qty),
            price = formatAmountInput(row.price),
            value = formatAmountInput(row.value),
            data = row.data,
            time = row.time,
        )
        updateContent {
            it.copy(
                mode = InvestmentsMode.Form,
                form = form,
                tab = InvestmentsTab.Operations,
                selectedSecurity = null,
            )
        }
    }

    private fun updateForm(transform: (InvestmentFormState) -> InvestmentFormState) {
        updateContent { content ->
            val form = content.form ?: return@updateContent content
            if (form.saving) content else content.copy(form = transform(form))
        }
    }

    private fun closeForm() {
        updateContent { content ->
            if (content.form?.saving == true) content
            else content.copy(mode = InvestmentsMode.List, form = null, tab = InvestmentsTab.Operations)
        }
    }

    private fun saveForm() {
        val content = currentContent() ?: return
        val form = content.form ?: return
        if (form.saving) return
        val trade = form.type.equals("buy", ignoreCase = true) || form.type.equals("sell", ignoreCase = true)
        val qty = parseAmountInput(form.qty) ?: if (trade || form.qty.isBlank()) Double.NaN else 0.0
        val price = parseAmountInput(form.price) ?: if (trade || form.price.isBlank()) Double.NaN else 0.0
        val value = parseAmountInput(form.value) ?: Double.NaN
        updateContent { it.copy(form = it.form?.copy(saving = true, error = null)) }
        viewModelScope.launch {
            val result = saveInvestment(
                InvestmentDraft(
                    clientId = form.clientId,
                    type = form.type,
                    security = form.security,
                    account = form.account,
                    qty = if (trade) qty else if (form.qty.isBlank()) 0.0 else qty,
                    price = if (trade) price else if (form.price.isBlank()) 0.0 else price,
                    value = value,
                    data = form.data,
                    time = form.time,
                )
            )
            when (result) {
                InvestmentSaveResult.Ok -> {
                    updateContent {
                        it.copy(mode = InvestmentsMode.List, form = null, tab = InvestmentsTab.Operations)
                    }
                    _uiEffects.tryEmit(InvestmentsUiEffect.Message(UiText.Res(R.string.invest_saved)))
                }
                is InvestmentSaveResult.Invalid -> updateContent {
                    it.copy(form = it.form?.copy(saving = false, error = result.error.toUiText()))
                }
                is InvestmentSaveResult.Failed -> updateContent {
                    it.copy(form = it.form?.copy(saving = false, error = result.error.toUiText()))
                }
            }
        }
    }

    private fun deleteForm() {
        val form = currentContent()?.form ?: return
        val clientId = form.clientId ?: return
        if (form.saving) return
        updateContent { it.copy(form = it.form?.copy(saving = true, error = null)) }
        viewModelScope.launch {
            when (val result = deleteInvestment(clientId)) {
                is ApiResult.Ok -> {
                    updateContent {
                        it.copy(mode = InvestmentsMode.List, form = null, tab = InvestmentsTab.Operations)
                    }
                    _uiEffects.tryEmit(InvestmentsUiEffect.Message(UiText.Res(R.string.invest_deleted)))
                }
                is ApiResult.Failure -> updateContent {
                    it.copy(form = it.form?.copy(saving = false, error = result.error.toUiText()))
                }
            }
        }
    }

    private fun currentContent(): InvestmentsUiState.Content? =
        _uiState.value as? InvestmentsUiState.Content

    private fun updateContent(transform: (InvestmentsUiState.Content) -> InvestmentsUiState.Content) {
        _uiState.update { state ->
            if (state is InvestmentsUiState.Content) transform(state) else state
        }
    }

    private fun visible(
        rows: List<InvestmentSecurityRow>,
        query: String,
        type: SecurityType?,
    ): List<InvestmentSecurityRow> {
        val q = query.trim()
        return rows.filter { row ->
            (type == null || row.type == type) &&
                (q.isEmpty() || row.secid.contains(q, ignoreCase = true) ||
                    row.shortName.contains(q, ignoreCase = true))
        }
    }

    private fun ratesRows(rates: Map<String, Double>): List<InvestmentRateRow> =
        Money.completeRates(rates)
            .map { (code, value) -> InvestmentRateRow(code = code, value = value) }
            .sortedBy { it.code }

    private fun sanitizeTime(raw: String): String {
        val digits = raw.filter(Char::isDigit).take(4)
        return if (digits.length >= 3) digits.take(2) + ":" + digits.drop(2) else digits
    }

    private companion object {
        const val EFFECT_BUFFER = 16
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
