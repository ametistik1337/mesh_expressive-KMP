package ru.mesh.expressive.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.datetime.Clock
import kotlinx.serialization.json.JsonElement
import ru.mesh.expressive.util.RegionDiagnosticsLog
import kotlin.concurrent.Volatile

class ApiResponse<T>(
    val statusCode: Int,
    private val data: T? = null,
    private val errorText: String? = null,
    val headers: Map<String, List<String>> = emptyMap(),
    val rawBytes: ByteArray? = null
) {
    val isSuccessful: Boolean get() = statusCode in 200..299
    fun code(): Int = statusCode
    fun body(): T? = data
    fun errorBodyString(): String? = errorText
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()
}

private fun getHeaderIgnoreCase(headers: Map<String, String>, name: String): String? =
    headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

private fun setHeaderIgnoreCase(headers: MutableMap<String, String>, name: String, value: String) {
    headers.keys.removeAll { it.equals(name, ignoreCase = true) }
    headers[name] = value
}

internal suspend inline fun <reified T> executeMeshRequest(
    client: HttpClient,
    method: HttpMethod,
    rawUrl: String,
    headersMap: Map<String, String?> = emptyMap(),
    queryParams: List<Pair<String, String?>> = emptyList(),
    bodyObj: Any? = null,
    isMultipart: Boolean = false,
    crossinline customBuilder: HttpRequestBuilder.() -> Unit = {}
): ApiResponse<T> {
    val parsed = ParsedUrl.parse(rawUrl)
    val region = RegionRegistry.currentRegion
    val collegeRoleId = RegionRegistry.collegeRoleId

    val targetHost = if (parsed.host == "school.mos.ru" && region.apiHost != "school.mos.ru") {
        region.apiHost
    } else {
        parsed.host
    }

    val skipProfeducationRewrite = headersMap.entries.firstOrNull {
        it.key.equals("X-Skip-Profeducation-Rewrite", ignoreCase = true)
    }?.value == "1" || RegionRegistry.collegeUseDirectFamilyMobile

    var path = parsed.path
    if (region.isCollege) {
        path = when {
            path.startsWith("/api/ej/") -> path.replaceFirst("/api/ej/", "/api/profeducation/")
            path.startsWith("/api/family/mobile/") && !skipProfeducationRewrite -> path.replaceFirst("/api/family/mobile/", "/api/profeducation/family/mobile/")
            path.startsWith("/api/eventcalendar/") -> path.replaceFirst("/api/eventcalendar/", "/api/profeducation/eventcalendar/")
            path.startsWith("/api/family/ispp/") -> path.replaceFirst("/api/family/ispp/", "/api/profeducation/family/ispp/")
            path == "/api/family/materials/v1/compilations" -> "/api/family/materials/v1/profeducation/compilations"
            else -> path
        }
    }

    val allQuery = ArrayList<Pair<String, String>>()
    for ((k, v) in parsed.queryParams) {
        allQuery.add(k to v)
    }
    for ((k, v) in queryParams) {
        if (v != null) allQuery.add(k to v)
    }

    val finalUrl = buildString {
        append(parsed.scheme.ifBlank { "https" }).append("://").append(targetHost).append(path)
        if (allQuery.isNotEmpty()) {
            append('?')
            allQuery.forEachIndexed { idx, (k, v) ->
                if (idx > 0) append('&')
                append(urlEncodeUtf8(k)).append('=').append(urlEncodeUtf8(v))
            }
        }
    }

    val effectiveHeaders = LinkedHashMap<String, String>()
    for ((k, v) in headersMap) {
        if (v != null) effectiveHeaders[k] = v
    }

    val skipUnauthNotify = effectiveHeaders.keys.any { it.equals("X-Skip-Unauth-Notify", ignoreCase = true) }
    effectiveHeaders.keys.removeAll { it.equals("X-Skip-Unauth-Notify", ignoreCase = true) }

    val forceAuthToken = effectiveHeaders.entries.firstOrNull { it.key.equals("X-Force-Auth-Token", ignoreCase = true) }?.value
    val forceSubsystem = effectiveHeaders.entries.firstOrNull { it.key.equals("X-Force-Subsystem", ignoreCase = true) }?.value
    effectiveHeaders.keys.removeAll {
        it.equals("X-Force-Auth-Token", ignoreCase = true) ||
            it.equals("X-Force-Subsystem", ignoreCase = true) ||
            it.equals("X-Skip-Profeducation-Rewrite", ignoreCase = true)
    }

    val isFamilyMobilePath = path.startsWith("/api/family/mobile/") ||
        path.startsWith("/api/profeducation/family/mobile/")
    val effectiveMobileSubsystem = when {
        !forceSubsystem.isNullOrBlank() -> forceSubsystem
        region.isCollege && isFamilyMobilePath -> RegionRegistry.collegeMobileSubsystemOverride
        else -> null
    }
    if (effectiveMobileSubsystem != null) {
        setHeaderIgnoreCase(effectiveHeaders, "X-Mes-Subsystem", effectiveMobileSubsystem)
    } else if (region.mesSubsystem != "familymp") {
        val currentSubsystem = getHeaderIgnoreCase(effectiveHeaders, "X-Mes-Subsystem")
        if (currentSubsystem == "familymp" || (currentSubsystem == "familyweb" && !path.startsWith("/api/family/web/"))) {
            setHeaderIgnoreCase(effectiveHeaders, "X-Mes-Subsystem", region.mesSubsystem)
        }
    }

    if (region.isCollege && !path.contains("/acl/") && !path.startsWith("/api/family/web/") && getHeaderIgnoreCase(effectiveHeaders, "X-Mes-RoleId") == null) {
        effectiveHeaders["X-Mes-RoleId"] = collegeRoleId
    } else if (region.isMoscowRegion && !region.isCollege && isFamilyMobilePath && getHeaderIgnoreCase(effectiveHeaders, "X-Mes-RoleId") == null) {
        effectiveHeaders["X-Mes-RoleId"] = if (collegeRoleId == "2") "2" else "1"
    }
    if (region.isCollege && path.startsWith("/api/family/materials/") && getHeaderIgnoreCase(effectiveHeaders, "x-mes-globalroleid") != collegeRoleId) {
        setHeaderIgnoreCase(effectiveHeaders, "x-mes-globalroleid", collegeRoleId)
    }

    if (isFamilyMobilePath) {
        if (getHeaderIgnoreCase(effectiveHeaders, "Content-Type") == null && !isMultipart) {
            effectiveHeaders["Content-Type"] = "application/json"
        }
        if (getHeaderIgnoreCase(effectiveHeaders, "Accept") == null) {
            effectiveHeaders["Accept"] = "application/json"
        }
        if (getHeaderIgnoreCase(effectiveHeaders, "Accept-Language") != "ru") {
            setHeaderIgnoreCase(effectiveHeaders, "Accept-Language", "ru")
        }
        if (getHeaderIgnoreCase(effectiveHeaders, "x-row-limit") == null) {
            val pid = getHeaderIgnoreCase(effectiveHeaders, "Profile-Id")?.toLongOrNull() ?: 0L
            val sid = allQuery.firstOrNull { it.first == "student_id" }?.second?.toLongOrNull() ?: 0L
            val rowLimit = if (pid > 0L || sid > 0L) MeshNetworkClient.computeRowLimit(pid, sid) else ""
            effectiveHeaders["x-row-limit"] = rowLimit
        }
    }

    if (path.startsWith("/api/portfolio/") && getHeaderIgnoreCase(effectiveHeaders, "Cookie") == null) {
        effectiveHeaders["Cookie"] = "aupd_current_role=4:2"
    }

    if (path.contains("/partners/v1/homeworks/launch") && getHeaderIgnoreCase(effectiveHeaders, "x-mes-role") == null) {
        effectiveHeaders["x-mes-role"] = "student"
    }

    val authHeader = getHeaderIgnoreCase(effectiveHeaders, "Authorization")
    val needsAuthToken = path.contains("/acl/") ||
        path.startsWith("/api/family/web/") ||
        path.startsWith("/api/family/materials/") ||
        path.startsWith("/api/ej/") ||
        path.startsWith("/api/profeducation/partners/") ||
        path.startsWith("/api/profeducation/workbook/") ||
        path.startsWith("/api/avatarmanagement/") ||
        (region.isCollege && isFamilyMobilePath && (forceAuthToken == "1" || RegionRegistry.collegeForceAuthToken))
    if (needsAuthToken &&
        authHeader != null &&
        authHeader.startsWith("Bearer ", ignoreCase = true) &&
        getHeaderIgnoreCase(effectiveHeaders, "Auth-Token") == null
    ) {
        effectiveHeaders["Auth-Token"] = authHeader.substring(7).trim()
    }

    return try {
        val resp: HttpResponse = client.request(finalUrl) {
            this.method = method
            for ((k, v) in effectiveHeaders) {
                if (!k.equals("Content-Type", ignoreCase = true)) {
                    header(k, v)
                }
            }
            if (!isMultipart && bodyObj != null) {
                contentType(ContentType.Application.Json)
                setBody(bodyObj)
            }
            customBuilder()
        }

        val status = resp.status.value
        val respHeaders = resp.headers.entries().associate { it.key to it.value }

        if (status !in 200..399) {
            val errBody = runCatching { resp.bodyAsText() }.getOrDefault("")
            RegionDiagnosticsLog.log(
                "MESH_HTTP",
                "${method.value} $path -> $status ${errBody.take(512).replace("\n", " ")}"
            )
            if (status == 401 && !skipUnauthNotify) {
                val auth = getHeaderIgnoreCase(effectiveHeaders, "Authorization") ?: getHeaderIgnoreCase(effectiveHeaders, "Auth-Token")
                val isCoreDiaryEndpoint = path.contains("/api/family/") ||
                    path.contains("/api/profeducation/family/") ||
                    path.contains("/api/eventcalendar/") ||
                    path.contains("/api/profeducation/eventcalendar/")
                if (!auth.isNullOrBlank() && isCoreDiaryEndpoint) {
                    MeshNetworkClient.notifyUnauthorizedIfDue()
                }
            }
            return ApiResponse(
                statusCode = status,
                data = null,
                errorText = errBody,
                headers = respHeaders
            )
        }

        val parsedData: T? = when (T::class) {
            Unit::class -> Unit as T
            ByteArray::class -> resp.bodyAsBytes() as T
            String::class -> resp.bodyAsText() as T
            JsonElement::class -> {
                val txt = resp.bodyAsText()
                if (txt.isBlank()) null else meshJson.parseToJsonElement(txt) as T
            }
            else -> {
                val txt = resp.bodyAsText()
                if (txt.isBlank()) null else meshJson.decodeFromString<T>(txt)
            }
        }

        ApiResponse(
            statusCode = status,
            data = parsedData,
            headers = respHeaders
        )
    } catch (e: Exception) {
        RegionDiagnosticsLog.log("MESH_HTTP_ERR", "${method.value} $path -> ${e::class.simpleName}: ${e.message}")
        ApiResponse(statusCode = 0, data = null, errorText = e.message)
    }
}
