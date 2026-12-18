package ru.mesh.expressive.data.local

import kotlinx.datetime.Clock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

object TokenUtils {
    /**
     * Буфер до `exp` в официальном клиенте (`getIsNeedRefresh`: `Date.now() + 180000`).
     */
    const val EXPIRY_LEEWAY_MS = 180_000L

    private val json = Json { ignoreUnknownKeys = true }

    fun normalizeRawToken(token: String?): String {
        val trimmed = token?.trim().orEmpty()
        return if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            trimmed
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun decodeJwtPayloadJson(token: String?): JsonObject? {
        if (token.isNullOrBlank()) return null
        val raw = normalizeRawToken(token)
        val parts = raw.split(".")
        if (parts.size < 2) return null
        return try {
            var padded = parts[1]
            val padLength = (4 - (padded.length % 4)) % 4
            if (padLength in 1..3) padded += "=".repeat(padLength)
            val decodedBytes = Base64.UrlSafe.decode(padded)
            json.parseToJsonElement(decodedBytes.decodeToString()).jsonObject
        } catch (_: Exception) {
            null
        }
    }

    fun isJwtExpired(
        token: String,
        leewayMs: Long = EXPIRY_LEEWAY_MS,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds()
    ): Boolean {
        val obj = decodeJwtPayloadJson(token) ?: return false
        return try {
            val expSeconds = (obj["exp"] as? JsonPrimitive)?.longOrNull ?: return false
            val expMillis = expSeconds * 1000L
            nowMillis >= (expMillis - leewayMs)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Извлекает числовые идентификаторы ролей АУПД (1, 2, 32 и т.д.) из claim `rls` JWT-токена.
     */
    fun extractRoleIds(token: String?): List<String> {
        val obj = decodeJwtPayloadJson(token) ?: return emptyList()
        val rlsEl = obj["rls"] ?: return emptyList()
        val rls = (rlsEl as? JsonPrimitive)?.contentOrNull ?: rlsEl.toString()
        if (rls.isBlank()) return emptyList()
        return rls.split("{")
            .mapNotNull { entry ->
                entry.substringBefore(":").trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            }
            .distinct()
    }

    fun extractSub(token: String?): String? {
        val obj = decodeJwtPayloadJson(token) ?: return null
        return (obj["sub"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun extractPersonGuid(token: String?): String? {
        val obj = decodeJwtPayloadJson(token) ?: return null
        val keys = listOf("person_id", "person_guid", "contingent_guid", "personId", "sub")
        for (k in keys) {
            val v = (obj[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (v.isNotEmpty() && v.length >= 16) return v
        }
        return null
    }

    fun describeJwtForDiagnostics(token: String?): String {
        val obj = decodeJwtPayloadJson(token) ?: return "jwt=unparsed"
        val roles = extractRoleIds(token).joinToString(",")
        val audEl = obj["aud"]
        val aud = ((audEl as? JsonPrimitive)?.contentOrNull ?: audEl?.toString()).orEmpty().take(40)
        val iss = (obj["iss"] as? JsonPrimitive)?.contentOrNull.orEmpty().substringAfterLast("://").take(32)
        val expVal = (obj["exp"] as? JsonPrimitive)?.longOrNull
        val expSec = if (expVal != null) expVal - (Clock.System.now().toEpochMilliseconds() / 1000L) else null
        val guid = extractPersonGuid(token)
        return "roles=[$roles], iss=$iss, aud=$aud, guidLen=${guid?.length ?: 0}, ttlSec=${expSec ?: "?"}"
    }

    fun isTokenValidAndNotExpired(token: String?): Boolean {
        if (token.isNullOrBlank() || token.length <= 20) return false
        if (isJwtExpired(token)) return false
        return true
    }

    /**
     * Строгая проверка токена, который импортирован из cookie-файла.
     * `aupd_token` — JWT, поэтому непрозрачную строку нельзя считать живой:
     * именно так протухший токен раньше проходил в приложение, хотя куки
     * (Ltpatoken2/session-cookie) ещё живы.
     */
    fun isFreshJwt(token: String?): Boolean {
        val clean = token?.removePrefix("Bearer ")?.trim().orEmpty()
        if (clean.length <= 20 || clean.split('.').size != 3) return false
        val obj = decodeJwtPayloadJson(clean) ?: return false
        if ((obj["exp"] as? JsonPrimitive)?.longOrNull == null) return false
        return !isJwtExpired(clean)
    }

    fun extractValidTokenFromCookies(cookies: String): String? {
        val map = cookies.split(";").mapNotNull {
            val parts = it.split("=")
            if (parts.size >= 2) parts[0].trim() to parts.subList(1, parts.size).joinToString("=").trim() else null
        }.toMap()

        val candidates = listOfNotNull(
            map["auth_token"],
            map["mes_session"],
            map["aupd_token"]
        )

        for (token in candidates) {
            if (isTokenValidAndNotExpired(token)) {
                return token
            }
        }

        return null
    }
}
