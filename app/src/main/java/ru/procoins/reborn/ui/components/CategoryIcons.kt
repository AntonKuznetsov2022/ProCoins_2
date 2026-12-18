package ru.procoins.reborn.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Attractions
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.LocalGroceryStore
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.SportsMotorsports
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.Work
import androidx.compose.ui.graphics.vector.ImageVector
import ru.procoins.reborn.domain.model.TransactionKind

/**
 * Иконка операции для аватара строки — из набора Material Icons (outlined, как остальная
 * графика приложения).
 *
 * Иконка выбирается по смыслу статьи, а не по виду операции: иначе у всех расходов был бы один
 * и тот же пакет, и список из двадцати строк читался бы как один тип. Материал для выбора —
 * название категории, подкатегория и описание: сервер их отдаёт по-русски, а категории
 * пользовательские, поэтому правила — по ключевым словам, а не по id.
 *
 * Порядок важен: первое совпадение выигрывает, поэтому частное правило стоит выше общего
 * («кофейня» до «рестораны», «заправка» до «авто»).
 */
fun categoryIcon(
    categoryName: String?,
    categoryIcon: String,
    content: String,
    kind: TransactionKind,
): ImageVector {
    val haystack = listOfNotNull(categoryName, content)
        .joinToString(" ")
        .lowercase()

    ICON_RULES.firstOrNull { (keywords, _) -> keywords.any { haystack.contains(it) } }
        ?.let { return it.second }

    // Серверная иконка — второй источник: она точнее названия, но приходит не у всех категорий.
    serverIcon(categoryIcon)?.let { return it }

    return when (kind) {
        TransactionKind.Income -> Icons.Outlined.Payments
        TransactionKind.Transfer -> Icons.Outlined.SyncAlt
        TransactionKind.Debt -> Icons.Outlined.CreditCard
        TransactionKind.Expense, TransactionKind.Other -> Icons.Outlined.Receipt
    }
}

/**
 * Русские названия статей → иконка. Ключевые слова в нижнем регистре и в основе слова: сервер
 * склоняет названия («Аптека», «Аптеки», «Ипотека, Аренда»), а падежи правил не добавляют.
 */
private val ICON_RULES: List<Pair<List<String>, ImageVector>> = listOf(
    // Кафе и бары — до «ресторанов»: кофейня чаще встречается и узнаётся по чашке.
    listOf("кофе", "cofix", "coffee", "кафе", "капучино", "латте") to Icons.Outlined.LocalCafe,
    listOf("ресторан", "бар", "фастфуд", "доставка еды", "столовая", "обед") to Icons.Outlined.Restaurant,
    listOf(
        "продукт", "супермаркет", "магазин", "пятёроч", "пятероч", "вкусвилл", "лента",
        "перекрёст", "перекрест", "ашан", "магнит", "ozon", "хлеб", "молочн", "мясо",
        "рыб", "овощ", "фрукт", "бакале",
    ) to Icons.Outlined.LocalGroceryStore,
    // Заправка — до «авто»: у АЗС понятная колонка, а не машина.
    listOf("азс", "заправк", "бензин", "лукойл", "газпромнефть", "топлив") to Icons.Outlined.LocalGasStation,
    listOf("авто", "машин", "гараж", "парковк", "мойк", "шины") to Icons.Outlined.DirectionsCar,
    listOf("такси", "проезд", "метро", "автобус", "троллейбус", "транспорт", "каршел") to Icons.Outlined.DirectionsBus,
    listOf("поезд", "электричк", "жд ", "ржд", "билет на поезд") to Icons.Outlined.Train,
    // Здоровье: аптека точнее больницы, но и та и другая — медицинский крест.
    listOf("аптек", "лекарств", "таблетк") to Icons.Outlined.LocalPharmacy,
    listOf("здоров", "медицин", "врач", "клиник", "стоматолог", "больниц", "анализ") to Icons.Outlined.MedicalServices,
    listOf("спорт", "фитнес", "тренажёр", "тренажер", "бассейн", "йог") to Icons.Outlined.FitnessCenter,
    listOf("красот", "салон", "парикмахер", "косметик", "маникюр", "спа") to Icons.Outlined.Spa,
    listOf("стрижк", "барбершоп") to Icons.Outlined.Spa,
    listOf("одежд", "обувь", "шмот", "гардероб") to Icons.Outlined.Checkroom,
    // Жильё и ремонт: аренда и ипотека — жильё, замер кухни и Леруа — стройка.
    listOf("аренд", "ипотек", "жкх", "коммунал", "квартплат", "жиль", "квартир") to Icons.Outlined.Home,
    listOf("ремонт", "строй", "мебел", "леруа", "замер", "инструмент", "сантехник") to Icons.Outlined.Handyman,
    listOf("бытов", "хозтов", "уборк", "чистк", "хими") to Icons.Outlined.Storefront,
    listOf("связь", "мобильн", "интернет", "wifi", "тариф", "мтс", "билайн", "мегафон") to Icons.Outlined.Wifi,
    listOf("подписк", "boosty", "яндекс плюс", "telegram", "кинотеатр онлайн", "netflix", "spotify") to Icons.Outlined.Subscriptions,
    listOf("дети", "садик", "детск", "ребён", "ребен") to Icons.Outlined.ChildCare,
    listOf("школ", "образован", "курс", "учёб", "учеб", "книг", "репетитор") to Icons.Outlined.School,
    // Аттракционы — до общего «досуга»: у категории «Досуг · Аттракционы» должен быть
    // узнаваемый парк, а не конфетти.
    listOf("аттракцион", "парк", "картинг", "квест", "зоопарк") to Icons.Outlined.Attractions,
    listOf("кино", "театр", "концерт", "игр", "боулинг", "досуг", "праздник", "подар") to Icons.Outlined.Celebration,
    listOf("фильм", "сериал", "видео") to Icons.Outlined.Movie,
    listOf("путешеств", "отпуск", "отел", "отель", "билет", "авиа", "самолёт", "самолет") to Icons.Outlined.Flight,
    listOf("животн", "зоо", "корм", "питом") to Icons.Outlined.Pets,
    listOf("цвет", "букет") to Icons.Outlined.CardGiftcard,
    listOf("налог", "штраф", "госуслуг", "пошлин") to Icons.Outlined.Gavel,
    listOf("страхов") to Icons.Outlined.Shield,
    // Деньги: копилка и инвестиции — до «зарплаты», иначе цель накопления читалась бы как доход.
    listOf("копилк", "накоплен", "сбережен", "фонд") to Icons.Outlined.Savings,
    listOf("инвестиц", "акци", "брокер", "портфел", "биржа") to Icons.AutoMirrored.Outlined.TrendingUp,
    listOf("зарплат", "аванс", "преми", "оклад", "доход", "выручк", "гонорар") to Icons.Outlined.Payments,
    listOf("кэшбэк", "кешбэк", "возврат", "процент") to Icons.Outlined.Percent,
    listOf("перевод", "между счет", "между счёт") to Icons.Outlined.SyncAlt,
    listOf("долг", "кредит", "займ", "рассрочк") to Icons.Outlined.CreditCard,
    listOf("работа", "подработ", "фриланс", "проект") to Icons.Outlined.Work,
)

/**
 * Серверная иконка категории (`tb_category.ICON`) → Material Icons. Набор ограничен тем, что
 * встречается в протоколе: незнакомая строка не ошибка, а повод взять правило по названию.
 */
private fun serverIcon(raw: String): ImageVector? {
    val token = raw.trim().lowercase()
        .removePrefix("ic_")
        .replace('-', '_')
        .substringBefore('_')
    return when (token) {
        "food", "grocery", "products", "cart" -> Icons.Outlined.LocalGroceryStore
        "cafe", "coffee", "restaurant" -> Icons.Outlined.LocalCafe
        "car", "auto", "transport" -> Icons.Outlined.DirectionsCar
        "fuel", "gas" -> Icons.Outlined.LocalGasStation
        "health", "medicine", "pharmacy", "doctor" -> Icons.Outlined.MedicalServices
        "sport", "fitness", "gym" -> Icons.Outlined.FitnessCenter
        "home", "house", "rent" -> Icons.Outlined.Home
        "repair", "tools", "build" -> Icons.Outlined.Handyman
        "phone", "internet", "wifi" -> Icons.Outlined.Wifi
        "subs", "subscription" -> Icons.Outlined.Subscriptions
        "education", "school", "book" -> Icons.Outlined.School
        "fun", "entertainment", "game" -> Icons.Outlined.Celebration
        "travel", "flight", "trip" -> Icons.Outlined.Flight
        "pets", "animals" -> Icons.Outlined.Pets
        "gift", "present" -> Icons.Outlined.CardGiftcard
        "clothes", "shopping" -> Icons.Outlined.Checkroom
        "beauty", "spa" -> Icons.Outlined.Spa
        "tax", "fine" -> Icons.Outlined.Gavel
        "insurance", "shield" -> Icons.Outlined.Shield
        "target", "savings", "piggy" -> Icons.Outlined.Savings
        "invest", "stocks", "chart" -> Icons.AutoMirrored.Outlined.TrendingUp
        "salary", "income", "wallet", "money" -> Icons.Outlined.Payments
        "cashback", "percent" -> Icons.Outlined.Percent
        "transfer", "swap" -> Icons.Outlined.SyncAlt
        "debt", "credit", "loan", "card" -> Icons.Outlined.CreditCard
        "work", "job" -> Icons.Outlined.Work
        "purse", "account" -> Icons.Outlined.Payments
        else -> null
    }
}
