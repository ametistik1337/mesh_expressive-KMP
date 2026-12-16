package ru.mesh.expressive

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Color
import java.awt.Dimension
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.io.File
import javax.swing.JOptionPane

private fun logStartupError(throwable: Throwable) {
    runCatching {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val baseDir = if (os.contains("win")) {
            val localAppData = System.getenv("LOCALAPPDATA")
            if (!localAppData.isNullOrBlank()) {
                File(localAppData, "MeshExpressive")
            } else {
                File(System.getProperty("user.home"), "AppData/Local/MeshExpressive")
            }
        } else {
            File(System.getProperty("user.home"), ".cache/mesh-expressive")
        }
        baseDir.mkdirs()
        File(baseDir, "startup_error.log").writeText(throwable.stackTraceToString())
    }
}

fun main() {
    Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
        logStartupError(throwable)
        throwable.printStackTrace()
    }

    System.setProperty("sun.awt.noerasebackground", "true")
    System.setProperty("skiko.vsync.enabled", "false")

    try {
        application {
            Window(
                onCloseRequest = ::exitApplication,
                title = "Дневник МЭШ Expressive",
                resizable = true,
                state = rememberWindowState(width = 1180.dp, height = 800.dp)
            ) {
                LaunchedEffect(window) {
                    runCatching {
                        window.isResizable = true
                        window.minimumSize = Dimension(380, 520)
                        window.maximumSize = null
                        val darkBg = Color(0x14, 0x15, 0x18)
                        window.background = darkBg
                        window.rootPane?.background = darkBg
                        window.contentPane.background = darkBg
                        window.addComponentListener(object : ComponentAdapter() {
                            override fun componentResized(e: ComponentEvent?) {
                                window.rootPane?.revalidate()
                                window.contentPane.revalidate()
                                window.repaint()
                            }
                        })
                    }
                }
                App()
            }
        }
    } catch (t: Throwable) {
        logStartupError(t)
        t.printStackTrace()
        runCatching {
            JOptionPane.showMessageDialog(
                null,
                "Ошибка запуска: ${t.message ?: t::class.simpleName}\nЛог сохранён в startup_error.log",
                "Дневник МЭШ Expressive",
                JOptionPane.ERROR_MESSAGE
            )
        }
    }
}
