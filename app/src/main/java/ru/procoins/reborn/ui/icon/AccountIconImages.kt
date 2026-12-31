package ru.procoins.reborn.ui.icon

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.usecase.LoadIconLogosUseCase

/** Логотипы банков для экранов счетов: интерфейс UI-слоя, тесты подменяют его фейком. */
fun interface AccountIconImages {
    suspend fun load(icons: List<LedgerIcon>): Map<String, ImageBitmap>
}

/**
 * Читает байты логотипов через доменный use case и декодирует их на фоновом диспетчере.
 * Картинка уменьшается до 128 px по большей стороне: в интерфейсе логотип не больше 32 dp,
 * а полные 256×256 на 53 банка съедали бы память впустую.
 */
class AccountIconImagesImpl(
    private val loadLogos: LoadIconLogosUseCase,
) : AccountIconImages {
    override suspend fun load(icons: List<LedgerIcon>): Map<String, ImageBitmap> {
        if (icons.none { !it.logo.isNullOrBlank() }) return emptyMap()
        val bytesById = loadLogos(icons)
        return withContext(Dispatchers.Default) {
            bytesById.mapNotNull { (id, bytes) -> decode(bytes)?.let { id to it } }.toMap()
        }
    }

    private fun decode(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxSide <= 0) return null
        var sample = 1
        while (maxSide / sample > MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val MAX_SIDE = 128
    }
}
