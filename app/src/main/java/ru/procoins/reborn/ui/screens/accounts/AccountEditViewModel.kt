package ru.procoins.reborn.ui.screens.accounts

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.usecase.AccountEdit
import ru.procoins.reborn.domain.usecase.BuildAccountCardUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.domain.usecase.UpdateAccountUseCase
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.format.formatAmountInput
import ru.procoins.reborn.ui.icon.AccountIconImages
import ru.procoins.reborn.ui.model.AccountIconUi
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toAccountIconUi

sealed interface AccountEditUiState {
    data object Loading : AccountEditUiState

    data class Error(val message: UiText) : AccountEditUiState

    /** Поля формы; вертикальные промежутки между ними — 8 dp ([androidx.compose.foundation.layout.Arrangement.spacedBy]). */
    @Immutable
    data class Content(
        val name: String,
        val kind: AccountType,
        val iconId: String,
        /** Иконка, с которой открыт выбор: страница сетки не прыгает при выборе другой. */
        val initialIconId: String,
        val currency: String,
        val balanceText: String,
        val includeInBalance: Boolean,
        val showInReport: Boolean,
        val icons: List<AccountIconUi>,
        val nameError: Boolean = false,
        val balanceError: Boolean = false,
    ) : AccountEditUiState
}

sealed interface AccountEditUiEvent {
    data object Retry : AccountEditUiEvent
    data class NameChanged(val value: String) : AccountEditUiEvent
    data class KindChanged(val kind: AccountType) : AccountEditUiEvent
    data class IconSelected(val id: String) : AccountEditUiEvent
    data class CurrencyChanged(val currency: String) : AccountEditUiEvent
    data class BalanceChanged(val value: String) : AccountEditUiEvent
    data class IncludeInBalanceChanged(val value: Boolean) : AccountEditUiEvent
    data class ShowInReportChanged(val value: Boolean) : AccountEditUiEvent
    data object Save : AccountEditUiEvent
}

sealed interface AccountEditUiEffect : UiEffect {
    data object Saved : AccountEditUiEffect
    data class ShowMessage(override val text: UiText) : AccountEditUiEffect, MessageEffect
}

/**
 * Правка счёта на отдельном экране. Данные счёта приходят из снимка базы, запись — через
 * [UpdateAccountUseCase]; после успеха снимок сбрасывается, а синхронизацию и сообщение
 * показывает доска быстрого ввода, когда экран закрывается.
 */
class AccountEditViewModel(
    private val accountId: String,
    snapshotCache: LedgerSnapshotCache,
    private val buildAccountCard: BuildAccountCardUseCase,
    private val updateAccount: UpdateAccountUseCase,
    accountIconImages: AccountIconImages = AccountIconImages { emptyMap() },
) : AccountFormViewModel(snapshotCache, accountIconImages) {

    /** Счёт до правки: по нему видно, затронула ли правка учёт в отчётах. */
    private var original: Category? = null

    init {
        load()
    }

    override fun load() {
        startLoading()
        loadContent {
            val snapshot = snapshotCache.get()
            val account = snapshot.categories.firstOrNull { it.id == accountId && it.isAccount }
            if (account == null) {
                setError(UiText.Res(R.string.error_unexpected))
                return@loadContent
            }
            original = account
            val card = withContext(Dispatchers.Default) {
                buildAccountCard(
                    account = account,
                    transactions = snapshot.transactions,
                    categories = snapshot.categories,
                    displayCurrency = Money.BASE_CURRENCY,
                    rates = snapshot.rates,
                    today = LocalDate.now(),
                )
            }
            val icons = accountIcons(snapshot)
            setContent(
                AccountEditUiState.Content(
                    name = account.name,
                    kind = AccountType.of(account.subtype),
                    iconId = account.icon,
                    initialIconId = account.icon,
                    currency = account.currency,
                    balanceText = formatAmountInput(card.balance),
                    includeInBalance = account.rawType == ACCOUNT_IN_BALANCE,
                    showInReport = account.showInReport,
                    icons = icons.map { it.toAccountIconUi() },
                ),
            )
            loadIconLogos(icons)
        }
    }

    override fun save() {
        saveAccount { content ->
            val snapshot = snapshotCache.get()
            updateAccount(
                accountId = accountId,
                edit = AccountEdit(
                    name = content.name.trim(),
                    kind = content.kind,
                    iconId = content.iconId,
                    currency = content.currency,
                    balance = balanceOf(content),
                    includeInBalance = content.includeInBalance,
                    showInReport = content.showInReport,
                ),
                transactions = snapshot.transactions,
            )
        }
    }

    /**
     * Правка одного счёта не трогает операции, поэтому доску достаточно обновить точечно.
     * Переключатель «Учитывать в отчётах» меняет факты доходов/расходов — тогда нужен полный
     * пересчёт снимка.
     */
    override suspend fun afterAccountSaved(account: Category?) {
        if (account != null && original?.showInReport == account.showInReport) {
            try {
                snapshotCache.publishAccountEdit(account)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Отказ точечного обновления не отменяет запись — доска обновится по Room.
            }
        }
        refreshSnapshotAfterSave()
    }

    private companion object {
        const val ACCOUNT_IN_BALANCE = "purse"
    }
}
