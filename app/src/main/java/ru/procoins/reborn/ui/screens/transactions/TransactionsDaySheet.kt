package ru.procoins.reborn.ui.screens.transactions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.model.DayGroupUi
import ru.procoins.reborn.ui.theme.AppType

/**
 * Шторка дня, выбранного в календаре: заголовок «дата — итог дня» и строки операций те же,
 * что во вкладке «Операции» (общие [DayHeader] и [DayGroupCard]). Строки только для просмотра:
 * шторка показывает, что было в этот день, и не ведёт в шторку операции. Правка, копирование
 * и удаление остаются в списке операций.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsDaySheet(
    date: String,
    group: DayGroupUi?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimensionResource(R.dimen.screen_padding_horizontal))
                .padding(bottom = dimensionResource(R.dimen.space_2xl)),
        ) {
            if (group == null) {
                DayHeader(DayGroupUi(date = date, income = 0.0, expense = 0.0, rows = emptyList()))
                Text(
                    text = stringResource(R.string.transactions_calendar_day_empty),
                    style = AppType.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = dimensionResource(R.dimen.space_lg)),
                )
            } else {
                DayGroupCard(group = group, onRowTap = null)
            }
        }
    }
}
