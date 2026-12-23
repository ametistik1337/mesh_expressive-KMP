package ru.mesh.expressive.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

data class BlurredWallpaperState(
    val bitmap: ImageBitmap? = null,
    val dimColor: Color = Color.Transparent,
    val screenWidthPx: Int = 1,
    val screenHeightPx: Int = 1
)

val LocalBlurredWallpaper = compositionLocalOf { BlurredWallpaperState() }

val LocalInsideBlurredContainer = compositionLocalOf { false }

@Composable
fun rememberBlurredWallpaperState(
    wallpaperPath: String?,
    dimAlpha: Float,
    blurRadius: Float,
    isDarkTheme: Boolean,
    targetWidthPx: Int = 0,
    targetHeightPx: Int = 0
): BlurredWallpaperState {
    val helper = rememberPlatformWallpaperHelper()
    val (defaultW, defaultH) = helper.getScreenSizePx()
    val screenW = (if (targetWidthPx > 0) targetWidthPx else defaultW).coerceAtLeast(1)
    val screenH = (if (targetHeightPx > 0) targetHeightPx else defaultH).coerceAtLeast(1)

    val scrimColor = if (isDarkTheme) {
        Color.Black.copy(alpha = dimAlpha.coerceIn(0f, 1f))
    } else {
        Color.White.copy(alpha = (dimAlpha * 0.85f).coerceIn(0f, 1f))
    }

    var blurredBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(wallpaperPath, blurRadius, screenW, screenH) {
        if (wallpaperPath.isNullOrBlank() || blurRadius <= 0.5f || !helper.fileExists(wallpaperPath)) {
            blurredBitmap = null
            return@LaunchedEffect
        }
        blurredBitmap = helper.createBlurredWallpaper(
            wallpaperPath = wallpaperPath,
            blurRadius = blurRadius,
            screenW = screenW,
            screenH = screenH
        )
    }

    return remember(blurredBitmap, scrimColor, screenW, screenH) {
        BlurredWallpaperState(
            bitmap = blurredBitmap,
            dimColor = scrimColor,
            screenWidthPx = screenW,
            screenHeightPx = screenH
        )
    }
}

fun Modifier.cardBackdropBlur(
    shape: Shape,
    extraOffsetY: () -> Float = { 0f }
): Modifier = composed {
    val state = LocalBlurredWallpaper.current
    val bmp = state.bitmap ?: return@composed this
    var posX by remember { mutableFloatStateOf(0f) }
    var posY by remember { mutableFloatStateOf(0f) }
    var itemSize by remember { mutableStateOf(IntSize.Zero) }
    this
        .onGloballyPositioned { coords ->
            val p = coords.positionInRoot()
            posX = p.x
            posY = p.y
            itemSize = coords.size
        }
        .clip(shape)
        .drawBehind {
            if (itemSize.width > 0 && itemSize.height > 0) {
                // The wallpaper bitmap is already rendered at root size. Crop the part
                // visible under this card instead of drawing the whole screen-sized
                // bitmap into every card (large GPU overdraw on iOS/Skia).
                val srcX = posX.roundToInt().coerceIn(0, (state.screenWidthPx - itemSize.width).coerceAtLeast(0))
                val srcY = (posY + extraOffsetY()).roundToInt()
                    .coerceIn(0, (state.screenHeightPx - itemSize.height).coerceAtLeast(0))
                drawImage(
                    image = bmp,
                    srcOffset = IntOffset(srcX, srcY),
                    srcSize = itemSize,
                    dstOffset = IntOffset.Zero,
                    dstSize = itemSize
                )
            }
            if (state.dimColor.alpha > 0f) {
                drawRect(state.dimColor)
            }
        }
}

@Composable
fun WallpaperBackground(
    wallpaperPath: String?,
    dimAlpha: Float,
    blurRadius: Float,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    if (wallpaperPath.isNullOrBlank()) return
    val helper = rememberPlatformWallpaperHelper()
    if (!helper.fileExists(wallpaperPath)) return

    val platformContext = LocalPlatformContext.current
    val imageModifier = Modifier.fillMaxSize()

    val scrimColor = if (isDarkTheme) {
        Color.Black.copy(alpha = dimAlpha.coerceIn(0f, 1f))
    } else {
        Color.White.copy(alpha = (dimAlpha * 0.85f).coerceIn(0f, 1f))
    }

    Box(modifier = modifier.fillMaxSize()) {
        AsyncImage(
            model = ImageRequest.Builder(platformContext)
                .data(wallpaperPath)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = imageModifier
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
        )
    }
}

@Composable
fun WallpaperCropDialog(
    imageUri: String,
    onDismiss: () -> Unit,
    onCropped: (String) -> Unit
) {
    val helper = rememberPlatformWallpaperHelper()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var activeFrameW by remember { mutableFloatStateOf(0f) }
    var activeFrameH by remember { mutableFloatStateOf(0f) }
    val cropModes = remember { listOf("CROP" to "Обрезка", "STRETCH" to "Растянуть") }
    var selectedCropMode by remember { mutableStateOf(cropModes.first()) }

    LaunchedEffect(imageUri) {
        isLoading = true
        sourceBitmap = helper.decodePreview(imageUri, maxDim = 3840)
        scale = 1f
        offset = Offset.Zero
        isLoading = false
    }

    val screenAspect = remember(helper) { helper.getScreenAspectRatio() }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0E0E12)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { if (!isSaving) onDismiss() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Отмена",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = "Обрезка обоев",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    IconButton(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        },
                        enabled = !isSaving && sourceBitmap != null,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Сбросить",
                            tint = Color.White
                        )
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val maxW = constraints.maxWidth.toFloat()
                    val maxH = constraints.maxHeight.toFloat()
                    val frameW: Float
                    val frameH: Float
                    if (maxW / maxH > screenAspect) {
                        frameH = maxH
                        frameW = frameH * screenAspect
                    } else {
                        frameW = maxW
                        frameH = frameW / screenAspect
                    }

                    val frameWidthDp = with(density) { frameW.toDp() }
                    val frameHeightDp = with(density) { frameH.toDp() }
                    activeFrameW = frameW
                    activeFrameH = frameH
                    val bmp = sourceBitmap

                    if (isLoading) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    } else if (bmp == null) {
                        Text(
                            text = "Не удалось загрузить изображение",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    } else {
                        val bmpW = bmp.width.toFloat()
                        val bmpH = bmp.height.toFloat()
                        val baseScale = max(frameW / bmpW, frameH / bmpH)
                        val baseWidthDp = with(density) { (bmpW * baseScale).toDp() }
                        val baseHeightDp = with(density) { (bmpH * baseScale).toDp() }

                        fun clampOffset(candidate: Offset, targetScale: Float): Offset {
                            val maxPanX = ((bmpW * baseScale * targetScale) - frameW).coerceAtLeast(0f) / 2f
                            val maxPanY = ((bmpH * baseScale * targetScale) - frameH).coerceAtLeast(0f) / 2f
                            return Offset(
                                x = candidate.x.coerceIn(-maxPanX, maxPanX),
                                y = candidate.y.coerceIn(-maxPanY, maxPanY)
                            )
                        }

                        val isStretchMode = selectedCropMode.first == "STRETCH"
                        Box(
                            modifier = Modifier
                                .size(frameWidthDp, frameHeightDp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.Black)
                                .then(
                                    if (!isStretchMode) {
                                        Modifier
                                            .pointerInput(bmp, frameW, frameH) {
                                                awaitPointerEventScope {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        if (event.type == PointerEventType.Scroll) {
                                                            val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                                            if (deltaY != 0f) {
                                                                val factor = if (deltaY < 0f) 1.15f else 1f / 1.15f
                                                                val newScale = (scale * factor).coerceIn(1f, 5f)
                                                                scale = newScale
                                                                offset = clampOffset(offset, newScale)
                                                                event.changes.forEach { it.consume() }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            .pointerInput(bmp, frameW, frameH) {
                                                detectTransformGestures { _, pan, zoom, _ ->
                                                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                                                    val newOffset = clampOffset(offset + pan, newScale)
                                                    scale = newScale
                                                    offset = newOffset
                                                }
                                            }
                                            .pointerInput(bmp, frameW, frameH) {
                                                detectDragGestures { change, dragAmount ->
                                                    change.consume()
                                                    offset = clampOffset(offset + dragAmount, scale)
                                                }
                                            }
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isStretchMode) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .size(baseWidthDp, baseHeightDp)
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                            translationX = offset.x
                                            translationY = offset.y
                                        }
                                )

                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val lineColor = Color.White.copy(alpha = 0.35f)
                                    val strokePx = 1.dp.toPx()
                                    val thirdW = size.width / 3f
                                    val thirdH = size.height / 3f

                                    for (i in 1..2) {
                                        drawLine(
                                            color = lineColor,
                                            start = Offset(thirdW * i, 0f),
                                            end = Offset(thirdW * i, size.height),
                                            strokeWidth = strokePx
                                        )
                                        drawLine(
                                            color = lineColor,
                                            start = Offset(0f, thirdH * i),
                                            end = Offset(size.width, thirdH * i),
                                            strokeWidth = strokePx
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(
                                        width = 2.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(24.dp)
                                    )
                            )

                            if (!isStretchMode) {
                                ZoomControlsPill(
                                    scale = scale,
                                    onZoomOut = {
                                        val next = (scale / 1.25f).coerceIn(1f, 5f)
                                        scale = next
                                        offset = clampOffset(offset, next)
                                    },
                                    onReset = {
                                        scale = 1f
                                        offset = Offset.Zero
                                    },
                                    onZoomIn = {
                                        val next = (scale * 1.25f).coerceIn(1f, 5f)
                                        scale = next
                                        offset = clampOffset(offset, next)
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 12.dp)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    M3ConnectedButtonGroup(
                        items = cropModes,
                        selectedItem = selectedCropMode,
                        onItemSelected = { selectedCropMode = it },
                        label = { it.second },
                        showCheckmark = true,
                        scrollable = false
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { if (!isSaving) onDismiss() },
                        enabled = !isSaving,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text(
                            text = "Отмена",
                            color = Color.White
                        )
                    }

                    Button(
                        onClick = {
                            if (sourceBitmap == null || isSaving) return@Button
                            isSaving = true
                            val stretchMode = selectedCropMode.first == "STRETCH"
                            scope.launch {
                                val savedPath = helper.cropAndSave(
                                    uriOrPath = imageUri,
                                    frameW = activeFrameW,
                                    frameH = activeFrameH,
                                    scale = scale,
                                    offsetX = offset.x,
                                    offsetY = offset.y,
                                    stretchToScreen = stretchMode
                                )
                                isSaving = false
                                if (savedPath != null) {
                                    onCropped(savedPath)
                                } else {
                                    onDismiss()
                                }
                            }
                        },
                        enabled = !isSaving && sourceBitmap != null,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Применить",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
