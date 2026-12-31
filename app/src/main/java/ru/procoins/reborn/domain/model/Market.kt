package ru.procoins.reborn.domain.model

/** Тип бумаги из tb_security. Неизвестный тип не выбрасывает строку. */
enum class SecurityType {
    Stock,
    Fund,
    Bond,
    Index,
    Other;

    companion object {
        fun of(raw: String): SecurityType = when (raw.trim().lowercase()) {
            "stock" -> Stock
            "fund" -> Fund
            "bond" -> Bond
            "index" -> Index
            else -> Other
        }
    }
}

data class Security(
    val secid: String,
    val shortName: String,
    val secName: String,
    val type: SecurityType,
    val board: String,
    val instrId: String,
    val faceUnit: String,
    val bondType: String,
    val status: Int,
    val updated: String,
)

data class Quote(
    val secid: String,
    val type: SecurityType,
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

data class SecurityQuote(
    val security: Security,
    val quote: Quote?,
)
