package ru.mesh.expressive.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.contentType
import kotlin.random.Random
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class CdzRefreshPayload(
    @SerialName("accessTokenEom") val accessTokenEom: String? = null,
    @SerialName("profileId") val profileId: String? = null,
    @SerialName("error_code") val errorCode: String? = null
)

@Serializable
data class CdzAttemptInfoDto(
    @SerialName("got_score") val gotScore: Double? = null,
    @SerialName("max_score") val maxScore: Double? = null,
    @SerialName("time_duration") val timeDuration: Long? = null,
    @SerialName("complete_attempt") val completeAttempt: String? = null,
    @SerialName("attempt_num") val attemptNum: Int? = null,
    @SerialName("amount_correct_answer") val amountCorrect: Int? = null,
    @SerialName("amount_partially_correct_answer") val amountPartiallyCorrect: Int? = null,
    @SerialName("amount_wrong_answer") val amountWrong: Int? = null,
    @SerialName("amount_missed_answer") val amountMissed: Int? = null,
    @SerialName("amount_waiting_review_answer") val amountWaiting: Int? = null
)

@Serializable
data class CdzResultGroupDto(
    @SerialName("test_group_num") val groupNum: Int? = null,
    @SerialName("challenge_tasks") val tasks: List<CdzResultTaskDto>? = null
)

@Serializable
data class CdzResultTaskDto(
    @SerialName("id") val id: Long? = null,
    @SerialName("task_order") val taskOrder: Int? = null,
    @SerialName("question_elements") val questionElements: JsonElement? = null,
    @SerialName("answer") val answer: JsonElement? = null,
    @SerialName("user_answer") val userAnswer: JsonElement? = null,
    @SerialName("answer_feedback") val feedback: JsonElement? = null,
    @SerialName("score") val score: Double? = null,
    @SerialName("max_score") val maxScore: Double? = null,
    @SerialName("status") val status: String? = null
)

@Serializable
data class CdzAttemptResultResponse(
    @SerialName("attempt_info") val attemptInfo: CdzAttemptInfoDto? = null,
    @SerialName("results") val results: List<CdzResultGroupDto>? = null,
    @SerialName("groups_context_info") val groupsContextInfo: JsonElement? = null
)

/**
 * Контур API ЦДЗ (`uchebnik.mos.ru`) на Ktor 3.
 *
 * Запросы выполняются напрямую без logging-интерсептора, чтобы numeric id
 * попыток, токены и cookie не попадали в журнал.
 */
internal class CdzReadApi(
    private val client: HttpClient,
    private val baseUrl: String = "https://uchebnik.mos.ru"
) {
    private val base = baseUrl.trimEnd('/')

    suspend fun refresh(
        headers: Map<String, String>,
        body: String = "null"
    ): ApiResponse<String> = executeRaw(
        method = HttpMethod.Post,
        url = "$base/acl/api/session/v2/refresh",
        headers = headers,
        jsonBody = body
    )

    suspend fun result(
        challenge: String,
        attempt: Long,
        headers: Map<String, String>
    ): ApiResponse<CdzAttemptResultResponse> = executeJson(
        method = HttpMethod.Get,
        url = "$base/webtests/exam/rest/secure/challenge/$challenge/attempt/$attempt/result",
        headers = headers
    )

    suspend fun resultRaw(
        challenge: String,
        attempt: Long,
        headers: Map<String, String>
    ): ApiResponse<String> = executeRaw(
        method = HttpMethod.Get,
        url = "$base/webtests/exam/rest/secure/challenge/$challenge/attempt/$attempt/result",
        headers = headers
    )

    suspend fun material(
        id: String,
        headers: Map<String, String>
    ): ApiResponse<String> = executeRaw(
        method = HttpMethod.Get,
        url = "$base/cms/api/v5/materials/$id",
        headers = headers
    )

    suspend fun challengeInfo(
        challenge: String,
        headers: Map<String, String>
    ): ApiResponse<String> = executeRaw(
        method = HttpMethod.Get,
        url = "$base/webtests/exam/rest/secure/challenge/$challenge/info",
        headers = headers
    )

    suspend fun assignmentsMy(
        challenge: String,
        headers: Map<String, String>
    ): ApiResponse<String> = executeRaw(
        method = HttpMethod.Get,
        url = "$base/webtests/exam/rest/secure/challenge/$challenge/assignments/my",
        headers = headers
    )

    suspend fun assignmentContextResult(
        contextId: Long,
        headers: Map<String, String>
    ): ApiResponse<String> = executeRaw(
        method = HttpMethod.Get,
        url = "$base/webtests/exam/rest/secure/challenge/assignment/context/$contextId/result",
        headers = headers
    )

    suspend fun startAttempt(
        challenge: String,
        headers: Map<String, String>,
        body: String? = null
    ): ApiResponse<String> = executeRaw(
        method = HttpMethod.Post,
        url = "$base/webtests/exam/rest/secure/challenge/$challenge/start-attempt",
        headers = headers,
        jsonBody = body
    )

    suspend fun sendAnswer(
        headers: Map<String, String>,
        requestJson: String
    ): ApiResponse<String> = try {
        val boundary = "----MeshBoundary${Random.nextLong().toULong().toString(16)}"
        val multipartBytes = buildAnswerMultipartBody(boundary, requestJson)
        val resp = client.request("$base/webtests/exam/rest/secure/challenge/task/answer") {
            this.method = HttpMethod.Post
            for ((k, v) in headers) {
                if (!k.equals("Content-Type", ignoreCase = true) &&
                    !k.equals("Content-Length", ignoreCase = true)
                ) {
                    header(k, v)
                }
            }
            setBody(
                ByteArrayContent(
                    bytes = multipartBytes,
                    contentType = ContentType.MultiPart.FormData.withParameter("boundary", boundary)
                )
            )
        }
        val status = resp.status.value
        val respHeaders = resp.headers.entries().associate { it.key to it.value }
        val text = runCatching { resp.bodyAsText() }.getOrDefault("")
        if (status in 200..299) {
            ApiResponse(statusCode = status, data = text, headers = respHeaders)
        } else {
            ApiResponse(statusCode = status, data = null, errorText = text, headers = respHeaders)
        }
    } catch (e: Exception) {
        ApiResponse(statusCode = 0, data = null, errorText = e.message)
    }

    suspend fun completeAttempt(
        challenge: String,
        headers: Map<String, String>,
        body: String
    ): ApiResponse<String> = executeRaw(
        method = HttpMethod.Post,
        url = "$base/webtests/exam/rest/secure/challenge/$challenge/complete_attempt",
        headers = headers,
        jsonBody = body
    )

    private suspend fun executeRaw(
        method: HttpMethod,
        url: String,
        headers: Map<String, String>,
        jsonBody: String? = null
    ): ApiResponse<String> = try {
        val resp = client.request(url) {
            this.method = method
            for ((k, v) in headers) {
                if (!k.equals("Content-Type", ignoreCase = true)) {
                    header(k, v)
                }
            }
            if (jsonBody != null) {
                contentType(ContentType.Application.Json)
                setBody(jsonBody)
            }
        }
        val status = resp.status.value
        val respHeaders = resp.headers.entries().associate { it.key to it.value }
        val text = runCatching { resp.bodyAsText() }.getOrDefault("")
        if (status in 200..299) {
            ApiResponse(statusCode = status, data = text, headers = respHeaders)
        } else {
            ApiResponse(statusCode = status, data = null, errorText = text, headers = respHeaders)
        }
    } catch (e: Exception) {
        ApiResponse(statusCode = 0, data = null, errorText = e.message)
    }

    private suspend inline fun <reified T> executeJson(
        method: HttpMethod,
        url: String,
        headers: Map<String, String>,
        jsonBody: String? = null
    ): ApiResponse<T> = try {
        val resp = client.request(url) {
            this.method = method
            for ((k, v) in headers) {
                if (!k.equals("Content-Type", ignoreCase = true)) {
                    header(k, v)
                }
            }
            if (jsonBody != null) {
                contentType(ContentType.Application.Json)
                setBody(jsonBody)
            }
        }
        val status = resp.status.value
        val respHeaders = resp.headers.entries().associate { it.key to it.value }
        val text = runCatching { resp.bodyAsText() }.getOrDefault("")
        if (status in 200..299) {
            val parsed = if (text.isBlank()) null else meshJson.decodeFromString<T>(text)
            ApiResponse(statusCode = status, data = parsed, headers = respHeaders)
        } else {
            ApiResponse(statusCode = status, data = null, errorText = text, headers = respHeaders)
        }
    } catch (e: Exception) {
        ApiResponse(statusCode = 0, data = null, errorText = e.message)
    }
}

/**
 * Формирует RFC 7578 multipart/form-data тело для сохранения ответа ЦДЗ
 * с явными кавычками `name="request"; filename="blob"`.
 */
internal fun buildAnswerMultipartBody(boundary: String, requestJson: String): ByteArray {
    val prefix = (
        "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"request\"; filename=\"blob\"\r\n" +
            "Content-Type: application/json\r\n" +
            "\r\n"
        ).encodeToByteArray()
    val payload = requestJson.encodeToByteArray()
    val suffix = "\r\n--$boundary--\r\n".encodeToByteArray()
    return ByteArray(prefix.size + payload.size + suffix.size).also { out ->
        prefix.copyInto(out, destinationOffset = 0)
        payload.copyInto(out, destinationOffset = prefix.size)
        suffix.copyInto(out, destinationOffset = prefix.size + payload.size)
    }
}
