package ru.mesh.expressive.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.graphics.graphicsLayer
import ru.mesh.expressive.ui.components.TextButton
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mesh.expressive.data.model.*
import ru.mesh.expressive.ui.components.AddDashboardBlockMenu
import ru.mesh.expressive.ui.components.DashboardEditorDock
import ru.mesh.expressive.ui.components.DraggedBlockFloatingOverlay
import ru.mesh.expressive.ui.components.EditableDashboardBlockWrapper
import ru.mesh.expressive.ui.components.ExpressiveChipSegmentedToggle
import ru.mesh.expressive.ui.components.ExpressiveHomeworkSegmentCard
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.RecentMarksDashboardSection
import ru.mesh.expressive.ui.components.computeDashboardSpans
import ru.mesh.expressive.ui.components.computeNextSchoolDayInfo
import ru.mesh.expressive.ui.components.expressiveBounceClick
import ru.mesh.expressive.ui.components.formatRussianTasksRemaining
import ru.mesh.expressive.ui.components.formatWeightSuperscript
import androidx.compose.foundation.combinedClickable
import ru.mesh.expressive.ui.components.LocalOpenPrivacyModeSheet
import ru.mesh.expressive.ui.components.matchesNextSchoolDay
import ru.mesh.expressive.ui.components.privacyCategoryBlur
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import ru.mesh.expressive.ui.components.PlatformBackHandler
import ru.mesh.expressive.ui.platform.formatDecimal
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.util.ProfileNameFormatter
import ru.mesh.expressive.ui.viewmodel.DashboardDay
import ru.mesh.expressive.ui.viewmodel.MainTab
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: MeshMainViewModel,
    onNavigate: (MainTab) -> Unit
) {
    val profile by viewModel.studentProfile.collectAsState()
    val scheduleToday by viewModel.scheduleToday.collectAsState()
    val scheduleTomorrow by viewModel.scheduleTomorrow.collectAsState()
    val homeworkList by viewModel.homeworkList.collectAsState()
    val meals by viewModel.mealsBalance.collectAsState()
    val dashboardDay by viewModel.dashboardDay.collectAsState()
    val isCompactSchedule by viewModel.isCompactSchedule.collectAsState()
    val hideExtraActivities by viewModel.hideExtraActivities.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val activeGpa by viewModel.activeGpa.collectAsState()
    val dashboardGpaScope by viewModel.dashboardGpaScope.collectAsState()
    val studyPeriodMode by viewModel.studyPeriodMode.collectAsState()
    var showGpaScopeSheet by remember { mutableStateOf(false) }
    val epguSyncError by viewModel.epguSyncError.collectAsState()
    val isCollegeRegion by viewModel.isCollegeRegion.collectAsState()
    val customClubs by viewModel.customClubs.collectAsState()
    val dashboardBlocks by viewModel.dashboardBlocks.collectAsState()
    val isEditMode by viewModel.isDashboardEditMode.collectAsState()
    val isLayoutModified by viewModel.isDashboardLayoutModified.collectAsState()
    val recentMarks by viewModel.recentMarks.collectAsState()

    val isCollegeMode = isCollegeRegion || viewModel.sessionManager.epguIsCollege
    val mergeCollegePairs by viewModel.mergeCollegePairs.collectAsState()

    val todayDate = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
    val todayIso = remember(todayDate) { todayDate.toString() }
    val tomorrowIso = remember(todayDate) { todayDate.plus(1, DateTimeUnit.DAY).toString() }

    val filteredToday = remember(scheduleToday, hideExtraActivities, customClubs, todayIso, isCollegeMode, mergeCollegePairs) {
        val base = if (hideExtraActivities) {
            scheduleToday
                .filterNot { it.isExtraActivity }
                .mapIndexed { index, lesson -> lesson.copy(lessonNumber = index + 1) }
        } else {
            scheduleToday
        }
        val withPairs = if (isCollegeMode && mergeCollegePairs) ru.mesh.expressive.util.CollegeScheduleUtils.mergeConsecutiveCollegePairs(base) else base
        ru.mesh.expressive.util.CollegeScheduleUtils.mergeScheduleWithCustomClubs(withPairs, todayIso, customClubs)
    }
    val filteredTomorrow = remember(scheduleTomorrow, hideExtraActivities, customClubs, tomorrowIso, isCollegeMode, mergeCollegePairs) {
        val base = if (hideExtraActivities) {
            scheduleTomorrow
                .filterNot { it.isExtraActivity }
                .mapIndexed { index, lesson -> lesson.copy(lessonNumber = index + 1) }
        } else {
            scheduleTomorrow
        }
        val withPairs = if (isCollegeMode && mergeCollegePairs) ru.mesh.expressive.util.CollegeScheduleUtils.mergeConsecutiveCollegePairs(base) else base
        ru.mesh.expressive.util.CollegeScheduleUtils.mergeScheduleWithCustomClubs(withPairs, tomorrowIso, customClubs)
    }

    DashboardContent(
        profile = profile,
        scheduleToday = filteredToday,
        scheduleTomorrow = filteredTomorrow,
        homeworkList = homeworkList,
        meals = meals,
        dashboardDay = dashboardDay,
        isCompactSchedule = isCompactSchedule,
        isRefreshing = isRefreshing,
        activeGpa = activeGpa,
        dashboardGpaScope = dashboardGpaScope,
        studyPeriodMode = studyPeriodMode,
        epguSyncError = epguSyncError,
        isCollegeRegion = isCollegeRegion,
        isLoggedIn = viewModel.isLoggedIn,
        dashboardBlocks = dashboardBlocks,
        recentMarks = recentMarks,
        isEditMode = isEditMode,
        isLayoutModified = isLayoutModified,
        onRefresh = { viewModel.refreshData() },
        onNavigate = onNavigate,
        onSelectDashboardDay = { viewModel.selectDashboardDay(it) },
        onOpenLessonDetails = { viewModel.openLessonDetails(it) },
        onOpenHomeworkDetails = { viewModel.openHomeworkDetails(it) },
        onToggleHomework = { viewModel.toggleHomework(it) },
        onOpenMarkDetails = { viewModel.openMarkDetails(it) },
        onMoveBlock = { from, to -> viewModel.moveDashboardBlock(from, to) },
        onRemoveBlock = { viewModel.removeDashboardBlock(it) },
        onAddBlock = { viewModel.addDashboardBlock(it) },
        onResetBlocks = { viewModel.resetDashboardBlocks() },
        onExitEditMode = { viewModel.exitDashboardEditMode() },
        onGpaLongClick = { if (!isEditMode) showGpaScopeSheet = true },
        vacationsCard = { editMode ->
            ru.mesh.expressive.ui.components.VacationsCard(
                viewModel = viewModel,
                showPlaceholderWhenEmpty = editMode
            )
        }
    )

    if (showGpaScopeSheet) {
        val gpaSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val gpaSheetScope = rememberCoroutineScope()
        val options = listOf(
            Triple("YEAR", "Год", "Средний балл за весь учебный год"),
            Triple("MONTH", "Месяц", "Средний балл за последние 30 дней"),
            Triple("QUARTERS", "Четверть", "Текущая четверть"),
            Triple("TRIMESTERS", "Триместр", "Текущий триместр")
        )
        ModalBottomSheet(
            onDismissRequest = { showGpaScopeSheet = false },
            sheetState = gpaSheetState,
            shape = ExpressiveBottomSheetShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
            dragHandle = {
                BottomSheetDefaults.DragHandle(
                    width = 32.dp,
                    height = 4.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Период среднего балла",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                )
                options.forEachIndexed { idx, (key, title, subtitle) ->
                    val isSelected = when (key) {
                        "YEAR" -> dashboardGpaScope == "YEAR"
                        "MONTH" -> dashboardGpaScope == "MONTH"
                        "QUARTERS" -> dashboardGpaScope == "PERIOD" && studyPeriodMode == "QUARTERS"
                        "TRIMESTERS" -> dashboardGpaScope == "PERIOD" && studyPeriodMode == "TRIMESTERS"
                        else -> false
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ru.mesh.expressive.ui.theme.expressiveSheetSegmentShape(idx, options.size),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (key) {
                                        "YEAR" -> viewModel.setDashboardGpaScope("YEAR")
                                        "MONTH" -> viewModel.setDashboardGpaScope("MONTH")
                                        "QUARTERS" -> {
                                            viewModel.setStudyPeriodMode("QUARTERS")
                                            viewModel.setDashboardGpaScope("PERIOD")
                                        }
                                        "TRIMESTERS" -> {
                                            viewModel.setStudyPeriodMode("TRIMESTERS")
                                            viewModel.setDashboardGpaScope("PERIOD")
                                        }
                                    }
                                    gpaSheetScope.launch {
                                        gpaSheetState.hide()
                                    }.invokeOnCompletion {
                                        if (!gpaSheetState.isVisible) showGpaScopeSheet = false
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardContent(
    profile: StudentProfile,
    scheduleToday: List<LessonScheduleItem>,
    scheduleTomorrow: List<LessonScheduleItem>,
    homeworkList: List<HomeworkItem>,
    meals: MealsBalance,
    dashboardDay: DashboardDay,
    isCompactSchedule: Boolean,
    isRefreshing: Boolean,
    activeGpa: Double,
    dashboardGpaScope: String = "PERIOD",
    studyPeriodMode: String = "AUTO",
    epguSyncError: String? = null,
    isCollegeRegion: Boolean = false,
    isLoggedIn: Boolean,
    dashboardBlocks: List<DashboardBlockType> = DashboardBlockType.defaultOrder(isCollegeRegion),
    recentMarks: List<MarkItem> = emptyList(),
    isEditMode: Boolean = false,
    isLayoutModified: Boolean = false,
    onRefresh: () -> Unit,
    onNavigate: (MainTab) -> Unit,
    onSelectDashboardDay: (DashboardDay) -> Unit,
    onOpenLessonDetails: (LessonScheduleItem) -> Unit,
    onOpenHomeworkDetails: (HomeworkItem) -> Unit,
    onToggleHomework: (String) -> Unit,
    onOpenMarkDetails: (MarkItem) -> Unit = {},
    onGpaLongClick: () -> Unit = {},
    onMoveBlock: (Int, Int) -> Unit = { _, _ -> },
    onRemoveBlock: (DashboardBlockType) -> Unit = {},
    onAddBlock: (DashboardBlockType) -> Unit = {},
    onResetBlocks: () -> Unit = {},
    onExitEditMode: () -> Unit = {},
    vacationsCard: @Composable (Boolean) -> Unit = {}
) {
    val nextSchoolDayInfo = remember { computeNextSchoolDayInfo() }
    val dayTitle = nextSchoolDayInfo.dayTitle

    val tomorrowAllHw = remember(homeworkList, nextSchoolDayInfo) {
        homeworkList.filter { it.matchesNextSchoolDay(nextSchoolDayInfo) }
    }
    val tomorrowPendingHw = remember(tomorrowAllHw) {
        tomorrowAllHw.filter { !it.isDone }
    }
    val allPendingHw = remember(homeworkList) {
        homeworkList.filter { !it.isDone }
    }

    val hasTomorrowSection = tomorrowAllHw.isNotEmpty()
    val sectionTitle = if (hasTomorrowSection) "Домашка $dayTitle" else "Ближайшие задания"
    val displayedHw = remember(hasTomorrowSection, tomorrowPendingHw, allPendingHw) {
        if (hasTomorrowSection) tomorrowPendingHw.take(3) else allPendingHw.take(3)
    }
    val totalInSectionPool = if (hasTomorrowSection) tomorrowPendingHw.size else allPendingHw.size
    val remainingCount = (totalInSectionPool - displayedHw.size).coerceAtLeast(0)

    val gridState = rememberLazyGridState()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val spans = remember(dashboardBlocks) { computeDashboardSpans(dashboardBlocks) }
    val availableToAdd = remember(dashboardBlocks, isCollegeRegion) {
        DashboardBlockType.entries.filter { (isCollegeRegion || !it.collegeOnly) && it !in dashboardBlocks }
    }

    var isAddMenuOpen by remember { mutableStateOf(false) }
    var pendingScrollToBlock by remember { mutableStateOf<DashboardBlockType?>(null) }

    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var rootSizePx by remember { mutableStateOf(IntSize.Zero) }
    var gridBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
    var trashBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
    val blockBounds = remember { mutableStateMapOf<DashboardBlockType, Rect>() }

    var draggedBlock by remember { mutableStateOf<DashboardBlockType?>(null) }
    var dragInitialBounds by remember { mutableStateOf(Rect.Zero) }
    var dragStartRootPos by remember { mutableStateOf(Offset.Zero) }
    var dragCurrentRootPos by remember { mutableStateOf(Offset.Zero) }
    var isOverTrash by remember { mutableStateOf(false) }
    var lastSwapAtMs by remember { mutableLongStateOf(0L) }
    var lastSwappedWith by remember { mutableStateOf<DashboardBlockType?>(null) }

    val currentBlocks by rememberUpdatedState(dashboardBlocks)

    LaunchedEffect(isEditMode) {
        if (!isEditMode) {
            isAddMenuOpen = false
            draggedBlock = null
            dragCurrentRootPos = Offset.Zero
            isOverTrash = false
        }
    }

    LaunchedEffect(pendingScrollToBlock, dashboardBlocks) {
        val target = pendingScrollToBlock ?: return@LaunchedEffect
        val idx = dashboardBlocks.indexOf(target)
        if (idx >= 0) {
            val itemOffset = if (!epguSyncError.isNullOrBlank()) 1 else 0
            val demoOffset = if (!isLoggedIn) 1 else 0
            gridState.animateScrollToItem(idx + itemOffset + demoOffset)
            pendingScrollToBlock = null
        }
    }

    // Плавный симметричный автоскролл сетки при поднесении пальца к краю (без конфликта с корзиной)
    LaunchedEffect(draggedBlock) {
        val activeBlock = draggedBlock ?: return@LaunchedEffect
        val edgeZonePx = density.run { 64.dp.toPx() }
        val minStepPx = density.run { 1.5.dp.toPx() }
        val maxStepPx = density.run { 4.0.dp.toPx() }
        val fallbackTrashTopOffset = density.run { 104.dp.toPx() }
        while (draggedBlock == activeBlock) {
            if (!isOverTrash && gridBoundsInRoot != Rect.Zero) {
                val pointerY = dragCurrentRootPos.y
                val topTriggerY = gridBoundsInRoot.top + edgeZonePx
                val trashTop = if (trashBoundsInRoot != Rect.Zero) {
                    trashBoundsInRoot.top
                } else {
                    gridBoundsInRoot.bottom - fallbackTrashTopOffset
                }
                val bottomTriggerY = trashTop - edgeZonePx
                when {
                    pointerY < topTriggerY && gridState.canScrollBackward -> {
                        val fraction = ((topTriggerY - pointerY) / edgeZonePx).coerceIn(0f, 1f)
                        val step = minStepPx + (maxStepPx - minStepPx) * fraction
                        gridState.scrollBy(-step)
                    }
                    pointerY > bottomTriggerY && pointerY < trashTop && gridState.canScrollForward -> {
                        val fraction = ((pointerY - bottomTriggerY) / edgeZonePx).coerceIn(0f, 1f)
                        val step = minStepPx + (maxStepPx - minStepPx) * fraction
                        gridState.scrollBy(step)
                    }
                }
            }
            delay(16L)
        }
    }

    PlatformBackHandler(enabled = isEditMode) {
        if (isAddMenuOpen) {
            isAddMenuOpen = false
        } else {
            onExitEditMode()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootOriginInRoot = coords.boundsInRoot().topLeft
                rootSizePx = coords.size
            }
    ) {
        ExpressivePullToRefreshBox(
            isRefreshing = isRefreshing && !isEditMode,
            onRefresh = onRefresh,
            enabled = !isEditMode,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                userScrollEnabled = draggedBlock == null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .onGloballyPositioned { coords ->
                        gridBoundsInRoot = coords.boundsInRoot()
                    },
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = if (isEditMode) 120.dp else ru.mesh.expressive.ui.platform.platformContentBottomPadding())
            ) {
                if (!epguSyncError.isNullOrBlank()) {
                    item(key = "epgu_sync_error", span = { GridItemSpan(2) }) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ExpressiveCardShape,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = epguSyncError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRefresh) {
                                    Text("Повторить")
                                }
                            }
                        }
                    }
                }

                if (!isLoggedIn) {
                    item(key = "demo_banner", span = { GridItemSpan(2) }) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ExpressiveCardShape)
                                .clickable(enabled = !isEditMode) { onNavigate(MainTab.AUTH) },
                            shape = ExpressiveCardShape,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Демонстрационный режим",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                        Text(
                                            text = "Данные вымышлены. Нажмите для входа через mos.ru",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                if (dashboardBlocks.isEmpty()) {
                    item(key = "dashboard_empty_blocks", span = { GridItemSpan(2) }) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ExpressiveCardShape,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DashboardCustomize,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "На главном экране нет блоков",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isEditMode) {
                                        "Нажмите «+ Элемент» внизу, чтобы добавить нужные карточки"
                                    } else {
                                        "Откройте «Настройки → Внешний вид → Редактор главной», чтобы настроить экран"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = dashboardBlocks,
                    key = { _, block -> block.name },
                    span = { index, _ -> GridItemSpan(spans.getOrElse(index) { 2 }) }
                ) { index, block ->
                    val spanCount = spans.getOrElse(index) { 2 }
                    val partnerBlock = when {
                        spanCount != 1 -> null
                        index > 0 && spans.getOrElse(index - 1) { 2 } == 1 && (index == 1 || spans.getOrElse(index - 2) { 2 } == 2) ->
                            dashboardBlocks.getOrNull(index - 1)
                        else -> dashboardBlocks.getOrNull(index + 1)
                    }
                    val pairedCompactHeight: Dp? = when {
                        spanCount != 1 -> null
                        block == DashboardBlockType.GPA_CARD || block == DashboardBlockType.MEALS_CARD -> 114.dp
                        partnerBlock == DashboardBlockType.GPA_CARD || partnerBlock == DashboardBlockType.MEALS_CARD -> 114.dp
                        else -> 86.dp
                    }

                    val outlineShape = when (block) {
                        DashboardBlockType.PROFILE_HEADER -> ExpressiveHeroShape
                        DashboardBlockType.SCHEDULE, DashboardBlockType.HOMEWORK -> RoundedCornerShape(20.dp)
                        else -> ExpressiveCardShape
                    }

                    EditableDashboardBlockWrapper(
                        block = block,
                        isEditMode = isEditMode,
                        isBeingDragged = draggedBlock == block,
                        outlineShape = outlineShape,
                        canMoveUp = index > 0,
                        canMoveDown = index < dashboardBlocks.lastIndex,
                        onMoveUp = {
                            if (index > 0) onMoveBlock(index, index - 1)
                        },
                        onMoveDown = {
                            if (index < dashboardBlocks.lastIndex) onMoveBlock(index, index + 1)
                        },
                        onRemove = {
                            blockBounds.remove(block)
                            onRemoveBlock(block)
                        },
                        modifier = Modifier.animateItemPlacement(
                            animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)
                        ),
                        onBoundsChanged = { rect ->
                            blockBounds[block] = rect
                        },
                        onDragStart = { startRootPos, cardBounds ->
                            isAddMenuOpen = false
                            draggedBlock = block
                            dragStartRootPos = startRootPos
                            dragCurrentRootPos = startRootPos
                            dragInitialBounds = cardBounds
                            isOverTrash = false
                            lastSwappedWith = null
                        },
                        onDragMove = { currentRootPos ->
                            dragCurrentRootPos = currentRootPos
                            val hoveringTrash = trashBoundsInRoot != Rect.Zero &&
                                trashBoundsInRoot.contains(currentRootPos)
                            if (hoveringTrash != isOverTrash) {
                                if (hoveringTrash) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                isOverTrash = hoveringTrash
                            }

                            if (!hoveringTrash && draggedBlock != null) {
                                val prevTarget = lastSwappedWith
                                if (prevTarget != null && blockBounds[prevTarget]?.contains(currentRootPos) != true) {
                                    lastSwappedWith = null
                                }
                                val nowMs = Clock.System.now().toEpochMilliseconds()
                                if (nowMs - lastSwapAtMs >= 165L) {
                                    val activeList = currentBlocks
                                    val fromIdx = activeList.indexOf(draggedBlock)
                                    val targetBlock = activeList.firstOrNull { candidate ->
                                        candidate != draggedBlock &&
                                            candidate != lastSwappedWith &&
                                            blockBounds[candidate]?.contains(currentRootPos) == true
                                    }
                                    val toIdx = if (targetBlock != null) activeList.indexOf(targetBlock) else -1
                                    if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                        lastSwapAtMs = nowMs
                                        lastSwappedWith = targetBlock
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val keepTopAnchor = gridState.firstVisibleItemIndex == 0 && (fromIdx == 0 || toIdx == 0)
                                        val savedOffset = gridState.firstVisibleItemScrollOffset
                                        onMoveBlock(fromIdx, toIdx)
                                        if (keepTopAnchor) {
                                            coroutineScope.launch {
                                                gridState.scrollToItem(0, savedOffset)
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        onDragEnd = { committed ->
                            val finishedBlock = draggedBlock
                            val shouldDelete = committed && isOverTrash && finishedBlock != null
                            draggedBlock = null
                            dragCurrentRootPos = Offset.Zero
                            isOverTrash = false
                            lastSwappedWith = null
                            if (shouldDelete && finishedBlock != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                blockBounds.remove(finishedBlock)
                                onRemoveBlock(finishedBlock)
                            }
                        }
                    ) {
                        DashboardBlockItemContent(
                            block = block,
                            pairedCompactHeight = pairedCompactHeight,
                            profile = profile,
                            scheduleToday = scheduleToday,
                            scheduleTomorrow = scheduleTomorrow,
                            homeworkList = homeworkList,
                            meals = meals,
                            dashboardDay = dashboardDay,
                            isCompactSchedule = isCompactSchedule,
                            activeGpa = activeGpa,
                            dashboardGpaScope = dashboardGpaScope,
                            studyPeriodMode = studyPeriodMode,
                            recentMarks = recentMarks,
                            sectionTitle = sectionTitle,
                            dayTitle = dayTitle,
                            hasTomorrowSection = hasTomorrowSection,
                            tomorrowAllHw = tomorrowAllHw,
                            tomorrowPendingHw = tomorrowPendingHw,
                            allPendingHw = allPendingHw,
                            displayedHw = displayedHw,
                            remainingCount = remainingCount,
                            isEditMode = isEditMode,
                            onNavigate = onNavigate,
                            onSelectDashboardDay = onSelectDashboardDay,
                            onOpenLessonDetails = onOpenLessonDetails,
                            onOpenHomeworkDetails = onOpenHomeworkDetails,
                            onToggleHomework = onToggleHomework,
                            onOpenMarkDetails = onOpenMarkDetails,
                            onGpaLongClick = onGpaLongClick,
                            vacationsCard = vacationsCard
                        )
                    }
                }
            }
        }

        // Плавающий перетаскиваемый элемент с тряской поверх всего контента
        val activeDragged = draggedBlock
        if (isEditMode && activeDragged != null && dragInitialBounds != Rect.Zero) {
            val ghostWidthDp = with(density) { dragInitialBounds.width.toDp() }
            val rawDelta = dragCurrentRootPos - dragStartRootPos
            val maxX = (rootSizePx.width - dragInitialBounds.width.roundToInt()).coerceAtLeast(0)
            val maxY = (rootSizePx.height - 96).coerceAtLeast(0)
            val topLeftLocal = IntOffset(
                x = (dragInitialBounds.left + rawDelta.x - rootOriginInRoot.x).roundToInt().coerceIn(-24, maxX + 24),
                y = (dragInitialBounds.top + rawDelta.y - rootOriginInRoot.y).roundToInt().coerceIn(0, maxY)
            )
            val draggedShape = when (activeDragged) {
                DashboardBlockType.PROFILE_HEADER -> ExpressiveHeroShape
                DashboardBlockType.SCHEDULE, DashboardBlockType.HOMEWORK -> RoundedCornerShape(20.dp)
                else -> ExpressiveCardShape
            }
            DraggedBlockFloatingOverlay(
                cardTopLeftOffset = topLeftLocal,
                cardWidthDp = ghostWidthDp,
                isOverTrash = isOverTrash,
                outlineShape = draggedShape
            ) {
                DashboardBlockItemContent(
                    block = activeDragged,
                    pairedCompactHeight = with(density) { dragInitialBounds.height.toDp() }.coerceAtMost(240.dp),
                    profile = profile,
                    scheduleToday = scheduleToday,
                    scheduleTomorrow = scheduleTomorrow,
                    homeworkList = homeworkList,
                    meals = meals,
                    dashboardDay = dashboardDay,
                    isCompactSchedule = isCompactSchedule,
                    activeGpa = activeGpa,
                    dashboardGpaScope = dashboardGpaScope,
                    studyPeriodMode = studyPeriodMode,
                    recentMarks = recentMarks,
                    sectionTitle = sectionTitle,
                    dayTitle = dayTitle,
                    hasTomorrowSection = hasTomorrowSection,
                    tomorrowAllHw = tomorrowAllHw,
                    tomorrowPendingHw = tomorrowPendingHw,
                    allPendingHw = allPendingHw,
                    displayedHw = displayedHw,
                    remainingCount = remainingCount,
                    isEditMode = true,
                    onNavigate = {},
                    onSelectDashboardDay = {},
                    onOpenLessonDetails = {},
                    onOpenHomeworkDetails = {},
                    onToggleHomework = {},
                    onOpenMarkDetails = {},
                    vacationsCard = vacationsCard
                )
            }
        }

        // Выпадающее меню «+ Элемент» и нижний док редактора
        if (isEditMode) {
            AddDashboardBlockMenu(
                visible = isAddMenuOpen && activeDragged == null,
                availableBlocks = availableToAdd,
                isLayoutModified = isLayoutModified,
                profile = profile,
                activeGpa = activeGpa,
                meals = meals,
                recentMarks = recentMarks,
                onSelectBlock = { chosen ->
                    isAddMenuOpen = false
                    onAddBlock(chosen)
                    pendingScrollToBlock = chosen
                },
                onResetDefault = {
                    onResetBlocks()
                    coroutineScope.launch { gridState.animateScrollToItem(0) }
                },
                onDismiss = { isAddMenuOpen = false },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            DashboardEditorDock(
                isDraggingBlock = activeDragged != null,
                isOverTrash = isOverTrash,
                availableToAddCount = availableToAdd.size,
                isAddMenuOpen = isAddMenuOpen,
                onDoneClick = onExitEditMode,
                onToggleAddMenu = { isAddMenuOpen = !isAddMenuOpen },
                onTrashBoundsChanged = { trashBoundsInRoot = it },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DashboardBlockItemContent(
    block: DashboardBlockType,
    pairedCompactHeight: Dp?,
    profile: StudentProfile,
    scheduleToday: List<LessonScheduleItem>,
    scheduleTomorrow: List<LessonScheduleItem>,
    homeworkList: List<HomeworkItem>,
    meals: MealsBalance,
    dashboardDay: DashboardDay,
    isCompactSchedule: Boolean,
    activeGpa: Double,
    dashboardGpaScope: String = "PERIOD",
    studyPeriodMode: String = "AUTO",
    recentMarks: List<MarkItem>,
    sectionTitle: String,
    dayTitle: String,
    hasTomorrowSection: Boolean,
    tomorrowAllHw: List<HomeworkItem>,
    tomorrowPendingHw: List<HomeworkItem>,
    allPendingHw: List<HomeworkItem>,
    displayedHw: List<HomeworkItem>,
    remainingCount: Int,
    isEditMode: Boolean,
    onNavigate: (MainTab) -> Unit,
    onSelectDashboardDay: (DashboardDay) -> Unit,
    onOpenLessonDetails: (LessonScheduleItem) -> Unit,
    onOpenHomeworkDetails: (HomeworkItem) -> Unit,
    onToggleHomework: (String) -> Unit,
    onOpenMarkDetails: (MarkItem) -> Unit,
    onGpaLongClick: () -> Unit = {},
    vacationsCard: @Composable (Boolean) -> Unit
) {
    when (block) {
        DashboardBlockType.PROFILE_HEADER -> {
            val openPrivacySheet = LocalOpenPrivacyModeSheet.current
            val profileHaptic = LocalHapticFeedback.current
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = ExpressiveHeroShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val display = ProfileNameFormatter.resolve(profile)
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(M3Cookie7Shape(7))
                            .privacyCategoryBlur(
                                category = PrivacyMaskCategory.NAME,
                                shape = M3Cookie7Shape(7),
                                blurRadius = 10.dp
                            )
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            display.initials.isNotBlank() -> Text(
                                text = display.initials,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp
                            )
                            display.isError -> Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = display.name,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(32.dp)
                            )
                            else -> CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        val firstName = ProfileNameFormatter.cleanPart(profile.firstName)
                        Text(
                            text = when {
                                firstName.isNotBlank() -> "Привет, $firstName!"
                                display.isError || display.isLoading -> display.name
                                else -> "Дневник МЭШ"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (display.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .combinedClickable(
                                    onClick = {},
                                    onDoubleClick = {
                                        profileHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        openPrivacySheet()
                                    }
                                )
                                .privacyCategoryBlur(
                                    category = PrivacyMaskCategory.NAME,
                                    shape = RoundedCornerShape(8.dp),
                                    blurRadius = 10.dp
                                )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (profile.className.isNotBlank() || profile.schoolName.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (profile.className.isNotBlank()) {
                                    Surface(
                                        shape = PillShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        modifier = Modifier.privacyCategoryBlur(
                                            category = PrivacyMaskCategory.SCHOOL,
                                            shape = PillShape,
                                            blurRadius = 9.dp
                                        )
                                    ) {
                                        Text(
                                            text = profile.className,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                if (profile.schoolName.isNotBlank()) {
                                    Text(
                                        text = profile.schoolName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.privacyCategoryBlur(
                                            category = PrivacyMaskCategory.SCHOOL,
                                            shape = RoundedCornerShape(6.dp),
                                            blurRadius = 9.dp
                                        )
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Московская электронная школа",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }

        DashboardBlockType.GPA_CARD -> {
            val heightModifier = if (pairedCompactHeight != null) {
                Modifier.height(pairedCompactHeight)
            } else {
                Modifier.defaultMinSize(minHeight = 104.dp)
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(heightModifier)
                    .expressiveBounceClick(onLongClick = onGpaLongClick) { if (!isEditMode) onNavigate(MainTab.MARKS) },
                shape = ExpressiveCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (isEditMode) 28.dp else 0.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ср. балл",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = ScoreGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (activeGpa > 0.0) formatDecimal(activeGpa, 2) else "—",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (activeGpa > 0.0) ScoreGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.privacyCategoryBlur(
                            category = PrivacyMaskCategory.MARKS,
                            shape = RoundedCornerShape(10.dp),
                            blurRadius = 10.dp
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            activeGpa <= 0.0 -> "Оценок пока нет"
                            dashboardGpaScope == "YEAR" -> "За год"
                            dashboardGpaScope == "MONTH" -> "За месяц"
                            studyPeriodMode == "QUARTERS" -> "Четверть"
                            studyPeriodMode == "TRIMESTERS" -> "Триместр"
                            else -> "Текущий период"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        DashboardBlockType.MEALS_CARD -> {
            val heightModifier = if (pairedCompactHeight != null) {
                Modifier.height(pairedCompactHeight)
            } else {
                Modifier.defaultMinSize(minHeight = 104.dp)
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(heightModifier)
                    .expressiveBounceClick(
                        onLongClick = { if (!isEditMode) onNavigate(MainTab.MOSKVENOK) }
                    ) { if (!isEditMode) onNavigate(MainTab.MEALS) },
                shape = ExpressiveCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (isEditMode) 28.dp else 0.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Москвёнок",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Rounded.Restaurant,
                            contentDescription = null,
                            tint = MoskvionokBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${formatDecimal(meals.clientBalanceRub, 2)} ₽",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (meals.hotMealSubscribed) "Горячее питание" else "Баланс счёта",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        DashboardBlockType.COLLEGE_STUDENT_CARD -> {
            val heightModifier = if (pairedCompactHeight != null) {
                Modifier.height(pairedCompactHeight)
            } else {
                Modifier.defaultMinSize(minHeight = 82.dp)
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(heightModifier)
                    .expressiveBounceClick { if (!isEditMode) onNavigate(MainTab.STUDENT_CARD) },
                shape = ExpressiveCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Badge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Студенческий",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "QR и билет",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        DashboardBlockType.COLLEGE_GRADEBOOK_CARD -> {
            val heightModifier = if (pairedCompactHeight != null) {
                Modifier.height(pairedCompactHeight)
            } else {
                Modifier.defaultMinSize(minHeight = 82.dp)
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(heightModifier)
                    .expressiveBounceClick { if (!isEditMode) onNavigate(MainTab.GRADEBOOK) },
                shape = ExpressiveCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Зачётка",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (profile.gradeBookNumber.isNotBlank()) "№ ${profile.gradeBookNumber}" else "Аттестация и ГИА",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        DashboardBlockType.RECENT_MARKS -> {
            RecentMarksDashboardSection(
                recentMarks = recentMarks,
                isEditMode = isEditMode,
                onMarkClick = onOpenMarkDetails,
                onNavigateToMarks = { onNavigate(MainTab.MARKS) }
            )
        }

        DashboardBlockType.SCHEDULE -> {
            val currentSchedule = if (dashboardDay == DashboardDay.TODAY) scheduleToday else scheduleTomorrow
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isEditMode) 10.dp else 0.dp,
                        vertical = if (isEditMode) 10.dp else 2.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = if (isEditMode) 36.dp else 0.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Расписание",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    ExpressiveChipSegmentedToggle(
                        items = listOf(DashboardDay.TODAY, DashboardDay.TOMORROW),
                        selectedItem = dashboardDay,
                        onItemSelected = { if (!isEditMode) onSelectDashboardDay(it) },
                        label = { when (it) { DashboardDay.TODAY -> "Сегодня"; DashboardDay.TOMORROW -> "Завтра" } }
                    )
                }

                if (currentSchedule.isEmpty()) {
                    ru.mesh.expressive.ui.components.ExpressiveEmptyState(
                        title = "Здесь ничего нет",
                        subtitle = "На выбранный день уроков в расписании нет",
                        icon = Icons.Rounded.EventBusy
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        currentSchedule.forEach { lesson ->
                            LessonCard(
                                lesson = lesson,
                                isCompact = isCompactSchedule,
                                onClick = { if (!isEditMode) onOpenLessonDetails(lesson) }
                            )
                        }
                    }
                }
            }
        }

        DashboardBlockType.HOMEWORK -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isEditMode) 10.dp else 0.dp,
                        vertical = if (isEditMode) 10.dp else 0.dp
                    )
            ) {
                DashboardHomeworkSection(
                    sectionTitle = sectionTitle,
                    dayTitle = dayTitle,
                    hasTomorrowSection = hasTomorrowSection,
                    tomorrowAllHw = tomorrowAllHw,
                    tomorrowPendingHw = tomorrowPendingHw,
                    allPendingHw = allPendingHw,
                    displayedHw = displayedHw,
                    remainingCount = remainingCount,
                    totalHomeworkCount = homeworkList.size,
                    headerEndPadding = if (isEditMode) 36.dp else 0.dp,
                    onNavigateToHomework = { if (!isEditMode) onNavigate(MainTab.HOMEWORK) },
                    onOpenHomeworkDetails = { if (!isEditMode) onOpenHomeworkDetails(it) },
                    onToggleHomework = { if (!isEditMode) onToggleHomework(it) }
                )
            }
        }

        DashboardBlockType.VACATIONS -> {
            vacationsCard(isEditMode)
        }
    }
}

@Composable
fun SegmentedPill(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
        label = "pillBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "pillText"
    )

    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = textColor
        )
    }
}

private fun isLessonCurrentlyOngoing(lesson: LessonScheduleItem): Boolean {
    if (lesson.isCanceled) return false
    if (lesson.isOngoing) return true
    return try {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        if (lesson.date.isNotBlank()) {
            val today = now.date.toString()
            if (lesson.date != today) return false
        }
        val currentSeconds = now.hour * 3600 + now.minute * 60 + now.second
        val startParts = lesson.startTime.split(":")
        val endParts = lesson.endTime.split(":")
        if (startParts.size >= 2 && endParts.size >= 2) {
            val startSeconds = (startParts[0].trim().toInt() * 60 + startParts[1].trim().toInt()) * 60
            val endSeconds = (endParts[0].trim().toInt() * 60 + endParts[1].trim().toInt()) * 60
            currentSeconds in startSeconds until endSeconds
        } else {
            false
        }
    } catch (_: Exception) {
        false
    }
}

private fun calculateLessonProgress(startTime: String, endTime: String): Float {
    return try {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val currentSeconds = now.hour * 3600 + now.minute * 60 + now.second
        val startParts = startTime.split(":")
        val endParts = endTime.split(":")
        if (startParts.size >= 2 && endParts.size >= 2) {
            val startSeconds = (startParts[0].trim().toInt() * 60 + startParts[1].trim().toInt()) * 60
            val endSeconds = (endParts[0].trim().toInt() * 60 + endParts[1].trim().toInt()) * 60
            if (endSeconds > startSeconds) {
                return ((currentSeconds - startSeconds).toFloat() / (endSeconds - startSeconds).toFloat())
                    .coerceIn(0f, 1f)
            }
        }
        0f
    } catch (_: Exception) {
        0f
    }
}

@Composable
private fun rememberLessonProgress(startTime: String, endTime: String): Float {
    var rawProgress by remember(startTime, endTime) {
        mutableFloatStateOf(calculateLessonProgress(startTime, endTime))
    }
    LaunchedEffect(startTime, endTime) {
        while (true) {
            rawProgress = calculateLessonProgress(startTime, endTime)
            kotlinx.coroutines.delay(10_000L)
        }
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessLow
        ),
        label = "lesson_progress"
    )
    return animatedProgress
}

@Composable
private fun TeacherReplacedBadge(isDark: Boolean) {
    val replaceColor = if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100)
    val replaceBg = if (isDark) Color(0xFF2C2218) else Color(0xFFFFF3E0)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = replaceBg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = replaceColor
            )
            Text(
                text = "Замена учителя",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = replaceColor
            )
        }
    }
}

@Composable
private fun LessonMarkBadgeItem(
    text: String,
    isPoint: Boolean,
    compact: Boolean
) {
    Surface(
        shape = RoundedCornerShape(if (compact) 8.dp else 10.dp),
        color = if (isPoint) ScoreOrangeContainer else MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(
                horizontal = 8.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
            fontWeight = FontWeight.Bold,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
            color = if (isPoint) ScoreOrange else MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
private fun LessonMarksRow(
    lesson: LessonScheduleItem,
    compact: Boolean
) {
    if (lesson.marks.isNotEmpty()) {
        val showPrefix = !compact && lesson.marks.size == 1
        lesson.marks.forEach { m ->
            val isPt = m.isPoint || m.rawValue.endsWith(".") || m.rawValue == "."
            val baseText = when {
                m.rawValue.isNotBlank() -> m.rawValue
                isPt -> if (m.value > 0) "${m.value}." else "•"
                m.value > 0 -> "${m.value}"
                else -> "•"
            }
            val weightSuper = if (m.weight > 1.0) formatWeightSuperscript(m.weight) else ""
            val prefix = if (showPrefix) (if (isPt) "Точка: " else "Оценка: ") else ""
            LessonMarkBadgeItem(
                text = "$prefix$baseText$weightSuper",
                isPoint = isPt,
                compact = compact
            )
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
            val weightSuper = if (lesson.markWeight > 1.0) formatWeightSuperscript(lesson.markWeight) else ""
            val prefix = if (!compact) (if (isPt) "Точка: " else "Оценка: ") else ""
            LessonMarkBadgeItem(
                text = "$prefix$baseText$weightSuper",
                isPoint = isPt,
                compact = compact
            )
        }
    }
}

@Composable
fun LessonCard(
    lesson: LessonScheduleItem,
    isCompact: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    var isOngoing by remember(lesson.id, lesson.date, lesson.startTime, lesson.endTime, lesson.isOngoing, lesson.isCanceled) {
        mutableStateOf(isLessonCurrentlyOngoing(lesson))
    }
    LaunchedEffect(lesson.id, lesson.date, lesson.startTime, lesson.endTime, lesson.isOngoing, lesson.isCanceled) {
        while (true) {
            isOngoing = isLessonCurrentlyOngoing(lesson)
            kotlinx.coroutines.delay(10_000L)
        }
    }
    if (isCompact) {
        val compactShape = RoundedCornerShape(14.dp)
        val compactColor = if (isOngoing)
            MaterialTheme.colorScheme.primaryContainer
        else
            MaterialTheme.colorScheme.surfaceContainerLow
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(compactShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = compactShape,
            colors = CardDefaults.cardColors(
                containerColor = if (isOngoing)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (isOngoing) {
                    val progress = rememberLessonProgress(lesson.startTime, lesson.endTime)
                    Box(modifier = Modifier.matchParentSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = progress)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                        )
                    }
                    Box(
                        modifier = Modifier.matchParentSize(),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = progress)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)
                                    )
                            )
                        }
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isOngoing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${lesson.lessonNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isOngoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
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

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                LessonAttendanceBadge(status = lesson.attendanceStatus, compact = true)
                                LessonMarksRow(lesson = lesson, compact = true)
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val metaText = buildString {
                                append("${lesson.startTime}–${lesson.endTime}")
                                if (lesson.room.isNotBlank() && lesson.room != "—") {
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
                            if (lesson.isReplaced && !lesson.isCanceled) {
                                val replaceOrange = if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100)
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
    }
    } else {
        // Standard view: cabinet moved to time row, teacher removed completely
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ExpressiveCardShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = ExpressiveCardShape,
            colors = CardDefaults.cardColors(
                containerColor = if (isOngoing)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (isOngoing) {
                    val progress = rememberLessonProgress(lesson.startTime, lesson.endTime)
                    Box(modifier = Modifier.matchParentSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = progress)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                        )
                    }
                    Box(
                        modifier = Modifier.matchParentSize(),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = progress)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)
                                    )
                            )
                        }
                    }
                }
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
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${lesson.lessonNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lesson.isOngoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        val timeAndRoom = buildString {
                            append("${lesson.startTime} – ${lesson.endTime}")
                            if (lesson.room.isNotBlank() && lesson.room != "—") {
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
                        LessonMarksRow(lesson = lesson, compact = false)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = lesson.subject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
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

                if (lesson.isReplaced && !lesson.isCanceled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TeacherReplacedBadge(isDark = isDark)
                }

                if (!lesson.homework.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .privacyCategoryBlur(
                                category = PrivacyMaskCategory.HOMEWORK,
                                shape = RoundedCornerShape(10.dp),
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
}

@Composable
private fun DashboardHomeworkSection(
    sectionTitle: String,
    dayTitle: String,
    hasTomorrowSection: Boolean,
    tomorrowAllHw: List<HomeworkItem>,
    tomorrowPendingHw: List<HomeworkItem>,
    allPendingHw: List<HomeworkItem>,
    displayedHw: List<HomeworkItem>,
    remainingCount: Int,
    totalHomeworkCount: Int,
    headerEndPadding: Dp = 0.dp,
    onNavigateToHomework: () -> Unit,
    onOpenHomeworkDetails: (HomeworkItem) -> Unit,
    onToggleHomework: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = headerEndPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val subtitle = when {
                    hasTomorrowSection -> {
                        val doneCount = tomorrowAllHw.size - tomorrowPendingHw.size
                        if (tomorrowPendingHw.isEmpty()) {
                            "Все ${tomorrowAllHw.size} выполнены"
                        } else {
                            "Выполнено $doneCount из ${tomorrowAllHw.size}"
                        }
                    }
                    allPendingHw.isNotEmpty() -> "${formatRussianTasksRemaining(allPendingHw.size)} активно"
                    totalHomeworkCount > 0 -> "Все задания выполнены"
                    else -> ""
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (totalHomeworkCount > 0) {
                val allHwInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val (allHwShape, allHwPress) = ru.mesh.expressive.ui.components.rememberM3PressMorphShape(allHwInteraction, PillShape)
                Surface(
                    onClick = onNavigateToHomework,
                    interactionSource = allHwInteraction,
                    shape = allHwShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.graphicsLayer {
                        val s = 1f - 0.03f * allHwPress.value.coerceIn(0f, 1.15f)
                        scaleX = s
                        scaleY = s
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Все · $totalHomeworkCount",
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
        }

        if (hasTomorrowSection && tomorrowPendingHw.isEmpty()) {
            Surface(
                onClick = onNavigateToHomework,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Всё $dayTitle сделано",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Готово ${tomorrowAllHw.size} из ${tomorrowAllHw.size} — открыть меню домашки",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else if (displayedHw.isEmpty()) {
            ru.mesh.expressive.ui.components.ExpressiveEmptyState(
                title = "Здесь ничего нет",
                subtitle = if (totalHomeworkCount == 0) "Домашних заданий не найдено" else "Все задания выполнены",
                icon = Icons.Rounded.CheckCircleOutline
            )
        } else {
            val showMoreFooter = remainingCount > 0
            val totalSegments = displayedHw.size + (if (showMoreFooter) 1 else 0)
            var segCursor = 0
            val pendingVisualDone = remember { mutableStateMapOf<String, Boolean>() }
            val toggleScope = rememberCoroutineScope()

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                displayedHw.forEach { hw ->
                    val shape = expressiveSheetSegmentShape(segCursor++, totalSegments)
                    key(hw.id) {
                        val visualHw = pendingVisualDone[hw.id]?.let { hw.copy(isDone = it) } ?: hw
                        ExpressiveHomeworkSegmentCard(
                            homework = visualHw,
                            shape = shape,
                            onClick = { onOpenHomeworkDetails(hw) },
                            onToggle = {
                                if (hw.id !in pendingVisualDone) {
                                    pendingVisualDone[hw.id] = !hw.isDone
                                    toggleScope.launch {
                                        delay(340L)
                                        pendingVisualDone.remove(hw.id)
                                        onToggleHomework(hw.id)
                                    }
                                }
                            },
                            maxDescriptionLines = 2,
                            showDateBadge = !hasTomorrowSection
                        )
                    }
                }

                if (showMoreFooter) {
                    Surface(
                        onClick = onNavigateToHomework,
                        modifier = Modifier.fillMaxWidth(),
                        shape = expressiveSheetSegmentShape(segCursor, totalSegments),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ещё ${formatRussianTasksRemaining(remainingCount)} — открыть все",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeworkCard(
    homework: HomeworkItem,
    onClick: () -> Unit = {},
    onToggle: () -> Unit
) {
    ExpressiveHomeworkSegmentCard(
        homework = homework,
        shape = ExpressiveCardShape,
        onClick = onClick,
        onToggle = onToggle,
        maxDescriptionLines = 2
    )
}

@Preview
@Composable
fun DashboardScreenPreview() {
    MeshExpressiveTheme(dynamicColor = false) {
        DashboardContent(
            profile = StudentProfile(
                firstName = "Александр",
                lastName = "Смирнов",
                className = "10 \"А\"",
                schoolName = "Школа № 1502",
                gpa = 4.82
            ),
            scheduleToday = listOf(
                LessonScheduleItem(
                    id = "1",
                    subject = "Алгебра и начала анализа",
                    room = "304",
                    startTime = "08:30",
                    endTime = "09:15",
                    teacherName = "Иванова Е. В.",
                    isOngoing = false
                ),
                LessonScheduleItem(
                    id = "2",
                    subject = "Информатика",
                    room = "214",
                    startTime = "09:30",
                    endTime = "10:15",
                    teacherName = "Петров С. А.",
                    isOngoing = true
                ),
                LessonScheduleItem(
                    id = "3",
                    subject = "Физика",
                    room = "108",
                    startTime = "10:30",
                    endTime = "11:15",
                    teacherName = "Сидорова М. Н.",
                    isOngoing = false
                )
            ),
            scheduleTomorrow = emptyList(),
            homeworkList = listOf(
                HomeworkItem(
                    id = "101",
                    subject = "Алгебра",
                    description = "Параграф 14, № 14.1 – 14.8 решить в тетради",
                    targetDate = "Завтра",
                    dueDate = "Завтра",
                    isDone = false,
                    hasDigitalTest = true
                ),
                HomeworkItem(
                    id = "102",
                    subject = "Физика",
                    description = "Подготовиться к лабораторной работе №3 и повторить формулы",
                    targetDate = "Завтра",
                    dueDate = "Завтра",
                    isDone = false,
                    attachments = listOf(HomeworkAttachmentItem(name = "lab_3.pdf", url = "https://example.com"))
                ),
                HomeworkItem(
                    id = "103",
                    subject = "Литература",
                    description = "Прочитать главы 4–6 романа «Преступление и наказание»",
                    targetDate = "Завтра",
                    dueDate = "Завтра",
                    isDone = true
                )
            ),
            meals = MealsBalance(
                clientBalanceRub = 450.50
            ),
            dashboardDay = DashboardDay.TODAY,
            isCompactSchedule = false,
            isRefreshing = false,
            activeGpa = 4.82,
            isLoggedIn = true,
            onRefresh = {},
            onNavigate = {},
            onSelectDashboardDay = {},
            onOpenLessonDetails = {},
            onOpenHomeworkDetails = {},
            onToggleHomework = {},
            vacationsCard = {}
        )
    }
}

@Preview
@Composable
fun DashboardScreenEditModePreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.background) {
            DashboardContent(
                profile = StudentProfile(
                    firstName = "Александр",
                    lastName = "Смирнов",
                    className = "10 «А»",
                    schoolName = "Школа № 1502",
                    gpa = 4.82
                ),
                scheduleToday = listOf(
                    LessonScheduleItem(
                        id = "1",
                        subject = "Алгебра и начала анализа",
                        room = "304",
                        startTime = "08:30",
                        endTime = "09:15",
                        teacherName = "Иванова Е. В."
                    ),
                    LessonScheduleItem(
                        id = "2",
                        subject = "Информатика",
                        room = "214",
                        startTime = "09:30",
                        endTime = "10:15",
                        teacherName = "Петров С. А.",
                        isOngoing = true
                    )
                ),
                scheduleTomorrow = emptyList(),
                homeworkList = listOf(
                    HomeworkItem(
                        id = "101",
                        subject = "Физика",
                        description = "Подготовиться к лабораторной работе №3",
                        targetDate = "Завтра",
                        dueDate = "Завтра",
                        isDone = false
                    )
                ),
                meals = MealsBalance(clientBalanceRub = 450.50),
                dashboardDay = DashboardDay.TODAY,
                isCompactSchedule = false,
                isRefreshing = false,
                activeGpa = 4.82,
                isLoggedIn = true,
                dashboardBlocks = listOf(
                    DashboardBlockType.PROFILE_HEADER,
                    DashboardBlockType.GPA_CARD,
                    DashboardBlockType.MEALS_CARD,
                    DashboardBlockType.RECENT_MARKS,
                    DashboardBlockType.SCHEDULE,
                    DashboardBlockType.HOMEWORK
                ),
                recentMarks = listOf(
                    MarkItem(id = "1", subject = "Алгебра", value = 5, rawValue = "5", weight = 2.0, date = "2026-12-01"),
                    MarkItem(id = "2", subject = "Физика", value = 4, rawValue = "4", weight = 1.0, date = "2026-11-30"),
                    MarkItem(id = "3", subject = "Информатика", value = 5, rawValue = "5", weight = 1.0, date = "2026-11-29")
                ),
                isEditMode = true,
                isLayoutModified = true,
                onRefresh = {},
                onNavigate = {},
                onSelectDashboardDay = {},
                onOpenLessonDetails = {},
                onOpenHomeworkDetails = {},
                onToggleHomework = {},
                vacationsCard = {}
            )
        }
    }
}

@Preview
@Composable
fun DashboardHomeworkSectionPreviewLight() {
    val allTomorrow = listOf(
        HomeworkItem(
            id = "101",
            subject = "Алгебра и начала анализа",
            description = "Параграф 14, № 14.1 – 14.8 решить в тетради",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = false,
            hasDigitalTest = true
        ),
        HomeworkItem(
            id = "102",
            subject = "Физика",
            description = "Подготовиться к лабораторной работе №3 и повторить формулы",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = false,
            attachments = listOf(HomeworkAttachmentItem(name = "lab_3.pdf", url = "https://example.com"))
        ),
        HomeworkItem(
            id = "103",
            subject = "Английский язык",
            description = "Выучить слова из Unit 4 и сделать упр. 5 на стр. 48",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = false
        ),
        HomeworkItem(
            id = "104",
            subject = "Литература",
            description = "Прочитать главы 4–6",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = true
        )
    )
    MeshExpressiveTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp)) {
                DashboardHomeworkSection(
                    sectionTitle = "Домашка на завтра",
                    dayTitle = "на завтра",
                    hasTomorrowSection = true,
                    tomorrowAllHw = allTomorrow,
                    tomorrowPendingHw = allTomorrow.filter { !it.isDone },
                    allPendingHw = allTomorrow.filter { !it.isDone },
                    displayedHw = allTomorrow.filter { !it.isDone }.take(2),
                    remainingCount = 1,
                    totalHomeworkCount = 6,
                    onNavigateToHomework = {},
                    onOpenHomeworkDetails = {},
                    onToggleHomework = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun DashboardHomeworkSectionPreviewDark() {
    val allTomorrow = listOf(
        HomeworkItem(
            id = "101",
            subject = "Алгебра",
            description = "Цифровой тест ЦДЗ",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = true,
            hasDigitalTest = true
        ),
        HomeworkItem(
            id = "102",
            subject = "Физика",
            description = "Закон сохранения импульса",
            targetDate = "Завтра",
            dueDate = "Завтра",
            isDone = true
        )
    )
    MeshExpressiveTheme(darkTheme = true, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp)) {
                DashboardHomeworkSection(
                    sectionTitle = "Домашка на завтра",
                    dayTitle = "на завтра",
                    hasTomorrowSection = true,
                    tomorrowAllHw = allTomorrow,
                    tomorrowPendingHw = emptyList(),
                    allPendingHw = emptyList(),
                    displayedHw = emptyList(),
                    remainingCount = 0,
                    totalHomeworkCount = 2,
                    onNavigateToHomework = {},
                    onOpenHomeworkDetails = {},
                    onToggleHomework = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun DashboardEditorDemoAddMenuPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                DashboardContent(
                    profile = StudentProfile(firstName = "Александр", lastName = "Смирнов", className = "10 «А»", schoolName = "Школа № 1502"),
                    scheduleToday = listOf(
                        LessonScheduleItem(id = "1", subject = "Алгебра", room = "304", startTime = "08:30", endTime = "09:15")
                    ),
                    scheduleTomorrow = emptyList(),
                    homeworkList = listOf(
                        HomeworkItem(id = "101", subject = "Физика", description = "Лабораторная №3", targetDate = "Завтра", dueDate = "Завтра", isDone = false)
                    ),
                    meals = MealsBalance(clientBalanceRub = 450.50),
                    dashboardDay = DashboardDay.TODAY,
                    isCompactSchedule = false,
                    isRefreshing = false,
                    activeGpa = 4.82,
                    isLoggedIn = true,
                    dashboardBlocks = listOf(
                        DashboardBlockType.PROFILE_HEADER,
                        DashboardBlockType.GPA_CARD,
                        DashboardBlockType.MEALS_CARD,
                        DashboardBlockType.SCHEDULE,
                        DashboardBlockType.HOMEWORK
                    ),
                    isEditMode = true,
                    isLayoutModified = false,
                    onRefresh = {},
                    onNavigate = {},
                    onSelectDashboardDay = {},
                    onOpenLessonDetails = {},
                    onOpenHomeworkDetails = {},
                    onToggleHomework = {},
                    vacationsCard = {}
                )
                AddDashboardBlockMenu(
                    visible = true,
                    availableBlocks = listOf(DashboardBlockType.RECENT_MARKS, DashboardBlockType.VACATIONS),
                    isLayoutModified = false,
                    profile = StudentProfile(firstName = "Александр", className = "10 «А»"),
                    activeGpa = 4.82,
                    meals = MealsBalance(clientBalanceRub = 450.50),
                    recentMarks = listOf(
                        MarkItem(id = "1", subject = "Алгебра", value = 5, rawValue = "5", weight = 2.0, date = "2026-12-01"),
                        MarkItem(id = "2", subject = "Физика", value = 4, rawValue = "4", weight = 1.0, date = "2026-11-30"),
                        MarkItem(id = "3", subject = "История", value = 5, rawValue = "5", weight = 1.0, date = "2026-11-29")
                    ),
                    onSelectBlock = {},
                    onResetDefault = {},
                    onDismiss = {},
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Preview
@Composable
fun DashboardEditorDemoDragPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                DashboardContent(
                    profile = StudentProfile(firstName = "Александр", lastName = "Смирнов", className = "10 «А»", schoolName = "Школа № 1502"),
                    scheduleToday = listOf(
                        LessonScheduleItem(id = "1", subject = "Алгебра", room = "304", startTime = "08:30", endTime = "09:15")
                    ),
                    scheduleTomorrow = emptyList(),
                    homeworkList = listOf(
                        HomeworkItem(id = "101", subject = "Физика", description = "Лабораторная №3", targetDate = "Завтра", dueDate = "Завтра", isDone = false)
                    ),
                    meals = MealsBalance(clientBalanceRub = 450.50),
                    dashboardDay = DashboardDay.TODAY,
                    isCompactSchedule = false,
                    isRefreshing = false,
                    activeGpa = 4.82,
                    isLoggedIn = true,
                    dashboardBlocks = listOf(
                        DashboardBlockType.PROFILE_HEADER,
                        DashboardBlockType.GPA_CARD,
                        DashboardBlockType.RECENT_MARKS,
                        DashboardBlockType.SCHEDULE,
                        DashboardBlockType.HOMEWORK
                    ),
                    recentMarks = listOf(
                        MarkItem(id = "1", subject = "Алгебра", value = 5, rawValue = "5", weight = 2.0, date = "2026-12-01"),
                        MarkItem(id = "2", subject = "Физика", value = 4, rawValue = "4", weight = 1.0, date = "2026-11-30")
                    ),
                    isEditMode = true,
                    isLayoutModified = true,
                    onRefresh = {},
                    onNavigate = {},
                    onSelectDashboardDay = {},
                    onOpenLessonDetails = {},
                    onOpenHomeworkDetails = {},
                    onToggleHomework = {},
                    vacationsCard = {}
                )
                DraggedBlockFloatingOverlay(
                    cardTopLeftOffset = IntOffset(170, 560),
                    cardWidthDp = 180.dp,
                    isOverTrash = true,
                    outlineShape = ExpressiveCardShape
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Москвёнок", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("450,50 ₽", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("Баланс счёта", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                DashboardEditorDock(
                    isDraggingBlock = true,
                    isOverTrash = true,
                    availableToAddCount = 1,
                    isAddMenuOpen = false,
                    onDoneClick = {},
                    onToggleAddMenu = {},
                    onTrashBoundsChanged = {},
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Preview
@Composable
fun DashboardEditorDemoAfterDeletePreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.background) {
            DashboardContent(
                profile = StudentProfile(firstName = "Александр", lastName = "Смирнов", className = "10 «А»", schoolName = "Школа № 1502"),
                scheduleToday = listOf(
                    LessonScheduleItem(id = "1", subject = "Алгебра", room = "304", startTime = "08:30", endTime = "09:15")
                ),
                scheduleTomorrow = emptyList(),
                homeworkList = listOf(
                    HomeworkItem(id = "101", subject = "Физика", description = "Лабораторная №3", targetDate = "Завтра", dueDate = "Завтра", isDone = false)
                ),
                meals = MealsBalance(clientBalanceRub = 450.50),
                dashboardDay = DashboardDay.TODAY,
                isCompactSchedule = false,
                isRefreshing = false,
                activeGpa = 4.82,
                isLoggedIn = true,
                dashboardBlocks = listOf(
                    DashboardBlockType.PROFILE_HEADER,
                    DashboardBlockType.GPA_CARD,
                    DashboardBlockType.RECENT_MARKS,
                    DashboardBlockType.SCHEDULE,
                    DashboardBlockType.HOMEWORK
                ),
                recentMarks = listOf(
                    MarkItem(id = "1", subject = "Алгебра", value = 5, rawValue = "5", weight = 2.0, date = "2026-12-01"),
                    MarkItem(id = "2", subject = "Физика", value = 4, rawValue = "4", weight = 1.0, date = "2026-11-30")
                ),
                isEditMode = true,
                isLayoutModified = true,
                onRefresh = {},
                onNavigate = {},
                onSelectDashboardDay = {},
                onOpenLessonDetails = {},
                onOpenHomeworkDetails = {},
                onToggleHomework = {},
                vacationsCard = {}
            )
        }
    }
}
