package ru.procoins.reborn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/**
 * Ряд одиночного выбора на `FilterChip` — один на всё приложение (`AGENTS.md` §9).
 *
 * [wrap] = false держит одну строку с горизонтальным скроллом (фильтр операций: ряд не должен
 * съедать пол-экрана); true переносит чипы (`FlowRow`) там, где их немного и скролл не нужен.
 *
 * Форма и цвета заданы здесь, а не на экранах: пилюля из макета (`chip_corner`), выбранный —
 * `primaryContainer`/`onPrimaryContainer`, остальные — `surfaceContainerLow`/`onSurfaceVariant`.
 */
@Composable
fun <T> AppChipRow(
    items: List<T>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    wrap: Boolean = false,
    testTag: ((T) -> String)? = null,
    label: @Composable (T) -> String,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(dimensionResource(R.dimen.chip_corner))
    val spacing = dimensionResource(R.dimen.space_sm)

    val chip: @Composable (T) -> Unit = { item ->
        val tag = testTag?.invoke(item)
        FilterChip(
            selected = isSelected(item),
            onClick = { onSelect(item) },
            label = { Text(text = label(item), style = AppType.bodyEmphasis, maxLines = 1) },
            shape = shape,
            colors = FilterChipDefaults.filterChipColors(
                containerColor = colors.surfaceContainerLow,
                labelColor = colors.onSurfaceVariant,
                selectedContainerColor = colors.primaryContainer,
                selectedLabelColor = colors.onPrimaryContainer,
            ),
            border = null,
            leadingIcon = null,
            modifier = if (tag == null) Modifier else Modifier.testTag(tag),
        )
    }

    if (wrap) {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            items.forEach { chip(it) }
        }
    } else {
        Row(
            modifier = modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            items.forEach { chip(it) }
        }
    }
}

/**
 * Активный фильтр, который снимается тапом по чипу (например, «Счёт: Карта» в операциях).
 * Это не выбор из списка, а состояние: чип всегда выбран и несёт крестик, поэтому
 * [AppChipRow] для него не подходит.
 */
@Composable
fun AppDismissChip(
    text: String,
    dismissLabel: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = true,
        onClick = onDismiss,
        label = { Text(text = text, style = AppType.bodyEmphasis, maxLines = 1) },
        shape = RoundedCornerShape(dimensionResource(R.dimen.chip_corner)),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.onPrimaryContainer,
            selectedTrailingIconColor = colors.onPrimaryContainer,
        ),
        border = null,
        trailingIcon = {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = dismissLabel,
                modifier = Modifier.size(dimensionResource(R.dimen.icon_size_small)),
            )
        },
        modifier = modifier,
    )
}

/**
 * Метка-чип (список операций, шторка, выбранные метки в форме): высота 32, скругление
 * chip_corner, surfaceContainerLow/onSurfaceVariant. Если передан [onRemove], справа
 * появляется крестик быстрого удаления; цвет чипа при этом не меняется.
 */
@Composable
fun AppTagChip(
    text: String,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
    removeLabel: String = "",
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .height(dimensionResource(R.dimen.chip_height))
            .clip(RoundedCornerShape(dimensionResource(R.dimen.chip_corner)))
            .background(colors.surfaceContainerLow)
            .padding(
                start = dimensionResource(R.dimen.space_lg),
                end = if (onRemove != null) {
                    dimensionResource(R.dimen.space_xs)
                } else {
                    dimensionResource(R.dimen.space_lg)
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs)),
    ) {
        Text(
            text = text,
            style = AppType.bodyEmphasis,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        onRemove?.let { remove ->
            Box(
                modifier = Modifier
                    .size(dimensionResource(R.dimen.chip_remove_size))
                    .clip(CircleShape)
                    .clickable(onClick = remove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = removeLabel,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(dimensionResource(R.dimen.icon_size_small)),
                )
            }
        }
    }
}
