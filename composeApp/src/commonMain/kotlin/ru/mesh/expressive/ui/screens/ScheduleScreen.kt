package ru.mesh.expressive.ui.screens

import ru.mesh.expressive.ui.components.ExpressiveIconButton

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mesh.expressive.data.model.AttendanceType
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.PrivacyMaskCategory
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.expressiveBounceClick
import ru.mesh.expressive.ui.components.formatWeightSuperscript
import ru.mesh.expressive.ui.components.privacyCategoryBlur
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import ru.mesh.expressive.ui.components.searchHighlight
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import ru.mesh.expressive.util.CollegeArrivalPair
import ru.mesh.expressive.util.CollegeScheduleUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class CollegeCornerShapeKind {
    STAR,
    DIAMOND,
    TRIANGLE
}

@Composable
fun CollegeCornerShapeIcon(
    kind: CollegeCornerShapeKind,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val outerR = minOf(w, h) / 2f
        val path = Path()
        when (kind) {
            CollegeCornerShapeKind.STAR -> {
                val innerR = outerR * 0.44f
                for (i in 0 until 10) {
                    val angle = -PI / 2.0 + i * (PI / 5.0)
                    val r = if (i % 2 == 0) outerR else innerR
                    val x = cx + (r * cos(angle)).toFloat()
                    val y = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            CollegeCornerShapeKind.DIAMOND -> {
                path.moveTo(cx, cy - outerR)
                path.lineTo(cx + outerR * 0.85f, cy)
                path.lineTo(cx, cy + outerR)
                path.lineTo(cx - outerR * 0.85f, cy)
                path.close()
            }
            CollegeCornerShapeKind.TRIANGLE -> {
                path.moveTo(cx, cy - outerR)
                path.lineTo(cx + outerR * 0.92f, cy + outerR * 0.82f)
                path.lineTo(cx - outerR * 0.92f, cy + outerR * 0.82f)
                path.close()
            }
        }
        drawPath(path = path, color = color)
    }
}

@Composable
private fun CollegeLegendChip(
    kind: CollegeCornerShapeKind,
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CollegeCornerShapeIcon(
            kind = kind,
            color = color,
            modifier = Modifier.size(8.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleScreen(viewModel: MeshMainViewModel) {
    val haptic = LocalHapticFeedback.current
    val weekSchedule by viewModel.weekSchedule.collectAsState()
    val scheduleToday by viewModel.scheduleToday.collectAsState()
    val scheduleTomorrow by viewModel.scheduleTomorrow.collectAsState()
    val isCompactSchedule by viewModel.isCompactSchedule.collectAsState()
    val hideExtraActivities by viewModel.hideExtraActivities.collectAsState()
    val showScheduleRoom by viewModel.showScheduleRoom.collectAsState()
    val showScheduleReplacement by viewModel.showScheduleReplacement.collectAsState()
    val showScheduleTeacher by viewModel.showScheduleTeacher.collectAsState()
    val showCollegeIcons by viewModel.showCollegeIcons.collectAsState()
    val mergeCollegePairs by viewModel.mergeCollegePairs.collectAsState()
    var showScheduleDisplaySheet by remember { mutableStateOf(false) }
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isCollegeRegion by viewModel.isCollegeRegion.collectAsState()
    val isCollegeMode = isCollegeRegion || viewModel.sessionManager.epguIsCollege
    val customClubs by viewModel.customClubs.collectAsState()

    data class DaySelectorItem(
        val dayIndex: Int,
        val dayName: String,
        val dayNumber: String,
        val dateStr: String,
        val isToday: Boolean
    )

    val todayDate = remember {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    }
    val todayDow = todayDate.dayOfWeek
    val todayDateStr = remember(todayDate) { todayDate.toString() }

    val isSunday = todayDow == DayOfWeek.SUNDAY
    val isNextWeekAuto = remember(isSunday, weekSchedule) {
        if (isSunday) {
            true
        } else if (todayDow == DayOfWeek.SATURDAY) {
            val saturdayLessons = weekSchedule[todayDateStr]
            saturdayLessons.isNullOrEmpty()
        } else {
            false
        }
    }

    var weekOffset by rememberSaveable { mutableIntStateOf(if (isNextWeekAuto) 1 else 0) }

    val weekDays = remember(weekOffset, todayDate) {
        val daysSinceMonday = todayDate.dayOfWeek.ordinal
        var cursor = todayDate.minus(daysSinceMonday, DateTimeUnit.DAY)
        if (weekOffset != 0) {
            cursor = cursor.plus(weekOffset * 7, DateTimeUnit.DAY)
        }
        val dayNames = listOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ")

        (0 until 6).map { i ->
            val dateStr = cursor.toString()
            val dayNum = cursor.dayOfMonth.toString()
            val item = DaySelectorItem(
                dayIndex = i,
                dayName = dayNames[i],
                dayNumber = dayNum,
                dateStr = dateStr,
                isToday = dateStr == todayDateStr
            )
            cursor = cursor.plus(1, DateTimeUnit.DAY)
            item
        }
    }

    // Автоматическая подгрузка расписания уроков для выбранной недели, если данных еще нет в кэше
    LaunchedEffect(weekOffset) {
        val firstDate = weekDays.firstOrNull()?.dateStr ?: return@LaunchedEffect
        val lastDate = weekDays.lastOrNull()?.dateStr ?: return@LaunchedEffect
        val isAlreadyCached = weekDays.all { weekSchedule.containsKey(it.dateStr) }
        if (!isAlreadyCached) {
            viewModel.loadScheduleForDates(firstDate, lastDate)
        }
    }

    val currentMonthYear = remember(weekDays, todayDate) {
        val firstDateStr = weekDays.firstOrNull()?.dateStr ?: ""
        val parsed = try { LocalDate.parse(firstDateStr) } catch (_: Exception) { todayDate }
        val month = when (parsed.month) {
            Month.JANUARY -> "Январь"
            Month.FEBRUARY -> "Февраль"
            Month.MARCH -> "Март"
            Month.APRIL -> "Апрель"
            Month.MAY -> "Май"
            Month.JUNE -> "Июнь"
            Month.JULY -> "Июль"
            Month.AUGUST -> "Август"
            Month.SEPTEMBER -> "Сентябрь"
            Month.OCTOBER -> "Октябрь"
            Month.NOVEMBER -> "Ноябрь"
            Month.DECEMBER -> "Декабрь"
            else -> ""
        }
        "$month ${parsed.year}"
    }

    val hideEmptyScheduleDays by viewModel.hideEmptyScheduleDays.collectAsState()

    val displayedWeekDays = remember(weekDays, weekSchedule, hideEmptyScheduleDays, hideExtraActivities) {
        if (!hideEmptyScheduleDays) weekDays
        else {
            weekDays.filter { day ->
                val dayLessons = weekSchedule[day.dateStr].orEmpty()
                val visibleLessons = if (hideExtraActivities) dayLessons.filterNot { it.isExtraActivity } else dayLessons
                day.isToday || visibleLessons.isNotEmpty()
            }.ifEmpty { weekDays }
        }
    }

    val daysDates = remember(weekDays) {
        weekDays.map { it.dateStr }
    }

    val todayDayOfWeekIndex = remember(todayDate) {
        todayDate.dayOfWeek.ordinal.coerceIn(0, 5)
    }

    val defaultSelectedDayIndex = remember(weekOffset, scheduleToday, isSunday) {
        if (isSunday) {
            0 // В воскресенье всегда выбираем понедельник
        } else if (weekOffset == 0) {
            val isTomorrow = viewModel.computeSmartDefaultDay(scheduleToday) == ru.mesh.expressive.ui.viewmodel.DashboardDay.TOMORROW
            if (isTomorrow && todayDayOfWeekIndex < 5) {
                todayDayOfWeekIndex + 1
            } else {
                todayDayOfWeekIndex
            }
        } else {
            0
        }
    }

    var selectedDayIndex by rememberSaveable { mutableIntStateOf(defaultSelectedDayIndex) }
    var userManuallySelectedDay by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(defaultSelectedDayIndex) {
        if (!userManuallySelectedDay) {
            selectedDayIndex = defaultSelectedDayIndex
        }
    }

    LaunchedEffect(displayedWeekDays) {
        if (displayedWeekDays.isNotEmpty() && displayedWeekDays.none { it.dayIndex == selectedDayIndex }) {
            selectedDayIndex = displayedWeekDays.first().dayIndex
        }
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pendingScheduleSubjectScroll by viewModel.pendingScheduleSubjectScroll.collectAsState()
    var highlightedLessonSubject by remember { mutableStateOf<String?>(null) }

    val tomorrowDateStr = remember(todayDate) {
        todayDate.plus(1, DateTimeUnit.DAY).toString()
    }

    LaunchedEffect(pendingScheduleSubjectScroll, scheduleToday, scheduleTomorrow, selectedDayIndex, isCollegeMode, mergeCollegePairs, hideExtraActivities, customClubs) {
        val targetSubj = pendingScheduleSubjectScroll ?: return@LaunchedEffect
        val todayBase = if (hideExtraActivities) scheduleToday.filterNot { it.isExtraActivity } else scheduleToday
        val todayPairs = if (isCollegeMode && mergeCollegePairs) CollegeScheduleUtils.mergeConsecutiveCollegePairs(todayBase) else todayBase
        val todayDisplay = CollegeScheduleUtils.mergeScheduleWithCustomClubs(todayPairs, todayDateStr, customClubs)

        val tomorrowBase = if (hideExtraActivities) scheduleTomorrow.filterNot { it.isExtraActivity } else scheduleTomorrow
        val tomorrowPairs = if (isCollegeMode && mergeCollegePairs) CollegeScheduleUtils.mergeConsecutiveCollegePairs(tomorrowBase) else tomorrowBase
        val tomorrowDisplay = CollegeScheduleUtils.mergeScheduleWithCustomClubs(tomorrowPairs, tomorrowDateStr, customClubs)

        val inToday = todayDisplay.indexOfFirst { it.subject.equals(targetSubj, ignoreCase = true) }
        val inTomorrow = tomorrowDisplay.indexOfFirst { it.subject.equals(targetSubj, ignoreCase = true) }
        if (inToday >= 0 && selectedDayIndex != todayDayOfWeekIndex) {
            userManuallySelectedDay = true
            weekOffset = 0
            selectedDayIndex = todayDayOfWeekIndex
            return@LaunchedEffect
        } else if (inToday < 0 && inTomorrow >= 0 && selectedDayIndex != (todayDayOfWeekIndex + 1).coerceAtMost(5)) {
            userManuallySelectedDay = true
            weekOffset = 0
            selectedDayIndex = (todayDayOfWeekIndex + 1).coerceAtMost(5)
            return@LaunchedEffect
        }
        val idx = when {
            inToday >= 0 && selectedDayIndex == todayDayOfWeekIndex -> inToday
            inTomorrow >= 0 -> inTomorrow
            else -> -1
        }
        if (idx >= 0) {
            highlightedLessonSubject = targetSubj
            listState.animateScrollToItem(1 + idx)
        }
        viewModel.clearPendingScheduleSubjectScroll()
    }

    LaunchedEffect(highlightedLessonSubject) {
        if (highlightedLessonSubject != null) {
            kotlinx.coroutines.delay(1600)
            highlightedLessonSubject = null
        }
    }

    ExpressivePullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.refreshData() },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
        ) {
            // Compact Weekly Calendar Strip (Chips)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        // Month, Week Navigation & Quick Today Action Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = currentMonthYear,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Spacer(modifier = Modifier.width(4.dp))
                                ExpressiveIconButton(tooltipText = "Предыдущая неделя", onClick = {
                                        weekOffset--
                                        userManuallySelectedDay = true
                                        selectedDayIndex = 0
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronLeft,
                                        contentDescription = "Предыдущая неделя",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ExpressiveIconButton(tooltipText = "Следующая неделя", onClick = {
                                        weekOffset++
                                        userManuallySelectedDay = true
                                        selectedDayIndex = 0
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "Следующая неделя",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val isCurrentActiveWeek = weekOffset == (if (isNextWeekAuto) 1 else 0)
                                val isCurrentActiveDay = if (isSunday) selectedDayIndex == 0 else selectedDayIndex == todayDayOfWeekIndex
                                if (!isCurrentActiveWeek || !isCurrentActiveDay) {
                                    Surface(
                                        shape = PillShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .clip(PillShape)
                                            .expressiveBounceClick {
                                                weekOffset = if (isNextWeekAuto) 1 else 0
                                                userManuallySelectedDay = false
                                                selectedDayIndex = defaultSelectedDayIndex
                                            }
                                    ) {
                                        Text(
                                            text = if (isSunday) "К след. ПН" else if (!isCurrentActiveWeek) "К текущей" else "Сегодня",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                ExpressiveIconButton(
                                    tooltipText = "Отображение расписания",
                                    shape = CircleShape,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    onClick = { showScheduleDisplaySheet = true },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "Отображение расписания",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Material 3 Connected Button Group for Weekdays (Пн–Сб)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            displayedWeekDays.forEachIndexed { index, day ->
                                val isSelected = day.dayIndex == selectedDayIndex
                                val isFirst = index == 0
                                val isLast = index == displayedWeekDays.size - 1
                                val isToday = day.isToday
                                val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
                                val collegeBadge = if (isCollegeMode) {
                                    val dayRaw = weekSchedule[day.dateStr]
                                        ?: if (weekOffset == 0 && !isSunday) {
                                            when (day.dayIndex) {
                                                todayDayOfWeekIndex -> scheduleToday
                                                todayDayOfWeekIndex + 1 -> scheduleTomorrow
                                                else -> emptyList()
                                            }
                                        } else emptyList()
                                    CollegeScheduleUtils.analyzeCollegeDay(day.dateStr, dayRaw)
                                } else null
                                val isCollegeMonday = false

                                val shape: Shape = when {
                                    displayedWeekDays.size == 1 -> RoundedCornerShape(percent = 50)
                                    isFirst -> RoundedCornerShape(
                                        topStart = CornerSize(50),
                                        bottomStart = CornerSize(50),
                                        topEnd = CornerSize(8.dp),
                                        bottomEnd = CornerSize(8.dp)
                                    )
                                    isLast -> RoundedCornerShape(
                                        topStart = CornerSize(8.dp),
                                        bottomStart = CornerSize(8.dp),
                                        topEnd = CornerSize(50),
                                        bottomEnd = CornerSize(50)
                                    )
                                    else -> RoundedCornerShape(8.dp)
                                }

                                val chipBgColor by animateColorAsState(
                                    targetValue = when {
                                        isSelected && isCollegeMonday -> MaterialTheme.colorScheme.tertiary
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        isCollegeMonday -> MaterialTheme.colorScheme.tertiaryContainer
                                        isToday -> if (isDark) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                                        else -> if (isDark) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f),
                                    label = "chipBg"
                                )

                                val dayNameColor by animateColorAsState(
                                    targetValue = when {
                                        isSelected && isCollegeMonday -> MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.88f)
                                        isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                        isCollegeMonday -> MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f)
                                        isToday -> if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    label = "dayNameColor"
                                )

                                val dayNumColor by animateColorAsState(
                                    targetValue = when {
                                        isSelected && isCollegeMonday -> MaterialTheme.colorScheme.onTertiary
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isCollegeMonday -> MaterialTheme.colorScheme.onTertiaryContainer
                                        isToday -> if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    label = "dayNumColor"
                                )

                                val mondayBorder = if (isCollegeMonday && !isSelected) {
                                    BorderStroke(1.2.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f))
                                } else null

                                val topLeftShapeKind = when (collegeBadge?.arrivalPair) {
                                    CollegeArrivalPair.SECOND -> CollegeCornerShapeKind.STAR
                                    CollegeArrivalPair.THIRD -> CollegeCornerShapeKind.DIAMOND
                                    CollegeArrivalPair.FOURTH_PLUS -> CollegeCornerShapeKind.TRIANGLE
                                    else -> null
                                }
                                val hasFewerPairsBadge = collegeBadge?.hasFewerPairs == true

                                val topLeftBadgeColor = when {
                                    isSelected && isCollegeMonday -> MaterialTheme.colorScheme.onTertiary
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isCollegeMonday -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                val bottomRightBadgeColor = when {
                                    isSelected && isCollegeMonday -> MaterialTheme.colorScheme.onTertiary
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isCollegeMonday -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.tertiary
                                }

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(if (isCollegeMode) 46.dp else 40.dp)
                                        .clip(shape)
                                        .clickable {
                                            if (!isSelected) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                userManuallySelectedDay = true
                                                selectedDayIndex = day.dayIndex
                                            }
                                        },
                                    shape = shape,
                                    color = chipBgColor,
                                    border = mondayBorder
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (showCollegeIcons && topLeftShapeKind != null) {
                                            CollegeCornerShapeIcon(
                                                kind = topLeftShapeKind,
                                                color = topLeftBadgeColor,
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(start = 5.dp, top = 4.dp)
                                                    .size(7.dp)
                                            )
                                        }
                                        if (showCollegeIcons && hasFewerPairsBadge) {
                                            CollegeCornerShapeIcon(
                                                kind = CollegeCornerShapeKind.STAR,
                                                color = bottomRightBadgeColor,
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(end = 5.dp, bottom = 4.dp)
                                                    .size(7.dp)
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            if (isToday && !isSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isCollegeMonday) MaterialTheme.colorScheme.tertiary
                                                            else MaterialTheme.colorScheme.primary
                                                        )
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                            }
                                            Text(
                                                text = day.dayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected || isToday || isCollegeMonday) FontWeight.Bold else FontWeight.Medium,
                                                color = dayNameColor
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = day.dayNumber,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = dayNumColor
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isCollegeMode && showCollegeIcons) {
                            Spacer(modifier = Modifier.height(7.dp))
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CollegeLegendChip(
                                    kind = CollegeCornerShapeKind.STAR,
                                    color = MaterialTheme.colorScheme.primary,
                                    label = "к 2-й паре"
                                )
                                CollegeLegendChip(
                                    kind = CollegeCornerShapeKind.DIAMOND,
                                    color = MaterialTheme.colorScheme.primary,
                                    label = "к 3-й паре"
                                )
                                CollegeLegendChip(
                                    kind = CollegeCornerShapeKind.TRIANGLE,
                                    color = MaterialTheme.colorScheme.primary,
                                    label = "к 4+ паре"
                                )
                                CollegeLegendChip(
                                    kind = CollegeCornerShapeKind.STAR,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    label = "справа: ≤2 пар"
                                )
                            }
                        }
                    }
                }
            }

            // Lessons List for Selected Day
            val selectedDateStr = daysDates.getOrNull(selectedDayIndex) ?: ""
            val rawLessons = weekSchedule[selectedDateStr]
                ?: if (weekOffset == 0 && !isSunday) {
                    when (selectedDayIndex) {
                        todayDayOfWeekIndex -> scheduleToday
                        todayDayOfWeekIndex + 1 -> scheduleTomorrow
                        else -> emptyList()
                    }
                } else {
                    emptyList()
                }
            val baseLessons = if (hideExtraActivities) {
                rawLessons
                    .filterNot { it.isExtraActivity }
                    .mapIndexed { index, lesson -> lesson.copy(lessonNumber = index + 1) }
            } else {
                rawLessons
            }
            val pairedLessons = if (isCollegeMode && mergeCollegePairs) {
                CollegeScheduleUtils.mergeConsecutiveCollegePairs(baseLessons)
            } else {
                baseLessons
            }
            val lessons = CollegeScheduleUtils.mergeScheduleWithCustomClubs(pairedLessons, selectedDateStr, customClubs)

            if (lessons.isEmpty()) {
                item(key = "schedule_empty_$selectedDayIndex") {
                    ru.mesh.expressive.ui.components.ExpressiveEmptyState(
                        title = "Здесь ничего нет",
                        subtitle = "На выбранный день уроков в расписании нет",
                        icon = Icons.Rounded.CalendarToday
                    )
                }
            } else {
                itemsIndexed(
                    items = lessons,
                    key = { _, it ->
                        it.id.ifBlank {
                            "${selectedDayIndex}_${it.lessonNumber}_${it.startTime}_${it.subject}"
                        }
                    },
                    contentType = { _, _ -> "lesson" }
                ) { _, lesson ->
                    DetailedLessonCard(
                        lesson = lesson,
                        isCompact = isCompactSchedule,
                        isHighlighted = highlightedLessonSubject?.equals(lesson.subject, ignoreCase = true) == true,
                        showRoom = showScheduleRoom,
                        showReplacement = showScheduleReplacement,
                        showTeacher = showScheduleTeacher,
                        onClick = { viewModel.openLessonDetails(lesson) }
                    )
                }
            }

            // Каникулы и график периодов внизу расписания
            item(key = "vacations_card") {
                Spacer(modifier = Modifier.height(6.dp))
                ru.mesh.expressive.ui.components.VacationsCard(
                    viewModel = viewModel,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }
    }
    if (showScheduleDisplaySheet) {
        ru.mesh.expressive.ui.components.ScheduleDisplaySettingsSheet(
            viewModel = viewModel,
            onDismiss = { showScheduleDisplaySheet = false }
        )
    }
}

@Composable
fun DetailedLessonCard(
    lesson: LessonScheduleItem,
    isCompact: Boolean = false,
    isHighlighted: Boolean = false,
    showRoom: Boolean = true,
    showReplacement: Boolean = true,
    showTeacher: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val isControlWork = lesson.isControlWork ||
        lesson.lessonFormName?.contains("Контрольн", ignoreCase = true) == true
    val isReplacedTeacher = showReplacement && lesson.isReplaced && !lesson.isCanceled
    val isCanceled = showReplacement && lesson.isCanceled
    val isElectronicLesson = lesson.isElectronicLesson && !lesson.isCanceled
    val displayTeacher = if (showTeacher) lesson.teacherName.takeIf { it.isNotBlank() && it != "Учитель" } else null
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    val replaceOrange = if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100)
    if (isCompact) {
        val compactShape = RoundedCornerShape(14.dp)
        val compactColor = if (lesson.isOngoing)
            MaterialTheme.colorScheme.primaryContainer
        else
            MaterialTheme.colorScheme.surfaceContainerLow
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .searchHighlight(isHighlighted, cornerRadius = 14.dp)
                .clip(compactShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = compactShape,
            colors = CardDefaults.cardColors(
                containerColor = if (lesson.isOngoing)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (lesson.isOngoing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${lesson.lessonNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (lesson.isOngoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = lesson.subject,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                                    .privacyCategoryBlur(
                                        category = PrivacyMaskCategory.LESSONS,
                                        shape = RoundedCornerShape(6.dp),
                                        blurRadius = 9.dp
                                    )
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LessonAttendanceBadge(status = lesson.attendanceStatus, compact = true)
                                if (lesson.marks.isNotEmpty()) {
                                    lesson.marks.forEach { m ->
                                        val isPt = m.isPoint || m.rawValue.endsWith(".") || m.rawValue == "."
                                        val baseText = when {
                                            m.rawValue.isNotBlank() -> m.rawValue
                                            isPt -> if (m.value > 0) "${m.value}." else "•"
                                            else -> "${m.value}"
                                        }
                                        val weightSup = if (m.weight > 1.0) formatWeightSuperscript(m.weight) else ""
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isPt) ScoreOrangeContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.privacyCategoryBlur(
                                                category = PrivacyMaskCategory.MARKS,
                                                shape = RoundedCornerShape(8.dp),
                                                blurRadius = 8.dp
                                            )
                                        ) {
                                            Text(
                                                text = "$baseText$weightSup",
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isPt) ScoreOrange else MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                } else {
                                    val hasMark = lesson.mark != null || lesson.isPoint || !lesson.rawMark.isNullOrBlank()
                                    if (hasMark) {
                                        val isPt = lesson.isPoint || lesson.rawMark?.endsWith(".") == true || lesson.rawMark == "."
                                        val baseText = when {
                                            !lesson.rawMark.isNullOrBlank() -> lesson.rawMark!!
                                            isPt -> if (lesson.mark != null) "${lesson.mark}." else "•"
                                            lesson.mark != null -> "${lesson.mark}"
                                            else -> "•"
                                        }
                                        val weightSup = if (lesson.markWeight > 1.0) formatWeightSuperscript(lesson.markWeight) else ""
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isPt) ScoreOrangeContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.privacyCategoryBlur(
                                                category = PrivacyMaskCategory.MARKS,
                                                shape = RoundedCornerShape(8.dp),
                                                blurRadius = 8.dp
                                            )
                                        ) {
                                            Text(
                                                text = "$baseText$weightSup",
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isPt) ScoreOrange else MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val metaText = buildString {
                                append("${lesson.startTime}–${lesson.endTime}")
                                if (showRoom && lesson.room.isNotBlank() && lesson.room != "—") {
                                    append(" • ${lesson.room}")
                                }
                            }
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .privacyCategoryBlur(
                                        category = PrivacyMaskCategory.LESSONS,
                                        shape = RoundedCornerShape(6.dp),
                                        blurRadius = 8.dp
                                    )
                            )
                            if (lesson.isMergedPair) {
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(
                                        text = "Пара",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                            if (isControlWork) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = "КР",
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            if (isElectronicLesson) {
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "Эл. урок",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            if (isReplacedTeacher) {
                                Surface(
                                    shape = PillShape,
                                    color = replaceOrange.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "Замена",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = replaceOrange
                                    )
                                }
                            }
                            if (isCanceled) {
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = "Отменено",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        if (!displayTeacher.isNullOrBlank()) {
                            Text(
                                text = displayTeacher,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.privacyCategoryBlur(
                                    category = PrivacyMaskCategory.LESSONS,
                                    shape = RoundedCornerShape(5.dp),
                                    blurRadius = 8.dp
                                )
                            )
                        }
                    }
                }

                if (!lesson.homework.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ru.mesh.expressive.ui.components.LinkifiedText(
                        text = "ДЗ: ${lesson.homework}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 36.dp)
                            .privacyCategoryBlur(
                                category = PrivacyMaskCategory.HOMEWORK,
                                shape = RoundedCornerShape(6.dp),
                                blurRadius = 9.dp
                            )
                    )
                }
            }
        }
    } else {
        // Standard detailed view: room moved to time line, teacher removed
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .searchHighlight(isHighlighted, cornerRadius = 20.dp)
                .clip(ExpressiveCardShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = ExpressiveCardShape,
            colors = CardDefaults.cardColors(
                containerColor = if (lesson.isOngoing)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (lesson.isOngoing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${lesson.lessonNumber}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lesson.isOngoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        val timeAndRoom = buildString {
                            append("${lesson.startTime} – ${lesson.endTime}")
                            val hideGenericRoom = isElectronicLesson && lesson.room == "Кабинет"
                            if (showRoom && !hideGenericRoom && lesson.room.isNotBlank() && lesson.room != "—") {
                                append(" • ${lesson.room}")
                            }
                        }
                        Text(
                            text = timeAndRoom,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.privacyCategoryBlur(
                                category = PrivacyMaskCategory.LESSONS,
                                shape = RoundedCornerShape(6.dp),
                                blurRadius = 8.dp
                            )
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LessonAttendanceBadge(status = lesson.attendanceStatus, compact = false)
                        if (lesson.marks.isNotEmpty()) {
                            if (lesson.marks.size > 1) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    lesson.marks.forEach { m ->
                                        val isPt = m.isPoint || m.rawValue.endsWith(".") || m.rawValue == "."
                                        val baseText = when {
                                            m.rawValue.isNotBlank() -> m.rawValue
                                            isPt -> if (m.value > 0) "${m.value}." else "•"
                                            else -> "${m.value}"
                                        }
                                        val weightSup = if (m.weight > 1.0) formatWeightSuperscript(m.weight) else ""
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isPt) ScoreOrangeContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.privacyCategoryBlur(
                                                category = PrivacyMaskCategory.MARKS,
                                                shape = RoundedCornerShape(10.dp),
                                                blurRadius = 8.dp
                                            )
                                        ) {
                                            Text(
                                                text = "$baseText$weightSup",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isPt) ScoreOrange else MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            } else {
                                val m = lesson.marks.first()
                                val isPt = m.isPoint || m.rawValue.endsWith(".") || m.rawValue == "."
                                val baseText = when {
                                    m.rawValue.isNotBlank() -> m.rawValue
                                    isPt -> if (m.value > 0) "${m.value}." else "•"
                                    else -> "${m.value}"
                                }
                                val weightSup = if (m.weight > 1.0) formatWeightSuperscript(m.weight) else ""
                                val prefix = if (isPt) "Точка: " else "Оценка: "
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isPt) ScoreOrangeContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.privacyCategoryBlur(
                                        category = PrivacyMaskCategory.MARKS,
                                        shape = RoundedCornerShape(10.dp),
                                        blurRadius = 8.dp
                                    )
                                ) {
                                    Text(
                                        text = "$prefix$baseText$weightSup",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPt) ScoreOrange else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        } else {
                            val hasDetailedMark = lesson.mark != null || lesson.isPoint || !lesson.rawMark.isNullOrBlank()
                            if (hasDetailedMark) {
                                val isPt = lesson.isPoint || lesson.rawMark?.endsWith(".") == true || lesson.rawMark == "."
                                val baseText = when {
                                    !lesson.rawMark.isNullOrBlank() -> lesson.rawMark!!
                                    isPt -> if (lesson.mark != null) "${lesson.mark}." else "•"
                                    lesson.mark != null -> "${lesson.mark}"
                                    else -> "•"
                                }
                                val weightSup = if (lesson.markWeight > 1.0) formatWeightSuperscript(lesson.markWeight) else ""
                                val prefix = if (isPt) "Точка: " else "Оценка: "
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isPt) ScoreOrangeContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.privacyCategoryBlur(
                                        category = PrivacyMaskCategory.MARKS,
                                        shape = RoundedCornerShape(10.dp),
                                        blurRadius = 8.dp
                                    )
                                ) {
                                    Text(
                                        text = "$prefix$baseText$weightSup",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPt) ScoreOrange else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = lesson.subject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .privacyCategoryBlur(
                                category = PrivacyMaskCategory.LESSONS,
                                shape = RoundedCornerShape(8.dp),
                                blurRadius = 10.dp
                            )
                    )
                    if (lesson.isMergedPair) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "Пара",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    if (isControlWork) {
                        val badgeText = lesson.lessonFormName?.takeIf { it.isNotBlank() } ?: "КР"
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = badgeText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (lesson.isOngoing) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "ИДЕТ СЕЙЧАС",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                if (!displayTeacher.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = displayTeacher,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.privacyCategoryBlur(
                            category = PrivacyMaskCategory.LESSONS,
                            shape = RoundedCornerShape(6.dp),
                            blurRadius = 8.dp
                        )
                    )
                }

                if (isCanceled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cancel,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Отменено",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                if (isElectronicLesson) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Computer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Электронный урок",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                if (isReplacedTeacher) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = PillShape,
                        color = replaceOrange.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = replaceOrange,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Замена учителя",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = replaceOrange
                            )
                        }
                    }
                }

                if (!lesson.homework.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .privacyCategoryBlur(
                                category = PrivacyMaskCategory.HOMEWORK,
                                shape = RoundedCornerShape(12.dp),
                                blurRadius = 10.dp
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ДЗ: ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            ru.mesh.expressive.ui.components.LinkifiedText(
                                text = lesson.homework,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LessonAttendanceBadge(
    status: ru.mesh.expressive.data.model.AttendanceType,
    compact: Boolean = false
) {
    if (status == ru.mesh.expressive.data.model.AttendanceType.PRESENT) return
    val (label, bg, fg) = when (status) {
        ru.mesh.expressive.data.model.AttendanceType.ABSENT_UNEXCUSED -> Triple(
            "Н",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        ru.mesh.expressive.data.model.AttendanceType.ABSENT_ILLNESS,
        ru.mesh.expressive.data.model.AttendanceType.ABSENT_EXCUSED -> Triple(
            "Н",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        ru.mesh.expressive.data.model.AttendanceType.LATE -> Triple(
            if (compact) "Оп." else "Опоздание",
            ScoreOrangeContainer,
            ScoreOrange
        )
        ru.mesh.expressive.data.model.AttendanceType.PRESENT -> return
    }
    Surface(
        shape = RoundedCornerShape(if (compact) 8.dp else 10.dp),
        color = bg
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 9.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

@Composable
private fun ScheduleAbsencePreviewContent() {
    val lessons = listOf(
        LessonScheduleItem(
            id = "l1",
            subject = "Алгебра",
            lessonNumber = 1,
            startTime = "08:30",
            endTime = "09:15",
            room = "Каб. 305",
            attendanceStatus = ru.mesh.expressive.data.model.AttendanceType.ABSENT_UNEXCUSED,
            homework = "Параграф 12, № 12.1–12.5"
        ),
        LessonScheduleItem(
            id = "l2",
            subject = "Физика",
            lessonNumber = 2,
            startTime = "09:25",
            endTime = "10:10",
            room = "Каб. 402",
            attendanceStatus = ru.mesh.expressive.data.model.AttendanceType.ABSENT_ILLNESS,
            mark = 5
        ),
        LessonScheduleItem(
            id = "l3",
            subject = "История",
            lessonNumber = 3,
            startTime = "10:25",
            endTime = "11:10",
            room = "Каб. 210",
            attendanceStatus = ru.mesh.expressive.data.model.AttendanceType.LATE
        )
    )
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DetailedLessonCard(lesson = lessons[0], isCompact = false, onClick = {})
            DetailedLessonCard(lesson = lessons[1], isCompact = false, onClick = {})
            DetailedLessonCard(lesson = lessons[2], isCompact = true, onClick = {})
            DetailedLessonCard(lesson = lessons[0], isCompact = true, onClick = {})
        }
    }
}

@Preview
@Composable
fun ScheduleAbsenceLightPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        ScheduleAbsencePreviewContent()
    }
}

@Preview
@Composable
fun ScheduleAbsenceDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        ScheduleAbsencePreviewContent()
    }
}

@Composable
private fun ScheduleCollegePairPreviewContent() {
    val rawLessons = listOf(
        LessonScheduleItem(
            id = "p1",
            subject = "Информатика и ИКТ",
            lessonNumber = 1,
            date = "2026-12-01",
            startTime = "08:30",
            endTime = "09:15",
            room = "Каб. 305",
            marks = listOf(
                ru.mesh.expressive.data.model.MarkItem(
                    id = "m1",
                    subject = "Информатика и ИКТ",
                    value = 5,
                    rawValue = "5",
                    weight = 1.0,
                    date = "2026-12-01"
                )
            ),
            homework = "Лабораторная работа №4"
        ),
        LessonScheduleItem(
            id = "p2",
            subject = "Информатика и ИКТ",
            lessonNumber = 2,
            date = "2026-12-01",
            startTime = "09:25",
            endTime = "10:10",
            room = "Каб. 305",
            attendanceStatus = AttendanceType.LATE,
            marks = listOf(
                ru.mesh.expressive.data.model.MarkItem(
                    id = "m2",
                    subject = "Информатика и ИКТ",
                    value = 4,
                    rawValue = "4",
                    weight = 2.0,
                    date = "2026-12-01"
                )
            ),
            homework = "Подготовить отчёт по заданию"
        ),
        LessonScheduleItem(
            id = "p3",
            subject = "Высшая математика",
            lessonNumber = 3,
            date = "2026-12-01",
            startTime = "10:25",
            endTime = "11:55",
            room = "Каб. 214",
            homework = "№ 15.4–15.8"
        )
    )
    val merged = CollegeScheduleUtils.mergeConsecutiveCollegePairs(rawLessons)
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            merged.forEach { lesson ->
                DetailedLessonCard(lesson = lesson, isCompact = false, onClick = {})
            }
            DetailedLessonCard(lesson = merged.first(), isCompact = true, onClick = {})
        }
    }
}

@Preview
@Composable
fun ScheduleCollegePairLightPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        ScheduleCollegePairPreviewContent()
    }
}

@Preview
@Composable
fun ScheduleCollegePairDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        ScheduleCollegePairPreviewContent()
    }
}
