package ru.procoins.reborn.ui.screens.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Receipt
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
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.components.FormPickerOption
import ru.procoins.reborn.ui.components.FormFieldLabel
import ru.procoins.reborn.ui.components.FormPickerSheet
import ru.procoins.reborn.ui.components.FormSelectField
import ru.procoins.reborn.ui.components.FormTextField
import ru.procoins.reborn.ui.components.categoryIcon
import ru.procoins.reborn.ui.format.sanitizeAmountInput
import ru.procoins.reborn.ui.theme.AppType

/** Строка без подкатегории: позиция сохраняется прямо в статье. */
internal const val NO_SUBCATEGORY = ""

/** Категория с её подкатегориями и иконкой: поле позиции показывает подкатегорию. */
internal data class CategoryOption(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val subcategories: List<DropdownOption>,
)

/**
 * Статьи строк с их подкатегориями для выбора статьи позиции: порядок статей сохраняется,
 * подкатегории идут в порядке справочника.
 */
internal fun lineCategoryOptions(
    categories: List<Category>,
    allSubcategories: List<Subcategory>,
    kind: TransactionKind = TransactionKind.Expense,
): List<CategoryOption> = categories.map { category ->
    val icon = categoryIcon(category.name, category.icon, "", kind)
    CategoryOption(
        id = category.id,
        name = category.name,
        icon = icon,
        subcategories = allSubcategories
            .filter { it.categoryId == category.id }
            .map { DropdownOption(it.id, it.name, icon) },
    )
}

/**
 * Одна позиция операции: комментарий позиции сверху, под ним строка «подкатегория — сумма».
 * Поля — те же белые поля формы «Пульс» ([FormSelectField]/[FormTextField]), что и в остальных
 * местах; удалить позицию можно кнопкой справа от подкатегории с суммой.
 */
@Composable
internal fun FormLineRow(
    line: FormLineUi,
    categoryOptions: List<CategoryOption>,
    categoryId: String,
    currency: String,
    showAmount: Boolean,
    canRemove: Boolean,
    allowCategoryChange: Boolean,
    onCommentChanged: (String) -> Unit,
    onMoved: (categoryId: String, subcategoryId: String) -> Unit,
    onAmountChanged: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
    ) {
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
        ) {
            LineCategoryField(
                categoryId = categoryId,
                options = categoryOptions,
                subcategoryId = line.subcategoryId,
                allowCategoryChange = allowCategoryChange,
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
                    onValueChange = { onAmountChanged(sanitizeAmountInput(it)) },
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
 * Подкатегория позиции: по умолчанию «Без подкатегории». В чеке встречаются товары из другой
 * категории, поэтому поле открывает не только подкатегории текущей категории, но и
 * «Другая категория…» (со списком категорий и возвратом назад). Открывается сразу списком
 * подкатегорий — это частый случай; категория по умолчанию наследуется от операции.
 */
@Composable
private fun LineCategoryField(
    categoryId: String,
    options: List<CategoryOption>,
    subcategoryId: String,
    allowCategoryChange: Boolean,
    onMoved: (categoryId: String, subcategoryId: String) -> Unit,
    testTag: String,
    optionTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    var browseAll by remember { mutableStateOf(false) }
    var pickerCategoryId by remember { mutableStateOf(categoryId) }

    val category = options.firstOrNull { it.id == categoryId }
    val subcategory = category?.subcategories?.firstOrNull { it.id == subcategoryId }
    // Поле позиции — только подкатегория: категория наследуется от операции и не показывается
    // предвыбранной; без подкатегории так и написано.
    val valueText = subcategory?.name ?: stringResource(R.string.checkout_subcategory_none)
    val picker = options.firstOrNull { it.id == pickerCategoryId }
    val selectedSubcategoryId = if (!browseAll && pickerCategoryId == categoryId) {
        subcategoryId
    } else {
        NO_SUBCATEGORY
    }
    val pickerOptions = if (browseAll) {
        buildList {
            add(
                FormPickerOption(
                    id = LINE_PICKER_BACK,
                    name = category?.name.orEmpty(),
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    testTag = "${optionTagPrefix}_back",
                ),
            )
            options.forEach { option ->
                add(
                    FormPickerOption(
                        id = option.id,
                        name = option.name,
                        icon = option.icon,
                        testTag = "${optionTagPrefix}_${option.id}",
                    ),
                )
            }
        }
    } else {
        buildList {
            if (allowCategoryChange) {
                add(
                    FormPickerOption(
                        id = LINE_PICKER_OTHER,
                        name = stringResource(R.string.checkout_line_other_category),
                        icon = Icons.Filled.SwapHoriz,
                        testTag = "${optionTagPrefix}_other",
                    ),
                )
            }
            val subcategoryOptions = listOf(
                DropdownOption(
                    id = NO_SUBCATEGORY,
                    name = stringResource(R.string.checkout_subcategory_none),
                    icon = picker?.icon ?: category?.icon ?: Icons.Outlined.Receipt,
                ),
            ) + picker?.subcategories.orEmpty()
            subcategoryOptions.forEach { option ->
                add(
                    FormPickerOption(
                        id = option.id,
                        name = option.name,
                        icon = option.icon,
                        testTag = optionTagPrefix + "_" + option.id.ifEmpty { "none" },
                    ),
                )
            }
        }
    }

    Column(modifier = modifier) {
        FormFieldLabel(stringResource(R.string.transaction_sheet_subcategory))
        Spacer(Modifier.height(dimensionResource(R.dimen.field_label_gap)))
        FormSelectField(
            value = valueText,
            onClick = {
                sheetOpen = true
                browseAll = false
                pickerCategoryId = categoryId
            },
            leadingIcon = {
                Icon(
                    imageVector = category?.icon ?: Icons.Outlined.Receipt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                )
            },
            testTag = testTag,
        )
    }
    if (sheetOpen) {
        FormPickerSheet(
            title = if (browseAll) {
                stringResource(R.string.transaction_sheet_category)
            } else {
                stringResource(R.string.transaction_sheet_subcategory)
            },
            options = pickerOptions,
            selectedIds = if (browseAll) setOf(categoryId) else setOf(selectedSubcategoryId),
            onSelect = { selected ->
                when {
                    selected == LINE_PICKER_BACK -> {
                        browseAll = false
                        pickerCategoryId = categoryId
                    }
                    selected == LINE_PICKER_OTHER -> browseAll = true
                    browseAll -> {
                        val option = options.firstOrNull { it.id == selected }
                        if (option?.subcategories?.isNotEmpty() == true) {
                            pickerCategoryId = selected
                            browseAll = false
                        } else {
                            sheetOpen = false
                            onMoved(selected, NO_SUBCATEGORY)
                        }
                    }
                    else -> {
                        sheetOpen = false
                        onMoved(pickerCategoryId, selected)
                    }
                }
            },
            onDismiss = { sheetOpen = false },
        )
    }
}

private const val LINE_PICKER_BACK = "__back__"
private const val LINE_PICKER_OTHER = "__other__"
