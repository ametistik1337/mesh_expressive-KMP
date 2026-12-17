package ru.mesh.expressive.data.repository

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import ru.mesh.expressive.data.remote.ApiResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CdzSolveUrlResolutionTest {

    @Test
    fun challengeOfExtractsChallengeIdFromExamWebtestsAndBareChallengePaths() {
        assertEquals("987654", CdzSolveClient.challengeOf("https://uchebnik.mos.ru/exam/challenge/987654?context=abc"))
        assertEquals("12345", CdzSolveClient.challengeOf("https://uchebnik.mos.ru/webtests/exam/challenge/12345"))
        assertEquals("555", CdzSolveClient.challengeOf("https://uchebnik.mos.ru/challenge/555"))
        assertNull(CdzSolveClient.challengeOf("https://uchebnik.mos.ru/cms/materials/uuid-1/launch"))
    }

    @Test
    fun derivePageUrlPreservesExistingQueryOnActivityUrlWithoutDoubleQuestionMark() {
        val launcher = "https://school.mos.ru/api/launcher/v1/launch" +
            "?activity_url=https%3A%2F%2Fuchebnik.mos.ru%2Fexam%2Fchallenge%2F777%3Fcontext%3Dctx1" +
            "&registration=reg2"
        val derived = CdzSolveClient.derivePageUrl(launcher)
        assertEquals(
            "https://uchebnik.mos.ru/exam/challenge/777?context=ctx1&registration=reg2",
            derived
        )
    }

    @Test
    fun cmsMaterialLaunchCandidateConvertsCmsViewUrlToLaunchUrlKeepingQuery() {
        assertEquals(
            "https://uchebnik.mos.ru/cms/materials/3f7a8cc9-8b4f-764e-e18f-136c843461ee/launch?foo=1",
            CdzSolveClient.cmsMaterialLaunchCandidate(
                "https://uchebnik.mos.ru/cms/materials/3f7a8cc9-8b4f-764e-e18f-136c843461ee/view?foo=1"
            )
        )
        assertNull(
            CdzSolveClient.cmsMaterialLaunchCandidate(
                "https://uchebnik.mos.ru/cms/materials/3f7a8cc9-8b4f-764e-e18f-136c843461ee/launch"
            )
        )
    }

    @Test
    fun isResolvableNativeUrlRecognizesLauncherCmsMaterialsAndSpecificationRoutes() {
        assertTrue(CdzSolveClient.isResolvableNativeUrl("https://school.mos.ru/api/launcher/v1/launch?activity_url=https%3A%2F%2Fuchebnik.mos.ru%2Fcms%2Fmaterials%2Fabc%2Flaunch"))
        assertTrue(CdzSolveClient.isResolvableNativeUrl("https://uchebnik.mos.ru/cms/materials/abc-12345678/view"))
        assertTrue(CdzSolveClient.isResolvableNativeUrl("https://uchebnik.mos.ru/webtests/exam/specification/445566"))
        assertFalse(CdzSolveClient.isResolvableNativeUrl("https://school.mos.ru/attachments/files/123.pdf"))
    }

    @Test
    fun extractNativeTargetFromBodyExtractsChallengeFromJsonHtmlAndSpecificationMetadata() {
        val fromJsonChallengeId = CdzSolveClient.extractNativeTargetFromBody(
            """{"challenge_id": 456789}""",
            "https://uchebnik.mos.ru/cms/api/v5/materials/uuid-1"
        )
        assertEquals("https://uchebnik.mos.ru/exam/challenge/456789", fromJsonChallengeId)

        val fromSpecMeta = CdzSolveClient.extractNativeTargetFromBody(
            """{"custom_meta": {"test_specification_id": 889900}}""",
            "https://uchebnik.mos.ru/cms/api/v5/materials/uuid-1"
        )
        assertEquals(
            "https://uchebnik.mos.ru/webtests/exam/rest/secure/challenge/specification/889900/preview?mode=default",
            fromSpecMeta
        )

        val fromHtml = CdzSolveClient.extractNativeTargetFromBody(
            """<script>window.location.href="/exam/challenge/321654?sharing_key=sk"</script>""",
            "https://uchebnik.mos.ru/cms/materials/uuid-1/launch"
        )
        assertEquals("https://uchebnik.mos.ru/exam/challenge/321654?sharing_key=sk", fromHtml)
    }

    @Test
    fun mergeQueryParamsIfMissingAppendsMissingLrsParametersWithoutDuplicatingExistingOnes() {
        val merged = CdzSolveClient.mergeQueryParamsIfMissing(
            targetUrl = "https://uchebnik.mos.ru/exam/challenge/100?context=newCtx",
            sourceUrl = "https://school.mos.ru/api/launcher/v1/launch?activity_url=ignored&context=oldCtx&registration=reg1"
        )
        assertEquals(
            "https://uchebnik.mos.ru/exam/challenge/100?context=newCtx&registration=reg1",
            merged
        )
    }

    @Test
    fun decodeQueryParamHandlesSingleAndDoubleUrlEncodingForActor() {
        val rawDoubleEncoded = "%257B%2522objectType%2522%253A%2522Agent%2522%257D"
        assertEquals("{\"objectType\":\"Agent\"}", CdzSolveClient.decodeQueryParam(rawDoubleEncoded))

        val url = "https://uchebnik.mos.ru/exam/challenge/100?actor=$rawDoubleEncoded&registration=r1"
        assertEquals("{\"objectType\":\"Agent\"}", CdzSolveClient.queryParamFromUrl(url, "actor"))
    }

    @Test
    fun extractNativeTargetFromBodyExtractsCmsLaunchUrlFromLauncherHtml() {
        val html = """
            <div id="activity-launch" data-activity-url="/cms/materials/3f7a8cc9-8b4f-764e-e18f-136c843461ee/launch?context=jwt1"></div>
        """.trimIndent()
        val extracted = CdzSolveClient.extractNativeTargetFromBody(
            html,
            "https://school.mos.ru/api/launcher/v1/launch"
        )
        assertEquals(
            "https://school.mos.ru/cms/materials/3f7a8cc9-8b4f-764e-e18f-136c843461ee/launch?context=jwt1",
            extracted
        )
    }

    @Test
    fun buildStartAttemptLrsJsonUsesCleanExamPathsAndDecodesActor() {
        val url = "https://uchebnik.mos.ru/exam/challenge/42" +
            "?actor=%257B%2522objectType%2522%253A%2522Agent%2522%257D" +
            "&activityId=https%3A%2F%2Fuchebnik.mos.ru%2Fexam%2Fchallenge%2F42" +
            "&registration=reg-1" +
            "&context=ctx-jwt"
        val json = CdzSolveClient.buildStartAttemptLrsJson(
            pageUrl = url,
            challenge = "42",
            regionCode = 77,
            fallbackPersonId = 12345L
        )
        assertNotNull(json)
        assertEquals("{\"objectType\":\"Agent\"}", json["actorParam"]?.jsonPrimitive?.content)
        assertEquals("reg-1", json["registrationParam"]?.jsonPrimitive?.content)
        assertEquals("https://uchebnik.mos.ru/exam/challenge/42/attempt/{attemptId}", json["resultOverviewUrl"]?.jsonPrimitive?.content)
        assertEquals("https://uchebnik.mos.ru/exam/challenge/42/context/{assignmentContextId}/attempt/{attemptId}", json["resultManagementUrl"]?.jsonPrimitive?.content)
        assertEquals("false", json["contextCorrupted"]?.jsonPrimitive?.content)
    }

    @Test
    fun executeStartAttemptWithFallbackFallsBackToEmptyBodyOnHttp422WhenAllowed() = runBlocking {
        val lrsBody = """{"context":"stale"}"""
        val contentTypes = mutableListOf<String?>()

        val result = CdzSolveClient.executeStartAttemptWithFallback(
            lrsBody = lrsBody,
            allowEmptyFallback = true,
        ) { _, contentType ->
            contentTypes += contentType
            if (contentTypes.size == 1) {
                ApiResponse(
                    statusCode = 422,
                    errorText = """{"status":422,"message":"Ссылка по которой вы перешли недействительна"}"""
                )
            } else {
                ApiResponse(
                    statusCode = 200,
                    data = """{"challenge_attempt_id":777}"""
                )
            }
        }

        assertEquals(listOf("application/json", null), contentTypes)
        assertEquals(777L, result["challenge_attempt_id"]?.jsonPrimitive?.longOrNull)
    }

    @Test
    fun executeStartAttemptWithFallbackThrowsCdzInvalidLaunchLinkExceptionBeforeFallbackWhenRefreshable() = runBlocking {
        val lrsBody = """{"context":"stale"}"""
        assertFailsWith<CdzInvalidLaunchLinkException> {
            CdzSolveClient.executeStartAttemptWithFallback(
                lrsBody = lrsBody,
                allowEmptyFallback = false,
            ) { _, _ ->
                ApiResponse(
                    statusCode = 422,
                    errorText = """{"status":422,"message":"Ссылка по которой вы перешли, недействительна"}"""
                )
            }
        }
        Unit
    }
}
