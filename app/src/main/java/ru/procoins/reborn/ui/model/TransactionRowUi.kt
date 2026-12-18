package ru.procoins.reborn.ui.model

import androidx.compose.runtime.Immutable
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.LedgerMath
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind

/**
 * Строка списка операций: только то, что рисуется. Никаких Room-сущностей в UI.
 * `title == null` — описания нет, UI подставит каноническую строку.
 *
 * `children` — операции одной покупки, разнесённой по статьям (`ID_SPLIT`). У такой строки
 * `title` — категории её операций (названы один раз, а не в каждой строке), сумма — сумма детей,
 * `splitId` — группа для правки/удаления покупки целиком; `editable = false` — правят не строку,
 * а либо все позиции покупки в форме, либо одну позицию из раскрывашки списка.
 */
@Immutable
data class TransactionRowUi(
    val id: String,
    val title: String?,
    val subtitle: String,
    /** Сумма в валюте отображения (в списке и итогах дня — RUB). */
    val amount: Double,
    /** Валюта [amount]; для валютной операции сумма в валюте операции живёт в [operationAmount]. */
    val currency: String,
    val kind: TransactionKind,
    val categoryId: String,
    val categoryColor: String,
    /** Название категории: по нему выбирается иконка строки, если сервер не дал свою. */
    val categoryName: String? = null,
    /** Иконка категории с сервера (`tb_category.ICON`); пусто — иконку выбирает `categoryIcon`. */
    val categoryIcon: String = "",
    /** Правка поддерживается только для расходов, доходов и переводов (BRD-04 §2.2). */
    val editable: Boolean = true,
    /** Метки операции: выбранные один раз в форме, они стоят на каждой строке покупки. */
    val tags: List<String> = emptyList(),
    /** Дочерние операции покупки; пусто — обычная операция. */
    val children: List<TransactionRowUi> = emptyList(),
    /** Дата `yyyy-MM-dd`: шторка операции показывает её отдельной строкой. */
    val date: String = "",
    /** Комментарий операции (серверное `DESCRIPTION`). */
    val comment: String = "",
    /** Название счёта: в списке он скрыт, но шторке операции нужен. */
    val accountName: String? = null,
    /** Название подкатегории: в списке склеено с счётом, шторке нужен отдельный факт. */
    val subcategoryName: String? = null,
    /** `ID_SPLIT` покупки: по нему открывается форма со всеми её позициями. */
    val splitId: String? = null,
    /** Сумма в валюте операции для шторки (валюта счёта, в которой вводилась сумма). */
    val operationAmount: Double = amount,
    val operationCurrency: String = currency,
    /** Курс валюты операции к рублю на дату операции; `null` — сумму не от чего пересчитывать. */
    val exchangeRate: Double? = null,
    /** Сумма операции в рублях на дату операции. */
    val rubAmount: Double = amount,
) {
    /** Группа операций, а не одна операция. */
    val isSplit: Boolean get() = children.isNotEmpty()

    /** Сколько операций стоит за строкой: нужно и для счётчика, и для подписи группы. */
    val operationCount: Int get() = children.size.coerceAtLeast(1)
}

/**
 * Строка операции. `showAccount = false` — список операций: счёт списания не нужен, он одинаков
 * почти для всех строк месяца и только занимает вторую строку.
 */
fun Transaction.toRowUi(
    categories: Map<String, Category>,
    subcategories: Map<String, Subcategory>,
    displayCurrency: String,
    rates: Map<String, Double>,
    showAccount: Boolean = true,
    tags: List<String> = emptyList(),
): TransactionRowUi {
    val category = categories[categoryId]
    val subcategory = subcategories[subcategoryId]
    val account = categories[accountId]
    val amounts = LedgerMath.amounts(this, categories, displayCurrency, rates)

    return TransactionRowUi(
        id = id,
        title = description.takeIf { it.isNotBlank() } ?: category?.name,
        subtitle = buildList {
            if (subcategory != null) add(subcategory.name)
            if (showAccount && account != null) add(account.name)
        }.joinToString(SUBTITLE_SEPARATOR),
        amount = amounts.displayAmount,
        currency = amounts.displayCurrency,
        operationAmount = amounts.operationAmount,
        operationCurrency = amounts.operationCurrency,
        exchangeRate = amounts.exchangeRate,
        rubAmount = amounts.rubAmount,
        kind = kind,
        categoryId = categoryId,
        categoryColor = category?.color.orEmpty(),
        categoryName = category?.name,
        categoryIcon = category?.icon.orEmpty(),
        editable = kind.isEditable,
        tags = tags,
        date = date,
        comment = description,
        accountName = account?.name,
        subcategoryName = subcategory?.name,
    )
}

/**
 * Строка внутри покупки: подкатегория — основной текст, категория и описание позиции — серая
 * подпись. Сами статьи покупки называет её заголовок, поэтому категория здесь только
 * уточняется, а счёт списания не показывается совсем.
 */
fun Transaction.toSplitChildRowUi(
    categories: Map<String, Category>,
    subcategories: Map<String, Subcategory>,
    displayCurrency: String,
    rates: Map<String, Double>,
    tags: List<String> = emptyList(),
): TransactionRowUi {
    val category = categories[categoryId]
    val subcategory = subcategories[subcategoryId]
    val categoryName = category?.name.orEmpty()
    val detail = description.trim()
    val title = subcategory?.name?.takeIf { it.isNotBlank() }
        ?: detail.ifEmpty { categoryName }
    val amounts = LedgerMath.amounts(this, categories, displayCurrency, rates)

    return TransactionRowUi(
        id = id,
        title = title,
        subtitle = buildList {
            if (categoryName.isNotBlank() && categoryName != title) add(categoryName)
            if (detail.isNotEmpty() && detail != title) add(detail)
        }.joinToString(SUBTITLE_SEPARATOR),
        amount = amounts.displayAmount,
        currency = amounts.displayCurrency,
        operationAmount = amounts.operationAmount,
        operationCurrency = amounts.operationCurrency,
        exchangeRate = amounts.exchangeRate,
        rubAmount = amounts.rubAmount,
        kind = kind,
        categoryId = categoryId,
        categoryColor = category?.color.orEmpty(),
        categoryName = category?.name,
        categoryIcon = category?.icon.orEmpty(),
        editable = kind.isEditable,
        tags = tags,
        date = date,
        comment = description,
        accountName = categories[accountId]?.name,
        subcategoryName = subcategory?.name,
    )
}

private const val SUBTITLE_SEPARATOR = " · "

/** Правка поддерживается только для расходов, доходов и переводов (BRD-04 §2.2). */
private val TransactionKind.isEditable: Boolean
    get() = this == TransactionKind.Expense ||
        this == TransactionKind.Income ||
        this == TransactionKind.Transfer

/** Группа операций одного дня. */
@Immutable
data class DayGroupUi(
    val date: String,
    val income: Double,
    val expense: Double,
    val rows: List<TransactionRowUi>,
)

/** Срез расходов для карточки «структура». */
@Immutable
data class CategorySliceUi(
    val categoryId: String,
    val name: String?,
    val color: String,
    val amount: Double,
    val share: Float,
)
