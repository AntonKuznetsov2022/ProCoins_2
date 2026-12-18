package ru.procoins.reborn.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.format.dayTitle
import ru.procoins.reborn.ui.format.signedAmount
import ru.procoins.reborn.ui.model.TransactionRowUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.appColors

/**
 * Шторка операции: сумма, факты записи и действия над ней.
 *
 * Покупка (`row.isSplit`) попадает сюда как группа: состав — её позиции, под ними итог.
 * «Изменить всё» открывает форму со всеми позициями, удаление снимает всю покупку. Тап по
 * позиции состава открывает её собственную шторку: копия позиции становится обычной операцией
 * (`CopyTransactionUseCase` рвёт `ID_SPLIT`), а правка/удаление не задевает остальные.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionSheet(
    row: TransactionRowUi,
    onDismiss: () -> Unit,
    onEdit: (TransactionRowUi) -> Unit,
    onCopy: (TransactionRowUi) -> Unit,
    onDelete: (TransactionRowUi) -> Unit,
    onPart: (TransactionRowUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Комментарий уже стоит заголовком, когда описание совпадает с ним: второй раз не показываем.
    val comment = row.comment.takeIf { it.isNotBlank() && it != row.title }
    val split = row.isSplit
    // У покупки дата одна на все позиции — берём её у первой строки.
    val date = row.date.ifBlank { row.children.firstOrNull()?.date.orEmpty() }

    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimensionResource(R.dimen.screen_padding_horizontal))
                .padding(bottom = dimensionResource(R.dimen.space_2xl)),
        ) {
            Text(
                text = row.title ?: stringResource(
                    if (split) R.string.transaction_split_title else R.string.transaction_untitled
                ),
                style = AppType.cardHeader,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // У покупки сумма — итог под составом: в заголовке она дублировала бы последнюю строку.
            if (!split) {
                Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                Text(
                    text = signedAmount(row.amount, row.kind, row.currency),
                    style = AppType.amountPrimary,
                    color = amountColor(row.kind),
                )
            }
            Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
            AppDivider()

            if (date.isNotBlank()) {
                KeyValueRow(
                    label = stringResource(R.string.transaction_sheet_date),
                    value = dayTitle(date),
                )
            }
            // Валютная операция: показываем, сколько списано в валюте счёта, по какому курсу
            // на дату операции и сколько это в рублях — основной суммой в валюте отображения.
            if (!split && !row.operationCurrency.equals(row.currency, ignoreCase = true)) {
                KeyValueRow(
                    label = stringResource(R.string.transaction_sheet_currency_amount),
                    value = signedAmount(row.operationAmount, row.kind, row.operationCurrency),
                )
                row.exchangeRate?.let { rate ->
                    KeyValueRow(
                        label = stringResource(R.string.transaction_sheet_exchange_rate),
                        value = stringResource(
                            R.string.transaction_sheet_exchange_rate_value,
                            Money.symbol(row.operationCurrency),
                            Money.format(rate),
                        ),
                    )
                }
                KeyValueRow(
                    label = stringResource(R.string.transaction_sheet_rub_amount),
                    value = signedAmount(row.rubAmount, row.kind, Money.BASE_CURRENCY),
                )
            }
            if (split) {
                SplitComposition(row = row, onPart = onPart)
            } else {
                row.categoryName?.takeIf { it.isNotBlank() }?.let { name ->
                    KeyValueRow(
                        label = stringResource(R.string.transaction_sheet_category),
                        value = name,
                    )
                }
                row.subcategoryName?.takeIf { it.isNotBlank() }?.let { name ->
                    KeyValueRow(
                        label = stringResource(R.string.transaction_sheet_subcategory),
                        value = name,
                    )
                }
                row.accountName?.takeIf { it.isNotBlank() }?.let { name ->
                    KeyValueRow(
                        label = stringResource(R.string.transaction_sheet_account),
                        value = name,
                    )
                }
            }
            if (row.tags.isNotEmpty()) {
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                Text(
                    text = stringResource(R.string.transaction_sheet_tags),
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                TagsLine(row.tags)
            }
            if (comment != null) {
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                Text(
                    text = stringResource(R.string.transaction_sheet_comment),
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                Text(text = comment, style = AppType.body)
            }

            Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
            if (split) {
                // Покупка правится целиком: одна позиция открывается тапом по составу выше.
                AppButton(
                    text = stringResource(R.string.transaction_edit_all),
                    onClick = { onEdit(row) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (row.editable) {
                Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm))) {
                    AppOutlinedButton(
                        text = stringResource(R.string.transaction_copy),
                        onClick = { onCopy(row) },
                        modifier = Modifier.weight(1f),
                    )
                    AppButton(
                        text = stringResource(R.string.action_edit),
                        onClick = { onEdit(row) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            AppTextButton(
                text = stringResource(R.string.action_delete),
                onClick = { onDelete(row) },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Состав покупки: позиции по порядку и итог под ними. */
@Composable
private fun SplitComposition(
    row: TransactionRowUi,
    onPart: (TransactionRowUi) -> Unit,
) {
    Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
    Text(
        text = pluralStringResource(
            R.plurals.transaction_split_parts,
            row.operationCount,
            row.operationCount,
        ),
        style = AppType.supporting,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    row.children.forEach { part ->
        SplitPartRow(part = part, onClick = { onPart(part) })
    }
    Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
    AppDivider()
    KeyValueRow(
        label = stringResource(R.string.transaction_sheet_total),
        value = signedAmount(row.amount, row.kind, row.currency),
        valueColor = amountColor(row.kind),
        valueStyle = AppType.amountRow,
    )
}

/** Позиция покупки в составе: название, уточнение и сумма. Тап открывает её шторку. */
@Composable
private fun SplitPartRow(part: TransactionRowUi, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = dimensionResource(R.dimen.touch_target))
            .padding(vertical = dimensionResource(R.dimen.space_xs)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = dimensionResource(R.dimen.space_sm))
        ) {
            Text(
                text = part.title ?: stringResource(R.string.transaction_untitled),
                style = AppType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (part.subtitle.isNotBlank()) {
                Text(
                    text = part.subtitle,
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = signedAmount(part.amount, part.kind, part.currency),
            style = AppType.amountRow,
            color = amountColor(part.kind),
        )
    }
}

/** Семантика сумм D1': доход — `AppColors.success`, расход — `error`, остальное — `onSurface`. */
@Composable
private fun amountColor(kind: TransactionKind): Color = when (kind) {
    TransactionKind.Income -> MaterialTheme.appColors.success
    TransactionKind.Expense -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurface
}
