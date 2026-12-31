package ru.procoins.reborn.data.remote

import org.json.JSONObject

/** Разбор ответов PocketBase. Ошибки формата летят наверх и превращаются в ApiResult. */
object PocketBaseJson {

    fun items(page: JSONObject): List<JSONObject> {
        val array = page.optJSONArray("items")
            ?: throw IllegalArgumentException("В ответе нет items")
        return array.optObjects()
    }

    fun rate(json: JSONObject): RateDto? {
        val name = json.optString("NAME").trim()
        val value = json.optDouble("VALUE", Double.NaN)
        if (name.isEmpty() || !value.isFinite() || value <= 0.0) return null
        return RateDto(name = name, value = value)
    }

    fun security(json: JSONObject): SecurityDto {
        val secid = json.optString("SECID").trim()
        require(secid.isNotEmpty()) { "У бумаги нет SECID" }
        return SecurityDto(
            secid = secid,
            shortName = json.optString("SHORTNAME"),
            secName = json.optString("SECNAME"),
            type = json.optString("TYPE"),
            board = json.optString("BOARD"),
            instrId = json.optString("INSTRID"),
            faceUnit = json.optString("FACEUNIT"),
            bondType = json.optString("BOND_TYPE"),
            status = json.optInt("STATUS", 0),
            updated = json.optString("updated"),
        )
    }

    fun quote(json: JSONObject): QuoteDto {
        val secid = json.optString("SECID").trim()
        require(secid.isNotEmpty()) { "У котировки нет SECID" }
        return QuoteDto(
            secid = secid,
            type = json.optString("TYPE"),
            value = number(json, "VALUE"),
            change = number(json, "CHANGE"),
            changePct = number(json, "CHANGE_PCT"),
            last = number(json, "LAST"),
            marketPrice = number(json, "MARKETPRICE"),
            accruedInt = number(json, "ACCRUEDINT"),
            currentValue = number(json, "CURRENTVALUE"),
            lastChangePrc = number(json, "LASTCHANGEPRC"),
            lastChange = number(json, "LASTCHANGE"),
            updatedAt = json.optString("UPDATE_AT"),
        )
    }

    fun investment(json: JSONObject): InvestmentDto {
        val id = json.optString("id").trim()
        val clientId = json.optString("client_id").trim()
        require(id.isNotEmpty()) { "У инвестиции нет серверного id" }
        require(clientId.isNotEmpty()) { "У инвестиции нет client_id" }
        return InvestmentDto(
            id = id,
            owner = json.optString("owner"),
            clientId = clientId,
            type = json.optString("TYPE"),
            security = json.optString("SECURITY"),
            account = json.optString("ACCOUNT"),
            qty = number(json, "QTY"),
            price = number(json, "PRICE"),
            value = number(json, "VALUE"),
            data = json.optString("DATA"),
            time = json.optString("TIME"),
            status = json.optInt("STATUS", 1),
            updated = json.optString("updated"),
        )
    }

    fun auth(json: JSONObject): AuthDto {
        val token = json.optString("token").trim()
        val record = json.optJSONObject("record") ?: throw IllegalArgumentException("Нет record")
        val id = record.optString("id").trim()
        require(token.isNotEmpty()) { "Нет токена" }
        require(id.isNotEmpty()) { "Нет id пользователя" }
        return AuthDto(token = token, recordId = id, email = record.optString("email").takeIf { it.isNotBlank() })
    }

    fun icon(json: JSONObject): IconDto {
        val id = json.optString("id").trim()
        val iconName = json.optString("ICON_NAME").trim()
        require(id.isNotEmpty()) { "У иконки нет id" }
        require(iconName.isNotEmpty()) { "У иконки нет ICON_NAME" }
        return IconDto(
            id = id,
            code = json.optString("CODE").trim(),
            iconName = iconName,
            style = json.optString("STYLE").trim(),
            labelRu = json.optString("LABEL_RU").trim(),
            scopes = strings(json, "SCOPES"),
            logo = json.optString("LOGO").trim().takeIf { it.isNotEmpty() },
            position = json.optInt("POSITION", 0),
            active = json.optBoolean("ACTIVE", false),
        )
    }

    fun account(json: JSONObject): AccountDto {
        val id = json.optString("id").trim()
        require(id.isNotEmpty()) { "У счёта нет id" }
        return AccountDto(
            id = id,
            name = json.optString("NAME").trim(),
            kind = json.optString("KIND").trim(),
            currency = json.optString("CURRENCY").trim(),
            openingBalanceMinor = json.optLong("OPENING_BALANCE_MINOR", 0L),
            position = json.optInt("POSITION", 0),
            archived = json.optBoolean("ARCHIVED", false),
            includeInBalance = json.optBoolean("INCLUDE_IN_BALANCE", true),
            showInReport = json.optBoolean("SHOW_IN_REPORT", true),
            iconId = json.optString("ICON").trim(),
            version = json.optInt("version", 1),
            owner = json.optString("owner").trim(),
            deletedAt = json.optString("deleted_at").trim(),
            clientId = json.optString("client_id").trim(),
        )
    }

    fun category(json: JSONObject): CategoryDto {
        val id = json.optString("id").trim()
        require(id.isNotEmpty()) { "У статьи нет id" }
        return CategoryDto(
            id = id,
            name = json.optString("NAME").trim(),
            kind = json.optString("KIND").trim(),
            iconId = json.optString("ICON").trim(),
            position = json.optInt("POSITION", 0),
            archived = json.optBoolean("ARCHIVED", false),
            owner = json.optString("owner").trim(),
            updated = json.optString("updated").trim(),
            clientId = json.optString("client_id").trim(),
        )
    }

    fun subscription(json: JSONObject): SubscriptionDto {
        val tier = json.optString("tier").trim()
        val status = json.optString("status").trim()
        require(tier.isNotEmpty()) { "У подписки нет tier" }
        require(status.isNotEmpty()) { "У подписки нет status" }
        return SubscriptionDto(
            tier = tier,
            status = status,
            paidUntil = json.optString("paid_until").trim().takeIf { it.isNotEmpty() },
        )
    }

    /** Коды ошибок PocketBase по полям: текст ответа в UI и логи не попадает. */
    fun errorCodes(text: String): Map<String, String> {
        val body = try {
            JSONObject(text)
        } catch (_: org.json.JSONException) {
            return emptyMap()
        }
        val data = body.optJSONObject("data") ?: return emptyMap()
        return buildMap {
            data.keys().forEach { field ->
                val detail = data.optJSONObject(field) ?: return@forEach
                val code = detail.optString("code").trim()
                if (code.isNotEmpty()) put(field, code)
            }
        }
    }

    private fun number(json: JSONObject, key: String): Double =
        json.optDouble(key, 0.0).let { if (it.isFinite()) it else 0.0 }

    private fun strings(json: JSONObject, key: String): List<String> {
        val array = json.optJSONArray(key) ?: return emptyList()
        return (0 until array.length())
            .mapNotNull { index -> array.optString(index).trim().takeIf { it.isNotEmpty() } }
    }
}
