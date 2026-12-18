package ru.procoins.reborn.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AccountCard
import ru.procoins.reborn.domain.model.AccountDayGroup
import ru.procoins.reborn.domain.model.AccountOperation
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.usecase.AccountEdit
import ru.procoins.reborn.ui.format.dayTitle
import ru.procoins.reborn.ui.format.formatAmountInput
import ru.procoins.reborn.ui.format.parseAmountInput
import ru.procoins.reborn.ui.format.signedTotal
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.CategoryFallbackPalette
import ru.procoins.reborn.ui.theme.appColors

/**
 * Шторка счёта: остаток, правка построчных полей и последние операции по дням.
 *
 * В правке повторены поля оригинала: название; иконка из набора ProCoins (свайп вправо
 * открывает выбор цвета); валюта и текущий баланс; переключатель «Учитывать в балансе».
 * Иконка хранится в `ICON` как токен `a1..p5`, цвет — в `COLOR` из палитры темы
 * (`CategoryFallbackPalette`), баланс правится через дельту к `VALUE`, чтобы не трогать
 * историю операций. «Учитывать в балансе» — это `TYPE`: `purse` или `purse_done`.
 *
 * «Показать все операции» не листает шторку: она закрывается, а вкладка «Операции» получает
 * фильтр по счёту. Список в шторке — не более десяти последних строк текущего месяца
 * (`BuildAccountCardUseCase`): это карточка, а не второй экран операций. Кнопка «Показать все
 * операции» остаётся, если у счёта есть активные операции в любом месяце.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(
    card: AccountCard,
    onDismiss: () -> Unit,
    onSave: (AccountEdit) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accountInBalance = card.account.rawType == ACCOUNT_IN_BALANCE
    var editing by remember(card.account.id) { mutableStateOf(false) }
    var name by remember(card.account.id) { mutableStateOf(card.account.name) }
    var color by remember(card.account.id) { mutableStateOf(card.account.color) }
    var icon by remember(card.account.id) { mutableStateOf(card.account.icon) }
    var currency by remember(card.account.id) { mutableStateOf(card.account.currency) }
    var balanceText by remember(card.account.id) { mutableStateOf(formatAmountInput(card.balance)) }
    var includeInBalance by remember(card.account.id) { mutableStateOf(accountInBalance) }
    var nameError by remember(card.account.id) { mutableStateOf(false) }
    var balanceError by remember(card.account.id) { mutableStateOf(false) }
    var currencyExpanded by remember(card.account.id) { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { ACCOUNT_PAGER_PAGES })

    val previewColor = categoryColor(if (editing) color else card.account.color)
    val previewIcon = if (editing) icon else card.account.icon
    val previewName = if (editing) name.trim().ifEmpty { card.account.name } else card.account.name

    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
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
                        .background(previewColor.copy(alpha = ICON_BACKGROUND_ALPHA)),
                    contentAlignment = Alignment.Center,
                ) {
                    AccountIcon(
                        token = previewIcon,
                        name = card.account.name,
                        contentDescription = null,
                        tint = categoryIconTint(previewColor),
                    )
                }
                Spacer(Modifier.size(dimensionResource(R.dimen.space_sm)))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = previewName.ifBlank {
                            stringResource(R.string.account_sheet_untitled)
                        },
                        style = AppType.cardHeader,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                    Text(
                        text = Money.format(
                            card.balance,
                            if (editing) currency else card.account.currency,
                        ),
                        style = AppType.amountPrimary,
                    )
                }
                if (!editing) {
                    IconButton(onClick = { editing = true }) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.action_edit),
                        )
                    }
                }
            }

            if (editing) {
                Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
                AppTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = stringResource(R.string.account_sheet_name),
                    isError = nameError,
                    testTag = "field_account_name",
                )
                if (nameError) {
                    Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                    Text(
                        text = stringResource(R.string.account_sheet_name_required),
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
                // Страницы разной высоты: выравнивание по верху не даёт короткой странице цвета
                // смещаться по вертикали после перелистывания.
                HorizontalPager(
                    state = pagerState,
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dimensionResource(R.dimen.account_edit_pager_height)),
                ) { page ->
                    when (page) {
                        0 -> IconPickerPage(
                            selectedIcon = icon,
                            onSelect = { icon = it },
                        )
                        else -> ColorPickerPage(
                            selectedColor = color,
                            onSelect = { color = it },
                        )
                    }
                }
                PageDots(
                    count = ACCOUNT_PAGER_PAGES,
                    current = pagerState.currentPage,
                    contentDescription = stringResource(
                        R.string.paged_row_description,
                        stringResource(R.string.account_sheet_icon_and_color),
                        pagerState.currentPage + 1,
                        ACCOUNT_PAGER_PAGES,
                    ),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )

                Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
                Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm))) {
                    AppSelectField(
                        value = currency,
                        label = stringResource(R.string.account_sheet_currency),
                        expanded = currencyExpanded,
                        onExpandedChange = { currencyExpanded = it },
                        testTag = "field_account_currency",
                        modifier = Modifier.weight(1f),
                    ) {
                        ACCOUNT_CURRENCIES.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(currencyLabel(option), style = AppType.body) },
                                trailingIcon = if (option == currency) {
                                    { Icon(Icons.Filled.Check, contentDescription = null) }
                                } else {
                                    null
                                },
                                onClick = {
                                    currency = option
                                    currencyExpanded = false
                                },
                                modifier = Modifier.testTag("currency_$option"),
                            )
                        }
                    }
                    AppTextField(
                        value = balanceText,
                        onValueChange = {
                            balanceText = it
                            balanceError = false
                        },
                        label = stringResource(R.string.account_sheet_balance),
                        prefix = Money.symbol(currency),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = balanceError,
                        testTag = "field_account_balance",
                        modifier = Modifier.weight(1f),
                    )
                }
                if (balanceError) {
                    Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
                    Text(
                        text = stringResource(R.string.account_sheet_balance_invalid),
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
                AppSwitchRow(
                    title = stringResource(R.string.account_sheet_in_balance),
                    checked = includeInBalance,
                    onCheckedChange = { includeInBalance = it },
                    switchTag = "switch_account_in_balance",
                )

                Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
                Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm))) {
                    AppOutlinedButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = {
                            name = card.account.name
                            color = card.account.color
                            icon = card.account.icon
                            currency = card.account.currency
                            balanceText = formatAmountInput(card.balance)
                            includeInBalance = accountInBalance
                            nameError = false
                            balanceError = false
                            currencyExpanded = false
                            editing = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                    AppButton(
                        text = stringResource(R.string.action_save),
                        onClick = {
                            val cleanName = name.trim()
                            val parsedBalance = parseAmountInput(balanceText)
                            when {
                                cleanName.isEmpty() -> {
                                    nameError = true
                                    balanceError = false
                                }
                                parsedBalance == null || !parsedBalance.isFinite() -> {
                                    nameError = false
                                    balanceError = true
                                }
                                else -> {
                                    onSave(
                                        AccountEdit(
                                            name = cleanName,
                                            color = color,
                                            icon = icon,
                                            currency = currency,
                                            balance = parsedBalance,
                                            includeInBalance = includeInBalance,
                                        ),
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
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
                    onClick = onShowAll,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Страница «Иконка»: сетка всех 203 иконок ProCoins, перенос по строкам. */
@Composable
private fun IconPickerPage(
    selectedIcon: String,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(stringResource(R.string.account_sheet_icon))
        Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = dimensionResource(R.dimen.touch_target)),
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensionResource(R.dimen.account_icon_grid_height)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs)),
        ) {
            items(items = PRO_COINS_ICON_TOKENS, key = { it }) { token ->
                IconChoice(
                    token = token,
                    selected = token.equals(selectedIcon.trim(), ignoreCase = true),
                    label = stringResource(R.string.account_sheet_icon_option, token),
                    onClick = { onSelect(token) },
                )
            }
        }
    }
}

/** Страница «Цвет»: та же палитра, что уже использовалась в шторке счёта. */
@Composable
private fun ColorPickerPage(
    selectedColor: String,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(stringResource(R.string.account_sheet_color))
        Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs)),
        ) {
            CategoryFallbackPalette.forEachIndexed { index, swatch ->
                val hex = swatch.toHexString()
                ColorSwatch(
                    color = swatch,
                    selected = selectedColor.equals(hex, ignoreCase = true),
                    label = stringResource(COLOR_NAME_RES[index]),
                    onClick = { onSelect(hex) },
                )
            }
        }
    }
}

@Composable
private fun IconChoice(
    token: String,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isSelected = selected
    Box(
        modifier = Modifier
            .size(dimensionResource(R.dimen.touch_target))
            .clip(RoundedCornerShape(dimensionResource(R.dimen.row_corner)))
            .background(if (isSelected) scheme.secondaryContainer else Color.Transparent)
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .clearAndSetSemantics {
                contentDescription = label
                this.selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        AccountIcon(
            token = token,
            name = "",
            contentDescription = null,
            tint = if (isSelected) scheme.onSecondaryContainer else scheme.onSurface,
        )
    }
}

/**
 * Иконка ProCoins из общего листа `procoins_icons.png`: токен `ICON` (например, `b11`)
 * разбирается в номер ячейки по счётчикам букв. Неизвестный или пустой токен не теряет
 * счёт — рисуется запасная иконка из [categoryIcon].
 *
 * Ячейка листа — 96 px, а глиф занимает внутри неё ~60 %: в стандартном боксе иконка
 * ProCoins выглядела бы меньше остальных иконок приложения. Поэтому она рисуется в боксе
 * [R.dimen.account_icon_size] (на xxhdpi ячейка ложится 1:1), а запасная Material-иконка
 * остаётся в стандартном [R.dimen.quickadd_coin_icon_size].
 */
@Composable
internal fun AccountIcon(
    token: String,
    name: String,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val index = remember(token) { proCoinsIconIndex(token) }
    if (index == null) {
        Icon(
            imageVector = categoryIcon(name, token, "", TransactionKind.Debt),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier.size(dimensionResource(R.dimen.quickadd_coin_icon_size)),
        )
        return
    }
    val sheet = ImageBitmap.imageResource(R.drawable.procoins_icons)
    val row = index / ICON_SHEET_COLUMNS
    val column = index % ICON_SHEET_COLUMNS
    val painter = remember(sheet, row, column) {
        BitmapPainter(
            image = sheet,
            srcOffset = IntOffset(column * ICON_CELL_PX, row * ICON_CELL_PX),
            srcSize = IntSize(ICON_CELL_PX, ICON_CELL_PX),
            filterQuality = FilterQuality.Medium,
        )
    }
    Image(
        painter = painter,
        contentDescription = contentDescription,
        modifier = modifier.size(dimensionResource(R.dimen.account_icon_size)),
        colorFilter = ColorFilter.tint(tint),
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

/**
 * Кружок палитры. Внешняя тач-цель — [R.dimen.touch_target] (48), сам круг — 32:
 * палитра из восьми цветов остаётся в две строки на узком экране и не лишает выбора
 * минимальной цели нажатия.
 */
@Composable
private fun ColorSwatch(
    color: Color,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val isSelected = selected
    Box(
        modifier = Modifier
            .size(dimensionResource(R.dimen.touch_target))
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .clearAndSetSemantics {
                contentDescription = label
                this.selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        val swatch = Modifier
            .size(dimensionResource(R.dimen.color_swatch_size))
            .clip(CircleShape)
            .background(color)
        Box(
            modifier = if (isSelected) {
                swatch.border(
                    width = dimensionResource(R.dimen.color_swatch_ring),
                    color = MaterialTheme.colorScheme.onSurface,
                    shape = CircleShape,
                )
            } else {
                swatch
            }
        )
    }
}

/** `#RRGGBB` — формат, в котором цвет категории приходит с сервера и уходит обратно. */
private fun Color.toHexString(): String =
    "#" + (toArgb() and RGB_MASK).toString(16).padStart(6, '0').uppercase()

/** Подпись валюты в списке: код и символ, если он не совпадает с кодом. */
private fun currencyLabel(code: String): String {
    val symbol = Money.symbol(code)
    return if (symbol == code) code else "$code · $symbol"
}

private fun proCoinsIconIndex(token: String): Int? {
    val clean = token.trim().lowercase()
    if (clean.length < 2) return null
    val letter = clean[0]
    if (letter !in 'a'..'p') return null
    val number = clean.substring(1).toIntOrNull() ?: return null
    val letterIndex = letter - 'a'
    if (number !in 1..ICON_COUNTS[letterIndex]) return null
    return ICON_OFFSETS[letterIndex] + number - 1
}

/** Порядок подписей совпадает с порядком [CategoryFallbackPalette]. */
private val COLOR_NAME_RES = listOf(
    R.string.account_color_green,
    R.string.account_color_blue,
    R.string.account_color_pink,
    R.string.account_color_amber,
    R.string.account_color_violet,
    R.string.account_color_cyan,
    R.string.account_color_orange,
    R.string.account_color_slate,
)

/**
 * Счётчики иконок ProCoins по буквам a..p — ровно как `res/drawable/a1..p5` официального
 * приложения. По ним же строится порядок ячеек в `procoins_icons.png` (16 колонок).
 */
private val ICON_COUNTS = intArrayOf(20, 29, 19, 9, 20, 9, 11, 14, 19, 12, 9, 5, 9, 8, 5, 5)

private val ICON_OFFSETS = ICON_COUNTS.runningFold(0, Int::plus).dropLast(1).toIntArray()

private val PRO_COINS_ICON_TOKENS: List<String> = ICON_COUNTS.flatMapIndexed { letter, count ->
    (1..count).map { number -> "${'a' + letter}$number" }
}

/** Валюты счёта в выпадающем списке: ровно три, в фиксированном порядке. */
private val ACCOUNT_CURRENCIES: List<String> = listOf("RUB", "EUR", "USD")

private const val ICON_SHEET_COLUMNS = 16
private const val ICON_CELL_PX = 96
private const val ICON_BACKGROUND_ALPHA = 0.16f
private const val ACCOUNT_IN_BALANCE = "purse"
private const val ACCOUNT_PAGER_PAGES = 2
private const val RGB_MASK = 0xFFFFFF
