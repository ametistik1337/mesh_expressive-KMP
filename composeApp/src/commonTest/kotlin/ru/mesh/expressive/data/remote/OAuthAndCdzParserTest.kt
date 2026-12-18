package ru.mesh.expressive.data.remote

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OAuthAndCdzParserTest {

    @Test
    fun mosOAuthUrlMatchesRealBundleParametersWithoutEncodedPlusScopes() {
        val url = OAuthManager.buildMosOAuthUrlString(
            isCollege = false,
            clientId = "test-client",
            state = "state-123",
            codeChallenge = "challenge-xyz"
        )
        assertTrue(url.startsWith("${OAuthManager.AUTH_ENDPOINT}?"))
        assertTrue(url.contains("scope=${OAuthManager.SCOPES}"))
        assertFalse(url.contains("%20"))
        assertFalse(url.contains("%2B"))
        assertTrue(url.contains("access_type=offline"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("prompt=login"))
        assertTrue(url.contains("code_challenge=challenge-xyz"))
        assertTrue(url.contains("code_challenge_method=S256"))
    }

    @Test
    fun aupdErrorMapperHandlesDocumentedCodesAndE1107() {
        val snils = OAuthManager.mapAupdErrorMessage(499, """{"error":"E1105"}""")
        assertTrue(snils.contains("E1105"))
        assertTrue(snils.contains("СНИЛС"))

        val notFound = OAuthManager.mapAupdErrorMessage(499, """{"error":"E1112"}""")
        assertTrue(notFound.contains("E1112"))

        val e1107 = OAuthManager.mapAupdErrorMessage(499, """{"error":"E1107"}""")
        assertTrue(e1107.contains("E1107"))
        assertTrue(e1107.contains("499"))
        assertTrue(e1107.contains("вручную") || e1107.contains("встроенном окне"))
    }

    @Test
    fun isRedirectStateMismatchAllowsMissingReturnedStateOnlyForRegionalFgisFlow() {
        assertFalse(
            OAuthManager.isRedirectStateMismatch(
                isRegionalRedirect = true,
                savedState = "uuid-123",
                returnedState = null
            )
        )
        assertFalse(
            OAuthManager.isRedirectStateMismatch(
                isRegionalRedirect = true,
                savedState = "uuid-123",
                returnedState = "uuid-123"
            )
        )
        assertTrue(
            OAuthManager.isRedirectStateMismatch(
                isRegionalRedirect = true,
                savedState = "uuid-123",
                returnedState = "wrong"
            )
        )
        assertTrue(
            OAuthManager.isRedirectStateMismatch(
                isRegionalRedirect = false,
                savedState = "uuid-123",
                returnedState = null
            )
        )
        assertFalse(
            OAuthManager.isRedirectStateMismatch(
                isRegionalRedirect = false,
                savedState = "uuid-123",
                returnedState = "uuid-123"
            )
        )
    }
}
