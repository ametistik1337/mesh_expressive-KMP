package ru.mesh.expressive.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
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
import kotlinx.datetime.Clock
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.mesh.expressive.data.local.CookieRefresh
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.local.TokenUtils
import ru.mesh.expressive.util.RegionDiagnosticsLog
import kotlin.concurrent.Volatile
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalEncodingApi::class, ExperimentalUuidApi::class)
class OAuthManager(
    private val sessionManager: SessionManager,
    private val httpClient: HttpClient = createConfiguredHttpClient()
) {
    private val registerMutex = Mutex()

    companion object {
        const val REDIRECT_URI = "dnevnik-mes://oauth2redirect"
        const val REDIRECT_URI_PO = "diary-po://oauth2redirect"
        const val REGION_REDIRECT_URI = "dnevnik-mes://authRegionRedirect"
        const val REGION_OAUTH_REDIRECT_URI = "dnevnik-mes://oauth2redirect-region"
        const val AUTH_ENDPOINT = "https://login.mos.ru/sps/oauth/ae"
        const val TOKEN_ENDPOINT = "https://login.mos.ru/sps/oauth/te"
        const val REGISTER_ENDPOINT = "https://login.mos.ru/sps/oauth/register"
        const val MESH_AUTH_ENDPOINT = "https://school.mos.ru/v3/auth/sudir/auth"
        const val MESH_REFRESH_ENDPOINT = "https://school.mos.ru/v3/token/refresh"
        const val SCOPES = "birthday+contacts+openid+profile+snils+blitz_change_password+blitz_user_rights+blitz_qr_auth"
        const val SCOPES_PO = "openid+profile+snils+birthday+contacts+blitz_qr_auth"
        private const val LEGAL_AUTH_REGISTRATION_PERIOD_MS = 3600L * 1000L
        private const val RECENT_REFRESH_DEDUP_WINDOW_MS = 15_000L

        private val globalRefreshMutex = Mutex()
        @Volatile
        private var lastGlobalRefreshSuccessMs: Long = 0L
        @Volatile
        private var lastGlobalRefreshedToken: String? = null

        private val MESH_REFRESH_TERMINAL_MSGS = setOf(
            "empty_token",
            "verification_failed",
            "bad_issuer",
            "bad_audience",
            "token_expired",
            "token_revoked",
            "user_not_found"
        )

        internal fun resetGlobalRefreshState() {
            lastGlobalRefreshSuccessMs = 0L
            lastGlobalRefreshedToken = null
        }

        internal fun shouldInvalidateMeshRefreshToken(httpCode: Int, responseBody: String): Boolean {
            if (httpCode == 400 || httpCode == 401 || httpCode == 403) return true
            if (httpCode == 404) {
                val msg = runCatching {
                    meshJson.parseToJsonElement(responseBody).jsonObject["msg"]
                        ?.takeIf { it !is JsonNull }
                        ?.jsonPrimitive?.contentOrNull?.trim()
                }.getOrNull()
                return msg != null && msg in MESH_REFRESH_TERMINAL_MSGS
            }
            return false
        }

        internal fun syncAupdCookieIfPresent(sessionManager: SessionManager, newToken: String) {
            val rawCookies = sessionManager.authCookies
            if (rawCookies.isNullOrBlank()) return
            val raw = TokenUtils.normalizeRawToken(newToken)
            if (raw.isBlank()) return
            val jar = CookieRefresh.parseJar(rawCookies).toMutableMap()
            if (jar.isNotEmpty()) {
                jar["aupd_token"] = raw
                sessionManager.authCookies = CookieRefresh.jarToJson(jar)
            }
        }

        internal fun isNetworkFailure(err: Throwable?): Boolean {
            var cur: Throwable? = err
            var depth = 0
            while (cur != null && depth < 8) {
                if (cur is IOException || cur is HttpRequestTimeoutException) return true
                cur = cur.cause
                depth++
            }
            return false
        }

        /**
         * Единая синхронизированная точка обновления сессии для MESH / Колледжа / ФГИС:
         * сначала OAuth (`/v3/token/refresh` -> `mosRefreshToken`), затем при необходимости
         * cookie-refresh (`/v3/auth/sudir/login`) под тем же глобальным lock.
         */
        suspend fun refreshMeshOrCookieSession(
            sessionManager: SessionManager,
            httpClient: HttpClient? = null,
            failedToken: String? = null,
            force: Boolean = false
        ): Result<String> = withContext(Dispatchers.IO) {
            val manager = if (httpClient != null) OAuthManager(sessionManager, httpClient) else OAuthManager(sessionManager)
            val oauthRes = manager.refreshTokens(failedToken = failedToken, force = force)
            if (oauthRes.isSuccess) {
                return@withContext oauthRes
            }
            val oauthErr = oauthRes.exceptionOrNull()
            if (isNetworkFailure(oauthErr)) {
                return@withContext oauthRes
            }
            globalRefreshMutex.withLock {
                val region = sessionManager.getActiveRegion()
                val curRaw = TokenUtils.normalizeRawToken(sessionManager.authToken)
                val failedRaw = TokenUtils.normalizeRawToken(failedToken)
                if (!force && curRaw.length > 20 &&
                    !TokenUtils.isJwtExpired(curRaw) &&
                    failedRaw.isNotEmpty() &&
                    curRaw != failedRaw
                ) {
                    return@withLock Result.success(curRaw)
                }
                val rawCookies = sessionManager.authCookies
                if (region.usesMosRuOAuth &&
                    !rawCookies.isNullOrBlank() &&
                    MeshAntiFraudGuard.canAttemptCookieRefresh()
                ) {
                    val cookieRes = runCatching {
                        val jar = CookieRefresh.parseJar(rawCookies)
                        CookieRefresh.refresh(
                            jar = jar,
                            isCollege = region.isCollege,
                            roleCookie = region.aupdRoleCookie
                        )
                    }.getOrNull()
                    if (cookieRes != null) {
                        val clean = TokenUtils.normalizeRawToken(cookieRes.token)
                        sessionManager.authCookies = CookieRefresh.jarToJson(cookieRes.jar)
                        sessionManager.authToken = clean
                        lastGlobalRefreshSuccessMs = Clock.System.now().toEpochMilliseconds()
                        lastGlobalRefreshedToken = clean
                        return@withLock Result.success(clean)
                    }
                }
                oauthRes
            }
        }

        internal fun isRedirectStateMismatch(
            isRegionalRedirect: Boolean,
            savedState: String?,
            returnedState: String?,
        ): Boolean = if (isRegionalRedirect) {
            savedState.isNullOrBlank() || (!returnedState.isNullOrBlank() && savedState != returnedState)
        } else {
            savedState.isNullOrBlank() || returnedState.isNullOrBlank() || savedState != returnedState
        }

        internal fun buildMosOAuthUrlString(
            isCollege: Boolean,
            clientId: String,
            state: String,
            codeChallenge: String
        ): String {
            val scope = if (isCollege) SCOPES_PO else SCOPES
            val redirectUri = if (isCollege) REDIRECT_URI_PO else REDIRECT_URI
            val rawQuery = buildString {
                append("scope=").append(scope)
                append("&access_type=offline")
                append("&response_type=code")
                append("&state=").append(urlEncodeUtf8(state))
                append("&client_id=").append(urlEncodeUtf8(clientId))
                append("&redirect_uri=").append(urlEncodeUtf8(redirectUri))
                append("&prompt=login")
                append("&code_challenge=").append(urlEncodeUtf8(codeChallenge))
                append("&code_challenge_method=S256")
            }
            return "$AUTH_ENDPOINT?$rawQuery"
        }

        internal fun mapAupdErrorMessage(httpCode: Int, errBody: String): String {
            val errorCode = try {
                val obj = meshJson.parseToJsonElement(errBody).jsonObject
                obj["error"]?.jsonPrimitive?.content?.trim()
            } catch (_: Exception) {
                null
            }
            return when (errorCode) {
                "E1105" -> "Ошибка отсутствия СНИЛС (E1105): проверьте на mos.ru наличие и корректность СНИЛС. Если все данные указаны верно — обратитесь в техподдержку МЭШ."
                "E1112" -> "Учётная запись МЭШ не найдена (E1112): проверьте на mos.ru ФИО, СНИЛС, номер телефона и почту. Если всё верно — обратитесь в техподдержку."
                "E1110" -> "Доступ ограничен (E1110): учётная запись ЕСИА неполная или временно не может быть применена в системе МЭШ."
                else -> {
                    val codeSuffix = if (!errorCode.isNullOrBlank()) "$errorCode, HTTP $httpCode" else "HTTP $httpCode"
                    "МЭШ отклонил авторизацию ($codeSuffix). Попробуйте очистить сессию браузера или вставить ссылку возврата вручную, а также проверьте вход на school.mos.ru."
                }
            }
        }

        private const val INITIAL_ACCESS_TOKEN =
            "ZPw1bweVJlJAGrRzXRTjPpToF53DOWCr2c5hGSUJQZvuE9MtLEOuQXGSFAAmiT5NlAYyzTwUaWbsaXLg7s0Pvg"

        private const val SOFTWARE_STATEMENT =
            "eyJraWQiOiJkZWZhdWx0IiwidHlwIjoiSldUIiwiYmxpdHo6a2luZCI6IlNPRlRfU1RNIiwiYWxnIjoiUlMyNTYifQ.eyJncmFudF90eXBlcyI6WyJhdXRob3JpemF0aW9uX2NvZGUiLCJjbGllbnRfY3JlZGVudGlhbHMiLCJyZWZyZXNoX3Rva2VuIiwidXJuOmlldGY6cGFyYW1zOm9hdXRoOmdyYW50LXR5cGU6dG9rZW4tZXhjaGFuZ2UiXSwic2NvcGUiOiJiaXJ0aGRheSBibGl0el9jaGFuZ2VfcGFzc3dvcmQgYmxpdHpfcXJfYXV0aCBibGl0el91c2VyX3JpZ2h0cyBjb250YWN0cyBvcGVuaWQgcHJvZmlsZSBzbmlscyIsImp0aSI6ImZmZjkwZWQ1LTZiZGQtNDU3OC1hYTMyLTc3YzQ0NTIwY2YzNSIsInNvZnR3YXJlX2lkIjoiZG5ldm5pay1tZXMiLCJzb2Z0d2FyZV92ZXJzaW9uIjoiMyIsInJlc3BvbnNlX3R5cGVzIjpbImNvZGUiXSwiaWF0IjoxNzg1OTI1NTMwLCJpc3MiOiJodHRwczovL2xvZ2luLm1vcy5ydSIsInJlZGlyZWN0X3VyaXMiOlsiZG5ldm5pay1tZXM6LyJdLCJhdWQiOlsiZG5ldm5pay1tZXMiXX0.MdwxLwmvFsGHAYYrq7EVR-uiMy7w3-cVc4UXCi2dU1uQjSFucgvVju4hl_EXlFHKbj6WHn_RRIM9RTku2h7FXhr0SmEv1Dm47oDb3CPhtcipSjPdQ0xKLU1dymM_HTsAYHGtlwIFdUmsPnFE2BOHjQ6HOr6lzLJ0mk7WxRkZDqkYehxhhT2ZV3b9SplggJBP92UId6X1Ad2QpRLATiPEKqViRbd1coEpdD907jYOE0lMwJ8f2S5C2mAsUKdTZrqHR7rnPvm5LTlIN0yBd3d92jkUYmgHBSMwki8YQb7gb736iZv1XZf6eN2CQP1jNDsuQeggUaMx_jws1D7t1qRSJg"

        private const val INITIAL_ACCESS_TOKEN_PO =
            "0WiYJIAXFbFC7_Gf0FQKbP76zcSXiYEn1gZxwyymXUOYiQsk8E3BIlOf2f6tFKtcuh20MZ3Frh6Ik_E7IRNsGA"

        private const val SOFTWARE_STATEMENT_PO =
            "eyJ0eXAiOiJKV1QiLCJibGl0ejpraW5kIjoiU09GVF9TVE0iLCJhbGciOiJSUzI1NiJ9.eyJncmFudF90eXBlcyI6WyJhdXRob3JpemF0aW9uX2NvZGUiLCJjbGllbnRfY3JlZGVudGlhbHMiLCJyZWZyZXNoX3Rva2VuIl0sInNjb3BlIjoiYmlydGhkYXkgYmxpdHpfcXJfYXV0aCBjb250YWN0cyBvcGVuaWQgcHJvZmlsZSBzbmlscyIsImp0aSI6ImFhYTI1ZWU5LTM5YjAtNGExOC1hNGZjLTBlMjU4MjVhZGIwZCIsInNvZnR3YXJlX2lkIjoiZGlhcnktcG8iLCJzb2Z0d2FyZV92ZXJzaW9uIjoiMSIsInJlc3BvbnNlX3R5cGVzIjpbImNvZGUiXSwiaWF0IjoxNzIxMTI4MzU2LCJpc3MiOiJodHRwczovL2xvZ2luLm1vcy5ydSIsInJlZGlyZWN0X3VyaXMiOlsiZGlhcnktcG86LyJdLCJhdWQiOlsiZGlhcnktcG8iXX0.MjSC_9InwsAHJxPTELJyeAtgV0J_iC7JVGlYjjm-6DLokZRokyXR5hq1Bxf_e5RjeePbnYrxXpiqKZoPy0_-u-eolhUndJFakpoUy-rqE6QCia05Z5RLepvpiO2TGkNy8thUtbA0mf_IbFwIdjELbZLWEe5ipjT43TQOlI9Fh4zKBAQKxEP79pFy0Ljzqm67i17bO5QIUPw7aIE5n6D0ZoEHBMxa-nzYpuOE7eS0-rvlQvQ4vhHtSKvFBORW1XsPGCSupjcsKQtz0wMaIY-39ojK_NyqTN6lJs7F3TMQRZJGgTUGlzA9Az2opfsiifwIbS-luO-NEt83UPhwNE1Y1g"
    }

    @Serializable
    private data class RegisterRequest(
        @SerialName("software_id") val softwareId: String,
        @SerialName("device_type") val deviceType: String,
        @SerialName("software_statement") val softwareStatement: String
    )

    @Serializable
    private data class RegisterResponse(
        @SerialName("client_id") val clientId: String,
        @SerialName("client_secret") val clientSecret: String,
        @SerialName("registration_client_uri") val registrationClientUri: String? = null,
        @SerialName("registration_access_token") val registrationAccessToken: String? = null
    )

    @Serializable
    private data class MosTokenResponse(
        @SerialName("access_token") val accessToken: String,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long? = null
    )

    @Serializable
    private data class MeshAuthRequest(
        @SerialName("user_authentication_for_mobile_request") val payload: MeshAuthPayload
    )

    @Serializable
    private data class MeshAuthPayload(
        @SerialName("mos_access_token") val mosAccessToken: String
    )

    private fun parseMeshAuthJson(json: String): Triple<String?, String?, String?> {
        return try {
            val root = meshJson.parseToJsonElement(json).jsonObject
            val nested = root["user_authentication_for_mobile_response"]?.jsonObject
            val target = nested ?: root
            val token = target["mesh_access_token"]?.jsonPrimitive?.contentOrNull
                ?: target["token"]?.jsonPrimitive?.contentOrNull
                ?: target["access_token"]?.jsonPrimitive?.contentOrNull
            val refresh = target["mesh_refresh_token"]?.jsonPrimitive?.contentOrNull
                ?: target["refreshToken"]?.jsonPrimitive?.contentOrNull
                ?: target["refresh_token"]?.jsonPrimitive?.contentOrNull
            val profileId = target["profile_id"]?.jsonPrimitive?.contentOrNull
                ?: root["profile_id"]?.jsonPrimitive?.contentOrNull
            Triple(token, refresh, profileId)
        } catch (_: Exception) {
            Triple(null, null, null)
        }
    }

    private fun clearClientCredentials(isCollege: Boolean) {
        if (isCollege) {
            sessionManager.oauthClientIdPo = null
            sessionManager.oauthClientSecretPo = null
            sessionManager.oauthClientRegisteredAtPo = 0L
            sessionManager.oauthClientDeviceTypePo = null
        } else {
            sessionManager.oauthClientId = null
            sessionManager.oauthClientSecret = null
            sessionManager.oauthClientRegisteredAt = 0L
            sessionManager.oauthClientDeviceType = null
        }
    }

    suspend fun getOrRegisterClient(
        isCollege: Boolean = sessionManager.getActiveRegion().isCollege,
        checkTtl: Boolean = false,
        forceReRegister: Boolean = false
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        registerMutex.withLock {
            val currentDeviceType = getDeviceTypeForOAuth()
            val existingClientId = if (isCollege) sessionManager.oauthClientIdPo else sessionManager.oauthClientId
            val existingClientSecret = if (isCollege) sessionManager.oauthClientSecretPo else sessionManager.oauthClientSecret
            val registeredAt = if (isCollege) sessionManager.oauthClientRegisteredAtPo else sessionManager.oauthClientRegisteredAt
            val registeredDeviceType = if (isCollege) sessionManager.oauthClientDeviceTypePo else sessionManager.oauthClientDeviceType

            val isStaleDeviceType = registeredDeviceType != currentDeviceType
            val now = Clock.System.now().toEpochMilliseconds()
            val isExpiredForFreshLogin = checkTtl &&
                !sessionManager.isLoggedIn &&
                sessionManager.mosRefreshToken.isNullOrBlank() &&
                registeredAt > 0L &&
                (now - registeredAt) >= LEGAL_AUTH_REGISTRATION_PERIOD_MS

            if (!forceReRegister &&
                !existingClientId.isNullOrBlank() &&
                !existingClientSecret.isNullOrBlank() &&
                !(checkTtl && isStaleDeviceType) &&
                !isExpiredForFreshLogin
            ) {
                return@withLock Pair(existingClientId, existingClientSecret)
            }

            val regBody = RegisterRequest(
                softwareId = if (isCollege) "diary-po" else "dnevnik-mes",
                deviceType = currentDeviceType,
                softwareStatement = if (isCollege) SOFTWARE_STATEMENT_PO else SOFTWARE_STATEMENT
            )
            val initToken = if (isCollege) INITIAL_ACCESS_TOKEN_PO else INITIAL_ACCESS_TOKEN

            val response = httpClient.post(REGISTER_ENDPOINT) {
                header("Authorization", "Bearer $initToken")
                contentType(ContentType.Application.Json)
                setBody(meshJson.encodeToString(regBody))
            }
            val respBody = response.bodyAsText()
            if (!response.status.isSuccess()) {
                RegionDiagnosticsLog.log(
                    "OAUTH_REG",
                    "register (po=$isCollege, dev=$currentDeviceType) -> HTTP ${response.status.value} ${respBody.take(160)}"
                )
                throw IllegalStateException("Ошибка регистрации клиента OAuth: HTTP ${response.status.value} $respBody")
            }
            if (respBody.isBlank()) {
                throw IllegalStateException("Пустой ответ от сервера регистрации")
            }
            val parsed = meshJson.decodeFromString<RegisterResponse>(respBody)
            if (isCollege) {
                sessionManager.oauthClientIdPo = parsed.clientId
                sessionManager.oauthClientSecretPo = parsed.clientSecret
                sessionManager.oauthClientRegisteredAtPo = now
                sessionManager.oauthClientDeviceTypePo = currentDeviceType
            } else {
                sessionManager.oauthClientId = parsed.clientId
                sessionManager.oauthClientSecret = parsed.clientSecret
                sessionManager.oauthClientRegisteredAt = now
                sessionManager.oauthClientDeviceType = currentDeviceType
            }
            Pair(parsed.clientId, parsed.clientSecret)
        }
    }

    suspend fun buildAuthUrl(
        useEsia: Boolean = true,
        attemptGeneration: Long? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val region = sessionManager.getActiveRegion()
            val state = Uuid.random().toString()
            val codeVerifier: String?
            val authUrl = if (region.usesMosRuOAuth) {
                val isCollege = region.isCollege
                val (clientId, _) = getOrRegisterClient(isCollege, checkTtl = true)
                codeVerifier = generateCodeVerifier()
                val codeChallenge = generateCodeChallenge(codeVerifier)

                buildMosOAuthUrlString(
                    isCollege = isCollege,
                    clientId = clientId,
                    state = state,
                    codeChallenge = codeChallenge
                )
            } else {
                val authType = if (useEsia) "esia" else "kauth"
                val baseUrl = region.authBaseUrl.trimEnd('/')
                val scheme = region.deeplinkScheme.takeIf { it.isNotBlank() } ?: "dnevnik-mes"
                codeVerifier = null
                val redirectParam = urlEncodeUtf8("$scheme://authRegionRedirect")
                "$baseUrl/v3/auth/$authType/login?redirect_url=$redirectParam&state=${urlEncodeUtf8(state)}"
            }
            // Serialize attempt persistence with cancellation and reset in the ViewModel.
            withContext(Dispatchers.Main) {
                if (attemptGeneration != null && sessionManager.oauthAttemptGeneration != attemptGeneration) {
                    throw CancellationException("OAuth attempt superseded")
                }
                sessionManager.oauthCodeVerifier = codeVerifier
                sessionManager.oauthState = state
            }
            Result.success(authUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RegionDiagnosticsLog.log("OAUTH_URL", "buildAuthUrl failed: ${e::class.simpleName}: ${e.message}")
            Result.failure(e)
        }
    }

    fun ensureDesktopCallbackServer(onCallback: (String) -> Unit = {}): DesktopOAuthServerHandle? =
        ensureDesktopOAuthServer(onCallback)

    fun stopDesktopCallbackServer() {
        stopDesktopOAuthServer()
    }

    suspend fun startAuthFlow(
        useEsia: Boolean = true,
        attemptGeneration: Long? = null
    ): Result<Unit> {
        val authUrl = buildAuthUrl(useEsia, attemptGeneration).getOrElse { return Result.failure(it) }
        ensureDesktopCallbackServer()
        return openBrowserUrl(authUrl)
    }

    suspend fun handleAuthRedirect(
        uriString: String,
        attemptGeneration: Long? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val uri = ParsedUrl.parse(uriString)
            RegionDiagnosticsLog.log("OAUTH", "step=1/3 redirect received: ${uri.scheme}://${uri.host}")
            val region = sessionManager.getActiveRegion()
            val isRegionalRedirect = uri.host == "authRegionRedirect" ||
                uri.host == "oauth2redirect-region" ||
                !region.usesMosRuOAuth
            val state = uri.getQueryParameter("state")?.takeIf { it.isNotBlank() }
            val attempt = withContext(Dispatchers.Main) {
                if (attemptGeneration != null && sessionManager.oauthAttemptGeneration != attemptGeneration) {
                    throw CancellationException("OAuth attempt superseded")
                }
                val savedState = sessionManager.oauthState?.takeIf { it.isNotBlank() }
                if (isRedirectStateMismatch(isRegionalRedirect, savedState, state)) {
                    null
                } else {
                    val codeVerifier = sessionManager.oauthCodeVerifier
                    sessionManager.oauthState = null
                    sessionManager.oauthCodeVerifier = null
                    savedState!! to codeVerifier
                }
            }
            if (attempt == null) {
                RegionDiagnosticsLog.log("OAUTH_REDIRECT", "State mismatch")
                return@withContext Result.failure(IllegalStateException("Несовпадение параметра state (CSRF защита)"))
            }

            val (attemptState, codeVerifier) = attempt

            val callbackError = uri.getQueryParameter("error")
            if (!callbackError.isNullOrBlank()) {
                val description = uri.getQueryParameter("error_description")?.takeIf { it.isNotBlank() }
                return@withContext Result.failure(
                    IllegalStateException("Ошибка авторизации mos.ru: $callbackError${description?.let { " ($it)" }.orEmpty()}")
                )
            }

            val code = uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
                ?: run {
                    RegionDiagnosticsLog.log("OAUTH_REDIRECT", "Missing 'code' param on redirect: ${uri.scheme}://${uri.host}")
                    return@withContext Result.failure(IllegalArgumentException("Параметр 'code' отсутствует в ссылке возврата"))
                }

            if (isRegionalRedirect) {
                val tokenUrl = "${region.apiSchoolUrl.trimEnd('/')}/v3/auth/token" +
                    "?code=${urlEncodeUtf8(code)}&state=${urlEncodeUtf8(attemptState)}"

                val resp = httpClient.get(tokenUrl)
                val respBody = resp.bodyAsText()
                if (!resp.status.isSuccess()) {
                    RegionDiagnosticsLog.log("OAUTH_REGION", "v3/auth/token -> HTTP ${resp.status.value} ${respBody.take(160)}")
                    return@withContext Result.failure(IllegalStateException("Ошибка авторизации региона (${region.shortName}): HTTP ${resp.status.value} $respBody"))
                }

                val (meshToken, meshRefreshToken, meshProfileId) = parseMeshAuthJson(respBody)
                if (meshToken.isNullOrBlank()) {
                    RegionDiagnosticsLog.log("OAUTH_REGION", "v3/auth/token missing token: ${respBody.take(160)}")
                    return@withContext Result.failure(IllegalStateException("Сервер региона не вернул токен: $respBody"))
                }

                withContext(Dispatchers.Main) {
                    if (attemptGeneration != null && sessionManager.oauthAttemptGeneration != attemptGeneration) {
                        throw CancellationException("OAuth attempt superseded")
                    }
                    resetGlobalRefreshState()
                    sessionManager.clearSessionIdentity(clearProfileId = true)
                    sessionManager.mosAccessToken = null
                    sessionManager.mosRefreshToken = null
                    sessionManager.meshRefreshToken = meshRefreshToken?.takeIf { it.isNotBlank() }
                    sessionManager.authToken = meshToken
                    syncAupdCookieIfPresent(sessionManager, meshToken)
                    if (!meshProfileId.isNullOrBlank()) {
                        sessionManager.profileId = meshProfileId
                    }
                }
                return@withContext Result.success(meshToken)
            }

            val effectiveCodeVerifier = codeVerifier
                ?: run {
                    RegionDiagnosticsLog.log("OAUTH_TE", "Missing code_verifier in session")
                    return@withContext Result.failure(IllegalStateException("Параметр code_verifier отсутствует в сессии"))
                }

            val isCollege = uri.scheme == "diary-po" || region.isCollege
            val effectiveRedirectUri = if (isCollege) REDIRECT_URI_PO else REDIRECT_URI

            var mosTokenJson = ""
            var teSuccess = false
            for (attempt in 0..1) {
                val (clientId, clientSecret) = getOrRegisterClient(isCollege, forceReRegister = attempt > 0)
                val basicCredentials = Base64.Default.encode("$clientId:$clientSecret".encodeToByteArray())

                val tokenResponse = httpClient.submitForm(
                    url = TOKEN_ENDPOINT,
                    formParameters = parameters {
                        append("grant_type", "authorization_code")
                        append("code", code)
                        append("redirect_uri", effectiveRedirectUri)
                        append("code_verifier", effectiveCodeVerifier)
                    }
                ) {
                    header("Authorization", "Basic $basicCredentials")
                }

                mosTokenJson = tokenResponse.bodyAsText()
                if (tokenResponse.status.isSuccess()) {
                    teSuccess = true
                    break
                } else {
                    RegionDiagnosticsLog.log(
                        "OAUTH_TE",
                        "oauth/te (po=$isCollege, attempt=$attempt) -> HTTP ${tokenResponse.status.value} ${mosTokenJson.take(160)}"
                    )
                    val isClientRejected = tokenResponse.status.value in listOf(400, 401) && (
                        mosTokenJson.contains("invalid_client", ignoreCase = true) ||
                            mosTokenJson.contains("unauthorized_client", ignoreCase = true)
                        )
                    if (isClientRejected && attempt == 0) {
                        clearClientCredentials(isCollege)
                    } else {
                        return@withContext Result.failure(
                            IllegalStateException("Ошибка обмена кода mos.ru: HTTP ${tokenResponse.status.value} $mosTokenJson")
                        )
                    }
                }
            }

            if (!teSuccess) {
                return@withContext Result.failure(IllegalStateException("Не удалось обменять код mos.ru"))
            }

            val mosTokens = meshJson.decodeFromString<MosTokenResponse>(mosTokenJson)
            RegionDiagnosticsLog.log("OAUTH", "step=2/3 mos.ru token ok, calling $MESH_AUTH_ENDPOINT")

            val meshRequestBody = MeshAuthRequest(
                payload = MeshAuthPayload(mosAccessToken = mosTokens.accessToken)
            )
            val meshResponse = httpClient.post(MESH_AUTH_ENDPOINT) {
                contentType(ContentType.Application.Json)
                setBody(meshJson.encodeToString(meshRequestBody))
            }
            val meshRespJson = meshResponse.bodyAsText()
            if (!meshResponse.status.isSuccess()) {
                RegionDiagnosticsLog.log(
                    "OAUTH_MESH",
                    "v3/auth/sudir/auth (po=$isCollege) -> HTTP ${meshResponse.status.value} ${meshRespJson.take(160)}"
                )
                val friendlyMsg = if (meshResponse.status.value in 400..499) {
                    mapAupdErrorMessage(meshResponse.status.value, meshRespJson)
                } else {
                    "Сервер МЭШ временно недоступен (HTTP ${meshResponse.status.value}). Попробуйте позже."
                }
                return@withContext Result.failure(IllegalStateException(friendlyMsg))
            }

            val (meshToken, meshRefreshToken, meshProfileId) = parseMeshAuthJson(meshRespJson)
            if (meshToken.isNullOrBlank()) {
                RegionDiagnosticsLog.log("OAUTH_MESH", "v3/auth/sudir/auth missing mesh token: ${meshRespJson.take(160)}")
                return@withContext Result.failure(IllegalStateException("Сервер не вернул токен МЭШ: $meshRespJson"))
            }

            withContext(Dispatchers.Main) {
                if (attemptGeneration != null && sessionManager.oauthAttemptGeneration != attemptGeneration) {
                    throw CancellationException("OAuth attempt superseded")
                }
                resetGlobalRefreshState()
                sessionManager.clearSessionIdentity(clearProfileId = true)
                sessionManager.oauthClientScopeIsCollege = isCollege
                sessionManager.mosAccessToken = mosTokens.accessToken
                sessionManager.mosRefreshToken = mosTokens.refreshToken
                sessionManager.meshRefreshToken = meshRefreshToken?.takeIf { it.isNotBlank() }
                sessionManager.authToken = meshToken
                syncAupdCookieIfPresent(sessionManager, meshToken)
                if (!meshProfileId.isNullOrBlank()) {
                    sessionManager.profileId = meshProfileId
                }
            }
            RegionDiagnosticsLog.log(
                "OAUTH_OK",
                "login success (po=$isCollege, ${TokenUtils.describeJwtForDiagnostics(meshToken)})"
            )

            Result.success(meshToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RegionDiagnosticsLog.log("OAUTH_ERR", "handleAuthRedirect failed: ${e::class.simpleName}: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun refreshTokens(
        failedToken: String? = null,
        force: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        globalRefreshMutex.withLock {
            try {
                val currentRaw = TokenUtils.normalizeRawToken(sessionManager.authToken)
                val failedRaw = TokenUtils.normalizeRawToken(failedToken)
                if (!force && currentRaw.length > 20 && !TokenUtils.isJwtExpired(currentRaw)) {
                    val rotatedByPeer = failedRaw.isNotEmpty() && currentRaw != failedRaw
                    val refreshedRecently = lastGlobalRefreshedToken == currentRaw &&
                        (Clock.System.now().toEpochMilliseconds() - lastGlobalRefreshSuccessMs) < RECENT_REFRESH_DEDUP_WINDOW_MS
                    if (rotatedByPeer || refreshedRecently) {
                        return@withLock Result.success(currentRaw)
                    }
                }

                val region = sessionManager.getActiveRegion()
                val refreshUrl = "${region.apiSchoolUrl.trimEnd('/')}/v3/token/refresh"
                var lastNetworkError: Throwable? = null

                val meshRefresh = sessionManager.meshRefreshToken
                if (!meshRefresh.isNullOrBlank()) {
                    try {
                        val response = httpClient.submitForm(
                            url = refreshUrl,
                            formParameters = parameters {
                                append("refresh_token", meshRefresh)
                            }
                        )
                        val body = response.bodyAsText()
                        if (response.status.isSuccess()) {
                            val (parsedToken, parsedRefresh, _) = parseMeshAuthJson(body)
                            if (!parsedToken.isNullOrBlank()) {
                                val clean = TokenUtils.normalizeRawToken(parsedToken)
                                sessionManager.authToken = clean
                                if (!parsedRefresh.isNullOrBlank()) {
                                    sessionManager.meshRefreshToken = parsedRefresh
                                }
                                syncAupdCookieIfPresent(sessionManager, clean)
                                lastGlobalRefreshSuccessMs = Clock.System.now().toEpochMilliseconds()
                                lastGlobalRefreshedToken = clean
                                return@withLock Result.success(clean)
                            }
                        } else {
                            RegionDiagnosticsLog.log(
                                "TOKEN_REFRESH",
                                "v3/token/refresh -> HTTP ${response.status.value} ${body.take(160)}"
                            )
                            if (shouldInvalidateMeshRefreshToken(response.status.value, body)) {
                                sessionManager.meshRefreshToken = null
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (isNetworkFailure(e)) {
                            lastNetworkError = e
                            RegionDiagnosticsLog.log(
                                "TOKEN_REFRESH",
                                "v3/token/refresh IO error: ${e::class.simpleName}: ${e.message}"
                            )
                        } else {
                            throw e
                        }
                    }
                }

                val mosRefresh = sessionManager.mosRefreshToken
                if (region.usesMosRuOAuth && !mosRefresh.isNullOrBlank()) {
                    val clientOrder = listOf(
                        sessionManager.oauthClientScopeIsCollege,
                        !sessionManager.oauthClientScopeIsCollege
                    ).distinct()
                    var clearedByAuthRejection = false
                    for (clientIsCollege in clientOrder) {
                        val (clientId, clientSecret) = getOrRegisterClient(clientIsCollege)
                        val basicCredentials = Base64.Default.encode("$clientId:$clientSecret".encodeToByteArray())

                        val tokenResponse = httpClient.submitForm(
                            url = TOKEN_ENDPOINT,
                            formParameters = parameters {
                                append("grant_type", "refresh_token")
                                append("refresh_token", mosRefresh)
                            }
                        ) {
                            header("Authorization", "Basic $basicCredentials")
                        }

                        var shouldTryOtherClient = false
                        val mosTokenJson = tokenResponse.bodyAsText()
                        if (tokenResponse.status.isSuccess()) {
                            val mosTokens = meshJson.decodeFromString<MosTokenResponse>(mosTokenJson)
                            sessionManager.oauthClientScopeIsCollege = clientIsCollege
                            sessionManager.mosAccessToken = mosTokens.accessToken
                            if (!mosTokens.refreshToken.isNullOrBlank()) {
                                sessionManager.mosRefreshToken = mosTokens.refreshToken
                            }

                            val meshRequestBody = MeshAuthRequest(
                                payload = MeshAuthPayload(mosAccessToken = mosTokens.accessToken)
                            )
                            val meshAuthUrl = "${region.authBaseUrl.ifBlank { "https://school.mos.ru" }.trimEnd('/')}/v3/auth/sudir/auth"
                            val meshResponse = httpClient.post(meshAuthUrl) {
                                contentType(ContentType.Application.Json)
                                setBody(meshJson.encodeToString(meshRequestBody))
                            }
                            val meshRespJson = meshResponse.bodyAsText()
                            if (meshResponse.status.isSuccess()) {
                                val (meshToken, meshRefreshToken, _) = parseMeshAuthJson(meshRespJson)
                                if (!meshToken.isNullOrBlank()) {
                                    val clean = TokenUtils.normalizeRawToken(meshToken)
                                    sessionManager.authToken = clean
                                    if (!meshRefreshToken.isNullOrBlank()) {
                                        sessionManager.meshRefreshToken = meshRefreshToken
                                    }
                                    syncAupdCookieIfPresent(sessionManager, clean)
                                    lastGlobalRefreshSuccessMs = Clock.System.now().toEpochMilliseconds()
                                    lastGlobalRefreshedToken = clean
                                    return@withLock Result.success(clean)
                                }
                            } else {
                                RegionDiagnosticsLog.log(
                                    "TOKEN_REFRESH",
                                    "v3/auth/sudir/auth -> HTTP ${meshResponse.status.value} ${meshRespJson.take(160)}"
                                )
                            }
                        } else {
                            RegionDiagnosticsLog.log(
                                "TOKEN_REFRESH",
                                "oauth/te (po=$clientIsCollege) -> HTTP ${tokenResponse.status.value} ${mosTokenJson.take(160)}"
                            )
                            if (mosTokenJson.contains("invalid_client", ignoreCase = true) ||
                                mosTokenJson.contains("unauthorized_client", ignoreCase = true)
                            ) {
                                if (clientIsCollege) {
                                    sessionManager.oauthClientIdPo = null
                                    sessionManager.oauthClientSecretPo = null
                                } else {
                                    sessionManager.oauthClientId = null
                                    sessionManager.oauthClientSecret = null
                                }
                                shouldTryOtherClient = true
                            } else if (tokenResponse.status.value == 400 && mosTokenJson.contains("invalid_grant", ignoreCase = true)) {
                                shouldTryOtherClient = true
                                clearedByAuthRejection = true
                            } else if (tokenResponse.status.value in listOf(400, 401, 403)) {
                                sessionManager.mosRefreshToken = null
                                clearedByAuthRejection = true
                            }
                        }
                        if (!shouldTryOtherClient) break
                    }
                    if (clearedByAuthRejection) {
                        sessionManager.mosRefreshToken = null
                    }
                }

                if (lastNetworkError != null) {
                    return@withLock Result.failure(lastNetworkError)
                }
                Result.failure(IllegalStateException("Не удалось обновить токен в фоне"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun generateCodeVerifier(): String {
        val bytes = secureRandomBytes(48)
        return Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val hash = sha256(verifier.encodeToByteArray())
        return Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(hash)
    }
}
