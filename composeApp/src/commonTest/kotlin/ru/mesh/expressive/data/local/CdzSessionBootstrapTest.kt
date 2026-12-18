package ru.mesh.expressive.data.local

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CdzSessionBootstrapTest {

    @Test
    fun authorizeUrlUsesRegionalOauthEndpointForMosreg() {
        val url = CdzSessionBootstrap.authorizeUrl(
            state = "abc123",
            schoolBaseUrl = "https://authedu.mosreg.ru",
            rgn = "50",
        )
        assertTrue(url.startsWith("https://authedu.mosreg.ru/v1/oauth/authorize?"))
        assertFalse(url.contains("/v1/oauth/sudir/authorize"))
        assertTrue(url.contains("rgn%3D50"))
    }

    @Test
    fun authorizeUrlKeepsSudirEndpointForMoscow() {
        val url = CdzSessionBootstrap.authorizeUrl(
            state = "abc123",
            schoolBaseUrl = "https://school.mos.ru",
            rgn = "77",
        )
        assertTrue(url.startsWith("https://school.mos.ru/v1/oauth/sudir/authorize?"))
    }

    @Test
    fun authorizeUrlNormalizesMoscowCollege7701ToSudirAndRgn77() {
        val url = CdzSessionBootstrap.authorizeUrl(
            state = "abc123",
            schoolBaseUrl = "https://school.mos.ru",
            rgn = "7701",
        )
        assertTrue(url.startsWith("https://school.mos.ru/v1/oauth/sudir/authorize?"))
        assertTrue(url.contains("rgn%3D77"))
        assertFalse(url.contains("7701"))

        val entry = CdzSessionBootstrap.libraryOAuthEntryUrl(rgn = "7701", role = "2:32")
        assertTrue(entry.contains("rgn=77"))
        assertFalse(entry.contains("7701"))

        val callback = CdzSessionBootstrap.callbackUrl(state = "s", code = "c", rgn = "7701")
        assertTrue(callback.contains("rgn=77"))
        assertFalse(callback.contains("7701"))
    }

    @Test
    fun libraryOAuthEntryUrlEncodesRoleAndRegion() {
        val url = CdzSessionBootstrap.libraryOAuthEntryUrl(rgn = "50", role = "2:1")
        assertTrue(url.startsWith("https://uchebnik.mos.ru/authenticate?"))
        assertTrue(url.contains("rgn=50"))
        assertTrue(url.contains("role=2%3A1"))
        assertTrue(url.contains("backurl=%2Fexam%2F"))
    }

    @Test
    fun callbackUrlTargetsV2ByDefaultAndFallsBackToV1() {
        assertTrue(
            CdzSessionBootstrap.callbackUrl(state = "s", code = "c", rgn = "50")
                .startsWith("https://uchebnik.mos.ru/acl/api/session/v2/callback?")
        )
        assertTrue(
            CdzSessionBootstrap.callbackUrl(state = "s", code = "c", rgn = "50", v2 = false)
                .startsWith("https://uchebnik.mos.ru/acl/api/session/callback?")
        )
    }
}
