package ru.procoins.reborn.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.model.AccountIconUi
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.House
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.House
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.RequestQuote
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.House
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.sharp.AccountBalanceWallet
import androidx.compose.material.icons.sharp.AccountBalance
import androidx.compose.material.icons.sharp.CreditCard
import androidx.compose.material.icons.sharp.Payments
import androidx.compose.material.icons.sharp.Savings
import androidx.compose.material.icons.automirrored.sharp.ShowChart
import androidx.compose.material.icons.sharp.House
import androidx.compose.material.icons.sharp.DirectionsCar
import androidx.compose.material.icons.sharp.Diamond
import androidx.compose.material.icons.sharp.BusinessCenter
import androidx.compose.material.icons.sharp.RequestQuote
import androidx.compose.material.icons.sharp.MoreHoriz
import androidx.compose.material.icons.twotone.AccountBalanceWallet
import androidx.compose.material.icons.twotone.AccountBalance
import androidx.compose.material.icons.twotone.CreditCard
import androidx.compose.material.icons.twotone.Payments
import androidx.compose.material.icons.twotone.Savings
import androidx.compose.material.icons.automirrored.twotone.ShowChart
import androidx.compose.material.icons.twotone.House
import androidx.compose.material.icons.twotone.DirectionsCar
import androidx.compose.material.icons.twotone.Diamond
import androidx.compose.material.icons.twotone.BusinessCenter
import androidx.compose.material.icons.twotone.RequestQuote
import androidx.compose.material.icons.twotone.MoreHoriz

/**
 * Material-иконка счёта из справочника tb_icon по ICON_NAME и STYLE. Неизвестное имя — null,
 * чтобы экран мог взять запасную иконку по названию счёта. Логотипы банков сюда не попадают:
 * для них UI рисует картинку из кэша.
 */
fun accountIconVector(iconName: String, style: IconStyle): ImageVector? = when (style) {
    IconStyle.Filled -> filled(iconName)
    IconStyle.Outlined -> outlined(iconName)
    IconStyle.Rounded -> rounded(iconName)
    IconStyle.Sharp -> sharp(iconName)
    IconStyle.TwoTone -> twotone(iconName)
}

private fun filled(name: String): ImageVector? = when (name) {
    "AccountBalanceWallet" -> Icons.Filled.AccountBalanceWallet
    "AccountBalance" -> Icons.Filled.AccountBalance
    "CreditCard" -> Icons.Filled.CreditCard
    "Payments" -> Icons.Filled.Payments
    "Savings" -> Icons.Filled.Savings
    "ShowChart" -> Icons.AutoMirrored.Filled.ShowChart
    "House" -> Icons.Filled.House
    "DirectionsCar" -> Icons.Filled.DirectionsCar
    "Diamond" -> Icons.Filled.Diamond
    "BusinessCenter" -> Icons.Filled.BusinessCenter
    "RequestQuote" -> Icons.Filled.RequestQuote
    "MoreHoriz" -> Icons.Filled.MoreHoriz
    else -> null
}

private fun outlined(name: String): ImageVector? = when (name) {
    "AccountBalanceWallet" -> Icons.Outlined.AccountBalanceWallet
    "AccountBalance" -> Icons.Outlined.AccountBalance
    "CreditCard" -> Icons.Outlined.CreditCard
    "Payments" -> Icons.Outlined.Payments
    "Savings" -> Icons.Outlined.Savings
    "ShowChart" -> Icons.AutoMirrored.Outlined.ShowChart
    "House" -> Icons.Outlined.House
    "DirectionsCar" -> Icons.Outlined.DirectionsCar
    "Diamond" -> Icons.Outlined.Diamond
    "BusinessCenter" -> Icons.Outlined.BusinessCenter
    "RequestQuote" -> Icons.Outlined.RequestQuote
    "MoreHoriz" -> Icons.Outlined.MoreHoriz
    else -> null
}

private fun rounded(name: String): ImageVector? = when (name) {
    "AccountBalanceWallet" -> Icons.Rounded.AccountBalanceWallet
    "AccountBalance" -> Icons.Rounded.AccountBalance
    "CreditCard" -> Icons.Rounded.CreditCard
    "Payments" -> Icons.Rounded.Payments
    "Savings" -> Icons.Rounded.Savings
    "ShowChart" -> Icons.AutoMirrored.Rounded.ShowChart
    "House" -> Icons.Rounded.House
    "DirectionsCar" -> Icons.Rounded.DirectionsCar
    "Diamond" -> Icons.Rounded.Diamond
    "BusinessCenter" -> Icons.Rounded.BusinessCenter
    "RequestQuote" -> Icons.Rounded.RequestQuote
    "MoreHoriz" -> Icons.Rounded.MoreHoriz
    else -> null
}

private fun sharp(name: String): ImageVector? = when (name) {
    "AccountBalanceWallet" -> Icons.Sharp.AccountBalanceWallet
    "AccountBalance" -> Icons.Sharp.AccountBalance
    "CreditCard" -> Icons.Sharp.CreditCard
    "Payments" -> Icons.Sharp.Payments
    "Savings" -> Icons.Sharp.Savings
    "ShowChart" -> Icons.AutoMirrored.Sharp.ShowChart
    "House" -> Icons.Sharp.House
    "DirectionsCar" -> Icons.Sharp.DirectionsCar
    "Diamond" -> Icons.Sharp.Diamond
    "BusinessCenter" -> Icons.Sharp.BusinessCenter
    "RequestQuote" -> Icons.Sharp.RequestQuote
    "MoreHoriz" -> Icons.Sharp.MoreHoriz
    else -> null
}

private fun twotone(name: String): ImageVector? = when (name) {
    "AccountBalanceWallet" -> Icons.TwoTone.AccountBalanceWallet
    "AccountBalance" -> Icons.TwoTone.AccountBalance
    "CreditCard" -> Icons.TwoTone.CreditCard
    "Payments" -> Icons.TwoTone.Payments
    "Savings" -> Icons.TwoTone.Savings
    "ShowChart" -> Icons.AutoMirrored.TwoTone.ShowChart
    "House" -> Icons.TwoTone.House
    "DirectionsCar" -> Icons.TwoTone.DirectionsCar
    "Diamond" -> Icons.TwoTone.Diamond
    "BusinessCenter" -> Icons.TwoTone.BusinessCenter
    "RequestQuote" -> Icons.TwoTone.RequestQuote
    "MoreHoriz" -> Icons.TwoTone.MoreHoriz
    else -> null
}
/** Material-иконка счёта или запасная по названию, если справочник её не знает. */
fun accountIconVectorOrFallback(icon: AccountIconUi?, name: String): ImageVector =
    icon?.let { accountIconVector(it.iconName, it.style) }
        ?: categoryIcon(name, "", "", TransactionKind.Debt)

/**
 * Иконка статьи: явная иконка из tb_icon (id из tb_category.ICON) важнее правил по названию;
 * у старых статей без id в справочнике остаётся прежний выбор по названию и коду.
 */
fun categoryIconVector(
    icon: AccountIconUi?,
    code: String,
    name: String,
    kind: TransactionKind,
): ImageVector = icon?.let { accountIconVector(it.iconName, it.style) }
    ?: categoryIcon(name, code, "", kind)
