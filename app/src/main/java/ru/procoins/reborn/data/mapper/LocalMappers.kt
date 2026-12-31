package ru.procoins.reborn.data.mapper

import ru.procoins.reborn.data.local.entity.AccountEntity
import ru.procoins.reborn.data.local.entity.BudgetEntity
import ru.procoins.reborn.data.local.entity.CategoryEntity
import ru.procoins.reborn.data.local.entity.IconEntity
import ru.procoins.reborn.data.local.entity.SubcategoryEntity
import ru.procoins.reborn.data.local.entity.TagEntity
import ru.procoins.reborn.data.local.entity.TransactionEntity
import ru.procoins.reborn.domain.model.Budget
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.IconScope
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.Transaction

/** Entity → domain. Наружу из `data/` сущности не выходят. */
fun TransactionEntity.toDomain(): Transaction = Transaction(
    id = id,
    rawType = type,
    categoryId = categoryId,
    accountId = fromCategoryId,
    subcategoryId = subcategoryId,
    amount = value,
    amountRub = valueCurrency,
    currency = currency,
    description = description,
    date = data,
    time = time,
    status = status,
    uid = uid,
    period = period,
    iteration = iteration,
    imageUri = imageUri,
    data2 = data2,
    child = child,
    idSplit = idSplit,
)

/** Domain → entity. Любая правка с клиента «грязная»: `data_up` пуст до успешного push. */
fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    type = rawType,
    categoryId = categoryId,
    fromCategoryId = accountId,
    subcategoryId = subcategoryId,
    value = amount,
    valueCurrency = amountRub,
    currency = currency,
    description = description,
    status = status,
    period = period,
    iteration = iteration,
    imageUri = imageUri,
    data = date,
    time = time,
    data2 = data2,
    child = child,
    idSplit = idSplit,
    dataUp = "",
    uid = uid,
)

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    rawType = type,
    color = color,
    currency = currency,
    icon = icon,
    subtype = subtype,
    value = value,
    valueLimit = valueLimit,
    showInReport = showInReport != 0,
    position = position,
    status = status,
)

/**
 * Счёт из tb_account в общую доменную модель справочников. `COLOR` больше нет — цвет
 * для счетов не используется; `ICON` — id записи tb_icon, а не старый токен листа ProCoins.
 * `TYPE` здесь — совместимость для расчётов и раздела «Учитывать в балансе».
 */
fun AccountEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    rawType = if (includeInBalance) "purse" else "purse_done",
    color = "",
    currency = currency,
    icon = iconId,
    subtype = kind,
    value = openingBalanceMinor / 100.0,
    valueLimit = 0.0,
    showInReport = showInReport,
    position = position,
    status = if (archived || deletedAt.isNotBlank()) 0 else 1,
)

fun IconEntity.toDomain(): LedgerIcon = LedgerIcon(
    id = id,
    code = code,
    iconName = iconName,
    style = IconStyle.of(style),
    labelRu = labelRu,
    scopes = scopes.split(',')
        .mapNotNull { IconScope.of(it) }
        .toSet(),
    logo = logo.takeIf { it.isNotBlank() },
    position = position,
    active = active,
)

fun SubcategoryEntity.toDomain(): Subcategory = Subcategory(
    id = id,
    name = name,
    categoryId = categoryId,
)

fun BudgetEntity.toDomain(): Budget = Budget(
    id = id,
    categoryId = categoryId,
    value = value,
    date = date,
    status = status,
)

fun TagEntity.toDomain(): Tag = Tag(
    id = id,
    name = name,
    status = status,
)
