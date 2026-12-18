package ru.procoins.reborn.ui.screens.form

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.ui.components.AppDivider
import ru.procoins.reborn.ui.components.FormSelectField
import ru.procoins.reborn.ui.components.FormTextField
import ru.procoins.reborn.ui.theme.AppType

/** Строка без подкатегории: позиция сохраняется прямо в статье. */
internal const val NO_SUBCATEGORY = ""

/** Статья с её подкатегориями: поле позиции показывает оба уровня одним значением. */
internal data class CategoryOption(
    val id: String,
    val name: String,
    val subcategories: List<DropdownOption>,
)

/**
 * Статьи строк с их подкатегориями для выбора статьи позиции: порядок статей сохраняется,
 * подкатегории идут в порядке справочника.
 */
internal fun lineCategoryOptions(
    categories: List<Category>,
    allSubcategories: List<Subcategory>,
): List<CategoryOption> = categories.map { category ->
    CategoryOption(
        id = category.id,
        name = category.name,
        subcategories = allSubcategories
            .filter { it.categoryId == category.id }
            .map { DropdownOption(it.id, it.name) },
    )
}

/**
 * Одна позиция операции: строка «категория — сумма» и комментарий под ней. Поля — те же
 * белые поля формы «Пульс» ([FormSelectField]/[FormTextField]), что и в остальных местах;
 * удалить позицию можно кнопкой справа от категории с суммой.
 */
@Composable
internal fun FormLineRow(
    line: FormLineUi,
    categoryOptions: List<CategoryOption>,
    categoryId: String,
    currency: String,
    showAmount: Boolean,
    canRemove: Boolean,
    onCommentChanged: (String) -> Unit,
    onMoved: (categoryId: String, subcategoryId: String) -> Unit,
    onAmountChanged: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
        ) {
            LineCategoryField(
                categoryId = categoryId,
                options = categoryOptions,
                subcategoryId = line.subcategoryId,
                onMoved = onMoved,
                testTag = "form_line_category_${line.key}",
                optionTagPrefix = "form_line_category_option_${line.key}",
                modifier = Modifier.weight(1f),
            )

            // У единственной строки сумму вводят в поле операции сверху: второе поле
            // здесь дублировало бы её и путало, какое из них главное.
            if (showAmount) {
                FormTextField(
                    value = line.amount,
                    onValueChange = onAmountChanged,
                    label = stringResource(R.string.edit_amount),
                    leadingIcon = {
                        Text(
                            text = Money.symbol(currency),
                            style = AppType.field,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(dimensionResource(R.dimen.checkout_amount_width)),
                    testTag = "form_line_amount_${line.key}",
                )
            }

            if (canRemove) {
                Box(
                    modifier = Modifier.height(dimensionResource(R.dimen.form_field_height)),
                    contentAlignment = Alignment.Center,
                ) {
                    RemoveLineButton(line.key, onRemove)
                }
            }
        }

        FormTextField(
            value = line.comment,
            onValueChange = onCommentChanged,
            label = stringResource(R.string.edit_description),
            placeholder = stringResource(R.string.form_description_placeholder),
            leadingIcon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Notes,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                )
            },
            testTag = "form_line_comment_${line.key}",
        )
    }
}

@Composable
private fun RemoveLineButton(key: String, onRemove: () -> Unit) {
    IconButton(
        onClick = onRemove,
        modifier = Modifier.testTag("form_line_remove_$key"),
    ) {
        Icon(
            Icons.Filled.Close,
            contentDescription = stringResource(R.string.action_delete),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Статья позиции: «категория › подкатегория» одним полем. В чеке встречаются товары из другой
 * статьи, поэтому поле открывает не только подкатегории текущей статьи, но и «Другая статья…»
 * (со списком статей и возвратом назад). Открывается сразу списком подкатегорий — это частый
 * случай; по умолчанию у строки статья операции.
 */
@Composable
private fun LineCategoryField(
    categoryId: String,
    options: List<CategoryOption>,
    subcategoryId: String,
    onMoved: (categoryId: String, subcategoryId: String) -> Unit,
    testTag: String,
    optionTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    // false — меню показывает подкатегории статьи pickerCategoryId, true — список всех статей.
    var browseAll by remember { mutableStateOf(false) }
    var pickerCategoryId by remember { mutableStateOf(categoryId) }

    val category = options.firstOrNull { it.id == categoryId }
    val subcategory = category?.subcategories?.firstOrNull { it.id == subcategoryId }
    val path = when {
        category == null -> ""
        subcategory == null -> category.name
        else -> stringResource(R.string.checkout_line_path, category.name, subcategory.name)
    }
    val picker = options.firstOrNull { it.id == pickerCategoryId }

    FormSelectField(
        value = path,
        label = stringResource(R.string.checkout_line_category),
        expanded = expanded,
        onExpandedChange = { isOpen ->
            expanded = isOpen
            // Каждое открытие начинается с подкатегорий своей статьи.
            if (isOpen) {
                browseAll = false
                pickerCategoryId = categoryId
            }
        },
        testTag = testTag,
        modifier = modifier,
    ) {
        if (browseAll) {
            // Назад к подкатегориям своей статьи: выбор статьи — промежуточный шаг, а не тупик.
            MenuHeaderItem(
                text = category?.name.orEmpty(),
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                testTag = "${optionTagPrefix}_back",
                onClick = {
                    browseAll = false
                    pickerCategoryId = categoryId
                },
                showChevron = false,
            )
            options.forEach { option ->
                val hasSubcategories = option.subcategories.isNotEmpty()
                DropdownMenuItem(
                    text = {
                        Text(
                            option.name,
                            style = AppType.body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = if (hasSubcategories) {
                        { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        // Статья без подкатегорий — сразу переносим позицию в неё.
                        if (hasSubcategories) {
                            pickerCategoryId = option.id
                            browseAll = false
                        } else {
                            expanded = false
                            onMoved(option.id, NO_SUBCATEGORY)
                        }
                    },
                    modifier = Modifier.testTag("${optionTagPrefix}_${option.id}"),
                )
            }
            return@FormSelectField
        }

        MenuHeaderItem(
            text = stringResource(R.string.checkout_line_other_category),
            icon = Icons.Filled.SwapHoriz,
            testTag = "${optionTagPrefix}_other",
            onClick = { browseAll = true },
        )
        val selectedSubcategoryId = if (pickerCategoryId == categoryId) subcategoryId else NO_SUBCATEGORY
        val subcategoryOptions = listOf(
            DropdownOption(NO_SUBCATEGORY, stringResource(R.string.checkout_subcategory_none)),
        ) + picker?.subcategories.orEmpty()
        subcategoryOptions.forEach { option ->
            val selected = option.id == selectedSubcategoryId
            DropdownMenuItem(
                text = {
                    Text(
                        option.name,
                        style = AppType.body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingIcon = if (selected) {
                    { Icon(Icons.Filled.Check, contentDescription = null) }
                } else {
                    null
                },
                onClick = {
                    expanded = false
                    onMoved(pickerCategoryId, option.id)
                },
                modifier = Modifier.testTag("${optionTagPrefix}_${option.id.ifEmpty { "none" }}"),
            )
        }
    }
}

/**
 * Плашка-переход в начало меню: «Другая статья…» и возврат к подкатегориям своей статьи.
 * Заливка и стрелка отличают её от обычных пунктов выбора — это переход в другой список,
 * а не значение, которое можно выбрать здесь.
 */
@Composable
private fun MenuHeaderItem(
    text: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    showChevron: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.secondaryContainer)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(R.dimen.space_lg),
                    vertical = dimensionResource(R.dimen.space_md),
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = colors.onSecondaryContainer)
            Spacer(Modifier.width(dimensionResource(R.dimen.space_md)))
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppType.bodyEmphasis,
                color = colors.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSecondaryContainer,
                )
            }
        }
    }
    AppDivider()
}
