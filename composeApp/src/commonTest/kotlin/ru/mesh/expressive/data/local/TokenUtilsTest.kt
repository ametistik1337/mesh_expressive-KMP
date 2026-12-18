package ru.mesh.expressive.data.local

import kotlinx.datetime.Clock
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class TokenUtilsTest {

    private fun jwt(expSeconds: Long): String {
        val encoder = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val header = encoder.encode("""{"alg":"none"}""".encodeToByteArray())
        val payload = encoder.encode("""{"exp":$expSeconds}""".encodeToByteArray())
        return "$header.$payload.signature"
    }

    @Test
    fun freshJwtFromCookieImportIsAccepted() {
        val token = jwt(Clock.System.now().toEpochMilliseconds() / 1000L + 3600L)
        assertTrue(TokenUtils.isFreshJwt(token))
    }

    @Test
    fun expiredOrOpaqueCookieTokenIsRejected() {
        val expired = jwt(Clock.System.now().toEpochMilliseconds() / 1000L - 3600L)
        assertFalse(TokenUtils.isFreshJwt(expired))
        assertFalse(TokenUtils.isFreshJwt("opaque-token-that-is-not-a-jwt-but-long"))
        assertFalse(TokenUtils.isFreshJwt(null))
    }

    @Test
    fun isJwtExpiredUses180sLeewayMatchingOfficialClient() {
        val nowMs = 1_700_000_000_000L
        val nowSec = nowMs / 1000L
        assertEquals(180_000L, TokenUtils.EXPIRY_LEEWAY_MS)

        val expiringSoon = jwt(nowSec + 120L)
        assertTrue(TokenUtils.isJwtExpired(expiringSoon, nowMillis = nowMs))
        assertFalse(TokenUtils.isJwtExpired(expiringSoon, leewayMs = 0L, nowMillis = nowMs))

        val fresh = jwt(nowSec + 240L)
        assertFalse(TokenUtils.isJwtExpired(fresh, nowMillis = nowMs))
    }

    @Test
    fun normalizeRawTokenStripsBearerCaseInsensitively() {
        assertEquals("abc.def.ghi", TokenUtils.normalizeRawToken("  bearer abc.def.ghi  "))
        assertEquals("abc.def.ghi", TokenUtils.normalizeRawToken("Bearer abc.def.ghi"))
        assertEquals("", TokenUtils.normalizeRawToken(null))
    }
}
