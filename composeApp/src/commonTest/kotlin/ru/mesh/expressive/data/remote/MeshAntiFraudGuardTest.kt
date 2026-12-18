package ru.mesh.expressive.data.remote

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MeshAntiFraudGuardTest {

    @BeforeTest
    fun setUp() {
        MeshAntiFraudGuard.resetForTests()
    }

    @Test
    fun browserUserAgentIsConsistentMobileAndroidChromeUa() {
        val ua = MeshAntiFraudGuard.browserUserAgent
        assertTrue(ua.contains("Android"))
        assertTrue(ua.contains("Mobile Safari"))
        assertFalse(ua.contains("X11; Linux x86_64"))
        assertFalse(ua.contains("Firefox"))
    }

    @Test
    fun isSuspiciousOrBlockedDetects429AndAntiBotMarkers() {
        assertTrue(MeshAntiFraudGuard.isSuspiciousOrBlocked(429, ""))
        assertTrue(MeshAntiFraudGuard.isSuspiciousOrBlocked(200, "<html>SmartCaptcha check</html>"))
        assertTrue(MeshAntiFraudGuard.isSuspiciousOrBlocked(403, "Обнаружена подозрительная активность"))
        assertTrue(MeshAntiFraudGuard.isSuspiciousOrBlocked(403, "Доступ ограничен"))
        assertFalse(MeshAntiFraudGuard.isSuspiciousOrBlocked(200, """{"ok":true}"""))
        assertFalse(MeshAntiFraudGuard.isSuspiciousOrBlocked(401, """{"error":"expired"}"""))
    }

    @Test
    fun cookieRefreshCooldownEnforces15mSoftAnd60mHardBlocks() {
        val t0 = 1_000_000L
        assertTrue(MeshAntiFraudGuard.canAttemptCookieRefresh(t0))

        MeshAntiFraudGuard.recordCookieRefreshFailure(t0, hardBlock = false)
        assertFalse(MeshAntiFraudGuard.canAttemptCookieRefresh(t0 + 14 * 60_000L))
        assertTrue(MeshAntiFraudGuard.canAttemptCookieRefresh(t0 + 15 * 60_000L))

        MeshAntiFraudGuard.recordCookieRefreshFailure(t0, hardBlock = true)
        assertFalse(MeshAntiFraudGuard.canAttemptCookieRefresh(t0 + 59 * 60_000L))
        assertTrue(MeshAntiFraudGuard.canAttemptCookieRefresh(t0 + 60 * 60_000L))

        MeshAntiFraudGuard.recordCookieRefreshSuccess()
        assertTrue(MeshAntiFraudGuard.canAttemptCookieRefresh(t0 + 1000L))
    }

    @Test
    fun recordRateLimitParsesAndClampsRetryAfterHeader() {
        val t0 = 2_000_000L
        assertEquals(60_000L, MeshAntiFraudGuard.recordRateLimit(null, t0))
        assertTrue(MeshAntiFraudGuard.isRateLimited(t0 + 59_000L))
        assertFalse(MeshAntiFraudGuard.isRateLimited(t0 + 60_000L))

        MeshAntiFraudGuard.resetForTests()
        assertEquals(30_000L, MeshAntiFraudGuard.recordRateLimit("5", t0))
        MeshAntiFraudGuard.resetForTests()
        assertEquals(300_000L, MeshAntiFraudGuard.recordRateLimit("9999", t0))
    }
}
