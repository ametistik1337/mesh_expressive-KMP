package ru.mesh.expressive.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

object AndroidPlatformHolder {
    @Volatile
    var appContext: Context? = null
}

actual fun createPlatformHttpClient(followRedirects: Boolean): HttpClient {
    return HttpClient(OkHttp) {
        this.followRedirects = followRedirects
        engine {
            config {
                followRedirects(followRedirects)
                followSslRedirects(followRedirects)
                connectTimeout(20, TimeUnit.SECONDS)
                readTimeout(30, TimeUnit.SECONDS)
                writeTimeout(20, TimeUnit.SECONDS)
            }
        }
    }
}

actual fun getDeviceTypeForOAuth(): String {
    val swDp = AndroidPlatformHolder.appContext?.resources?.configuration?.smallestScreenWidthDp ?: 0
    return if (swDp >= 600) "android_tab" else "android_phone"
}

actual fun getDeviceModelName(): String = Build.MODEL.orEmpty().ifBlank { "Android" }

actual fun getOsTypeName(): String = "android"

actual fun getOsVersionName(): String = Build.VERSION.RELEASE ?: "14"

actual fun getCurrentAppVersion(): String = "3.0.1"

actual fun sha256(bytes: ByteArray): ByteArray {
    return MessageDigest.getInstance("SHA-256").digest(bytes)
}

actual fun secureRandomBytes(size: Int): ByteArray {
    val bytes = ByteArray(size)
    SecureRandom().nextBytes(bytes)
    return bytes
}

actual suspend fun openBrowserUrl(url: String): Result<Unit> = withContext(Dispatchers.Main) {
    try {
        val ctx = AndroidPlatformHolder.appContext
            ?: return@withContext Result.failure(IllegalStateException("Android Context не инициализирован"))
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

actual fun getPlatformCacheDir(): String {
    return AndroidPlatformHolder.appContext?.cacheDir?.absolutePath
        ?: System.getProperty("java.io.tmpdir")
        ?: "/tmp"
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
): DesktopOAuthServerHandle? = null

actual fun appendDiagnosticsLog(line: String) {
    android.util.Log.d("MeshExpressive", line)
}
