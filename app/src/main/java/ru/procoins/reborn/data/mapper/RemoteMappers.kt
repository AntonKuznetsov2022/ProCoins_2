package ru.procoins.reborn.data.mapper

import org.json.JSONObject
import ru.procoins.reborn.data.local.entity.BudgetEntity
import ru.procoins.reborn.data.local.entity.CategoryEntity
import ru.procoins.reborn.data.local.entity.SubcategoryEntity
import ru.procoins.reborn.data.local.entity.TagEntity
import ru.procoins.reborn.data.local.entity.TagLinkEntity
import ru.procoins.reborn.data.local.entity.TransactionEntity

/** Перевод между серверным JSON и локальными сущностями. */
object RemoteMappers {

    fun transaction(o: JSONObject) = TransactionEntity(
        id = o.optString("ID"),
        type = o.optString("TYPE"),
        categoryId = o.optString("CATEGORY"),
        fromCategoryId = o.optString("FROMCATEGORY"),
        subcategoryId = o.optString("SUBCATEGORY"),
        value = o.optDouble("VALUE", 0.0),
        valueCurrency = o.optDouble("VALUE_CURRENCY", 0.0),
        currency = o.optString("CURRENCY").ifBlank { "RUB" },
        description = o.optString("DESCRIPTION"),
        status = o.optInt("STATUS", 1),
        period = o.optInt("PERIOD", 0),
        iteration = o.optString("ITERATION"),
        imageUri = o.optString("IMAGE_URI"),
        data = o.optString("DATA"),
        time = o.optString("TIME"),
        data2 = o.optString("DATA2"),
        child = o.optString("CHILD", "0"),
        idSplit = o.optString("ID_SPLIT", "0"),
        dataUp = o.optString("DATA_UP"),
        uid = o.optString("UID"),
    )

    fun category(o: JSONObject) = CategoryEntity(
        id = o.optString("ID"),
        type = o.optString("TYPE"),
        icon = o.optString("ICON"),
        value = o.optDouble("VALUE", 0.0),
        currency = o.optString("CURRENCY").ifBlank { "RUB" },
        status = o.optInt("STATUS", 1),
        name = o.optString("NAME"),
        color = o.optString("COLOR"),
        colorFalse = o.optString("COLOR_FALSE"),
        phone = o.optString("PHONE"),
        position = o.optInt("POSITION", 0),
        showInReport = o.optInt("SHOW_IN_REPORT", 1),
        subtype = o.optString("SUBTYPE"),
        valueLimit = o.optDouble("VALUE_LIMIT", 0.0),
        multicurrency = o.optString("MULTICURRENCY"),
        dataUp = o.optString("DATA_UP"),
        uid = o.optString("UID"),
    )

    fun subcategory(o: JSONObject) = SubcategoryEntity(
        id = o.optString("ID"),
        name = o.optString("NAME"),
        status = o.optInt("STATUS", 1),
        categoryId = o.optString("CATEGORY_ID"),
        position = o.optInt("POSITION", 0),
        dataUp = o.optString("DATA_UP"),
        uid = o.optString("UID"),
    )

    fun budget(o: JSONObject) = BudgetEntity(
        id = o.optString("ID"),
        categoryId = o.optString("ID_CATEGORY"),
        value = o.optDouble("VALUE", 0.0),
        date = o.optString("DATE"),
        status = o.optInt("STATUS", 1),
        dataUp = o.optString("DATA_UP"),
        uid = o.optString("UID"),
    )

    fun tag(o: JSONObject) = TagEntity(
        id = o.optString("ID"),
        name = o.optString("NAME"),
        status = o.optInt("STATUS", 1),
        dataUp = o.optString("DATA_UP"),
        uid = o.optString("UID"),
    )

    fun tagLink(o: JSONObject) = TagLinkEntity(
        id = o.optString("ID"),
        operationId = o.optString("ID_OPERATION"),
        tagId = o.optString("ID_TAG"),
        status = o.optInt("STATUS", 1),
        dataUp = o.optString("DATA_UP"),
        uid = o.optString("UID"),
    )

    fun transactionJson(e: TransactionEntity) = JSONObject()
        .put("ID", e.id)
        .put("UID", e.uid)
        .put("TYPE", e.type)
        .put("CATEGORY", e.categoryId)
        .put("FROMCATEGORY", e.fromCategoryId)
        .put("SUBCATEGORY", e.subcategoryId)
        .put("VALUE", e.value)
        .put("VALUE_CURRENCY", e.valueCurrency)
        .put("CURRENCY", e.currency)
        .put("DESCRIPTION", e.description)
        .put("STATUS", e.status)
        .put("PERIOD", e.period)
        .put("ITERATION", e.iteration)
        .put("IMAGE_URI", e.imageUri)
        .put("DATA", e.data)
        .put("TIME", e.time)
        .put("DATA2", e.data2)
        .put("CHILD", e.child)
        .put("ID_SPLIT", e.idSplit)
        .put("DATA_UP", e.dataUp)

    fun categoryJson(e: CategoryEntity) = JSONObject()
        .put("ID", e.id)
        .put("UID", e.uid)
        .put("TYPE", e.type)
        .put("ICON", e.icon)
        .put("VALUE", e.value)
        .put("CURRENCY", e.currency)
        .put("STATUS", e.status)
        .put("NAME", e.name)
        .put("COLOR", e.color)
        .put("COLOR_FALSE", e.colorFalse)
        .put("PHONE", e.phone)
        .put("POSITION", e.position)
        .put("SHOW_IN_REPORT", e.showInReport)
        .put("SUBTYPE", e.subtype)
        .put("VALUE_LIMIT", e.valueLimit)
        .put("MULTICURRENCY", e.multicurrency)
        .put("DATA_UP", e.dataUp)

    fun subcategoryJson(e: SubcategoryEntity) = JSONObject()
        .put("ID", e.id)
        .put("UID", e.uid)
        .put("NAME", e.name)
        .put("STATUS", e.status)
        .put("CATEGORY_ID", e.categoryId)
        .put("POSITION", e.position)
        .put("DATA_UP", e.dataUp)

    fun budgetJson(e: BudgetEntity) = JSONObject()
        .put("ID", e.id)
        .put("UID", e.uid)
        .put("ID_CATEGORY", e.categoryId)
        .put("VALUE", e.value)
        .put("DATE", e.date)
        .put("STATUS", e.status)
        .put("DATA_UP", e.dataUp)

    fun tagLinkJson(e: TagLinkEntity) = JSONObject()
        .put("ID", e.id)
        .put("UID", e.uid)
        .put("ID_OPERATION", e.operationId)
        .put("ID_TAG", e.tagId)
        .put("STATUS", e.status)
        .put("DATA_UP", e.dataUp)

    fun tagJson(e: TagEntity) = JSONObject()
        .put("ID", e.id)
        .put("UID", e.uid)
        .put("NAME", e.name)
        .put("STATUS", e.status)
        .put("DATA_UP", e.dataUp)
}
