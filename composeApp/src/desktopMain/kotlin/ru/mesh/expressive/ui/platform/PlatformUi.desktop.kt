package ru.mesh.expressive.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.nio.file.Files
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
actual fun InitPlatformUi() {
    // No-op on Desktop
}

actual fun showPlatformToast(message: String) {
    PlatformMessages.emit(message)
}

actual fun openExternalUrl(url: String) {
    ru.mesh.expressive.util.platformOpenUrl(url)
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    RegisterDesktopBackHandler(enabled = enabled, onBack = onBack)
}

private fun runNativeLinuxPicker(title: String, imagesOnly: Boolean): String? {
    val zenityCmd = buildList {
        add("zenity")
        add("--file-selection")
        add("--title=$title")
        if (imagesOnly) {
            add("--file-filter=Изображения | *.png *.jpg *.jpeg *.webp *.gif *.bmp")
        }
    }
    runCatching {
        val proc = ProcessBuilder(zenityCmd).redirectErrorStream(false).start()
        val out = proc.inputStream.bufferedReader().readText().trim()
        val code = proc.waitFor()
        if (code == 0 && out.isNotBlank()) return out
        if (code == 1 || code == 5) return null
    }

    val kdialogCmd = buildList {
        add("kdialog")
        add("--getopenfilename")
        add(System.getProperty("user.home") ?: ".")
        if (imagesOnly) add("*.png *.jpg *.jpeg *.webp *.gif|Изображения")
        add("--title")
        add(title)
    }
    runCatching {
        val proc = ProcessBuilder(kdialogCmd).redirectErrorStream(false).start()
        val out = proc.inputStream.bufferedReader().readText().trim()
        val code = proc.waitFor()
        if (code == 0 && out.isNotBlank()) return out
        if (code == 1) return null
    }

    var selected: String? = null
    runCatching {
        SwingUtilities.invokeAndWait {
            val chooser = JFileChooser().apply {
                dialogTitle = title
                if (imagesOnly) {
                    fileFilter = FileNameExtensionFilter(
                        "Изображения",
                        "png", "jpg", "jpeg", "webp", "gif", "bmp"
                    )
                }
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                selected = chooser.selectedFile?.absolutePath
            }
        }
    }
    return selected
}

private fun pickDesktopFilePath(title: String, imagesOnly: Boolean): String? {
    val os = System.getProperty("os.name")?.lowercase().orEmpty()
    if (os.contains("linux") || os.contains("nix")) {
        return runNativeLinuxPicker(title, imagesOnly)
    }
    var selected: String? = null
    runCatching {
        SwingUtilities.invokeAndWait {
            val chooser = JFileChooser().apply {
                dialogTitle = title
                if (imagesOnly) {
                    fileFilter = FileNameExtensionFilter(
                        "Изображения",
                        "png", "jpg", "jpeg", "webp", "gif", "bmp"
                    )
                }
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                selected = chooser.selectedFile?.absolutePath
            }
        }
    }
    return selected
}

@Composable
actual fun rememberImagePickerLauncher(onPicked: (pathOrUri: String?) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                pickDesktopFilePath("Выберите изображение", imagesOnly = true)
            }
            onPicked(path)
        }
    }
}

@Composable
actual fun rememberFilePickerLauncher(onPicked: (PickedFile?) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                val path = pickDesktopFilePath("Выберите файл", imagesOnly = false)
                if (path == null) {
                    null
                } else {
                    val file = File(path)
                    runCatching {
                        val bytes = file.readBytes()
                        val mime = Files.probeContentType(file.toPath()) ?: "application/octet-stream"
                        PickedFile(name = file.name, bytes = bytes, mimeType = mime)
                    }.getOrNull()
                }
            }
            onPicked(picked)
        }
    }
}

actual fun isAndroidPlatform(): Boolean = false

actual fun isDesktopPlatform(): Boolean = true

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()
