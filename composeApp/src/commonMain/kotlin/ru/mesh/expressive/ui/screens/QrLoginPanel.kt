package ru.mesh.expressive.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import ru.mesh.expressive.ui.components.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import ru.mesh.expressive.ui.components.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import ru.mesh.expressive.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import ru.mesh.expressive.data.local.CookieRefresh
import ru.mesh.expressive.data.remote.ParsedUrl
import ru.mesh.expressive.data.remote.createConfiguredHttpClient
import ru.mesh.expressive.data.remote.meshJson
import ru.mesh.expressive.data.remote.urlEncodeUtf8
import ru.mesh.expressive.ui.platform.QrCodeCanvas
import ru.mesh.expressive.ui.platform.openExternalUrl

private const val QR_LOGIN = "https://login.mos.ru"
private const val QR_SCHOOL = "https://school.mos.ru"
private const val QR_REDIRECT_URI = "$QR_SCHOOL/v3/auth/sudir/callback"
private const val QR_CLIENT_ID = "dnevnik.mos.ru"
private const val QR_SCOPE =
    "openid profile birthday contacts snils blitz_user_rights blitz_change_password offline_access"
private val QR_USER_AGENT: String
    get() = ru.mesh.expressive.data.remote.MeshAntiFraudGuard.browserUserAgent
private const val QR_HTML_ACCEPT =
    "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
private const val QR_JSON_ACCEPT = "application/json, text/javascript, */*; q=0.01"

private class QrLoginException(message: String) : Exception(message)

private class QrHttpResponse(
    val url: String,
    val status: Int,
    val location: String?,
    val body: String,
    val contentType: String?
)

/**
 * Native port of the headless mos.ru QR login:
 * open the OAuth entry, poll `qrCode/pull`, wait for confirmation, then
 * complete the flow and read `aupd_token` from the rotated cookie jar.
 */
private class QrLoginClient {
    private val cookies = LinkedHashMap<String, String>()
    private val httpClient: HttpClient = createConfiguredHttpClient(followRedirects = false)

    private fun enc(value: String): String = urlEncodeUtf8(value)

    private fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

    private fun authUrl(): String = QR_LOGIN + "/sps/oauth/ae?" + listOf(
        "response_type" to "code",
        "access_type" to "offline",
        "client_id" to QR_CLIENT_ID,
        "scope" to QR_SCOPE,
        "redirect_uri" to QR_REDIRECT_URI
    ).joinToString("&") { "${enc(it.first)}=${enc(it.second)}" }

    private fun cookieHeader(): String =
        cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }

    private fun storeCookies(response: HttpResponse) {
        val values = response.headers.getAll("Set-Cookie").orEmpty()
        for (raw in values) {
            val pair = raw.substringBefore(';').trim()
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val name = pair.substring(0, idx).trim()
            val value = pair.substring(idx + 1).trim()
            if (name.isNotEmpty() && value.isNotEmpty()) cookies[name] = value
        }
    }

    private suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        form: Map<String, String>? = null
    ): QrHttpResponse {
        val resp = if (method == "POST") {
            httpClient.post(url) {
                header("User-Agent", QR_USER_AGENT)
                header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
                if (cookies.isNotEmpty()) header("Cookie", cookieHeader())
                headers.forEach { (k, v) -> header(k, v) }
                if (form != null) {
                    val encoded = form.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(encoded)
                }
            }
        } else {
            httpClient.get(url) {
                header("User-Agent", QR_USER_AGENT)
                header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
                if (cookies.isNotEmpty()) header("Cookie", cookieHeader())
                headers.forEach { (k, v) -> header(k, v) }
            }
        }
        storeCookies(resp)
        val location = resp.headers["Location"]
        val contentType = resp.headers["Content-Type"]
        val body = runCatching { resp.bodyAsText() }.getOrDefault("")
        return QrHttpResponse(url, resp.status.value, location, body, contentType)
    }

    private fun resolve(base: String, location: String): String {
        if (location.startsWith("http://", ignoreCase = true) || location.startsWith("https://", ignoreCase = true)) {
            return location
        }
        val parsed = ParsedUrl.parse(base)
        val origin = "${parsed.scheme.ifBlank { "https" }}://${parsed.host}"
        return if (location.startsWith("/")) {
            "$origin$location"
        } else {
            val baseDir = parsed.path.substringBeforeLast('/', "")
            "$origin$baseDir/$location"
        }
    }

    private fun isRedirect(response: QrHttpResponse): Boolean =
        response.status in 300..399 && !response.location.isNullOrBlank()

    private suspend fun openAuth(): String {
        var response = request(
            "GET", authUrl(),
            headers = mapOf(
                "Accept" to QR_HTML_ACCEPT,
                "Referer" to "$QR_SCHOOL/",
                "Sec-Fetch-Dest" to "document",
                "Sec-Fetch-Mode" to "navigate",
                "Sec-Fetch-Site" to "same-site"
            )
        )
        var hops = 0
        while (isRedirect(response) && hops < 10) {
            val next = resolve(response.url, response.location!!)
            hops++
            if (next.startsWith(QR_SCHOOL)) return next
            response = request(
                "GET", next,
                headers = mapOf(
                    "Accept" to QR_HTML_ACCEPT,
                    "Sec-Fetch-Dest" to "document",
                    "Sec-Fetch-Mode" to "navigate",
                    "Sec-Fetch-Site" to "same-site"
                )
            )
        }
        return response.url
    }

    private suspend fun getPage(url: String, referer: String?): QrHttpResponse = request(
        "GET", url,
        headers = mapOf(
            "Accept" to QR_HTML_ACCEPT,
            "Referer" to (referer ?: url),
            "Sec-Fetch-Dest" to "document",
            "Sec-Fetch-Mode" to "navigate",
            "Sec-Fetch-Site" to if (url.startsWith(QR_SCHOOL)) "cross-site" else "same-site",
            "Upgrade-Insecure-Requests" to "1"
        )
    )

    private suspend fun postPage(url: String, data: Map<String, String>, referer: String): QrHttpResponse =
        request(
            "POST", url, form = data,
            headers = mapOf(
                "Accept" to QR_HTML_ACCEPT,
                "Referer" to referer,
                "Origin" to QR_LOGIN,
                "Sec-Fetch-Dest" to "document",
                "Sec-Fetch-Mode" to "navigate",
                "Sec-Fetch-Site" to "same-origin",
                "Upgrade-Insecure-Requests" to "1"
            )
        )

    private fun parseJsonObject(raw: String): JsonObject? = runCatching {
        meshJson.parseToJsonElement(raw) as? JsonObject
    }.getOrNull()

    private fun JsonObject.optString(key: String): String {
        val el = this[key] ?: return ""
        if (el is JsonNull) return ""
        return (el as? JsonPrimitive)?.content ?: runCatching { el.jsonPrimitive.content }.getOrDefault("")
    }

    private suspend fun pull(pageUrl: String): JsonObject? {
        val url = "$QR_LOGIN/sps/login/methods/headless/qrCode/pull?_=${nowMs()}"
        val response = request(
            "GET", url,
            headers = mapOf(
                "Accept" to QR_JSON_ACCEPT,
                "X-Requested-With" to "XMLHttpRequest",
                "Referer" to pageUrl
            )
        )
        return parseJsonObject(response.body)
    }

    private suspend fun refreshQr(pageUrl: String): JsonObject? {
        val response = request(
            "POST", "$QR_LOGIN/sps/login/methods/headless/qrCode/refresh",
            form = emptyMap(),
            headers = mapOf(
                "Accept" to QR_JSON_ACCEPT,
                "X-Requested-With" to "XMLHttpRequest",
                "Referer" to pageUrl,
                "Origin" to QR_LOGIN
            )
        )
        return parseJsonObject(response.body)
    }

    private suspend fun completeQr(pageUrl: String): QrHttpResponse = request(
        "POST", "$QR_LOGIN/sps/login/methods/qrCode/complete",
        form = emptyMap(),
        headers = mapOf(
            "Accept" to QR_HTML_ACCEPT,
            "Referer" to pageUrl,
            "Origin" to QR_LOGIN,
            "Sec-Fetch-Dest" to "document",
            "Sec-Fetch-Mode" to "navigate",
            "Sec-Fetch-Site" to "same-origin",
            "Upgrade-Insecure-Requests" to "1"
        )
    )

    private fun htmlUnescape(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    private fun formAction(html: String, formId: String, fallback: String): String {
        val formRegex = Regex(
            "(?s)<form\\b[^>]*\\bid=\"${Regex.escape(formId)}\"[^>]*>",
            RegexOption.IGNORE_CASE
        )
        val directTag = formRegex.find(html)?.value
        val nestedTag = if (directTag == null) {
            val idIdx = html.indexOf("id=\"$formId\"")
            if (idIdx >= 0) {
                Regex("(?s)<form\\b[^>]*>", RegexOption.IGNORE_CASE).find(html, startIndex = idIdx)?.value
            } else {
                null
            }
        } else {
            null
        }
        val tag = directTag ?: nestedTag ?: return fallback
        val action = Regex(
            "(?s)\\baction=\"([^\"]*)\"",
            RegexOption.IGNORE_CASE
        ).find(tag)?.groupValues?.getOrNull(1)
        return if (!action.isNullOrBlank()) resolve(QR_LOGIN, htmlUnescape(action)) else fallback
    }

    private fun hasToken(): Boolean = !cookies["aupd_token"].isNullOrBlank()

    fun snapshotCookies(): Map<String, String> = cookies.toMap()

    suspend fun run(
        timeoutMs: Long,
        onLink: (String) -> Unit,
        onStatus: (String) -> Unit,
        onEmailCodeRequired: suspend () -> String?,
        onToken: (String) -> Unit
    ) {
        try {
            val page = withContext(Dispatchers.Default) { openAuth() }
            if (page.startsWith(QR_SCHOOL)) {
                withContext(Dispatchers.Default) { follow(page) }
            } else {
                val pageUrl = page.ifBlank { "$QR_LOGIN/sps/login/methods/password" }
                val confirmed = poll(pageUrl, timeoutMs, onLink, onStatus)
                if (!confirmed) throw QrLoginException("Время подтверждения QR истекло")
                finish(pageUrl, onStatus, onEmailCodeRequired)
            }
            val token = cookies["aupd_token"]
            if (token.isNullOrBlank()) throw QrLoginException("МЭШ не выдал токен. Проверьте вход и попробуйте снова")
            currentCoroutineContext().ensureActive()
            onToken(token)
        } finally {
            runCatching { httpClient.close() }
        }
    }

    private suspend fun follow(url: String) {
        var response = getPage(url, null)
        var hops = 0
        while (isRedirect(response) && hops < 25) {
            val next = resolve(response.url, response.location!!)
            hops++
            response = getPage(next, response.url)
        }
    }

    private suspend fun poll(
        pageUrl: String,
        timeoutMs: Long,
        onLink: (String) -> Unit,
        onStatus: (String) -> Unit
    ): Boolean {
        val deadline = nowMs() + timeoutMs
        var lastCommand = ""
        var lastLink = ""
        var lastRefresh = 0L
        var failures = 0
        var unexpected = 0
        while (nowMs() < deadline) {
            val started = nowMs()
            val data = withContext(Dispatchers.Default) { runCatching { pull(pageUrl) }.getOrNull() }
            if (data == null) {
                failures++
                if (failures >= 15 && lastLink.isBlank()) {
                    throw QrLoginException("МЭШ не вернул QR-ссылку. Попробуйте ещё раз")
                }
            } else {
                failures = 0
            }
            if (data != null) {
                val command = data.optString("command")
                val known = command == "showQRCode" || command == "askForConfirm" ||
                    command == "needComplete" || command == "needRefresh"
                if (!known) {
                    unexpected++
                    if (unexpected >= 5 && lastLink.isBlank()) {
                        val reason = data.optString("inquire").ifBlank { command.ifBlank { "неизвестный ответ" } }
                        throw QrLoginException("QR-вход недоступен: $reason")
                    }
                } else {
                    unexpected = 0
                }
                when (command) {
                    "showQRCode" -> {
                        val link = data.optString("link")
                        if (link.isNotBlank() && link != lastLink) {
                            lastLink = link
                            onLink(link)
                            onStatus("Отсканируйте QR или откройте ссылку и подтвердите вход в МЭШ")
                        }
                    }
                    "askForConfirm" -> if (lastCommand != command) {
                        onStatus("Код отсканирован. Подтвердите вход в приложении МЭШ")
                    }
                    "needComplete" -> {
                        onStatus("Вход подтверждён, получаем токен…")
                        return true
                    }
                    "needRefresh" -> {
                        if (nowMs() - lastRefresh >= 3_000) {
                            lastRefresh = nowMs()
                            onStatus("Ссылка устарела, запрашиваем новую…")
                            withContext(Dispatchers.Default) { runCatching { refreshQr(pageUrl) } }
                        }
                    }
                }
                if (command.isNotBlank()) lastCommand = command
            }
            val elapsed = nowMs() - started
            if (elapsed < 1_000) delay(1_000 - elapsed)
        }
        return false
    }

    private suspend fun finish(
        pageUrl: String,
        onStatus: (String) -> Unit,
        onEmailCodeRequired: suspend () -> String?
    ) {
        var response = withContext(Dispatchers.Default) { completeQr(pageUrl) }
        if (response.contentType?.contains("json", ignoreCase = true) == true) {
            throw QrLoginException("Вход не подтверждён. Попробуйте снова")
        }
        var trustDone = false
        var emailAttempts = 0
        for (hop in 0 until 40) {
            if (isRedirect(response)) {
                val next = resolve(response.url, response.location!!)
                response = withContext(Dispatchers.Default) { getPage(next, response.url) }
                continue
            }
            if (hasToken()) return

            val html = response.body
            if (html.contains("verifyDiv") || html.contains("email-code")) {
                onStatus(
                    if (emailAttempts > 0) "Код не подошёл или устарел. Введите новый код из письма МЭШ"
                    else "Введите код из письма МЭШ"
                )
                val code = onEmailCodeRequired()
                if (code.isNullOrBlank()) throw QrLoginException("Ввод кода отменён")
                emailAttempts++
                onStatus("Проверяем код из письма…")
                val action = formAction(html, "verifyDiv", "$QR_LOGIN/sps/login/methods/email")
                response = withContext(Dispatchers.Default) {
                    postPage(action, mapOf("email-code" to code.trim()), response.url)
                }
                continue
            }
            if (response.url.contains("askToTrust") || html.contains("id=\"decision\"")) {
                if (trustDone) throw QrLoginException("Браузер отклонил доверие")
                trustDone = true
                onStatus("Авторизуем устройство…")
                val action = formAction(html, "decision", "$QR_LOGIN/sps/login/ur/askToTrust")
                response = withContext(Dispatchers.Default) {
                    postPage(action, mapOf("action" to "trust"), response.url)
                }
                continue
            }
            if (response.url.startsWith(QR_SCHOOL)) {
                throw QrLoginException("school.mos.ru не выдал токен")
            }
            throw QrLoginException("Неожиданная страница МЭШ: ${response.url}")
        }
        if (hasToken()) return
        throw QrLoginException("Не удалось завершить QR-вход")
    }
}

/**
 * QR login card: restores an expired session from saved cookies first,
 * otherwise obtains a one-time link, shows it as a QR and waits for approval.
 */
@Composable
fun QrLoginPanel(
    savedCookies: String?,
    onToken: (String, Map<String, String>) -> Unit,
    onError: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var awaitingEmail by remember { mutableStateOf(false) }
    var emailInput by remember { mutableStateOf("") }
    val emailDeferred = remember { mutableStateOf<CompletableDeferred<String?>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var restoring by remember { mutableStateOf(false) }
    var restoreHint by remember { mutableStateOf<String?>(null) }

    fun openLink(value: String) {
        val opened = runCatching { openExternalUrl(value) }.isSuccess
        if (!opened) error = "Не удалось открыть ссылку"
    }

    fun cancel() {
        job?.cancel()
        job = null
        emailDeferred.value = null
        running = false
        awaitingEmail = false
        link = null
        status = ""
        error = null
    }

    fun start() {
        if (running) return
        running = true
        error = null
        link = null
        status = "Готовим QR-сессию…"
        awaitingEmail = false
        emailInput = ""
        val client = QrLoginClient()
        job = scope.launch {
            try {
                client.run(
                    timeoutMs = 300_000,
                    onLink = { value ->
                        link = value
                        status = "Отсканируйте QR или откройте ссылку и подтвердите вход в МЭШ"
                    },
                    onStatus = { status = it },
                    onEmailCodeRequired = {
                        awaitingEmail = true
                        status = "Введите код из письма МЭШ"
                        val deferred = CompletableDeferred<String?>()
                        emailDeferred.value = deferred
                        val result = deferred.await()
                        awaitingEmail = false
                        emailDeferred.value = null
                        result
                    },
                    onToken = { token ->
                        val snapshot = client.snapshotCookies()
                        running = false
                        link = null
                        status = ""
                        emailInput = ""
                        onToken(token, snapshot)
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "QR-вход не удался"
                error = message
                onError(message)
                link = null
                running = false
                awaitingEmail = false
            }
        }
    }

    LaunchedEffect(savedCookies) {
        val raw = savedCookies?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        restoring = true
        restoreHint = "Проверяем сохранённую сессию…"
        try {
            val jar = CookieRefresh.parseJar(raw)
            val result = withContext(Dispatchers.Default) { CookieRefresh.refresh(jar) }
            if (result != null) {
                restoreHint = null
                onToken(result.token, result.jar)
            } else {
                restoreHint = "Сохранённая сессия устарела. Войдите по QR."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            restoreHint = "Не удалось восстановить сессию. Войдите по QR."
        } finally {
            restoring = false
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "Вход по QR-ссылке",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            "Отсканируйте QR телефоном или откройте ссылку на другом устройстве, где уже выполнен вход в МЭШ.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        restoreHint?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(2.dp))
        Button(
            onClick = {
                val value = link
                if (value != null) openLink(value) else start()
            },
            enabled = !restoring && (!running || link != null),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            if (restoring || (running && link == null)) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(if (link != null) "Открыть ссылку" else "Получить QR-ссылку")
            }
        }

        link?.let { value ->
            QrCodeImage(value, size = 220.dp)
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedButton(
                onClick = { openLink(value) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Открыть в браузере")
            }
            Text(
                "Ссылка одноразовая. После подтверждения вход выполнится автоматически.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (status.isNotBlank()) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (running) {
            TextButton(onClick = { cancel() }) { Text("Отменить QR-вход") }
        }

        if (awaitingEmail) {
            OutlinedTextField(
                value = emailInput,
                onValueChange = { emailInput = it },
                label = { Text("Код из письма") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val trimmed = emailInput.trim()
                        if (trimmed.isNotEmpty()) {
                            awaitingEmail = false
                            status = "Проверяем код из письма…"
                            emailInput = ""
                            emailDeferred.value?.complete(trimmed)
                            emailDeferred.value = null
                        }
                    },
                    enabled = emailInput.isNotBlank()
                ) { Text("Подтвердить") }
                TextButton(onClick = {
                    awaitingEmail = false
                    emailDeferred.value?.complete(null)
                    emailDeferred.value = null
                }) { Text("Отмена") }
            }
        }

        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun QrCodeImage(payload: String, size: Dp) {
    QrCodeCanvas(
        payload = payload,
        modifier = Modifier.size(size)
    )
}
