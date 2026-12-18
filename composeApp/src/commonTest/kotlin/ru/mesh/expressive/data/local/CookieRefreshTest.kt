package ru.mesh.expressive.data.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CookieRefreshTest {
    @Test
    fun parseJarAcceptsJsonObject() {
        val jar = CookieRefresh.parseJar("""{"aupd_token":"token","session-cookie":"abc"}""")
        assertEquals("token", jar["aupd_token"])
        assertEquals("abc", jar["session-cookie"])
    }

    @Test
    fun parseJarAcceptsBrowserExportArray() {
        val jar = CookieRefresh.parseJar(
            """
            [
              {"name":"aupd_token","value":"token","domain":"school.mos.ru"},
              {"name":"session-cookie","value":"abc","domain":"school.mos.ru"}
            ]
            """.trimIndent()
        )
        assertEquals("token", jar["aupd_token"])
        assertEquals("abc", jar["session-cookie"])
    }

    @Test
    fun parseJarAcceptsCookieHeaderAndKeepsValuesContainingEquals() {
        val jar = CookieRefresh.parseJar("aupd_token=abc.def; session-cookie=x=y")
        assertEquals("abc.def", jar["aupd_token"])
        assertEquals("x=y", jar["session-cookie"])
    }

    @Test
    fun jarToJsonRoundTrips() {
        val jar = mapOf("one" to "1", "two" to "2")
        assertEquals(jar, CookieRefresh.parseJar(CookieRefresh.jarToJson(jar)))
    }

    @Test
    fun cookieHeaderUsesCollegeSubsystemAndRoleDefaults() {
        val schoolHeader = CookieRefresh.cookieHeader(mapOf("Ltpatoken2" to "ltpa"), isCollege = false)
        assertTrue(schoolHeader.contains("subsystem_id=2"))
        assertTrue(schoolHeader.contains("aupd_current_role=2:2"))

        val collegeHeader = CookieRefresh.cookieHeader(mapOf("Ltpatoken2" to "ltpa"), isCollege = true)
        assertTrue(collegeHeader.contains("subsystem_id=59"))
        assertTrue(collegeHeader.contains("aupd_current_role=59:32"))
    }

    @Test
    fun hasRefreshableSessionCookiesAcceptsSessionCookiesEvenWithoutAupdToken() {
        assertTrue(CookieRefresh.hasRefreshableSessionCookies(mapOf("Ltpatoken2" to "abc")))
        assertTrue(CookieRefresh.hasRefreshableSessionCookies(mapOf("session-cookie" to "xyz")))
        assertTrue(CookieRefresh.hasRefreshableSessionCookies(mapOf("aupd_token" to "jwt")))
        assertFalse(CookieRefresh.hasRefreshableSessionCookies(emptyMap()))
        assertFalse(CookieRefresh.hasRefreshableSessionCookies(mapOf("other" to "1")))
    }
}
