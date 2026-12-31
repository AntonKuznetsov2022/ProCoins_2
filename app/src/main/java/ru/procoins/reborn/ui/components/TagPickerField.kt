package ru.procoins.reborn.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.usecase.cleanTagName
import ru.procoins.reborn.domain.usecase.matchesQuery
import ru.procoins.reborn.ui.theme.AppType

/**
 * Метки операции: поле-триггер с выбранными чипами открывает нижнюю шторку со списком.
 * В шторке — поиск, создание новой метки и строки «иконка + название»; выбранные метки
 * подсвечены цветом. Мультивыбор: шторка остаётся открытой, пока пользователь отмечает метки.
 */
@Composable
fun TagPickerField(
    tags: List<Tag>,
    selectedTagIds: Set<String>,
    onToggle: (String) -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val noneLabel = stringResource(R.string.edit_tags_none)
    val searchHint = stringResource(R.string.edit_tags_search)
    val colors = MaterialTheme.colorScheme
    val selectedTags = remember(tags, selectedTagIds) {
        tags.filter { it.id in selectedTagIds }
    }
    val visibleTags = remember(tags, query) { tags.filter { it.matchesQuery(query) } }
    val newTagName = remember(query, tags) {
        cleanTagName(query)?.takeIf { name -> tags.none { it.name.equals(name, ignoreCase = true) } }
    }

    Column(modifier.fillMaxWidth()) {
        FormFieldLabel(stringResource(R.string.edit_tags))
        Spacer(Modifier.height(dimensionResource(R.dimen.field_label_gap)))
        FormFieldBox(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { sheetOpen = true }
                .testTag("field_tags"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Sell,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
            )
            if (selectedTags.isEmpty()) {
                Text(
                    text = noneLabel,
                    style = AppType.field,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
                ) {
                    selectedTags.forEach { tag ->
                        AppTagChip(
                            text = tag.name,
                            onRemove = { onToggle(tag.id) },
                            removeLabel = stringResource(R.string.tag_remove, tag.name),
                        )
                    }
                }
            }
        }
    }

    if (sheetOpen) {
        FormPickerSheet(
            title = stringResource(R.string.edit_tags),
            options = visibleTags.map { tag ->
                FormPickerOption(
                    id = tag.id,
                    name = tag.name,
                    icon = Icons.Outlined.Sell,
                    testTag = "tag_option_${tag.id}",
                )
            },
            selectedIds = selectedTagIds,
            onSelect = onToggle,
            onDismiss = {
                sheetOpen = false
                query = ""
            },
            header = {
                Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm))) {
                    AppSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = searchHint,
                        testTag = "tag_search",
                    )
                    if (newTagName != null) {
                        FormPickerRow(
                            option = FormPickerOption(
                                id = "__create__",
                                name = stringResource(R.string.edit_tags_create, newTagName),
                                icon = Icons.Filled.Add,
                                testTag = "tag_create",
                            ),
                            selected = false,
                            onClick = { onCreate(newTagName) },
                        )
                    }
                }
            },
        )
    }
}
