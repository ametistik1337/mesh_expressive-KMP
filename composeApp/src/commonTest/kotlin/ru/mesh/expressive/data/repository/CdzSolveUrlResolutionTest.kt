package ru.mesh.expressive.data.repository

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import ru.mesh.expressive.data.remote.ApiResponse
import ru.mesh.expressive.data.remote.meshJson
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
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

    @Test
    fun executeStartAttemptWithFallbackDoesNotMaskFallbackHttp500WithInitial422LinkError() = runBlocking {
        val lrsBody = """{"context":"stale"}"""
        var calls = 0
        var thrown: CdzSolveException? = null
        try {
            CdzSolveClient.executeStartAttemptWithFallback(
                lrsBody = lrsBody,
                allowEmptyFallback = true,
            ) { _, _ ->
                calls++
                if (calls == 1) {
                    ApiResponse(
                        statusCode = 422,
                        errorText = """{"status":422,"message":"Ссылка по которой вы перешли, недействительна"}"""
                    )
                } else {
                    ApiResponse(
                        statusCode = 500,
                        errorText = """{"status":500,"message":"Internal Error"}"""
                    )
                }
            }
        } catch (e: CdzSolveException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertFalse(thrown is CdzInvalidLaunchLinkException)
        assertTrue(thrown!!.message.orEmpty().contains("500"))
    }

    @Test
    fun decodeQueryParamPreservesPlusCharsOnDoubleDecodeAndStripsUrlFragments() {
        val doubleWithPlus = "%257B%2522k%2522%253A%2522a%252Bb%2522%257D"
        assertEquals("{\"k\":\"a+b\"}", CdzSolveClient.decodeQueryParam(doubleWithPlus))

        val url = "https://uchebnik.mos.ru/exam/challenge/10?context=abc.def.ghi#/attempt/start"
        assertEquals("abc.def.ghi", CdzSolveClient.queryParamFromUrl(url, "context"))
    }

    @Test
    fun launcherUrlEndpointAndActivityLaunchTargetExtractionSupportCmsMaterialsRedirect() {
        assertEquals(
            "https://school.mos.ru/api/launcher/v1/url?activity_url=x",
            CdzSolveClient.launcherUrlEndpoint("https://school.mos.ru/api/launcher/v1/launch?activity_url=x")
        )
        assertEquals(
            "https://school.mos.ru/api/launcher/v2/url?activity_url=x",
            CdzSolveClient.launcherUrlEndpoint("https://school.mos.ru/api/launcher/v2/launch?activity_url=x")
        )

        val attrs = CdzSolveClient.extractActivityLaunchAttrs(
            """<div id="activity-launch" data-auth-bearer="tok-1" data-profile-id="15117751" data-skip-auth="true"></div>"""
        )
        assertNotNull(attrs)
        assertEquals("tok-1", attrs!!.authBearer)
        assertEquals("15117751", attrs.profileId)
        assertTrue(attrs.skipAuth)

        val plainCmsTarget = CdzSolveClient.extractLauncherUrlEndpointTarget(
            loc = null,
            body = "https://uchebnik.mos.ru/cms/materials/3f7a8cc9-8b4f-764e-e18f-136c843461ee/launch?actor=%7B%7D&context=jwt",
            currentUrl = "https://school.mos.ru/api/launcher/v1/url"
        )
        assertEquals(
            "https://uchebnik.mos.ru/cms/materials/3f7a8cc9-8b4f-764e-e18f-136c843461ee/launch?actor=%7B%7D&context=jwt",
            plainCmsTarget
        )
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun buildStartAttemptLrsJsonUsesContextMiClaimForMissingActivityIdAndIncludesHomePageInFallbackActor() {
        val header = "eyJ0eXAiOiJKV1QiLCJhbGciOiJIUzI1NiJ9"
        val payloadB64 = Base64.UrlSafe.encode(
            """{"mi":"1d53ff88-c499-3e00-af8b-a80878795a3e","pid":"uuid-1"}""".encodeToByteArray()
        ).trimEnd('=')
        val ctxJwt = "$header.$payloadB64.sig"
        val url = "https://uchebnik.mos.ru/exam/challenge/42?context=$ctxJwt&registration=reg-9"
        val json = CdzSolveClient.buildStartAttemptLrsJson(
            pageUrl = url,
            challenge = "42",
            regionCode = 77,
            fallbackPersonId = 15117751L
        )
        assertNotNull(json)
        assertEquals(
            "https://uchebnik.mos.ru/cms/materials/1d53ff88-c499-3e00-af8b-a80878795a3e/launch",
            json!!["activityIdParam"]?.jsonPrimitive?.contentOrNull
        )
        val actorObj = meshJson.parseToJsonElement(
            json["actorParam"]!!.jsonPrimitive.content
        ).jsonObject
        val account = actorObj["account"]!!.jsonObject
        assertEquals("https://school.mos.ru", account["homePage"]?.jsonPrimitive?.contentOrNull)
        assertEquals("77:15117751", account["name"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun parseFetchLaunchResponseAndBuildStartAttemptLrsJsonHydrateMissingParamsAndRegionHomePage() {
        val fetchJson = """
            {
              "actor": {"objectType":"Agent","account":{"homePage":"https://myschool.mosreg.ru","name":"50:99"}},
              "registration": "reg-from-fetch",
              "context": "ctx-from-fetch"
            }
        """.trimIndent()
        val overrides = CdzSolveClient.parseFetchLaunchResponse(fetchJson)
        assertEquals("reg-from-fetch", overrides["registration"])
        assertEquals("ctx-from-fetch", overrides["context"])

        val built = CdzSolveClient.buildStartAttemptLrsJson(
            pageUrl = "https://uchebnik.mos.ru/exam/challenge/55?activityId=https://uchebnik.mos.ru/cms/materials/abc/launch",
            challenge = "55",
            regionCode = 50,
            fallbackPersonId = 99L,
            homePage = "https://myschool.mosreg.ru",
            overrides = overrides
        )
        assertNotNull(built)
        assertEquals("reg-from-fetch", built!!["registrationParam"]?.jsonPrimitive?.contentOrNull)
        assertEquals("ctx-from-fetch", built["context"]?.jsonPrimitive?.contentOrNull)
        assertFalse(built["contextCorrupted"]!!.jsonPrimitive.boolean)

        val fallbackBuilt = CdzSolveClient.buildStartAttemptLrsJson(
            pageUrl = "https://uchebnik.mos.ru/exam/challenge/55?registration=r1",
            challenge = "55",
            regionCode = 50,
            fallbackPersonId = 99L,
            homePage = "https://myschool.mosreg.ru"
        )
        val fallbackActor = meshJson.parseToJsonElement(
            fallbackBuilt!!["actorParam"]!!.jsonPrimitive.content
        ).jsonObject["account"]!!.jsonObject
        assertEquals("https://myschool.mosreg.ru", fallbackActor["homePage"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun isResolvedNativeTargetIgnoresNestedChallengeInsideUchebnikLauncherActivityId() {
        val intermediateHop1 = "https://uchebnik.mos.ru/launcher/api/v1/launch" +
            "?activityId=https://uchebnik.mos.ru/exam/challenge/157302118" +
            "&activity_url=https%3A%2F%2Fuchebnik.mos.ru%2Fexam%2Fchallenge%2F157302118" +
            "&actor=%7B%7D&context=jwt1&registration=reg1&fetch=https%3A%2F%2Fuchebnik.mos.ru%2Flrs-dhw%2Ftoken%2Ffetch%2Fabc"
        assertTrue(CdzSolveClient.isLauncherUrl(intermediateHop1))
        assertFalse(CdzSolveClient.isResolvedNativeTarget(intermediateHop1))

        val finalHop2 = "https://uchebnik.mos.ru/exam/challenge/157302118" +
            "?activityId=https%3A%2F%2Fuchebnik.mos.ru%2Fexam%2Fchallenge%2F157302118" +
            "&context=jwt1&registration=reg1"
        assertFalse(CdzSolveClient.isLauncherUrl(finalHop2))
        assertTrue(CdzSolveClient.isResolvedNativeTarget(finalHop2))
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun buildStartAttemptLrsJsonPrefersPidGuidFromContextJwtForFallbackActor() {
        val header = "eyJ0eXAiOiJKV1QiLCJhbGciOiJIUzI1NiJ9"
        val payloadB64 = Base64.UrlSafe.encode(
            """{"wt":"1","wti":361114476,"pid":"3473f068-8ec0-47a1-920a-a18e75d6c389","mi":"c03d9650-66b7-5de6-8109-4d880155c864"}""".encodeToByteArray()
        ).trimEnd('=')
        val ctxJwt = "$header.$payloadB64.sig"
        val url = "https://uchebnik.mos.ru/exam/challenge/157302118?context=$ctxJwt&registration=reg-42"
        val built = CdzSolveClient.buildStartAttemptLrsJson(
            pageUrl = url,
            challenge = "157302118",
            regionCode = 77,
            fallbackPersonId = 17486681L
        )
        assertNotNull(built)
        assertFalse(built!!["contextCorrupted"]!!.jsonPrimitive.boolean)
        val actorObj = meshJson.parseToJsonElement(built["actorParam"]!!.jsonPrimitive.content).jsonObject
        assertEquals(
            "77:3473f068-8ec0-47a1-920a-a18e75d6c389",
            actorObj["account"]!!.jsonObject["name"]?.jsonPrimitive?.contentOrNull
        )
    }
}
