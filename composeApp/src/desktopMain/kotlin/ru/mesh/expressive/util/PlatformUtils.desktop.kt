package ru.mesh.expressive.util

import java.awt.Desktop
import java.io.File
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

actual fun platformOpenUrl(url: String): Boolean {
    if (url.isBlank()) return false
    try {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
            return true
        }
    } catch (_: Exception) {
    }
    return openUrlFallback(url)
}

private fun openUrlFallback(url: String): Boolean {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val candidates: List<List<String>> = when {
        os.contains("win") -> listOf(
            listOf(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-WindowStyle",
                "Hidden",
                "-Command",
                "Start-Process",
                url
            ),
            listOf("explorer.exe", url)
        )
        os.contains("mac") -> listOf(listOf("open", url))
        else -> listOf(listOf("xdg-open", url), listOf("gio", "open", url))
    }
    for (cmd in candidates) {
        val started = runCatching {
            ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .start()
            true
        }.getOrDefault(false)
        if (started) return true
    }
    return false
}

actual fun platformCreateBrokenCameraJpegUri(bytes: ByteArray): String? {
    return try {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tempDir = File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        val file = File(tempDir, "IMG_${timestamp}.jpg")
        file.writeBytes(bytes)
        file.toURI().toString()
    } catch (_: Exception) {
        null
    }
}
