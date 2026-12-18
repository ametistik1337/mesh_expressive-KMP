package ru.mesh.expressive.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.mesh.expressive.data.remote.meshJson

expect suspend fun collectPlatformWebViewCookies(urls: List<String>): Map<String, String>

/**
 * Единый снимок cookie-сессии для протокольных запросов, которым нужен
 * cookie jar, а не только Bearer-токен.
 */
object CookieJarStore {

    private val cookieUrls = listOf(
        "https://school.mos.ru",
        "https://login.mos.ru",
        "https://uchebnik.mos.ru",
        "https://id.mos.ru"
    )

    internal fun parseAuthCookies(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            meshJson.decodeFromString<Map<String, String>>(raw)
                .filterValues { it.isNotBlank() }
        }.getOrDefault(emptyMap())
    }

    internal fun parseCookieHeader(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(';')
            .mapNotNull { part ->
                val pair = part.trim()
                val separator = pair.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                val name = pair.substring(0, separator).trim()
                val value = pair.substring(separator + 1).trim()
                if (name.isBlank() || value.isBlank()) null else name to value
            }
            .toMap()
    }

    internal fun hasQrCookieSession(jar: Map<String, String>): Boolean = jar.keys.any { key ->
        key.equals("Ltpatoken2", ignoreCase = true) ||
            key.equals("session-cookie", ignoreCase = true)
    }

    internal fun webLoginCookies(
        token: String?,
        isCollege: Boolean,
        studentPersonId: String?,
    ): Map<String, String> {
        val bearer = token
            ?.removePrefix("Bearer ")
            ?.trim()
            .orEmpty()
        if (bearer.isBlank()) return emptyMap()
        val cookies = LinkedHashMap<String, String>()
        cookies["aupd_token"] = bearer
        cookies["aupd_current_role"] = when {
            isCollege -> "2:${ru.mesh.expressive.data.remote.RegionRegistry.collegeRoleId}"
            ru.mesh.expressive.data.remote.RegionRegistry.collegeRoleId == "2" -> "2:2"
            else -> "2:1"
        }
        studentPersonId?.trim()?.takeIf { it.isNotBlank() }?.let {
            cookies["student_person_id"] = it
        }
        return cookies
    }

    internal fun mergeWebLoginCookies(
        cookies: MutableMap<String, String>,
        token: String?,
        isCollege: Boolean,
        studentPersonId: String?,
    ) {
        webLoginCookies(token, isCollege, studentPersonId).forEach { (name, value) ->
            if (name == "aupd_token") {
                cookies[name] = value
            } else if (!cookies.containsKey(name)) {
                cookies[name] = value
            }
        }
    }

    suspend fun collect(sessionManager: SessionManager): Map<String, String> =
        withContext(Dispatchers.Main) {
            val cookies = LinkedHashMap<String, String>()
            cookies.putAll(parseAuthCookies(sessionManager.authCookies))
            val region = runCatching { sessionManager.getActiveRegion() }.getOrNull()
            val urls = buildList {
                addAll(cookieUrls)
                region?.let {
                    add(it.apiSchoolUrl)
                    add(it.apiBaseUrl)
                }
            }.map { it.trim().trimEnd('/') }
                .filter { it.startsWith("http://") || it.startsWith("https://") }
                .distinct()
            runCatching {
                cookies.putAll(collectPlatformWebViewCookies(urls))
            }
            mergeWebLoginCookies(
                cookies = cookies,
                token = sessionManager.authToken,
                isCollege = region?.isCollege == true,
                studentPersonId = sessionManager.cachedProfile?.contingentGuid,
            )
            cookies
        }
}
