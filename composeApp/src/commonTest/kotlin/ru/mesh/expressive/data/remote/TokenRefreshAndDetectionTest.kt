package ru.mesh.expressive.data.remote

import com.russhwolf.settings.Settings
import ru.mesh.expressive.data.local.CookieRefresh
import ru.mesh.expressive.data.local.SessionManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TokenRefreshAndDetectionTest {

    @AfterTest
    fun tearDown() {
        MeshNetworkClient.currentAuthTokenProvider = null
        MeshNetworkClient.synchronousTokenRefresher = null
        MeshNetworkClient.onUnauthorizedListener = null
        MeshNetworkClient.resetAuthState()
        OAuthManager.resetGlobalRefreshState()
    }

    @Test
    fun shouldAttemptTokenRefreshOnResponseTriggersOn401AcrossAuthenticatedEndpoints() {
        assertTrue(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 401,
                path = "/api/family/mobile/v1/attendance",
                hasAuthHeader = true,
                hasSkipUnauthTag = false,
                isAlreadyRetried = false,
                tokenExpiredLocally = false,
                last403RefreshMs = 0L,
                nowMs = 1_000_000L
            )
        )
        assertTrue(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 401,
                path = "/api/ej/core/family/v1/academic_years",
                hasAuthHeader = true,
                hasSkipUnauthTag = false,
                isAlreadyRetried = false,
                tokenExpiredLocally = false,
                last403RefreshMs = 0L,
                nowMs = 1_000_000L
            )
        )
        assertFalse(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 401,
                path = "/v3/token/refresh",
                hasAuthHeader = true,
                hasSkipUnauthTag = false,
                isAlreadyRetried = false,
                tokenExpiredLocally = true,
                last403RefreshMs = 0L,
                nowMs = 1_000_000L
            )
        )
        assertFalse(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 401,
                path = "/api/family/mobile/v1/profile",
                hasAuthHeader = true,
                hasSkipUnauthTag = true,
                isAlreadyRetried = false,
                tokenExpiredLocally = true,
                last403RefreshMs = 0L,
                nowMs = 1_000_000L
            )
        )
        assertFalse(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 401,
                path = "/api/family/mobile/v1/profile",
                hasAuthHeader = true,
                hasSkipUnauthTag = false,
                isAlreadyRetried = true,
                tokenExpiredLocally = true,
                last403RefreshMs = 0L,
                nowMs = 1_000_000L
            )
        )
    }

    @Test
    fun shouldAttemptTokenRefreshOnResponseHandles403CooldownOnMapi() {
        val now = 2_000_000L
        assertTrue(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 403,
                path = "/api/family/mobile/v1/marks",
                hasAuthHeader = true,
                hasSkipUnauthTag = false,
                isAlreadyRetried = false,
                tokenExpiredLocally = false,
                last403RefreshMs = 0L,
                nowMs = now
            )
        )
        assertFalse(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 403,
                path = "/api/family/mobile/v1/marks",
                hasAuthHeader = true,
                hasSkipUnauthTag = false,
                isAlreadyRetried = false,
                tokenExpiredLocally = false,
                last403RefreshMs = now - 60_000L,
                nowMs = now
            )
        )
        assertTrue(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 403,
                path = "/api/profeducation/family/mobile/v1/marks",
                hasAuthHeader = true,
                hasSkipUnauthTag = false,
                isAlreadyRetried = false,
                tokenExpiredLocally = true,
                last403RefreshMs = now - 60_000L,
                nowMs = now
            )
        )
        assertFalse(
            MeshNetworkClient.shouldAttemptTokenRefreshOnResponse(
                statusCode = 403,
                path = "/api/portfolio/v1/student",
                hasAuthHeader = true,
                hasSkipUnauthTag = false,
                isAlreadyRetried = false,
                tokenExpiredLocally = true,
                last403RefreshMs = 0L,
                nowMs = now
            )
        )
    }

    @Test
    fun shouldInvalidateMeshRefreshTokenRecognizesTerminalStatusesAndMessages() {
        assertTrue(OAuthManager.shouldInvalidateMeshRefreshToken(400, "{}"))
        assertTrue(OAuthManager.shouldInvalidateMeshRefreshToken(401, "{}"))
        assertTrue(OAuthManager.shouldInvalidateMeshRefreshToken(403, "{}"))
        assertTrue(OAuthManager.shouldInvalidateMeshRefreshToken(404, """{"msg":"token_revoked"}"""))
        assertTrue(OAuthManager.shouldInvalidateMeshRefreshToken(404, """{"msg":"token_expired"}"""))
        assertFalse(OAuthManager.shouldInvalidateMeshRefreshToken(404, """{"msg":"other_error"}"""))
        assertFalse(OAuthManager.shouldInvalidateMeshRefreshToken(500, """{"msg":"token_revoked"}"""))
    }

    @Test
    fun isRedirectStateMismatchAllowsMissingStateOnlyForRegionalRedirects() {
        assertFalse(OAuthManager.isRedirectStateMismatch(isRegionalRedirect = true, savedState = "s1", returnedState = null))
        assertFalse(OAuthManager.isRedirectStateMismatch(isRegionalRedirect = true, savedState = "s1", returnedState = "s1"))
        assertTrue(OAuthManager.isRedirectStateMismatch(isRegionalRedirect = true, savedState = "s1", returnedState = "s2"))

        assertTrue(OAuthManager.isRedirectStateMismatch(isRegionalRedirect = false, savedState = "s1", returnedState = null))
        assertTrue(OAuthManager.isRedirectStateMismatch(isRegionalRedirect = false, savedState = "s1", returnedState = "s2"))
        assertFalse(OAuthManager.isRedirectStateMismatch(isRegionalRedirect = false, savedState = "s1", returnedState = "s1"))
    }

    @Test
    fun syncAupdCookieIfPresentUpdatesAupdTokenInJar() {
        val session = SessionManager(InMemorySettings())
        session.authCookies = CookieRefresh.jarToJson(mapOf("aupd_token" to "old", "Ltpatoken2" to "ltpa"))

        OAuthManager.syncAupdCookieIfPresent(session, "Bearer new.jwt.token")

        val updated = CookieRefresh.parseJar(session.authCookies)
        assertEquals("new.jwt.token", updated["aupd_token"])
        assertEquals("ltpa", updated["Ltpatoken2"])
    }

    private class InMemorySettings : Settings {
        private val map = mutableMapOf<String, Any>()
        override val keys: Set<String> get() = map.keys
        override val size: Int get() = map.size
        override fun clear() = map.clear()
        override fun remove(key: String) { map.remove(key) }
        override fun hasKey(key: String): Boolean = map.containsKey(key)
        override fun putInt(key: String, value: Int) { map[key] = value }
        override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
        override fun getIntOrNull(key: String): Int? = map[key] as? Int
        override fun putLong(key: String, value: Long) { map[key] = value }
        override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue
        override fun getLongOrNull(key: String): Long? = map[key] as? Long
        override fun putString(key: String, value: String) { map[key] = value }
        override fun getString(key: String, defaultValue: String): String = map[key] as? String ?: defaultValue
        override fun getStringOrNull(key: String): String? = map[key] as? String
        override fun putFloat(key: String, value: Float) { map[key] = value }
        override fun getFloat(key: String, defaultValue: Float): Float = map[key] as? Float ?: defaultValue
        override fun getFloatOrNull(key: String): Float? = map[key] as? Float
        override fun putDouble(key: String, value: Double) { map[key] = value }
        override fun getDouble(key: String, defaultValue: Double): Double = map[key] as? Double ?: defaultValue
        override fun getDoubleOrNull(key: String): Double? = map[key] as? Double
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
        override fun getBooleanOrNull(key: String): Boolean? = map[key] as? Boolean
    }
}
