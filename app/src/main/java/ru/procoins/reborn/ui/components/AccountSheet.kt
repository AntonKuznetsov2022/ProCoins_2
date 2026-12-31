package ru.procoins.reborn.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AccountCard
import ru.procoins.reborn.domain.model.AccountDayGroup
import ru.procoins.reborn.domain.model.AccountOperation
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.ui.format.dayTitle
import ru.procoins.reborn.ui.format.signedTotal
import ru.procoins.reborn.ui.model.AccountIconUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.appColors

/**
 * Шторка счёта — только просмотр: остаток, последние операции по дням и действия.
 *
 * Карандаш не переключает шторку в форму, а закрывает её и открывает отдельный экран правки:
 * шторка не меняет высоту содержимого и не перескакивает между промежуточным и полным
 * положением. Действия, которые уводят со шторки, сначала дожидаются её скрытия: экран правки
 * и вкладка «Операции» не открываются под ещё видимой шторкой. «Показать все операции»
 * не листает шторку: она закрывается, а вкладка «Операции» получает фильтр по счёту.
 * Список в шторке — не более десяти последних строк текущего месяца
 * (`BuildAccountCardUseCase`): это карточка, а не второй экран операций.
 * Кнопка «Показать все операции» остаётся, если у счёта есть активные операции в любом месяце.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(
    card: AccountCard,
    icons: List<AccountIconUi>,
    isDefault: Boolean,
    onToggleDefault: () -> Unit,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    val previewIcon = icons.firstOrNull { it.id == card.account.icon }
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val scope = rememberCoroutineScope()
    val closing = remember { AtomicBoolean(false) }
    // Сначала шторка уезжает вниз, и только потом вызывающий экран уходит со шторки:
    // иначе новый экран открывается под ещё видимой шторкой. Повторный тап до конца
    // скрытия атомарно отбрасывается: Compose-состояние в двух нажатиях подряд ещё не
    // успевает перечитаться.
    val closeThen: (() -> Unit) -> Unit = { action ->
        if (closing.compareAndSet(false, true)) {
            scope.launch {
                try {
                    sheetState.hide()
                } catch (e: CancellationException) {
                    // hide() прерывается, если жест повторили во время анимации. Если корутину
                    // отменили (экран ушёл), действие не выполняем; иначе шторка всё равно
                    // скрывается — доводим переход до конца один раз.
                    currentCoroutineContext().ensureActive()
                }
                onDismiss()
                action()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimensionResource(R.dimen.screen_padding_horizontal))
                    .padding(bottom = dimensionResource(R.dimen.space_2xl)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(dimensionResource(R.dimen.list_avatar_size))
                            .clip(CircleShape)
                            .background(accent.copy(alpha = ICON_BACKGROUND_ALPHA)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AccountIcon(
                            icon = previewIcon,
                            name = card.account.name,
                            contentDescription = null,
                            tint = categoryIconTint(accent),
                        )
                    }
                    Spacer(Modifier.size(dimensionResource(R.dimen.space_sm)))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = card.account.name.ifBlank {
                                stringResource(R.string.account_sheet_untitled)
                            },
                            style = AppType.cardHeader,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                        Text(
                            text = Money.format(card.balance, card.account.currency),
                            style = AppType.amountPrimary,
                        )
                    }
                    AccountDefaultStar(
                        isDefault = isDefault,
                        accountName = card.account.name,
                        iconSize = dimensionResource(R.dimen.top_bar_icon_size),
                        onClick = onToggleDefault,
                        modifier = Modifier.testTag("account_default_toggle"),
                    )
                    IconButton(onClick = { closeThen(onEdit) }) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.action_edit),
                        )
                    }
                }


                Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
                AppDivider()
                Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
                Text(
                    text = stringResource(R.string.account_sheet_recent),
                    style = AppType.bodyEmphasis,
                )
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                if (card.days.isEmpty()) {
                    Text(
                        text = stringResource(R.string.account_sheet_empty),
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    card.days.forEach { day -> OperationDay(day) }
                }

                if (card.hasOperations) {
                    Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
                    AppButton(
                        text = stringResource(R.string.account_sheet_all_operations),
                        onClick = { closeThen(onShowAll) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (snackbarHostState != null) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = dimensionResource(R.dimen.space_sm)),
                )
            }
        }
    }
}

/**
 * Звезда счёта по умолчанию в шапке шторки: заполненная — счёт уже выбран, контурная —
 * можно выбрать. Нажатие переключает выбор; тач-цель кнопки — от IconButton.
 */
@Composable
internal fun AccountDefaultStar(
    isDefault: Boolean,
    accountName: String,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Icon(
            imageVector = if (isDefault) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = stringResource(
                if (isDefault) R.string.account_default_unmark else R.string.account_default_mark,
                accountName,
            ),
            tint = if (isDefault) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Маленькая звезда-маркер счёта по умолчанию внутри контура плитки, справа сверху.
 * Показывается только у выбранного счёта и не нажимается: выбор переключает звезда в шторке.
 */
@Composable
internal fun AccountDefaultStarBadge(
    accountName: String,
    modifier: Modifier = Modifier,
) {
    Icon(
        imageVector = Icons.Filled.Star,
        contentDescription = stringResource(R.string.account_default_badge, accountName),
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(dimensionResource(R.dimen.quickadd_default_star_size)),
    )
}

/**
 * Иконка счёта: логотип банка из tb_icon.LOGO (не тонируется) или Material-иконка
 * Icons.Outlined по ICON_NAME. Неизвестное имя не теряет счёт — берётся запасная иконка
 * по названию счёта из [categoryIcon].
 */
@Composable
internal fun AccountIcon(
    icon: AccountIconUi?,
    name: String,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val logo = icon?.logo
    if (logo != null) {
        Image(
            bitmap = logo,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(dimensionResource(R.dimen.account_icon_size)),
        )
        return
    }
    Icon(
        imageVector = accountIconVectorOrFallback(icon, name),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(dimensionResource(R.dimen.quickadd_coin_icon_size)),
    )
}

/** День карточки: дата и нетто за день, под ними операции. */
@Composable
private fun OperationDay(day: AccountDayGroup) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = dimensionResource(R.dimen.space_sm)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = dayTitle(day.date),
            style = AppType.meta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = signedTotal(day.total),
            style = AppType.metaNumeric,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    day.operations.forEach { operation -> OperationRow(operation) }
}

/** Строка операции: контрагент и сумма со знаком относительно счёта. */
@Composable
private fun OperationRow(operation: AccountOperation) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = dimensionResource(R.dimen.space_sm)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = dimensionResource(R.dimen.space_sm))
        ) {
            Text(
                text = operation.title.ifBlank { stringResource(R.string.transaction_untitled) },
                style = AppType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (operation.subtitle.isNotBlank()) {
                Text(
                    text = operation.subtitle,
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = signedTotal(if (operation.incoming) operation.amount else -operation.amount),
            style = AppType.amountRow,
            color = if (operation.incoming) {
                MaterialTheme.appColors.success
            } else {
                MaterialTheme.colorScheme.error
            },
        )
    }
}

private const val ICON_BACKGROUND_ALPHA = 0.16f
