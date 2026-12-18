package ru.procoins.reborn.ui.screens.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.format.calendarAmount
import ru.procoins.reborn.ui.format.dayTitle
import ru.procoins.reborn.ui.model.CalendarDayBalance
import ru.procoins.reborn.ui.model.CalendarDayUi
import ru.procoins.reborn.ui.model.CalendarMonthUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.appColors

/**
 * Календарная сетка месяца: шапка «пн–вс», в клетке дата, доход и расход; рамка — по сравнению
 * итогов дня. Пустой день показывает один приглушённый ноль. Тап по клетке открывает шторку
 * операций этого дня.
 */
@Composable
fun TransactionsCalendar(
    calendar: CalendarMonthUi,
    selectedDate: String?,
    onDayClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val weekdays = stringArrayResource(R.array.calendar_weekdays)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs)),
        ) {
            weekdays.forEach { label ->
                Text(
                    text = label,
                    style = AppType.meta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        calendar.weeks.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs)),
            ) {
                week.days.forEach { day ->
                    if (day == null) {
                        Spacer(
                            Modifier
                                .weight(1f)
                                .height(dimensionResource(R.dimen.calendar_day_height))
                        )
                    } else {
                        CalendarDayCell(
                            day = day,
                            isSelected = day.date == selectedDate,
                            onClick = { onDayClick(day.date) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun CalendarDayCell(
    day: CalendarDayUi,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(dimensionResource(R.dimen.calendar_day_corner))
    val borderColor = when (day.balance) {
        CalendarDayBalance.Income -> MaterialTheme.appColors.success
        CalendarDayBalance.Expense -> scheme.error
        CalendarDayBalance.Even -> Color.Transparent
    }
    val container = when {
        isSelected -> scheme.secondaryContainer
        day.isToday -> scheme.surfaceContainerHigh
        else -> Color.Transparent
    }
    val thousands = stringResource(R.string.money_thousands)
    val millions = stringResource(R.string.money_millions)
    val incomeText = remember(day.income, thousands, millions) {
        calendarAmount(day.income, thousands, millions)
    }
    val expenseText = remember(day.expense, thousands, millions) {
        calendarAmount(day.expense, thousands, millions)
    }
    val description = stringResource(R.string.calendar_day_description, dayTitle(day.date), incomeText, expenseText)
    Box(
        modifier = modifier
            .height(dimensionResource(R.dimen.calendar_day_height))
            .clip(shape)
            .background(container, shape)
            .border(dimensionResource(R.dimen.calendar_day_border), borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                selected = isSelected
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = dimensionResource(R.dimen.space_sm),
                    bottom = dimensionResource(R.dimen.space_xs),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = day.dayOfMonth.toString(),
                style = AppType.bodyEmphasis,
                color = scheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
            if (day.hasAmounts) {
                AmountLine(incomeText, day.income, MaterialTheme.appColors.success)
                AmountLine(expenseText, day.expense, scheme.error)
            } else {
                // Пустой день: вместо двух одинаковых нулей одна приглушённая сумма.
                AmountLine(incomeText, day.income, MaterialTheme.appColors.success)
            }
        }
    }
}
@Composable
private fun AmountLine(text: String, amount: Double, color: Color) {
    Text(
        text = text,
        // Regular S6 без трекинга: компактные суммы с «тыс₽»/«млн₽» помещаются в клетку.
        style = AppType.supporting,
        // Нули приглушены ролью outline: им не нужно спорить с числами и рамкой клетки.
        color = if (amount > 0.0) color else MaterialTheme.colorScheme.outline,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}
