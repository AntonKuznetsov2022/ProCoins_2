package ru.procoins.reborn.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.usecase.cleanTagName
import ru.procoins.reborn.domain.usecase.matchesQuery
import ru.procoins.reborn.ui.theme.AppType

/**
 * Метки операции: мультивыбор в выпадающем списке. Меню не закрывается после выбора —
 * пользователь ставит несколько меток за один заход, как в оригинальном приложении.
 *
 * Поиск живёт в самом поле (`PrimaryEditable`), а не отдельной строкой в меню: меню — окно с
 * `FLAG_ALT_FOCUSABLE_IM`, и текстовое поле внутри него клавиатуру не поднимает
 * (`.cursor/notes/known-issues/ui-compose.md`). Ввод фильтрует список и он же служит созданием,
 * если введённого имени ещё нет (метка пишется в Room сразу и уйдёт на сервер при синхронизации).
 *
 * Фокус и IME поднимает сам `menuAnchor(PrimaryEditable)` — отдельный `LaunchedEffect` /
 * `keyboardController.show()` не нужны и только откладывают клавиатуру на кадр после сборки меню.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagPickerField(
    tags: List<Tag>,
    selectedTagIds: Set<String>,
    onToggle: (String) -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние меню живёт только на экране: после поворота список открывается заново без
    // застрявшего поискового запроса.
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val noneLabel = stringResource(R.string.edit_tags_none)
    val searchHint = stringResource(R.string.edit_tags_search)
    // Фильтр + склейка строк — на каждой рекомпозиции (ввод в поиске), поэтому в remember.
    val selectedNames = remember(tags, selectedTagIds) {
        tags.filter { it.id in selectedTagIds }.joinToString(TAG_SEPARATOR) { it.name }
    }
    // Поиск по списку: регистр и «ё/е» не важны, пустой запрос показывает все метки.
    val visibleTags = remember(tags, query) { tags.filter { it.matchesQuery(query) } }
    val newTagName = remember(query, tags) {
        cleanTagName(query)?.takeIf { name -> tags.none { it.name.equals(name, ignoreCase = true) } }
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    // Закрытие меню (тап снаружи, Back, сворачивание якоря) должно снять фокус с поля
    // поиска: иначе IME и курсор остаются после выбора меток.
    val closeMenu: () -> Unit = {
        expanded = false
        query = ""
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // Свёрнутое поле показывает выбор, раскрытое — поисковый запрос.
    val fieldValue = if (expanded) query else selectedNames
    val placeholder = if (expanded) searchHint else noneLabel

    Column(modifier.fillMaxWidth()) {
        FormFieldLabel(stringResource(R.string.edit_tags))
        Spacer(Modifier.height(dimensionResource(R.dimen.field_label_gap)))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { isOpen -> if (isOpen) expanded = true else closeMenu() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            BasicTextField(
                value = fieldValue,
                onValueChange = { text ->
                    expanded = true
                    query = text
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                    .testTag("field_tags"),
                singleLine = true,
                textStyle = AppType.field.copy(color = colors.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                // Enter подтверждает создание: не нужно тянуться к пункту меню.
                // Без нового имени — просто закрываем поиск (фокус + IME).
                keyboardActions = KeyboardActions(onDone = {
                    val name = newTagName
                    if (name != null) {
                        onCreate(name)
                        query = ""
                    } else {
                        closeMenu()
                    }
                }),
                interactionSource = interaction,
                cursorBrush = SolidColor(colors.primary),
                decorationBox = { innerTextField ->
                    FormFieldBox(focused = expanded || focused) {
                        Icon(
                            imageVector = Icons.Outlined.Sell,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                        )
                        Box(Modifier.weight(1f)) {
                            if (fieldValue.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = AppType.field,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                        )
                    }
                },
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = closeMenu,
                matchAnchorWidth = false,
            ) {
                if (newTagName != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.edit_tags_create, newTagName),
                                style = AppType.body,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onClick = {
                            onCreate(newTagName)
                            query = ""
                        },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        modifier = Modifier.testTag("tag_create"),
                    )
                }
                if (visibleTags.isEmpty() && newTagName == null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.edit_tags_no_matches),
                                style = AppType.body,
                            )
                        },
                        onClick = {},
                        enabled = false,
                    )
                }
                visibleTags.forEach { tag ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                tag.name,
                                style = AppType.body,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onClick = { onToggle(tag.id) },
                        leadingIcon = {
                            Checkbox(checked = tag.id in selectedTagIds, onCheckedChange = null)
                        },
                        modifier = Modifier.testTag("tag_option_${tag.id}"),
                    )
                }
            }
        }
    }
}

/** Разделитель выбранных меток в поле. */
private const val TAG_SEPARATOR = ", "
