package ru.mesh.expressive.data.local

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import ru.mesh.expressive.data.remote.ParsedUrl
import ru.mesh.expressive.data.remote.meshJson
import ru.mesh.expressive.data.remote.urlEncodeUtf8
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Первичная SSO-сессия `uchebnik.mos.ru` по cookie МЭШ.
 *
 * Это протокольный OAuth/cookie-обмен: редиректы отключены, Location,
 * meta-refresh и Set-Cookie разбираются вручную. Никаких попыток ЦДЗ здесь
 * не создаётся — только авторизация для read-only просмотра результата.
 */
object CdzSessionBootstrap {

    private const val SCHOOL = "https://school.mos.ru"
    private const val BASE = "https://uchebnik.mos.ru"
    private const val UA =
        "Mozilla/5.0 (X11; Linux x86_64; rv:160.0) Gecko/20100101 Firefox/160.0"
    private const val HTML_ACCEPT =
        "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    private const val SCOPE =
        "email phone profile oic_given_name oic_family_name oic_middle_name oic_birthdate"
    private const val ROLE = "student"
    private const val RGN = "77"
    private const val RGN_COLLEGE = "7701"

    internal fun normalizeLibraryRgn(rgn: String): String {
        val trimmed = rgn.trim()
        return if (trimmed.isBlank() || trimmed == RGN_COLLEGE) RGN else trimmed
    }

    private val META_REFRESH_1 = Regex(
        "<meta[^>]+http-equiv\\s*=\\s*[\"']?refresh[\"']?[^>]*content\\s*=\\s*[\"']([^\"']+)[\"']",
        RegexOption.IGNORE_CASE
    )
    private val META_REFRESH_2 = Regex(
        "<meta[^>]+content\\s*=\\s*[\"']([^\"']+)[\"'][^>]*http-equiv\\s*=\\s*[\"']?refresh[\"']?",
        RegexOption.IGNORE_CASE
    )
    private val META_URL = Regex("url\\s*=\\s*(.+)$", RegexOption.IGNORE_CASE)

    internal data class Result(val token: String?, val cookies: Map<String, String>)

    fun libraryOAuthEntryUrl(
        rgn: String = RGN,
        role: String = "2:1",
        backUrl: String = "/exam/"
    ): String {
        val regionCode = normalizeLibraryRgn(rgn)
        val normalizedRole = role.ifBlank { "2:1" }
        return "$BASE/authenticate?" + query(
            "backurl" to backUrl.ifBlank { "/exam/" },
            "role" to normalizedRole,
            "rgn" to regionCode
        )
    }

    internal fun authorizeUrl(
        state: String,
        schoolBaseUrl: String = SCHOOL,
        rgn: String = RGN,
        role: String = ROLE
    ): String {
        val school = schoolBaseUrl.trimEnd('/').ifBlank { SCHOOL }
        val regionCode = normalizeLibraryRgn(rgn)
        val isMoscow = regionCode == RGN &&
            ParsedUrl.parse(school).host.contains("school.mos.ru", ignoreCase = true)
        val oauthPath = if (isMoscow) "/v1/oauth/sudir/authorize" else "/v1/oauth/authorize"
        val redirect = "$BASE/authenticate?" + query(
            "backurl" to "/exam/",
            "role" to role.ifBlank { ROLE },
            "rgn" to regionCode
        )
        return "$school$oauthPath?" + query(
            "client_id" to "library",
            "scope" to SCOPE,
            "response_type" to "code",
            "response_mode" to "query",
            "redirect_uri" to redirect,
            "state" to state
        )
    }

    internal fun callbackUrl(
        state: String,
        code: String,
        rgn: String = RGN,
        role: String = ROLE,
        v2: Boolean = true
    ): String {
        val path = if (v2) "/acl/api/session/v2/callback" else "/acl/api/session/callback"
        return "$BASE$path?" + query(
            "state" to state,
            "code" to code,
            "rgn" to normalizeLibraryRgn(rgn),
            "aupd_current_role" to role.ifBlank { ROLE }
        )
    }

    internal fun metaRefreshUrl(html: String): String? {
        val head = META_REFRESH_1.find(html)?.groupValues?.getOrNull(1)
            ?: META_REFRESH_2.find(html)?.groupValues?.getOrNull(1)
            ?: return null
        val url = META_URL.find(head)?.groupValues?.getOrNull(1)?.trim() ?: return null
        return unescapeAmp(url)
    }

    internal fun isUchebnikAuth(url: String): Boolean {
        val parsed = ParsedUrl.parse(url)
        return parsed.host.equals("uchebnik.mos.ru", ignoreCase = true) &&
            parsed.path.startsWith("/authenticate")
    }

    internal fun codeAndState(url: String): Pair<String, String>? {
        val parsed = ParsedUrl.parse(url)
        val code = parsed.queryParams["code"].orEmpty()
        val state = parsed.queryParams["state"].orEmpty()
        return if (code.isBlank() || state.isBlank()) null else code to state
    }

    @OptIn(ExperimentalUuidApi::class)
    internal suspend fun bootstrap(
        cookies: MutableMap<String, String>,
        client: HttpClient,
        schoolBaseUrl: String = SCHOOL,
        rgn: String = RGN
    ): Result? = withContext(Dispatchers.IO) {
        if (cookies.isEmpty()) return@withContext null
        val normalizedRgn = normalizeLibraryRgn(rgn)
        val state = Uuid.random().toString().replace("-", "")
        var current = authorizeUrl(state, schoolBaseUrl = schoolBaseUrl, rgn = normalizedRgn)
        var code: String? = null
        var callbackState: String? = null

        for (hop in 0 until 8) {
            val response = get(client, current, cookies, HTML_ACCEPT) ?: return@withContext null
            if (response.status !in 200..399) return@withContext null
            val next = response.location ?: metaRefreshUrl(response.body) ?: return@withContext null
            val resolved = resolveUrl(current, next)
            if (isUchebnikAuth(resolved)) {
                val pair = codeAndState(resolved) ?: return@withContext null
                code = pair.first
                callbackState = pair.second
                break
            }
            current = resolved
        }

        val freshCode = code ?: return@withContext null
        val freshState = callbackState ?: return@withContext null
        if (freshState != state) return@withContext null

        var callback = get(
            client,
            callbackUrl(freshState, freshCode, rgn = normalizedRgn, v2 = true),
            cookies,
            "application/json, text/plain, */*"
        ) ?: return@withContext null
        if (callback.status == 404 || callback.status == 405) {
            callback = get(
                client,
                callbackUrl(freshState, freshCode, rgn = normalizedRgn, v2 = false),
                cookies,
                "application/json, text/plain, */*"
            ) ?: return@withContext null
        }
        if (callback.status !in 200..299) return@withContext null

        val body = callback.body.trim()
        val token = body.takeIf { looksLikeJwt(it) }
            ?: runCatching {
                val obj = meshJson.parseToJsonElement(body) as? JsonObject
                (obj?.get("accessTokenEom") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            }.getOrNull()

        if (token.isNullOrBlank() && !CdzCookieJar.hasSessionCookies(cookies)) {
            return@withContext null
        }
        Result(token, cookies.toMap())
    }

    private class HttpResponse(
        val status: Int,
        val location: String?,
        val body: String
    )

    private suspend fun get(
        client: HttpClient,
        url: String,
        cookies: MutableMap<String, String>,
        accept: String
    ): HttpResponse? = runCatching {
        val schoolHost = ParsedUrl.parse(url).host
        val bearer = cookies["aet"]?.takeIf { it.isNotBlank() }
            ?: cookies["auth_token"]?.takeIf { it.isNotBlank() }
        val resp = client.get(url) {
            header("User-Agent", UA)
            header("Accept", accept)
            header("Accept-Language", "ru-RU,ru;q=0.9")
            header("Referer", "$BASE/exam/")
            if ((schoolHost.contains("school.mos.ru") || schoolHost.contains("login.mos.ru")) && !bearer.isNullOrBlank()) {
                header("Authorization", "Bearer $bearer")
            }
            if (cookies.isNotEmpty()) {
                header("Cookie", CdzCookieJar.header(cookies))
            }
        }
        val setCookies = resp.headers.getAll("Set-Cookie").orEmpty()
        CdzCookieJar.store(setCookies, cookies)
        HttpResponse(
            status = resp.status.value,
            location = resp.headers["Location"],
            body = runCatching { resp.bodyAsText() }.getOrDefault("")
        )
    }.getOrNull()

    private fun resolveUrl(base: String, location: String): String {
        if (location.startsWith("http://", ignoreCase = true) ||
            location.startsWith("https://", ignoreCase = true)
        ) {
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

    private fun query(vararg values: Pair<String, String>): String =
        values.joinToString("&") { (key, value) -> "$key=${urlEncodeUtf8(value)}" }

    private fun unescapeAmp(value: String): String =
        value.replace("&amp;", "&").replace("&#38;", "&")

    private fun looksLikeJwt(value: String): Boolean =
        value.count { it == '.' } == 2 && value.length > 40
}
