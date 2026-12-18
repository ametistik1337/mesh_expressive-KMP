package ru.mesh.expressive.data.local

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import ru.mesh.expressive.data.remote.CdzAttemptResultResponse
import ru.mesh.expressive.data.remote.meshJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CdzLocalResultCacheTest {

    private val baseTime = 1_700_000_000_000L

    @Test
    fun reconcileUsesCachedResultWhenServerHasNoResultYet() {
        val entry = CdzLocalResultCache.Entry(
            scope = "1",
            materialUuid = "mat-1",
            score = 9,
            maxScore = 10,
            completedAtMs = baseTime,
        )
        val res = CdzLocalResultCache.reconcile(
            cached = entry,
            serverIsDone = false,
            serverNeedsReview = false,
            serverScoreText = null,
            nowMs = baseTime + 5_000L,
        )
        assertTrue(res is CdzLocalResultCache.ReconcileResult.UseCached)
        assertEquals("9/10", res.entry.scoreText)
    }

    @Test
    fun reconcileEvictsCachedResultOnceServerReportsEqualOrHigherScore() {
        val entry = CdzLocalResultCache.Entry(
            scope = "1",
            materialUuid = "mat-1",
            score = 8,
            maxScore = 10,
            completedAtMs = baseTime,
        )
        val equal = CdzLocalResultCache.reconcile(
            cached = entry,
            serverIsDone = true,
            serverNeedsReview = false,
            serverScoreText = "8/10",
            nowMs = baseTime + 5_000L,
        )
        assertTrue(equal is CdzLocalResultCache.ReconcileResult.EvictAndKeepServer)

        val higher = CdzLocalResultCache.reconcile(
            cached = entry,
            serverIsDone = true,
            serverNeedsReview = false,
            serverScoreText = "10/10",
            nowMs = baseTime + 5_000L,
        )
        assertTrue(higher is CdzLocalResultCache.ReconcileResult.EvictAndKeepServer)
    }

    @Test
    fun reconcileKeepsHigherCachedScoreWhileServerStillShowsOlderLowerScore() {
        val entry = CdzLocalResultCache.Entry(
            scope = "1",
            materialUuid = "mat-1",
            score = 9,
            maxScore = 10,
            completedAtMs = baseTime,
        )
        val res = CdzLocalResultCache.reconcile(
            cached = entry,
            serverIsDone = true,
            serverNeedsReview = false,
            serverScoreText = "5/10",
            nowMs = baseTime + 5_000L,
        )
        assertTrue(res is CdzLocalResultCache.ReconcileResult.UseCached)
    }

    @Test
    fun reconcileEvictsExpiredEntryAndScorelessEntryWhenServerReplies() {
        val scoreless = CdzLocalResultCache.Entry(
            scope = "1",
            challengeId = "12345",
            score = -1,
            maxScore = -1,
            completedAtMs = baseTime,
        )
        assertTrue(
            CdzLocalResultCache.reconcile(
                cached = scoreless,
                serverIsDone = false,
                serverNeedsReview = true,
                serverScoreText = null,
                nowMs = baseTime + 5_000L,
            ) is CdzLocalResultCache.ReconcileResult.EvictAndKeepServer
        )
        val expired = scoreless.copy(score = 9, maxScore = 10)
        assertTrue(
            CdzLocalResultCache.reconcile(
                cached = expired,
                serverIsDone = false,
                serverNeedsReview = false,
                serverScoreText = null,
                nowMs = baseTime + CdzLocalResultCache.TTL_MS + 1L,
            ) is CdzLocalResultCache.ReconcileResult.EvictAndKeepServer
        )
    }

    @Test
    fun matchesPrefersMaterialUuidAndChallengeIdWithoutCrossMatchingDistinctTestsInSameHw() {
        val entry = CdzLocalResultCache.Entry(
            scope = "1",
            materialUuid = "mat-a",
            homeworkEntryId = 100L,
            challengeId = "555",
        )
        assertTrue(entry.matches("MAT-A", 999L, null))
        assertTrue(entry.matches(null, null, "555"))
        assertFalse(entry.matches("mat-b", 100L, "666"))
        assertNull(CdzLocalResultCache.parseServerScore("done"))
        assertEquals(7.5, CdzLocalResultCache.parseServerScore("7,5/10")!!, 0.001)
    }

    @Test
    fun cookieJarDetectsSessionIdExternalCaseInsensitivelyAcrossMultipleHeaders() {
        assertTrue(CdzCookieJar.hasSessionCookies(mapOf("session-id-external" to "abc")))
        assertTrue(
            CdzCookieJar.hasSessionCookiesInAny(
                listOf(null, "aupd_token=xyz", "foo=bar; Session-Id-External=ok; path=/")
            )
        )
        assertFalse(CdzCookieJar.hasSessionCookiesInAny(listOf("aupd_token=xyz", "Session-Id-External= ")))
    }

    @Test
    fun cdzAttemptResultResponseDeserializesJsonNullUserAnswerAndFeedbackSafely() {
        val json = """
            {
              "attempt_info": { "got_score": 0, "max_score": 10 },
              "groups_context_info": null,
              "results": [
                {
                  "test_group_num": 0,
                  "challenge_tasks": [
                    {
                      "id": 1,
                      "answer": null,
                      "user_answer": null,
                      "answer_feedback": null,
                      "score": 0,
                      "max_score": 10
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = meshJson.decodeFromString<CdzAttemptResultResponse>(json)
        val task = parsed.results!!.first().tasks!!.first()
        assertTrue(task.userAnswer == null || task.userAnswer is JsonNull)
        assertTrue(task.answer == null || task.answer is JsonNull)
        assertTrue(task.feedback == null || task.feedback is JsonNull)
        assertTrue(parsed.groupsContextInfo == null || parsed.groupsContextInfo is JsonNull)
        assertNull(task.userAnswer as? JsonObject)
    }
}
