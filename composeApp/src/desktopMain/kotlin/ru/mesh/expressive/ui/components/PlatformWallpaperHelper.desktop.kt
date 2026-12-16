package ru.mesh.expressive.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun readBufferedImageSafe(file: File): BufferedImage? {
    ImageIO.read(file)?.let { return it }
    val skia = runCatching { SkiaImage.makeFromEncoded(file.readBytes()) }.getOrNull() ?: return null
    val pngBytes = runCatching { skia.encodeToData()?.bytes }.getOrNull() ?: return null
    return ImageIO.read(ByteArrayInputStream(pngBytes))
}

private class DesktopPlatformWallpaperHelper : PlatformWallpaperHelper {

    override fun fileExists(path: String): Boolean = File(path).exists()

    override fun getScreenAspectRatio(): Float = 16f / 10f

    override fun getScreenSizePx(): Pair<Int, Int> = 1920 to 1080

    override suspend fun decodePreview(uriOrPath: String, maxDim: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(uriOrPath)
            if (!file.exists()) return@runCatching null
            SkiaImage.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
        }.getOrElse {
            runCatching {
                val file = File(uriOrPath)
                if (!file.exists()) return@runCatching null
                ImageIO.read(file)?.toComposeImageBitmap()
            }.getOrNull()
        }
    }

    override suspend fun createBlurredWallpaper(
        wallpaperPath: String,
        blurRadius: Float,
        screenW: Int,
        screenH: Int
    ): ImageBitmap? = withContext(Dispatchers.Default) {
        if (wallpaperPath.isBlank() || blurRadius <= 0.5f) return@withContext null
        val file = File(wallpaperPath)
        if (!file.exists()) return@withContext null
        runCatching {
            val srcImage = SkiaImage.makeFromEncoded(file.readBytes())
            val maxSide = max(screenW, screenH).coerceAtLeast(1)
            val scale = min(0.5f, 1080f / maxSide)
            val targetW = (screenW * scale).roundToInt().coerceAtLeast(64)
            val targetH = (screenH * scale).roundToInt().coerceAtLeast(64)

            val srcW = srcImage.width.toFloat().coerceAtLeast(1f)
            val srcH = srcImage.height.toFloat().coerceAtLeast(1f)
            val cropScale = max(targetW / srcW, targetH / srcH)
            val cropW = targetW / cropScale
            val cropH = targetH / cropScale
            val left = ((srcW - cropW) / 2f).coerceAtLeast(0f)
            val top = ((srcH - cropH) / 2f).coerceAtLeast(0f)
            val srcRect = Rect.makeXYWH(left, top, cropW, cropH)
            val dstRect = Rect.makeWH(targetW.toFloat(), targetH.toFloat())

            val sigma = (blurRadius * scale).coerceIn(0.5f, 45f)
            val surface = Surface.makeRasterN32Premul(targetW, targetH)
            try {
                Paint().use { paint ->
                    paint.imageFilter = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
                    surface.canvas.drawImageRect(srcImage, srcRect, dstRect, paint)
                }
                surface.makeImageSnapshot().toComposeImageBitmap()
            } finally {
                surface.close()
                srcImage.close()
            }
        }.getOrNull()
    }

    override suspend fun cropAndSave(
        uriOrPath: String,
        frameW: Float,
        frameH: Float,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        stretchToScreen: Boolean
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val srcFile = File(uriOrPath)
            val img = readBufferedImageSafe(srcFile) ?: return@runCatching null
            val safeFrameW = frameW.coerceAtLeast(1f)
            val safeFrameH = frameH.coerceAtLeast(1f)

            val outImg: BufferedImage = if (stretchToScreen) {
                img
            } else {
                val bmpW = img.width.toFloat()
                val bmpH = img.height.toFloat()
                val baseScale = max(safeFrameW / bmpW, safeFrameH / bmpH)
                val totalScale = (baseScale * scale).coerceAtLeast(0.001f)

                val visBmpW = (safeFrameW / totalScale).coerceIn(1f, bmpW)
                val visBmpH = (safeFrameH / totalScale).coerceIn(1f, bmpH)
                val visLeft = (bmpW / 2f - (safeFrameW / 2f + offsetX) / totalScale)
                    .coerceIn(0f, (bmpW - visBmpW).coerceAtLeast(0f))
                val visTop = (bmpH / 2f - (safeFrameH / 2f + offsetY) / totalScale)
                    .coerceIn(0f, (bmpH - visBmpH).coerceAtLeast(0f))

                val cropLeft = visLeft.roundToInt().coerceIn(0, img.width - 1)
                val cropTop = visTop.roundToInt().coerceIn(0, img.height - 1)
                val cropW = visBmpW.roundToInt().coerceIn(1, img.width - cropLeft)
                val cropH = visBmpH.roundToInt().coerceIn(1, img.height - cropTop)

                img.getSubimage(cropLeft, cropTop, cropW, cropH)
            }

            val dir = File(System.getProperty("user.home"), ".mesh_expressive/wallpapers").apply { mkdirs() }
            dir.listFiles { _, name ->
                name.startsWith("custom_wallpaper_") && name.endsWith(".png")
            }?.forEach { it.delete() }

            val outFile = File(dir, "custom_wallpaper_${System.currentTimeMillis()}.png")
            ImageIO.write(outImg, "png", outFile)
            outFile.absolutePath
        }.getOrNull()
    }
}

@Composable
actual fun rememberPlatformWallpaperHelper(): PlatformWallpaperHelper {
    return remember { DesktopPlatformWallpaperHelper() }
}
