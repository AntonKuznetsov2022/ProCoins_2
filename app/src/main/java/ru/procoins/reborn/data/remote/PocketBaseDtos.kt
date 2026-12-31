package ru.procoins.reborn.data.remote

data class RateDto(
    val name: String,
    val value: Double,
)

data class SecurityDto(
    val secid: String,
    val shortName: String,
    val secName: String,
    val type: String,
    val board: String,
    val instrId: String,
    val faceUnit: String,
    val bondType: String,
    val status: Int,
    val updated: String,
)

data class QuoteDto(
    val secid: String,
    val type: String,
    val value: Double,
    val change: Double,
    val changePct: Double,
    val last: Double,
    val marketPrice: Double,
    val accruedInt: Double,
    val currentValue: Double,
    val lastChangePrc: Double,
    val lastChange: Double,
    val updatedAt: String,
)

data class InvestmentDto(
    val id: String,
    val owner: String,
    val clientId: String,
    val type: String,
    val security: String,
    val account: String,
    val qty: Double,
    val price: Double,
    val value: Double,
    val data: String,
    val time: String,
    val status: Int,
    val updated: String,
)

data class AuthDto(
    val token: String,
    val recordId: String,
    val email: String?,
)

data class SubscriptionDto(
    val tier: String,
    val status: String,
    val paidUntil: String?,
)

data class IconDto(
    val id: String,
    val code: String,
    val iconName: String,
    val style: String,
    val labelRu: String,
    val scopes: List<String>,
    val logo: String?,
    val position: Int,
    val active: Boolean,
)

data class AccountDto(
    val id: String,
    val name: String,
    val kind: String,
    val currency: String,
    val openingBalanceMinor: Long,
    val position: Int,
    val archived: Boolean,
    val includeInBalance: Boolean,
    val showInReport: Boolean,
    val iconId: String,
    val version: Int,
    val owner: String,
    val deletedAt: String,
    /** Клиентский id записи tb_account; серверный id — поле id. */
    val clientId: String = "",
)

data class CategoryDto(
    val id: String,
    val name: String,
    val kind: String,
    val iconId: String,
    val position: Int,
    val archived: Boolean,
    val owner: String,
    val updated: String,
    /** Клиентский id записи tb_category; серверный id — поле id. */
    val clientId: String = "",
)
