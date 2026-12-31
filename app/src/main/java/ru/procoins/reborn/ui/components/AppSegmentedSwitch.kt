package ru.procoins.reborn.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/**
 * Переключатель одного из нескольких значений — M3 Expressive connected button group:
 * связанные ToggleButton с крайними скруглениями, один выбор, без иконок. Выбранная кнопка
 * заливается брендовым primaryContainer (D1').
 *
 * Используется видом операции в форме и вкладками раздела «Инвестиции».
 */
@Composable
fun <T> AppSegmentedSwitch(
    options: List<T>,
    selected: T,
    onSelected: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    testTag: (T) -> String? = { null },
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, option ->
            val tag = testTag(option)
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { onSelected(option) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                contentPadding = PaddingValues(
                    horizontal = dimensionResource(R.dimen.space_sm),
                ),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton }
                    .then(if (tag == null) Modifier else Modifier.testTag(tag)),
            ) {
                Text(
                    text = label(option),
                    style = AppType.bodyEmphasis,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
