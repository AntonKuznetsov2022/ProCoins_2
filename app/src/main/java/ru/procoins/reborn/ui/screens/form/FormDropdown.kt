package ru.procoins.reborn.ui.screens.form

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.components.FormPickerOption
import ru.procoins.reborn.ui.components.FormPickerSheet
import ru.procoins.reborn.ui.components.FormSelectField
import ru.procoins.reborn.ui.components.categoryColor
import ru.procoins.reborn.ui.components.categoryIcon
import ru.procoins.reborn.ui.components.categoryIconTint

/** Пункт нижней шторки выбора: id, название, иконка и её оттенок. */
internal data class DropdownOption(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val iconTint: Color = Color.Unspecified,
    val trailingText: String? = null,
)

/**
 * Вариант выбора для счёта, статьи или приёмника: иконка из данных (у счёта — карта),
 * оттенок — цвет категории, подмешанный к onSurface.
 */
@Composable
internal fun Category.toDropdownOption(
    kind: TransactionKind,
    balance: Double? = null,
): DropdownOption = DropdownOption(
    id = id,
    name = name,
    icon = if (isAccount) {
        Icons.Outlined.CreditCard
    } else {
        categoryIcon(name, icon, "", kind)
    },
    iconTint = categoryIconTint(categoryColor(color)),
    trailingText = balance?.let { Money.format(it, currency) },
)

/** Иконка выбранной статьи для поля формы — общее правило иконок из CategoryIcons. */
internal fun leadingCategoryIcon(category: Category?, kind: TransactionKind): ImageVector = categoryIcon(
    categoryName = category?.name,
    categoryIcon = category?.icon.orEmpty(),
    content = "",
    kind = kind,
)

/**
 * Поле выбора формы «Пульс»: иконка, значение, необязательная подпись внутри поля. По нажатию
 * открывает нижнюю шторку с иконками и названиями; выбранный пункт выделен цветом.
 * Один компонент на счета, статьи, приёмники и валюту — виды операции не дублируют разметку.
 */
@Composable
internal fun FormSelectDropdown(
    icon: ImageVector,
    options: List<DropdownOption>,
    selectedId: String,
    onSelected: (String) -> Unit,
    testTag: String,
    optionTagPrefix: String,
    title: String,
    modifier: Modifier = Modifier,
    label: String = "",
) {
    var open by remember { mutableStateOf(false) }
    val selectedName = options.firstOrNull { it.id == selectedId }?.name.orEmpty()
    FormSelectField(
        value = selectedName,
        label = label,
        onClick = { open = true },
        modifier = modifier.fillMaxWidth(),
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
            )
        },
        testTag = testTag,
    )
    if (open) {
        FormPickerSheet(
            title = title,
            options = options.map { option ->
                FormPickerOption(
                    id = option.id,
                    name = option.name,
                    icon = option.icon,
                    iconTint = option.iconTint,
                    trailingText = option.trailingText,
                    testTag = "${optionTagPrefix}_${option.id}",
                )
            },
            selectedIds = setOf(selectedId),
            onSelect = { id ->
                open = false
                onSelected(id)
            },
            onDismiss = { open = false },
        )
    }
}
