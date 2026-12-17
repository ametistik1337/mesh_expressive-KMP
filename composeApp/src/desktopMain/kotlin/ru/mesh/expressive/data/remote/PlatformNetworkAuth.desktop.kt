package ru.mesh.expressive.data.remote

import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

actual fun createPlatformHttpClient(followRedirects: Boolean): HttpClient {
    runCatching { System.setProperty("java.net.useSystemProxies", "true") }
    return HttpClient(OkHttp) {
        this.followRedirects = followRedirects
        engine {
            config {
                followRedirects(followRedirects)
                followSslRedirects(followRedirects)
                connectTimeout(30, TimeUnit.SECONDS)
                readTimeout(45, TimeUnit.SECONDS)
                writeTimeout(45, TimeUnit.SECONDS)
            }
        }
    }
}

private val logLock = Any()

actual fun appendDiagnosticsLog(line: String) {
    System.err.println(line)
    runCatching {
        synchronized(logLock) {
            val logFile = File(getPlatformCacheDir(), "mesh_debug.log")
            if (logFile.exists() && logFile.length() > 1_048_576L) {
                logFile.writeText("")
            }
            logFile.appendText(line + "\n")
        }
    }
}

actual fun getDeviceTypeForOAuth(): String = "android_phone"

actual fun getDeviceModelName(): String =
    System.getProperty("os.name")?.takeIf { it.isNotBlank() }?.let { "$it Desktop" } ?: "Linux Desktop"

actual fun getOsTypeName(): String = "android"

actual fun getOsVersionName(): String = "14"

actual fun getCurrentAppVersion(): String = "3.0.1"

actual fun sha256(bytes: ByteArray): ByteArray {
    return MessageDigest.getInstance("SHA-256").digest(bytes)
}

actual fun secureRandomBytes(size: Int): ByteArray {
    val bytes = ByteArray(size)
    SecureRandom().nextBytes(bytes)
    return bytes
}

actual suspend fun openBrowserUrl(url: String): Result<Unit> = withContext(Dispatchers.IO) {
    if (ru.mesh.expressive.util.platformOpenUrl(url)) {
        Result.success(Unit)
    } else {
        Result.failure(IllegalStateException("Не удалось открыть системный браузер"))
    }
}

actual fun getPlatformCacheDir(): String {
    val dir = File(System.getProperty("user.home"), ".cache/mesh-expressive")
    if (!dir.exists()) dir.mkdirs()
    return dir.absolutePath
}

actual fun writeFileBytes(path: String, bytes: ByteArray, append: Boolean) {
    val file = File(path)
    file.parentFile?.mkdirs()
    FileOutputStream(file, append).use { it.write(bytes) }
}

actual fun deleteFileIfExists(path: String) {
    runCatching { File(path).delete() }
}

actual fun renameFile(fromPath: String, toPath: String): Boolean {
    val from = File(fromPath)
    val to = File(toPath)
    if (to.exists()) to.delete()
    if (from.renameTo(to)) return true
    return runCatching {
        from.copyTo(to, overwrite = true)
        from.delete()
        true
    }.getOrDefault(false)
}

actual fun startDesktopOAuthCallbackServer(
    onCallbackReceived: (String) -> Unit
): DesktopOAuthServerHandle? {
    return try {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 4)
        val boundPort = server.address.port
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "mesh-oauth-callback").apply { isDaemon = true }
        }
        server.executor = executor

        server.createContext("/callback") { exchange ->
            val method = exchange.requestMethod.uppercase()
            val query = exchange.requestURI.rawQuery.orEmpty()
            val callbackUri = if (method == "POST") {
                val body = exchange.requestBody.bufferedReader(Charsets.UTF_8).readText()
                val params = ParsedUrl.parse("http://127.0.0.1/callback?$body")
                params.getQueryParameter("redirect_url")?.takeIf { it.isNotBlank() }
                    ?: "http://127.0.0.1:$boundPort/callback?$body"
            } else {
                val params = ParsedUrl.parse("http://127.0.0.1/callback?$query")
                params.getQueryParameter("redirect_url")?.takeIf { it.isNotBlank() }
                    ?: "http://127.0.0.1:$boundPort/callback?$query"
            }

            val hasCode = callbackUri.contains("code=") || callbackUri.contains("fat_code=")
            val html = if (hasCode) {
                """
                <!DOCTYPE html>
                <html lang="ru"><head><meta charset="utf-8"><title>МЭШ Expressive</title>
                <style>body{font-family:system-ui,sans-serif;background:#111318;color:#e2e2e9;display:flex;align-items:center;justify-content:center;height:100vh;margin:0}
                .card{background:#1d2026;padding:32px;border-radius:20px;max-width:440px;text-align:center}h2{margin:0 0 12px}</style></head>
                <body><div class="card"><h2>Авторизация получена</h2><p>Вернитесь в приложение «Дневник МЭШ Expressive». Эту вкладку можно закрыть.</p></div></body></html>
                """.trimIndent()
            } else {
                """
                <!DOCTYPE html>
                <html lang="ru"><head><meta charset="utf-8"><title>МЭШ Expressive — Вход</title>
                <style>body{font-family:system-ui,sans-serif;background:#111318;color:#e2e2e9;display:flex;align-items:center;justify-content:center;height:100vh;margin:0}
                .card{background:#1d2026;padding:32px;border-radius:20px;max-width:480px}input,button{width:100%;padding:12px;border-radius:12px;border:1px solid #3c4048;margin-top:12px;box-sizing:border-box}
                input{background:#111318;color:#fff}button{background:#a8c7fa;color:#062e6f;font-weight:600;border:none;cursor:pointer}</style></head>
                <body><div class="card"><h2>Завершение входа в МЭШ</h2>
                <p>Если браузер не перенаправил автоматически, вставьте скопированную ссылку возврата (dnevnik-mes://...):</p>
                <form method="POST" action="/callback"><input name="redirect_url" placeholder="dnevnik-mes://oauth2redirect?code=..." required />
                <button type="submit">Передать в приложение</button></form></div></body></html>
                """.trimIndent()
            }

            val bytes = html.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }

            if (hasCode) {
                OAuthRedirectBus.emit(callbackUri)
                onCallbackReceived(callbackUri)
            }
        }

        server.start()
        ensureDesktopOAuthSchemeRegistered(boundPort)
        object : DesktopOAuthServerHandle {
            override val port: Int = boundPort
            override val callbackUrl: String = "http://127.0.0.1:$boundPort/callback"
            override fun stop() {
                runCatching {
                    val portFile = File(getPlatformCacheDir(), "oauth_port")
                    if (portFile.exists() && portFile.readText().trim() == boundPort.toString()) {
                        portFile.delete()
                    }
                }
                runCatching { server.stop(0) }
                runCatching { executor.shutdownNow() }
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun ensureDesktopOAuthSchemeRegistered(port: Int) {
    runCatching {
        val portFile = File(getPlatformCacheDir(), "oauth_port")
        portFile.writeText(port.toString())
    }
    val os = System.getProperty("os.name").orEmpty().lowercase()
    when {
        os.contains("linux") || os.contains("nix") -> ensureLinuxOAuthSchemeRegistered()
        os.contains("win") -> ensureWindowsOAuthSchemeRegistered()
    }
}

private fun ensureLinuxOAuthSchemeRegistered() {
    runCatching {
        val cacheDir = File(getPlatformCacheDir())
        val handlerFile = File(cacheDir, "oauth-handler.sh")
        val handlerScript = """
            #!/usr/bin/env sh
            REDIRECT_URL="${'$'}{1:-}"
            [ -n "${'$'}REDIRECT_URL" ] || exit 0
            PORT_FILE="${'$'}HOME/.cache/mesh-expressive/oauth_port"
            [ -f "${'$'}PORT_FILE" ] || exit 0
            PORT="${'$'}(tr -d '[:space:]' < "${'$'}PORT_FILE" 2>/dev/null || true)"
            [ -n "${'$'}PORT" ] || exit 0
            if command -v curl >/dev/null 2>&1; then
                curl -sG --data-urlencode "redirect_url=${'$'}REDIRECT_URL" "http://127.0.0.1:${'$'}PORT/callback" >/dev/null 2>&1 && exit 0
            fi
            if command -v python3 >/dev/null 2>&1; then
                python3 -c 'import sys, urllib.parse, urllib.request; q=urllib.parse.urlencode({"redirect_url": sys.argv[2]}); urllib.request.urlopen(f"http://127.0.0.1:{sys.argv[1]}/callback?{q}", timeout=5).read()' "${'$'}PORT" "${'$'}REDIRECT_URL" >/dev/null 2>&1 && exit 0
            fi
            if command -v wget >/dev/null 2>&1; then
                wget -qO- --post-data="redirect_url=${'$'}REDIRECT_URL" "http://127.0.0.1:${'$'}PORT/callback" >/dev/null 2>&1 && exit 0
            fi
        """.trimIndent() + "\n"
        if (!handlerFile.exists() || handlerFile.readText() != handlerScript) {
            handlerFile.writeText(handlerScript)
        }
        handlerFile.setExecutable(true, false)

        val appsDir = File(System.getProperty("user.home"), ".local/share/applications")
        if (!appsDir.exists()) appsDir.mkdirs()
        val desktopFile = File(appsDir, "mesh-expressive-oauth.desktop")
        val content = """
            [Desktop Entry]
            Name=Mesh Expressive OAuth Handler
            Exec=${handlerFile.absolutePath} %u
            Type=Application
            NoDisplay=true
            MimeType=x-scheme-handler/dnevnik-mes;x-scheme-handler/diary-po;x-scheme-handler/gosuslugi-school;x-scheme-handler/dnevnik-myschool;
        """.trimIndent() + "\n"
        if (!desktopFile.exists() || desktopFile.readText() != content) {
            desktopFile.writeText(content)
            runCatching {
                ProcessBuilder(
                    "xdg-mime",
                    "default",
                    "mesh-expressive-oauth.desktop",
                    "x-scheme-handler/dnevnik-mes",
                    "x-scheme-handler/diary-po",
                    "x-scheme-handler/gosuslugi-school",
                    "x-scheme-handler/dnevnik-myschool"
                ).redirectErrorStream(true).start().waitFor()
            }
            runCatching {
                ProcessBuilder("update-desktop-database", appsDir.absolutePath)
                    .redirectErrorStream(true).start().waitFor()
            }
        }
    }
}

private fun ensureWindowsOAuthSchemeRegistered() {
    runCatching {
        val cacheDir = File(getPlatformCacheDir())
        val scriptFile = File(cacheDir, "oauth-handler.ps1")
        val scriptContent = """
            param([string]${'$'}RedirectUrl)
            ${'$'}portFile = Join-Path ${'$'}PSScriptRoot "oauth_port"
            if (Test-Path ${'$'}portFile) {
                ${'$'}port = (Get-Content ${'$'}portFile -Raw).Trim()
                if (${'$'}port -match '^\d+${'$'}') {
                    ${'$'}encoded = [uri]::EscapeDataString(${'$'}RedirectUrl)
                    try {
                        Invoke-WebRequest -UseBasicParsing -Uri "http://127.0.0.1:${'$'}port/callback?redirect_url=${'$'}encoded" -TimeoutSec 5 | Out-Null
                    } catch {}
                }
            }
        """.trimIndent() + "\r\n"
        if (!scriptFile.exists() || scriptFile.readText() != scriptContent) {
            scriptFile.writeText(scriptContent)
        }
        val command = "powershell.exe -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File \"${scriptFile.absolutePath}\" \"%1\""
        listOf("dnevnik-mes", "diary-po", "gosuslugi-school", "dnevnik-myschool").forEach { scheme ->
            val baseKey = "HKCU\\Software\\Classes\\$scheme"
            ProcessBuilder("reg", "add", baseKey, "/ve", "/d", "URL:Mesh Expressive Protocol", "/f")
                .redirectErrorStream(true).start().waitFor()
            ProcessBuilder("reg", "add", baseKey, "/v", "URL Protocol", "/d", "", "/f")
                .redirectErrorStream(true).start().waitFor()
            ProcessBuilder("reg", "add", "$baseKey\\shell\\open\\command", "/ve", "/d", command, "/f")
                .redirectErrorStream(true).start().waitFor()
        }
    }
}
