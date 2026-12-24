package ru.procoins.reborn.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.format.signedAmount
import ru.procoins.reborn.ui.model.CategorySliceUi
import ru.procoins.reborn.ui.model.TransactionRowUi
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.CategoryFallbackPalette
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import ru.procoins.reborn.ui.theme.appColors

/**
 * Цвет контейнера карточки: в светлой теме — `surfaceContainerLowest` (белая карточка
 * «Пульса»), в тёмной — `surfaceContainerLow`. `surfaceContainerLowest` в тёмной схеме
 * темнее `surface`, и карточка проваливается в фон; `low` — тон из согласованного макета.
 */
internal fun cardContainerColor(scheme: ColorScheme): Color =
    if (scheme.surface.luminance() < 0.5f) {
        scheme.surfaceContainerLow
    } else {
        scheme.surfaceContainerLowest
    }

@Composable
fun appCardContainerColor(): Color = cardContainerColor(MaterialTheme.colorScheme)

/** Тёмная схема: карточке нужен контур, иначе разница с фоном почти не читается. */
@Composable
private fun isDarkScheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container = appCardContainerColor()
    val innerPadding = padding ?: PaddingValues(
        horizontal = dimensionResource(R.dimen.card_padding_horizontal),
        vertical = dimensionResource(R.dimen.card_padding_vertical),
    )
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(dimensionResource(R.dimen.card_corner)),
        colors = CardDefaults.cardColors(
            containerColor = container,
            contentColor = scheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = if (isDarkScheme()) {
            BorderStroke(
                dimensionResource(R.dimen.field_border_width),
                scheme.outlineVariant,
            )
        } else {
            null
        },
    ) {
        CompositionLocalProvider(LocalCardContainerColor provides container) {
            Column(
                modifier = Modifier.padding(innerPadding),
                content = content,
            )
        }
    }
}

/**
 * Цвет контейнера, внутри которого рисуется строка списка. `null` — строка лежит прямо на
 * экране и красится `surface`.
 */
val LocalCardContainerColor = compositionLocalOf<Color?> { null }

/**
 * Заголовок секции: роль `sectionHeader` стандарта — overline 12/16 Medium с трекингом 0.2
 * и капсом. Капс живёт на рендере (как `FieldLabel.uppercase()` в эталоне), а не в строковых
 * ресурсах: та же строка в другом месте остаётся строчной.
 */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = AppType.sectionHeader,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
fun CategoryColorDot(
    color: String,
    modifier: Modifier = Modifier,
    fallbackIndex: Int = 0,
) {
    // Разбор hex-строки один раз на цвет: в списках он выполнялся на каждую строку и кадр.
    val dotColor = remember(color, fallbackIndex) { categoryColor(color, fallbackIndex) }
    Box(
        modifier
            .size(dimensionResource(R.dimen.category_dot_size))
            .clip(CircleShape)
            .background(dotColor)
    )
}

/**
 * Аватар операции в списке: кружок цвета категории с иконкой статьи.
 *
 * Цвет приходит с сервера (как у точки категории), поэтому фон — он же с прозрачностью:
 * пара «фон + иконка» читается и в светлой, и в тёмной теме без второго набора цветов.
 * Иконку выбирает [categoryIcon] по смыслу статьи — она передаётся готовой.
 */
@Composable
fun TransactionAvatar(
    color: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    fallbackIndex: Int = 0,
) {
    val accent = remember(color, fallbackIndex) { categoryColor(color, fallbackIndex) }
    val iconTint = categoryIconTint(accent)
    Box(
        modifier = modifier
            .size(dimensionResource(R.dimen.list_avatar_size))
            .clip(CircleShape)
            .background(accent.copy(alpha = AVATAR_TINT_ALPHA)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(dimensionResource(R.dimen.list_avatar_icon_size)),
        )
    }
}

/**
 * Тонировка иконки категории: цвет данных подмешивается к `onSurface` — в светлой теме
 * он тёмный, в тёмной светлый, поэтому значок читается на заливке 16% в обеих темах,
 * а тон статьи сохраняется.
 */
@Composable
fun categoryIconTint(accent: Color): Color {
    val onSurface = MaterialTheme.colorScheme.onSurface
    return remember(accent, onSurface) { lerp(accent, onSurface, ICON_TINT_TO_CONTENT) }
}

/** Доля `onSurface` в цвете иконки: больше — контрастнее, но тон категории бледнеет. */
private const val ICON_TINT_TO_CONTENT = 0.35f

/** Прозрачность заливки аватара: тон категории виден, но не конкурирует с суммой. */
private const val AVATAR_TINT_ALPHA = 0.16f

/**
 * Метки операции одной строкой: их выбрали один раз в форме, а стоят они на каждой позиции
 * покупки, поэтому список обязан показать их у каждой строки.
 */
/** Метки операции строкой `#тег, #тег`: одна строка с усечением, общая для списка и шторки. */
@Composable
fun TagsLine(tags: List<String>) {
    if (tags.isEmpty()) return
    Text(
        text = tags.joinToString(TAG_SEPARATOR) { "#$it" },
        style = AppType.supporting,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("transaction_tags"),
    )
}

/** Цвет категории приходит с сервера строкой: "#RRGGBB", "0xAARRGGBB" или числом. */
fun categoryColor(color: String, fallbackIndex: Int = 0): Color {
    val palette = CategoryFallbackPalette
    val raw = color.trim()
    if (raw.isEmpty()) return palette[fallbackIndex.mod(palette.size)]

    val hex = raw.removePrefix("#").removePrefix("0x").removePrefix("0X")
    val parsed = when {
        hex.length == 6 -> hex.toLongOrNull(16)?.let { 0xFF000000L or it }
        hex.length == 8 -> hex.toLongOrNull(16)
        else -> raw.toLongOrNull()
    }
    return parsed?.let { Color(it) } ?: palette[fallbackIndex.mod(palette.size)]
}

/** Общая геометрия строки операции и строки покупки: заливка, нажатие и отступы. */
@Composable
private fun Modifier.transactionRowModifier(
    onClick: (() -> Unit)?,
    tag: String,
): Modifier = fillMaxWidth()
    .clip(RoundedCornerShape(dimensionResource(R.dimen.row_corner)))
    .then(
        if (onClick != null) {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
    )
    .padding(
        horizontal = dimensionResource(R.dimen.row_padding_horizontal),
        vertical = dimensionResource(R.dimen.row_padding_vertical),
    )
    .testTag(tag)

/**
 * Строка операции. [onClick] открывает шторку операции: действия «Копировать / Изменить / Удалить»
 * живут в ней, а не за свайпом строки. `null` — строка только для просмотра: без нажатия,
 * роли кнопки и ripple (шторка дня календаря).
 */
@Composable
fun TransactionListRow(
    row: TransactionRowUi,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.transactionRowModifier(onClick, "transaction_row_${row.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransactionAvatar(
            color = row.categoryColor,
            icon = remember(row.categoryName, row.categoryIcon, row.title, row.subtitle, row.kind) {
                categoryIcon(
                    categoryName = row.categoryName,
                    categoryIcon = row.categoryIcon,
                    content = listOfNotNull(row.title, row.subtitle).joinToString(" "),
                    kind = row.kind,
                )
            },
            fallbackIndex = row.categoryId.hashCode(),
        )
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = dimensionResource(R.dimen.row_gap))
        ) {
            Text(
                text = row.title ?: stringResource(R.string.transaction_untitled),
                style = AppType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.subtitle.isNotBlank()) {
                Text(
                    text = row.subtitle,
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TagsLine(row.tags)
        }

        Text(
            text = remember(row.amount, row.currency, row.kind) {
                signedAmount(row.amount, row.kind, row.currency)
            },
            style = AppType.amountRow,
            color = rowColor(row),
        )
    }
}

/**
 * Строка покупки, разнесённой по статьям: одна строка на всю покупку. [onClick] открывает
 * шторку покупки: состав, итог и действия («Изменить всё» / «Удалить»). `null` — строка только
 * для просмотра, без нажатия, роли кнопки и ripple. Раскрывашки у строки нет — позиции
 * показывает шторка, а не список, иначе на каждую покупку в списке появлялся бы второй
 * уровень строк.
 */
@Composable
fun SplitTransactionRow(
    row: TransactionRowUi,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.transactionRowModifier(onClick, "transaction_split_${row.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransactionAvatar(
            color = row.categoryColor,
            icon = remember(row.categoryName, row.categoryIcon, row.title, row.kind) {
                categoryIcon(
                    categoryName = row.categoryName,
                    categoryIcon = row.categoryIcon,
                    content = row.title.orEmpty(),
                    kind = row.kind,
                )
            },
            fallbackIndex = row.title.hashCode(),
        )

        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = dimensionResource(R.dimen.row_gap))
        ) {
            Text(
                text = row.title ?: stringResource(R.string.transaction_split_title),
                style = AppType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(
                    R.plurals.transaction_split_parts,
                    row.operationCount,
                    row.operationCount,
                ),
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            TagsLine(row.tags)
        }

        Text(
            text = remember(row.amount, row.currency, row.kind) {
                signedAmount(row.amount, row.kind, row.currency)
            },
            style = AppType.amountRow,
            color = rowColor(row),
        )
    }
}

/** Разделитель меток в строке операции. */
private const val TAG_SEPARATOR = " · "

@Composable
private fun rowColor(row: TransactionRowUi): Color = when (row.kind) {
    TransactionKind.Income -> MaterialTheme.appColors.success
    TransactionKind.Expense -> MaterialTheme.colorScheme.error
    else -> Color.Unspecified
}

/**
 * Пустое состояние экрана. Текст центрируется в переданной области: `modifier` задаёт её
 * размеры (например, `weight` в `Column`), поэтому подпись можно ставить по центру остатка
 * экрана, а не только под шапкой. `hint` — вторая строка с подсказкой действия: пустой экран
 * говорит, что делать дальше, а не только констатирует пустоту.
 */
@Composable
fun EmptyState(
    text: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = AppType.supporting,
    hint: String? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(dimensionResource(R.dimen.empty_state_padding)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = text,
                style = textStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!hint.isNullOrBlank()) {
                Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
                Text(
                    text = hint,
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Строка настройки с переключателем: заголовок, необязательное пояснение и `Switch`.
 *
 * Тап обрабатывает строка целиком (`toggleable` с ролью Switch), `Switch` — только
 * отображение состояния: TalkBack читает одну merged-ноду «подпись, пояснение, состояние».
 * Если кликабельным остаётся один переключатель, его speakable-текст — голое «On», и две
 * включённые строки дают дубликат (ATF DuplicateSpeakableTextCheck, AGENTS §11.14).
 * `switchTag` вешается на интерактивную строку, а не на `Switch`.
 */
@Composable
fun AppSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    enabled: Boolean = true,
    switchTag: String? = null,
) {
    Row(
        // Тач-цель строки — не меньше 48dp (§10): отображаемый `Switch` бокс не резервирует,
        // поэтому минимум задаёт сама строка.
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.touch_target))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .then(if (switchTag == null) Modifier else Modifier.testTag(switchTag)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = AppType.cardHeader)
            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    style = AppType.supporting,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    valueColor: Color = Color.Unspecified,
    valueStyle: TextStyle = AppType.bodyEmphasis,
    labelStyle: TextStyle = AppType.supporting,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = dimensionResource(R.dimen.key_value_padding_vertical)),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = valueStyle, color = valueColor)
    }
}

/**
 * Полоса прогресса бюджета: высота из `progress_bar_height`, скруглённые концы, трек
 * `surfaceContainerHigh`, заполнение — переданный цвет. По умолчанию `primary`: у тонкой
 * графики `primaryContainer` на светлом не добирает контраст 3:1 (см. BRD-05 §6).
 */
@Composable
fun AppProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.progress_bar_height)),
        color = color,
        trackColor = trackColor,
        gapSize = 0.dp,
        // Без стоп-точки и разрыва: в макете «Пульса» полоса непрерывная и закруглённая.
        drawStopIndicator = {},
    )
}

/** Единый разделитель строк внутри карточки: волосяная линия `outlineVariant`. */
@Composable
fun AppDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/**
 * Единый индикатор первой загрузки экрана. Expressive `LoadingIndicator`: фигуры плывут;
 * под ним — подпись из `strings.xml`, чтобы состояние было понятно и без анимации (AGENTS §5).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LoadingIndicator(
                modifier = Modifier
                    .size(dimensionResource(R.dimen.loading_indicator_size))
                    .testTag("loading_indicator"),
            )
            Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
            Text(
                text = stringResource(R.string.loading),
                style = AppType.supporting,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("loading_label"),
            )
        }
    }
}

/**
 * Строка «категория — сумма — доля». Общая для аналитики:
 * один экран показывает сумму, другой — сумму с процентом, структура одна.
 */
@Composable
fun CategoryStructureRow(
    slice: CategorySliceUi,
    index: Int,
    value: String,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = AppType.amountRow,
    valueColor: Color = Color.Unspecified,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = dimensionResource(R.dimen.space_xs)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryColorDot(slice.color, fallbackIndex = index)
        Spacer(Modifier.size(dimensionResource(R.dimen.category_dot_gap)))
        Column(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = slice.name ?: stringResource(R.string.transaction_uncategorized),
                    style = AppType.body,
                )
                Text(text = value, style = valueStyle, color = valueColor)
            }
            Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
            LinearProgressIndicator(
                progress = { slice.share },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dimensionResource(R.dimen.progress_bar_height)),
                color = remember(slice.color, index) { categoryColor(slice.color, index) },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
    }
}

@Preview(name = "Split row · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Split row · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SplitTransactionRowPreview() {
    ProCoinsTheme {
        Column(Modifier.padding(dimensionResource(R.dimen.space_lg))) {
            SplitTransactionRow(
                row = previewSplitRow(),
                onClick = {},
            )
        }
    }
}

internal fun previewSplitRow() = TransactionRowUi(
    id = "split:1730000000000",
    title = "Продукты",
    subtitle = "",
    amount = 1_450.0,
    currency = "RUB",
    kind = TransactionKind.Expense,
    categoryId = "",
    categoryColor = "",
    editable = false,
    children = listOf(
        TransactionRowUi("3", "Хлебобулочные изделия", "Продукты", 450.0, "RUB", TransactionKind.Expense, "5", ""),
        TransactionRowUi(
            "4",
            "Молочные продукты",
            "Продукты · Молоко 3,2%",
            1_000.0,
            "RUB",
            TransactionKind.Expense,
            "6",
            "",
        ),
    ),
)