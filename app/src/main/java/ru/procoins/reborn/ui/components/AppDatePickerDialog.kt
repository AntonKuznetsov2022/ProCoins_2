package ru.procoins.reborn.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ru.procoins.reborn.R
import java.time.LocalDate

/**
 * Компактный календарь M3 — тот же, что в форме операции: месяц и дни, без шапки
 * и без кнопок «Готово/Отмена». Выбранный день сразу становится результатом.
 *
 * `usePlatformDefaultWidth = false`, иначе `Dialog` жмёт контент до ~320dp, а сетка M3
 * рассчитана на 360 — колонка воскресенья уезжает за край.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMillis = remember(initialDate) { initialDate.toUtcMillis() }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
        initialDisplayedMonthMillis = initialMillis,
    )
    LaunchedEffect(state.selectedDateMillis) {
        val millis = state.selectedDateMillis ?: return@LaunchedEffect
        // Стартовое значение уже выбрано при открытии — его не считаем жестом пользователя.
        if (millis == initialMillis) return@LaunchedEffect
        onDateSelected(millis.toLocalDate())
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = DatePickerDefaults.shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.width(dimensionResource(R.dimen.date_picker_width)),
        ) {
            DatePicker(
                state = state,
                title = null,
                headline = null,
                showModeToggle = false,
            )
        }
    }
}
