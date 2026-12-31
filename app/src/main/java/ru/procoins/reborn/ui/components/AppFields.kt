package ru.procoins.reborn.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/**
 * Поле ввода и поле выбора — одна геометрия на всё приложение.
 *
 * Высота — `field_height`, скругление — `field_corner`, паддинг 12 по
 * горизонтали, текст 14/20, а подпись выносит НАД полем. M3 `OutlinedTextField` так не умеет:
 * его decoration box имеет минимальную высоту ~56dp, внутри плавает подпись — поле выглядит
 * заметно крупнее собственного текста. Поэтому поле собрано из `BasicTextField` и [AppFieldBox],
 * без decoration box: высоту задаёт `field_height`, а не M3.
 *
 * Подпись над полем — не `label` внутри рамки: так поле не растёт, когда в нём есть значение,
 * и стоит на одной линии с соседним полем в паре «счёт → статья».
 */

/** Подпись ошибки под полем: отступ [R.dimen.space_xs], текст — supporting/error. */
@Composable
fun AppFieldError(show: Boolean, @StringRes message: Int, modifier: Modifier = Modifier) {
    if (!show) return
    Column(modifier = modifier) {
        Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
        Text(
            text = stringResource(message),
            style = AppType.supporting,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** Подпись поля: overline 12/16, капс на рендере (`SectionHeader` живёт по тому же правилу). */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = AppType.fieldLabel,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * Рамка поля: заливка, hairline и горизонтальный паддинг. Внутри — `RowScope`, чтобы значение
 * занимало остаток ширины (`weight(1f)`), а иконки не толкали текст.
 *
 * [singleLine] = false разрешает полю расти по контенту: многострочный ввод (QR чека) не
 * обрезается фиксированной высотой.
 */
@Composable
fun AppFieldBox(
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    isError: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(dimensionResource(R.dimen.field_corner))
    val minHeight: Dp = dimensionResource(R.dimen.field_height)
    val borderColor = when {
        isError -> colors.error
        focused -> colors.primary
        else -> colors.outline
    }
    val heightModifier = if (singleLine) {
        Modifier.height(minHeight)
    } else {
        Modifier
            .heightIn(min = minHeight)
            .padding(vertical = dimensionResource(R.dimen.space_sm))
    }
    Row(
        modifier = modifier
            .then(heightModifier)
            .background(
                color = if (enabled) colors.surfaceContainerLow else colors.surfaceContainer,
                shape = shape,
            )
            .border(
                width = dimensionResource(R.dimen.field_border_width),
                color = borderColor,
                shape = shape,
            )
            .padding(horizontal = dimensionResource(R.dimen.field_padding_horizontal)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
        content = content,
    )
}

/**
 * Текстовое поле формы: подпись сверху, [AppFieldBox] под ней.
 *
 * [prefix] — знак валюты перед суммой; он стоит в той же строке, что и текст, поэтому сумма
 * начинается сразу после него, а не после фиксированного отступа.
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String?,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    prefix: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    textStyle: TextStyle = AppType.field,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    testTag: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val contentColor = if (enabled) colors.onSurface else colors.onSurfaceVariant
    val style = textStyle.copy(color = contentColor)

    // `BasicTextField(String)` на внешнюю замену текста сохраняет прежнюю Selection, а у поля,
    // которого касался только код, она нулевая. Значение живёт в [TextFieldValue], чтобы
    // внешняя замена не сбрасывала позицию каретки.
    var fieldValue by remember { mutableStateOf(TextFieldValue(value)) }
    if (value != fieldValue.text) {
        fieldValue = fieldValue.copy(text = value)
    }

    Column(modifier.fillMaxWidth()) {
        if (label != null) {
            FieldLabel(label)
            Spacer(Modifier.height(dimensionResource(R.dimen.field_label_gap)))
        }
        BasicTextField(
            value = fieldValue,
            onValueChange = { newValue ->
                val textChanged = newValue.text != fieldValue.text
                fieldValue = newValue
                if (textChanged) onValueChange(newValue.text)
            },
            modifier = (if (testTag == null) Modifier else Modifier.testTag(testTag)).fillMaxWidth(),
            enabled = enabled,
            readOnly = readOnly,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            cursorBrush = SolidColor(colors.primary),
            decorationBox = { innerTextField ->
                AppFieldBox(
                    focused = focused,
                    isError = isError,
                    enabled = enabled,
                    singleLine = singleLine,
                ) {
                    leadingIcon?.invoke()
                    if (prefix != null) {
                        Text(text = prefix, style = style, maxLines = 1)
                    }
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(
                                text = placeholder,
                                style = style,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                    trailingIcon?.invoke()
                }
            },
        )
    }
}

/**
 * Поле выбора значения: та же рамка [AppFieldBox], что у [AppTextField], но по нажатию
 * открывает нижнюю шторку [FormPickerSheet], а не выпадающий список. Подпись — над полем;
 * выбранный вариант подсвечивает шторка, своего меню у поля нет.
 */
@Composable
internal fun AppPickerField(
    value: String,
    label: String,
    title: String,
    options: List<FormPickerOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        FieldLabel(label)
        Spacer(Modifier.height(dimensionResource(R.dimen.field_label_gap)))
        AppFieldBox(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = { sheetOpen = true },
                )
                .let { if (testTag == null) it else it.testTag(testTag) },
            enabled = enabled,
        ) {
            Text(
                text = value,
                style = AppType.field,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (sheetOpen) {
        FormPickerSheet(
            title = title,
            options = options,
            selectedIds = setOf(selectedId),
            onSelect = { id ->
                sheetOpen = false
                onSelect(id)
            },
            onDismiss = { sheetOpen = false },
        )
    }
}

/**
 * Подпись поля формы «Пульс»: строчными, 12/16, приглушённая. Не капс: в согласованном
 * макете формы подписи «Дата», «Комментарий», «Сумма» читаются как обычный текст.
 */
@Composable
fun FormFieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AppType.supporting,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * Рамка поля формы «Пульс»: высота 52 dp, белая карточка (в тёмной — surfaceContainerLow),
 * контур outlineVariant и скругление 14. Внутри — [RowScope], чтобы значение занимало остаток
 * ширины, а иконки не толкали текст. Отдельная от [AppFieldBox] высота: обычные поля
 * приложения остаются 40, форма получает более воздушный ритм макета.
 */
@Composable
fun FormFieldBox(
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    isError: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(dimensionResource(R.dimen.field_corner))
    Row(
        modifier = modifier
            .height(dimensionResource(R.dimen.form_field_height))
            .background(appCardContainerColor(), shape)
            .border(
                width = dimensionResource(R.dimen.field_border_width),
                color = when {
                    isError -> colors.error
                    focused -> colors.primary
                    else -> colors.outlineVariant
                },
                shape = shape,
            )
            .padding(horizontal = dimensionResource(R.dimen.form_field_padding_horizontal)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
        content = content,
    )
}

/**
 * Поле выбора формы «Пульс»: иконка слева, значение и (если задана) подпись под ним.
 * Без подписи поле показывает только значение; справа стрелки нет — выбор открывается
 * нижней шторкой [FormPickerSheet] по нажатию на всё поле.
 */
@Composable
fun FormSelectField(
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    leadingIcon: (@Composable () -> Unit)? = null,
    testTag: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    FormFieldBox(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .let { if (testTag == null) it else it.testTag(testTag) },
    ) {
        leadingIcon?.invoke()
        Column(Modifier.weight(1f)) {
            if (value.isNotBlank()) {
                Text(
                    text = value,
                    style = AppType.field,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (label.isNotBlank()) {
                Text(
                    text = label,
                    style = AppType.supporting,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Текстовое поле формы «Пульс»: подпись сверху строчными, поле 52 с иконкой и placeholder.
 * Комментарий и подобные однострочные поля; сумма перевода рисуется отдельно, потому что
 * у неё курсор, валюта-префикс и свой кегль.
 */
@Composable
fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    leadingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    testTag: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth()) {
        FormFieldLabel(label)
        Spacer(Modifier.height(dimensionResource(R.dimen.field_label_gap)))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = (if (testTag == null) Modifier else Modifier.testTag(testTag)).fillMaxWidth(),
            textStyle = AppType.field.copy(color = colors.onSurface),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = true,
            interactionSource = interaction,
            cursorBrush = SolidColor(colors.primary),
            decorationBox = { innerTextField ->
                FormFieldBox(focused = focused) {
                    leadingIcon?.invoke()
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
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
                }
            },
        )
    }
}

/**
 * Поле пароля с глазком показа. Одинаково на входе и регистрации: тач-цель 48 в ширину
 * при иконке 20, подпись действия — на кликабельной области (ATF: SpeakableTextPresentCheck).
 */
@Composable
fun AppPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onVisibilityToggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null,
    toggleTestTag: String? = null,
) {
    val toggleLabel = stringResource(
        if (visible) R.string.login_hide_password else R.string.login_show_password
    )
    val toggleModifier = Modifier
        .fillMaxHeight()
        .width(dimensionResource(R.dimen.touch_target))
        .clickable(
            role = Role.Button,
            onClickLabel = toggleLabel,
            onClick = onVisibilityToggle,
        )
        .semantics { contentDescription = toggleLabel }
        .then(if (toggleTestTag == null) Modifier else Modifier.testTag(toggleTestTag))
    AppTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        enabled = enabled,
        visualTransformation = if (visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            Box(
                modifier = toggleModifier,
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(dimensionResource(R.dimen.icon_size_field)),
                )
            }
        },
        testTag = testTag,
    )
}
