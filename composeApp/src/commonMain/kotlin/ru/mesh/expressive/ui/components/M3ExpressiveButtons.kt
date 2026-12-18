package ru.mesh.expressive.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton as M3FilledTonalIconButton
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.OutlinedButton as M3OutlinedButton
import androidx.compose.material3.TextButton as M3TextButton

/**
 * Токены M3 Expressive для анимации нажатия и удержания кнопок.
 *
 * Pressed corner radius (единый для Round и Square кнопок):
 * - Extra Small (32dp) / Small (40dp): 8dp
 * - Medium (56dp): 12dp
 * - Large (96dp) / Extra Large (136dp): 16dp
 *
 * Spatial spring (fast): dampingRatio = 0.9f, stiffness = 1400f
 */
object M3ButtonMotionDefaults {
    val PressSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 1400f)
    val ReleaseSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 900f)

    /** Минимальное время удержания визуального пика на сверхкоротком тапе. */
    const val MinTapHoldMs = 70L

    val PressedCornerSmall: Dp = 8.dp
    val PressedCornerMedium: Dp = 12.dp
    val PressedCornerLarge: Dp = 16.dp

    fun pressedCornerPxForHeight(heightPx: Float, density: Density): Float {
        val heightDp = heightPx / density.density
        val targetDp = when {
            heightDp <= 48f -> PressedCornerSmall
            heightDp <= 72f -> PressedCornerMedium
            else -> PressedCornerLarge
        }
        return with(density) { targetDp.toPx() }
    }
}

internal data class MorphedCornerRadii(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float
)

internal fun computeMorphedCorners(
    baseShape: Shape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
    progress: Float,
    pressedCornerRadius: Dp? = null,
    innerCornerPressedRadius: Dp = 14.dp,
    symmetricFallbackPx: Float? = null
): MorphedCornerRadii {
    val p = progress.coerceIn(0f, 1.15f)
    val maxRadius = (minOf(size.width, size.height) * 0.5f).coerceAtLeast(0f)
    val defaultPressedPx = pressedCornerRadius?.let { with(density) { it.toPx() } }
        ?: M3ButtonMotionDefaults.pressedCornerPxForHeight(size.height, density)
    val innerExpandedPx = with(density) { innerCornerPressedRadius.toPx() }.coerceAtMost(maxRadius)

    val corners = if (baseShape is CornerBasedShape) {
        baseShape
    } else if (baseShape == CircleShape) {
        RoundedCornerShape(percent = 50)
    } else {
        val fallback = symmetricFallbackPx ?: maxRadius
        RoundedCornerShape(CornerSize(fallback))
    }

    val baseTL = corners.topStart.toPx(size, density).coerceIn(0f, maxRadius)
    val baseTR = corners.topEnd.toPx(size, density).coerceIn(0f, maxRadius)
    val baseBR = corners.bottomEnd.toPx(size, density).coerceIn(0f, maxRadius)
    val baseBL = corners.bottomStart.toPx(size, density).coerceIn(0f, maxRadius)

    fun morphCorner(basePx: Float): Float {
        // Если базовый угол уже маленький (например, внутренний угол сегмента <= 10dp),
        // плавно смягчаем его в сторону innerExpandedPx; иначе — сжимаем к M3 pressed radius.
        val targetPx = if (basePx <= defaultPressedPx + 2f && pressedCornerRadius == null) {
            innerExpandedPx
        } else {
            defaultPressedPx.coerceAtMost(maxRadius)
        }
        return (basePx + (targetPx - basePx) * p).coerceIn(0f, maxRadius)
    }

    val tl = morphCorner(baseTL)
    val tr = morphCorner(baseTR)
    val br = morphCorner(baseBR)
    val bl = morphCorner(baseBL)

    return MorphedCornerRadii(
        topLeft = if (layoutDirection == LayoutDirection.Ltr) tl else tr,
        topRight = if (layoutDirection == LayoutDirection.Ltr) tr else tl,
        bottomRight = if (layoutDirection == LayoutDirection.Ltr) br else bl,
        bottomLeft = if (layoutDirection == LayoutDirection.Ltr) bl else br
    )
}

/**
 * Форма с пружинной интерполяцией всех 4 углов при нажатии и удержании.
 */
data class M3PressMorphShape(
    private val baseShape: Shape,
    private val progress: Float,
    private val pressedCornerRadius: Dp? = null,
    private val innerCornerPressedRadius: Dp = 14.dp,
    private val symmetricFallbackPx: Float? = null
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val p = progress.coerceIn(0f, 1.15f)
        if (p <= 0.001f || size.width <= 0f || size.height <= 0f) {
            return baseShape.createOutline(size, layoutDirection, density)
        }

        val r = computeMorphedCorners(
            baseShape = baseShape,
            size = size,
            layoutDirection = layoutDirection,
            density = density,
            progress = p,
            pressedCornerRadius = pressedCornerRadius,
            innerCornerPressedRadius = innerCornerPressedRadius,
            symmetricFallbackPx = symmetricFallbackPx
        )

        val roundRect = RoundRect(
            rect = Rect(0f, 0f, size.width, size.height),
            topLeft = CornerRadius(r.topLeft, r.topLeft),
            topRight = CornerRadius(r.topRight, r.topRight),
            bottomRight = CornerRadius(r.bottomRight, r.bottomRight),
            bottomLeft = CornerRadius(r.bottomLeft, r.bottomLeft)
        )
        return Outline.Rounded(roundRect)
    }
}

/**
 * Возвращает State<Float> прогресса нажатия [0f..1f] на базе пружинной физики M3 Expressive.
 * При удержании остаётся в 1f до отпускания; при сверхкоротком тапе удерживает пик минимум 70 мс.
 */
@Composable
fun rememberM3PressProgress(
    interactionSource: InteractionSource,
    enabled: Boolean = true
): State<Float> {
    val anim = remember { Animatable(0f) }

    LaunchedEffect(interactionSource, enabled) {
        if (!enabled) {
            anim.snapTo(0f)
            return@LaunchedEffect
        }
        val activePresses = mutableListOf<PressInteraction.Press>()
        var pressStartMs = 0L

        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    activePresses.add(interaction)
                    if (activePresses.size == 1) {
                        pressStartMs = Clock.System.now().toEpochMilliseconds()
                        launch {
                            anim.animateTo(1f, M3ButtonMotionDefaults.PressSpring)
                        }
                    }
                }
                is PressInteraction.Release -> {
                    activePresses.remove(interaction.press)
                    if (activePresses.isEmpty()) {
                        val elapsed = Clock.System.now().toEpochMilliseconds() - pressStartMs
                        val waitMs = (M3ButtonMotionDefaults.MinTapHoldMs - elapsed).coerceAtLeast(0L)
                        launch {
                            if (waitMs > 0L) {
                                delay(waitMs)
                            }
                            if (activePresses.isEmpty()) {
                                anim.animateTo(0f, M3ButtonMotionDefaults.ReleaseSpring)
                            }
                        }
                    }
                }
                is PressInteraction.Cancel -> {
                    activePresses.remove(interaction.press)
                    if (activePresses.isEmpty()) {
                        launch {
                            anim.animateTo(0f, M3ButtonMotionDefaults.ReleaseSpring)
                        }
                    }
                }
            }
        }
    }

    return anim.asState()
}

/**
 * Создаёт морфирующуюся форму кнопки для указанного InteractionSource.
 */
@Composable
fun rememberM3PressMorphShape(
    interactionSource: InteractionSource,
    baseShape: Shape,
    enabled: Boolean = true,
    pressedCornerRadius: Dp? = null
): Pair<Shape, State<Float>> {
    val pressProgress = rememberM3PressProgress(interactionSource, enabled)
    val p = pressProgress.value
    val morphShape = if (p <= 0.001f) {
        baseShape
    } else {
        M3PressMorphShape(
            baseShape = baseShape,
            progress = p,
            pressedCornerRadius = pressedCornerRadius
        )
    }
    return morphShape to pressProgress
}

private fun Modifier.m3PressScale(pressProgress: State<Float>, scaleDown: Float = 0.03f): Modifier =
    this.graphicsLayer {
        val p = pressProgress.value.coerceIn(0f, 1.15f)
        val s = 1f - scaleDown * p
        scaleX = s
        scaleY = s
    }

/**
 * Material 3 Expressive Button с анимацией формы и углов при нажатии/удержании.
 */
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    val (morphShape, pressProgress) = rememberM3PressMorphShape(
        interactionSource = interactionSource,
        baseShape = shape,
        enabled = enabled
    )
    M3Button(
        onClick = onClick,
        modifier = modifier.m3PressScale(pressProgress, scaleDown = 0.025f),
        enabled = enabled,
        shape = morphShape,
        colors = colors,
        elevation = elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * Material 3 Expressive FilledTonalButton с анимацией формы и углов при нажатии/удержании.
 */
@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.filledTonalShape,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    elevation: ButtonElevation? = ButtonDefaults.filledTonalButtonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    val (morphShape, pressProgress) = rememberM3PressMorphShape(
        interactionSource = interactionSource,
        baseShape = shape,
        enabled = enabled
    )
    M3FilledTonalButton(
        onClick = onClick,
        modifier = modifier.m3PressScale(pressProgress, scaleDown = 0.025f),
        enabled = enabled,
        shape = morphShape,
        colors = colors,
        elevation = elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * Material 3 Expressive OutlinedButton с анимацией формы и углов при нажатии/удержании.
 */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    val (morphShape, pressProgress) = rememberM3PressMorphShape(
        interactionSource = interactionSource,
        baseShape = shape,
        enabled = enabled
    )
    M3OutlinedButton(
        onClick = onClick,
        modifier = modifier.m3PressScale(pressProgress, scaleDown = 0.025f),
        enabled = enabled,
        shape = morphShape,
        colors = colors,
        elevation = elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * Material 3 Expressive TextButton с анимацией формы, углов и мягкой тональной подложки при нажатии/удержании.
 */
@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    val (morphShape, pressProgress) = rememberM3PressMorphShape(
        interactionSource = interactionSource,
        baseShape = shape,
        enabled = enabled
    )
    val pressTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f * pressProgress.value.coerceIn(0f, 1f))
    M3TextButton(
        onClick = onClick,
        modifier = modifier
            .m3PressScale(pressProgress, scaleDown = 0.025f)
            .background(pressTint, morphShape),
        enabled = enabled,
        shape = morphShape,
        colors = colors,
        elevation = elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * Material 3 Expressive IconButton с морфингом формы (Circle -> 8dp/12dp) и лёгкой тональной подложкой.
 */
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    val (morphShape, pressProgress) = rememberM3PressMorphShape(
        interactionSource = interactionSource,
        baseShape = CircleShape,
        enabled = enabled
    )
    val pressTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f * pressProgress.value.coerceIn(0f, 1f))
    M3IconButton(
        onClick = onClick,
        modifier = modifier
            .m3PressScale(pressProgress, scaleDown = 0.04f)
            .clip(morphShape)
            .background(pressTint, morphShape),
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * Material 3 Expressive FilledTonalIconButton с морфингом формы (Circle -> 8dp/12dp) при нажатии/удержании.
 */
@Composable
fun FilledTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    val (morphShape, pressProgress) = rememberM3PressMorphShape(
        interactionSource = interactionSource,
        baseShape = shape,
        enabled = enabled
    )
    M3FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.m3PressScale(pressProgress, scaleDown = 0.04f),
        enabled = enabled,
        shape = morphShape,
        colors = colors,
        interactionSource = interactionSource,
        content = content
    )
}
