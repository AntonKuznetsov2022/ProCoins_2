package ru.procoins.reborn.ui.screens.quickadd

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.components.appCardContainerColor
import ru.procoins.reborn.ui.components.pagedRowPage
import ru.procoins.reborn.ui.model.QuickAddAddKind
import ru.procoins.reborn.ui.model.QuickAddBoardUi
import ru.procoins.reborn.ui.theme.AppType

/** Мета бюджета плитки: приглушаем цвет, чтобы строка не спорила с суммой. */
private const val TILE_META_ALPHA = 0.8f

/**
 * Высота плитки: расходы с метой бюджета выше, поступления и счета — компактные.
 * Тот же размер держит пустой слот неполной страницы, иначе лента меняет высоту при листании.
 */
@Composable
internal fun quickAddTileHeight(compact: Boolean): Dp =
    dimensionResource(
        if (compact) R.dimen.quickadd_tile_height_compact else R.dimen.quickadd_tile_height,
    )

/**
 * Элемент ленты блока: реальная плитка или плюс-плитка в конце списка. Плюс — последний
 * элемент, поэтому листается вместе с блоком; в пустом блоке остаётся единственной плиткой.
 */
internal sealed interface QuickAddCell<out T> {
    data class Item<T>(val value: T) : QuickAddCell<T>
    data object Add : QuickAddCell<Nothing>
}

internal fun <T> List<T>.toQuickAddCells(): List<QuickAddCell<T>> =
    map { QuickAddCell.Item(it) } + QuickAddCell.Add

@StringRes
internal fun QuickAddAddKind.descriptionRes(): Int = when (this) {
    QuickAddAddKind.Income -> R.string.quickadd_add_income_cd
    QuickAddAddKind.Account -> R.string.quickadd_add_account_cd
    QuickAddAddKind.Expense -> R.string.quickadd_add_expense_cd
}

internal fun QuickAddAddKind.testTag(): String = when (this) {
    QuickAddAddKind.Income -> "quickadd_add_income"
    QuickAddAddKind.Account -> "quickadd_add_account"
    QuickAddAddKind.Expense -> "quickadd_add_expense"
}

/**
 * Плитка «+» в конце блока: пунктирный контур и пунктирное кольцо 44 с плюсом primary.
 * Подписи нет — в колонке из четырёх плиток длинный текст обрезается; описание для TalkBack
 * приходит через [QuickAddAddKind.descriptionRes].
 */
@Composable
internal fun QuickAddAddTile(
    kind: QuickAddAddKind,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val shape = RoundedCornerShape(dimensionResource(R.dimen.quickadd_tile_corner))
    val border = dimensionResource(R.dimen.field_border_width)
    val dash = dimensionResource(R.dimen.quickadd_add_dash)
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(kind.descriptionRes())
    Column(
        modifier = modifier
            .height(quickAddTileHeight(compact))
            .drawWithCache {
                val stroke = Stroke(
                    width = border.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), dash.toPx())),
                )
                val inset = border.toPx() / 2f
                val outline = shape.createOutline(
                    Size(size.width - border.toPx(), size.height - border.toPx()),
                    layoutDirection,
                    this,
                )
                onDrawBehind {
                    if (outline is Outline.Rounded) {
                        translate(inset, inset) {
                            drawRoundRect(
                                color = scheme.outline,
                                topLeft = Offset(outline.roundRect.left, outline.roundRect.top),
                                size = Size(
                                    outline.roundRect.right - outline.roundRect.left,
                                    outline.roundRect.bottom - outline.roundRect.top,
                                ),
                                cornerRadius = outline.roundRect.topLeftCornerRadius,
                                style = stroke,
                            )
                        }
                    }
                }
            }
            .clip(shape)
            .clickable(role = Role.Button, onClick = { currentOnClick() })
            .testTag(kind.testTag())
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { currentOnClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(dimensionResource(R.dimen.quickadd_ring_size))) {
                val strokeWidth = border.toPx()
                drawCircle(
                    color = scheme.outline,
                    radius = (size.minDimension - strokeWidth) / 2f,
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(dash.toPx(), dash.toPx()),
                        ),
                    ),
                )
            }
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(dimensionResource(R.dimen.quickadd_add_icon_size)),
            )
        }
    }
}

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
 * Плитка всех трёх секций: кольцо → имя → значение; у расходов с бюджетом — ещё одна
 * строка меты. Колонку делит ряд, поэтому ширина плиток одинаковая, а высота секции —
 * своя: у поступлений и счетов без пустого слота меты ([compact]) она меньше. Тап ловит
 * сама плитка; long-press и перетаскивание ведёт жест доски, поэтому плитка только отдаёт
 * свои границы и цвет в [QuickAddDragState]. Кольцо всегда светлое; дуга прогресса
 * рисуется только у расхода (переданы прогресс и цвет).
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
    highlighted: Boolean,
    hovered: Boolean,
    canDrag: Boolean,
    isTarget: Boolean,
    metaText: String?,
    /** Поступления и счета: плитка без пустого слота меты бюджета. */
    compact: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentTap by rememberUpdatedState(onTap)
    val shape = RoundedCornerShape(dimensionResource(R.dimen.quickadd_tile_corner))
    val scheme = MaterialTheme.colorScheme
    DisposableEffect(id) {
        onDispose {
            drag.targets.remove(id)
            drag.sources.remove(id)
        }
    }
    Column(
        modifier = modifier
            .height(quickAddTileHeight(compact))
            .clip(shape)
            .background(
                color = if (highlighted) {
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
                    highlighted -> scheme.primaryContainer
                    else -> scheme.outlineVariant
                },
                shape = shape,
            )
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInRoot()
                if (isTarget) drag.targets[id] = bounds
                if (canDrag) {
                    drag.sources[id] = QuickAddSource(
                        bounds = bounds,
                        color = dragColor,
                        icon = dragIcon,
                    )
                }
            }
            // Тап не потребляет down: его держит жест доски. Отпускание после
            // перетаскивания уже поглощено доской, поэтому тап не запускается.
            .pointerInput(id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val up = waitForUpOrCancellation()
                    if (up != null && !up.isConsumed) {
                        up.consume()
                        currentTap()
                    }
                }
            }
            .testTag(tag)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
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
                style = AppType.caption,
                color = scheme.onSurfaceVariant.copy(alpha = TILE_META_ALPHA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        } else if (!compact) {
            // Одна строка меты держит высоту плиток расходов без бюджета.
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

/** Плитка-источник: границы, цвет и иконка для кольца-призрака. */
internal data class QuickAddSource(
    val bounds: Rect,
    val color: Color,
    val icon: ImageVector,
)

/**
 * Состояние жеста одной доски: источник, позиция пальца и границы всех целей.
 * Жест живёт на доске, а не на плитке: при листании ленты плитка-источник может уйти
 * из композиции, и жест плитки отменился бы вместе с узлом.
 */
internal class QuickAddDragState {
    var sourceId by mutableStateOf<String?>(null)
    var pointer by mutableStateOf(Offset.Zero)
    var active by mutableStateOf(false)
    var hovered by mutableStateOf<String?>(null)
    var ghostColor by mutableStateOf(Color.Transparent)
    var ghostIcon by mutableStateOf<ImageVector?>(null)
    var validTargets by mutableStateOf<Set<String>>(emptySet())

    /** Границы всех целей в корневых координатах; обновляются при каждой раскладке. */
    val targets = mutableStateMapOf<String, Rect>()

    /** Плитки-источники: по ним жест находит, что именно поднято. */
    val sources = mutableMapOf<String, QuickAddSource>()

    /** Ленты блоков в корневых координатах и их состояние для листания во время жеста. */
    val sections = mutableMapOf<String, Rect>()
    val pagers = mutableMapOf<String, QuickAddPagerRef>()

    private var activeSection: String? = null
    private val pageGesture = QuickAddPageGesture()

    fun begin(sourceId: String, pointer: Offset, color: Color, icon: ImageVector) {
        this.sourceId = sourceId
        this.pointer = pointer
        this.ghostColor = color
        this.ghostIcon = icon
        this.active = true
        hovered = null
        activeSection = sections.entries
            .firstOrNull { it.value.contains(pointer) }
            ?.key
        pageGesture.reset()
    }

    /**
     * Двигает призрак и, если указатель над лентой с несколькими страницами, листает её
     * в сторону горизонтального движения: влево — следующая, вправо — предыдущая.
     * Вертикальное движение и смена ленты сбрасывают накопленный сдвиг, чтобы
     * диагональный жест к соседней плите не перелистнул страницу.
     */
    fun move(pointer: Offset, scope: CoroutineScope) {
        val delta = pointer - this.pointer
        this.pointer = pointer
        updatePaging(pointer, delta, scope)
        refreshHover()
    }

    private fun updatePaging(pointer: Offset, delta: Offset, scope: CoroutineScope) {
        val section = sections.entries.firstOrNull { it.value.contains(pointer) }?.key
        val pager = section?.let { pagers[it] }
        if (section == null || pager == null || pager.pageCount <= 1) {
            activeSection = null
            pageGesture.reset()
            return
        }
        if (section != activeSection) {
            activeSection = section
            pageGesture.reset()
            return
        }
        if (abs(delta.x) <= abs(delta.y)) {
            pageGesture.reset()
            return
        }
        val turns = pageGesture.addHorizontal(delta.x, pager.pageStridePx)
        if (turns != 0) {
            scope.launch { pager.turnBy(turns) }
        }
    }

    /** Пересчитывает цель под пальцем: после листания под ним уже другая плитка. */
    fun refreshHover() {
        if (!active) return
        hovered = targets.entries
            .firstOrNull { it.value.contains(pointer) && it.key != sourceId }
            ?.key
    }

    fun reset() {
        sourceId = null
        active = false
        hovered = null
        activeSection = null
        pageGesture.reset()
    }
}

/** Состояние ленты для листания жестом доски: страница и шаг считаются по разметке. */
internal class QuickAddPagerRef(
    val listState: LazyListState,
    val pageCount: Int,
) {
    private val mutex = Mutex()

    val pageStridePx: Float
        get() = listState.layoutInfo.viewportSize.width.toFloat()

    /** Листает на [pages] страниц (знак — направление) и доводит до границы страницы. */
    suspend fun turnBy(pages: Int) {
        if (pageCount <= 1) return
        mutex.withLock {
            val stride = pageStridePx.toInt()
            val current = pagedRowPage(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                pageStridePx = stride,
                pageCount = pageCount,
            )
            val target = (current + pages).coerceIn(0, pageCount - 1)
            if (target != current || listState.firstVisibleItemScrollOffset != 0) {
                listState.animateScrollToItem(target)
            }
        }
    }
}

/**
 * Переводит горизонтальный сдвиг пальца в перелистывание страниц: сдвиг на треть
 * страницы влево даёт следующую страницу, вправо — предыдущую. Смена направления
 * сбрасывает остаток, иначе мелкое дрожание вправо отменяло бы только что набранный
 * сдвиг; остаток после перелистывания сохраняется, чтобы продолжать листать серию.
 */
internal class QuickAddPageGesture {
    private var direction = 0
    private var distance = 0f

    fun reset() {
        direction = 0
        distance = 0f
    }

    /** Число страниц со знаком: плюс — следующая, минус — предыдущая. */
    fun addHorizontal(deltaX: Float, pageStridePx: Float): Int {
        if (deltaX == 0f || pageStridePx <= 0f) return 0
        val dir = if (deltaX > 0f) 1 else -1
        if (dir != direction) {
            direction = dir
            distance = 0f
        }
        distance += deltaX
        val step = pageStridePx * QUICKADD_DRAG_PAGE_FRACTION
        val turns = (abs(distance) / step).toInt()
        if (turns == 0) return 0
        distance -= dir * step * turns
        return -dir * turns
    }
}

/** Доля ширины страницы, которую нужно провести пальцем для одного перелистывания. */
internal const val QUICKADD_DRAG_PAGE_FRACTION = 1f / 3f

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
 * по одной строке (4 плитки), у «Расходов» число ярусов считается по высоте экрана
 * ([quickAddExpenseRows]).
 */
internal fun <T> quickAddPages(items: List<T>, rows: Int): List<List<T>> =
    items.chunked(COLUMNS * rows)

/**
 * Сколько ярусов расходов помещается на страницу при высоте [availableHeight] под ленту:
 * максимальное число рядов, при котором плитки, зазоры и точки страниц (если страниц
 * больше одной) остаются внутри экрана. Больше, чем нужно для самих плиток, рядов не
 * берём — пустые ярусы не растягивают блок. Минимум один ряд: доска не скроллится.
 */
internal fun quickAddExpenseRows(
    itemCount: Int,
    availableHeight: Dp,
    tileHeight: Dp,
    rowGap: Dp,
    dotsHeight: Dp,
): Int {
    if (itemCount <= 0) return 1
    val stride = tileHeight + rowGap
    val capacity = if (stride <= 0.dp) {
        1
    } else {
        floor((availableHeight + rowGap) / stride).toInt().coerceAtLeast(1)
    }
    val needed = (itemCount + COLUMNS - 1) / COLUMNS
    var rows = minOf(capacity, needed)
    while (rows > 1) {
        val height = tileHeight * rows + rowGap * (rows - 1)
        val dots = if (itemCount > COLUMNS * rows) dotsHeight else 0.dp
        if (height + dots <= availableHeight) break
        rows--
    }
    return rows
}

/** Число равных колонок плиток на доске. */
internal const val COLUMNS = 4
private const val GHOST_ALPHA = 0.45f
private const val BADGE_FRACTION = 0.6f
private const val BADGE_ICON_FRACTION = 0.55f

