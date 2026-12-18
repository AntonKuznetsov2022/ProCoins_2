package ru.procoins.reborn.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ru.procoins.reborn.R

/**
 * Точки положений горизонтальной прокрутки: точка на положение, текущее вытянуто в пилюлю
 * и красится `primary`. Точки не интерактивны — прокрутка остаётся жестом ленты, а индикатор
 * только отвечает на вопрос «сколько ещё вбок». Одно положение индикатора не требует.
 *
 * Подпись для TalkBack передаёт экран: компонент не знает, что именно листается.
 */
@Composable
fun PageDots(
    count: Int,
    current: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    if (count <= 1) return
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val dotSize = dimensionResource(R.dimen.page_dot_size)
    val activeWidth = dimensionResource(R.dimen.page_dot_active_width)
    Row(
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.page_dot_gap)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val active = index == current
            val width by animateDpAsState(
                targetValue = if (active) activeWidth else dotSize,
                animationSpec = motion.defaultSpatialSpec(),
                label = "page_dot_width",
            )
            Box(
                modifier = Modifier
                    .width(width)
                    .height(dotSize)
                    // Пилюля, а не круг: активное положение отличается и формой, и цветом.
                    .clip(CircleShape)
                    .background(if (active) scheme.primary else scheme.surfaceContainerHighest),
            )
        }
    }
}
