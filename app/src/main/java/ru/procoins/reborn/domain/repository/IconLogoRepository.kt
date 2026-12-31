package ru.procoins.reborn.domain.repository

import ru.procoins.reborn.domain.model.LedgerIcon

/** Защищённые файлы логотипов из tb_icon: локальный кэш и загрузка с сервера. */
interface IconLogoRepository {
    /** Байты логотипов по id иконки; иконки без LOGO и недоступные файлы в ответ не попадают. */
    suspend fun logos(icons: List<LedgerIcon>): Map<String, ByteArray>
}
