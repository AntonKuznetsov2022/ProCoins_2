package ru.procoins.reborn.data.export

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.local.entity.TransactionEntity
import ru.procoins.reborn.data.local.entity.SubcategoryEntity
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.repository.CsvExporter
import ru.procoins.reborn.domain.repository.SessionRepository
import java.io.File
import java.util.Locale

/** Экспорт операций в CSV — файл отдаётся через FileProvider. */
class CsvExporterImpl(
    private val context: Context,
    private val database: AppDatabase,
    private val session: SessionRepository,
) : CsvExporter {

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        val transactions = database.transactions().allActive()
        // Счета больше не лежат в categories — имя для колонки «account» берём из accounts.
        val categoryNames = database.categories().active().associate { it.id to it.name } +
            database.accounts().active().associate { it.id to it.name }
        val subcategories = database.subcategories().active().associateBy { it.id }
        val rates = Money.completeRates(session.cachedRates())

        val dir = File(context.cacheDir, EXPORT_DIR).apply { mkdirs() }
        val file = File(dir, "procoins_${Dates.today()}.csv")

        file.bufferedWriter(Charsets.UTF_8).use { out ->
            out.write(BOM)
            out.write(HEADER)
            transactions.sortedWith(compareBy({ it.data }, { it.time })).forEach { transaction ->
                out.write(transaction.csvLine(categoryNames, subcategories, rates))
                out.write("\n")
            }
        }
        file.absolutePath
    }

    private fun TransactionEntity.csvLine(
        categoryNames: Map<String, String>,
        subcategories: Map<String, SubcategoryEntity>,
        rates: Map<String, Double>,
    ): String {
        // Пересчёт в рубли — через `Money.rate`: та же семантика «неизвестный курс = 1.0»,
        // но с защитой от отрицательных и нечисловых курсов из кэша.
        val rub = value * Money.rate(currency, rates)
        return listOf(
            id,
            data,
            time,
            direction(type),
            type,
            status.toString(),
            "%.2f".format(Locale.ROOT, value),
            currency,
            "%.2f".format(Locale.ROOT, rub),
            categoryNames[categoryId].orEmpty().toCsvField(),
            categoryNames[fromCategoryId].orEmpty().toCsvField(),
            subcategories[subcategoryId]?.name.orEmpty().toCsvField(),
            description.toCsvField(),
        ).joinToString(";")
    }

    private fun direction(type: String): String = when (TransactionKind.of(type)) {
        TransactionKind.Income -> "income"
        TransactionKind.Expense -> "expense"
        TransactionKind.Transfer -> "transfer"
        TransactionKind.Debt -> "debt"
        TransactionKind.Other -> type
    }

    private companion object {
        const val EXPORT_DIR = "exports"
        const val BOM = "\uFEFF"
        const val HEADER =
            "id;date;time;direction;type;status;amount;currency;amount_rub;" +
                "category;account;subcategory;description\n"
    }
}
