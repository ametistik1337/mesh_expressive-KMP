package ru.mesh.expressive.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import ru.mesh.expressive.data.local.CdzCookieJar
import ru.mesh.expressive.data.local.CdzSessionBootstrap
import ru.mesh.expressive.data.local.CookieJarStore
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.remote.CdzAttemptInfoDto
import ru.mesh.expressive.data.remote.CdzAttemptResultResponse
import ru.mesh.expressive.data.remote.CdzReadApi
import ru.mesh.expressive.data.remote.CdzRefreshPayload
import ru.mesh.expressive.data.remote.CdzResultTaskDto
import ru.mesh.expressive.data.remote.CdzResultUrl
import ru.mesh.expressive.data.remote.createPlatformHttpClient
import ru.mesh.expressive.data.remote.meshJson
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs
import kotlin.math.round

data class CdzAttemptInfoView(
    val scoreText: String? = null,
    val durationText: String? = null,
    val completedAt: String? = null,
    val attemptNum: Int? = null,
    val amountCorrect: Int? = null,
    val amountPartiallyCorrect: Int? = null,
    val amountWrong: Int? = null,
    val amountMissed: Int? = null,
    val amountWaiting: Int? = null
)

data class CdzResultTaskView(
    val number: Int,
    val status: String? = null,
    val scoreText: String? = null,
    val awaitingReview: Boolean = false,
    val question: JsonArray = JsonArray(emptyList()),
    val answer: JsonObject = JsonObject(emptyMap()),
    val userAnswer: JsonObject? = null,
    val feedback: JsonObject? = null,
    val feedbackText: String = ""
)

data class CdzResultData(
    val info: CdzAttemptInfoView? = null,
    val tasks: List<CdzResultTaskView> = emptyList()
)

class CdzResultException(message: String) : Exception(message)

/**
 * Read-only просмотр сохранённого результата ЦДЗ.
 *
 * Никаких `start-attempt`, отправки ответов или `complete_attempt` здесь нет:
 * только refresh сессии и GET готового результата.
 */
class CdzResultRepository(
    private val sessionManager: SessionManager
) {
    /**
     * Отдельный клиент без logging-интерсептора: URL результата содержит
     * длинные numeric id попытки, их нельзя писать в журнал.
     */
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

    suspend fun load(resultUrl: String): CdzResultData = withContext(Dispatchers.IO) {
        val ref = CdzResultUrl.parse(resultUrl)
            ?: throw CdzResultException("Ссылка не является результатом попытки ЦДЗ.")

        val jar = CookieJarStore.collect(sessionManager).toMutableMap()
        if (jar.isEmpty()) {
            throw CdzResultException("Нет cookie-сессии МЭШ. Войдите заново через QR или cookie.")
        }

        var auth = establishSession(jar, resultUrl)
            ?: throw CdzResultException("Не удалось обновить сессию uchebnik.mos.ru.")

        var response = api.result(
            challenge = ref.challenge,
            attempt = ref.attempt,
            headers = headers(auth, resultUrl, jar)
        )

        if (response.code() == 401 || response.code() == 403 || response.code() == 500) {
            jar.remove("Session-Id-External")
            jar.remove("Session-Eom-Profile")
            auth = establishSession(jar, resultUrl)
                ?: throw CdzResultException("Сессия uchebnik.mos.ru истекла. Войдите заново.")
            response = api.result(
                challenge = ref.challenge,
                attempt = ref.attempt,
                headers = headers(auth, resultUrl, jar)
            )
        }

        persistCookies(jar)
        if (!response.isSuccessful) {
            throw CdzResultException("Не удалось загрузить результат (HTTP ${response.code()}).")
        }
        val body = response.body()
            ?: throw CdzResultException("Сервер не вернул результат попытки.")
        parseResult(body)
    }

    private data class SessionAuth(
        val token: String,
        val userId: String,
        val profileId: String,
        val profileJson: String
    )

    private data class RefreshResult(val token: String?, val profileId: String?)

    private suspend fun establishSession(
        jar: MutableMap<String, String>,
        referer: String
    ): SessionAuth? {
        var token: String? = null
        var profileIdOverride: String? = null

        if (CdzCookieJar.hasSessionCookies(jar)) {
            val refreshed = refreshOnce(jar, referer)
            token = refreshed?.token
            profileIdOverride = refreshed?.profileId
        }

        if (token.isNullOrBlank()) {
            jar.remove("Session-Id-External")
            jar.remove("Session-Eom-Profile")
            val boot = CdzSessionBootstrap.bootstrap(
                cookies = jar,
                client = httpClient
            )
            if (boot != null) {
                jar.putAll(boot.cookies)
                token = boot.token
                // После SSO всё равно обновляем 15-минутный EOM-токен: так
                // появляется актуальный profileId, даже если callback уже дал JWT.
                val refreshed = refreshOnce(jar, referer)
                val refreshedToken = refreshed?.token
                if (!refreshedToken.isNullOrBlank()) token = refreshedToken
                val refreshedProfile = refreshed?.profileId
                if (!refreshedProfile.isNullOrBlank()) profileIdOverride = refreshedProfile
            }
        }

        if (token.isNullOrBlank()) {
            val refreshed = refreshOnce(jar, referer)
            token = refreshed?.token
            profileIdOverride = refreshed?.profileId
        }

        persistCookies(jar)
        val accessToken = token?.takeIf { it.isNotBlank() } ?: return null
        val claims = claimsOf(accessToken)
        val userId = claims.string("usr").ifBlank { claims.string("sub") }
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
        val profileId = preferredId ?: profile?.string("id").orEmpty()
        val profileJson = profile?.toString()
            ?: buildJsonObject {
                put("id", profileId)
                put("type", "student")
            }.toString()
        return SessionAuth(
            token = accessToken,
            userId = userId,
            profileId = profileId,
            profileJson = profileJson
        )
    }

    private suspend fun refreshOnce(
        jar: MutableMap<String, String>,
        referer: String
    ): RefreshResult? {
        val refreshHeaders = buildMap {
            put("User-Agent", UA)
            put("Accept", "application/json;charset=UTF-8")
            put("Content-Type", "application/json")
            put("X-Mes-Subsystem", "testw")
            put("Origin", BASE)
            put("Referer", referer)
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

    private fun persistCookies(jar: Map<String, String>) {
        if (jar.isNotEmpty()) {
            sessionManager.authCookies = meshJson.encodeToString(jar)
        }
    }

    private fun headers(
        auth: SessionAuth,
        referer: String,
        jar: Map<String, String>
    ): Map<String, String> = buildMap {
        put("User-Agent", UA)
        put("Accept", "application/json;charset=UTF-8")
        put("Content-Type", "application/json")
        put("User-Id", auth.userId)
        put("Profile-Id", auth.profileId)
        put("Profile", auth.profileJson)
        put("Authorization", "Bearer ${auth.token}")
        put("X-Mes-Subsystem", "testw")
        put("Origin", BASE)
        put("Referer", referer)
        if (jar.isNotEmpty()) put("Cookie", CdzCookieJar.header(jar))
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

    internal fun parseResult(response: CdzAttemptResultResponse): CdzResultData {
        val info = response.attemptInfo?.let(::toInfoView)
        val taskDtos = response.results.orEmpty()
            .flatMapIndexed { groupIndex, group ->
                group.tasks.orEmpty().mapIndexedNotNull { taskIndex, task ->
                    if ((task.id ?: 0L) <= 0L) {
                        null
                    } else {
                        IndexedCdzTask(
                            groupOrder = group.groupNum ?: groupIndex,
                            groupIndex = groupIndex,
                            taskIndex = taskIndex,
                            task = task
                        )
                    }
                }
            }
            .sortedWith(
                compareBy(
                    { it.groupOrder },
                    { it.groupIndex },
                    { it.task.taskOrder ?: it.taskIndex },
                    { it.taskIndex }
                )
            )
            .map { it.task }

        val tasks = taskDtos.mapIndexed { index, task -> toTaskView(index + 1, task) }
        return CdzResultData(info = info, tasks = tasks)
    }

    private data class IndexedCdzTask(
        val groupOrder: Int,
        val groupIndex: Int,
        val taskIndex: Int,
        val task: CdzResultTaskDto
    )

    private fun toInfoView(info: CdzAttemptInfoDto): CdzAttemptInfoView =
        CdzAttemptInfoView(
            scoreText = formatScore(info.gotScore, info.maxScore),
            durationText = formatDuration(info.timeDuration),
            completedAt = info.completeAttempt
                ?.trim()
                ?.take(19)
                ?.replace('T', ' ')
                ?.takeIf { it.isNotBlank() },
            attemptNum = info.attemptNum?.takeIf { it > 0 },
            amountCorrect = info.amountCorrect,
            amountPartiallyCorrect = info.amountPartiallyCorrect,
            amountWrong = info.amountWrong,
            amountMissed = info.amountMissed,
            amountWaiting = info.amountWaiting
        )

    private fun toTaskView(number: Int, task: CdzResultTaskDto): CdzResultTaskView {
        val question = (task.questionElements as? JsonArray) ?: JsonArray(emptyList())
        val answer = (task.answer as? JsonObject) ?: JsonObject(emptyMap())
        val userAnswer = task.userAnswer as? JsonObject
        val feedback = task.feedback as? JsonObject
        val status = feedback?.string("correctness")?.takeIf { it.isNotBlank() }
            ?: task.status?.trim()?.takeIf { it.isNotBlank() }
        val awaitingReview = status.equals("AWAIT_FOR_REVIEW", ignoreCase = true) ||
            task.status.equals("AWAIT_FOR_REVIEW", ignoreCase = true)
        return CdzResultTaskView(
            number = number,
            status = status,
            scoreText = formatScore(task.score, task.maxScore),
            awaitingReview = awaitingReview,
            question = question,
            answer = answer,
            userAnswer = userAnswer,
            feedback = feedback,
            feedbackText = feedbackText(feedback)
        )
    }

    private fun feedbackText(feedback: JsonObject?): String {
        if (feedback == null) return ""
        val statuses = setOf("CORRECT", "INCORRECT", "PARTIALLY_CORRECT", "AWAIT_FOR_REVIEW")
        return listOf("comment", "teacher_comment", "feedback", "message", "description", "text")
            .mapNotNull { key -> feedback.string(key).takeIf { it.isNotBlank() } }
            .filterNot { it.uppercase() in statuses }
            .distinctBy { it.lowercase() }
            .joinToString("\n")
    }

    private fun formatScore(score: Double?, maxScore: Double?): String? {
        val got = score?.takeIf { it >= 0.0 } ?: return null
        val max = maxScore?.takeIf { it >= 0.0 }
        return if (max != null) {
            "${formatNumber(got)}/${formatNumber(max)}"
        } else {
            formatNumber(got)
        }
    }

    private fun formatNumber(value: Double): String {
        if (value % 1.0 == 0.0) return value.toInt().toString()
        val tenths = round(value * 10.0).toLong()
        val whole = tenths / 10L
        val frac = abs(tenths % 10L)
        return "$whole.$frac"
    }

    private fun formatDuration(millis: Long?): String? {
        val totalSeconds = ((millis ?: return null) / 1000L).coerceAtLeast(0L)
        if (totalSeconds <= 0L) return null
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val mm = minutes.toString().padStart(2, '0')
        val ss = seconds.toString().padStart(2, '0')
        return if (hours > 0L) {
            "$hours:$mm:$ss"
        } else {
            "$minutes:$ss"
        }
    }

    private fun JsonObject.string(key: String): String {
        val value = this[key] ?: return ""
        if (value is JsonNull) return ""
        return (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
    }

    private fun looksLikeJwt(value: String): Boolean =
        value.count { it == '.' } == 2 && value.length > 40

    private companion object {
        const val BASE = "https://uchebnik.mos.ru"
        const val UA = "Mozilla/5.0 (X11; Linux x86_64; rv:160.0) Gecko/20100101 Firefox/160.0"
    }
}
