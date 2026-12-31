package ru.procoins.reborn.ui.screens.accounts

import ru.procoins.reborn.domain.model.AccountDraft
import ru.procoins.reborn.domain.model.AccountType
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.usecase.CreateAccountUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.ui.icon.AccountIconImages
import ru.procoins.reborn.ui.model.toAccountIconUi

/**
 * Экран нового счёта. Форму и события берёт у [AccountEditUiState]/[AccountEditUiEvent] —
 * тот же набор полей, что у правки, но сохранение идёт через [CreateAccountUseCase]
 * и создаёт счёт локально; на сервер он уйдёт при синхронизации.
 */
class AccountCreateViewModel(
    snapshotCache: LedgerSnapshotCache,
    private val createAccount: CreateAccountUseCase,
    accountIconImages: AccountIconImages = AccountIconImages { emptyMap() },
) : AccountFormViewModel(snapshotCache, accountIconImages) {

    init {
        load()
    }

    override fun load() {
        startLoading()
        loadContent {
            val snapshot = snapshotCache.get()
            val icons = accountIcons(snapshot)
            val defaultIcon = icons.firstOrNull { it.iconName == DEFAULT_ICON_NAME }
                ?: icons.firstOrNull()
            setContent(
                AccountEditUiState.Content(
                    name = "",
                    kind = AccountType.BankCard,
                    iconId = defaultIcon?.id.orEmpty(),
                    initialIconId = defaultIcon?.id.orEmpty(),
                    currency = Money.BASE_CURRENCY,
                    balanceText = "0",
                    includeInBalance = true,
                    showInReport = true,
                    icons = icons.map { it.toAccountIconUi() },
                ),
            )
            loadIconLogos(icons)
        }
    }

    override fun save() {
        saveAccount { content ->
            createAccount(
                AccountDraft(
                    name = content.name.trim(),
                    kind = content.kind,
                    iconId = content.iconId,
                    currency = content.currency,
                    balance = balanceOf(content),
                    includeInBalance = content.includeInBalance,
                    showInReport = content.showInReport,
                ),
            )
        }
    }

    private companion object {
        const val DEFAULT_ICON_NAME = "AccountBalanceWallet"
    }
}
