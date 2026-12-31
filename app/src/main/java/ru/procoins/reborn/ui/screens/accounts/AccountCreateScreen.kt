package ru.procoins.reborn.ui.screens.accounts

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.appViewModel

/**
 * Экран нового счёта. Открывается плюс-плиткой блока «Счета»; форму и обвязку берёт у экрана
 * правки счёта, отличается только заголовок и сохранение через [AccountCreateViewModel].
 */
@Composable
fun AccountCreateScreen(
    onDone: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: AccountCreateViewModel = appViewModel { container ->
        AccountCreateViewModel(
            snapshotCache = container.ledgerSnapshotCache,
            createAccount = container.createAccount,
            accountIconImages = container.accountIconImages,
        )
    }
    AccountFormScreen(
        viewModel = viewModel,
        titleRes = R.string.quickadd_create_account_title,
        onDone = onDone,
        onSaved = onSaved,
        modifier = modifier,
    )
}
