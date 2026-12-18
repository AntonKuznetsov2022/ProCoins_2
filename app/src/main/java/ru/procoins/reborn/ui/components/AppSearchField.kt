package ru.procoins.reborn.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/**
 * Expressive-поиск: пилюля на тональной поверхности без рамки, лупа слева и пружинная
 * кнопка очистки справа.
 *
 * Анимация — из M3 `SearchBar`: на фокус контейнер подрастает и меняет тон, лупа
 * перекрашивается в `primary`, а кнопка очистки влетает пружиной. Спеки берутся из
 * `MaterialTheme.motionScheme` (тема — `MaterialExpressiveTheme`), поэтому длительности
 * не задаются руками.
 */
@Composable
fun AppSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val tagged = if (testTag == null) modifier else modifier.testTag(testTag)
    // Текст принадлежит полю: если кормить `BasicTextField` внешним `value` на каждый символ,
    // эхо из ViewModel приходит на кадр позже, каретка сбрасывается — текст переставляется
    // («sharing» → «harings»). Наружу значение по-прежнему уходит через onValueChange.
    var localValue by rememberSaveable { mutableStateOf(value) }

    val height by animateDpAsState(
        targetValue = if (focused) {
            dimensionResource(R.dimen.search_field_height_focused)
        } else {
            dimensionResource(R.dimen.search_field_height)
        },
        animationSpec = motion.defaultSpatialSpec(),
        label = "search_height",
    )
    val container by animateColorAsState(
        targetValue = if (focused) {
            colors.surfaceContainerHighest
        } else {
            colors.surfaceContainerHigh
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "search_container",
    )
    val iconTint by animateColorAsState(
        targetValue = if (focused) colors.primary else colors.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "search_icon",
    )

    BasicTextField(
        value = localValue,
        onValueChange = { text ->
            localValue = text
            onValueChange(text)
        },
        modifier = tagged.fillMaxWidth(),
        singleLine = true,
        textStyle = AppType.field.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        interactionSource = interaction,
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .background(color = container, shape = CircleShape)
                    .padding(
                        start = dimensionResource(R.dimen.space_md),
                        end = dimensionResource(R.dimen.space_xs),
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(dimensionResource(R.dimen.icon_size_small)),
                )
                Box(Modifier.weight(1f)) {
                    if (localValue.isEmpty()) {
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
                AnimatedVisibility(
                    visible = localValue.isNotEmpty(),
                    enter = scaleIn(
                        animationSpec = motion.defaultSpatialSpec(),
                        initialScale = 0.6f,
                    ) + fadeIn(animationSpec = motion.fastEffectsSpec()),
                    exit = scaleOut(
                        animationSpec = motion.fastEffectsSpec(),
                        targetScale = 0.6f,
                    ) + fadeOut(animationSpec = motion.fastEffectsSpec()),
                ) {
                    // Тач-цель 48 в ширину при поле 40–48 высотой — как у глаза в пароле.
                    Box(
                        modifier = Modifier
                            .width(dimensionResource(R.dimen.touch_target))
                            .height(dimensionResource(R.dimen.touch_target))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.action_clear),
                                onClick = {
                                    localValue = ""
                                    onValueChange("")
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                        )
                    }
                }
            }
        },
    )
}