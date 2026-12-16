package ru.mesh.expressive.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import ru.mesh.expressive.data.model.LessonMaterialItem

class HomeworkMaterialsParserTest {

    @Test
    fun isDigitalTestMaterialClassifiesHomeworkTestsAsCdzButExcludesLessonMaterials() {
        assertTrue(
            isDigitalTestMaterial(
                isHomeworkMaterial = true,
                selectedMode = "learn",
                type = "test_specification",
                typeName = "Кратковременный тест",
                actionName = "Изучить",
                title = "Алгебра 8 класс"
            )
        )
        assertTrue(
            isDigitalTestMaterial(
                isHomeworkMaterial = true,
                selectedMode = "execute",
                type = "test_specification",
                typeName = "ЕГЭ",
                actionName = "Пройти",
                title = "Практикум ЕГЭ-2023"
            )
        )
        assertFalse(
            isDigitalTestMaterial(
                isHomeworkMaterial = false,
                selectedMode = "learn",
                type = "test_specification",
                typeName = "Тест",
                actionName = "Пройти",
                title = "Gerund or Infinitive"
            )
        )
        assertFalse(
            isDigitalTestMaterial(
                isHomeworkMaterial = false,
                selectedMode = "homework_creation",
                type = "lesson_scenario",
                typeName = "Сценарий урока",
                actionName = "Изучить",
                title = "СПО. Расширенный"
            )
        )
        assertFalse(
            isDigitalTestMaterial(
                isHomeworkMaterial = false,
                selectedMode = "learn",
                type = "test_specification",
                typeName = "Тест",
                actionName = "Изучить",
                title = "Вводный тест урока"
            )
        )
    }

    @Test
    fun partitionTestAndFileMaterialsKeepsLessonMaterialsInFilesAndNeverPromotesThemToCdz() {
        val lessonTest = LessonMaterialItem(
            title = "Word Formation. Task 25 - 29",
            typeName = "Тест",
            url = "https://uchebnik.mos.ru/cms/materials/xyz/view",
            isFile = true,
            isLessonMaterial = true
        )
        val cachedGhostInTests = LessonMaterialItem(
            title = "Gerund or Infinitive",
            typeName = "Тест",
            url = "https://uchebnik.mos.ru/cms/materials/abc/view",
            isFile = false,
            isLessonMaterial = true
        )
        val (files, tests) = partitionTestAndFileMaterials(
            files = listOf(lessonTest),
            tests = listOf(cachedGhostInTests)
        )
        assertEquals(2, files.size)
        assertTrue(files.all { it.isFile && it.isLessonMaterial })
        assertTrue(tests.isEmpty())
    }
}
