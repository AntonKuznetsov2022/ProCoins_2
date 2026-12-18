package ru.procoins.reborn.ui.screens.accounts

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.components.AppScreenScaffold

/**
 * Заглушка раздела «Счета»: вкладка в доке уже есть, содержимое появится отдельной задачей.
 * Пока экран пустой — это осознанное решение владельца, а не забытый контент.
 */
@Composable
fun AccountsScreen(modifier: Modifier = Modifier) {
    AppScreenScaffold(
        title = stringResource(R.string.nav_accounts),
        tabTopBar = true,
        modifier = modifier,
    ) { }
}
