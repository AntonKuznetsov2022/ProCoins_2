package ru.procoins.reborn.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme

/**
 * Единый каркас всех экранов с кодом: замок, заголовок, подсказка, точки, строка ошибки,
 * клавиатура и нижний слот. Экран блокировки и создание кода отличаются только текстами,
 * метками для тестов и содержимым слотов — раскладка живёт здесь.
 *
 * Слоты подсказки и футера зарезервированы по высоте всегда: показ/скрытие кнопки, спиннера
 * или подсказки не сдвигает точки и клавиатуру — при создании, вводе и ожидании входа
 * экран остаётся на месте.
 *
 * `unlocking` — вход уже разрешён (код или отпечаток): точки вспыхивают цветом ввода,
 * перекрашиваются в success, сходятся в одну, и на её месте появляется индикатор загрузки,
 * пока экран готовит данные. Подписи нет.
 *
 * `rejected` — введён неверный код: заполненные точки подсвечиваются error и плавно
 * сбрасываются в пустой формат ввода; ввод на это время блокирует вызывающий.
 *
 * Системные отступы (`safeDrawingPadding`) навешивает вызывающий: у создания кода над клавиатурой
 * ещё есть кнопка «назад», которая должна стоять в тех же инсетах.
 */
@Composable
fun PinScreenLayout(
    title: String,
    entered: Int,
    total: Int,
    error: String,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    /** Подсказка под заголовком; у создания кода её нет. */
    subtitle: String = "",
    dotsTag: String = "lock_pin_dots",
    errorTag: String = "lock_error",
    keypadPrefix: String = "lock",
    keypadEnabled: Boolean = true,
    unlocking: Boolean = false,
    rejected: Boolean = false,
    titleTag: String? = null,
    leftSlot: (@Composable () -> Unit)? = null,
    footer: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(dimensionResource(R.dimen.screen_padding_horizontal)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = dimensionResource(R.dimen.lock_max_width)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(dimensionResource(R.dimen.lock_hero_icon_size)),
            )
            Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
            Text(
                text = title,
                style = AppType.amountEmphasis,
                modifier = titleTag?.let { Modifier.testTag(it) } ?: Modifier,
            )
            Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
            // Высота слота подсказки постоянна: пустая подсказка не двигает точки и клавиатуру.
            Box(
                modifier = Modifier.height(dimensionResource(R.dimen.space_lg)),
                contentAlignment = Alignment.Center,
            ) {
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(dimensionResource(R.dimen.space_xl)))
            Box(
                // Высота фиксирована под индикатор загрузки: при смене состояния раскладка не прыгает.
                modifier = Modifier.height(dimensionResource(R.dimen.progress_indicator_size)),
                contentAlignment = Alignment.Center,
            ) {
                if (unlocking) {
                    UnlockProgress(total = total, modifier = Modifier.testTag(dotsTag))
                } else {
                    PinDots(
                        filled = entered,
                        total = total,
                        tag = dotsTag,
                        rejected = rejected,
                    )
                }
            }
            Spacer(Modifier.height(dimensionResource(R.dimen.space_md)))
            // Место под строку ошибки резервируется всегда, а сам текст появляется только при
            // ошибке: пустой Text попадал в семантику и давал ATF-находку «нет читаемой подписи».
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dimensionResource(R.dimen.space_xl)),
                contentAlignment = Alignment.Center,
            ) {
                if (error.isNotEmpty()) {
                    Text(
                        text = error,
                        style = AppType.supporting,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(errorTag),
                    )
                }
            }

            Spacer(Modifier.height(dimensionResource(R.dimen.space_sm)))
            PinKeypad(
                onDigit = onDigit,
                onBackspace = onBackspace,
                enabled = keypadEnabled,
                leftSlot = leftSlot,
                tagPrefix = keypadPrefix,
            )

            Spacer(Modifier.height(dimensionResource(R.dimen.space_lg)))
            // Фиксированный слот футера: кнопка/спиннер/пусто не меняют высоту раскладки.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dimensionResource(R.dimen.button_height)),
                contentAlignment = Alignment.Center,
            ) {
                footer()
            }
        }
    }
}

@Preview(name = "Pin screen · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Pin screen · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PinScreenLayoutPreview() {
    ProCoinsTheme {
        PinScreenLayout(
            title = "Введите код",
            subtitle = "Код доступа к приложению",
            entered = 2,
            total = 4,
            error = "Неверный код. Осталось 2 попытки",
            onDigit = {},
            onBackspace = {},
        )
    }
}