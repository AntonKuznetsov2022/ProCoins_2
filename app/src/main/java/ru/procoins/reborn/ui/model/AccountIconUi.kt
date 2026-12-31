package ru.procoins.reborn.ui.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.domain.model.LedgerIcon

/**
 * Иконка счёта для отрисовки: Material-иконка по [iconName] в стиле [style] или логотип банка
 * [logo]. Логотип — уже декодированная картинка из локального кэша; ошибка загрузки оставляет
 * `logo = null`, и тогда рисуется Material-иконка.
 */
@Immutable
data class AccountIconUi(
    val id: String,
    val iconName: String,
    val style: IconStyle,
    val labelRu: String,
    val logo: ImageBitmap? = null,
)

/** Запись tb_icon как иконка интерфейса; логотип уже декодирован в UI-слое. */
internal fun LedgerIcon.toAccountIconUi(logo: ImageBitmap? = null): AccountIconUi = AccountIconUi(
    id = id,
    iconName = iconName,
    style = style,
    labelRu = labelRu,
    logo = logo,
)
