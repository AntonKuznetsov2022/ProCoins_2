package ru.procoins.reborn.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ru.procoins.reborn.R
import java.time.LocalDate

/**
 * Компактный выбор периода в одном календаре: первая дата — начало, вторая — конец,
 * между ними M3 рисует полосу диапазона. Внешний вид повторяет календарь формы операции
 * (`AppDatePickerDialog`): та же ширина и форма, без шапки и кнопок.
 *
 * [initialFrom]/[initialTo] передаются, когда на экране уже выбран произвольный период
 * (например, месяц тапом по столбцу графика) — календарь открывается с этими датами.
 * Для календарных чипсов (3/6/9/12 месяцев) обе даты `null`: выбор начинается с чистого листа.
 * После второй даты диапазон применяется автоматически; открытый по ошибке диалог
 * закрывается системным «назад».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDateRangePickerDialog(
    initialFrom: LocalDate?,
    initialTo: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (from: LocalDate, to: LocalDate) -> Unit,
) {
    val initialStart = initialFrom?.toUtcMillis()
    val initialEnd = initialTo?.toUtcMillis()
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStart,
        initialSelectedEndDateMillis = initialEnd,
    )
    val start = state.selectedStartDateMillis
    val end = state.selectedEndDateMillis

    LaunchedEffect(start, end) {
        // Уже выбранный при открытии диапазон не должен применяться сам по себе.
        val changed = start != initialStart || end != initialEnd
        if (start != null && end != null && changed) {
            onConfirm(start.toLocalDate(), end.toLocalDate())
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = DatePickerDefaults.shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .width(dimensionResource(R.dimen.date_picker_width))
                .heightIn(max = dimensionResource(R.dimen.date_range_picker_height)),
        ) {
            DateRangePicker(
                state = state,
                modifier = Modifier.heightIn(max = dimensionResource(R.dimen.date_range_picker_height)),
                title = null,
                headline = null,
                showModeToggle = false,
            )
        }
    }
}
