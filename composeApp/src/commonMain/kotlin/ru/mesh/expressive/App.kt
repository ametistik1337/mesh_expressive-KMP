package ru.mesh.expressive

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.jetbrains.compose.ui.tooling.preview.Preview
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.repository.MeshRepository
import ru.mesh.expressive.ui.components.*
import ru.mesh.expressive.ui.platform.DesktopBackRegistry
import ru.mesh.expressive.ui.platform.InitPlatformUi
import ru.mesh.expressive.ui.platform.LocalContentBottomPadding
import ru.mesh.expressive.ui.platform.LocalDesktopBackRegistry
import ru.mesh.expressive.ui.platform.PlatformMessages
import ru.mesh.expressive.ui.platform.formatDecimal
import ru.mesh.expressive.ui.platform.isDesktopPlatform
import ru.mesh.expressive.ui.platform.openExternalUrl
import ru.mesh.expressive.ui.screens.*
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MainTab
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import ru.mesh.expressive.util.ProfileNameFormatter
import kotlin.math.abs

@Composable
@Preview
fun App() {
    InitPlatformUi()

    val sessionManager = remember { SessionManager() }
    val repository = remember(sessionManager) { MeshRepository(sessionManager) }
    val mainViewModel = remember(repository, sessionManager) {
        MeshMainViewModel(repository, sessionManager)
    }

    var isMonetEnabled by remember { mutableStateOf(sessionManager.isMonetEnabled) }
    val themeMode by mainViewModel.themeMode.collectAsState()
    val visualStyle by mainViewModel.visualStyle.collectAsState()
    val isAmoledDark by mainViewModel.isAmoledDark.collectAsState()
    val isSystemDark = isSystemInDarkTheme()
    val useDarkTheme = when (themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemDark
    }

    val enableSpringPhysics by mainViewModel.enableSpringPhysics.collectAsState()
    val hapticFeedbackEnabled by mainViewModel.hapticFeedbackEnabled.collectAsState()
    val privacyMode by mainViewModel.privacyMode.collectAsState()
    var showPrivacyModeSheet by remember { mutableStateOf(false) }
    val accentPresetId by mainViewModel.accentPresetId.collectAsState()
    val customAccentArgb by mainViewModel.customAccentArgb.collectAsState()
    val wallpaperAccentArgb by mainViewModel.wallpaperAccentArgb.collectAsState()
    val wallpaperPath by mainViewModel.wallpaperPath.collectAsState()
    val wallpaperDim by mainViewModel.wallpaperDim.collectAsState()
    val wallpaperBlur by mainViewModel.wallpaperBlur.collectAsState()
    val isTranslucentCards by mainViewModel.isTranslucentCards.collectAsState()
    val cardOpacity by mainViewModel.cardOpacity.collectAsState()
    val appFontId by mainViewModel.appFontId.collectAsState()
    val appFontScale by mainViewModel.appFontScale.collectAsState()
    val appFontWeightDelta by mainViewModel.appFontWeightDelta.collectAsState()
    val showWallpaper = visualStyle != VISUAL_STYLE_MONOCHROME && !wallpaperPath.isNullOrBlank()
    val activeWallpaperPath = wallpaperPath.takeIf { showWallpaper }
    var rootBoxSize by remember { mutableStateOf(IntSize.Zero) }
    val blurredWallpaperState = rememberBlurredWallpaperState(
        wallpaperPath = activeWallpaperPath,
        dimAlpha = wallpaperDim,
        blurRadius = wallpaperBlur,
        isDarkTheme = useDarkTheme,
        targetWidthPx = rootBoxSize.width,
        targetHeightPx = rootBoxSize.height
    )
    val liveBackdropBlurState = rememberLiveBackdropBlurState(wallpaperBlur)

    ThemeRevealHost {
        MeshExpressiveTheme(
            darkTheme = useDarkTheme,
            dynamicColor = isMonetEnabled,
            amoledDark = isAmoledDark,
            visualStyle = visualStyle,
            accentId = accentPresetId,
            customAccentArgb = customAccentArgb,
            wallpaperAccentArgb = wallpaperAccentArgb,
            translucentCards = isTranslucentCards,
            cardAlpha = cardOpacity,
            hasWallpaper = showWallpaper,
            appFontId = appFontId,
            appFontScale = appFontScale,
            appFontWeightDelta = appFontWeightDelta
        ) {
            val desktopBackRegistry = remember { DesktopBackRegistry() }
            val desktopSheetOverlayState = remember { DesktopSheetOverlayState() }
            val contentBottomPadding = if (isDesktopPlatform()) 24.dp else 120.dp
            CompositionLocalProvider(
                LocalSpringPhysicsEnabled provides enableSpringPhysics,
                LocalHapticFeedbackEnabled provides hapticFeedbackEnabled,
                LocalDesktopBackRegistry provides desktopBackRegistry,
                LocalDesktopSheetOverlay provides desktopSheetOverlayState,
                LocalContentBottomPadding provides contentBottomPadding,
                LocalBlurredWallpaper provides blurredWallpaperState,
                LocalLiveBackdropBlur provides liveBackdropBlurState,
                LocalPrivacyMode provides privacyMode,
                LocalOpenPrivacyModeSheet provides { showPrivacyModeSheet = true }
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { rootBoxSize = it }
                    ) {
                        if (showWallpaper) {
                            WallpaperBackground(
                                wallpaperPath = activeWallpaperPath,
                                dimAlpha = wallpaperDim,
                                blurRadius = wallpaperBlur,
                                isDarkTheme = useDarkTheme
                            )
                        }
                        MeshMainApp(
                            viewModel = mainViewModel,
                            isMonetEnabled = isMonetEnabled,
                            onToggleMonet = {
                                isMonetEnabled = it
                                sessionManager.isMonetEnabled = it
                            }
                        )
                        if (isDesktopPlatform()) {
                            DesktopSheetOverlayHost(state = desktopSheetOverlayState)
                        }
                        PrivacyModeBottomSheet(
                            visible = showPrivacyModeSheet,
                            config = privacyMode,
                            onDismiss = { showPrivacyModeSheet = false },
                            onSetEnabled = { mainViewModel.setPrivacyModeEnabled(it) },
                            onToggleCategory = { category, hidden -> mainViewModel.setPrivacyCategory(category, hidden) },
                            onSelectPreset = { preset -> mainViewModel.applyPrivacyPreset(preset) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MeshMainApp(
    viewModel: MeshMainViewModel,
    isMonetEnabled: Boolean,
    onToggleMonet: (Boolean) -> Unit
) {
    val currentTab by viewModel.currentTab.collectAsState()
    val isGiftSendActive by viewModel.isGiftSendActive.collectAsState()
    val calculatorSubject by viewModel.calculatorSubject.collectAsState()
    val isCalculatorActive = calculatorSubject != null
    val showOnboardingGuide by viewModel.showOnboardingGuide.collectAsState()
    val isTokenRefreshing by viewModel.isTokenRefreshing.collectAsState()
    val isTokenRefreshOverlayDismissed by viewModel.isTokenRefreshOverlayDismissed.collectAsState()
    val showReAuthDialog by viewModel.showReAuthDialog.collectAsState()
    val isAutoUpdatesAndCounterEnabled by viewModel.isAutoUpdatesAndCounterEnabled.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val canNavigateBack by viewModel.canNavigateBack.collectAsState()

    val dockTabs by viewModel.dockTabs.collectAsState()
    val dockStyle by viewModel.dockStyle.collectAsState()
    val dockRightAction by viewModel.dockRightAction.collectAsState()
    val searchPlacement by viewModel.searchPlacement.collectAsState()
    val eventsFeedPlacement by viewModel.eventsFeedPlacement.collectAsState()
    val hasUnreadEvents by viewModel.hasUnreadEvents.collectAsState()
    val drawerVisibleTabs by viewModel.drawerVisibleTabs.collectAsState()
    val menuStyle by viewModel.menuStyle.collectAsState()
    val dockOpacity by viewModel.dockOpacity.collectAsState()
    val isDesktop = isDesktopPlatform()
    val isTopMenu = !isDesktop && menuStyle != "OLD"
    val topMenuState = rememberTopPullMenuState()
    LaunchedEffect(isTopMenu) {
        if (!isTopMenu && topMenuState.isVisible) {
            topMenuState.close()
        }
        if (isTopMenu && drawerState.isOpen) {
            drawerState.close()
        }
    }
    var showTopMenuContextMenu by remember { mutableStateOf(false) }
    var showDockMenuContextMenu by remember { mutableStateOf(false) }
    var showDockTabsDialog by remember { mutableStateOf(false) }
    var showDrawerVisibilityDialog by remember { mutableStateOf(false) }
    val isCollegeRegion by viewModel.isCollegeRegion.collectAsState()
    val isDashboardEditMode by viewModel.isDashboardEditMode.collectAsState()
    val isGosuslugiProvider = ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isGosuslugiProvider
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchFocusRequestCounter by remember { mutableIntStateOf(0) }
    var desktopRailExpanded by remember { mutableStateOf(true) }
    val desktopBackRegistry = LocalDesktopBackRegistry.current
    val isGlobalRefreshing by viewModel.isRefreshing.collectAsState()
    val isEventsFeedLoading by viewModel.isEventsFeedLoading.collectAsState()
    val softSkillsState by viewModel.softSkillsState.collectAsState()
    val workbookState by viewModel.workbookState.collectAsState()
    val moskvenokState by viewModel.moskvenokState.collectAsState()
    val isCollegeCardLoading by viewModel.isCollegeStudentCardLoading.collectAsState()
    val isOffline by viewModel.isOffline.collectAsState()
    val wallpaperPath by viewModel.wallpaperPath.collectAsState()
    val visualStyle by viewModel.visualStyle.collectAsState()
    val showWallpaper = visualStyle != VISUAL_STYLE_MONOCHROME && !wallpaperPath.isNullOrBlank()

    val effectiveRefreshing = isGlobalRefreshing || when (currentTab) {
        MainTab.EVENTS_FEED -> isEventsFeedLoading
        MainTab.SOFT_SKILLS -> softSkillsState.isLoading
        MainTab.WORKBOOK -> workbookState.isLoading
        MainTab.MOSKVENOK -> moskvenokState.isLoading || moskvenokState.isRefreshingQr
        MainTab.STUDENT_CARD -> isCollegeCardLoading
        else -> false
    }

    fun refreshCurrentScreen() {
        when (currentTab) {
            MainTab.EVENTS_FEED -> viewModel.refreshEventsFeed()
            MainTab.MOSKVENOK -> viewModel.loadMoskvenok(forceRefresh = true)
            MainTab.MEALS -> {
                viewModel.refreshMealsMenu()
                viewModel.refreshData()
            }
            MainTab.STUDENT_CARD -> {
                viewModel.loadCollegeStudentCard(forceRefresh = true)
                viewModel.refreshCollegeStudentCardQr()
            }
            MainTab.SOFT_SKILLS -> viewModel.loadSoftSkills(
                academicYearId = softSkillsState.selectedAcademicYearId,
                periodId = softSkillsState.selectedPeriodId
            )
            MainTab.WORKBOOK -> viewModel.loadWorkbookOverview(forceRefresh = true)
            MainTab.PORTFOLIO, MainTab.EXAMS -> {
                coroutineScope.launch { viewModel.refreshPortfolioSuspend() }
            }
            else -> viewModel.refreshData()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        PlatformMessages.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    val initialDockIndex = remember(dockTabs) {
        val savedTabStr = viewModel.sessionManager.startTab
        val savedTab = try { MainTab.valueOf(savedTabStr) } catch (_: Exception) { MainTab.DASHBOARD }
        val idx = dockTabs.indexOf(savedTab)
        if (idx >= 0) idx else 0
    }.coerceIn(0, (dockTabs.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = initialDockIndex,
        pageCount = { dockTabs.size }
    )

    PlatformBackHandler(enabled = isSearchOpen || (isDesktop && searchQuery.isNotEmpty())) {
        isSearchOpen = false
        searchQuery = ""
    }

    PlatformBackHandler(
        enabled = !isSearchOpen && !(isDesktop && searchQuery.isNotEmpty()) && !isDashboardEditMode && (drawerState.isOpen || topMenuState.isOpen || isGiftSendActive || isCalculatorActive || canNavigateBack)
    ) {
        when {
            drawerState.isOpen -> coroutineScope.launch { drawerState.close() }
            topMenuState.isOpen -> coroutineScope.launch { topMenuState.close() }
            isCalculatorActive -> viewModel.closeMarkCalculator()
            isGiftSendActive -> viewModel.closeGiftSend()
            else -> viewModel.navigateBack()
        }
    }

    val profile by viewModel.studentProfile.collectAsState()
    val activeGpa by viewModel.activeGpa.collectAsState()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(currentTab, dockTabs) {
        val targetIndex = dockTabs.indexOf(currentTab)
        if (targetIndex >= 0 && pagerState.currentPage != targetIndex) {
            pagerState.scrollToPage(targetIndex)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (page in dockTabs.indices) {
                val targetTab = dockTabs[page]
                if (viewModel.currentTab.value in dockTabs && viewModel.currentTab.value != targetTab) {
                    viewModel.selectTab(targetTab)
                }
            }
        }
    }

    data class DrawerEntry(
        val tab: MainTab,
        val label: String,
        val icon: ImageVector
    )

    val schoolServices = remember {
        listOf(
            DrawerEntry(MainTab.MEALS, "Питание «Москвёнок»", Icons.Rounded.Restaurant),
            DrawerEntry(MainTab.MOSKVENOK, "Карта «Москвёнок»", Icons.Rounded.Badge),
            DrawerEntry(MainTab.ATTENDANCE, "Посещаемость и ЕМИАС", Icons.Rounded.CheckCircle),
            DrawerEntry(MainTab.CLASSMATES, "Мой класс", Icons.Rounded.Groups),
            DrawerEntry(MainTab.CIRCLES, "Кружки и секции", Icons.Rounded.Explore),
            DrawerEntry(MainTab.SOFT_SKILLS, "Учебные навыки", Icons.Rounded.Psychology),
            DrawerEntry(MainTab.WORKBOOK, "Электронная тетрадь", Icons.Rounded.AutoStories),
            DrawerEntry(MainTab.EVENTS_FEED, "Лента событий", Icons.Rounded.Notifications)
        )
    }

    val collegeServices = remember {
        listOf(
            DrawerEntry(MainTab.STUDENT_CARD, "Студенческий билет", Icons.Rounded.Badge),
            DrawerEntry(MainTab.GRADEBOOK, "Зачетная книжка", Icons.Rounded.MenuBook)
        )
    }

    val achievementServices = remember {
        listOf(
            DrawerEntry(MainTab.PORTFOLIO, "Портфолио и Экзамены", Icons.Rounded.MilitaryTech),
            DrawerEntry(MainTab.GIFTS, "Подарки и Звёзды", Icons.Rounded.CardGiftcard),
            DrawerEntry(MainTab.TOURNAMENTS, "Турниры на звёзды", Icons.Rounded.EmojiEvents),
            DrawerEntry(MainTab.RATING, "Рейтинг успеваемости", Icons.Rounded.EmojiEvents)
        )
    }

    val systemServices = remember(viewModel.isLoggedIn) {
        listOf(
            DrawerEntry(MainTab.SETTINGS, "Настройки", Icons.Rounded.Settings),
            DrawerEntry(MainTab.AUTH, if (viewModel.isLoggedIn) "Сменить аккаунт" else "Вход mos.ru", Icons.Rounded.AccountCircle)
        )
    }

    val filteredCollegeServices = remember(collegeServices, drawerVisibleTabs, isCollegeRegion) {
        if (isCollegeRegion) collegeServices.filter { it.tab in drawerVisibleTabs } else emptyList()
    }
    val filteredSchoolServices = remember(schoolServices, drawerVisibleTabs, isGosuslugiProvider, eventsFeedPlacement) {
        schoolServices.filter { entry ->
            if (entry.tab == MainTab.EVENTS_FEED) {
                eventsFeedPlacement == "DRAWER" && !isGosuslugiProvider
            } else {
                entry.tab in drawerVisibleTabs && !((entry.tab == MainTab.SOFT_SKILLS || entry.tab == MainTab.CIRCLES || entry.tab == MainTab.WORKBOOK) && isGosuslugiProvider)
            }
        }
    }
    val filteredAchievementServices = remember(achievementServices, drawerVisibleTabs) {
        achievementServices.filter { it.tab in drawerVisibleTabs }
    }
    val filteredSystemServices = remember(systemServices, drawerVisibleTabs) {
        systemServices.filter { it.tab == MainTab.AUTH || it.tab == MainTab.SETTINGS || it.tab in drawerVisibleTabs }
    }

    val allScrubEntries = remember(filteredCollegeServices, filteredSchoolServices, filteredAchievementServices, filteredSystemServices) {
        filteredCollegeServices + filteredSchoolServices + filteredAchievementServices + filteredSystemServices
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubY by remember { mutableFloatStateOf(0f) }
    var currentScrubbedTab by remember { mutableStateOf<MainTab?>(null) }
    val itemYMap = remember { mutableStateMapOf<MainTab, Float>() }

    fun findEntryAtY(y: Float): DrawerEntry? {
        if (itemYMap.isEmpty()) return null
        val closestTab = itemYMap.minByOrNull { abs(it.value - y) }?.key ?: return null
        return allScrubEntries.find { it.tab == closestTab }
    }

    var menuTargetRect by remember { mutableStateOf<Rect?>(null) }
    var profileTargetRect by remember { mutableStateOf<Rect?>(null) }
    var dockTargetRect by remember { mutableStateOf<Rect?>(null) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .then(
                if (isDesktop) {
                    Modifier.onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed
                        when {
                            event.key == Key.Escape -> {
                                if (searchQuery.isNotEmpty()) {
                                    searchQuery = ""
                                    true
                                } else {
                                    desktopBackRegistry?.dispatchBack() == true
                                }
                            }
                            event.isAltPressed && event.key == Key.DirectionLeft -> {
                                desktopBackRegistry?.dispatchBack() == true
                            }
                            event.key == Key.F5 || (ctrlOrMeta && event.key == Key.R) -> {
                                if (currentTab != MainTab.AUTH) {
                                    refreshCurrentScreen()
                                    true
                                } else false
                            }
                            ctrlOrMeta && (event.key == Key.K || event.key == Key.F) -> {
                                if (currentTab != MainTab.AUTH && searchPlacement != "HIDDEN") {
                                    searchFocusRequestCounter++
                                    true
                                } else false
                            }
                            ctrlOrMeta && event.key == Key.One -> { dockTabs.getOrNull(0)?.let { viewModel.selectTab(it) }; true }
                            ctrlOrMeta && event.key == Key.Two -> { dockTabs.getOrNull(1)?.let { viewModel.selectTab(it) }; true }
                            ctrlOrMeta && event.key == Key.Three -> { dockTabs.getOrNull(2)?.let { viewModel.selectTab(it) }; true }
                            ctrlOrMeta && event.key == Key.Four -> { dockTabs.getOrNull(3)?.let { viewModel.selectTab(it) }; true }
                            ctrlOrMeta && event.key == Key.Five -> { dockTabs.getOrNull(4)?.let { viewModel.selectTab(it) }; true }
                            else -> false
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        val isDesktopShell = isDesktop && currentTab != MainTab.AUTH
        val isWideDesktop = isDesktop && maxWidth >= 840.dp && currentTab != MainTab.AUTH
        val isSnowEnabled by viewModel.isSnowEnabled.collectAsState()
        val snowModeKey by viewModel.snowMode.collectAsState()
        val snowOverCards by viewModel.snowOverCards.collectAsState()
        val snowShapeKey by viewModel.snowShape.collectAsState()
        val snowCustomCount by viewModel.snowCustomCount.collectAsState()
        val snowCustomSpeed by viewModel.snowCustomSpeed.collectAsState()
        val snowCustomWind by viewModel.snowCustomWind.collectAsState()
        val snowCustomSize by viewModel.snowCustomSize.collectAsState()
        val snowMode = remember(snowModeKey) { SnowMode.fromKey(snowModeKey) }
        val snowShape = remember(snowShapeKey) { SnowShape.fromKey(snowShapeKey) }

        val drawerContentLambda: @Composable () -> Unit = {
            val sheetContent: @Composable ColumnScope.() -> Unit = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(allScrubEntries) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    isScrubbing = true
                                    scrubY = offset.y
                                    val entry = findEntryAtY(offset.y)
                                    currentScrubbedTab = entry?.tab
                                    entry?.let {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectTab(it.tab)
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    scrubY += dragAmount.y
                                    val entry = findEntryAtY(scrubY)
                                    if (entry != null && entry.tab != currentScrubbedTab) {
                                        currentScrubbedTab = entry.tab
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectTab(entry.tab)
                                    }
                                },
                                onDragEnd = {
                                    isScrubbing = false
                                    currentScrubbedTab = null
                                    if (!isWideDesktop) coroutineScope.launch { drawerState.close() }
                                },
                                onDragCancel = {
                                    isScrubbing = false
                                    currentScrubbedTab = null
                                    if (!isWideDesktop) coroutineScope.launch { drawerState.close() }
                                }
                            )
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = if (isScrubbing) 0f else 1f }
                            .verticalScroll(rememberScrollState())
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clickable {
                                    viewModel.selectTab(MainTab.SETTINGS)
                                    if (!isWideDesktop) coroutineScope.launch { drawerState.close() }
                                },
                            shape = ExpressiveCardShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!profile.avatarUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = profile.avatarUrl,
                                            contentDescription = "Аватар",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        val display = ProfileNameFormatter.resolve(profile)
                                        when {
                                            display.initials.isNotBlank() -> Text(
                                                text = display.initials,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            display.isError -> Icon(
                                                imageVector = Icons.Rounded.ErrorOutline,
                                                contentDescription = display.name,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(28.dp)
                                            )
                                            else -> CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val display = ProfileNameFormatter.resolve(profile)
                                    val regionLabel = if (ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isMoscowRegion) {
                                        "МЭШ"
                                    } else {
                                        ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.shortName
                                    }
                                    Text(
                                        text = display.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (display.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (profile.className.isNotBlank()) "${profile.className} • $regionLabel" else regionLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (activeGpa > 0.0) {
                                    Surface(
                                        shape = PillShape,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = formatDecimal(activeGpa, 2),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (filteredCollegeServices.isNotEmpty()) {
                            Text(
                                text = "КОЛЛЕДЖ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp)
                            )
                            filteredCollegeServices.forEach { entry ->
                                DrawerMenuItem(
                                    icon = entry.icon,
                                    label = entry.label,
                                    isSelected = currentTab == entry.tab,
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        itemYMap[entry.tab] = coords.boundsInRoot().top + coords.size.height / 2f
                                    },
                                    onClick = {
                                        viewModel.selectTab(entry.tab)
                                        if (!isWideDesktop) coroutineScope.launch { drawerState.close() }
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (filteredSchoolServices.isNotEmpty()) {
                            Text(
                                text = "ШКОЛЬНЫЕ СЕРВИСЫ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp)
                            )
                            filteredSchoolServices.forEach { entry ->
                                DrawerMenuItem(
                                    icon = entry.icon,
                                    label = entry.label,
                                    isSelected = currentTab == entry.tab,
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        itemYMap[entry.tab] = coords.boundsInRoot().top + coords.size.height / 2f
                                    },
                                    onClick = {
                                        viewModel.selectTab(entry.tab)
                                        if (!isWideDesktop) coroutineScope.launch { drawerState.close() }
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (filteredAchievementServices.isNotEmpty()) {
                            Text(
                                text = "АКТИВНОСТЬ И НАГРАДЫ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp)
                            )
                            filteredAchievementServices.forEach { entry ->
                                DrawerMenuItem(
                                    icon = entry.icon,
                                    label = entry.label,
                                    isSelected = currentTab == entry.tab,
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        itemYMap[entry.tab] = coords.boundsInRoot().top + coords.size.height / 2f
                                    },
                                    onClick = {
                                        viewModel.selectTab(entry.tab)
                                        if (!isWideDesktop) coroutineScope.launch { drawerState.close() }
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "СИСТЕМА",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp)
                        )
                        filteredSystemServices.forEach { entry ->
                            DrawerMenuItem(
                                icon = entry.icon,
                                label = entry.label,
                                isSelected = currentTab == entry.tab,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    itemYMap[entry.tab] = coords.boundsInRoot().top + coords.size.height / 2f
                                },
                                onClick = {
                                    viewModel.selectTab(entry.tab)
                                    if (!isWideDesktop) coroutineScope.launch { drawerState.close() }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                    }

                    if (isScrubbing && currentScrubbedTab != null) {
                        val activeEntry = allScrubEntries.find { it.tab == currentScrubbedTab }
                        if (activeEntry != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp)
                            ) {
                                Row(
                                    modifier = Modifier.offset {
                                        IntOffset(
                                            x = 16.dp.roundToPx(),
                                            y = (scrubY - 24.dp.toPx()).toInt().coerceIn(60, 2000)
                                        )
                                    },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = activeEntry.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = activeEntry.label,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isWideDesktop) {
                PermanentDrawerSheet(
                    modifier = Modifier.width(300.dp).fillMaxHeight(),
                    drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    content = sheetContent
                )
            } else {
                ModalDrawerSheet(
                    modifier = Modifier.width(320.dp).fillMaxHeight(),
                    drawerContainerColor = if (isScrubbing) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow,
                    content = sheetContent
                )
            }
        }

        val mainScaffoldContent: @Composable () -> Unit = {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(bottom = if (currentTab != MainTab.AUTH) 88.dp else 16.dp)
                        )
                    },
                    topBar = {
                        if (currentTab != MainTab.AUTH && !isDashboardEditMode) {
                            val density = LocalDensity.current
                            val headerRampPx = with(density) { 44.dp.toPx() }
                            val headerOverscrollPx = with(density) { 48.dp.toPx() }
                            val topBarShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                            val isMenuActive = isTopMenu && topMenuState.isVisible
                            val headerTranslationYProvider = {
                                if (isTopMenu) topMenuState.currentHeightPx else 0f
                            }
                            val headerContainerColor = MaterialTheme.colorScheme.surfaceContainer
                            val hasModalScreen = isCalculatorActive || isGiftSendActive
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (!isMenuActive) {
                                            Modifier
                                                .cardBackdropBlur(topBarShape)
                                                .background(headerContainerColor, topBarShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsTopHeight(WindowInsets.statusBars)
                                )
                                Surface(
                                    shape = topBarShape,
                                    color = if (isMenuActive) headerContainerColor else Color.Transparent,
                                    shadowElevation = 0.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isMenuActive) {
                                                Modifier
                                                    .graphicsLayer {
                                                        translationY = headerTranslationYProvider()
                                                    }
                                                    .cardBackdropBlur(topBarShape, headerTranslationYProvider)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .pullDownTopMenuFromHeader(
                                            enabled = isTopMenu && !isDashboardEditMode && !hasModalScreen,
                                            state = topMenuState,
                                            coroutineScope = coroutineScope,
                                            haptic = haptic,
                                            rampDistancePx = headerRampPx,
                                            maxOverscrollPx = headerOverscrollPx
                                        )
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        if (isSnowEnabled && (snowMode == SnowMode.HEADER || !snowOverCards)) {
                                            SnowfallOverlay(
                                                mode = snowMode,
                                                shape = snowShape,
                                                customCount = snowCustomCount,
                                                customSpeed = snowCustomSpeed,
                                                customWind = snowCustomWind,
                                                customSizeScale = snowCustomSize,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        }
                                        val headerIconTint = MaterialTheme.colorScheme.onSurface
                                        CenterAlignedTopAppBar(
                                            windowInsets = WindowInsets(0, 0, 0, 0),
                                            title = {
                                                Text(
                                                    text = tabTitle(currentTab),
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.titleLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            navigationIcon = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (!isWideDesktop) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(48.dp)
                                                                .clip(CircleShape)
                                                                .onGloballyPositioned { if (showOnboardingGuide) menuTargetRect = it.boundsInRoot() }
                                                                .combinedClickable(
                                                                    onClick = {
                                                                        if (isTopMenu) {
                                                                            coroutineScope.launch { topMenuState.open() }
                                                                        } else {
                                                                            coroutineScope.launch { drawerState.open() }
                                                                        }
                                                                    },
                                                                    onLongClick = {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                        showTopMenuContextMenu = true
                                                                    }
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.Menu,
                                                                contentDescription = "Меню",
                                                                tint = headerIconTint
                                                            )
                                                            MenuButtonContextMenu(
                                                                expanded = showTopMenuContextMenu,
                                                                onDismiss = { showTopMenuContextMenu = false },
                                                                onOpenDashboardSections = { viewModel.enterDashboardEditMode() },
                                                                onOpenDockSettings = { showDockTabsDialog = true },
                                                                onOpenDrawerSettings = { showDrawerVisibilityDialog = true },
                                                                menuStyle = menuStyle,
                                                                onSelectMenuStyle = { viewModel.setMenuStyle(it) }
                                                            )
                                                        }
                                                    }
                                                    val privacyModeState = LocalPrivacyMode.current
                                                    val openPrivacySheet = LocalOpenPrivacyModeSheet.current
                                                    PrivacyModeQuickOffButton(
                                                        visible = privacyModeState.isEnabled,
                                                        floatingStyle = false,
                                                        onDisable = { viewModel.disablePrivacyMode() },
                                                        onOpenSettings = openPrivacySheet
                                                    )
                                                    if (eventsFeedPlacement == "HEADER_LEFT" && !isGosuslugiProvider) {
                                                        IconButton(
                                                            onClick = { viewModel.selectTab(MainTab.EVENTS_FEED) }
                                                        ) {
                                                            HeaderNotificationsBellIcon(
                                                                hasUnread = hasUnreadEvents,
                                                                tint = headerIconTint
                                                            )
                                                        }
                                                    }
                                                    if (searchPlacement == "HEADER_LEFT") {
                                                        IconButton(
                                                            onClick = {
                                                                searchQuery = ""
                                                                isSearchOpen = true
                                                            }
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.Search,
                                                                contentDescription = "Поиск",
                                                                tint = headerIconTint
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                        actions = {
                                            val isOffline by viewModel.isOffline.collectAsState()
                                            if (isOffline) {
                                                Surface(
                                                    shape = PillShape,
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                    modifier = Modifier.padding(end = 6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.CloudOff,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(13.dp),
                                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            "Офлайн",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onErrorContainer
                                                        )
                                                    }
                                                }
                                            }

                                            if (searchPlacement == "HEADER_RIGHT") {
                                                IconButton(
                                                    onClick = {
                                                        searchQuery = ""
                                                        isSearchOpen = true
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Search,
                                                        contentDescription = "Поиск",
                                                        tint = headerIconTint
                                                    )
                                                }
                                            }

                                            if (eventsFeedPlacement == "HEADER_PROFILE_LEFT" && !isGosuslugiProvider) {
                                                IconButton(
                                                    onClick = { viewModel.selectTab(MainTab.EVENTS_FEED) }
                                                ) {
                                                    HeaderNotificationsBellIcon(
                                                        hasUnread = hasUnreadEvents,
                                                        tint = headerIconTint
                                                    )
                                                }
                                            }

                                            IconButton(
                                                onClick = { viewModel.selectTab(MainTab.SETTINGS) },
                                                modifier = Modifier.onGloballyPositioned { if (showOnboardingGuide) profileTargetRect = it.boundsInRoot() }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (!profile.avatarUrl.isNullOrBlank()) {
                                                        AsyncImage(
                                                            model = profile.avatarUrl,
                                                            contentDescription = "Аватар",
                                                            modifier = Modifier.fillMaxSize(),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    } else {
                                                        val display = ProfileNameFormatter.resolve(profile)
                                                        when {
                                                            display.initials.isNotBlank() -> Text(
                                                                text = display.initials,
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                            display.isError -> Icon(
                                                                imageVector = Icons.Rounded.ErrorOutline,
                                                                contentDescription = display.name,
                                                                tint = MaterialTheme.colorScheme.error,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                            else -> CircularProgressIndicator(
                                                                modifier = Modifier.size(18.dp),
                                                                strokeWidth = 2.dp,
                                                                color = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                            containerColor = Color.Transparent,
                                            navigationIconContentColor = headerIconTint,
                                            actionIconContentColor = headerIconTint
                                        )
                                    )
                                    }
                                }
                            }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface
                ) { paddingValues ->
                    val topPad = if (currentTab == MainTab.AUTH) 0.dp else paddingValues.calculateTopPadding()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topPad),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        if (isSnowEnabled && !snowOverCards && snowMode != SnowMode.HEADER && currentTab != MainTab.AUTH) {
                            SnowfallOverlay(
                                mode = snowMode,
                                shape = snowShape,
                                customCount = snowCustomCount,
                                customSpeed = snowCustomSpeed,
                                customWind = snowCustomWind,
                                customSizeScale = snowCustomSize,
                                alphaMultiplier = 0.45f,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        val liveBackdropState = LocalLiveBackdropBlur.current
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 960.dp)
                                .liveBackdropSource(liveBackdropState)
                        ) {
                            if (currentTab in dockTabs) {
                                HorizontalPager(
                                    state = pagerState,
                                    // Keep only the adjacent page composed. The dock screens contain
                                    // expensive cards, images and blur effects; precomposing three
                                    // pages makes tab changes compete with scrolling on iOS.
                                beyondViewportPageCount = 1,
                                    userScrollEnabled = !isDashboardEditMode && !isDesktop,
                                    modifier = Modifier.fillMaxSize()
                                ) { page ->
                                    dockTabs.getOrNull(page)?.let { pageTab ->
                                        TabScreenContent(
                                            tab = pageTab,
                                            viewModel = viewModel,
                                            isMonetEnabled = isMonetEnabled,
                                            onToggleMonet = onToggleMonet
                                        )
                                    }
                                }
                            } else {
                                AnimatedContent(
                                    targetState = currentTab,
                                    transitionSpec = {
                                        fadeIn(animationSpec = spring(stiffness = 500f)) togetherWith
                                            fadeOut(animationSpec = spring(stiffness = 500f))
                                    },
                                    label = "SecondaryScreen"
                                ) { tab ->
                                    TabScreenContent(
                                        tab = tab,
                                        viewModel = viewModel,
                                        isMonetEnabled = isMonetEnabled,
                                        onToggleMonet = onToggleMonet
                                    )
                                }
                            }
                        }

                        if (currentTab != MainTab.AUTH && !isDashboardEditMode) {
                            val isHaptic = LocalHapticFeedbackEnabled.current
                            val onDockTabSelected: (MainTab) -> Unit = { tab ->
                                if (isHaptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.selectTab(tab)
                                val targetIndex = dockTabs.indexOf(tab)
                                if (targetIndex >= 0 && pagerState.currentPage != targetIndex) {
                                    coroutineScope.launch {
                                        pagerState.scrollToPage(targetIndex)
                                    }
                                }
                            }
                            AnimatedContent(
                                targetState = isSearchOpen,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .widthIn(max = 600.dp),
                                transitionSpec = {
                                    if (targetState) {
                                        (fadeIn(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
                                            slideInVertically(spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 2 } +
                                            scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f))) togetherWith
                                            (fadeOut(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
                                                slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 3 } +
                                                scaleOut(targetScale = 0.94f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)))
                                    } else {
                                        (fadeIn(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
                                            slideInVertically(spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 3 } +
                                            scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f))) togetherWith
                                            (fadeOut(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
                                                slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 2 } +
                                                scaleOut(targetScale = 0.92f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)))
                                    }
                                },
                                label = "dock_search_morph"
                            ) { searchActive ->
                                if (searchActive) {
                                    val searchResults = remember(searchQuery) {
                                        viewModel.searchApp(searchQuery).map { r ->
                                            DockSearchResultMinimal(
                                                id = r.id,
                                                title = r.title,
                                                subtitle = r.subtitle,
                                                targetTab = r.targetTab,
                                                icon = mainTabMeta(r.targetTab).first,
                                                payload = r
                                            )
                                        }
                                    }
                                    DockSearchBar(
                                        query = searchQuery,
                                        onQueryChange = { searchQuery = it },
                                        results = searchResults,
                                        onResultClick = { result ->
                                            isSearchOpen = false
                                            searchQuery = ""
                                            val fullResult = result.payload as? ru.mesh.expressive.ui.viewmodel.DockSearchResult
                                            if (fullResult != null) {
                                                viewModel.navigateFromSearch(fullResult)
                                                val idx = dockTabs.indexOf(fullResult.targetTab)
                                                if (idx >= 0 && pagerState.currentPage != idx) {
                                                    coroutineScope.launch { pagerState.scrollToPage(idx) }
                                                }
                                            } else {
                                                onDockTabSelected(result.targetTab)
                                            }
                                        },
                                        onDismiss = {
                                            isSearchOpen = false
                                            searchQuery = ""
                                        }
                                    )
                                } else if (dockStyle == "CAPSULE") {
                                    val effectiveRightAction = when (searchPlacement) {
                                        "DOCK" -> "SEARCH"
                                        else -> if (dockRightAction == "SEARCH") "NONE" else dockRightAction
                                    }
                                    ExpressiveCapsuleDock(
                                        currentTab = currentTab,
                                        tabs = dockTabs,
                                        onTabSelected = onDockTabSelected,
                                        rightAction = effectiveRightAction,
                                        dockOpacity = dockOpacity,
                                        onRightActionClick = {
                                            when (effectiveRightAction) {
                                                "SETTINGS" -> viewModel.selectTab(MainTab.SETTINGS)
                                                "SEARCH" -> {
                                                    searchQuery = ""
                                                    isSearchOpen = true
                                                }
                                                "DRAWER" -> if (isTopMenu) {
                                                    coroutineScope.launch { topMenuState.open() }
                                                } else if (!isWideDesktop) {
                                                    coroutineScope.launch { drawerState.open() }
                                                }
                                            }
                                        },
                                        onRightActionLongClick = if (effectiveRightAction == "DRAWER") {
                                            { showDockMenuContextMenu = true }
                                        } else {
                                            null
                                        },
                                        rightActionMenuContent = {
                                            if (effectiveRightAction == "DRAWER") {
                                                MenuButtonContextMenu(
                                                    expanded = showDockMenuContextMenu,
                                                    onDismiss = { showDockMenuContextMenu = false },
                                                    onOpenDashboardSections = { viewModel.enterDashboardEditMode() },
                                                    onOpenDockSettings = { showDockTabsDialog = true },
                                                    onOpenDrawerSettings = { showDrawerVisibilityDialog = true },
                                                    menuStyle = menuStyle,
                                                    onSelectMenuStyle = { viewModel.setMenuStyle(it) }
                                                )
                                            }
                                        },
                                        modifier = Modifier.onGloballyPositioned { dockTargetRect = it.boundsInRoot() }
                                    )
                                } else {
                                    ExpressiveFloatingDock(
                                        currentTab = currentTab,
                                        tabs = dockTabs,
                                        onTabSelected = onDockTabSelected,
                                        dockOpacity = dockOpacity,
                                        onSearchClick = if (searchPlacement == "DOCK") {
                                            {
                                                searchQuery = ""
                                                isSearchOpen = true
                                            }
                                        } else {
                                            null
                                        },
                                        modifier = Modifier.onGloballyPositioned { dockTargetRect = it.boundsInRoot() }
                                    )
                                }
                            }
                        }
                    }
                }
                if (isSnowEnabled && snowOverCards && snowMode != SnowMode.HEADER && currentTab != MainTab.AUTH) {
                    SnowfallOverlay(
                        mode = snowMode,
                        shape = snowShape,
                        customCount = snowCustomCount,
                        customSpeed = snowCustomSpeed,
                        customWind = snowCustomWind,
                        customSizeScale = snowCustomSize,
                        alphaMultiplier = 0.45f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (isDesktopShell) {
            val primaryDesktopEntries = remember(dockTabs) {
                dockTabs.map { tab ->
                    val (icon, _, shortName) = mainTabMeta(tab)
                    DesktopNavEntry(
                        tab = tab,
                        label = tabTitle(tab),
                        shortLabel = shortName,
                        icon = icon
                    )
                }
            }
            val collegeDesktopEntries = remember(filteredCollegeServices, dockTabs) {
                filteredCollegeServices
                    .filter { it.tab !in dockTabs }
                    .map { DesktopNavEntry(it.tab, it.label, mainTabMeta(it.tab).third, it.icon) }
            }
            val schoolDesktopEntries = remember(filteredSchoolServices, dockTabs) {
                filteredSchoolServices
                    .filter { it.tab !in dockTabs && it.tab != MainTab.EVENTS_FEED }
                    .map { DesktopNavEntry(it.tab, it.label, mainTabMeta(it.tab).third, it.icon) }
            }
            val achievementDesktopEntries = remember(filteredAchievementServices, dockTabs) {
                filteredAchievementServices
                    .filter { it.tab !in dockTabs }
                    .map { DesktopNavEntry(it.tab, it.label, mainTabMeta(it.tab).third, it.icon) }
            }
            val systemDesktopEntries = remember(filteredSystemServices, dockTabs) {
                filteredSystemServices
                    .filter { it.tab !in dockTabs }
                    .map { DesktopNavEntry(it.tab, it.label, mainTabMeta(it.tab).third, it.icon) }
            }
            val desktopSearchResults = remember(searchQuery, currentTab) {
                if (searchQuery.isBlank()) {
                    emptyList()
                } else {
                    viewModel.searchApp(searchQuery).map { r ->
                        DockSearchResultMinimal(
                            id = r.id,
                            title = r.title,
                            subtitle = r.subtitle,
                            targetTab = r.targetTab,
                            icon = mainTabMeta(r.targetTab).first,
                            payload = r
                        )
                    }
                }
            }
            val effectiveRailExpanded = desktopRailExpanded && isWideDesktop
            val canGoBack = (desktopBackRegistry?.canNavigateBack == true) ||
                searchQuery.isNotBlank() ||
                canNavigateBack ||
                isCalculatorActive ||
                isGiftSendActive ||
                isDashboardEditMode

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (showWallpaper) Color.Transparent
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
            ) {
                DesktopNavigationRail(
                    currentTab = currentTab,
                    expanded = effectiveRailExpanded,
                    onToggleExpanded = { desktopRailExpanded = !desktopRailExpanded },
                    profile = profile,
                    activeGpa = activeGpa,
                    primaryEntries = primaryDesktopEntries,
                    collegeEntries = collegeDesktopEntries,
                    schoolEntries = schoolDesktopEntries,
                    achievementEntries = achievementDesktopEntries,
                    systemEntries = systemDesktopEntries,
                    onSelectTab = { tab ->
                        viewModel.selectTab(tab)
                        val idx = dockTabs.indexOf(tab)
                        if (idx >= 0 && pagerState.currentPage != idx) {
                            coroutineScope.launch { pagerState.scrollToPage(idx) }
                        }
                    },
                    modifier = if (showOnboardingGuide) {
                Modifier.onGloballyPositioned { menuTargetRect = it.boundsInRoot() }
            } else {
                Modifier
            }
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    DesktopTopBar(
                        title = tabTitle(currentTab),
                        canNavigateBack = canGoBack,
                        onBack = {
                            if (searchQuery.isNotBlank()) {
                                searchQuery = ""
                            } else if (desktopBackRegistry?.dispatchBack() != true) {
                                viewModel.navigateBack()
                            }
                        },
                        isRefreshing = effectiveRefreshing,
                        onRefresh = { refreshCurrentScreen() },
                        isOffline = isOffline,
                        showSearch = searchPlacement != "HIDDEN",
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        searchResults = desktopSearchResults,
                        onSearchResultClick = { result ->
                            searchQuery = ""
                            val fullResult = result.payload as? ru.mesh.expressive.ui.viewmodel.DockSearchResult
                            if (fullResult != null) {
                                viewModel.navigateFromSearch(fullResult)
                                val idx = dockTabs.indexOf(fullResult.targetTab)
                                if (idx >= 0 && pagerState.currentPage != idx) {
                                    coroutineScope.launch { pagerState.scrollToPage(idx) }
                                }
                            } else {
                                viewModel.selectTab(result.targetTab)
                            }
                        },
                        searchFocusRequestCounter = searchFocusRequestCounter,
                        showDashboardEditAction = currentTab == MainTab.DASHBOARD,
                        isDashboardEditMode = isDashboardEditMode,
                        onToggleDashboardEditMode = {
                            if (isDashboardEditMode) viewModel.exitDashboardEditMode()
                            else viewModel.enterDashboardEditMode()
                        },
                        showEventsButton = eventsFeedPlacement != "HIDDEN" && !isGosuslugiProvider,
                        isEventsSelected = currentTab == MainTab.EVENTS_FEED,
                        onOpenEvents = { viewModel.selectTab(MainTab.EVENTS_FEED) }
                    )

                    DesktopWorkspaceSurface(
                        isRefreshing = effectiveRefreshing,
                        hasWallpaper = showWallpaper,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (isSnowEnabled && !snowOverCards && snowMode != SnowMode.HEADER) {
                                SnowfallOverlay(
                                    mode = snowMode,
                                    shape = snowShape,
                                    customCount = snowCustomCount,
                                    customSpeed = snowCustomSpeed,
                                    customWind = snowCustomWind,
                                    customSizeScale = snowCustomSize,
                                    alphaMultiplier = 0.45f,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 1160.dp)
                            ) {
                                Crossfade(
                                    targetState = currentTab,
                                    animationSpec = tween(durationMillis = 130),
                                    label = "DesktopTabContent"
                                ) { tab ->
                                    TabScreenContent(
                                        tab = tab,
                                        viewModel = viewModel,
                                        isMonetEnabled = isMonetEnabled,
                                        onToggleMonet = onToggleMonet
                                    )
                                }
                            }

                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 16.dp)
                            )

                            if (isSnowEnabled && snowOverCards && snowMode != SnowMode.HEADER) {
                                SnowfallOverlay(
                                    mode = snowMode,
                                    shape = snowShape,
                                    customCount = snowCustomCount,
                                    customSpeed = snowCustomSpeed,
                                    customWind = snowCustomWind,
                                    customSizeScale = snowCustomSize,
                                    alphaMultiplier = 0.45f,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        } else if (isWideDesktop) {
            PermanentNavigationDrawer(
                drawerContent = drawerContentLambda,
                content = mainScaffoldContent
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = !isScrubbing && !isTopMenu,
                scrimColor = if (isScrubbing) Color.Transparent else DrawerDefaults.scrimColor,
                drawerContent = drawerContentLambda,
                content = mainScaffoldContent
            )
        }

        if (isTopMenu && currentTab != MainTab.AUTH) {
            TopPullMenuScrim(state = topMenuState)
        }

        AnimatedVisibility(
            visible = isCalculatorActive && calculatorSubject != null,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f)
            ) { it / 4 } + fadeIn(animationSpec = spring(stiffness = 460f)),
            exit = fadeOut(animationSpec = spring(stiffness = 500f)) + scaleOut(
                targetScale = 0.94f,
                animationSpec = spring(stiffness = 500f)
            )
        ) {
            calculatorSubject?.let { subj ->
                MarkCalculatorScreen(
                    subject = subj,
                    viewModel = viewModel,
                    onBack = { viewModel.closeMarkCalculator() }
                )
            }
        }

        AnimatedVisibility(
            visible = !isCalculatorActive && isGiftSendActive,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f)
            ) { it / 4 } + fadeIn(animationSpec = spring(stiffness = 460f)),
            exit = fadeOut(animationSpec = spring(stiffness = 500f)) + scaleOut(
                targetScale = 0.94f,
                animationSpec = spring(stiffness = 500f)
            )
        ) {
            GiftSendScreen(viewModel = viewModel)
        }

        if (isTopMenu && currentTab != MainTab.AUTH) {
            val topMenuSections = remember(
                filteredCollegeServices,
                filteredSchoolServices,
                filteredAchievementServices,
                filteredSystemServices
            ) {
                buildList {
                    if (filteredCollegeServices.isNotEmpty()) {
                        add(
                            NavMenuSection(
                                title = "КОЛЛЕДЖ",
                                entries = filteredCollegeServices.map { NavMenuEntry(it.tab, it.label, it.icon) }
                            )
                        )
                    }
                    if (filteredSchoolServices.isNotEmpty()) {
                        add(
                            NavMenuSection(
                                title = "ОБРАЗОВАНИЕ",
                                entries = filteredSchoolServices.map { NavMenuEntry(it.tab, it.label, it.icon) }
                            )
                        )
                    }
                    if (filteredAchievementServices.isNotEmpty()) {
                        add(
                            NavMenuSection(
                                title = "ДОСТИЖЕНИЯ",
                                entries = filteredAchievementServices.map { NavMenuEntry(it.tab, it.label, it.icon) }
                            )
                        )
                    }
                    if (filteredSystemServices.isNotEmpty()) {
                        add(
                            NavMenuSection(
                                title = "СИСТЕМА",
                                entries = filteredSystemServices.map { NavMenuEntry(it.tab, it.label, it.icon) }
                            )
                        )
                    }
                }
            }
            TopPullNavigationMenu(
                state = topMenuState,
                profile = profile,
                activeGpa = activeGpa,
                currentTab = currentTab,
                sections = topMenuSections,
                onSelectTab = { viewModel.selectTab(it) },
                onOpenSettings = { viewModel.selectTab(MainTab.SETTINGS) },
                onOpenMenuConfig = { showDrawerVisibilityDialog = true }
            )
        }

        LessonDetailBottomSheet(viewModel = viewModel)
        MarkDetailBottomSheet(viewModel = viewModel)
        HomeworkDetailBottomSheet(viewModel = viewModel)
        TestExecutionWebViewDialog(viewModel = viewModel)
        CdzSolveOverlay(viewModel = viewModel)
        CdzResultOverlay(viewModel = viewModel)

        if (showOnboardingGuide && currentTab != MainTab.AUTH) {
            OnboardingGuideOverlay(
                menuRect = menuTargetRect,
                profileRect = profileTargetRect,
                dockRect = dockTargetRect,
                isTopMenu = isTopMenu,
                initialUpdatesEnabled = isAutoUpdatesAndCounterEnabled,
                onUpdatesEnabledChange = { viewModel.toggleAutoUpdatesAndCounter(it) },
                onDismiss = { viewModel.completeOnboardingGuide() }
            )
        }

        if (showDockTabsDialog) {
            val allAvailableTabs = remember(isGosuslugiProvider, isCollegeRegion) {
                MainTab.entries.filter {
                    it != MainTab.AUTH &&
                        !(it == MainTab.SOFT_SKILLS && isGosuslugiProvider) &&
                        !(it == MainTab.WORKBOOK && isGosuslugiProvider) &&
                        (isCollegeRegion || (it != MainTab.GRADEBOOK && it != MainTab.STUDENT_CARD))
                }
            }
            DockTabsEditorDialog(
                currentTabs = dockTabs,
                allAvailableTabs = allAvailableTabs,
                tabLabel = { mainTabMeta(it).third },
                tabIcon = { mainTabMeta(it).first },
                onSave = { tabs ->
                    viewModel.setDockTabs(tabs)
                    showDockTabsDialog = false
                },
                onReset = {
                    viewModel.resetDockTabs()
                    showDockTabsDialog = false
                },
                onDismiss = { showDockTabsDialog = false }
            )
        }

        if (showDrawerVisibilityDialog) {
            val allDrawerTabs = remember(isGosuslugiProvider, isCollegeRegion) {
                buildAllDrawerTabs(
                    isCollegeRegion = isCollegeRegion,
                    isGosuslugiProvider = isGosuslugiProvider,
                    includeMoskvenok = true
                )
            }
            DrawerVisibilityDialog(
                visibleTabs = drawerVisibleTabs,
                allDrawerTabs = allDrawerTabs,
                tabLabel = { mainTabMeta(it).third },
                tabIcon = { mainTabMeta(it).first },
                onToggleTab = { tab, visible ->
                    viewModel.toggleDrawerTabVisibility(tab, visible)
                },
                onDismiss = { showDrawerVisibilityDialog = false },
                menuStyle = menuStyle,
                onSelectMenuStyle = { viewModel.setMenuStyle(it) }
            )
        }

        availableUpdate?.let { release ->
            UpdateAvailableDialog(
                releaseInfo = release,
                onDismiss = { viewModel.dismissUpdateDialog(skipThisVersion = true) },
                onFallbackOpenBrowser = { targetUrl ->
                    openExternalUrl(targetUrl)
                    viewModel.dismissUpdateDialog(skipThisVersion = false)
                }
            )
        }

        if (isTokenRefreshing && !isTokenRefreshOverlayDismissed) {
            TokenRefreshOverlay(
                onDismiss = { viewModel.dismissTokenRefreshOverlay() }
            )
        }

        if (showReAuthDialog) {
            ReAuthDialog(
                onDismiss = { viewModel.dismissReAuthDialog() },
                onReAuth = {
                    viewModel.dismissReAuthDialog()
                    viewModel.selectTab(MainTab.AUTH)
                }
            )
        }
    }
}

private fun tabTitle(tab: MainTab): String = when (tab) {
    MainTab.DASHBOARD -> "Дневник МЭШ"
    MainTab.SCHEDULE -> "Расписание"
    MainTab.HOMEWORK -> "Задания"
    MainTab.MARKS -> "Оценки"
    MainTab.EXAMS -> "Портфолио и Экзамены"
    MainTab.PORTFOLIO -> "Портфолио и Экзамены"
    MainTab.GIFTS -> "Подарки и Звезды"
    MainTab.TOURNAMENTS -> "Турниры на звёзды"
    MainTab.CLASSMATES -> "Мой класс"
    MainTab.CIRCLES -> "Кружки и секции"
    MainTab.SOFT_SKILLS -> "Учебные навыки"
    MainTab.WORKBOOK -> "Электронная тетрадь"
    MainTab.RATING -> "Рейтинг"
    MainTab.ATTENDANCE -> "Посещаемость"
    MainTab.MEALS -> "Москвёнок"
    MainTab.MOSKVENOK -> "Карта «Москвёнок»"
    MainTab.EVENTS_FEED -> "Лента событий"
    MainTab.GRADEBOOK -> "Зачетная книжка"
    MainTab.STUDENT_CARD -> "Студенческий билет"
    MainTab.SETTINGS -> "Настройки"
    MainTab.AUTH -> "Авторизация"
}

@Composable
private fun TabScreenContent(
    tab: MainTab,
    viewModel: MeshMainViewModel,
    isMonetEnabled: Boolean,
    onToggleMonet: (Boolean) -> Unit
) {
    when (tab) {
        MainTab.DASHBOARD -> DashboardScreen(
            viewModel = viewModel,
            onNavigate = { viewModel.selectTab(it) }
        )
        MainTab.SCHEDULE -> ScheduleScreen(viewModel = viewModel)
        MainTab.HOMEWORK -> HomeworkScreen(viewModel = viewModel)
        MainTab.MARKS -> MarksScreen(viewModel = viewModel)
        MainTab.EXAMS -> PortfolioScreen(viewModel = viewModel, initialTabIndex = 3)
        MainTab.PORTFOLIO -> PortfolioScreen(viewModel = viewModel)
        MainTab.GIFTS -> GiftsScreen(
            viewModel = viewModel,
            onOpenTournaments = { viewModel.selectTab(MainTab.TOURNAMENTS) }
        )
        MainTab.TOURNAMENTS -> TournamentsScreen(viewModel = viewModel)
        MainTab.CLASSMATES -> ClassmatesScreen(viewModel = viewModel)
        MainTab.CIRCLES -> CirclesScreen(viewModel = viewModel)
        MainTab.SOFT_SKILLS -> SoftSkillsScreen(viewModel = viewModel)
        MainTab.WORKBOOK -> WorkbookScreen(viewModel = viewModel)
        MainTab.RATING -> RatingScreen(viewModel = viewModel)
        MainTab.ATTENDANCE -> AttendanceScreen(viewModel = viewModel)
        MainTab.MEALS -> MealsScreen(viewModel = viewModel)
        MainTab.MOSKVENOK -> MoskvenokScreen(viewModel = viewModel)
        MainTab.EVENTS_FEED -> EventsFeedScreen(viewModel = viewModel)
        MainTab.GRADEBOOK -> GradebookScreen(viewModel = viewModel)
        MainTab.STUDENT_CARD -> StudentCardScreen(viewModel = viewModel)
        MainTab.AUTH -> AuthScreen(
            viewModel = viewModel,
            onAuthSuccess = { viewModel.selectTab(MainTab.DASHBOARD) }
        )
        MainTab.SETTINGS -> SettingsScreen(
            viewModel = viewModel,
            isMonetEnabled = isMonetEnabled,
            onToggleMonet = onToggleMonet,
            onNavigateToAuth = { viewModel.selectTab(MainTab.AUTH) }
        )
    }
}

@Composable
fun DrawerMenuItem(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        label = {
            Text(
                text = label,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1
            )
        },
        selected = isSelected,
        onClick = onClick,
        modifier = modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        shape = PillShape,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}

@Composable
private fun HeaderNotificationsBellIcon(
    hasUnread: Boolean,
    tint: Color
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Rounded.Notifications,
            contentDescription = "Лента событий",
            tint = tint
        )
        AnimatedVisibility(
            visible = hasUnread,
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.4f,
                animationSpec = spring(dampingRatio = 0.75f, stiffness = 450f)
            ),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.4f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-1).dp, y = 1.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(1.5.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}

@Composable
fun ExpressiveFloatingDock(
    currentTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    tabs: List<MainTab> = listOf(MainTab.DASHBOARD, MainTab.SCHEDULE, MainTab.HOMEWORK, MainTab.MARKS),
    dockOpacity: Float = 1f,
    onSearchClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val tabEntries = remember(tabs) {
        tabs.map { tab ->
            val (activeIcon, inactiveIcon, label) = mainTabMeta(tab)
            Triple(tab, activeIcon to inactiveIcon, label)
        }
    }
    val tabEntriesState by rememberUpdatedState(tabEntries)

    val currentTabState by rememberUpdatedState(currentTab)
    val onTabSelectedState by rememberUpdatedState(onTabSelected)
    var dockWidth by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val spatialSpring = remember { spring<Float>(dampingRatio = 0.85f, stiffness = 500f) }
    val dpSpring = remember { spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.85f, stiffness = 500f) }
    val colorSpring = remember { spring<Color>(dampingRatio = 1f, stiffness = 900f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onGloballyPositioned { coords ->
                        dockWidth = coords.size.width.toFloat()
                    }
                    .pointerInput(tabEntries.size) {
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
                                        val entries = tabEntriesState
                                        if (dockWidth > 0f && entries.isNotEmpty()) {
                                            val slotWidth = dockWidth / entries.size.toFloat()
                                            val slotIndex = (change.position.x / slotWidth).toInt().coerceIn(0, entries.lastIndex)
                                            val targetTab = entries[slotIndex].first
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
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabEntries.forEachIndexed { index, (tab, icons, label) ->
                    val isSelected = currentTab == tab
                    val isFirst = index == 0
                    val isLast = index == tabEntries.lastIndex

                    val segmentWeight by animateFloatAsState(
                        targetValue = if (isSelected) 2.1f else 1f,
                        animationSpec = spatialSpring,
                        label = "dockWeight_$index"
                    )
                    val startRadius by animateDpAsState(
                        targetValue = if (isSelected || isFirst) 28.dp else 12.dp,
                        animationSpec = dpSpring,
                        label = "dockStartRadius_$index"
                    )
                    val endRadius by animateDpAsState(
                        targetValue = if (isSelected || (isLast && onSearchClick == null)) 28.dp else 12.dp,
                        animationSpec = dpSpring,
                        label = "dockEndRadius_$index"
                    )
                    val containerColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = dockOpacity)
                        },
                        animationSpec = colorSpring,
                        label = "dockBg_$index"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = colorSpring,
                        label = "dockFg_$index"
                    )
                    val shadowElevation by animateDpAsState(
                        targetValue = when {
                            isSelected && isDragging -> 8.dp
                            isSelected -> 4.dp
                            else -> 1.dp
                        },
                        animationSpec = dpSpring,
                        label = "dockElev_$index"
                    )
                    val activeScale by animateFloatAsState(
                        targetValue = if (isSelected && isDragging) 1.04f else 1f,
                        animationSpec = spatialSpring,
                        label = "dockScale_$index"
                    )

                    val segmentShape = RoundedCornerShape(
                        topStart = startRadius,
                        bottomStart = startRadius,
                        topEnd = endRadius,
                        bottomEnd = endRadius
                    )

                    Surface(
                        modifier = Modifier
                            .weight(segmentWeight)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = activeScale
                                scaleY = activeScale
                            }
                            .then(
                                if (!isSelected) Modifier.liveDockBackdropBlur(segmentShape)
                                else Modifier
                            )
                            .clip(segmentShape)
                            .clickable { onTabSelected(tab) },
                        shape = segmentShape,
                        color = containerColor,
                        shadowElevation = if (dockOpacity >= 0.99f) shadowElevation else 0.dp
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (isSelected) 12.dp else 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) icons.first else icons.second,
                                    contentDescription = label,
                                    tint = contentColor,
                                    modifier = Modifier.size(if (isSelected) 20.dp else 22.dp)
                                )
                                AnimatedVisibility(
                                    visible = isSelected,
                                    enter = fadeIn(animationSpec = spring(dampingRatio = 1f, stiffness = 1600f)) +
                                        expandHorizontally(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)),
                                    exit = fadeOut(animationSpec = spring(dampingRatio = 1f, stiffness = 1600f)) +
                                        shrinkHorizontally(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = contentColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (onSearchClick != null) {
                val searchShape = RoundedCornerShape(
                    topStart = 12.dp,
                    bottomStart = 12.dp,
                    topEnd = 28.dp,
                    bottomEnd = 28.dp
                )
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSearchClick()
                    },
                    modifier = Modifier
                        .width(54.dp)
                        .fillMaxHeight(),
                    shape = searchShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shadowElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Поиск",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
