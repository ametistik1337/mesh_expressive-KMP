package ru.mesh.expressive.data.repository

import ru.mesh.expressive.data.remote.meshJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LrsMaterialResultsParserTest {

    @Test
    fun parseLrsResultsMapPicksBestAttemptAndMapsStatus() {
        val json = """
            {
              "content": [
                {
                  "context": { "material_id": "mat-1" },
                  "status": 2,
                  "recommended_mark": 2,
                  "recommended_mark_scale": 4
                },
                {
                  "context": { "material_id": "mat-1" },
                  "status": 2,
                  "recommended_mark": 4,
                  "recommended_mark_scale": 4
                },
                {
                  "context": { "material_id": "mat-2" },
                  "status": 1,
                  "recommended_mark": null,
                  "recommended_mark_scale": null
                }
              ],
              "last": true
            }
        """.trimIndent()

        val parsed = parseLrsResultsMap(meshJson.parseToJsonElement(json))
        assertEquals(2, parsed.size)

        val mat1 = parsed["mat-1"]!!
        assertTrue(mat1.isDone)
        assertFalse(mat1.needsReview)
        assertEquals("4/4", mat1.scoreText)

        val mat2 = parsed["mat-2"]!!
        assertFalse(mat2.isDone)
        assertTrue(mat2.needsReview)
        assertEquals(null, mat2.scoreText)
    }

    @Test
    fun parseLrsResultsMapDoesNotOverwriteHigherScoreWithLowerDoneAttempt() {
        val json = """
            {
              "content": [
                {
                  "context": { "material_id": "mat-1" },
                  "status": 3,
                  "recommended_mark": 8,
                  "recommended_mark_scale": 10
                },
                {
                  "context": { "material_id": "mat-1" },
                  "status": 2,
                  "recommended_mark": 0,
                  "recommended_mark_scale": 10
                }
              ],
              "last": true
            }
        """.trimIndent()

        val parsed = parseLrsResultsMap(meshJson.parseToJsonElement(json))
        val mat1 = parsed["mat-1"]!!
        assertFalse(mat1.isDone)
        assertTrue(mat1.needsReview)
        assertEquals("8/10", mat1.scoreText)
    }

    @Test
    fun parseLrsResultsMapFallsBackToScoreAndActivityIdWhenRecommendedMarkIsZeroOrContextIsNull() {
        val json = """
            {
              "content": [
                {
                  "activity_id": "https://uchebnik.mos.ru/cms/materials/11111111-2222-3333-4444-555555555555/launch",
                  "context": null,
                  "status": 2,
                  "recommended_mark": 0,
                  "recommended_mark_scale": 10,
                  "score": 7,
                  "max_score": 10
                }
              ],
              "last": true
            }
        """.trimIndent()

        val parsed = parseLrsResultsMap(meshJson.parseToJsonElement(json))
        val mat = parsed["11111111-2222-3333-4444-555555555555"]!!
        assertTrue(mat.isDone)
        assertEquals("7/10", mat.scoreText)
    }
}
