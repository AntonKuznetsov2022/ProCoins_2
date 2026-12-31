package ru.procoins.reborn.domain.model

/** Где иконку из справочника tb_icon разрешено выбирать. */
enum class IconScope(val raw: String) {
    Account("account"),
    Income("income"),
    Expense("expense"),
    ;

    companion object {
        fun of(raw: String): IconScope? = entries.firstOrNull { it.raw == raw.trim() }
    }
}

/**
 * Стиль Material-иконки. Сервер сейчас отдаёт `outlined` для всех записей; остальные
 * значения поддержаны, чтобы правка справочника на сервере не ломала отрисовку.
 */
enum class IconStyle(val raw: String) {
    Filled("filled"),
    Outlined("outlined"),
    Rounded("rounded"),
    Sharp("sharp"),
    TwoTone("twotone"),
    ;

    companion object {
        fun of(raw: String): IconStyle =
            entries.firstOrNull { it.raw == raw.trim().lowercase() } ?: Outlined
    }
}

/**
 * Запись глобального справочника `tb_icon` (gopinkmoney.ru). Логотип банка — файл
 * [logo] в защищённом хранилище PocketBase; если он пуст, клиент рисует Material-иконку
 * [iconName] в стиле [style].
 */
data class LedgerIcon(
    val id: String,
    val code: String,
    val iconName: String,
    val style: IconStyle,
    val labelRu: String,
    val scopes: Set<IconScope>,
    val logo: String? = null,
    val position: Int = 0,
    val active: Boolean = true,
) {
    fun hasScope(scope: IconScope): Boolean = scope in scopes
}
