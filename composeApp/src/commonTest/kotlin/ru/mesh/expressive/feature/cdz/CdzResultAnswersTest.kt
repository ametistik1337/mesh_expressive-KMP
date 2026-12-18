package ru.mesh.expressive.feature.cdz

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import ru.mesh.expressive.data.remote.CdzAttemptResultResponse
import ru.mesh.expressive.data.remote.meshJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CdzResultAnswersTest {

    @Test
    fun textAnswersReturnEveryVisibleStringAndNumberVariant() {
        val answer = buildJsonObject {
            put("string", buildJsonArray { add("10"); add("10.0") })
            put("number", buildJsonArray { add("10") })
        }

        assertEquals(listOf("10", "10.0"), textAnswers(answer))
    }

    @Test
    fun gapAnswersFollowTextPositionsInsteadOfServerOrder() {
        val positions = buildJsonArray {
            add(buildJsonObject { put("position_id", "p1"); put("text_id", "t1"); put("position", 1) })
            add(buildJsonObject { put("position_id", "p2"); put("text_id", "t1"); put("position", 2) })
        }
        val payload = buildJsonObject {
            put(
                "text_input_answer",
                buildJsonArray {
                    add(buildJsonObject {
                        put("position_id", "p2")
                        put("input_strings", buildJsonArray { add("second") })
                    })
                    add(buildJsonObject {
                        put("position_id", "p1")
                        put("input_strings", buildJsonArray { add("first") })
                    })
                }
            )
        }

        val gaps = gapAnswers(payload, positions)

        assertEquals(listOf("first", "second"), gaps.map { it.values.single() })
        assertEquals(listOf(1, 2), gaps.map { it.position })
    }

    @Test
    fun imageGapSelectionMapsPositionIdsToVisibleNumbers() {
        val answer = buildJsonObject {
            put(
                "image_gaps_positions",
                buildJsonArray {
                    add(buildJsonObject { put("position_id", "a") })
                    add(buildJsonObject { put("position_id", "b") })
                    add(buildJsonObject { put("position_id", "c") })
                }
            )
        }
        val positions = imageGapPositions(answer)
        val payload = buildJsonObject {
            put("position_ids", buildJsonArray { add("c"); add("a") })
        }

        assertEquals(listOf(1, 3), imageGapSelection(payload, positions))
    }

    @Test
    fun correctAnswerIsHiddenWhenTheServerHidesIt() {
        val answer = buildJsonObject {}
        val feedback = buildJsonObject {
            put("hideCorrectAnswer", true)
            put("correct_answer", buildJsonObject { put("ids", buildJsonArray { add("a") }) })
        }

        assertNull(visibleCorrectAnswer(answer, feedback))
    }

    @Test
    fun correctAnswerIgnoresEmptyStubsAndReturnsRealPayload() {
        val answer = buildJsonObject {
            put("right_answer", buildJsonObject { put("ids", buildJsonArray { add("a"); add("b") }) })
        }
        val feedback = buildJsonObject {
            put("correct_answer", buildJsonObject { put("ids", buildJsonArray {}) })
        }

        val correct = visibleCorrectAnswer(answer, feedback)

        assertEquals("""{"ids":["a","b"]}""", correct?.toString())
    }

    @Test
    fun correctAnswerCanBeStoredInAnswerRightAnswer() {
        val answer = buildJsonObject {
            put("right_answer", buildJsonObject { put("ids_order", buildJsonArray { add("b"); add("a") }) })
        }

        val correct = visibleCorrectAnswer(answer, null)

        assertTrue(correct != null)
        assertEquals(2, correct.optJSONArray("ids_order")?.size)
    }

    @Test
    fun visibleAnswerAcceptsOptionsIdsAndImagePositions() {
        assertTrue(hasVisibleAnswer(buildJsonObject { put("options_ids", buildJsonArray { add("a") }) }))
        assertTrue(hasVisibleAnswer(buildJsonObject { put("position_ids", buildJsonArray { add("a") }) }))
        assertFalse(hasVisibleAnswer(buildJsonObject { put("ids", buildJsonArray {}) }))
        assertFalse(hasVisibleAnswer(buildJsonObject { put("id", JsonNull) }))
    }

    @Test
    fun unknownAnswerFallbackOnlyExposesTextValues() {
        val payload = buildJsonObject {
            put("@answer_type", "answer/custom")
            put("id", "secret-id")
            put("value", "answer")
            put("nested", buildJsonObject { put("text", "nested answer") })
        }

        assertEquals(listOf("answer", "nested answer"), resultTextValues(payload))
    }

    @Test
    fun cdzAttemptResultDtoDeserializesNullUserAnswerWithoutCrash() {
        val json = """
            {
              "attempt_info": {
                "got_score": 8,
                "max_score": 10
              },
              "results": [
                {
                  "test_group_num": 1,
                  "challenge_tasks": [
                    {
                      "id": 1001,
                      "task_order": 1,
                      "answer": null,
                      "user_answer": null,
                      "answer_feedback": null,
                      "score": 0,
                      "max_score": 1,
                      "status": "WRONG"
                    }
                  ]
                }
              ],
              "groups_context_info": null
            }
        """.trimIndent()

        val dto = meshJson.decodeFromString<CdzAttemptResultResponse>(json)
        val task = dto.results!!.single().tasks!!.single()
        assertEquals(1001L, task.id)
        assertTrue(task.userAnswer == null || task.userAnswer is JsonNull)
        assertNull(task.userAnswer as? JsonObject)
        assertNull(task.answer as? JsonObject)
        assertNull(task.feedback as? JsonObject)
    }
}
