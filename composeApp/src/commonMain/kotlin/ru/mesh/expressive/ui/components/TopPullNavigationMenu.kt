package ru.mesh.expressive.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import ru.mesh.expressive.data.model.PrivacyMaskCategory
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.viewmodel.MainTab
import ru.mesh.expressive.util.ProfileNameFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

data class NavMenuEntry(
    val tab: MainTab,
    val label: String,
    val icon: ImageVector
)

data class NavMenuSection(
    val title: String?,
    val entries: List<NavMenuEntry>
)

@Stable
class TopPullMenuState(
    initialFallbackHeightPx: Float = 1400f
) {
    val heightAnim = Animatable(0f)
    var dragHeightPx by mutableFloatStateOf(0f)
    var maxPanelHeightPx by mutableFloatStateOf(initialFallbackHeightPx)
    var statusBarHeightPx by mutableFloatStateOf(0f)
    var isDragging by mutableStateOf(false)
    var pendingOpen by mutableStateOf(false)
    var hasMeasured by mutableStateOf(false)
    var crossedThresholdHaptic by mutableStateOf(false)

    val maxDragPx: Float
        get() = (maxPanelHeightPx - statusBarHeightPx).coerceAtLeast(1f)

    val currentHeightPx: Float
        get() = (if (isDragging) dragHeightPx else heightAnim.value).coerceAtLeast(0f)

    val progress: Float
        get() = (currentHeightPx / maxDragPx).coerceIn(0f, 1.15f)

    val isVisible: Boolean by derivedStateOf {
        currentHeightPx > 1f || isDragging || pendingOpen
    }

    val isOpen: Boolean by derivedStateOf {
        currentHeightPx >= maxDragPx * 0.4f || pendingOpen
    }

    fun snapDragTo(targetHeightPx: Float) {
        dragHeightPx = targetHeightPx.coerceAtLeast(0f)
        isDragging = true
    }

    fun applyRubberBandHeight(rawHeightPx: Float, maxOverscrollPx: Float): Float {
        val maxD = maxDragPx
        if (rawHeightPx <= maxD) {
            return rawHeightPx.coerceAtLeast(0f)
        }
        val extra = rawHeightPx - maxD
        val damped = (extra * 0.24f).coerceAtMost(maxOverscrollPx)
        return maxD + damped
    }

    suspend fun open() {
        isDragging = false
        pendingOpen = true
        if (hasMeasured) {
            pendingOpen = false
            heightAnim.animateTo(
                targetValue = maxDragPx,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 480f)
            )
        }
    }

    suspend fun close() {
        pendingOpen = false
        if (isDragging) {
            heightAnim.snapTo(dragHeightPx)
            isDragging = false
        }
        heightAnim.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 1.0f, stiffness = 520f)
        )
    }

    suspend fun settle(velocityY: Float) {
        if (isDragging) {
            heightAnim.snapTo(dragHeightPx)
            isDragging = false
        }
        pendingOpen = false
        val maxD = maxDragPx
        val thresholdPx = maxD * 0.28f
        val shouldOpen = velocityY > 520f || (velocityY >= -360f && currentHeightPx >= thresholdPx)
        if (shouldOpen) {
            heightAnim.animateTo(
                targetValue = maxD,
                initialVelocity = velocityY.coerceAtLeast(0f),
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 480f)
            )
        } else {
            heightAnim.animateTo(
                targetValue = 0f,
                initialVelocity = velocityY.coerceAtMost(0f),
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 520f)
            )
        }
    }
}

@Composable
fun rememberTopPullMenuState(): TopPullMenuState {
    return remember { TopPullMenuState() }
}

/**
 * Вешает на хедер (TopAppBar) вертикальный жест вытягивания верхнего меню вниз,
 * сохраняя обычные тапы на кнопки в шапке.
 */
fun Modifier.pullDownTopMenuFromHeader(
    enabled: Boolean,
    state: TopPullMenuState,
    coroutineScope: CoroutineScope,
    haptic: HapticFeedback,
    rampDistancePx: Float,
    maxOverscrollPx: Float
): Modifier {
    if (!enabled) return this
    return this.pointerInput(state, enabled, rampDistancePx, maxOverscrollPx) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startPos = down.position
            val heightAtStart = state.currentHeightPx
            var lastLocalY = startPos.y
            var lastHeight = heightAtStart
            var accumulatedDx = 0f
            var accumulatedDy = 0f
            var startedDrag = false
            var lastEventTime = down.uptimeMillis
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, startPos)

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) {
                    if (startedDrag) {
                        val velY = velocityTracker.calculateVelocity().y
                        coroutineScope.launch { state.settle(velY) }
                    }
                    break
                }

                val curHeight = state.currentHeightPx
                val stepDy = (change.position.y - lastLocalY) + (curHeight - lastHeight)
                lastLocalY = change.position.y
                lastHeight = curHeight
                accumulatedDy += stepDy
                accumulatedDx = change.position.x - startPos.x

                if (!startedDrag) {
                    if (abs(accumulatedDx) > touchSlop && abs(accumulatedDx) > abs(accumulatedDy)) {
                        break
                    }
                    val canDragUp = heightAtStart > 1f && accumulatedDy < -touchSlop
                    val canDragDown = accumulatedDy > touchSlop
                    if (canDragDown || canDragUp) {
                        startedDrag = true
                        state.snapDragTo(heightAtStart)
                        state.crossedThresholdHaptic = false
                        change.consume()
                        velocityTracker.resetTracking()
                        velocityTracker.addPosition(
                            change.uptimeMillis,
                            Offset(change.position.x, startPos.y + accumulatedDy)
                        )
                        lastEventTime = change.uptimeMillis
                    }
                } else {
                    change.consume()
                    if (change.uptimeMillis > lastEventTime) {
                        velocityTracker.addPosition(
                            change.uptimeMillis,
                            Offset(change.position.x, startPos.y + accumulatedDy)
                        )
                        lastEventTime = change.uptimeMillis
                    }
                    val deltaAfterSlop = if (accumulatedDy >= 0f) {
                        (accumulatedDy - touchSlop).coerceAtLeast(0f)
                    } else {
                        (accumulatedDy + touchSlop).coerceAtMost(0f)
                    }
                    val rawHeight = (heightAtStart + deltaAfterSlop).coerceAtLeast(0f)
                    val targetHeight = state.applyRubberBandHeight(rawHeight, maxOverscrollPx)
                    state.snapDragTo(targetHeight)
                    val passed = targetHeight >= state.maxDragPx * 0.28f
                    if (passed && !state.crossedThresholdHaptic) {
                        state.crossedThresholdHaptic = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
        }
    }
}

@Composable
fun TopPullMenuScrim(
    state: TopPullMenuState,
    modifier: Modifier = Modifier
) {
    if (!state.isVisible) return
    val coroutineScope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                coroutineScope.launch { state.close() }
            }
    )
}

@Composable
fun TopPullNavigationMenu(
    state: TopPullMenuState,
    profile: StudentProfile,
    activeGpa: Double,
    currentTab: MainTab,
    sections: List<NavMenuSection>,
    onSelectTab: (MainTab) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMenuConfig: () -> Unit,
    modifier: Modifier = Modifier,
    showScrim: Boolean = false
) {
    if (!state.isVisible) return

    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val maxOverscrollPx = with(density) { 48.dp.toPx() }

    val statusBarTopPxNow = WindowInsets.statusBars.getTop(density).toFloat()
    androidx.compose.runtime.SideEffect {
        if (abs(state.statusBarHeightPx - statusBarTopPxNow) > 0.5f) {
            state.statusBarHeightPx = statusBarTopPxNow
        }
    }

    LaunchedEffect(state.hasMeasured, state.maxPanelHeightPx, state.pendingOpen) {
        if (state.hasMeasured && state.pendingOpen) {
            state.pendingOpen = false
            state.heightAnim.animateTo(
                targetValue = state.maxDragPx,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 480f)
            )
        }
    }

    val panelNestedScroll = remember(state, maxOverscrollPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.Drag) return Offset.Zero
                val current = state.currentHeightPx
                val maxD = state.maxDragPx
                if (current < maxD - 2f && available.y != 0f) {
                    val next = state.applyRubberBandHeight(current + available.y, maxOverscrollPx)
                    state.snapDragTo(next)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.Drag || available.y == 0f) return Offset.Zero
                val next = state.applyRubberBandHeight(state.currentHeightPx + available.y, maxOverscrollPx)
                state.snapDragTo(next)
                return Offset(0f, available.y)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (state.isDragging || state.currentHeightPx < state.maxDragPx - 2f || available.y < -350f) {
                    state.settle(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxAllowedHeightDp = (maxHeight - 130.dp).coerceAtLeast(240.dp).coerceAtMost(maxHeight * 0.78f)

        if (showScrim) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        coroutineScope.launch { state.close() }
                    }
            )
        }

        val panelShape = RectangleShape
        val opaqueContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)
        val scrollBottomModifier = Modifier.nestedScroll(panelNestedScroll)
        val isGlassMenu = LocalBlurredWallpaper.current.bitmap != null
        val menuGlassShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val h = state.currentHeightPx
                    val maxD = state.maxDragPx
                    translationY = h - maxD
                    alpha = if (state.pendingOpen && !state.hasMeasured) 0f else 1f
                },
            shape = if (isGlassMenu) menuGlassShape else panelShape,
            color = if (isGlassMenu) Color.Transparent else opaqueContainerColor,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxAllowedHeightDp)
                    .onSizeChanged { size ->
                        val naturalHeight = size.height.toFloat().coerceAtLeast(1f)
                        if (abs(state.maxPanelHeightPx - naturalHeight) > 1f || !state.hasMeasured) {
                            state.maxPanelHeightPx = naturalHeight
                            state.hasMeasured = true
                        }
                    }
                    .then(
                        if (isGlassMenu) {
                            Modifier
                                .cardBackdropBlur(menuGlassShape)
                                .background(opaqueContainerColor.copy(alpha = 0.48f))
                        } else {
                            Modifier.background(opaqueContainerColor)
                        }
                    )
            ) {
                val headerDragVelocityTracker = remember { VelocityTracker() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(top = 12.dp, bottom = 10.dp)
                        .pointerInput(state, maxOverscrollPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    state.snapDragTo(state.currentHeightPx)
                                    headerDragVelocityTracker.resetTracking()
                                },
                                onDragEnd = {
                                    val velY = headerDragVelocityTracker.calculateVelocity().y
                                    coroutineScope.launch { state.settle(velY) }
                                },
                                onDragCancel = {
                                    coroutineScope.launch { state.settle(0f) }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    headerDragVelocityTracker.addPosition(change.uptimeMillis, change.position)
                                    val next = state.applyRubberBandHeight(
                                        state.currentHeightPx + dragAmount,
                                        maxOverscrollPx
                                    )
                                    state.snapDragTo(next)
                                }
                            )
                        }
                ) {
                    TopMenuProfileHeader(
                        profile = profile,
                        activeGpa = activeGpa,
                        opaqueSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                            alpha = if (isGlassMenu) 0.56f else 1f
                        ),
                        onProfileClick = {
                            coroutineScope.launch { state.close() }
                            onOpenSettings()
                        },
                        onOpenConfig = {
                            onOpenMenuConfig()
                        },
                        onCloseClick = {
                            coroutineScope.launch { state.close() }
                        }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .then(scrollBottomModifier)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    sections.forEach { section ->
                        if (section.entries.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!section.title.isNullOrBlank()) {
                                    Text(
                                        text = section.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                                section.entries.chunked(2).forEach { rowEntries ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowEntries.forEach { entry ->
                                            TopMenuTile(
                                                entry = entry,
                                                isSelected = currentTab == entry.tab,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onSelectTab(entry.tab)
                                                    coroutineScope.launch { state.close() }
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (rowEntries.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        if (!isGlassMenu) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(opaqueContainerColor)
            )
        }
    }
}

@Composable
fun TopPullMenuPanelBody(
    profile: StudentProfile,
    activeGpa: Double,
    currentTab: MainTab,
    sections: List<NavMenuSection>,
    onSelectEntry: (NavMenuEntry) -> Unit,
    onProfileClick: () -> Unit,
    onOpenMenuConfig: () -> Unit,
    onCloseClick: () -> Unit,
    opaqueSurfaceColor: Color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isGlassMenu = LocalBlurredWallpaper.current.bitmap != null
    val panelGlassShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isGlassMenu) {
                    Modifier
                        .cardBackdropBlur(panelGlassShape)
                        .background(opaqueSurfaceColor.copy(alpha = 0.52f))
                } else {
                    Modifier.background(opaqueSurfaceColor)
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 10.dp)
        ) {
            TopMenuProfileHeader(
                profile = profile,
                activeGpa = activeGpa,
                opaqueSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                    alpha = if (isGlassMenu) 0.56f else 1f
                ),
                onProfileClick = onProfileClick,
                onOpenConfig = onOpenMenuConfig,
                onCloseClick = onCloseClick
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sections.forEach { section ->
                if (section.entries.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!section.title.isNullOrBlank()) {
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        section.entries.chunked(2).forEach { rowEntries ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowEntries.forEach { entry ->
                                    TopMenuTile(
                                        entry = entry,
                                        isSelected = currentTab == entry.tab,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectEntry(entry)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowEntries.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f))
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TopMenuProfileHeader(
    profile: StudentProfile,
    activeGpa: Double,
    opaqueSurfaceColor: Color,
    onProfileClick: () -> Unit,
    onOpenConfig: () -> Unit,
    onCloseClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = opaqueSurfaceColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onProfileClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val openPrivacySheet = LocalOpenPrivacyModeSheet.current
            val profileHaptic = LocalHapticFeedback.current
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .privacyCategoryBlur(
                        category = PrivacyMaskCategory.NAME,
                        shape = CircleShape,
                        blurRadius = 8.dp
                    )
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f)),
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
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        display.isError -> Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = display.name,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp)
                        )
                        else -> CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val display = ProfileNameFormatter.resolve(profile)
                val regionLabel = if (ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isMoscowRegion) {
                    "МЭШ"
                } else {
                    ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.shortName
                }
                Text(
                    text = display.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (display.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .combinedClickable(
                            onClick = onProfileClick,
                            onDoubleClick = {
                                profileHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openPrivacySheet()
                            }
                        )
                        .privacyCategoryBlur(
                            category = PrivacyMaskCategory.NAME,
                            shape = RoundedCornerShape(6.dp),
                            blurRadius = 9.dp
                        )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (profile.className.isNotBlank()) {
                        Text(
                            text = profile.className,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.privacyCategoryBlur(
                                category = PrivacyMaskCategory.SCHOOL,
                                shape = RoundedCornerShape(5.dp),
                                blurRadius = 8.dp
                            )
                        )
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = regionLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeGpa > 0.0) {
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f),
                            modifier = Modifier.privacyCategoryBlur(
                                category = PrivacyMaskCategory.MARKS,
                                shape = PillShape,
                                blurRadius = 8.dp
                            )
                        ) {
                            Text(
                                text = formatGpa(activeGpa),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            val configInteraction = remember { MutableInteractionSource() }
            val (configShape, configPress) = rememberM3PressMorphShape(configInteraction, CircleShape)
            Surface(
                onClick = onOpenConfig,
                interactionSource = configInteraction,
                shape = configShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f),
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        val s = 1f - 0.04f * configPress.value.coerceIn(0f, 1.15f)
                        scaleX = s
                        scaleY = s
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Настроить верхнее меню",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            val closeInteraction = remember { MutableInteractionSource() }
            val (closeShape, closePress) = rememberM3PressMorphShape(closeInteraction, CircleShape)
            Surface(
                onClick = onCloseClick,
                interactionSource = closeInteraction,
                shape = closeShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f),
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        val s = 1f - 0.04f * closePress.value.coerceIn(0f, 1.15f)
                        scaleX = s
                        scaleY = s
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Свернуть меню",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TopMenuTile(
    entry: NavMenuEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isGlassMenu = LocalBlurredWallpaper.current.bitmap != null
    val containerColor = when {
        isSelected && isGlassMenu -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f)
        isGlassMenu -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)
    }
    val iconBoxColor = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 1f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 1f)
    }
    val iconTint = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val textColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 60.dp),
        shape = RoundedCornerShape(20.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = iconBoxColor,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = entry.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp
                ),
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun formatGpa(value: Double): String {
    val rounded = (value * 100.0).roundToInt()
    val intPart = rounded / 100
    val fracPart = (rounded % 100).toString().padStart(2, '0')
    return "$intPart.$fracPart"
}
