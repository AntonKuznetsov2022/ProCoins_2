package ru.procoins.reborn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/** Вариант в нижней шторке выбора: иконка, название и тег для теста. */
internal data class FormPickerOption(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val iconTint: Color = Color.Unspecified,
    val trailingText: String? = null,
    val testTag: String? = null,
)

/**
 * Нижняя шторка выбора значений: иконка и название в строке, выбранное значение заливается
 * primaryContainer с текстом onPrimaryContainer. Шторка не закрывается сама — это решает
 * вызывающий экран: одиночный выбор закрывает её, мультивыбор меток оставляет открытой.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormPickerSheet(
    title: String,
    options: List<FormPickerOption>,
    selectedIds: Set<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(R.dimen.screen_padding_horizontal))
                .padding(bottom = dimensionResource(R.dimen.space_2xl))
                // При открытой клавиатуре шторка поднимается над ней; в шторке меток
                // поиск остаётся видимым, список не уезжает под IME.
                .imePadding(),
        ) {
            Text(
                text = title,
                style = AppType.amountField,
                modifier = Modifier.padding(
                    start = dimensionResource(R.dimen.space_xs),
                    top = dimensionResource(R.dimen.space_xs),
                    bottom = dimensionResource(R.dimen.space_md),
                ),
            )
            AppDivider(Modifier.padding(horizontal = dimensionResource(R.dimen.space_xs)))
            Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
            header?.invoke()
            val listState = rememberLazyListState()
            // При смене списка (например, категория → подкатегории) возвращаемся к началу:
            // иначе LazyColumn остаётся на прежней позиции и подсветка «прыгает» в середине.
            LaunchedEffect(options.map { it.id }) {
                if (options.isNotEmpty()) listState.scrollToItem(0)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = dimensionResource(R.dimen.form_picker_list_max_height)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_xs)),
            ) {
                items(items = options, key = { it.id }) { option ->
                    FormPickerRow(
                        option = option,
                        selected = option.id in selectedIds,
                        onClick = { onSelect(option.id) },
                    )
                }
            }
        }
    }
}

/** Строка выбора: иконка и название, выбранная строка выделена цветом. */
@Composable
internal fun FormPickerRow(
    option: FormPickerOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(dimensionResource(R.dimen.row_corner))
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface
    val iconColor = if (selected) {
        colors.onPrimaryContainer
    } else {
        option.iconTint.takeIf { it != Color.Unspecified } ?: colors.onSurfaceVariant
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.touch_target))
            .clip(shape)
            .background(
                color = if (selected) colors.primaryContainer else Color.Transparent,
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .let { if (option.testTag == null) it else it.testTag(option.testTag) }
            .padding(horizontal = dimensionResource(R.dimen.space_md)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
    ) {
        Icon(
            imageVector = option.icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
        )
        Text(
            text = option.name,
            style = AppType.body,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        option.trailingText?.let { text ->
            Text(
                text = text,
                style = AppType.amountRow,
                color = contentColor,
                maxLines = 1,
                modifier = Modifier.padding(start = dimensionResource(R.dimen.space_sm)),
            )
        }
    }
}
