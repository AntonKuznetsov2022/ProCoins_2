package ru.procoins.reborn.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.CurrencyRuble
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.ui.graphics.vector.ImageVector

/** Иконка валюты для нижней шторки выбора: рубль, доллар, евро, запасная — обмен валют. */
internal fun currencyIcon(currency: String): ImageVector = when (currency.uppercase()) {
    "RUB" -> Icons.Outlined.CurrencyRuble
    "USD" -> Icons.Outlined.AttachMoney
    "EUR" -> Icons.Outlined.Euro
    else -> Icons.Outlined.CurrencyExchange
}
