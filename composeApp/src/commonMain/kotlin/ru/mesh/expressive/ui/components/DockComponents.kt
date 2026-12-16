package ru.mesh.expressive.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ru.mesh.expressive.ui.theme.LocalIsDarkTheme
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import ru.mesh.expressive.ui.viewmodel.MainTab
import kotlin.math.abs
import kotlin.math.roundToInt

private val SymbolHome: ImageVector by lazy {
    ImageVector.Builder(
        name = "SymbolHome",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = addPathNodes(
                "M4,19 V10 Q4,9.525 4.213,9.1 Q4.425,8.675 4.8,8.4 L10.8,3.9 Q11.325,3.5 12,3.5 Q12.675,3.5 13.2,3.9 L19.2,8.4 Q19.575,8.675 19.788,9.1 Q20,9.525 20,10 V19 Q20,19.825 19.413,20.413 Q18.825,21 18,21 H15 Q14.575,21 14.288,20.712 Q14,20.425 14,20 V15 Q14,14.575 13.712,14.288 Q13.425,14 13,14 H11 Q10.575,14 10.288,14.288 Q10,14.575 10,15 V20 Q10,20.425 9.712,20.713 Q9.425,21 9,21 H6 Q5.175,21 4.588,20.413 Q4,19.825 4,19 Z"
            ),
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero
        )
    }.build()
}

private val SymbolSettings: ImageVector by lazy {
    ImageVector.Builder(
        name = "SymbolSettings",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = addPathNodes(
                "M10.825,22 Q10.15,22 9.663,21.55 Q9.175,21.1 9.075,20.45 L8.85,18.8 Q8.525,18.675 8.238,18.5 Q7.95,18.325 7.675,18.125 L6.125,18.775 Q5.5,19.05 4.875,18.825 Q4.25,18.6 3.9,18.025 L2.725,15.975 Q2.375,15.4 2.525,14.75 Q2.675,14.1 3.2,13.675 L4.525,12.675 Q4.5,12.5 4.5,12.337 V11.662 Q4.5,11.5 4.525,11.325 L3.2,10.325 Q2.675,9.9 2.525,9.25 Q2.375,8.6 2.725,8.025 L3.9,5.975 Q4.25,5.4 4.875,5.175 Q5.5,4.95 6.125,5.225 L7.675,5.875 Q7.95,5.675 8.25,5.5 Q8.55,5.325 8.85,5.2 L9.075,3.55 Q9.175,2.9 9.663,2.45 Q10.15,2 10.825,2 H13.175 Q13.85,2 14.338,2.45 Q14.825,2.9 14.925,3.55 L15.15,5.2 Q15.475,5.325 15.763,5.5 Q16.05,5.675 16.325,5.875 L17.875,5.225 Q18.5,4.95 19.125,5.175 Q19.75,5.4 20.1,5.975 L21.275,8.025 Q21.625,8.6 21.475,9.25 Q21.325,9.9 20.8,10.325 L19.475,11.325 Q19.5,11.5 19.5,11.663 V12.337 Q19.5,12.5 19.45,12.675 L20.775,13.675 Q21.3,14.1 21.45,14.75 Q21.6,15.4 21.25,15.975 L20.05,18.025 Q19.7,18.6 19.075,18.825 Q18.45,19.05 17.825,18.775 L16.325,18.125 Q16.05,18.325 15.75,18.5 Q15.45,18.675 15.15,18.8 L14.925,20.45 Q14.825,21.1 14.338,21.55 Q13.85,22 13.175,22 H10.825 Z M11,20 H12.95 L13.3,17.45 Q14.025,17.25 14.65,16.888 Q15.275,16.525 15.8,16 L18.2,16.95 L19.15,15.25 L17.1,13.65 Q17.2,13.275 17.25,12.887 Q17.3,12.5 17.3,12.1 Q17.3,11.7 17.25,11.313 Q17.2,10.925 17.1,10.55 L19.15,8.95 L18.2,7.25 L15.8,8.25 Q15.275,7.7 14.65,7.35 Q14.025,7 13.3,6.8 L13,4 H11.05 L10.7,6.55 Q9.975,6.75 9.35,7.113 Q8.725,7.475 8.2,8 L5.8,7 L4.85,8.7 L6.9,10.25 Q6.8,10.625 6.75,11.025 Q6.7,11.425 6.7,11.85 Q6.7,12.275 6.75,12.663 Q6.8,13.05 6.9,13.4 L4.85,15 L5.8,16.7 L8.2,15.75 Q8.725,16.3 9.35,16.65 Q9.975,17 10.7,17.2 L11,20 Z M11.95,15.5 Q13.4,15.5 14.425,14.475 Q15.45,13.45 15.45,12 Q15.45,10.55 14.425,9.525 Q13.4,8.5 11.95,8.5 Q10.475,8.5 9.462,9.525 Q8.45,10.55 8.45,12 Q8.45,13.45 9.462,14.475 Q10.475,15.5 11.95,15.5 Z M11.95,13.5 Q11.325,13.5 10.888,13.063 Q10.45,12.625 10.45,12 Q10.45,11.375 10.888,10.938 Q11.325,10.5 11.95,10.5 Q12.575,10.5 13.013,10.938 Q13.45,11.375 13.45,12 Q13.45,12.625 13.013,13.063 Q12.575,13.5 11.95,13.5 Z"
            ),
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd
        )
    }.build()
}

fun mainTabMeta(tab: MainTab): Triple<ImageVector, ImageVector, String> {
    return when (tab) {
        MainTab.DASHBOARD -> Triple(SymbolHome, SymbolHome, "Главная")
        MainTab.SCHEDULE -> Triple(Icons.Rounded.CalendarMonth, Icons.Rounded.CalendarMonth, "Уроки")
        MainTab.HOMEWORK -> Triple(Icons.Rounded.Assignment, Icons.Rounded.Assignment, "ДЗ")
        MainTab.MARKS -> Triple(Icons.Rounded.BarChart, Icons.Rounded.BarChart, "Оценки")
        MainTab.EXAMS -> Triple(Icons.Rounded.School, Icons.Rounded.School, "Экзамены")
        MainTab.GIFTS -> Triple(Icons.Rounded.CardGiftcard, Icons.Rounded.CardGiftcard, "Подарки")
        MainTab.TOURNAMENTS -> Triple(Icons.Rounded.EmojiEvents, Icons.Rounded.EmojiEvents, "Турниры")
        MainTab.RATING -> Triple(Icons.Rounded.EmojiEvents, Icons.Rounded.EmojiEvents, "Рейтинг")
        MainTab.CLASSMATES -> Triple(Icons.Rounded.Groups, Icons.Rounded.Groups, "Класс")
        MainTab.CIRCLES -> Triple(Icons.Rounded.Explore, Icons.Rounded.Explore, "Кружки")
        MainTab.SOFT_SKILLS -> Triple(Icons.Rounded.Psychology, Icons.Rounded.Psychology, "Навыки")
        MainTab.WORKBOOK -> Triple(Icons.Rounded.AutoStories, Icons.Rounded.AutoStories, "Тетрадь")
        MainTab.ATTENDANCE -> Triple(Icons.Rounded.CheckCircle, Icons.Rounded.CheckCircle, "Визиты")
        MainTab.MEALS -> Triple(Icons.Rounded.Restaurant, Icons.Rounded.Restaurant, "Питание")
        MainTab.MOSKVENOK -> Triple(Icons.Rounded.Badge, Icons.Rounded.Badge, "Москвёнок")
        MainTab.EVENTS_FEED -> Triple(Icons.Rounded.Notifications, Icons.Rounded.Notifications, "События")
        MainTab.PORTFOLIO -> Triple(Icons.Rounded.MilitaryTech, Icons.Rounded.MilitaryTech, "Портфолио")
        MainTab.GRADEBOOK -> Triple(Icons.Rounded.MenuBook, Icons.Rounded.MenuBook, "Зачётка")
        MainTab.STUDENT_CARD -> Triple(Icons.Rounded.Badge, Icons.Rounded.Badge, "Студенческий")
        MainTab.SETTINGS -> Triple(SymbolSettings, SymbolSettings, "Настройки")
        MainTab.AUTH -> Triple(Icons.Rounded.AccountCircle, Icons.Rounded.AccountCircle, "Вход")
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpressiveCapsuleDock(
    currentTab: MainTab,
    tabs: List<MainTab>,
    onTabSelected: (MainTab) -> Unit,
    rightAction: String = "SETTINGS",
    dockOpacity: Float = 1f,
    onRightActionClick: () -> Unit = {},
    onRightActionLongClick: (() -> Unit)? = null,
    rightActionMenuContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (tabs.isEmpty()) return

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val currentTabState by rememberUpdatedState(currentTab)
    val onTabSelectedState by rememberUpdatedState(onTabSelected)
    val tabsState by rememberUpdatedState(tabs)
    var dockWidth by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val spatialSpring = remember { spring<Float>(dampingRatio = 0.9f, stiffness = 700f) }
    val dpSpatialSpring = remember { spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.9f, stiffness = 700f) }
    val effectColorSpring = remember { spring<Color>(dampingRatio = 1.0f, stiffness = 1600f) }
    val effectFloatSpring = remember { spring<Float>(dampingRatio = 1.0f, stiffness = 1600f) }

    val wallpaperState = LocalBlurredWallpaper.current
    val isDarkTheme = LocalIsDarkTheme.current
    val isGlassDock = wallpaperState.bitmap != null
    val effectiveDockAlpha = if (isGlassDock) (dockOpacity * 0.65f).coerceIn(0.28f, 0.68f) else dockOpacity

    val borderStroke = if (isGlassDock) {
        BorderStroke(
            width = 1.dp,
            color = Color.White.copy(alpha = if (isDarkTheme) 0.18f else 0.45f)
        )
    } else {
        BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
        )
    }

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
                .weight(1f, fill = false)
                .height(62.dp)
                .liveDockBackdropBlur(CircleShape)
                .onGloballyPositioned { coords ->
                    dockWidth = coords.size.width.toFloat()
                }
                .pointerInput(tabs.size) {
                    val dragThresholdPx = density.run { 10.dp.toPx() }
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val touchStartX = down.position.x
                            var dragActive = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break

                                val dx = change.position.x - touchStartX
                                val uptime = change.uptimeMillis - down.uptimeMillis

                                if (!dragActive && (uptime > 150L || abs(dx) > dragThresholdPx)) {
                                    dragActive = true
                                    isDragging = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }

                                if (dragActive) {
                                    change.consume()
                                    val activeTabs = tabsState
                                    if (dockWidth > 0f && activeTabs.isNotEmpty()) {
                                        val slotWidth = dockWidth / activeTabs.size.toFloat()
                                        val slotIndex = (change.position.x / slotWidth)
                                            .toInt()
                                            .coerceIn(0, activeTabs.lastIndex)
                                        val targetTab = activeTabs[slotIndex]
                                        if (targetTab != currentTabState) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onTabSelectedState(targetTab)
                                        }
                                    }
                                }
                            }

                            if (dragActive) {
                                isDragging = false
                            }
                        }
                    }
                },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = effectiveDockAlpha),
            shadowElevation = if (dockOpacity >= 0.99f && !isGlassDock) 6.dp else 0.dp,
            border = borderStroke
        ) {
            BoxWithConstraints(
                modifier = Modifier.height(62.dp),
                contentAlignment = Alignment.Center
            ) {
                val innerHorizontalPadding = 8.dp
                val slotSpacing = 2.dp
                val slotMinWidth = if (tabs.size >= 5) 34.dp else 48.dp
                val unselectedCount = (tabs.size - 1).coerceAtLeast(0)
                val totalGaps = slotSpacing * unselectedCount
                val maxSelectedWidth = (maxWidth - innerHorizontalPadding * 2 - totalGaps - slotMinWidth * unselectedCount)
                    .coerceAtLeast(slotMinWidth)

                Row(
                    modifier = Modifier.padding(horizontal = innerHorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(slotSpacing),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        val isSelected = currentTab == tab
                        val (activeIcon, inactiveIcon, label) = remember(tab) { mainTabMeta(tab) }

                        val pillColor by animateColorAsState(
                            targetValue = when {
                                isSelected && isGlassDock -> Color.Transparent
                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f)
                                else -> Color.Transparent
                            },
                            animationSpec = effectColorSpring,
                            label = "capsulePillColor_${tab.name}"
                        )
                        val contentColor by animateColorAsState(
                            targetValue = when {
                                isSelected && isGlassDock -> MaterialTheme.colorScheme.onSurface
                                isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = effectColorSpring,
                            label = "capsuleContentColor_${tab.name}"
                        )
                        val targetHorizontalPadding = if (tabs.size >= 5) 9.dp else 14.dp
                        val horizontalPadding by animateDpAsState(
                            targetValue = if (isSelected) targetHorizontalPadding else 0.dp,
                            animationSpec = dpSpatialSpring,
                            label = "capsulePad_${tab.name}"
                        )
                        val activeScale by animateFloatAsState(
                            targetValue = if (isSelected && isDragging) 1.04f else 1f,
                            animationSpec = spatialSpring,
                            label = "capsuleScale_${tab.name}"
                        )

                        val slotWidthModifier = if (isSelected) {
                            Modifier.widthIn(min = slotMinWidth, max = maxSelectedWidth)
                        } else {
                            Modifier.width(slotMinWidth)
                        }

                        val pillGlassBrush = if (isSelected && isGlassDock) {
                            val topSheen = if (isDarkTheme) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.80f)
                            val midGlow = MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme) 0.26f else 0.18f)
                            val botSheen = if (isDarkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.48f)
                            Brush.verticalGradient(listOf(topSheen, midGlow, botSheen))
                        } else null

                        val pillRimBrush = if (isSelected && isGlassDock) {
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (isDarkTheme) 0.50f else 0.90f),
                                    Color.White.copy(alpha = if (isDarkTheme) 0.16f else 0.35f),
                                    Color.White.copy(alpha = if (isDarkTheme) 0.28f else 0.65f)
                                )
                            )
                        } else null

                        Surface(
                            modifier = slotWidthModifier
                                .height(46.dp)
                                .graphicsLayer {
                                    scaleX = activeScale
                                    scaleY = activeScale
                                }
                                .clip(CircleShape)
                                .then(
                                    if (pillGlassBrush != null) Modifier.background(pillGlassBrush, CircleShape)
                                    else Modifier
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTabSelected(tab)
                                },
                            shape = CircleShape,
                            color = pillColor,
                            border = pillRimBrush?.let { BorderStroke(1.2.dp, it) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = slotMinWidth, minHeight = 46.dp)
                                    .padding(horizontal = horizontalPadding.coerceAtLeast(0.dp)),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) activeIcon else inactiveIcon,
                                    contentDescription = label,
                                    tint = contentColor,
                                    modifier = Modifier.size(if (tabs.size >= 5) 20.dp else 22.dp)
                                )
                                AnimatedVisibility(
                                    visible = isSelected,
                                    enter = fadeIn(animationSpec = effectFloatSpring) +
                                        expandHorizontally(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)),
                                    exit = fadeOut(animationSpec = effectFloatSpring) +
                                        shrinkHorizontally(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(modifier = Modifier.width(if (tabs.size >= 5) 4.dp else 6.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = contentColor,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rightAction != "NONE") {
            Spacer(modifier = Modifier.width(10.dp))

            val (actionIcon, actionDesc) = when (rightAction) {
                "SEARCH" -> Icons.Rounded.Search to "Поиск"
                "DRAWER" -> Icons.Rounded.Menu to "Меню"
                else -> SymbolSettings to "Настройки"
            }

            Box {
                Surface(
                    modifier = Modifier
                        .size(62.dp)
                        .liveDockBackdropBlur(CircleShape),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = effectiveDockAlpha),
                    shadowElevation = if (dockOpacity >= 0.99f && !isGlassDock) 6.dp else 0.dp,
                    border = borderStroke
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRightActionClick()
                                },
                                onLongClick = onRightActionLongClick?.let { longClick ->
                                    {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        longClick()
                                    }
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = actionDesc,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                rightActionMenuContent()
            }
        }
    }
}

@Composable
fun <T> ExpressiveLiquidGlassPillSelector(
    items: List<T>,
    selectedItem: T?,
    onItemSelected: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    icon: ((T) -> ImageVector)? = null,
    showCheckmark: Boolean = true,
    showIndicatorDot: ((T) -> Boolean)? = null,
    scrollable: Boolean = true,
    useBackdropBlur: Boolean = true
) {
    val isDarkTheme = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val itemBounds = remember(items.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val selectedIndex = items.indexOf(selectedItem)
    val targetBounds = if (selectedIndex >= 0) itemBounds[selectedIndex] else null

    val pillOffsetPx by animateFloatAsState(
        targetValue = targetBounds?.first ?: 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "lgPillOffset"
    )
    val pillWidthPx by animateFloatAsState(
        targetValue = targetBounds?.second ?: 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "lgPillWidth"
    )

    val topSheen = if (isDarkTheme) Color.White.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.84f)
    val midGlow = MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme) 0.28f else 0.20f)
    val botSheen = if (isDarkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.50f)
    val pillGlassBrush = Brush.verticalGradient(listOf(topSheen, midGlow, botSheen))
    val pillRimBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (isDarkTheme) 0.58f else 0.94f),
            Color.White.copy(alpha = if (isDarkTheme) 0.16f else 0.35f),
            Color.White.copy(alpha = if (isDarkTheme) 0.32f else 0.68f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(CircleShape)
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                    alpha = when {
                        useBackdropBlur && isDarkTheme -> 0.28f
                        useBackdropBlur -> 0.44f
                        isDarkTheme -> 0.42f
                        else -> 0.62f
                    }
                ),
                CircleShape
            )
            .border(
                1.dp,
                Color.White.copy(alpha = if (isDarkTheme) 0.18f else 0.42f),
                CircleShape
            )
    ) {
        val useScroll = scrollable && items.size > 3
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useScroll) Modifier.horizontalScroll(scrollState) else Modifier)
                .padding(horizontal = 5.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (selectedIndex >= 0 && pillWidthPx > 1f) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(pillOffsetPx.roundToInt(), 0) }
                        .width(with(density) { pillWidthPx.toDp() })
                        .height(40.dp)
                        .background(pillGlassBrush, CircleShape)
                        .border(1.2.dp, pillRimBrush, CircleShape)
                )
            }

            Row(
                modifier = if (useScroll) Modifier.fillMaxHeight() else Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = item == selectedItem
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
                        label = "lgPillFg_$index"
                    )
                    val itemIcon = icon?.invoke(item)
                    val hasDot = showIndicatorDot?.invoke(item) == true

                    Box(
                        modifier = (if (useScroll) Modifier else Modifier.weight(1f))
                            .height(40.dp)
                            .onGloballyPositioned { coords ->
                                val next = coords.positionInParent().x to coords.size.width.toFloat()
                                if (itemBounds[index] != next) {
                                    itemBounds[index] = next
                                }
                            }
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onItemSelected(item)
                            }
                            .padding(horizontal = if (useScroll) 14.dp else 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (useScroll) 6.dp else 4.dp)
                        ) {
                            if (itemIcon != null) {
                                Icon(
                                    imageVector = itemIcon,
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                AnimatedVisibility(
                                    visible = isSelected && showCheckmark,
                                    enter = fadeIn() + expandHorizontally(),
                                    exit = fadeOut() + shrinkHorizontally()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Text(
                                text = label(item),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            if (hasDot) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun CapsuleDockDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        ExpressiveCapsuleDock(
            currentTab = MainTab.DASHBOARD,
            tabs = listOf(MainTab.DASHBOARD, MainTab.SCHEDULE, MainTab.HOMEWORK, MainTab.MARKS),
            onTabSelected = {},
            rightAction = "SETTINGS",
            onRightActionClick = {}
        )
    }
}

@Preview
@Composable
fun CapsuleDockLightPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        ExpressiveCapsuleDock(
            currentTab = MainTab.MARKS,
            tabs = listOf(MainTab.DASHBOARD, MainTab.SCHEDULE, MainTab.HOMEWORK, MainTab.MARKS),
            onTabSelected = {},
            rightAction = "SEARCH",
            onRightActionClick = {}
        )
    }
}
