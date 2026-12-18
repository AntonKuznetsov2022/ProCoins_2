package ru.procoins.reborn.ui.screens.notifications

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.components.AppScreenScaffold

/**
 * Заглушка раздела уведомлений: маршрут и топбар уже есть, содержимое появится отдельной
 * задачей. Пока экран пустой — это осознанное решение владельца, а не забытый контент.
 */
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScreenScaffold(
        title = stringResource(R.string.notifications_title),
        onBack = onBack,
        modifier = modifier,
    ) { }
}
