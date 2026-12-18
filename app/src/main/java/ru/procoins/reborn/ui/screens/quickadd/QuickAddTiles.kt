package ru.procoins.reborn.ui.screens.quickadd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.components.appCardContainerColor
import ru.procoins.reborn.ui.model.QuickAddBoardUi
import ru.procoins.reborn.ui.theme.AppType

/** Ряд сетки: ровно [COLUMNS] равных колонок; пустые колонки держат ширину. */
@Composable
internal fun QuickAddTileRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(
            dimensionResource(R.dimen.quickadd_grid_gap_horizontal),
        ),
    ) {
        content()
    }
}

/**
 * Единая плитка всех трёх секций: кольцо → имя → значение. Размер задан токеном высоты,
 * колонку делит ряд, поэтому плитки секций и рядов совпадают по размеру. Тап и drag
 * разведены тем же приёмом, что и раньше: long-press ведёт кольцо, короткий тап — действие.
 * Кольцо всегда светлое; дуга прогресса рисуется только у расхода (переданы прогресс и цвет).
 */
@Composable
internal fun QuickAddTile(
    id: String,
    tag: String,
    name: String,
    valueText: String,
    valueColor: Color,
    description: String,
    ringProgress: Float?,
    ringColor: Color,
    iconContent: @Composable () -> Unit,
    dragColor: Color,
    dragIcon: ImageVector,
    drag: QuickAddDragState,
    isSelected: Boolean,
    highlighted: Boolean,
    hovered: Boolean,
    canDrag: Boolean,
    isTarget: Boolean,
    metaText: String?,
    onTap: () -> Unit,
    onQuickAdd: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val currentTap by rememberUpdatedState(onTap)
    val currentQuickAdd by rememberUpdatedState(onQuickAdd)
    val shape = RoundedCornerShape(dimensionResource(R.dimen.quickadd_tile_corner))
    val scheme = MaterialTheme.colorScheme
    var nodeRoot by remember { mutableStateOf(Offset.Zero) }
    Column(
        modifier = modifier
            .height(dimensionResource(R.dimen.quickadd_tile_height))
            .clip(shape)
            .background(
                color = if (isSelected || highlighted) {
                    scheme.secondaryContainer
                } else {
                    appCardContainerColor()
                },
                shape = shape,
            )
            .border(
                width = dimensionResource(R.dimen.field_border_width),
                color = when {
                    hovered && !highlighted -> scheme.error
                    isSelected || highlighted -> scheme.primaryContainer
                    else -> scheme.outlineVariant
                },
                shape = shape,
            )
            .onGloballyPositioned { coordinates ->
                nodeRoot = coordinates.positionInRoot()
                if (isTarget) drag.targets[id] = coordinates.boundsInRoot()
            }
            // Тап не потребляет down: иначе long-press жест не начнётся. Отпускание
            // проверяет, не был ли жест драгом, — как у строк счетов в прежнем Обзоре.
            .pointerInput(id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val draggedBefore = drag.justDragged
                    val up = waitForUpOrCancellation()
                    if (up != null && !draggedBefore && !drag.justDragged) {
                        up.consume()
                        currentTap()
                    }
                    drag.justDragged = false
                }
            }
            .then(
                if (!canDrag) {
                    Modifier
                } else {
                    Modifier.pointerInput(id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                drag.begin(
                                    sourceId = id,
                                    pointer = nodeRoot + offset,
                                    color = dragColor,
                                    icon = dragIcon,
                                )
                                drag.justDragged = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                drag.move(nodeRoot + change.position)
                            },
                            onDragEnd = {
                                val source = drag.sourceId
                                val target = drag.hovered
                                drag.reset()
                                if (source != null && target != null && target in drag.validTargets) {
                                    currentQuickAdd(source, target)
                                }
                            },
                            onDragCancel = { drag.reset() },
                        )
                    }
                },
            )
            .testTag(tag)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (isSelected) selected = true
                // Тап-режим и шторка счёта доступны TalkBack'у через onClick: жест драга
                // читателю недоступен, а операцию он создаёт через FAB.
                onClick { currentTap(); true }
            }
            .padding(
                horizontal = dimensionResource(R.dimen.quickadd_tile_padding_horizontal),
                vertical = dimensionResource(R.dimen.quickadd_tile_padding_vertical),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            TileRing(
                progress = ringProgress,
                color = ringColor,
                content = iconContent,
            )
            // Жест наведён на цель: «+» — операция возможна, «✕» — дроп не примется.
            if (hovered) {
                DropBadge(
                    valid = highlighted,
                    badgeSize = dimensionResource(R.dimen.quickadd_ring_size) * BADGE_FRACTION,
                )
            }
        }
        Spacer(Modifier.height(dimensionResource(R.dimen.space_xs)))
        Text(
            text = name,
            style = AppType.supporting,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = valueText,
            style = AppType.metaNumeric,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (metaText != null) {
            Text(
                text = metaText,
                style = AppType.supporting,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        } else {
            // Слот держит высоту и выравнивание плиток без бюджета.
            Spacer(Modifier.height(dimensionResource(R.dimen.quickadd_tile_meta_height)))
        }
    }
}

/**
 * Кольцо 44: светлый трек `surfaceContainerHigh`; дуга прогресса — только если передан
 * [progress] (расход с лимитом). У поступлений и счетов прогресса нет — просто светлый круг.
 * Дуга рисуется с инсетом на половину обводки: иначе stroke выходит за границы Canvas,
 * кольцо срезается сверху и теряет круглую форму.
 */
@Composable
private fun TileRing(
    progress: Float?,
    color: Color,
    content: @Composable () -> Unit,
) {
    val stroke = dimensionResource(R.dimen.quickadd_ring_stroke)
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier = Modifier.size(dimensionResource(R.dimen.quickadd_ring_size)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = stroke.toPx()
            val inset = width / 2f
            val arcSize = Size(size.width - width, size.height - width)
            val topLeft = Offset(inset, inset)
            val strokeStyle = Stroke(width = width, cap = StrokeCap.Round)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = strokeStyle,
            )
            if (progress != null && progress > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = strokeStyle,
                )
            }
        }
        content()
    }
}

/** Бейдж наведения: «+» на валидной цели жеста, «✕» на невалидной. */
@Composable
private fun DropBadge(valid: Boolean, badgeSize: Dp) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(badgeSize)
            .background(color = if (valid) scheme.primaryContainer else scheme.error, shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (valid) Icons.Filled.Add else Icons.Filled.Close,
            contentDescription = null,
            tint = if (valid) scheme.onPrimaryContainer else scheme.onError,
            modifier = Modifier.size(badgeSize * BADGE_ICON_FRACTION),
        )
    }
}

/** Полупрозрачная копия кольца под пальцем; сидит поверх доски. */
@Composable
internal fun QuickGhost(drag: QuickAddDragState, modifier: Modifier = Modifier) {
    val ringSize = dimensionResource(R.dimen.quickadd_ring_size)
    val iconSize = dimensionResource(R.dimen.quickadd_ring_icon_size)
    val half = with(LocalDensity.current) { ringSize.toPx() / 2f }
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    (drag.pointer.x - half).roundToInt(),
                    (drag.pointer.y - half).roundToInt(),
                )
            }
            .size(ringSize)
            .shadow(
                elevation = dimensionResource(R.dimen.drag_shadow_elevation),
                shape = CircleShape,
            )
            .background(color = drag.ghostColor.copy(alpha = GHOST_ALPHA), shape = CircleShape)
            .border(
                width = dimensionResource(R.dimen.color_swatch_ring),
                color = scheme.primaryContainer,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        drag.ghostIcon?.let { icon ->
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = drag.ghostColor,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/** Состояние жеста одной доски: источник, позиция пальца и границы всех целей. */
internal class QuickAddDragState {
    var sourceId by mutableStateOf<String?>(null)
    var pointer by mutableStateOf(Offset.Zero)
    var active by mutableStateOf(false)

    /**
     * Текущий жест уже стал перетаскиванием: его отпускание не открывает шторку счёта.
     * Флаг снимается в обработчике тапа, а не в [reset] — к отпусканию `sourceId` уже пуст.
     */
    var justDragged by mutableStateOf(false)
    var hovered by mutableStateOf<String?>(null)
    var ghostColor by mutableStateOf(Color.Transparent)
    var ghostIcon by mutableStateOf<ImageVector?>(null)
    var validTargets by mutableStateOf<Set<String>>(emptySet())

    /** Границы всех целей в корневых координатах; обновляются при каждой раскладке. */
    val targets = mutableStateMapOf<String, Rect>()

    fun begin(sourceId: String, pointer: Offset, color: Color, icon: ImageVector) {
        this.sourceId = sourceId
        this.pointer = pointer
        this.ghostColor = color
        this.ghostIcon = icon
        this.active = true
        hovered = null
    }

    fun move(pointer: Offset) {
        this.pointer = pointer
        // Наведение ловится на любой цели, кроме самого источника: валидная получает «+»,
        // невалидная — «✕».
        hovered = targets.entries
            .firstOrNull { it.value.contains(pointer) && it.key != sourceId }
            ?.key
    }

    fun reset() {
        sourceId = null
        active = false
        hovered = null
    }
}

/** Цели для источника: счёт бросается в статьи и другие счета, доход — только в счета. */
internal fun validTargetsFor(sourceId: String?, board: QuickAddBoardUi): Set<String> {
    val accountIds = board.accounts.map { it.id }.toSet()
    return when {
        sourceId == null -> emptySet()
        sourceId in accountIds -> board.cells.map { it.categoryId }.toSet() + accountIds - sourceId
        board.incomes.any { it.id == sourceId } -> accountIds
        else -> emptySet()
    }
}

/** Ряды сетки по [COLUMNS] плиток; неполный ряд добирает пустые колонки страницы. */
internal fun <T> quickAddRows(items: List<T>): List<List<T>> = items.chunked(COLUMNS)

/**
 * Страницы блока: [rows] ярусов по [COLUMNS] плиток. «Поступления» и «Счета» листаются
 * по одной строке (4 плитки), «Расходы» — по две (8 плиток).
 */
internal fun <T> quickAddPages(items: List<T>, rows: Int): List<List<T>> =
    items.chunked(COLUMNS * rows)

/** Число равных колонок плиток на доске. */
internal const val COLUMNS = 4
private const val GHOST_ALPHA = 0.45f
private const val BADGE_FRACTION = 0.6f
private const val BADGE_ICON_FRACTION = 0.55f

