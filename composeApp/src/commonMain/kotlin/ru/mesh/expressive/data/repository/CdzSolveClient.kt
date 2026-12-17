package ru.mesh.expressive.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import ru.mesh.expressive.data.local.CdzCookieJar
import ru.mesh.expressive.data.local.CdzSessionBootstrap
import ru.mesh.expressive.data.local.CookieJarStore
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.remote.ApiResponse
import ru.mesh.expressive.data.remote.CdzReadApi
import ru.mesh.expressive.data.remote.CdzRefreshPayload
import ru.mesh.expressive.data.remote.RegionRegistry
import ru.mesh.expressive.data.remote.createPlatformHttpClient
import ru.mesh.expressive.data.remote.meshJson
import ru.mesh.expressive.data.remote.urlDecodeUtf8
import ru.mesh.expressive.data.remote.urlEncodeUtf8
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

open class CdzSolveException(message: String) : Exception(message)

class CdzEomAuthRequiredException(message: String) : CdzSolveException(message)

class CdzInvalidLaunchLinkException(message: String) : CdzSolveException(message)

/**
 * Клиент нативного решения ЦДЗ (`uchebnik.mos.ru`) на Ktor 3.
 *
 * Сеть не логируется, токены и cookie не попадают в журнал.
 */
class CdzSolveClient private constructor(
    private val sessionManager: SessionManager,
    val pageUrl: String,
) {

    companion object {
        const val BASE = "https://uchebnik.mos.ru"
        private const val SECURE = "$BASE/webtests/exam/rest/secure"
        private const val UA =
            "Mozilla/5.0 (X11; Linux x86_64; rv:160.0) Gecko/20100101 Firefox/160.0"

        private val CHALLENGE = Regex("""(?:/webtests)?(?:/exam)?/challenge/([0-9]+)""")
        private val SPEC_OR_TASK = Regex("""/(specification|task)/([0-9]+)""")
        private val CMS_MATERIAL_UUID = Regex("""/cms/materials/([0-9a-fA-F-]{8,})(?:/(view|launch))?""")
        private val BODY_CHALLENGE_URL = Regex(
            """https?://[^\s"'<>]+(?:/webtests)?(?:/exam)?/challenge/[0-9]+[^\s"'<>]*"""
        )
        private val BODY_REL_CHALLENGE_URL = Regex(
            """(?:/webtests)?(?:/exam)?/challenge/[0-9]+[^\s"'<>]*"""
        )
        private val BODY_FIZIKON_URL = Regex(
            """https?://[^\s"'<>]*(?:fizikon|physicon|oblakoznanij|cloud\.fizikon)[^\s"'<>]*""",
            RegexOption.IGNORE_CASE
        )
        private val BODY_CMS_MATERIAL_URL = Regex(
            """https?://[^\s"'<>]+/cms/materials/[0-9a-fA-F-]{8,}(?:/(?:view|launch))?[^\s"'<>]*"""
        )
        private val BODY_REL_CMS_MATERIAL_URL = Regex(
            """/cms/materials/[0-9a-fA-F-]{8,}(?:/(?:view|launch))?[^\s"'<>]*"""
        )

        /** Достаёт UUID/страницу ЦДЗ из launcher-ссылки `activity_url`. */
        fun derivePageUrl(startUrl: String): String? {
            val query = startUrl.substringAfter('?', "")
            val params = LinkedHashMap<String, String>()
            query.split('&').forEach { pair ->
                if (pair.isBlank()) return@forEach
                val key = runCatching { urlDecodeUtf8(pair.substringBefore('=')) }.getOrNull()
                val value = runCatching { urlDecodeUtf8(pair.substringAfter('=', "")) }.getOrNull()
                if (!key.isNullOrBlank() && value != null) params[key] = value
            }
            val activity = params.remove("activity_url")?.takeIf {
                it.startsWith("http://") || it.startsWith("https://")
            } ?: return null
            val rest = params.entries.joinToString("&") { (key, value) ->
                "${urlEncodeUtf8(key)}=${urlEncodeUtf8(value)}"
            }
            if (rest.isBlank()) return activity
            val sep = if ('?' in activity) '&' else '?'
            return "$activity$sep$rest"
        }

        fun challengeOf(url: String): String? =
            CHALLENGE.find(url)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

        internal fun cmsMaterialLaunchCandidate(url: String): String? {
            val m = CMS_MATERIAL_UUID.find(url) ?: return null
            val uuid = m.groupValues[1]
            val suffix = m.groupValues.getOrNull(2).orEmpty()
            if (suffix.equals("view", ignoreCase = true) || suffix.isEmpty()) {
                val query = url.substringAfter('?', "")
                val qSuffix = if (query.isNotBlank()) "?$query" else ""
                return "$BASE/cms/materials/$uuid/launch$qSuffix"
            }
            return null
        }

        internal fun previewEndpointForSpecOrTask(url: String): String? {
            val m = SPEC_OR_TASK.find(url) ?: return null
            val type = m.groupValues[1].lowercase()
            val id = m.groupValues[2]
            return "$SECURE/challenge/$type/$id/preview?mode=default"
        }

        internal fun isResolvableNativeUrl(url: String): Boolean {
            val target = derivePageUrl(url) ?: url
            return challengeOf(url) != null ||
                challengeOf(target) != null ||
                CdzFizikonClient.isFizikonUrl(target) ||
                url.contains("/launcher/", ignoreCase = true) ||
                target.contains("/cms/materials/", ignoreCase = true) ||
                SPEC_OR_TASK.containsMatchIn(target) ||
                target.contains("webtests/exam", ignoreCase = true) ||
                target.contains("/test_by_binding/", ignoreCase = true) ||
                target.contains("/task_by_binding/", ignoreCase = true)
        }

        internal fun extractNativeTargetFromBody(body: String, currentUrl: String): String? {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) return null

            if (trimmed.startsWith("{")) {
                runCatching {
                    val obj = meshJson.parseToJsonElement(trimmed).jsonObject
                    for (key in listOf("challenge_running_url", "url", "link", "launch_url", "activity_url")) {
                        val candidate = (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()
                        if (!candidate.isNullOrBlank()) {
                            val abs = resolveRelativeUrl(currentUrl, candidate)
                            if (abs != null && (challengeOf(abs) != null ||
                                    CdzFizikonClient.isFizikonUrl(abs) ||
                                    SPEC_OR_TASK.containsMatchIn(abs) ||
                                    abs.contains("/cms/materials/", ignoreCase = true))
                            ) {
                                return abs
                            }
                        }
                    }
                    val challengeId = (obj["challenge_id"] as? JsonPrimitive)?.contentOrNull
                        ?.trim()?.toLongOrNull()?.takeIf { it > 0L }
                    if (challengeId != null) {
                        return "$BASE/exam/challenge/$challengeId"
                    }
                    val metaObj = (obj["custom_meta"] as? JsonObject) ?: obj
                    val specId = ((metaObj["test_specification_id"] ?: obj["test_specification_id"]) as? JsonPrimitive)
                        ?.contentOrNull?.trim()?.toLongOrNull()?.takeIf { it > 0L }
                    if (specId != null) {
                        return "$SECURE/challenge/specification/$specId/preview?mode=default"
                    }
                }
            }

            BODY_CHALLENGE_URL.find(trimmed)?.value?.let { return it }
            BODY_FIZIKON_URL.find(trimmed)?.value?.let { return it }
            BODY_REL_CHALLENGE_URL.find(trimmed)?.value?.let { rel ->
                resolveRelativeUrl(currentUrl, rel)?.let { return it }
            }
            BODY_CMS_MATERIAL_URL.find(trimmed)?.value?.let { return it }
            BODY_REL_CMS_MATERIAL_URL.find(trimmed)?.value?.let { rel ->
                resolveRelativeUrl(currentUrl, rel)?.let { return it }
            }
            return null
        }

        internal fun decodeQueryParam(raw: String): String {
            if (raw.isEmpty()) return ""
            var current = runCatching { urlDecodeUtf8(raw) }.getOrDefault(raw)
            val looksEncodedAgain = current.startsWith("%7B", ignoreCase = true) ||
                current.startsWith("%5B", ignoreCase = true) ||
                current.contains("%22", ignoreCase = true) ||
                current.startsWith("http%3A", ignoreCase = true) ||
                current.startsWith("https%3A", ignoreCase = true)
            if (looksEncodedAgain) {
                current = runCatching { urlDecodeUtf8(current) }.getOrDefault(current)
            }
            return current
        }

        internal fun queryParamFromUrl(url: String, name: String): String {
            val query = url.substringAfter('?', "")
            val raw = query.split('&')
                .firstOrNull { it.substringBefore('=') == name }
                ?.substringAfter('=', "")
                .orEmpty()
            return decodeQueryParam(raw)
        }

        internal fun buildStartAttemptLrsJson(
            pageUrl: String,
            challenge: String,
            regionCode: Int,
            fallbackPersonId: Long,
        ): JsonObject? {
            val rawActor = queryParamFromUrl(pageUrl, "actor")
            val rawActivityId = queryParamFromUrl(pageUrl, "activityId")
            val regParam = queryParamFromUrl(pageUrl, "registration")
            val contextParam = queryParamFromUrl(pageUrl, "context")
            val hasAnyLrsParam = rawActor.isNotBlank() || rawActivityId.isNotBlank() ||
                regParam.isNotBlank() || contextParam.isNotBlank()
            if (!hasAnyLrsParam) return null

            val actorFromUrl = rawActor.trim().takeIf { it.startsWith("{") }
            val actorStr = actorFromUrl ?: buildJsonObject {
                put("objectType", "Agent")
                put("account", buildJsonObject { put("name", "$regionCode:$fallbackPersonId") })
            }.toString()
            val activityIdParam = rawActivityId.ifBlank { "$BASE/exam/challenge/$challenge" }
            val isCorrupted = challenge.isBlank() || actorStr.isBlank() ||
                regParam.isBlank() || activityIdParam.isBlank() || contextParam.isBlank()
            return buildJsonObject {
                put("actorParam", actorStr)
                put("registrationParam", regParam)
                put("activityIdParam", activityIdParam)
                put(
                    "resultOverviewUrl",
                    "$BASE/exam/challenge/$challenge/attempt/{attemptId}"
                )
                put(
                    "resultManagementUrl",
                    "$BASE/exam/challenge/$challenge/context/{assignmentContextId}/attempt/{attemptId}"
                )
                put("context", contextParam)
                put("contextCorrupted", isCorrupted)
            }
        }

        internal fun isInvalidLaunchLink422(code: Int, rawError: String): Boolean =
            code == 422 && (
                rawError.contains("Ссылка", ignoreCase = true) ||
                    rawError.contains("UnprocessableEntityException", ignoreCase = true) &&
                    rawError.contains("недействительн", ignoreCase = true)
                )

        internal suspend fun executeStartAttemptWithFallback(
            lrsBody: String?,
            allowEmptyFallback: Boolean,
            perform: suspend (body: String?, contentType: String?) -> ApiResponse<String>,
        ): JsonObject {
            var response = if (lrsBody != null) {
                perform(lrsBody, "application/json")
            } else {
                perform(null, null)
            }

            var firstCode = response.code()
            var firstErr = ""

            if (!response.isSuccessful && lrsBody != null &&
                (response.code() == 500 || (allowEmptyFallback && response.code() == 422))
            ) {
                firstErr = response.errorBodyString().orEmpty()
                response = perform(null, null)
            }

            if (!response.isSuccessful &&
                (lrsBody == null || response.code() == 500 || (allowEmptyFallback && response.code() == 422)) &&
                (response.code() == 422 || response.code() == 500)
            ) {
                if (firstErr.isBlank()) {
                    firstCode = response.code()
                    firstErr = response.errorBodyString().orEmpty()
                }
                response = perform("{}", "application/json")
            }

            if (response.code() == 401 || response.code() == 403) {
                throw CdzEomAuthRequiredException("Требуется повторная авторизация в Библиотеке МЭШ (HTTP ${response.code()}).")
            }
            if (!response.isSuccessful) {
                val rawErr = response.errorBodyString().orEmpty()
                val combinedErr = rawErr.ifBlank { firstErr }
                val errDetail = combinedErr.take(180).takeIf { it.isNotBlank() }
                if (isInvalidLaunchLink422(response.code(), combinedErr) ||
                    isInvalidLaunchLink422(firstCode, firstErr)
                ) {
                    throw CdzInvalidLaunchLinkException(
                        "Ссылка для запуска ЦДЗ устарела или неполная (HTTP 422). Обновите страницу ДЗ и попробуйте снова или откройте тест в браузере."
                    )
                }
                throw CdzSolveException(
                    "Не удалось начать попытку (HTTP ${response.code()})." +
                        (errDetail?.let { " $it" } ?: "")
                )
            }
            return (meshJson.parseToJsonElement(response.body().orEmpty()) as? JsonObject)
                ?: JsonObject(emptyMap())
        }

        private fun resolveRelativeUrl(baseUrl: String, candidate: String): String? = runCatching {
            val trimmed = candidate.trim()
            if (trimmed.isBlank()) return@runCatching null
            when {
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("/") -> {
                    val base = URLBuilder(baseUrl).build()
                    "${base.protocol.name}://${base.host}${if (base.specifiedPort != 0 && base.specifiedPort != base.protocol.defaultPort) ":${base.specifiedPort}" else ""}$trimmed"
                }
                else -> URLBuilder(baseUrl).takeFrom(trimmed).buildString()
            }
        }.getOrNull()

        internal fun mergeQueryParamsIfMissing(targetUrl: String, sourceUrl: String?): String {
            if (sourceUrl.isNullOrBlank()) return targetUrl
            val sourceQuery = sourceUrl.substringAfter('?', "")
            if (sourceQuery.isBlank()) return targetUrl
            val targetQuery = targetUrl.substringAfter('?', "")
            val existingKeys = targetQuery.split('&')
                .mapNotNull { it.substringBefore('=').takeIf { k -> k.isNotBlank() }?.lowercase() }
                .toSet()
            val toAppend = sourceQuery.split('&').filter { pair ->
                val key = pair.substringBefore('=').lowercase()
                key.isNotBlank() &&
                    key != "activity_url" &&
                    key !in existingKeys
            }
            if (toAppend.isEmpty()) return targetUrl
            val sep = if ('?' in targetUrl) '&' else '?'
            return "$targetUrl$sep${toAppend.joinToString("&")}"
        }

        private fun hasFullLrsParams(url: String): Boolean =
            url.contains("context=", ignoreCase = true) &&
                url.contains("registration=", ignoreCase = true) &&
                url.contains("actor=", ignoreCase = true) &&
                url.contains("activityId=", ignoreCase = true)

        /**
         * Пытается довести ссылку запуска теста (launcher / CMS / specification) до прямого
         * URL нативного ЦДЗ (`/exam/challenge/{id}`) или Облака знаний.
         * Возвращает `null`, если материал не является нативно поддерживаемым тестом.
         */
        suspend fun resolveNativeTargetUrl(
            sessionManager: SessionManager,
            startUrl: String
        ): String? = withContext(Dispatchers.IO) {
            val trimmedStart = startUrl.trim()
            if (trimmedStart.isBlank()) return@withContext null

            val derived = derivePageUrl(trimmedStart)
            if (challengeOf(trimmedStart) != null) return@withContext trimmedStart
            if (derived != null && challengeOf(derived) != null) {
                val isLauncher = trimmedStart.contains("/launcher/", ignoreCase = true)
                if (!isLauncher || hasFullLrsParams(derived)) {
                    return@withContext derived
                }
            }
            if (CdzFizikonClient.isFizikonUrl(trimmedStart)) return@withContext trimmedStart
            if (derived != null && CdzFizikonClient.isFizikonUrl(derived)) return@withContext derived

            if (!isResolvableNativeUrl(trimmedStart)) return@withContext null

            val jar = LinkedHashMap<String, String>()
            runCatching { jar.putAll(CookieJarStore.collect(sessionManager)) }
            val region = RegionRegistry.currentRegion
            val pid = sessionManager.profileId.takeIf { it.isNotBlank() }
                ?: sessionManager.studentId.takeIf { it > 0L }?.toString()
                ?: ""
            var rawToken = sessionManager.authToken?.removePrefix("Bearer ")?.trim().orEmpty()
            var refreshedToken = false
            var bootstrappedEom = false
            var triedCmsApi = false
            val visited = HashSet<String>()

            val firstHop = when {
                trimmedStart.contains("/launcher/", ignoreCase = true) -> trimmedStart
                derived != null -> cmsMaterialLaunchCandidate(derived) ?: previewEndpointForSpecOrTask(derived) ?: derived
                else -> cmsMaterialLaunchCandidate(trimmedStart) ?: previewEndpointForSpecOrTask(trimmedStart) ?: trimmedStart
            }
            var currentUrl = firstHop
            var lrsParamDonor = derived ?: trimmedStart
            val schoolBaseUrl = region.authBaseUrl.ifBlank { "https://school.mos.ru" }.trimEnd('/')
            val schoolHost = runCatching { URLBuilder(schoolBaseUrl).host }.getOrNull().orEmpty()
            val roleValue = if (region.isCollege || sessionManager.oauthClientScopeIsCollege) {
                "2:${sessionManager.collegeRoleId}"
            } else {
                "2:1"
            }
            val personIdStr = sessionManager.personId.takeIf { it > 0L }?.toString()
                ?: sessionManager.studentId.takeIf { it > 0L }?.toString()
                .orEmpty()

            fun updateDonor(candidateUrl: String) {
                if ('?' in candidateUrl) {
                    lrsParamDonor = mergeQueryParamsIfMissing(candidateUrl, lrsParamDonor)
                }
            }

            val http = createPlatformHttpClient(followRedirects = false).config {
                install(HttpTimeout) {
                    connectTimeoutMillis = 20_000L
                    requestTimeoutMillis = 30_000L
                    socketTimeoutMillis = 30_000L
                }
            }

            fun buildCookieHeader(url: String): String {
                val merged = LinkedHashMap<String, String>()
                jar.forEach { (k, v) -> if (v.isNotBlank()) merged[k] = v }
                val isMeshHost = url.contains("uchebnik.mos.ru", ignoreCase = true) ||
                    url.contains("mos.ru", ignoreCase = true) ||
                    (schoolHost.isNotBlank() && url.contains(schoolHost, ignoreCase = true))
                if (isMeshHost && rawToken.isNotBlank()) {
                    if (merged["aupd_token"].isNullOrBlank()) merged["aupd_token"] = rawToken
                    if (merged["aupd_current_role"].isNullOrBlank()) merged["aupd_current_role"] = roleValue
                    if (merged["student_person_id"].isNullOrBlank() && personIdStr.isNotBlank()) {
                        merged["student_person_id"] = personIdStr
                    }
                }
                return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
            }

            suspend fun executeHop(targetUrl: String): Triple<Int, String?, String?> {
                val specPreview = previewEndpointForSpecOrTask(targetUrl)
                val urlToCall = specPreview ?: targetUrl
                val cookieStr = buildCookieHeader(urlToCall)
                val isUchebnik = urlToCall.contains("uchebnik.mos.ru", ignoreCase = true)
                val resp = http.get(urlToCall) {
                    header("User-Agent", UA)
                    header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
                    if (!isUchebnik && rawToken.isNotBlank()) {
                        header("Authorization", "Bearer $rawToken")
                        header("Auth-Token", rawToken)
                        if (pid.isNotBlank()) header("Profile-Id", pid)
                        header("x-mes-subsystem", region.mesSubsystem)
                        header("client-type", "diary-mobile")
                        header("x-mes-role", "student")
                    }
                    if (isUchebnik) {
                        header("Referer", "$BASE/")
                        header("Origin", BASE)
                        if (urlToCall.contains("/webtests/exam/rest/secure/", ignoreCase = true)) {
                            header("X-Mes-Subsystem", "testw")
                        }
                    }
                    if (cookieStr.isNotBlank()) {
                        header("Cookie", cookieStr)
                    }
                }
                CdzCookieJar.store(resp.headers.getAll("Set-Cookie").orEmpty(), jar)
                val code = resp.status.value
                val loc = resp.headers["Location"]?.trim()
                val body = if (code in 200..299) {
                    runCatching { resp.bodyAsText().take(200_000) }.getOrNull()
                } else {
                    null
                }
                return Triple(code, loc, body)
            }

            fun persistJar() {
                if (jar.isNotEmpty()) {
                    runCatching {
                        sessionManager.authCookies = ru.mesh.expressive.data.local.CookieRefresh.jarToJson(jar)
                    }
                }
            }

            try {
                for (hop in 0 until 7) {
                    if (challengeOf(currentUrl) != null || CdzFizikonClient.isFizikonUrl(currentUrl)) {
                        persistJar()
                        return@withContext mergeQueryParamsIfMissing(currentUrl, lrsParamDonor)
                    }
                    if (!visited.add(currentUrl)) break

                    val (code, loc, body) = try {
                        executeHop(currentUrl)
                    } catch (_: Exception) {
                        null
                    } ?: break

                    if (code in 300..399 && !loc.isNullOrBlank()) {
                        val nextUrl = resolveRelativeUrl(currentUrl, loc) ?: break
                        updateDonor(nextUrl)
                        if (challengeOf(nextUrl) != null || CdzFizikonClient.isFizikonUrl(nextUrl)) {
                            persistJar()
                            return@withContext mergeQueryParamsIfMissing(nextUrl, lrsParamDonor)
                        }
                        val isAuthRedirect = nextUrl.contains("login.mos.ru", ignoreCase = true) ||
                            nextUrl.contains("/sudir", ignoreCase = true) ||
                            nextUrl.contains("/oauth", ignoreCase = true) ||
                            nextUrl.contains("/acl/api/", ignoreCase = true)
                        if (isAuthRedirect && !bootstrappedEom) {
                            bootstrappedEom = true
                            val boot = runCatching {
                                CdzSessionBootstrap.bootstrap(
                                    cookies = jar,
                                    client = http
                                )
                            }.getOrNull()
                            if (boot != null) {
                                jar.putAll(boot.cookies)
                                visited.remove(currentUrl)
                                continue
                            }
                        }
                        currentUrl = cmsMaterialLaunchCandidate(nextUrl) ?: nextUrl
                        continue
                    }

                    if ((code == 401 || code == 403)) {
                        if (!currentUrl.contains("uchebnik.mos.ru", ignoreCase = true) && !refreshedToken) {
                            refreshedToken = true
                            val refreshed = runCatching {
                                ru.mesh.expressive.data.remote.OAuthManager(sessionManager)
                                    .refreshTokens()
                                    .getOrNull()
                                    ?.removePrefix("Bearer ")
                                    ?.trim()
                                    ?.takeIf { it.isNotBlank() }
                            }.getOrNull() ?: runCatching {
                                val refreshJar = LinkedHashMap<String, String>().apply {
                                    sessionManager.authCookies?.let {
                                        putAll(ru.mesh.expressive.data.local.CookieRefresh.parseJar(it))
                                    }
                                    putAll(jar)
                                    if (this["aupd_token"].isNullOrBlank() && rawToken.isNotBlank()) {
                                        put("aupd_token", rawToken)
                                    }
                                }
                                val cookieRes = ru.mesh.expressive.data.local.CookieRefresh.refresh(refreshJar)
                                if (cookieRes != null) {
                                    jar.putAll(cookieRes.jar)
                                    sessionManager.authCookies = ru.mesh.expressive.data.local.CookieRefresh.jarToJson(cookieRes.jar)
                                    sessionManager.authToken = cookieRes.token
                                    cookieRes.token.removePrefix("Bearer ").trim().takeIf { it.isNotBlank() }
                                } else {
                                    null
                                }
                            }.getOrNull()
                            if (!refreshed.isNullOrBlank()) {
                                rawToken = refreshed
                                visited.remove(currentUrl)
                                continue
                            }
                        } else if (!bootstrappedEom) {
                            bootstrappedEom = true
                            val boot = runCatching {
                                CdzSessionBootstrap.bootstrap(
                                    cookies = jar,
                                    client = http
                                )
                            }.getOrNull()
                            if (boot != null) {
                                jar.putAll(boot.cookies)
                                visited.remove(currentUrl)
                                continue
                            }
                        }
                    }

                    if (!body.isNullOrBlank()) {
                        val bodyTarget = extractNativeTargetFromBody(body, currentUrl)
                        if (!bodyTarget.isNullOrBlank()) {
                            updateDonor(bodyTarget)
                            if (challengeOf(bodyTarget) != null || CdzFizikonClient.isFizikonUrl(bodyTarget)) {
                                persistJar()
                                return@withContext mergeQueryParamsIfMissing(bodyTarget, lrsParamDonor)
                            }
                            if (bodyTarget != currentUrl) {
                                currentUrl = cmsMaterialLaunchCandidate(bodyTarget) ?: bodyTarget
                                continue
                            }
                        }
                    }

                    val cmsUuid = CMS_MATERIAL_UUID.find(currentUrl)?.groupValues?.getOrNull(1)
                    if (!triedCmsApi && !cmsUuid.isNullOrBlank()) {
                        triedCmsApi = true
                        currentUrl = "$BASE/cms/api/v5/materials/$cmsUuid"
                        continue
                    }

                    if (currentUrl.contains("/launcher/", ignoreCase = true) &&
                        currentUrl.contains("/v1/launch", ignoreCase = true)
                    ) {
                        val urlEndpoint = currentUrl.replace("/v1/launch", "/v1/url", ignoreCase = true)
                        val (_, _, fallbackBody) = runCatching { executeHop(urlEndpoint) }.getOrDefault(Triple(0, null, null))
                        val target = fallbackBody?.trim().orEmpty()
                        if (target.startsWith("http") && (challengeOf(target) != null || CdzFizikonClient.isFizikonUrl(target))) {
                            return@withContext mergeQueryParamsIfMissing(target, lrsParamDonor)
                        }
                    }
                    break
                }

                return@withContext derived?.takeIf { challengeOf(it) != null || CdzFizikonClient.isFizikonUrl(it) }
                    ?.let { mergeQueryParamsIfMissing(it, lrsParamDonor) }
            } finally {
                runCatching { http.close() }
            }
        }

        suspend fun create(
            sessionManager: SessionManager,
            startUrl: String,
        ): CdzSolveClient {
            val pageUrl = resolveNativeTargetUrl(sessionManager, startUrl)
                ?: throw CdzSolveException("В ссылке запуска нет задания ЦДЗ.")
            if (challengeOf(pageUrl) == null) {
                throw CdzSolveException("В ссылке запуска нет задания ЦДЗ.")
            }
            return CdzSolveClient(sessionManager, pageUrl)
        }
    }

    private val httpClient: HttpClient by lazy {
        createPlatformHttpClient(followRedirects = false).config {
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000L
                requestTimeoutMillis = 30_000L
                socketTimeoutMillis = 30_000L
            }
        }
    }

    private val api: CdzReadApi by lazy {
        CdzReadApi(httpClient, BASE)
    }

    private val jar = LinkedHashMap<String, String>()
    private var auth: SessionAuth? = null

    private data class SessionAuth(
        val token: String,
        val userId: String,
        val profileId: String,
        val profileJson: String
    )

    private data class RefreshResult(val token: String?, val profileId: String?)

    suspend fun ensureSession(): Boolean = withContext(Dispatchers.IO) {
        if (auth != null) return@withContext true
        if (jar.isEmpty()) {
            jar.putAll(CookieJarStore.collect(sessionManager))
        }
        if (jar.isEmpty()) {
            throw CdzSolveException("Нет cookie-сессии МЭШ. Войдите заново через QR или cookie.")
        }
        auth = establishSession(pageUrl) ?: auth
        if (auth == null) {
            throw CdzSolveException("Не удалось обновить сессию uchebnik.mos.ru.")
        }
        persistCookies()
        true
    }

    /**
     * Принудительный refresh перед отправкой ответа/завершением.
     */
    suspend fun refreshSession(): Boolean = withContext(Dispatchers.IO) {
        if (jar.isEmpty()) {
            jar.putAll(CookieJarStore.collect(sessionManager))
        }
        if (jar.isEmpty()) return@withContext false
        auth = establishSession(pageUrl) ?: auth
        persistCookies()
        auth != null
    }

    private fun persistCookies() {
        if (jar.isNotEmpty()) {
            sessionManager.authCookies = meshJson.encodeToString(jar)
        }
    }

    private suspend fun establishSession(referer: String): SessionAuth? {
        var eomToken: String? = null
        var profileIdOverride: String? = null

        var sessionRefreshed = false
        if (CdzCookieJar.hasSessionCookies(jar)) {
            val refreshed = refreshOnce(referer)
            if (refreshed != null && !refreshed.token.isNullOrBlank()) {
                eomToken = refreshed.token
                if (!refreshed.profileId.isNullOrBlank()) profileIdOverride = refreshed.profileId
                sessionRefreshed = true
            }
        }

        if (!sessionRefreshed) {
            jar.remove("Session-Id-External")
            jar.remove("Session-Eom-Profile")
            val boot = CdzSessionBootstrap.bootstrap(cookies = jar, client = httpClient)
            if (boot != null) {
                jar.putAll(boot.cookies)
                if (!boot.token.isNullOrBlank()) eomToken = boot.token
                val refreshed = refreshOnce(referer)
                if (refreshed != null) {
                    if (!refreshed.token.isNullOrBlank()) eomToken = refreshed.token
                    if (!refreshed.profileId.isNullOrBlank()) profileIdOverride = refreshed.profileId
                }
            }
        }

        val token: String? = eomToken
            ?: jar["aupd_token"]?.takeIf { it.isNotBlank() }
            ?: sessionManager.authToken
                ?.removePrefix("Bearer ")
                ?.trim()
                ?.takeIf { it.isNotBlank() }

        persistCookies()
        val accessToken = token?.takeIf { it.isNotBlank() } ?: return null
        val claims = claimsOf(accessToken)
        val userId = claims.string("usr")
            .ifBlank { claims.string("sub") }
            .ifBlank { jar["obr_id"].orEmpty() }
            .ifBlank { sessionManager.personId.takeIf { it > 0L }?.toString().orEmpty() }
            .ifBlank { sessionManager.studentId.takeIf { it > 0L }?.toString().orEmpty() }
            .ifBlank { sessionManager.profileId.takeIf { it.isNotBlank() }.orEmpty() }
        val profiles = profilesOf(claims)
        val preferredId = profileIdOverride?.takeIf { it.isNotBlank() }
        val profile = if (preferredId != null) {
            profiles.firstOrNull { it.string("id") == preferredId }
                ?: profiles.firstOrNull { it.string("type") == "student" }
                ?: profiles.firstOrNull()
        } else {
            profiles.firstOrNull { it.string("type") == "student" }
                ?: profiles.firstOrNull()
        }
        val claimProfileId = preferredId ?: profile?.string("id").orEmpty()
        val profileId = claimProfileId.ifBlank {
            sessionManager.studentId.takeIf { it > 0L }?.toString()
                ?: sessionManager.profileId
        }
        val profileJson = if (profile != null && profile.string("id").isNotBlank()) {
            profile.toString()
        } else {
            buildJsonObject {
                put("id", profileId)
                put("type", "student")
            }.toString()
        }
        return SessionAuth(
            token = accessToken,
            userId = userId,
            profileId = profileId,
            profileJson = profileJson
        )
    }

    private suspend fun refreshOnce(referer: String): RefreshResult? {
        val refreshHeaders = buildMap {
            put("User-Agent", UA)
            put("Accept", "application/json;charset=UTF-8")
            put("Content-Type", "application/json")
            put("X-Mes-Subsystem", "testw")
            put("Origin", BASE)
            put("Referer", referer)
            val sharingKey = param("sharing_key")
            if (sharingKey.isNotBlank()) put("Sharing-key", sharingKey)
            if (jar.isNotEmpty()) put("Cookie", CdzCookieJar.header(jar))
        }
        val response = api.refresh(
            headers = refreshHeaders,
            body = "null"
        )
        val setCookies = response.headers.entries
            .firstOrNull { it.key.equals("Set-Cookie", ignoreCase = true) }
            ?.value.orEmpty()
        CdzCookieJar.store(setCookies, jar)
        if (!response.isSuccessful) {
            return null
        }
        val raw = response.body().orEmpty()
        val payload = parseRefreshPayload(raw)
        val token = payload?.accessTokenEom?.takeIf { it.isNotBlank() }
        return RefreshResult(token, payload?.profileId)
    }

    /** Cookie нативной CDZ-сессии для скачивания видео и файлов. */
    fun cookieHeader(): String = CdzCookieJar.header(jar)

    private fun headers(
        referer: String,
        contentType: String? = "application/json",
    ): Map<String, String> {
        val current = auth ?: throw CdzSolveException("Сессия не установлена.")
        return buildMap {
            put("User-Agent", UA)
            put("Accept", "application/json;charset=UTF-8")
            if (contentType != null) put("Content-Type", contentType)
            if (current.userId.isNotBlank()) put("User-Id", current.userId)
            if (current.profileId.isNotBlank()) put("Profile-Id", current.profileId)
            put("Profile", current.profileJson)
            put("Authorization", "Bearer ${current.token}")
            put("X-Mes-Subsystem", "testw")
            put("Origin", BASE)
            put("Referer", referer)
            val sharingKey = param("sharing_key")
            if (sharingKey.isNotBlank()) put("Sharing-key", sharingKey)
            if (jar.isNotEmpty()) put("Cookie", CdzCookieJar.header(jar))
        }
    }

    private fun param(name: String): String = queryParamFromUrl(pageUrl, name)

    /** Повторяет запрос один раз после переустановки сессии при 401/403/500. */
    private suspend fun <T> withSessionRetry(
        call: suspend () -> ApiResponse<T>
    ): ApiResponse<T> {
        ensureSession()
        var response = call()
        if (response.code() == 401 || response.code() == 403 || response.code() == 500) {
            auth = null
            jar.remove("Session-Id-External")
            jar.remove("Session-Eom-Profile")
            ensureSession()
            response = call()
        }
        persistCookies()
        return response
    }

    suspend fun challengeInfo(challenge: String): JsonObject =
        withContext(Dispatchers.IO) {
            val response = withSessionRetry {
                api.challengeInfo(challenge, headers(pageUrl))
            }
            val text = if (response.isSuccessful) {
                response.body().orEmpty()
            } else {
                response.errorBodyString().orEmpty()
            }
            runCatching { meshJson.parseToJsonElement(text) as? JsonObject }
                .getOrNull() ?: JsonObject(emptyMap())
        }

    suspend fun startAttempt(
        challenge: String,
        allowEmptyFallback: Boolean = true,
    ): JsonObject =
        withContext(Dispatchers.IO) {
            val personId = sessionManager.personId.takeIf { it > 0L }
                ?: sessionManager.studentId.takeIf { it > 0L }
                ?: sessionManager.profileId.toLongOrNull()?.takeIf { it > 0L }
                ?: jar["obr_id"]?.toLongOrNull()
                ?: auth?.userId?.toLongOrNull()
                ?: 0L
            val regionCode = RegionRegistry.currentRegion.rgn.takeIf { it > 0 } ?: 77
            val lrsBody = buildStartAttemptLrsJson(
                pageUrl = pageUrl,
                challenge = challenge,
                regionCode = regionCode,
                fallbackPersonId = personId,
            )?.toString()

            executeStartAttemptWithFallback(
                lrsBody = lrsBody,
                allowEmptyFallback = allowEmptyFallback,
            ) { body, contentType ->
                withSessionRetry {
                    api.startAttempt(
                        challenge = challenge,
                        headers = headers(pageUrl, contentType = contentType),
                        body = body
                    )
                }
            }
        }

    /** Один ответ уходит на сервер только явным действием «Сохранить». */
    suspend fun sendAnswer(taskId: Long, attemptId: Long, answer: JsonObject) =
        withContext(Dispatchers.IO) {
            refreshSession()
            val payload = buildJsonObject {
                put("challenge_task_id", taskId)
                put("challenge_attempt_id", attemptId)
                put("answer", answer)
            }.toString()
            val response = withSessionRetry {
                api.sendAnswer(
                    headers = headers(pageUrl, contentType = null),
                    requestJson = payload
                )
            }
            if (!response.isSuccessful) {
                val errDetail = response.errorBodyString()
                    ?.take(180)?.takeIf { it.isNotBlank() }
                throw CdzSolveException(
                    "Не удалось сохранить ответ (HTTP ${response.code()})." +
                        (errDetail?.let { " $it" } ?: "")
                )
            }
        }

    suspend fun completeAttempt(challenge: String) = withContext(Dispatchers.IO) {
        refreshSession()
        val body = buildJsonObject {
            put("challenge_id", challenge.toLongOrNull() ?: 0L)
        }.toString()
        val response = withSessionRetry {
            api.completeAttempt(
                challenge = challenge,
                headers = headers(pageUrl),
                body = body
            )
        }
        if (response.code() == 401 || response.code() == 403) {
            throw CdzEomAuthRequiredException("Требуется повторная авторизация в Библиотеке МЭШ (HTTP ${response.code()}).")
        }
        if (!response.isSuccessful) {
            val errDetail = response.errorBodyString()
                ?.take(180)?.takeIf { it.isNotBlank() }
            throw CdzSolveException(
                "Не удалось завершить попытку (HTTP ${response.code()})." +
                    (errDetail?.let { " $it" } ?: "")
            )
        }
    }

    suspend fun attemptResult(challenge: String, attemptId: Long): JsonObject =
        withContext(Dispatchers.IO) {
            val response = withSessionRetry {
                api.resultRaw(challenge, attemptId, headers(pageUrl))
            }
            if (!response.isSuccessful) {
                throw CdzSolveException("Не удалось получить результат (HTTP ${response.code()}).")
            }
            (meshJson.parseToJsonElement(response.body().orEmpty()) as? JsonObject)
                ?: JsonObject(emptyMap())
        }

    /**
     * Метаданные материала CMS (нужны для прямых ссылок на видео).
     *
     * Это read-only GET; ошибка не фатальна — при сбое используем исходный URL.
     */
    suspend fun materialMetadata(materialId: String): JsonObject? =
        withContext(Dispatchers.IO) {
            if (materialId.isBlank()) return@withContext null
            val response = runCatching {
                withSessionRetry {
                    api.material(materialId, headers("$BASE/material/$materialId"))
                }
            }.getOrNull() ?: return@withContext null
            if (!response.isSuccessful) {
                return@withContext null
            }
            runCatching {
                meshJson.parseToJsonElement(response.body().orEmpty()) as? JsonObject
            }.getOrNull()
        }

    /** История попыток: assignments/my -> context/{id}/result. */
    suspend fun attemptHistory(challenge: String): JsonObject =
        withContext(Dispatchers.IO) {
            val mine = withSessionRetry {
                api.assignmentsMy(challenge, headers(pageUrl))
            }
            if (!mine.isSuccessful) {
                val code = mine.code()
                if (code == 404 || code == 500) {
                    val info = runCatching { challengeInfo(challenge) }.getOrNull()
                    val lastId = (info?.get("last_attempt_id") as? JsonPrimitive)
                        ?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: 0L
                    val count = (info?.get("number_of_attempt") as? JsonPrimitive)
                        ?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() } ?: 0
                    val fallbackAttempts = mutableListOf<JsonObject>()
                    if (lastId > 0L) {
                        val res = runCatching { attemptResult(challenge, lastId) }.getOrNull()
                        if (res != null) {
                            fallbackAttempts += buildJsonObject {
                                put("attempt_id", lastId)
                                res["complete_attempt"]?.let { put("complete_attempt", it) }
                                res["result"]?.let { put("result", it) }
                                res["percent"]?.let { put("percent", it) }
                            }
                        }
                    }
                    if (fallbackAttempts.isNotEmpty() || count == 0) {
                        return@withContext buildJsonObject {
                            put("attempts", JsonArray(fallbackAttempts))
                        }
                    }
                }
                throw CdzSolveException("Не удалось получить историю (HTTP $code).")
            }
            val mineJson = runCatching {
                meshJson.parseToJsonElement(mine.body().orEmpty()) as? JsonObject
            }.getOrNull() ?: JsonObject(emptyMap())
            val contextId = ((mineJson["assignment"] as? JsonObject)
                ?.get("assignment_context_id") as? JsonPrimitive)
                ?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: 0L
            val attempts = mutableListOf<kotlinx.serialization.json.JsonElement>()
            if (contextId > 0L) {
                val history = withSessionRetry {
                    api.assignmentContextResult(contextId, headers(pageUrl))
                }
                if (history.isSuccessful) {
                    val historyJson = runCatching {
                        meshJson.parseToJsonElement(history.body().orEmpty()) as? JsonObject
                    }.getOrNull()
                    (historyJson?.get("user_results") as? JsonArray)?.forEach { group ->
                        val obj = group as? JsonObject ?: return@forEach
                        val list = obj["attempts"] as? JsonArray ?: return@forEach
                        attempts.addAll(list)
                    }
                }
            }
            buildJsonObject {
                mineJson.forEach { (k, v) -> put(k, v) }
                put("attempts", JsonArray(attempts))
            }
        }

    private fun parseRefreshPayload(raw: String): CdzRefreshPayload? {
        val text = raw.trim()
        if (text.isBlank()) return null
        if (looksLikeJwt(text)) return CdzRefreshPayload(accessTokenEom = text)
        return runCatching {
            val element = meshJson.parseToJsonElement(text)
            when {
                element is JsonPrimitive && element.isString -> {
                    val value = element.content.trim()
                    if (looksLikeJwt(value)) CdzRefreshPayload(accessTokenEom = value) else null
                }
                element is JsonObject -> meshJson.decodeFromJsonElement(CdzRefreshPayload.serializer(), element)
                else -> null
            }
        }.getOrNull()
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun claimsOf(token: String): JsonObject {
        val part = token.substringAfter('.', "").substringBefore('.')
        if (part.isBlank()) return JsonObject(emptyMap())
        val padded = part + "=".repeat((4 - part.length % 4) % 4)
        return runCatching {
            val json = Base64.UrlSafe.decode(padded).decodeToString()
            meshJson.parseToJsonElement(json) as? JsonObject ?: JsonObject(emptyMap())
        }.getOrDefault(JsonObject(emptyMap()))
    }

    private fun profilesOf(claims: JsonObject): List<JsonObject> {
        val profiles = claims["prf"] as? JsonArray ?: return emptyList()
        return profiles.mapNotNull { it as? JsonObject }
    }

    private fun JsonObject.string(key: String): String {
        val value = this[key] ?: return ""
        if (value is JsonNull) return ""
        return (value as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
    }

    private fun looksLikeJwt(value: String): Boolean =
        value.count { it == '.' } == 2 && value.length > 40
}
