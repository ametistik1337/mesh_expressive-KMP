package ru.mesh.expressive.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mesh.expressive.ui.theme.M3Cookie7Shape
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import ru.mesh.expressive.ui.theme.PillShape

enum class ArrowDirection {
    TOP_LEFT, TOP_RIGHT, BOTTOM_CENTER
}

/**
 * M3 Expressive organic speech-bubble shape with dp-scaled corner radius
 * and smooth Bezier pointer beak.
 */
class SpeechBubbleShape(
    private val arrowDirection: ArrowDirection,
    private val arrowCenterXPx: Float = -1f,
    private val cornerRadiusDp: Dp = 28.dp,
    private val arrowWidthDp: Dp = 26.dp,
    private val arrowHeightDp: Dp = 12.dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val width = size.width
        val height = size.height

        val cornerRadius = with(density) { cornerRadiusDp.toPx() }
            .coerceAtMost(minOf(width, height) / 2f)
        val arrowWidth = with(density) { arrowWidthDp.toPx() }
        val arrowHeight = with(density) { arrowHeightDp.toPx() }

        val minArrowX = cornerRadius + arrowWidth * 0.65f
        val maxArrowX = (width - cornerRadius - arrowWidth * 0.65f).coerceAtLeast(minArrowX)
        val computedArrowX = when {
            arrowCenterXPx > 0f -> arrowCenterXPx.coerceIn(minArrowX, maxArrowX)
            arrowDirection == ArrowDirection.TOP_LEFT -> minArrowX
            arrowDirection == ArrowDirection.TOP_RIGHT -> maxArrowX
            else -> width / 2f
        }

        val halfArrow = arrowWidth / 2f
        val tipRound = arrowWidth * 0.14f

        when (arrowDirection) {
            ArrowDirection.TOP_LEFT, ArrowDirection.TOP_RIGHT -> {
                path.moveTo(cornerRadius, arrowHeight)
                path.lineTo(computedArrowX - halfArrow, arrowHeight)
                // Smooth rounded top pointer
                path.quadraticBezierTo(
                    computedArrowX - tipRound,
                    0f,
                    computedArrowX,
                    0f
                )
                path.quadraticBezierTo(
                    computedArrowX + tipRound,
                    0f,
                    computedArrowX + halfArrow,
                    arrowHeight
                )
                path.lineTo(width - cornerRadius, arrowHeight)
                path.arcTo(
                    Rect(width - 2 * cornerRadius, arrowHeight, width, arrowHeight + 2 * cornerRadius),
                    270f, 90f, false
                )
                path.lineTo(width, height - cornerRadius)
                path.arcTo(
                    Rect(width - 2 * cornerRadius, height - 2 * cornerRadius, width, height),
                    0f, 90f, false
                )
                path.lineTo(cornerRadius, height)
                path.arcTo(
                    Rect(0f, height - 2 * cornerRadius, 2 * cornerRadius, height),
                    90f, 90f, false
                )
                path.lineTo(0f, arrowHeight + cornerRadius)
                path.arcTo(
                    Rect(0f, arrowHeight, 2 * cornerRadius, arrowHeight + 2 * cornerRadius),
                    180f, 90f, false
                )
                path.close()
            }
            ArrowDirection.BOTTOM_CENTER -> {
                val bodyHeight = height - arrowHeight
                path.moveTo(cornerRadius, 0f)
                path.lineTo(width - cornerRadius, 0f)
                path.arcTo(
                    Rect(width - 2 * cornerRadius, 0f, width, 2 * cornerRadius),
                    270f, 90f, false
                )
                path.lineTo(width, bodyHeight - cornerRadius)
                path.arcTo(
                    Rect(width - 2 * cornerRadius, bodyHeight - 2 * cornerRadius, width, bodyHeight),
                    0f, 90f, false
                )
                path.lineTo(computedArrowX + halfArrow, bodyHeight)
                // Smooth rounded bottom pointer
                path.quadraticBezierTo(
                    computedArrowX + tipRound,
                    height,
                    computedArrowX,
                    height
                )
                path.quadraticBezierTo(
                    computedArrowX - tipRound,
                    height,
                    computedArrowX - halfArrow,
                    bodyHeight
                )
                path.lineTo(cornerRadius, bodyHeight)
                path.arcTo(
                    Rect(0f, bodyHeight - 2 * cornerRadius, 2 * cornerRadius, bodyHeight),
                    90f, 90f, false
                )
                path.lineTo(0f, cornerRadius)
                path.arcTo(
                    Rect(0f, 0f, 2 * cornerRadius, 2 * cornerRadius),
                    180f, 90f, false
                )
                path.close()
            }
        }
        return Outline.Generic(path)
    }
}

data class SpotlightGuideStep(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val arrowDirection: ArrowDirection
)

@Composable
fun OnboardingGuideOverlay(
    menuRect: Rect? = null,
    profileRect: Rect? = null,
    dockRect: Rect? = null,
    isTopMenu: Boolean = true,
    @Suppress("UNUSED_PARAMETER") initialUpdatesEnabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") onUpdatesEnabledChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val isDesktop = ru.mesh.expressive.ui.platform.isDesktopPlatform()
    val steps = remember(isDesktop, isTopMenu) {
        if (isDesktop) {
            listOf(
                SpotlightGuideStep(
                    title = "Боковая панель навигации",
                    description = "Слева собраны все разделы дневника, ваш профиль и настройки. Панель можно свернуть в компактную рельсу кнопкой меню.",
                    icon = Icons.Rounded.Menu,
                    arrowDirection = ArrowDirection.TOP_LEFT
                ),
                SpotlightGuideStep(
                    title = "Шапка с кнопками управления",
                    description = "В верхней панели всегда доступны кнопка «Назад» (Esc / Alt+←), кнопка «Обновить» (F5 / Ctrl+R) и быстрый поиск (Ctrl+K).",
                    icon = Icons.Rounded.AccountCircle,
                    arrowDirection = ArrowDirection.TOP_RIGHT
                )
            )
        } else {
            listOf(
                SpotlightGuideStep(
                    title = if (isTopMenu) "Верхнее меню" else "Боковое меню",
                    description = if (isTopMenu) {
                        "Потяните за шапку вниз или нажмите на иконку меню, чтобы открыть все разделы: Рейтинг параллели, Мой класс, Посещаемость, Москвёнок и Настройки."
                    } else {
                        "Нажмите на иконку меню в левом верхнем углу, чтобы открыть все разделы: Рейтинг параллели, Мой класс, Посещаемость, Москвёнок и Настройки."
                    },
                    icon = Icons.Rounded.Menu,
                    arrowDirection = ArrowDirection.TOP_LEFT
                ),
                SpotlightGuideStep(
                    title = "Профиль и успеваемость",
                    description = "В правом верхнем углу находится ваш профиль. Здесь можно открыть карточку учащегося, средний балл и быстрые настройки.",
                    icon = Icons.Rounded.AccountCircle,
                    arrowDirection = ArrowDirection.TOP_RIGHT
                ),
                SpotlightGuideStep(
                    title = "Плавающий док навигации",
                    description = "Внизу экрана расположен док для быстрого переключения в одно касание между Главной, Расписанием, ДЗ, Оценками и Подарками.",
                    icon = Icons.Rounded.Dashboard,
                    arrowDirection = ArrowDirection.BOTTOM_CENTER
                )
            )
        }
    }

    var currentStepIndex by remember { mutableIntStateOf(0) }
    val currentStep = steps[currentStepIndex]
    val isLastStep = currentStepIndex == steps.size - 1

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    PlatformBackHandler {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (currentStepIndex > 0) {
            currentStepIndex--
        } else {
            onDismiss()
        }
    }

    // Gentle M3 breathing ring around the active spotlight target
    val infiniteTransition = rememberInfiniteTransition(label = "spotlightPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    val pulseExpandDp by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseExpandDp"
    )

    // Smooth M3 Expressive spatial spring for spotlight morphing (damping 0.88, stiffness 420)
    val spotlightSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 420f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (isLastStep) onDismiss() else currentStepIndex++
                }
            )
    ) {
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val screenHeightPx = with(density) { maxHeight.toPx() }

        // Compute target spotlight bounding box in px
        val targetSpotlight: Pair<Rect, Float> = remember(
            currentStepIndex, menuRect, profileRect, dockRect, screenWidthPx, screenHeightPx
        ) {
            with(density) {
                when (currentStepIndex) {
                    0 -> {
                        val center = menuRect?.center ?: Offset(36.dp.toPx(), 68.dp.toPx())
                        val r = menuRect?.let { maxOf(it.width, it.height) / 2f + 8.dp.toPx() }
                            ?: 26.dp.toPx()
                        Rect(center.x - r, center.y - r, center.x + r, center.y + r) to r
                    }
                    1 -> {
                        val center = profileRect?.center ?: Offset(screenWidthPx - 36.dp.toPx(), 68.dp.toPx())
                        val r = profileRect?.let { maxOf(it.width, it.height) / 2f + 8.dp.toPx() }
                            ?: 26.dp.toPx()
                        Rect(center.x - r, center.y - r, center.x + r, center.y + r) to r
                    }
                    else -> {
                        val pad = 6.dp.toPx()
                        val left = (dockRect?.left ?: 16.dp.toPx()) - pad
                        val top = (dockRect?.top ?: (screenHeightPx - 110.dp.toPx())) - pad
                        val right = left + (dockRect?.width ?: (screenWidthPx - 32.dp.toPx())) + pad * 2f
                        val bottom = top + (dockRect?.height ?: 60.dp.toPx()) + pad * 2f
                        val corner = (bottom - top) / 2f
                        Rect(left, top, right, bottom) to corner
                    }
                }
            }
        }

        val animLeft by animateFloatAsState(targetSpotlight.first.left, spotlightSpring, label = "spotLeft")
        val animTop by animateFloatAsState(targetSpotlight.first.top, spotlightSpring, label = "spotTop")
        val animRight by animateFloatAsState(targetSpotlight.first.right, spotlightSpring, label = "spotRight")
        val animBottom by animateFloatAsState(targetSpotlight.first.bottom, spotlightSpring, label = "spotBottom")
        val animCorner by animateFloatAsState(targetSpotlight.second, spotlightSpring, label = "spotCorner")

        // Spotlight Canvas Dim + Smoothly Morphing Cutout
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(alpha = 0.99f)
        ) {
            drawRect(color = Color(0xC80A0D14))

            val spotWidth = (animRight - animLeft).coerceAtLeast(1f)
            val spotHeight = (animBottom - animTop).coerceAtLeast(1f)
            val corner = CornerRadius(animCorner, animCorner)

            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(animLeft, animTop),
                size = Size(spotWidth, spotHeight),
                cornerRadius = corner,
                blendMode = BlendMode.Clear
            )

            val pulsePx = with(density) { pulseExpandDp.dp.toPx() }
            val outerRingPx = pulsePx + with(density) { 4.dp.toPx() }

            // Subtle outer tertiary aura ring
            drawRoundRect(
                color = tertiaryColor.copy(alpha = (1f - pulseAlpha) * 0.45f + 0.15f),
                topLeft = Offset(animLeft - outerRingPx, animTop - outerRingPx),
                size = Size(spotWidth + outerRingPx * 2f, spotHeight + outerRingPx * 2f),
                cornerRadius = CornerRadius(animCorner + outerRingPx, animCorner + outerRingPx),
                style = Stroke(width = with(density) { 1.5.dp.toPx() })
            )

            // Primary focus ring
            drawRoundRect(
                color = primaryColor.copy(alpha = pulseAlpha),
                topLeft = Offset(animLeft - pulsePx, animTop - pulsePx),
                size = Size(spotWidth + pulsePx * 2f, spotHeight + pulsePx * 2f),
                cornerRadius = CornerRadius(animCorner + pulsePx, animCorner + pulsePx),
                style = Stroke(width = with(density) { 2.5.dp.toPx() })
            )
        }

        val targetCenterX = when (currentStepIndex) {
            0 -> menuRect?.center?.x ?: with(density) { 36.dp.toPx() }
            1 -> profileRect?.center?.x ?: (screenWidthPx - with(density) { 36.dp.toPx() })
            else -> dockRect?.center?.x ?: (screenWidthPx / 2f)
        }
        val animArrowCenterX by animateFloatAsState(
            targetValue = targetCenterX - with(density) { 20.dp.toPx() },
            animationSpec = spotlightSpring,
            label = "arrowCenterX"
        )

        val topCardPadding by animateDpAsState(
            targetValue = when (currentStepIndex) {
                0 -> menuRect?.let { with(density) { (it.bottom + 14.dp.toPx()).toDp() } } ?: 112.dp
                1 -> profileRect?.let { with(density) { (it.bottom + 14.dp.toPx()).toDp() } } ?: 112.dp
                else -> 0.dp
            },
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 450f),
            label = "topCardPadding"
        )

        val bottomCardPadding by animateDpAsState(
            targetValue = when (currentStepIndex) {
                2 -> dockRect?.let { with(density) { (screenHeightPx - it.top + 14.dp.toPx()).toDp() } } ?: 132.dp
                else -> 0.dp
            },
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 450f),
            label = "bottomCardPadding"
        )

        val isBottomStep = currentStepIndex == 2

        AnimatedContent(
            targetState = isBottomStep,
            transitionSpec = {
                if (targetState) {
                    (fadeIn(tween(240)) + slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 6 }) togetherWith
                        (fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it / 8 })
                } else {
                    (fadeIn(tween(240)) + slideInVertically(tween(320, easing = FastOutSlowInEasing)) { -it / 6 }) togetherWith
                        (fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 8 })
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            label = "cardZoneTransition"
        ) { bottomAligned ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = if (bottomAligned) Alignment.BottomCenter else Alignment.TopCenter
            ) {
                val bubbleShape = SpeechBubbleShape(
                    arrowDirection = currentStep.arrowDirection,
                    arrowCenterXPx = animArrowCenterX,
                    cornerRadiusDp = 28.dp
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = if (!bottomAligned) topCardPadding else 0.dp,
                            bottom = if (bottomAligned) bottomCardPadding else 0.dp
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {} // Intercept clicks inside card
                        ),
                    shape = bubbleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp,
                    shadowElevation = 12.dp,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                top = if (currentStep.arrowDirection != ArrowDirection.BOTTOM_CENTER) 28.dp else 20.dp,
                                bottom = if (currentStep.arrowDirection == ArrowDirection.BOTTOM_CENTER) 28.dp else 20.dp
                            )
                    ) {
                        // Header Row: Step Counter Pill & Skip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "Шаг ${currentStepIndex + 1} из ${steps.size}",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }

                            TextButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDismiss()
                                },
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Пропустить",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Shared Axis X transition for step content (icon, title, description)
                        AnimatedContent(
                            targetState = currentStepIndex,
                            transitionSpec = {
                                val forward = targetState > initialState
                                val slideIn = slideInHorizontally(
                                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                                ) { width -> if (forward) width / 5 else -width / 5 }
                                val slideOut = slideOutHorizontally(
                                    animationSpec = tween(200, easing = FastOutSlowInEasing)
                                ) { width -> if (forward) -width / 5 else width / 5 }
                                (fadeIn(tween(240, delayMillis = 40)) + slideIn) togetherWith
                                    (fadeOut(tween(160)) + slideOut)
                            },
                            label = "stepContentTransition"
                        ) { stepIdx ->
                            val step = steps[stepIdx]
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // Isolated M3 Expressive Cookie Badge for step emblem
                                    Surface(
                                        shape = M3Cookie7Shape(8),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = step.icon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = step.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = step.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 21.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Step Pill Dots Indicator & Action Buttons Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Animated M3 Expressive step pills
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                steps.indices.forEach { idx ->
                                    val isSelected = idx == currentStepIndex
                                    val dotWidth by animateDpAsState(
                                        targetValue = if (isSelected) 22.dp else 6.dp,
                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 500f),
                                        label = "stepDotWidth_$idx"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .height(6.dp)
                                            .width(dotWidth)
                                            .clip(PillShape)
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant
                                            )
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AnimatedVisibility(
                                    visible = currentStepIndex > 0,
                                    enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.9f),
                                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.9f)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (currentStepIndex > 0) currentStepIndex--
                                        },
                                        shape = PillShape,
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Назад", style = MaterialTheme.typography.labelLarge)
                                    }
                                }

                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(
                                            if (isLastStep) HapticFeedbackType.LongPress
                                            else HapticFeedbackType.TextHandleMove
                                        )
                                        if (isLastStep) {
                                            onDismiss()
                                        } else {
                                            currentStepIndex++
                                        }
                                    },
                                    shape = PillShape,
                                    modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = if (isLastStep) "Готово" else "Далее",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = if (isLastStep) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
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
private fun OnboardingGuideLightPreview() {
    MeshExpressiveTheme(darkTheme = false, dynamicColor = false) {
        OnboardingGuideOverlay(
            menuRect = Rect(16f, 110f, 128f, 222f),
            onDismiss = {}
        )
    }
}

@Preview
@Composable
private fun OnboardingGuideDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, dynamicColor = false) {
        OnboardingGuideOverlay(
            menuRect = Rect(16f, 110f, 128f, 222f),
            onDismiss = {}
        )
    }
}
