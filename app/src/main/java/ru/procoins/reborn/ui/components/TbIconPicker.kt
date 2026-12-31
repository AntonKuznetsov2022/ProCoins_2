package ru.procoins.reborn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.model.AccountIconUi

/**
 * Сетка иконок из tb_icon: записи в порядке POSITION, страницы листаются вбок лентой
 * [PagedRow] с точками; открывается на странице [initialSelectedId]. Общая для правки
 * счёта, нового счёта и новой статьи — список приходит уже отфильтрованным по SCOPES.
 */
@Composable
internal fun TbIconPicker(
    icons: List<AccountIconUi>,
    selectedIconId: String,
    initialSelectedId: String,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(stringResource(R.string.account_sheet_icon))
        Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = dimensionResource(R.dimen.space_xs)
            val cell = dimensionResource(R.dimen.touch_target)
            val gridHeight = dimensionResource(R.dimen.account_icon_grid_height)
            val columns = ((maxWidth + gap) / (cell + gap)).toInt().coerceAtLeast(1)
            val rows = ((gridHeight + gap) / (cell + gap)).toInt().coerceAtLeast(1)
            val perPage = columns * rows
            val pages = remember(icons, perPage) { icons.chunked(perPage) }
            val initialPage = remember(icons, perPage) {
                val index = icons.indexOfFirst { it.id == initialSelectedId }
                if (index >= 0) index / perPage else 0
            }
            PagedRow(
                pageCount = pages.size,
                pageWidth = maxWidth,
                label = stringResource(R.string.account_sheet_icon),
                horizontalPadding = 0.dp,
                initialPage = initialPage,
            ) { pageIndex ->
                val pageIcons = pages[pageIndex]
                Column(
                    modifier = Modifier.height(gridHeight),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    repeat(rows) { rowIndex ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            repeat(columns) { columnIndex ->
                                val icon = pageIcons.getOrNull(rowIndex * columns + columnIndex)
                                if (icon == null) {
                                    Spacer(Modifier.size(cell))
                                } else {
                                    IconChoice(
                                        icon = icon,
                                        selected = icon.id == selectedIconId,
                                        onClick = { onSelect(icon.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconChoice(
    icon: AccountIconUi,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(dimensionResource(R.dimen.touch_target))
            .clip(RoundedCornerShape(dimensionResource(R.dimen.row_corner)))
            .background(if (selected) scheme.secondaryContainer else Color.Transparent)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .clearAndSetSemantics {
                contentDescription = icon.labelRu
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        AccountIcon(
            icon = icon,
            name = icon.labelRu,
            contentDescription = null,
            tint = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
        )
    }
}
