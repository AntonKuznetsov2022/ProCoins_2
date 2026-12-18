package ru.procoins.reborn.ui.model

import androidx.compose.runtime.Immutable
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.LedgerMath
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Transaction

/** Готовые строки месяца: группы по дням и число операций, попавших в список. */
@Immutable
data class TransactionsRowsUi(
    val groups: List<DayGroupUi>,
    val count: Int,
)

/**
 * Собирает список операций месяца: фильтр по поиску, группы по дням и покупки, разнесённые
 * по статьям.
 *
 * Покупка (`ID_SPLIT`, его проставляет `SaveCheckoutUseCase` и оригинальное приложение для кассы)
 * показывается одной строкой с дочерними операциями. Заголовок покупки — её категории: они
 * называются один раз, а не в каждой статье. Группа из одной операции остаётся обычной
 * строкой — одиночная покупка ничем не отличается от операции, а после правки даты или удаления
 * части строк покупка перестаёт «врать» счётчиком.
 *
 * Поиск показывать покупку целиком: если совпала хотя бы одна её строка, в список попадают все
 * строки покупки (по всем дням, если строки разъехались). Иначе сумма в строке покупки не
 * совпадала бы с раскрытием. Итоги дня считаются по показанным операциям, поэтому заголовок дня
 * сходится с видимыми строками.
 */
fun List<Transaction>.toMonthRows(
    categories: Map<String, Category>,
    subcategories: Map<String, Subcategory>,
    displayCurrency: String,
    rates: Map<String, Double>,
    query: String,
    tags: Map<String, List<String>> = emptyMap(),
): TransactionsRowsUi {
    val needle = query.trim()
    val matched = filter { it.matches(needle, categories, subcategories, tags) }
    val matchedIds = matched.mapTo(HashSet()) { it.id }
    val matchedSplits = matched.mapNotNull { it.splitGroupId() }.toSet()
    val shown = filter { transaction ->
        val splitId = transaction.splitGroupId()
        // Строка покупки проходит, если совпала любая строка этой покупки; обычная операция —
        // только по собственному совпадению.
        if (splitId == null) transaction.id in matchedIds else splitId in matchedSplits
    }
    val groups = shown
        .groupBy { it.date }
        .entries
        .sortedByDescending { it.key }
        .map { (date, dayTransactions) ->
            DayGroupUi(
                date = date,
                income = LedgerMath.income(dayTransactions, categories, displayCurrency, rates),
                expense = LedgerMath.expense(dayTransactions, categories, displayCurrency, rates),
                rows = dayTransactions.toRows(categories, subcategories, displayCurrency, rates, tags),
            )
        }
    return TransactionsRowsUi(
        groups = groups,
        count = groups.sumOf { group -> group.rows.sumOf(TransactionRowUi::operationCount) },
    )
}

private fun Transaction.matches(
    needle: String,
    categories: Map<String, Category>,
    subcategories: Map<String, Subcategory>,
    tags: Map<String, List<String>>,
): Boolean {
    if (needle.isEmpty()) return true
    return description.contains(needle, ignoreCase = true) ||
        categories[categoryId]?.name?.contains(needle, ignoreCase = true) == true ||
        subcategories[subcategoryId]?.name?.contains(needle, ignoreCase = true) == true ||
        tags[id].orEmpty().any { it.contains(needle, ignoreCase = true) }
}

/** `ID_SPLIT` покупки; `null` — обычная операция (`"0"` или пусто). */
private fun Transaction.splitGroupId(): String? =
    idSplit.takeIf { it.isNotBlank() && it != NO_SPLIT }

/** Строки одного дня: порядок операций сохраняется, покупка стоит на месте своей первой строки. */
private fun List<Transaction>.toRows(
    categories: Map<String, Category>,
    subcategories: Map<String, Subcategory>,
    displayCurrency: String,
    rates: Map<String, Double>,
    tags: Map<String, List<String>>,
): List<TransactionRowUi> {
    // `groupBy` сохраняет порядок встречи (LinkedHashMap), поэтому отдельная карта не нужна.
    return groupBy { it.splitGroupId() ?: it.id }.map { (key, group) ->
        if (group.size == 1) {
            // Счёт списания в списке операций не показываем: он одинаков почти для всех строк.
            group.first().toRowUi(
                categories = categories,
                subcategories = subcategories,
                displayCurrency = displayCurrency,
                rates = rates,
                showAccount = false,
                tags = tags[group.first().id].orEmpty(),
            )
        } else {
            group.toSplitRowUi(key, categories, subcategories, displayCurrency, rates, tags)
        }
    }
}

private fun List<Transaction>.toSplitRowUi(
    splitId: String,
    categories: Map<String, Category>,
    subcategories: Map<String, Subcategory>,
    displayCurrency: String,
    rates: Map<String, Double>,
    tags: Map<String, List<String>>,
): TransactionRowUi {
    val children = map {
        it.toSplitChildRowUi(
            categories = categories,
            subcategories = subcategories,
            displayCurrency = displayCurrency,
            rates = rates,
            tags = tags[it.id].orEmpty(),
        )
    }
    // Дети уже приведены к валюте отображения: и общий итог, и состав показываются в ней,
    // даже если статьи покупки в разных валютах или счёт списания валютный.
    // Покупка из статей разных категорий называет их все: заголовок остаётся «категория», без
    // обезличенного «Покупка».
    val categoryNames = mapNotNull { categories[it.categoryId]?.name?.takeIf { name -> name.isNotBlank() } }
        .distinct()
    // Иконка покупки — по её первой статье: строки одной категории, у разных берём первую,
    // чтобы аватар не прыгал от порядка строк.
    val firstCategory = firstNotNullOfOrNull { categories[it.categoryId] }
    return TransactionRowUi(
        id = SPLIT_ROW_ID_PREFIX + splitId,
        title = categoryNames.joinToString(CATEGORY_SEPARATOR).ifEmpty { null },
        subtitle = "",
        amount = children.sumOf { it.amount },
        currency = displayCurrency,
        kind = children.first().kind,
        categoryId = "",
        categoryColor = firstCategory?.color.orEmpty(),
        categoryName = categoryNames.joinToString(CATEGORY_SEPARATOR).ifEmpty { null },
        categoryIcon = firstCategory?.icon.orEmpty(),
        editable = false,
        tags = children.flatMap { it.tags }.distinct(),
        children = children,
        splitId = splitId,
    )
}

/** `ID_SPLIT` в строке списка не может совпасть с id операции — префикс это гарантирует. */
private const val SPLIT_ROW_ID_PREFIX = "split:"

/** Разделитель категорий в заголовке покупки, разнесённой по разным статьям. */
private const val CATEGORY_SEPARATOR = ", "

/** Значение `ID_SPLIT` обычной операции — как в протоколе и в `SaveCheckoutUseCase`. */
private const val NO_SPLIT = "0"
