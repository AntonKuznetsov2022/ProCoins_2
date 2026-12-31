package ru.procoins.reborn.data.repository

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.procoins.reborn.data.remote.ApiErrorException
import ru.procoins.reborn.data.remote.GopinkMoneyRemote
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.repository.IconLogoRepository
import ru.procoins.reborn.domain.repository.SessionRepository

/**
 * Логотипы банков из tb_icon. Файлы защищённые: короткий файловый токен получается по
 * токену сессии, а сами файлы кэшируются в каталоге приложения по имени иконки и файла.
 * Недоступный файл не ошибка экрана — иконка тогда остаётся Material-иконкой.
 */
class IconLogoRepositoryImpl(
    private val api: GopinkMoneyRemote,
    private val sessions: SessionRepository,
    private val directory: File,
) : IconLogoRepository {

    private val mutex = Mutex()

    override suspend fun logos(icons: List<LedgerIcon>): Map<String, ByteArray> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                directory.mkdirs()
                val result = mutableMapOf<String, ByteArray>()
                val missing = mutableListOf<Pair<LedgerIcon, String>>()
                for (icon in icons) {
                    val logo = icon.logo?.takeIf { it.isNotBlank() } ?: continue
                    val file = cacheFile(icon.id, logo)
                    if (file.isFile && file.length() > 0) {
                        result[icon.id] = file.readBytes()
                    } else {
                        missing += icon to logo
                    }
                }
                if (missing.isEmpty()) return@withLock result
                val token = sessions.currentSession()?.token ?: return@withLock result
                val fileToken = fetchFileToken(token) ?: return@withLock result
                var activeToken = fileToken
                for ((icon, logo) in missing) {
                    val bytes = download(activeToken, icon.id, logo) ?: run {
                        // Короткоживущий файловый токен мог истечь — берём новый и пробуем ещё раз.
                        val refreshed = fetchFileToken(token) ?: return@run null
                        activeToken = refreshed
                        download(activeToken, icon.id, logo)
                    }
                    if (bytes != null) {
                        try {
                            cacheFile(icon.id, logo).writeBytes(bytes)
                            result[icon.id] = bytes
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Кэш не записался — текущий кадр всё равно покажет логотип.
                            result[icon.id] = bytes
                        }
                    }
                }
                result
            }
        }

    private suspend fun fetchFileToken(token: String): String? = try {
        api.fetchFileToken(token)
    } catch (e: CancellationException) {
        throw e
    } catch (_: ApiErrorException) {
        null
    } catch (_: Exception) {
        null
    }

    private suspend fun download(fileToken: String, iconId: String, logo: String): ByteArray? = try {
        api.downloadIconLogo(fileToken, iconId, logo)
    } catch (e: CancellationException) {
        throw e
    } catch (_: ApiErrorException) {
        null
    } catch (_: Exception) {
        null
    }

    private fun cacheFile(iconId: String, logo: String): File {
        val safe = logo.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(directory, "${iconId}_$safe")
    }
}
