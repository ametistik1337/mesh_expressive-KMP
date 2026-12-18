package ru.mesh.expressive.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.mesh.expressive.data.local.SessionManager
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalEncodingApi::class, ExperimentalUuidApi::class)
class GosuslugiAuthManager(
    private val sessionManager: SessionManager,
    private val httpClient: HttpClient = createConfiguredHttpClient()
) {
    private data class RedirectAttempt(
        val state: String,
        val codeVerifier: String?,
        val clientSecret: String?,
        val timeMarker: String?,
        val deviceId: String,
        val entToken: String
    )

    companion object {
        private val globalRefreshMutex = Mutex()
        const val CLIENT_ID = "PGU"
        const val REDIRECT_URI = "gosuslugi-school://delegatedauth"
        const val TOKEN_REDIRECT_URI = "https://www.gosuslugi.ru/tut-nichego-net"
        const val SCOPE = "http://esia.gosuslugi.ru/usr_inf?mode=w http://esia.gosuslugi.ru/usr_sec?mode=w"
        const val SIGN_ENDPOINT = "https://www.gosuslugi.ru/auth-provider/mobile/sign"
        const val AUTHORIZE_ENDPOINT = "https://esia.gosuslugi.ru/aas/oauth2/fc"
        const val TOKEN_ENDPOINT = "https://esia.gosuslugi.ru/aas/oauth2/te"
        const val SAVE_TOKEN_ENDPOINT = "https://www.gosuslugi.ru/auth-provider/mobile/saveToken"
        const val CREATE_SESSION_ENDPOINT = "https://www.gosuslugi.ru/auth-provider/mobile/v2/createSession"
        const val USER_AGENT = "mp_gosuslugi_android_school/5.3.0.486"

        private const val VERIFIER_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        private const val VERIFIER_LENGTH = 43
    }

    @Serializable
    private data class SignRequest(
        @SerialName("scope") val scope: String,
        @SerialName("client_id") val clientId: String
    )

    @Serializable
    private data class SignResponse(
        @SerialName("secret") val secret: String,
        @SerialName("time") val time: String,
        @SerialName("stateMarker") val stateMarker: String
    )

    @Serializable
    private data class EntTokenPersistent(
        @SerialName("device_id") val deviceId: String
    )

    @Serializable
    private data class EntTokenPayload(
        @SerialName("persistent") val persistent: EntTokenPersistent,
        @SerialName("rnd_id") val rndId: String,
        @SerialName("app_name") val appName: String = "MP_SCHOOL",
        @SerialName("phone_model") val phoneModel: String,
        @SerialName("os_type") val osType: String,
        @SerialName("os_version") val osVersion: String
    )

    @Serializable
    private data class EsiaTokenResponse(
        @SerialName("access_token") val accessToken: String,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long? = null,
        @SerialName("oid") val oid: String? = null
    )

    @Serializable
    private data class SaveTokensRequest(
        @SerialName("id") val id: String,
        @SerialName("userId") val userId: String,
        @SerialName("name") val name: String,
        @SerialName("expires") val expires: Long,
        @SerialName("accessToken") val accessToken: String,
        @SerialName("type") val type: String,
        @SerialName("refreshToken") val refreshToken: String,
        @SerialName("entToken") val entToken: String
    )

    @Serializable
    private data class CreateSessionRequest(
        @SerialName("userId") val userId: String,
        @SerialName("accessToken") val accessToken: String,
        @SerialName("entToken") val entToken: String,
        @SerialName("id") val id: String,
        @SerialName("name") val name: String,
        @SerialName("type") val type: String
    )

    @Serializable
    private data class EpguSessionResponse(
        @SerialName("sessionId") val sessionId: String? = null,
        @SerialName("accessToken") val accessToken: String? = null
    )

    suspend fun buildAuthUrl(attemptGeneration: Long? = null): Result<String> = withContext(Dispatchers.IO) {
        try {
            val deviceId = withContext(Dispatchers.Main) {
                sessionManager.epguDeviceId?.takeIf { it.isNotBlank() }
                    ?: Uuid.random().toString().also { sessionManager.epguDeviceId = it }
            }

            val entToken = buildEntToken(deviceId)

            try {
                httpClient.get("https://esia.gosuslugi.ru/esia-rs/api/public/v1/trm/ping?deviceId=${urlEncodeUtf8(entToken)}") {
                    header("User-Agent", USER_AGENT)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}

            val signResponse = httpClient.post(SIGN_ENDPOINT) {
                header("User-Agent", USER_AGENT)
                contentType(ContentType.Application.Json)
                setBody(meshJson.encodeToString(SignRequest(scope = SCOPE, clientId = CLIENT_ID)))
            }
            val signBody = signResponse.bodyAsText()
            if (!signResponse.status.isSuccess()) {
                return@withContext Result.failure(
                    IllegalStateException("Ошибка pre-auth sign Госуслуг: HTTP ${signResponse.status.value} $signBody")
                )
            }
            if (signBody.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Пустой ответ pre-auth sign Госуслуг"))
            }
            val signData = meshJson.decodeFromString<SignResponse>(signBody)

            val codeVerifier = generateCodeVerifier()
            val codeChallenge = generateCodeChallenge(codeVerifier)

            val encodedTimestamp = signData.time.replace("+", "%2B").replace(" ", "+")
            val rawScope = "http://esia.gosuslugi.ru/usr_inf?mode=w%20http://esia.gosuslugi.ru/usr_sec?mode=w"
            val encodedRedirect = urlEncodeUtf8(REDIRECT_URI)
            val encodedInstanceId = urlEncodeUtf8(entToken)
            val authUriString = "$AUTHORIZE_ENDPOINT?" +
                "client_id=$CLIENT_ID" +
                "&client_secret=${urlEncodeUtf8(signData.secret)}" +
                "&redirect_uri=$encodedRedirect" +
                "&scope=$rawScope" +
                "&response_type=fat_code" +
                "&state=${urlEncodeUtf8(signData.stateMarker)}" +
                "&timestamp=$encodedTimestamp" +
                "&code_challenge=${urlEncodeUtf8(codeChallenge)}" +
                "&code_challenge_method=S256" +
                "&instanceId=$encodedInstanceId"

            // Serialize attempt persistence with cancellation and reset in the ViewModel.
            withContext(Dispatchers.Main) {
                if (attemptGeneration != null && sessionManager.oauthAttemptGeneration != attemptGeneration) {
                    throw CancellationException("OAuth attempt superseded")
                }
                sessionManager.epguEntToken = entToken
                sessionManager.epguClientSecret = signData.secret
                sessionManager.epguTimeMarker = signData.time
                sessionManager.oauthCodeVerifier = codeVerifier
                sessionManager.oauthState = signData.stateMarker
            }
            Result.success(authUriString)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startAuthFlow(attemptGeneration: Long? = null): Result<Unit> {
        val authUrl = buildAuthUrl(attemptGeneration).getOrElse { return Result.failure(it) }
        ensureDesktopOAuthServer()
        return openBrowserUrl(authUrl)
    }

    suspend fun handleAuthRedirect(
        uriString: String,
        attemptGeneration: Long? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val uri = ParsedUrl.parse(uriString)
            val state = uri.getQueryParameter("state")?.takeIf { it.isNotBlank() }
            val attempt = withContext(Dispatchers.Main) {
                if (attemptGeneration != null && sessionManager.oauthAttemptGeneration != attemptGeneration) {
                    throw CancellationException("OAuth attempt superseded")
                }
                val savedState = sessionManager.oauthState?.takeIf { it.isNotBlank() }
                if (savedState == null || state == null || savedState != state) {
                    null
                } else {
                    val deviceId = sessionManager.epguDeviceId?.takeIf { it.isNotBlank() }
                        ?: Uuid.random().toString().also { sessionManager.epguDeviceId = it }
                    val entToken = sessionManager.epguEntToken?.takeIf { it.isNotBlank() }
                        ?: buildEntToken(deviceId).also { sessionManager.epguEntToken = it }
                    RedirectAttempt(
                        state = savedState,
                        codeVerifier = sessionManager.oauthCodeVerifier,
                        clientSecret = sessionManager.epguClientSecret,
                        timeMarker = sessionManager.epguTimeMarker,
                        deviceId = deviceId,
                        entToken = entToken
                    ).also {
                        sessionManager.oauthState = null
                        sessionManager.oauthCodeVerifier = null
                    }
                }
            }
            if (attempt == null) {
                return@withContext Result.failure(
                    IllegalStateException("Несовпадение параметра state (CSRF защита)")
                )
            }

            val callbackError = uri.getQueryParameter("error")
            if (!callbackError.isNullOrBlank()) {
                val desc = uri.getQueryParameter("error_description")?.takeIf { it.isNotBlank() } ?: callbackError
                return@withContext Result.failure(
                    IllegalStateException("Ошибка ЕСИА: $callbackError ($desc)")
                )
            }

            val fatCode = uri.getQueryParameter("fat_code")?.takeIf { it.isNotBlank() }
                ?: uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Параметр 'fat_code' отсутствует в ссылке возврата")
                )
            val codeVerifier = attempt.codeVerifier?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(IllegalStateException("Параметр code_verifier отсутствует в сессии"))
            val clientSecret = attempt.clientSecret
                ?: return@withContext Result.failure(IllegalStateException("Параметр client_secret отсутствует в сессии"))
            val timeMarker = attempt.timeMarker
                ?: return@withContext Result.failure(IllegalStateException("Параметр timestamp отсутствует в сессии"))
            val deviceId = attempt.deviceId
            val entToken = attempt.entToken

            val vendor = "Android"
            val modelName = getDeviceModelName()

            val tokenResponse = httpClient.submitForm(
                url = TOKEN_ENDPOINT,
                formParameters = parameters {
                    append("client_id", CLIENT_ID)
                    append("client_secret", clientSecret)
                    append("scope", SCOPE)
                    append("state", attempt.state)
                    append("timestamp", timeMarker)
                    append("instanceId", entToken)
                    append("redirect_uri", TOKEN_REDIRECT_URI)
                    append("fat_code", fatCode)
                    append("grant_type", "fat_code")
                    append("token_type", "Bearer")
                    append("terminal_name", modelName)
                    append("terminal_type", vendor)
                    append("code_verifier", codeVerifier)
                }
            ) {
                header("User-Agent", USER_AGENT)
            }

            val tokenJson = tokenResponse.bodyAsText()
            if (!tokenResponse.status.isSuccess()) {
                return@withContext Result.failure(
                    IllegalStateException("Ошибка обмена fat_code ЕСИА: HTTP ${tokenResponse.status.value} $tokenJson")
                )
            }

            val esiaTokens = meshJson.decodeFromString<EsiaTokenResponse>(tokenJson)
            val oid = esiaTokens.oid?.takeIf { it.isNotBlank() }
                ?: extractOidFromJwt(esiaTokens.accessToken)
                ?: ""

            val saveRequestObj = SaveTokensRequest(
                id = deviceId,
                userId = oid,
                name = modelName,
                expires = esiaTokens.expiresIn ?: 3600L,
                accessToken = esiaTokens.accessToken,
                type = vendor,
                refreshToken = esiaTokens.refreshToken ?: "",
                entToken = entToken
            )
            val saveResponse = httpClient.post(SAVE_TOKEN_ENDPOINT) {
                header("User-Agent", USER_AGENT)
                contentType(ContentType.Application.Json)
                setBody(meshJson.encodeToString(saveRequestObj))
            }
            val saveJson = saveResponse.bodyAsText()
            if (!saveResponse.status.isSuccess()) {
                return@withContext Result.failure(
                    IllegalStateException("Ошибка создания сессии Госуслуг (saveToken): HTTP ${saveResponse.status.value} $saveJson")
                )
            }

            val sessionResp = meshJson.decodeFromString<EpguSessionResponse>(saveJson)
            val sessionId = sessionResp.sessionId
                ?: return@withContext Result.failure(IllegalStateException("Сервер не вернул sessionId: $saveJson"))
            val effectiveAccessToken = sessionResp.accessToken?.takeIf { it.isNotBlank() }
                ?: esiaTokens.accessToken

            withContext(Dispatchers.Main) {
                if (attemptGeneration != null && sessionManager.oauthAttemptGeneration != attemptGeneration) {
                    throw CancellationException("OAuth attempt superseded")
                }
                sessionManager.epguUserId = oid
                sessionManager.epguSessionId = sessionId
                sessionManager.epguAccessToken = effectiveAccessToken
                sessionManager.epguRefreshToken = esiaTokens.refreshToken
                sessionManager.epguRefreshState = attempt.state
                sessionManager.authToken = effectiveAccessToken
            }

            Result.success(effectiveAccessToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshSession(forceEsiaRefresh: Boolean = false): Result<String> = withContext(Dispatchers.IO) {
        globalRefreshMutex.withLock {
            try {
                val accessToken = sessionManager.epguAccessToken?.takeIf { it.isNotBlank() }
                    ?: return@withLock Result.failure(IllegalStateException("Отсутствует epguAccessToken для обновления сессии"))
                val userId = sessionManager.epguUserId?.takeIf { it.isNotBlank() }
                    ?: extractOidFromJwt(accessToken)?.also { sessionManager.epguUserId = it }
                    ?: return@withLock Result.failure(IllegalStateException("Отсутствует epguUserId для обновления сессии"))
                val deviceId = sessionManager.epguDeviceId?.takeIf { it.isNotBlank() }
                    ?: Uuid.random().toString().also { sessionManager.epguDeviceId = it }
                val entToken = sessionManager.epguEntToken?.takeIf { it.isNotBlank() }
                    ?: buildEntToken(deviceId).also { sessionManager.epguEntToken = it }

                val refreshToken = sessionManager.epguRefreshToken?.takeIf { it.isNotBlank() }
                val accessExpired = ru.mesh.expressive.data.local.TokenUtils.isJwtExpired(accessToken)
                if ((forceEsiaRefresh || accessExpired) && refreshToken != null) {
                    val refreshed = refreshEsiaAndCreateSession(userId, refreshToken, deviceId, entToken)
                    if (refreshed != null) {
                        return@withLock Result.success(refreshed)
                    }
                }

                val vendor = "Android"
                val reqObj = CreateSessionRequest(
                    userId = userId,
                    accessToken = accessToken,
                    entToken = entToken,
                    id = deviceId,
                    name = getDeviceModelName(),
                    type = vendor
                )
                val response = httpClient.post(CREATE_SESSION_ENDPOINT) {
                    header("User-Agent", USER_AGENT)
                    contentType(ContentType.Application.Json)
                    setBody(meshJson.encodeToString(reqObj))
                }
                val respJson = response.bodyAsText()
                if (response.status.isSuccess()) {
                    val parsed = meshJson.decodeFromString<EpguSessionResponse>(respJson)
                    val newSessionId = parsed.sessionId
                        ?: return@withLock Result.failure(IllegalStateException("Сервер не вернул новый sessionId"))
                    val newAccessToken = parsed.accessToken?.takeIf { it.isNotBlank() } ?: accessToken

                    sessionManager.epguSessionId = newSessionId
                    sessionManager.epguAccessToken = newAccessToken
                    sessionManager.authToken = newAccessToken

                    return@withLock Result.success(newAccessToken)
                }

                val errCode = response.status.value
                if ((errCode == 401 || errCode == 403 || errCode == 400) && refreshToken != null) {
                    val refreshed = refreshEsiaAndCreateSession(userId, refreshToken, deviceId, entToken)
                    if (refreshed != null) {
                        return@withLock Result.success(refreshed)
                    }
                }

                Result.failure(
                    IllegalStateException("Ошибка обновления сессии Госуслуг: HTTP $errCode $respJson")
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private suspend fun refreshEsiaAndCreateSession(
        userId: String,
        refreshToken: String,
        deviceId: String,
        entToken: String
    ): String? {
        return try {
            val clientSecret = sessionManager.epguClientSecret ?: return null
            val timeMarker = sessionManager.epguTimeMarker ?: return null
            val state = sessionManager.epguRefreshState ?: Uuid.random().toString()

            val resp = httpClient.submitForm(
                url = TOKEN_ENDPOINT,
                formParameters = parameters {
                    append("client_id", CLIENT_ID)
                    append("client_secret", clientSecret)
                    append("scope", SCOPE)
                    append("state", state)
                    append("timestamp", timeMarker)
                    append("instanceId", entToken)
                    append("redirect_uri", TOKEN_REDIRECT_URI)
                    append("grant_type", "refresh_token")
                    append("refresh_token", refreshToken)
                    append("token_type", "Bearer")
                }
            ) {
                header("User-Agent", USER_AGENT)
            }
            if (!resp.status.isSuccess()) return null
            val esiaTokens = meshJson.decodeFromString<EsiaTokenResponse>(resp.bodyAsText())
            val saveReq = SaveTokensRequest(
                id = deviceId,
                userId = esiaTokens.oid?.takeIf { it.isNotBlank() } ?: userId,
                name = getDeviceModelName(),
                expires = esiaTokens.expiresIn ?: 3600L,
                accessToken = esiaTokens.accessToken,
                type = "Android",
                refreshToken = esiaTokens.refreshToken ?: refreshToken,
                entToken = entToken
            )
            val saveResp = httpClient.post(SAVE_TOKEN_ENDPOINT) {
                header("User-Agent", USER_AGENT)
                contentType(ContentType.Application.Json)
                setBody(meshJson.encodeToString(saveReq))
            }
            if (!saveResp.status.isSuccess()) return null
            val parsed = meshJson.decodeFromString<EpguSessionResponse>(saveResp.bodyAsText())
            val newSessionId = parsed.sessionId ?: return null
            val newAccess = parsed.accessToken?.takeIf { it.isNotBlank() } ?: esiaTokens.accessToken
            sessionManager.epguSessionId = newSessionId
            sessionManager.epguAccessToken = newAccess
            if (!esiaTokens.refreshToken.isNullOrBlank()) {
                sessionManager.epguRefreshToken = esiaTokens.refreshToken
            }
            sessionManager.epguRefreshState = state
            sessionManager.authToken = newAccess
            newAccess
        } catch (_: Exception) {
            null
        }
    }

    private fun extractOidFromJwt(jwt: String): String? {
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return null
            val payloadJson = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
                .decode(parts[1])
                .decodeToString()
            val obj = meshJson.parseToJsonElement(payloadJson).jsonObject
            obj["urn:esia:sbj_id"]?.jsonPrimitive?.content
                ?: obj["sub"]?.jsonPrimitive?.content
        } catch (_: Exception) {
            null
        }
    }

    private fun buildEntToken(deviceId: String): String {
        val payload = EntTokenPayload(
            persistent = EntTokenPersistent(deviceId = deviceId),
            rndId = Uuid.random().toString(),
            phoneModel = getDeviceModelName(),
            osType = getOsTypeName(),
            osVersion = getOsVersionName()
        )
        val json = meshJson.encodeToString(payload)
        return Base64.Default.encode(json.encodeToByteArray())
    }

    private fun generateCodeVerifier(): String {
        val randomBytes = secureRandomBytes(VERIFIER_LENGTH)
        return buildString(VERIFIER_LENGTH) {
            for (b in randomBytes) {
                val idx = (b.toInt() and 0xFF) % VERIFIER_CHARS.length
                append(VERIFIER_CHARS[idx])
            }
        }
    }

    private fun generateCodeChallenge(verifier: String): String {
        val hash = sha256(verifier.encodeToByteArray())
        return Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(hash)
    }
}
