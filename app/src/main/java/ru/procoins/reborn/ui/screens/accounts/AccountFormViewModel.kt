package ru.procoins.reborn.ui.screens.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.IconScope
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.usecase.AccountUpdateResult
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.ui.format.parseAmountInput
import ru.procoins.reborn.ui.icon.AccountIconImages
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toAccountIconUi
import ru.procoins.reborn.ui.model.toUiText

/**
 * Общий каркас экранов счёта — нового и правки: состояние формы, эффекты, обработка событий,
 * догрузка логотипов и разбор результата сохранения. Наследники задают [load] и [save].
 */
abstract class AccountFormViewModel(
    protected val snapshotCache: LedgerSnapshotCache,
    private val accountIconImages: AccountIconImages,
) : ViewModel() {

    private val _uiState = MutableStateFlow<AccountEditUiState>(AccountEditUiState.Loading)
    val uiState: StateFlow<AccountEditUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<AccountEditUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<AccountEditUiEffect> = _uiEffect.asSharedFlow()

    private var saving = false
    private var iconJob: Job? = null

    fun handleEvent(event: AccountEditUiEvent) {
        when (event) {
            AccountEditUiEvent.Retry -> load()
            is AccountEditUiEvent.NameChanged -> updateContent {
                it.copy(name = event.value, nameError = false)
            }
            is AccountEditUiEvent.KindChanged -> updateContent {
                it.copy(kind = event.kind)
            }
            is AccountEditUiEvent.IconSelected -> updateContent { it.copy(iconId = event.id) }
            is AccountEditUiEvent.CurrencyChanged -> updateContent {
                it.copy(currency = event.currency)
            }
            is AccountEditUiEvent.BalanceChanged -> updateContent {
                it.copy(balanceText = event.value, balanceError = false)
            }
            is AccountEditUiEvent.IncludeInBalanceChanged -> updateContent {
                it.copy(includeInBalance = event.value)
            }
            is AccountEditUiEvent.ShowInReportChanged -> updateContent {
                it.copy(showInReport = event.value)
            }
            AccountEditUiEvent.Save -> save()
        }
    }

    protected abstract fun load()

    protected abstract fun save()

    /** Загрузка снимка: сбой превращается в Error, отмена пробрасывается. */
    protected fun loadContent(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setError(AppError.Unexpected(e.message).toUiText())
            }
        }
    }

    protected fun startLoading() {
        iconJob?.cancel()
        _uiState.value = AccountEditUiState.Loading
    }

    protected fun setContent(content: AccountEditUiState.Content) {
        _uiState.value = content
    }

    protected fun setError(message: UiText) {
        _uiState.value = AccountEditUiState.Error(message)
    }

    /** Иконки счетов из справочника в порядке позиции. */
    protected fun accountIcons(snapshot: LedgerSnapshot): List<LedgerIcon> = snapshot.icons
        .filter { it.active && it.hasScope(IconScope.Account) }
        .sortedBy { it.position }

    /** Нечисловой ввод отдаём use case как NaN: он вернёт InvalidBalance. */
    protected fun balanceOf(content: AccountEditUiState.Content): Double =
        parseAmountInput(content.balanceText) ?: Double.NaN

    /** Логотипы банков догружаются после первого кадра; поля формы при этом не сбрасываются. */
    protected fun loadIconLogos(icons: List<LedgerIcon>) {
        iconJob?.cancel()
        if (icons.isEmpty()) return
        iconJob = viewModelScope.launch {
            val logos = try {
                accountIconImages.load(icons)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyMap()
            }
            updateContent { content ->
                content.copy(icons = icons.map { icon -> icon.toAccountIconUi(logos[icon.id]) })
            }
        }
    }

    /** Сохранение: защита от повтора, сброс ошибок полей, разбор результата и сбоя. */
    protected fun saveAccount(submit: suspend (AccountEditUiState.Content) -> AccountUpdateResult) {
        val content = _uiState.value as? AccountEditUiState.Content ?: return
        if (saving) return
        saving = true
        updateContent { it.copy(nameError = false, balanceError = false) }
        viewModelScope.launch {
            try {
                when (val result = submit(content)) {
                    is AccountUpdateResult.Saved -> {
                        afterAccountSaved(result.account)
                        saving = false
                        _uiEffect.emit(AccountEditUiEffect.Saved)
                    }
                    AccountUpdateResult.InvalidName -> {
                        saving = false
                        updateContent { it.copy(nameError = true) }
                    }
                    AccountUpdateResult.InvalidBalance -> {
                        saving = false
                        updateContent { it.copy(balanceError = true) }
                    }
                    AccountUpdateResult.InvalidCurrency -> {
                        saving = false
                        _uiEffect.emit(AccountEditUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)))
                    }
                    is AccountUpdateResult.Failed -> {
                        saving = false
                        _uiEffect.emit(AccountEditUiEffect.ShowMessage(result.error.toUiText()))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                saving = false
                _uiEffect.emit(AccountEditUiEffect.ShowMessage(AppError.Unexpected(e.message).toUiText()))
            }
        }
    }

    /**
     * После записи счёт может обновиться точечно (правка) или требовать перечитки базы
     * (новый счёт). По умолчанию — перечитка: новый счёт ещё не имеет id для локальной правки.
     */
    protected open suspend fun afterAccountSaved(account: Category?) {
        refreshSnapshotAfterSave()
    }

    /**
     * Полная перечитка после записи. Сбой не отменяет сохранение — запись уже сделана,
     * а снимок обновится по Room при возврате на доску.
     */
    protected suspend fun refreshSnapshotAfterSave() {
        try {
            snapshotCache.refreshLocal()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Запись уже сделана: показываем результат, а снимок обновится при возврате на доску.
        }
    }

    protected fun updateContent(transform: (AccountEditUiState.Content) -> AccountEditUiState.Content) {
        _uiState.update { state ->
            if (state is AccountEditUiState.Content) transform(state) else state
        }
    }

    private companion object {
        const val EFFECT_BUFFER = 1
    }
}
