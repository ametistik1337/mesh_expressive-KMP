package ru.mesh.expressive.data.local

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.mesh.expressive.data.remote.MeshAntiFraudGuard
import ru.mesh.expressive.data.remote.MeshNetworkClient
import ru.mesh.expressive.data.remote.ParsedUrl
import ru.mesh.expressive.data.remote.meshJson
import ru.mesh.expressive.util.RegionDiagnosticsLog

/**
 * Exchanges a saved QR/cookie jar for a fresh `aupd_token` without another QR scan.
 */
object CookieRefresh {
    private const val TAG = "CookieRefresh"
    private const val SCHOOL = "https://school.mos.ru"
    private val UA: String
        get() = MeshAntiFraudGuard.browserUserAgent
    private const val HTML_ACCEPT =
        "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"

    private const val MAX_REDIRECT_HOPS = 8
    private const val CALLBACK_MARK = "/v3/auth/sudir/callback?code="
    private val OAUTH_URL = Regex("https://login\\.mos\\.ru/sps/oauth/ae[^\"'<>\\s]*")

    data class Result(val token: String, val jar: Map<String, String>)

    internal fun defaultCookies(
        isCollege: Boolean = false,
        roleCookie: String = ""
    ): List<Pair<String, String>> {
        val subsystemId = if (isCollege) "59" else "2"
        val defaultRole = roleCookie.takeIf { it.isNotBlank() }
            ?: if (isCollege) "59:32" else "2:2"
        return listOf(
            "auth_flag" to "main",
            "subsystem_id" to subsystemId,
            "aupd_current_role" to defaultRole
        )
    }

    internal fun cookieHeader(
        jar: Map<String, String>,
        isCollege: Boolean = false,
        roleCookie: String = ""
    ): String {
        val all = LinkedHashMap(jar)
        defaultCookies(isCollege = isCollege, roleCookie = roleCookie).forEach { (key, value) ->
            if (!all.containsKey(key)) all[key] = value
        }
        return all.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    internal fun hasRefreshableSessionCookies(jar: Map<String, String>): Boolean {
        if (jar.isEmpty()) return false
        return !jar["aupd_token"].isNullOrBlank() ||
            !jar["Ltpatoken2"].isNullOrBlank() ||
            !jar["session-cookie"].isNullOrBlank()
    }

    internal fun oauthUrlFromHtml(html: String): String? =
        OAUTH_URL.find(html)?.value?.replace("&amp;", "&")

    internal fun isCallbackUrl(url: String): Boolean = url.contains(CALLBACK_MARK)

    fun parseJar(raw: String?): Map<String, String> {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return emptyMap()
        if (text.startsWith("[")) {
            return runCatching {
                val array = meshJson.parseToJsonElement(text) as? JsonArray ?: return emptyMap()
                buildMap {
                    for (el in array) {
                        val item = el as? JsonObject ?: continue
                        val name = item["name"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.trim().orEmpty()
                        val value = item["value"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.trim().orEmpty()
                        if (name.isNotEmpty() && value.isNotEmpty()) put(name, value)
                    }
                }
            }.getOrDefault(emptyMap())
        }
        if (text.startsWith("{")) {
            return runCatching {
                val obj = meshJson.parseToJsonElement(text) as? JsonObject ?: return emptyMap()
                buildMap {
                    for ((key, v) in obj) {
                        val value = (v as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim().orEmpty()
                        if (key.isNotBlank() && value.isNotEmpty()) put(key, value)
                    }
                }
            }.getOrDefault(emptyMap())
        }
        return text.split(';').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val name = part.substring(0, idx).trim()
            val value = part.substring(idx + 1).trim()
            if (name.isNotEmpty() && value.isNotEmpty()) name to value else null
        }.toMap()
    }

    fun jarToJson(jar: Map<String, String>): String {
        val obj = buildJsonObject {
            jar.forEach { (key, value) -> put(key, JsonPrimitive(value)) }
        }
        return obj.toString()
    }

    suspend fun refresh(
        jar: Map<String, String>,
        isCollege: Boolean = false,
        roleCookie: String = "",
        client: HttpClient = MeshNetworkClient.noRedirectHttpClient
    ): Result? {
        if (!hasRefreshableSessionCookies(jar)) return null
        if (!MeshAntiFraudGuard.canAttemptCookieRefresh()) {
            RegionDiagnosticsLog.log(TAG, "cookie refresh skipped: antifraud cooldown active")
            return null
        }
        return try {
            val cookies = LinkedHashMap(jar)
            val old = cookies["aupd_token"]
            RegionDiagnosticsLog.log(TAG, "cookie refresh started (${cookies.size} cookies, college=$isCollege)")

            var response = get(client, "$SCHOOL/v3/auth/sudir/login", "$SCHOOL/", cookies, isCollege, roleCookie)
                ?: return null
            if (MeshAntiFraudGuard.isSuspiciousOrBlocked(response.code, response.body)) {
                MeshAntiFraudGuard.recordCookieRefreshFailure(hardBlock = true)
                RegionDiagnosticsLog.log(TAG, "cookie refresh aborted: suspicious/captcha/429 on login entry (code=${response.code})")
                return null
            }
            var nextUrl = response.location?.let { resolve(response.url, it) }
                ?: oauthUrlFromHtml(response.body)
                ?: run {
                    MeshAntiFraudGuard.recordCookieRefreshFailure(hardBlock = false)
                    RegionDiagnosticsLog.log(TAG, "cookie refresh: no OAuth entry")
                    return null
                }

            var referer = "$SCHOOL/"
            var hops = 0
            while (!isCallbackUrl(nextUrl) && hops < MAX_REDIRECT_HOPS) {
                response = get(client, nextUrl, referer, cookies, isCollege, roleCookie) ?: return null
                if (MeshAntiFraudGuard.isSuspiciousOrBlocked(response.code, response.body)) {
                    MeshAntiFraudGuard.recordCookieRefreshFailure(hardBlock = true)
                    RegionDiagnosticsLog.log(TAG, "cookie refresh aborted: suspicious/captcha/429 on hop $hops (code=${response.code})")
                    return null
                }
                referer = response.url
                nextUrl = response.location?.let { resolve(response.url, it) }
                    ?: oauthUrlFromHtml(response.body)
                    ?: break
                hops++
            }
            if (!isCallbackUrl(nextUrl)) {
                MeshAntiFraudGuard.recordCookieRefreshFailure(hardBlock = false)
                RegionDiagnosticsLog.log(TAG, "cookie refresh: OAuth did not reach callback (hops=$hops)")
                return null
            }

            var callbackUrl: String? = nextUrl
            var callbackReferer = referer
            var callbackHops = 0
            while (callbackUrl != null && callbackHops < 3) {
                val cbResp = get(client, callbackUrl, callbackReferer, cookies, isCollege, roleCookie) ?: break
                if (MeshAntiFraudGuard.isSuspiciousOrBlocked(cbResp.code, cbResp.body)) {
                    MeshAntiFraudGuard.recordCookieRefreshFailure(hardBlock = true)
                    RegionDiagnosticsLog.log(TAG, "cookie refresh aborted: suspicious/captcha/429 on callback (code=${cbResp.code})")
                    return null
                }
                val loc = cbResp.location?.let { resolve(cbResp.url, it) }
                if (loc != null && loc != callbackUrl && (cookies["aupd_token"].isNullOrBlank() || cookies["aupd_token"] == old)) {
                    callbackReferer = cbResp.url
                    callbackUrl = loc
                    callbackHops++
                } else {
                    break
                }
            }

            val fresh = cookies["aupd_token"]?.takeIf { candidate ->
                candidate.isNotBlank() && ((old != null && candidate != old) || TokenUtils.isFreshJwt(candidate))
            } ?: run {
                MeshAntiFraudGuard.recordCookieRefreshFailure(hardBlock = false)
                RegionDiagnosticsLog.log(TAG, "cookie refresh: aupd_token was not rotated")
                return null
            }
            MeshAntiFraudGuard.recordCookieRefreshSuccess()
            RegionDiagnosticsLog.log(TAG, "cookie refresh: token renewed")
            Result(fresh, cookies)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            RegionDiagnosticsLog.log(TAG, "cookie refresh failed: ${e.message}")
            null
        }
    }

    private class Http(val url: String, val code: Int, val location: String?, val body: String)

    private suspend fun get(
        client: HttpClient,
        url: String,
        referer: String,
        cookies: MutableMap<String, String>,
        isCollege: Boolean,
        roleCookie: String
    ): Http? = runCatching {
        val resp = client.get(url) {
            header("User-Agent", UA)
            header("Accept", HTML_ACCEPT)
            header("Accept-Language", MeshAntiFraudGuard.ACCEPT_LANGUAGE_RU)
            header("Referer", referer)
            header("Cookie", cookieHeader(cookies, isCollege = isCollege, roleCookie = roleCookie))
        }
        val setCookies = resp.headers.getAll("Set-Cookie").orEmpty()
        for (raw in setCookies) {
            val pair = raw.substringBefore(';').trim()
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val name = pair.substring(0, idx).trim()
            val value = pair.substring(idx + 1).trim()
            if (name.isNotEmpty() && value.isNotEmpty()) cookies[name] = value
        }
        val location = resp.headers["Location"]
        val body = runCatching { resp.bodyAsText() }.getOrDefault("")
        Http(url, resp.status.value, location, body)
    }.getOrNull()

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
}
