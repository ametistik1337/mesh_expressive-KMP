package ru.mesh.expressive.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mesh.expressive.data.model.DashboardBlockType
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.MealsBalance
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.ui.theme.ExpressiveCardShape
import ru.mesh.expressive.ui.theme.M3Cookie7Shape
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import ru.mesh.expressive.ui.theme.MoskvionokBlue
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.theme.ScoreGreen
import ru.mesh.expressive.util.DateUtils
import ru.mesh.expressive.util.ProfileNameFormatter
import kotlin.math.roundToInt

/**
 * Расчет ширины (в колонках 2-колоночной сетки) для каждого блока главной:
 * две соседние компактные карточки встают 50/50, одиночная компактная растягивается на всю ширину.
 */
fun computeDashboardSpans(blocks: List<DashboardBlockType>): List<Int> {
    val spans = IntArray(blocks.size) { 2 }
    var i = 0
    while (i < blocks.size) {
        if (blocks[i].isCompact && i + 1 < blocks.size && blocks[i + 1].isCompact) {
            spans[i] = 1
            spans[i + 1] = 1
            i += 2
        } else {
            spans[i] = 2
            i++
        }
    }
    return spans.toList()
}

fun dashboardBlockIcon(type: DashboardBlockType): ImageVector = when (type) {
    DashboardBlockType.PROFILE_HEADER -> Icons.Rounded.Person
    DashboardBlockType.GPA_CARD -> Icons.AutoMirrored.Rounded.TrendingUp
    DashboardBlockType.MEALS_CARD -> Icons.Rounded.Restaurant
    DashboardBlockType.COLLEGE_STUDENT_CARD -> Icons.Rounded.Badge
    DashboardBlockType.COLLEGE_GRADEBOOK_CARD -> Icons.AutoMirrored.Rounded.MenuBook
    DashboardBlockType.RECENT_MARKS -> Icons.Rounded.Grade
    DashboardBlockType.SCHEDULE -> Icons.Rounded.CalendarMonth
    DashboardBlockType.HOMEWORK -> Icons.AutoMirrored.Rounded.Assignment
    DashboardBlockType.VACATIONS -> Icons.Rounded.WbSunny
}

/**
 * Горизонтальная лента последних оценок с указанием предмета и даты.
 */
@Composable
fun RecentMarksDashboardSection(
    recentMarks: List<MarkItem>,
    isEditMode: Boolean,
    onMarkClick: (MarkItem) -> Unit,
    onNavigateToMarks: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .cardBackdropBlur(ExpressiveCardShape),
        shape = ExpressiveCardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = if (isEditMode) 50.dp else 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Последние оценки",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (recentMarks.isNotEmpty()) {
                            "Свежие отметки по предметам"
                        } else {
                            "Новые оценки появятся здесь"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val allMarksInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val (allMarksShape, allMarksPress) = rememberM3PressMorphShape(allMarksInteraction, PillShape)
                Surface(
                    onClick = { if (!isEditMode) onNavigateToMarks() },
                    interactionSource = allMarksInteraction,
                    shape = allMarksShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.graphicsLayer {
                        val s = 1f - 0.03f * allMarksPress.value.coerceIn(0f, 1.15f)
                        scaleX = s
                        scaleY = s
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Все",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (recentMarks.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Grade,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Пока нет выставленных оценок",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    userScrollEnabled = !isEditMode
                ) {
                    itemsIndexed(
                        items = recentMarks,
                        key = { index, mark ->
                            val idPart = mark.id.takeIf { it.isNotBlank() && it != "0" }
                                ?: "${mark.subject}_${mark.date}_${mark.rawValue}_${mark.createdAt}"
                            "${index}_$idPart"
                        }
                    ) { _, mark ->
                        RecentMarkStripPill(
                            mark = mark,
                            onClick = { if (!isEditMode) onMarkClick(mark) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentMarkStripPill(
    mark: MarkItem,
    onClick: () -> Unit
) {
    val dateLabel = remember(mark.date, mark.createdAt) {
        val raw = mark.date.ifBlank { mark.createdAt.orEmpty() }
        DateUtils.formatRelativeDate(raw).ifBlank { "Недавно" }
    }
    val metaText = remember(dateLabel, mark.weight) {
        if (mark.weight > 1.0) {
            val wStr = if (mark.weight == mark.weight.toLong().toDouble()) {
                mark.weight.toLong().toString()
            } else {
                formatDecimal(mark.weight, 1)
            }
            "$dateLabel · ×$wStr"
        } else {
            dateLabel
        }
    }

    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .expressiveBounceClick(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveMarkPlaque(
                mark = mark,
                size = 38.dp,
                fontSize = 15.sp,
                cornerRadius = 10.dp
            )
            Column(
                modifier = Modifier.widthIn(min = 68.dp, max = 148.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = mark.subject.ifBlank { "Предмет" },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Обертка блока главной для режима интерактивного редактора:
 * - рисует пунктирную обводку в цвет акцента по форме блока;
 * - блокирует обычные нажатия на карточки;
 * - запускает перенос при касании за ручку или коротком удержании по карточке.
 */
@Composable
fun EditableDashboardBlockWrapper(
    block: DashboardBlockType,
    isEditMode: Boolean,
    isBeingDragged: Boolean,
    outlineShape: Shape = ExpressiveCardShape,
    onBoundsChanged: (Rect) -> Unit,
    onDragStart: (startRootPos: Offset, cardBoundsInRoot: Rect) -> Unit,
    onDragMove: (currentRootPos: Offset) -> Unit,
    onDragEnd: (committed: Boolean) -> Unit,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val slotAlpha by animateFloatAsState(
        targetValue = if (isEditMode && isBeingDragged) 0.22f else 1f,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f),
        label = "slot_alpha_${block.name}"
    )

    var latestBounds = remember(block) { Rect.Zero }
    var rootCoords: LayoutCoordinates? = remember(block) { null }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                rootCoords = coords
                val rect = coords.boundsInRoot()
                latestBounds = rect
                onBoundsChanged(rect)
            }
            .graphicsLayer { alpha = slotAlpha }
            .then(
                if (isEditMode) {
                    Modifier.drawWithContent {
                        drawContent()
                        val strokePx = density.run { 2.dp.toPx() }
                        val outline = outlineShape.createOutline(size, layoutDirection, density)
                        drawOutline(
                            outline = outline,
                            color = primaryColor.copy(alpha = if (isBeingDragged) 0.45f else 0.9f),
                            style = Stroke(
                                width = strokePx,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f), 0f)
                            )
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        content()

        if (isEditMode) {
            // Прозрачный перехватчик жестов поверх интерактивного контента карточки
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(block) {
                        val handleZonePx = density.run { 56.dp.toPx() }
                        val holdTimeoutMs = 135L
                        val touchSlop = viewConfiguration.touchSlop

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val inHandleZone = down.position.x >= size.width - handleZonePx &&
                                down.position.y <= handleZonePx
                            var dragStarted = false

                            fun startDragNow() {
                                dragStarted = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val currentBounds = rootCoords?.takeIf { it.isAttached }?.boundsInRoot() ?: latestBounds
                                val rootPos = rootCoords?.takeIf { it.isAttached }?.localToRoot(down.position)
                                    ?: Offset(currentBounds.left + down.position.x, currentBounds.top + down.position.y)
                                onDragStart(rootPos, currentBounds)
                            }

                            if (inHandleZone) {
                                down.consume()
                                startDragNow()
                            } else {
                                // Ждем короткое удержание: если палец сдвинулся раньше — уступаем скроллу списка
                                val downTime = down.uptimeMillis
                                while (!dragStarted) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        break
                                    }
                                    val movedDist = (change.position - down.position).getDistance()
                                    if (movedDist > touchSlop) {
                                        break
                                    }
                                    if (change.uptimeMillis - downTime >= holdTimeoutMs) {
                                        change.consume()
                                        startDragNow()
                                        break
                                    }
                                }
                            }

                            if (dragStarted) {
                                var dragCommitted = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: break
                                        if (!change.pressed) {
                                            dragCommitted = true
                                            break
                                        }
                                        val coords = rootCoords
                                        if (coords != null && coords.isAttached) {
                                            change.consume()
                                            onDragMove(coords.localToRoot(change.position))
                                        }
                                    }
                                } finally {
                                    onDragEnd(dragCommitted)
                                }
                            }
                        }
                    }
            )

            // На десктопе — явные кнопки перемещения/удаления рядом с ручкой перетаскивания
            if (ru.mesh.expressive.ui.platform.isDesktopPlatform() && (onMoveUp != null || onMoveDown != null || onRemove != null)) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (onMoveUp != null) {
                            Surface(
                                onClick = onMoveUp,
                                enabled = canMoveUp,
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Выше",
                                        tint = if (canMoveUp) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (onMoveDown != null) {
                            Surface(
                                onClick = onMoveDown,
                                enabled = canMoveDown,
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Ниже",
                                        tint = if (canMoveDown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (onRemove != null) {
                            Surface(
                                onClick = onRemove,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Удалить ${block.title}",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Компактная ручка перетаскивания в правом верхнем углу
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(28.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                    shadowElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "Перетащить ${block.title}",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Плавающий оверлей перетаскиваемого элемента с анимацией покачивания (jiggle)
 * и визуальным откликом при наведении на корзину.
 */
@Composable
fun DraggedBlockFloatingOverlay(
    cardTopLeftOffset: IntOffset,
    cardWidthDp: Dp,
    isOverTrash: Boolean,
    outlineShape: Shape = ExpressiveCardShape,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val infiniteTransition = rememberInfiniteTransition(label = "jiggle_transition")
    val jiggleAngle by infiniteTransition.animateFloat(
        initialValue = -1.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 115, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drag_jiggle_angle"
    )
    val scale by animateFloatAsState(
        targetValue = if (isOverTrash) 0.86f else 1.03f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f),
        label = "drag_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isOverTrash) 0.72f else 0.96f,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f),
        label = "drag_alpha"
    )

    val outlineColor = if (isOverTrash) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = Modifier
            .offset { cardTopLeftOffset }
            .width(cardWidthDp)
            .heightIn(max = 340.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = jiggleAngle
                this.alpha = alpha
                shadowElevation = 24f
            }
            .clip(outlineShape)
            .drawWithContent {
                drawContent()
                val strokePx = 2.5.dp.toPx()
                val outline = outlineShape.createOutline(size, layoutDirection, density)
                drawOutline(
                    outline = outline,
                    color = outlineColor,
                    style = Stroke(width = strokePx)
                )
            }
    ) {
        content()
    }
}

/**
 * Нижний плавающий док редактора главной:
 * - в покое: кнопки «Готово» и «+ Элемент»
 * - при перетаскивании: трансформируется в корзину удаления.
 */
@Composable
fun DashboardEditorDock(
    isDraggingBlock: Boolean,
    isOverTrash: Boolean,
    availableToAddCount: Int,
    isAddMenuOpen: Boolean,
    onDoneClick: () -> Unit,
    onToggleAddMenu: () -> Unit,
    onTrashBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val trashBg by animateColorAsState(
        targetValue = when {
            isOverTrash -> MaterialTheme.colorScheme.error
            isDraggingBlock -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f),
        label = "trash_dock_bg"
    )
    val trashContentColor by animateColorAsState(
        targetValue = if (isOverTrash) {
            MaterialTheme.colorScheme.onError
        } else {
            MaterialTheme.colorScheme.onErrorContainer
        },
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f),
        label = "trash_dock_fg"
    )
    val trashScale by animateFloatAsState(
        targetValue = if (isDraggingBlock && isOverTrash) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f),
        label = "trash_dock_scale"
    )

    val dockBg by animateColorAsState(
        targetValue = if (isDraggingBlock) trashBg else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f),
        label = "editor_dock_container_bg"
    )

    val borderStroke = BorderStroke(
        width = 1.dp,
        color = if (isDraggingBlock) {
            MaterialTheme.colorScheme.error.copy(alpha = if (isOverTrash) 0.9f else 0.45f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
        }
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .height(64.dp)
                .graphicsLayer {
                    scaleX = trashScale
                    scaleY = trashScale
                }
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInRoot()
                    val extraHitTop = density.run { 8.dp.toPx() }
                    val extraHitHoriz = density.run { 12.dp.toPx() }
                    onTrashBoundsChanged(
                        Rect(
                            left = rect.left - extraHitHoriz,
                            top = rect.top - extraHitTop,
                            right = rect.right + extraHitHoriz,
                            bottom = rect.bottom
                        )
                    )
                },
            shape = CircleShape,
            color = dockBg,
            shadowElevation = 8.dp,
            border = borderStroke
        ) {
            AnimatedContent(
                targetState = isDraggingBlock,
                transitionSpec = {
                    (fadeIn(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
                        scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f))) togetherWith
                        (fadeOut(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
                            scaleOut(targetScale = 0.92f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)))
                },
                label = "dock_trash_morph"
            ) { dragging ->
                if (dragging) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .defaultMinSize(minWidth = 220.dp, minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isOverTrash) Icons.Rounded.DeleteForever else Icons.Rounded.DeleteOutline,
                            contentDescription = "Удалить элемент",
                            tint = trashContentColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isOverTrash) "Отпустите для удаления" else "Перетащите сюда, чтобы удалить",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = trashContentColor,
                            maxLines = 1
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDoneClick()
                            },
                            shape = CircleShape,
                            modifier = Modifier.height(46.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Готово",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleAddMenu()
                            },
                            shape = CircleShape,
                            modifier = Modifier.height(46.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isAddMenuOpen) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = if (isAddMenuOpen) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (availableToAddCount > 0) "Элемент ($availableToAddCount)" else "Элемент",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Выпадающее меню выбора элементов для добавления на главную с мини-превью каждого виджета.
 */
@Composable
fun AddDashboardBlockMenu(
    visible: Boolean,
    availableBlocks: List<DashboardBlockType>,
    isLayoutModified: Boolean,
    profile: StudentProfile,
    activeGpa: Double,
    meals: MealsBalance,
    recentMarks: List<MarkItem>,
    onSelectBlock: (DashboardBlockType) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (visible) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 84.dp),
        enter = fadeIn(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
            slideInVertically(spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 6 } +
            scaleIn(
                initialScale = 0.9f,
                transformOrigin = TransformOrigin(0.72f, 1f),
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)
            ),
        exit = fadeOut(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
            slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 6 } +
            scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(0.72f, 1f),
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)
            )
    ) {
        val menuShape = RoundedCornerShape(24.dp)
        Surface(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .heightIn(max = 430.dp)
                .cardBackdropBlur(menuShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = menuShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Добавить на главную",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (availableBlocks.isNotEmpty()) {
                                "Выберите элемент для добавления"
                            } else {
                                "Все доступные элементы уже на экране"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isLayoutModified) {
                        TextButton(onClick = {
                            onResetDefault()
                            onDismiss()
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Сброс")
                        }
                    }
                }

                if (availableBlocks.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Перетащите любой блок в корзину, чтобы убрать его с главного экрана",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = availableBlocks,
                            key = { it.name }
                        ) { block ->
                            DashboardAddMenuOptionCard(
                                block = block,
                                profile = profile,
                                activeGpa = activeGpa,
                                meals = meals,
                                recentMarks = recentMarks,
                                onClick = { onSelectBlock(block) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardAddMenuOptionCard(
    block: DashboardBlockType,
    profile: StudentProfile,
    activeGpa: Double,
    meals: MealsBalance,
    recentMarks: List<MarkItem>,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .expressiveBounceClick {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = dashboardBlockIcon(block),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = block.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Добавить",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(16.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

            // Концентрическое мини-превью блока (R_inner = 18 - 12 -> 10dp)
            DashboardBlockMiniPreview(
                block = block,
                profile = profile,
                activeGpa = activeGpa,
                meals = meals,
                recentMarks = recentMarks
            )
        }
    }
}

@Composable
private fun DashboardBlockMiniPreview(
    block: DashboardBlockType,
    profile: StudentProfile,
    activeGpa: Double,
    meals: MealsBalance,
    recentMarks: List<MarkItem>
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        when (block) {
            DashboardBlockType.RECENT_MARKS -> {
                val previewMarks = remember(recentMarks) {
                    if (recentMarks.isNotEmpty()) recentMarks.take(4)
                    else listOf(
                        MarkItem(id = "p1", subject = "Алгебра", value = 5, rawValue = "5", weight = 2.0, date = "Сегодня"),
                        MarkItem(id = "p2", subject = "Физика", value = 4, rawValue = "4", weight = 1.0, date = "Вчера"),
                        MarkItem(id = "p3", subject = "Информатика", value = 5, rawValue = "5", weight = 1.0, date = "Вчера")
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    previewMarks.take(3).forEach { m ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExpressiveMarkPlaque(
                                    mark = m,
                                    size = 24.dp,
                                    fontSize = 11.sp,
                                    cornerRadius = 7.dp
                                )
                                Text(
                                    text = m.subject.ifBlank { "Предмет" },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            DashboardBlockType.PROFILE_HEADER -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val display = ProfileNameFormatter.resolve(profile)
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(M3Cookie7Shape(7))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            display.initials.isNotBlank() -> Text(
                                text = display.initials,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            display.isError -> Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = display.name,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            else -> CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Column {
                        val firstName = ProfileNameFormatter.cleanPart(profile.firstName)
                        Text(
                            text = when {
                                firstName.isNotBlank() -> "Привет, $firstName!"
                                display.isError || display.isLoading -> display.name
                                else -> "Привет!"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (display.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.privacyCategoryBlur(
                                category = ru.mesh.expressive.data.model.PrivacyMaskCategory.NAME,
                                shape = RoundedCornerShape(6.dp),
                                blurRadius = 8.dp
                            )
                        )
                        Text(
                            text = profile.className.ifBlank { "10 «А» · Школа МЭШ" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.privacyCategoryBlur(
                                category = ru.mesh.expressive.data.model.PrivacyMaskCategory.SCHOOL,
                                shape = RoundedCornerShape(5.dp),
                                blurRadius = 8.dp
                            )
                        )
                    }
                }
            }

            DashboardBlockType.GPA_CARD -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ср. балл",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (activeGpa > 0.0) formatDecimal(activeGpa, 2) else "4.82",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ScoreGreen
                    )
                }
            }

            DashboardBlockType.MEALS_CARD -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Москвёнок",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${formatDecimal(meals.clientBalanceRub, 2)} ₽",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MoskvionokBlue
                    )
                }
            }

            DashboardBlockType.COLLEGE_STUDENT_CARD -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Badge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Студенческий · QR и билет",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            DashboardBlockType.COLLEGE_GRADEBOOK_CARD -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (profile.gradeBookNumber.isNotBlank()) {
                            "Зачётка № ${profile.gradeBookNumber}"
                        } else {
                            "Зачётка · Аттестация и ГИА"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            DashboardBlockType.SCHEDULE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "1",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = "Алгебра · 08:30 – 09:15",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "Сегодня",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            DashboardBlockType.HOMEWORK -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Assignment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Физика · Подготовиться к лабораторной",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            DashboardBlockType.VACATIONS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Ближайшие каникулы",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "Календарь",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun DashboardEditorDockDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        DashboardEditorDock(
            isDraggingBlock = false,
            isOverTrash = false,
            availableToAddCount = 2,
            isAddMenuOpen = false,
            onDoneClick = {},
            onToggleAddMenu = {},
            onTrashBoundsChanged = {}
        )
    }
}

@Preview
@Composable
fun DashboardEditorDockLightPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        DashboardEditorDock(
            isDraggingBlock = false,
            isOverTrash = false,
            availableToAddCount = 1,
            isAddMenuOpen = false,
            onDoneClick = {},
            onToggleAddMenu = {},
            onTrashBoundsChanged = {}
        )
    }
}

@Preview
@Composable
fun DashboardEditorTrashPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DashboardEditorDock(
                isDraggingBlock = true,
                isOverTrash = false,
                availableToAddCount = 1,
                isAddMenuOpen = false,
                onDoneClick = {},
                onToggleAddMenu = {},
                onTrashBoundsChanged = {}
            )
            DashboardEditorDock(
                isDraggingBlock = true,
                isOverTrash = true,
                availableToAddCount = 1,
                isAddMenuOpen = false,
                onDoneClick = {},
                onToggleAddMenu = {},
                onTrashBoundsChanged = {}
            )
        }
    }
}

@Preview
@Composable
fun AddDashboardBlockMenuPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(540.dp)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.BottomCenter
        ) {
            AddDashboardBlockMenu(
                visible = true,
                availableBlocks = listOf(
                    DashboardBlockType.RECENT_MARKS,
                    DashboardBlockType.MEALS_CARD,
                    DashboardBlockType.VACATIONS
                ),
                isLayoutModified = true,
                profile = StudentProfile(firstName = "Александр", className = "10 «А»"),
                activeGpa = 4.82,
                meals = MealsBalance(clientBalanceRub = 450.50),
                recentMarks = listOf(
                    MarkItem(id = "1", subject = "Алгебра", value = 5, rawValue = "5", weight = 2.0, date = "Сегодня"),
                    MarkItem(id = "2", subject = "Физика", value = 4, rawValue = "4", weight = 1.0, date = "Вчера"),
                    MarkItem(id = "3", subject = "История", value = 5, rawValue = "5", weight = 1.0, date = "Вчера")
                ),
                onSelectBlock = {},
                onResetDefault = {},
                onDismiss = {}
            )
            DashboardEditorDock(
                isDraggingBlock = false,
                isOverTrash = false,
                availableToAddCount = 3,
                isAddMenuOpen = true,
                onDoneClick = {},
                onToggleAddMenu = {},
                onTrashBoundsChanged = {},
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Preview
@Composable
fun RecentMarksSectionPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(16.dp)) {
                RecentMarksDashboardSection(
                    recentMarks = listOf(
                        MarkItem(id = "1", subject = "Алгебра и начала анализа", value = 5, rawValue = "5", weight = 2.0, date = "2026-12-01"),
                        MarkItem(id = "2", subject = "Физика", value = 4, rawValue = "4", weight = 1.0, date = "2026-11-30"),
                        MarkItem(id = "3", subject = "Информатика", value = 5, rawValue = "5", isPoint = true, date = "2026-11-29")
                    ),
                    isEditMode = false,
                    onMarkClick = {},
                    onNavigateToMarks = {}
                )
            }
        }
    }
}

private fun formatDecimal(value: Double, decimals: Int): String {
    var factor = 1L
    repeat(decimals) { factor *= 10L }
    val rounded = kotlin.math.round(value * factor).toLong()
    val sign = if (rounded < 0) "-" else ""
    val absVal = kotlin.math.abs(rounded)
    val intPart = absVal / factor
    val fracPart = (absVal % factor).toString().padStart(decimals, '0')
    return if (decimals > 0) "$sign$intPart.$fracPart" else "$sign$intPart"
}
