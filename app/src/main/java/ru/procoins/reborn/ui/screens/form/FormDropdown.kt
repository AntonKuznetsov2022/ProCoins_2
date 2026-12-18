package ru.procoins.reborn.ui.screens.form

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.components.FormSelectField
import ru.procoins.reborn.ui.components.categoryIcon
import ru.procoins.reborn.ui.theme.AppType

/** Пункт выпадающего списка: строковый id и подпись. */
internal data class DropdownOption(val id: String, val name: String)

/** Иконка выбранной статьи для поля формы — общее правило иконок из CategoryIcons. */
internal fun leadingCategoryIcon(category: Category?, kind: TransactionKind): ImageVector = categoryIcon(
    categoryName = category?.name,
    categoryIcon = category?.icon.orEmpty(),
    content = "",
    kind = kind,
)

/**
 * Поле выбора формы «Пульс»: иконка, подпись внутри поля и меню опций. Один компонент на
 * счета, статьи и приёмники перевода — виды операции не дублируют разметку списка.
 */
@Composable
internal fun FormSelectDropdown(
    icon: ImageVector,
    label: String,
    options: List<DropdownOption>,
    selectedId: String,
    onSelected: (String) -> Unit,
    testTag: String,
    optionTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = options.firstOrNull { it.id == selectedId }?.name.orEmpty()
    FormSelectField(
        value = selectedName,
        label = label,
        expanded = expanded,
        onExpandedChange = { expanded = it },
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
    ) {
        options.forEach { option ->
            DropdownMenuItem(
                text = { Text(text = option.name, style = AppType.body) },
                onClick = {
                    expanded = false
                    onSelected(option.id)
                },
                modifier = Modifier.testTag("${optionTagPrefix}_${option.id}"),
            )
        }
    }
}
