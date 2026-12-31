package ru.procoins.reborn.ui.screens.form

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.ui.components.AppCard
import ru.procoins.reborn.ui.components.FormPickerOption
import ru.procoins.reborn.ui.components.FormPickerSheet
import ru.procoins.reborn.ui.components.currencyIcon
import ru.procoins.reborn.ui.format.sanitizeAmountInput
import ru.procoins.reborn.ui.theme.AppType

/**
 * Сумма операции с позициями (расход и доход): пока строка одна, поле редактирует её
 * `amount`; при нескольких строках (правка split-покупки) карточка показывает готовый итог.
 * Валюта по умолчанию приходит из счёта или статьи, но её можно выбрать вручную — курс и
 * рублёвый эквивалент пересчитываются и видны под суммой.
 */
@Composable
internal fun LinesAmountCard(
    state: FormUiState.Content,
    onEvent: (FormUiEvent) -> Unit,
) {
    val line = state.editableAmountLine
    FormAmountCard(
        value = line?.amount.orEmpty(),
        onValueChange = { value ->
            line?.let { onEvent(FormUiEvent.LineAmountChanged(it.key, value)) }
        },
        currency = state.currency,
        exchangeRate = state.exchangeRate,
        rubAmount = state.rubTotal,
        onCurrencySelected = { onEvent(FormUiEvent.CurrencySelected(it)) },
        readOnlyTotal = if (line == null) state.total else null,
        amountTestTag = if (line == null) "form_amount_total" else "form_amount",
    )
}

/** Валюты, которые можно выбрать в hero-карточке суммы; прочие доступны только как текущая. */
private val FORM_CURRENCIES = listOf("RUB", "USD", "EUR")

/** Оптическая поправка значка валюты к кеглю суммы: глиф ниже цифр при одном размере. */
private const val CURRENCY_SYMBOL_SCALE = 1.15f

/**
 * Hero-карточка суммы: без верхней подписи «Сумма», селектор валюты перед полем, само поле
 * с системной клавиатурой, а справа от значения на одном уровне — столбик для валют, отличных
 * от рубля: «Сумма» (рублёвый эквивалент) и ниже «Курс». Вводится обычное число: кнопки «+»
 * и сумм-выражений в форме нет.
 *
 * [readOnlyTotal] задан, когда операция разбита на несколько строк: тогда в карточке
 * показывается готовый итог, а суммы правятся в строках. Для одной строки или перевода
 * передаётся [value] и [onValueChange], синхронизированные с суммой операции.
 */
@Composable
internal fun FormAmountCard(
    value: String,
    onValueChange: (String) -> Unit,
    currency: String,
    exchangeRate: Double?,
    rubAmount: Double?,
    onCurrencySelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    readOnlyTotal: Double? = null,
    amountTestTag: String = "form_amount",
) {
    val colors = MaterialTheme.colorScheme
    val currencyLabel = stringResource(R.string.form_currency)
    var currencySheet by remember { mutableStateOf(false) }
    val currencies = remember(currency) {
        val current = currency.uppercase()
        if (current in FORM_CURRENCIES) FORM_CURRENCIES else FORM_CURRENCIES + current
    }
    // Внешние изменения текста (например, смена вида операции) переставляют каретку в конец,
    // пользовательский ввод приходит как есть.
    var fieldValue by remember { mutableStateOf(TextFieldValue(value, selection = TextRange(value.length))) }
    if (value != fieldValue.text) {
        fieldValue = fieldValue.copy(text = value, selection = TextRange(value.length))
    }

    AppCard(
        modifier = modifier.fillMaxWidth(),
        padding = PaddingValues(
            horizontal = dimensionResource(R.dimen.space_lg),
            vertical = dimensionResource(R.dimen.space_md),
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .sizeIn(
                        minWidth = dimensionResource(R.dimen.touch_target),
                        minHeight = dimensionResource(R.dimen.touch_target),
                    )
                    // Выбор валюты открывает шторку, но не рисует волну нажатия на символе.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { currencySheet = true }
                    .semantics {
                        contentDescription = currencyLabel
                        role = Role.Button
                    }
                    .testTag("form_currency"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = Money.symbol(currency),
                    style = AppType.amountPrimary,
                    color = colors.onSurface,
                    // Глиф валюты в шрифте оптически ниже цифр при том же кегле —
                    // слегка увеличиваем его, чтобы знак и сумма читались одного размера.
                    modifier = Modifier.scale(CURRENCY_SYMBOL_SCALE),
                )
            }
            Spacer(Modifier.size(dimensionResource(R.dimen.space_xs)))
            if (readOnlyTotal != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = dimensionResource(R.dimen.touch_target)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = formatAmountNumber(readOnlyTotal, currency),
                        style = AppType.amountPrimary,
                        color = colors.onSurface,
                        modifier = Modifier.testTag(amountTestTag),
                    )
                }
            } else {
                // Высота поля — как у значка валюты; сам текст центрируем по вертикали,
                // иначе BasicTextField рисует строку у верхнего края и сумма «всплывает».
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = dimensionResource(R.dimen.touch_target)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { newValue ->
                            val sanitized = sanitizeAmountInput(newValue.text)
                            val next = if (sanitized == newValue.text) {
                                newValue
                            } else {
                                newValue.copy(
                                    text = sanitized,
                                    selection = TextRange(sanitized.length),
                                )
                            }
                            val textChanged = next.text != fieldValue.text
                            fieldValue = next
                            if (textChanged) onValueChange(next.text)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(amountTestTag),
                        textStyle = AppType.amountPrimary.copy(color = colors.onSurface),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                        singleLine = true,
                        cursorBrush = SolidColor(colors.primary),
                    )
                }
            }
            // Валютная сумма: справа от значения — столбик «Сумма» (рублёвый эквивалент)
            // и ниже «Курс» из кэша; при смене валюты оба пересчитываются.
            exchangeRate?.let { rate ->
                Spacer(Modifier.size(dimensionResource(R.dimen.space_sm)))
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(
                        dimensionResource(R.dimen.space_xs),
                    ),
                ) {
                    if (rubAmount != null && rubAmount > 0.0) {
                        Text(
                            text = stringResource(R.string.form_rub_amount, Money.format(rubAmount)),
                            style = AppType.supporting,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.testTag("form_rub_amount"),
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.form_exchange_rate,
                            Money.symbol(currency),
                            Money.format(rate),
                        ),
                        style = AppType.supporting,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.testTag("form_exchange_rate"),
                    )
                }
            }
        }
    }
    if (currencySheet) {
        FormPickerSheet(
            title = currencyLabel,
            options = currencies.map { item ->
                FormPickerOption(
                    id = item,
                    name = formCurrencyName(item),
                    icon = currencyIcon(item),
                    testTag = "form_currency_${item}",
                )
            },
            selectedIds = setOf(currency.uppercase()),
            onSelect = { item ->
                currencySheet = false
                onCurrencySelected(item)
            },
            onDismiss = { currencySheet = false },
        )
    }
}

@Composable
private fun formCurrencyName(currency: String): String = when (currency.uppercase()) {
    "RUB" -> stringResource(R.string.form_currency_rub)
    "USD" -> stringResource(R.string.form_currency_usd)
    "EUR" -> stringResource(R.string.form_currency_eur)
    else -> currency.uppercase()
}

/** Число в формате Money без символа валюты: он уже стоит в селекторе перед полем. */
private fun formatAmountNumber(value: Double, currency: String): String {
    val formatted = Money.format(value, currency)
    val suffix = " " + Money.symbol(currency)
    return if (formatted.endsWith(suffix)) formatted.removeSuffix(suffix) else formatted
}
