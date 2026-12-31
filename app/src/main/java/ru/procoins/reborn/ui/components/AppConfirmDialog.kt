package ru.procoins.reborn.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/**
 * Единственный confirm-диалог приложения. Не собирать новый `AlertDialog` в экране:
 * удаление операции, выход из аккаунта и прочие «да/нет» идут через этот компонент.
 *
 * Роли текста — как в стандарте: заголовок 16/22 Bold, сообщение 14/20, кнопки 14/20 Bold
 * строчными (`AppType.dialogTitle` / `dialogButton`, а не `headlineSmall`).
 */
@Composable
fun AppConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = stringResource(R.string.action_cancel),
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = AppType.dialogTitle) },
        text = { Text(text = message, style = AppType.body) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("action_confirm"),
            ) {
                Text(
                    text = confirmLabel,
                    style = AppType.dialogButton,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("action_dismiss"),
            ) {
                Text(text = dismissLabel, style = AppType.dialogButton)
            }
        },
    )
}

