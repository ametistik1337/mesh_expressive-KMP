package ru.mesh.expressive.data.repository

import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.decodeURLPart
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.mesh.expressive.core.SoftSkillsPeriods
import ru.mesh.expressive.data.local.CookieJarStore
import ru.mesh.expressive.data.local.CookieRefresh
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.model.*
import ru.mesh.expressive.data.remote.*
import ru.mesh.expressive.util.RegionDiagnosticsLog
import kotlin.concurrent.Volatile

data class AutoCompleteResult(
    val completedCount: Int,
    val totalStarsEarned: Int,
    val message: String
)

internal data class ParsedHomeworkMaterialsAmount(
    val hasDigitalTest: Boolean,
    val refs: List<HomeworkMaterialRef>,
    val totalCount: Int
)

internal fun isExplicitDigitalTest(
    type: String?,
    typeName: String?,
    actionId: Int? = null
): Boolean {
    if (actionId == 1) return true
    val normType = type.orEmpty().trim().lowercase()
    val normTypeName = typeName.orEmpty().trim().lowercase()
    return normType in DIGITAL_TEST_MATERIAL_TYPES ||
        normType.contains("test") ||
        normType.contains("digital_teacher") ||
        normType.contains("smart_task") ||
        normType.contains("partner") ||
        normType.contains("fizikon") ||
        normType.contains("physicon") ||
        normTypeName.contains("тест") ||
        normTypeName.contains("кратковремен") ||
        normTypeName.contains("цдз") ||
        normTypeName.contains("цифровой учитель") ||
        normTypeName.contains("облако знаний") ||
        normTypeName.contains("облака знаний") ||
        normTypeName.contains("физкон")
}

/** «Облако знаний» не поддерживается нативно и всегда открывается в WebView. */
internal fun isCloudKnowledgeMaterial(
    type: String? = null,
    typeName: String? = null,
    title: String? = null,
    url: String? = null,
): Boolean {
    val values = listOf(type, typeName, title, url)
    return values.any { value ->
        val low = value.orEmpty().lowercase()
        low.contains("fizikon") ||
            low.contains("physicon") ||
            low.contains("облако знаний") ||
            low.contains("облака знаний") ||
            low.contains("физкон")
    }
}

internal fun partitionTestAndFileMaterials(
    files: List<LessonMaterialItem>,
    tests: List<LessonMaterialItem>
): Pair<List<LessonMaterialItem>, List<LessonMaterialItem>> {
    val normalizedFiles = mutableListOf<LessonMaterialItem>()
    val normalizedTests = mutableListOf<LessonMaterialItem>()
    tests.forEach { item ->
        if (item.isLessonMaterial) {
            normalizedFiles.add(if (item.isFile) item else item.copy(isFile = true))
        } else {
            normalizedTests.add(if (item.isFile) item.copy(isFile = false) else item)
        }
    }
    files.forEach { item ->
        if (!item.isLessonMaterial && isExplicitDigitalTest(type = null, typeName = item.typeName)) {
            normalizedTests.add(item.copy(isFile = false))
        } else {
            normalizedFiles.add(item)
        }
    }
    val dedupKey: (LessonMaterialItem) -> String = { item ->
        item.materialUuid?.takeIf { it.isNotBlank() }?.let { "uuid_$it" }
            ?: "${item.title.trim().lowercase()}_${item.url?.trim().orEmpty()}"
    }
    val dedupedTests = normalizedTests
        .sortedByDescending { it.homeworkEntryId != null }
        .distinctBy(dedupKey)
    return normalizedFiles.distinctBy(dedupKey) to dedupedTests
}

internal fun isDigitalTestMaterial(
    isHomeworkMaterial: Boolean,
    selectedMode: String?,
    type: String,
    typeName: String,
    actionName: String,
    title: String,
    actionId: Int? = null
): Boolean {
    // Материалы из details.additional_materials (purpose = "for_lesson") относятся к самому уроку,
    // а не к домашнему заданию — официальный клиент не считает их прикреплёнными тестами ЦДЗ.
    if (!isHomeworkMaterial) return false

    val mode = selectedMode.orEmpty().trim().lowercase()
    if (mode == "homework_creation") return false
    if (isExplicitDigitalTest(type, typeName, actionId)) return true

    if (type in LESSON_SCENARIO_MATERIAL_TYPES) return false
    if (actionName.contains("изучить")) return false
    if (mode == "execute") return true

    val hasActionOrTestHint = title.contains("тест") ||
        typeName.contains("тест") ||
        typeName.contains("цифровой учитель") ||
        actionName.contains("пройти") ||
        actionName.contains("выполнить")
    if (hasActionOrTestHint) return true

    if (mode == "learn") return false
    return false
}

internal fun parseHomeworkMaterialsAmount(
    materialsAmount: JsonElement?,
    homeworkEntryStudentId: Long?
): ParsedHomeworkMaterialsAmount {
    if (materialsAmount == null || materialsAmount !is JsonArray) {
        return ParsedHomeworkMaterialsAmount(false, emptyList(), 0)
    }
    var hasDigitalTest = false
    var totalCount = 0
    val refs = mutableListOf<HomeworkMaterialRef>()
    try {
        for (el in materialsAmount.jsonArray) {
            if (el !is JsonObject) {
                totalCount += 1
                continue
            }
            val obj = el.jsonObject
            val mode = obj["selected_mode"]
                ?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
            val uuidsArr = obj["uuids"]
                ?.takeIf { it is JsonArray }?.jsonArray
            val amount = obj["amount"]
                ?.takeIf { it is JsonPrimitive }?.asPrimOrNull()?.intOrNull ?: 0
            val uuids = uuidsArr?.mapNotNull { u ->
                u.takeIf { it !is JsonNull }?.strOrNull()?.trim()?.takeIf { it.isNotBlank() }
            }.orEmpty()

            totalCount += when {
                uuids.isNotEmpty() -> uuids.size
                amount > 0 -> amount
                else -> 1
            }

            if (mode.equals("execute", ignoreCase = true) && (uuids.isNotEmpty() || amount > 0)) {
                hasDigitalTest = true
            }

            val resolvedMode = mode.ifBlank { "learn" }
            uuids.forEach { uuid ->
                refs.add(
                    HomeworkMaterialRef(
                        uuid = uuid,
                        selectedMode = resolvedMode,
                        homeworkEntryStudentId = homeworkEntryStudentId
                    )
                )
            }
        }
    } catch (_: Exception) {}
    return ParsedHomeworkMaterialsAmount(
        hasDigitalTest = hasDigitalTest,
        refs = refs.distinctBy { "${it.uuid}_${it.selectedMode}" },
        totalCount = totalCount
    )
}

internal fun mergeHomeworkLists(
    primaryHwList: List<HomeworkItem>,
    extraHwList: List<HomeworkItem>
): List<HomeworkItem> {
    val merged = linkedMapOf<String, HomeworkItem>()
    val entryIdToKey = mutableMapOf<Long, String>()
    val lessonSubjectToKey = mutableMapOf<Pair<Long, String>, String>()
    val subjectDateDescs = mutableMapOf<Pair<String, String>, MutableSet<String>>()
    val primaryBySubjectDate = mutableMapOf<Pair<String, String>, MutableList<String>>()

    fun normalizeHwText(text: String): String =
        text.trim().replace(Regex("\\s+"), " ").lowercase()

    fun normalizeIsoDate(raw: String): String =
        raw.substringBefore("T").substringBefore(" ").trim()

    fun isCombinedDuplicate(item: HomeworkItem, subjectKey: Pair<String, String>): Boolean {
        val existingDescs = subjectDateDescs[subjectKey] ?: return false
        if (existingDescs.isEmpty()) return false
        val normFull = normalizeHwText(item.description)
        if (normFull.isBlank() || normFull in existingDescs) return true
        val parts = item.description.split(Regex("[;\n\r]+"))
            .map { normalizeHwText(it) }
            .filter { it.isNotBlank() }
        if (parts.size >= 2 && parts.all { part ->
                part in existingDescs || existingDescs.any { ex -> ex.contains(part) || part.contains(ex) }
            }
        ) {
            return true
        }
        val matchedCount = existingDescs.count { ex -> ex.length >= 3 && normFull.contains(ex) }
        if (matchedCount >= 2) {
            var remainder = normFull
            existingDescs.sortedByDescending { it.length }.forEach { ex ->
                if (ex.length >= 3) remainder = remainder.replace(ex, "")
            }
            if (remainder.replace(Regex("[\\s;,.•·\\-]+"), "").isBlank()) {
                return true
            }
        }
        return false
    }

    fun upsertItem(item: HomeworkItem, isPrimary: Boolean) {
        val dateKey = normalizeIsoDate(item.rawTargetDate.ifBlank { item.rawDueDate })
        val subjectNorm = item.subject.trim().lowercase()
        val subjectDateKey = subjectNorm to dateKey
        val entryId = item.homeworkEntryStudentId?.takeIf { it > 0L }
        val lessonKey = item.lessonId?.takeIf { it > 0L }?.let { it to subjectNorm }
        val fallbackKey = "${subjectNorm}_${normalizeHwText(item.description)}_$dateKey"

        if (!isPrimary && entryId == null) {
            val primaryKeys = primaryBySubjectDate[subjectDateKey]
            if (!primaryKeys.isNullOrEmpty()) {
                if (primaryKeys.size == 1) {
                    val pk = primaryKeys.first()
                    val existing = merged[pk]
                    if (existing != null) {
                        merged[pk] = existing.copy(
                            homeworkEntryId = existing.homeworkEntryId ?: item.homeworkEntryId,
                            lessonId = existing.lessonId ?: item.lessonId,
                            hasDigitalTest = existing.hasDigitalTest || item.hasDigitalTest,
                            digitalTestUrl = existing.digitalTestUrl ?: item.digitalTestUrl,
                            materialsCount = maxOf(existing.materialsCount, item.materialsCount),
                            materialRefs = existing.materialRefs?.takeIf { it.isNotEmpty() } ?: item.materialRefs,
                            type = existing.type ?: item.type
                        )
                    }
                }
                return
            }
        }

        val existingKey = (entryId?.let { entryIdToKey[it] })
            ?: (if (entryId == null) lessonKey?.let { lessonSubjectToKey[it] } else null)
            ?: fallbackKey

        val existing = merged[existingKey]
        if (existing == null) {
            if (entryId == null && isCombinedDuplicate(item, subjectDateKey)) {
                return
            }
            merged[existingKey] = item
            if (entryId != null) entryIdToKey[entryId] = existingKey
            if (lessonKey != null && !lessonSubjectToKey.containsKey(lessonKey)) {
                lessonSubjectToKey[lessonKey] = existingKey
            }
            if (isPrimary && dateKey.isNotBlank()) {
                primaryBySubjectDate.getOrPut(subjectDateKey) { mutableListOf() }.add(existingKey)
            }
            val normDesc = normalizeHwText(item.description)
            if (normDesc.isNotBlank()) {
                subjectDateDescs.getOrPut(subjectDateKey) { mutableSetOf() }.add(normDesc)
            }
        } else {
            merged[existingKey] = existing.copy(
                lessonId = existing.lessonId ?: item.lessonId,
                homeworkEntryStudentId = existing.homeworkEntryStudentId ?: item.homeworkEntryStudentId,
                homeworkEntryId = existing.homeworkEntryId ?: item.homeworkEntryId,
                isDone = existing.isDone || item.isDone,
                hasDigitalTest = existing.hasDigitalTest || item.hasDigitalTest,
                digitalTestUrl = existing.digitalTestUrl ?: item.digitalTestUrl,
                materialsCount = maxOf(existing.materialsCount, item.materialsCount),
                materialRefs = existing.materialRefs?.takeIf { it.isNotEmpty() } ?: item.materialRefs,
                type = existing.type ?: item.type
            )
            if (entryId != null) entryIdToKey[entryId] = existingKey
        }
    }

    primaryHwList.forEach { upsertItem(it, isPrimary = true) }
    extraHwList.forEach { upsertItem(it, isPrimary = false) }
    return merged.values.toList()
}

/**
 * Определяет, является ли запись из рейтинга/списка класса текущим пользователем.
 * Сравнивает по gamificationId и profileId; сравнение по ФИО (имя + фамилия) используется
 * только как fallback, когда оба идентификатора отсутствуют.
 */
internal fun isCurrentUserRatingItem(
    item: PersonRatingItem,
    myGamifId: String,
    myProfileId: Long,
    myFirstName: String,
    myLastName: String
): Boolean {
    if (myGamifId.isNotBlank() && item.gamificationId.equals(myGamifId, ignoreCase = true)) {
        return true
    }
    if (myProfileId > 0L && item.profileId == myProfileId) {
        return true
    }
    if (myGamifId.isBlank() && myProfileId <= 0L &&
        myFirstName.isNotBlank() && myLastName.isNotBlank()
    ) {
        return item.firstName.trim().equals(myFirstName.trim(), ignoreCase = true) &&
            item.lastName.trim().equals(myLastName.trim(), ignoreCase = true)
    }
    return false
}

object DemoMockDataProvider {
    val studentProfile = StudentProfile(
        id = "demo_student_1",
        personId = 999001L,
        contingentGuid = "00000000-0000-0000-0000-000000000001",
        classUid = "demo_class_uid_1",
        classUnitId = 10001L,
        classLevelId = 8,
        firstName = "Алексей",
        lastName = "Смирнов",
        middleName = "Иванович",
        className = "8-Б",
        schoolName = "ГБОУ Лицей № 1580",
        gpa = 4.67
    )

    val scheduleToday = listOf(
        LessonScheduleItem(
            id = "demo_1",
            subject = "Алгебра",
            lessonNumber = 1,
            startTime = "08:30",
            endTime = "09:15",
            room = "Каб. 304",
            teacherName = "Иванова Е.А.",
            mark = 5,
            rawMark = "5*",
            isPointCorrected = true,
            hasCorrection = true,
            markWeight = 1.5,
            markControlForm = "Контрольная работа",
            markComment = "Работа пересдана, точка исправлена на отлично",
            homework = "№ 244 (а, б), № 248"
        ),
        LessonScheduleItem(
            id = "demo_2",
            subject = "Физика",
            lessonNumber = 2,
            startTime = "09:30",
            endTime = "10:15",
            room = "Каб. 210",
            teacherName = "Петров С.В.",
            homework = "Параграф 14, вопросы 1-5"
        ),
        LessonScheduleItem(
            id = "demo_3",
            subject = "Русский язык",
            lessonNumber = 3,
            startTime = "10:35",
            endTime = "11:20",
            room = "Каб. 412",
            teacherName = "Смирнова О.Н.",
            mark = 4,
            homework = "Упр. 118 по заданию"
        ),
        LessonScheduleItem(
            id = "demo_4",
            subject = "Литература",
            lessonNumber = 4,
            startTime = "11:40",
            endTime = "12:25",
            room = "Каб. 412",
            teacherName = "Смирнова О.Н.",
            homework = "Читать гл. 3-4"
        ),
        LessonScheduleItem(
            id = "demo_5",
            subject = "История",
            lessonNumber = 5,
            startTime = "12:45",
            endTime = "13:30",
            room = "Каб. 108",
            teacherName = "Ковалев Д.М.",
            mark = 5,
            homework = "Конспект в тетради"
        ),
        LessonScheduleItem(
            id = "demo_pt",
            subject = "Химия",
            lessonNumber = 6,
            startTime = "13:45",
            endTime = "14:30",
            room = "Каб. 302",
            teacherName = "Морозова Т.В.",
            rawMark = "•",
            isPoint = true,
            pointDate = "2026-12-15",
            markControlForm = "Самостоятельная работа",
            homework = "Таблица растворимости"
        )
    )

    val homeworkList = listOf(
        HomeworkItem(
            id = "hw_1",
            subject = "Алгебра",
            description = "№ 244 (а, б), № 248 на стр. 62",
            date = "18 августа",
            dueDate = "19 августа",
            isDone = false
        ),
        HomeworkItem(
            id = "hw_2",
            subject = "Физика",
            description = "Параграф 14, ответить на вопросы в конце",
            date = "18 августа",
            dueDate = "19 августа",
            isDone = true
        )
    )

    val subjectSummaries = listOf(
        SubjectSummary(
            subject = "Алгебра",
            averageMark = 4.80,
            finalMark = "5",
            marks = listOf(
                MarkItem(
                    id = "m1",
                    subject = "Алгебра",
                    value = 5,
                    rawValue = "5*",
                    weight = 1.5,
                    date = "15.08",
                    topic = "Квадратные уравнения",
                    controlFormName = "Контрольная работа",
                    comment = "Работа пересдана, точка закрыта на отлично",
                    isPointCorrected = true,
                    hasCorrection = true
                ),
                MarkItem(id = "m2", subject = "Алгебра", value = 5, weight = 1.5, date = "12.08", topic = "Контрольная работа", isExam = true),
                MarkItem(id = "m3", subject = "Алгебра", value = 4, weight = 1.0, date = "08.08", topic = "Самостоятельная работа"),
                MarkItem(
                    id = "m_pt",
                    subject = "Алгебра",
                    value = 0,
                    rawValue = ".",
                    weight = 1.0,
                    date = "18.08",
                    topic = "Тест по формулам",
                    isPoint = true,
                    pointDate = "2026-12-15"
                )
            ),
            periods = listOf(
                SubjectPeriodInfo(title = "1 четверть", average = 4.80, value = "4.80", fixedValue = "5"),
                SubjectPeriodInfo(title = "2 четверть", average = 4.75, value = "4.75", fixedValue = null)
            ),
            targetMark = 4.60,
            teacher = "Иванова Е.А."
        ),
        SubjectSummary(
            subject = "Физическая культура",
            averageMark = 0.0,
            finalMark = "З",
            marks = listOf(
                MarkItem(id = "m_pe1", subject = "Физическая культура", value = 5, rawValue = "З", weight = 1.0, date = "14.08", topic = "Нормативы ГТО")
            ),
            periods = listOf(
                SubjectPeriodInfo(title = "1 четверть", average = 0.0, value = "", fixedValue = "З"),
                SubjectPeriodInfo(title = "2 четверть", average = 0.0, value = "", fixedValue = null)
            ),
            teacher = "Семенов В.А."
        ),
        SubjectSummary(
            subject = "Изобразительное искусство",
            averageMark = 0.0,
            finalMark = "А",
            marks = listOf(
                MarkItem(id = "m_art1", subject = "Изобразительное искусство", value = 5, rawValue = "А", weight = 1.0, date = "13.08", topic = "Натюрморт акварелью")
            ),
            periods = listOf(
                SubjectPeriodInfo(title = "1 четверть", average = 0.0, value = "", fixedValue = "А"),
                SubjectPeriodInfo(title = "2 четверть", average = 0.0, value = "", fixedValue = null)
            ),
            teacher = "Кузнецова Е.П."
        ),
        SubjectSummary(
            subject = "ОБЖ",
            averageMark = 0.0,
            finalMark = "ОСВ",
            marks = emptyList(),
            periods = listOf(
                SubjectPeriodInfo(title = "1 четверть", average = 0.0, value = "", fixedValue = "ОСВ")
            ),
            teacher = "Громов А.С."
        ),
        SubjectSummary(
            subject = "Физика",
            averageMark = 4.50,
            finalMark = "4",
            marks = listOf(
                MarkItem(id = "m4", subject = "Физика", value = 5, weight = 1.0, date = "14.08", topic = "Законы Ньютона"),
                MarkItem(id = "m5", subject = "Физика", value = 4, weight = 1.0, date = "10.08", topic = "Лабораторная работа")
            ),
            periods = listOf(
                SubjectPeriodInfo(title = "1 четверть", average = 4.50, value = "4.50", fixedValue = "4")
            ),
            targetMark = 4.60,
            teacher = "Петров С.В."
        ),
        SubjectSummary(
            subject = "Русский язык",
            averageMark = 4.70,
            finalMark = "5",
            marks = listOf(
                MarkItem(id = "m6", subject = "Русский язык", value = 5, weight = 1.0, date = "16.08", topic = "Причастный оборот"),
                MarkItem(id = "m7", subject = "Русский язык", value = 4, weight = 1.0, date = "11.08", topic = "Диктант")
            ),
            periods = listOf(
                SubjectPeriodInfo(title = "1 четверть", average = 4.70, value = "4.70", fixedValue = "5")
            ),
            targetMark = 4.60,
            teacher = "Смирнова О.Н."
        )
    )

    val gamificationProfile = GamificationProfile(
        id = 10001L,
        gamificationId = "DEMO1001",
        coinsCount = 50,
        coinsSpent = 120,
        level = 3,
        currentXp = 450,
        nextLevelXp = 1000,
        dailyGiftAvailable = true,
        infiniteStarsOverride = false
    )

    val starLeaders = listOf(
        StarLeaderItem(rank = 1, name = "Алексей Смирнов (Вы)", className = "8-Б", spentStars = 120, gamificationId = "DEMO1001", isCurrentUser = true),
        StarLeaderItem(rank = 2, name = "Дарья В.", className = "8-Б", spentStars = 80, gamificationId = "DEMO1002"),
        StarLeaderItem(rank = 3, name = "Иван К.", className = "8-Б", spentStars = 50, gamificationId = "DEMO1003"),
        StarLeaderItem(rank = 4, name = "Мария П.", className = "8-Б", spentStars = 30, gamificationId = "DEMO1004"),
        StarLeaderItem(rank = 5, name = "Никита С.", className = "8-Б", spentStars = 0, gamificationId = "DEMO1005")
    )

    val classmates = listOf(
        ClassmateItem(profileId = 1L, gamificationId = "DEMO1001", firstName = "Алексей", lastName = "Смирнов", rank = 1, spentStars = 120, isCurrentUser = true),
        ClassmateItem(profileId = 2L, gamificationId = "DEMO1002", firstName = "Дарья", lastName = "Васильева", rank = 2, spentStars = 80, isBirthdayToday = true),
        ClassmateItem(profileId = 3L, gamificationId = "DEMO1003", firstName = "Иван", lastName = "Кузнецов", rank = 3, spentStars = 50),
        ClassmateItem(profileId = 4L, gamificationId = "DEMO1004", firstName = "Мария", lastName = "Попова", rank = 4, spentStars = 30),
        ClassmateItem(profileId = 5L, gamificationId = "DEMO1005", firstName = "Никита", lastName = "Соколов", rank = 5, spentStars = 0)
    )

    val rewards = listOf(
        RewardItem(id = "306", title = "Брдыщ", costStars = 150, remainingStock = 3352, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Brdish_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Brdish_160.png"),
        RewardItem(id = "305", title = "Манул", costStars = 250, remainingStock = 3266, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Manul_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Manul_kid_1600.png"),
        RewardItem(id = "304", title = "Черемша", costStars = 250, remainingStock = 4525, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Cheremsha_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Cheremsha_160.png"),
        RewardItem(id = "303", title = "Гиацинт", costStars = 200, remainingStock = 2547, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Гиацинт.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Гиацинт_160.png"),
        RewardItem(id = "302", title = "Робот на ДР", costStars = 200, remainingStock = 3354, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Robot_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Robot_kid_160.png"),
        RewardItem(id = "301", title = "НЛО и Корова", costStars = 200, remainingStock = 2525, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/NLO_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/NLO_kid_160.png"),
        RewardItem(id = "300", title = "Сова МЭШ", costStars = 200, remainingStock = 3990, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Owl_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Owl_kid_160.png"),
        RewardItem(id = "298", title = "Гитара", costStars = 200, remainingStock = 3765, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Guitar_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Guitar_kid_160.png"),
        RewardItem(id = "297", title = "Дракон", costStars = 200, remainingStock = 3906, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Dinosaur_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Dinosaur_kid_160.png"),
        RewardItem(id = "296", title = "Гусь", costStars = 200, remainingStock = 1179, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Goose_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Goose_kid_160.png"),
        RewardItem(id = "295", title = "Котик с флагом", costStars = 200, remainingStock = 3949, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Cat_flag_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Cat_flag_kid_160.png"),
        RewardItem(id = "294", title = "Капибара в ванной", costStars = 200, remainingStock = 3105, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Capibara_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Capibara_kid_160.png"),
        RewardItem(id = "293", title = "Кактус", costStars = 200, remainingStock = 4367, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Cactus_kid_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Cactus_kid_160.png"),
        RewardItem(id = "281", title = "Баскетбол", costStars = 20, remainingStock = 179, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Basketball.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Basketball_160.png"),
        RewardItem(id = "60", title = "Геймпад", costStars = 25, remainingStock = 131002, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Joystick_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Joystick_160.png"),
        RewardItem(id = "59", title = "Футбол", costStars = 25, remainingStock = 127402, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Football_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Football_160.png"),
        RewardItem(id = "56", title = "Холодная роза", costStars = 30, remainingStock = 19248, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/Frozen_Rose_160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Frozen_Rose_160.png"),
        RewardItem(id = "46", title = "Букет", costStars = 25, remainingStock = 101291, animationUrl = "https://school.mos.ru/storage/gamification/rewards/animations/flower-160.webp", iconName = "https://school.mos.ru/storage/gamification/rewards/images/small/Floweer_160.png")
    )

    val works = listOf(
        WorkItem(id = "w_1", title = "ЦДЗ: Проверочный тест по алгебре", description = "Выполнить интерактивное тестирование", rewardStars = 50, state = "ACCESSIBLE", isPointsAvailable = true),
        WorkItem(id = "w_2", title = "ЦДЗ: Лабораторный опрос по физике", description = "Ответить на вопросы к уроку", rewardStars = 50, state = "ACCESSIBLE", isPointsAvailable = true)
    )

    val mealsBalance = MealsBalance(
        clientBalanceRub = 150.00,
        dailyLimitRub = 300.00,
        hotMealSubscribed = true,
        cardId = "770012345",
        transactions = listOf(
            MealTransaction(id = "tx1", title = "Буфет (Обед комплексный)", amountRub = 120.00, timestamp = "18.08 12:10", isDebit = true),
            MealTransaction(id = "tx2", title = "Пополнение счета", amountRub = 500.00, timestamp = "17.08 18:40", isDebit = false)
        )
    )

    val ratingInfo = RatingInfo(classRank = 3, totalInClass = 28, parallelRank = 12, totalInParallel = 115, score = 88, rankChange = 2)

    val attendance = AttendanceSummary(
        totalLessons = 48,
        attendedLessons = 46,
        excusedAbsences = 2,
        unexcusedAbsences = 0,
        percentage = 95.8,
        emiasCertificates = listOf(
            EmiasRecord(
                id = "3829104",
                certificateNumber = "Справка 095/у №3829104",
                clinicName = "Детская городская поликлиника №125 ДЗМ",
                startDate = "2026-01-15",
                endDate = "2026-01-22",
                diagnosis = "ОРВИ, острый ринофарингит",
                physicalCultureExemptionUntil = "2026-02-05",
                status = "Действительна"
            )
        ),
        visits = listOf(
            SchoolVisitRecord(
                date = "Сегодня, 3 сентября",
                timeIn = "08:14",
                timeOut = "15:20",
                duration = "7 ч 6 мин",
                isCurrentlyInSchool = false
            ),
            SchoolVisitRecord(
                date = "Вчера, 2 сентября",
                timeIn = "08:22",
                timeOut = "14:45",
                duration = "6 ч 23 мин",
                isCurrentlyInSchool = false
            ),
            SchoolVisitRecord(
                date = "Понедельник, 1 сентября",
                timeIn = "08:30",
                timeOut = "12:15",
                duration = "3 ч 45 мин",
                isCurrentlyInSchool = false
            )
        )
    )
}

class MeshRepository(val sessionManager: SessionManager) {

    // Cache decoding is JSON-heavy and must never run from the Compose/UI thread.
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _studentProfile = MutableStateFlow(StudentProfile())
    val studentProfile: StateFlow<StudentProfile> = _studentProfile.asStateFlow()

    private val _childrenList = MutableStateFlow<List<ChildProfileSummary>>(sessionManager.cachedChildrenList.orEmpty())
    val childrenList: StateFlow<List<ChildProfileSummary>> = _childrenList.asStateFlow()

    private val _isParentAccount = MutableStateFlow(sessionManager.isParentAccount)
    val isParentAccount: StateFlow<Boolean> = _isParentAccount.asStateFlow()

    private val _weekSchedule = MutableStateFlow<Map<String, List<LessonScheduleItem>>>(emptyMap())
    val weekSchedule: StateFlow<Map<String, List<LessonScheduleItem>>> = _weekSchedule.asStateFlow()

    private val _scheduleToday = MutableStateFlow<List<LessonScheduleItem>>(emptyList())
    val scheduleToday: StateFlow<List<LessonScheduleItem>> = _scheduleToday.asStateFlow()

    private val _scheduleTomorrow = MutableStateFlow<List<LessonScheduleItem>>(emptyList())
    val scheduleTomorrow: StateFlow<List<LessonScheduleItem>> = _scheduleTomorrow.asStateFlow()

    private val _homeworkList = MutableStateFlow<List<HomeworkItem>>(emptyList())
    val homeworkList: StateFlow<List<HomeworkItem>> = _homeworkList.asStateFlow()

    private val _subjectSummaries = MutableStateFlow<List<SubjectSummary>>(emptyList())
    val subjectSummaries: StateFlow<List<SubjectSummary>> = _subjectSummaries.asStateFlow()

    private val _gamificationProfile = MutableStateFlow(GamificationProfile())
    private var realCoinsCount: Int? = null
    val gamificationProfile: StateFlow<GamificationProfile> = _gamificationProfile.asStateFlow()

    private val _starLeaders = MutableStateFlow<List<StarLeaderItem>>(emptyList())
    val starLeaders: StateFlow<List<StarLeaderItem>> = _starLeaders.asStateFlow()

    private val _classmates = MutableStateFlow<List<ClassmateItem>>(emptyList())
    val classmates: StateFlow<List<ClassmateItem>> = _classmates.asStateFlow()

    private val _isClassmatesLoading = MutableStateFlow(false)
    val isClassmatesLoading: StateFlow<Boolean> = _isClassmatesLoading.asStateFlow()

    internal val launchUrlCache = mutableMapOf<String, Pair<String, Long>>()
    internal val materialToHomeworkEntryCache = mutableMapOf<String, Long>()
    internal val entryStudentToHomeworkEntryCache = mutableMapOf<Long, Long>()
    internal val challengeToMaterialEntryCache = mutableMapOf<String, Pair<String, Long>>()

    @Volatile
    private var eventsFeedBackoffUntilMs: Long = 0L

    private val _rewards = MutableStateFlow<List<RewardItem>>(DemoMockDataProvider.rewards)
    val rewards: StateFlow<List<RewardItem>> = _rewards.asStateFlow()

    private val _profileRewards = MutableStateFlow<List<ProfileRewardItem>>(emptyList())
    val profileRewards: StateFlow<List<ProfileRewardItem>> = _profileRewards.asStateFlow()

    private val _works = MutableStateFlow<List<WorkItem>>(emptyList())
    val works: StateFlow<List<WorkItem>> = _works.asStateFlow()

    private val _ratingInfo = MutableStateFlow(RatingInfo())
    val ratingInfo: StateFlow<RatingInfo> = _ratingInfo.asStateFlow()

    private val _academicClassRanks = MutableStateFlow<List<AcademicClassRankItem>>(emptyList())
    val academicClassRanks: StateFlow<List<AcademicClassRankItem>> = _academicClassRanks.asStateFlow()

    private val _collegeStudentCard = MutableStateFlow<StudentCardDTO?>(null)
    val collegeStudentCard: StateFlow<StudentCardDTO?> = _collegeStudentCard.asStateFlow()

    private val _collegeStudentCardQr = MutableStateFlow<StudentCardQrDTO?>(null)
    val collegeStudentCardQr: StateFlow<StudentCardQrDTO?> = _collegeStudentCardQr.asStateFlow()

    private val _isCollegeStudentCardLoading = MutableStateFlow(false)
    val isCollegeStudentCardLoading: StateFlow<Boolean> = _isCollegeStudentCardLoading.asStateFlow()

    private val _collegeStudentCardNotFound = MutableStateFlow(false)
    val collegeStudentCardNotFound: StateFlow<Boolean> = _collegeStudentCardNotFound.asStateFlow()

    private val _collegeStudentCardError = MutableStateFlow<String?>(null)
    val collegeStudentCardError: StateFlow<String?> = _collegeStudentCardError.asStateFlow()

    private val _collegeAttestations = MutableStateFlow<Map<String, AttestationResponseDTO>>(emptyMap())
    val collegeAttestations: StateFlow<Map<String, AttestationResponseDTO>> = _collegeAttestations.asStateFlow()

    private val _isCollegeAttestationLoading = MutableStateFlow(false)
    val isCollegeAttestationLoading: StateFlow<Boolean> = _isCollegeAttestationLoading.asStateFlow()

    private val _collegeAttestationError = MutableStateFlow<String?>(null)
    val collegeAttestationError: StateFlow<String?> = _collegeAttestationError.asStateFlow()

    private val _cachedSubjectRanksMap = mutableMapOf<Long, List<AcademicClassRankItem>>()
    private val _cachedLessonRanksMap = mutableMapOf<String, List<AcademicClassRankItem>>()
    private val personDataNameCache = mutableMapOf<String, String>()
    @Volatile private var isGamificationProfileEndpointUnavailable = false

    private data class ResolvedClassmateIdentity(
        val displayName: String,
        val gamificationId: String,
        val profileId: Long
    )

    private fun extractPersonNameFromJson(el: JsonElement?): String {
        val root = el?.takeIf { it is JsonObject }?.jsonObject ?: return ""
        val obj = listOf("person", "data", "payload", "profile")
            .firstNotNullOfOrNull { key -> root.get(key)?.takeIf { it is JsonObject }?.jsonObject }
            ?: root
        val ln = (obj["last_name"] ?: obj["lastName"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
        val fn = (obj["first_name"] ?: obj["firstName"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
        val fullName = (obj["full_name"] ?: obj["fullName"] ?: obj["fio"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
        return when {
            ln.isNotBlank() && fn.isNotBlank() -> "$fn $ln"
            fn.isNotBlank() -> fn
            ln.isNotBlank() -> ln
            fullName.isNotBlank() -> fullName
            else -> ""
        }
    }

    private suspend fun resolveClassmateIdentity(
        bearerToken: String,
        dynamicProfileId: Long,
        guid: String,
        classmatesByPid: Map<Long, ClassmateItem>,
        classmatesByGamif: Map<String, ClassmateItem>
    ): ResolvedClassmateIdentity {
        if (guid.isBlank()) return ResolvedClassmateIdentity("", "", 0L)
        var name = ""
        var gamifId = ""
        var pid = 0L

        if (!isGamificationProfileEndpointUnavailable) {
            try {
                val profResp = MeshNetworkClient.gamificationApi.getGamificationProfile(
                    token = bearerToken,
                    profileId = dynamicProfileId,
                    subsystem = "familymp",
                    clientType = "diary-mobile",
                    personId = guid
                )
                if (profResp.isSuccessful && profResp.body() != null) {
                    val p = profResp.body()!!
                    val fn = p.firstName.orEmpty()
                    val ln = p.lastName.orEmpty()
                    gamifId = p.gamificationId.orEmpty()
                    pid = p.id ?: 0L
                    val cm = classmatesByPid[pid] ?: classmatesByGamif[gamifId]
                    val fullLn = cm?.lastName?.ifBlank { ln } ?: ln
                    name = if (fn.isNotBlank()) "$fn $fullLn".trim() else ""
                } else if (profResp.code() == 404) {
                    isGamificationProfileEndpointUnavailable = true
                }
            } catch (_: Exception) {}
        }

        if (name.isBlank()) {
            val cached = personDataNameCache[guid.lowercase()]
            if (!cached.isNullOrBlank()) {
                name = cached
            } else {
                try {
                    val pdResp = MeshExtendedNetworkClient.additionalServicesApi.getPersonData(
                        token = bearerToken,
                        personId = guid
                    )
                    if (pdResp.isSuccessful && pdResp.body() != null) {
                        val parsed = extractPersonNameFromJson(pdResp.body())
                        if (parsed.isNotBlank()) {
                            personDataNameCache[guid.lowercase()] = parsed
                            name = parsed
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        return ResolvedClassmateIdentity(name, gamifId, pid)
    }

    private fun extractHomeworkDescriptionFromLessonJson(lObj: JsonObject): String? {
        val parts = mutableListOf<String>()
        listOf("homework", "homework_to_give", "homework_text", "description").forEach { key ->
            val el = lObj.get(key)
            if (el != null && el !is JsonNull && el is JsonPrimitive) {
                val s = el.jsonPrimitive.content.trim()
                if (s.isNotBlank()) parts.add(s)
            } else if (el != null && el is JsonObject) {
                val obj = el.jsonObject
                val d = (obj["description"] ?: obj["text"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim()
                if (!d.isNullOrBlank()) parts.add(d)
                obj.arr("descriptions")?.forEach { descEl ->
                    if (descEl is JsonPrimitive && descEl.jsonPrimitive.content.isNotBlank()) parts.add(descEl.jsonPrimitive.content.trim())
                }
            }
        }
        lObj.arr("homeworks")?.forEach { hwEl ->
            if (hwEl is JsonPrimitive && hwEl.jsonPrimitive.content.isNotBlank()) {
                parts.add(hwEl.jsonPrimitive.content.trim())
            } else if (hwEl is JsonObject) {
                val d = (hwEl.jsonObject["description"] ?: hwEl.jsonObject["homework"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim()
                if (!d.isNullOrBlank()) parts.add(d)
            }
        }
        return parts.distinct().takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    private fun deduplicateHomeworkText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")
        return cleaned.ifBlank { null }
    }

    private fun mapEventMarks(ev: EventCalendarItemDTO, dateKey: String): List<MarkItem> {
        return ev.marks.orEmpty().map { m ->
            val rawStr = m.value?.trim().orEmpty()
            val isPt = m.isPoint == true || rawStr.endsWith(".") || rawStr == "."
            val cleanVal = rawStr.removeSuffix(".").removeSuffix("*").trim().toIntOrNull() ?: 0
            val isCorrected = rawStr.contains("*") || rawStr.endsWith("*")
            MarkItem(
                id = m.id?.toString() ?: "",
                subject = ev.subjectName ?: "Урок",
                subjectId = ev.subjectId ?: 0L,
                value = cleanVal,
                rawValue = rawStr,
                isPoint = isPt,
                pointDate = m.pointDate,
                weight = m.weight ?: 1.0,
                date = dateKey,
                topic = m.comment ?: "",
                isExam = m.isExam == true,
                comment = m.comment,
                isPointCorrected = isCorrected,
                hasCorrection = isCorrected,
                scale = MarkScale.fromValuesJson(m.values)
            )
        }
    }

    private val _mealsBalance = MutableStateFlow(MealsBalance())
    val mealsBalance: StateFlow<MealsBalance> = _mealsBalance.asStateFlow()

    private val _attendance = MutableStateFlow(AttendanceSummary())
    val attendance: StateFlow<AttendanceSummary> = _attendance.asStateFlow()
    private var rawAttendanceDto: AttendanceResponseDTO? = null

    private val _periodsSchedules = MutableStateFlow<List<PeriodScheduleItemDTO>>(emptyList())
    val periodsSchedules: StateFlow<List<PeriodScheduleItemDTO>> = _periodsSchedules.asStateFlow()

    private val _corePeriods = MutableStateFlow<List<CorePeriodItemDTO>>(emptyList())
    val corePeriods: StateFlow<List<CorePeriodItemDTO>> = _corePeriods.asStateFlow()

    private val _vacationPeriods = MutableStateFlow<List<VacationPeriodInfo>>(emptyList())
    val vacationPeriods: StateFlow<List<VacationPeriodInfo>> = _vacationPeriods.asStateFlow()

    private val _upcomingVacation = MutableStateFlow<VacationPeriodInfo?>(null)
    val upcomingVacation: StateFlow<VacationPeriodInfo?> = _upcomingVacation.asStateFlow()

    private val _portfolioAchievements = MutableStateFlow<List<PortfolioAchievementItem>>(emptyList())
    val portfolioAchievements: StateFlow<List<PortfolioAchievementItem>> = _portfolioAchievements.asStateFlow()

    private val _portfolioDiagnostics = MutableStateFlow<List<PortfolioDiagnosticItem>>(emptyList())
    val portfolioDiagnostics: StateFlow<List<PortfolioDiagnosticItem>> = _portfolioDiagnostics.asStateFlow()

    private val _govExams = MutableStateFlow<List<GovExamItem>>(emptyList())
    val govExams: StateFlow<List<GovExamItem>> = _govExams.asStateFlow()

    private val _egeOgeExams = MutableStateFlow<List<EgeOgeExamDTO>>(emptyList())
    val egeOgeExams: StateFlow<List<EgeOgeExamDTO>> = _egeOgeExams.asStateFlow()

    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _epguSyncError = MutableStateFlow<String?>(null)
    val epguSyncError: StateFlow<String?> = _epguSyncError.asStateFlow()

    private val _epguRegions = MutableStateFlow<List<ru.mesh.expressive.data.remote.EpguRegionModelDto>>(emptyList())
    val epguRegions: StateFlow<List<ru.mesh.expressive.data.remote.EpguRegionModelDto>> = _epguRegions.asStateFlow()

    private val _softSkillsState = MutableStateFlow(SoftSkillsUiState())
    val softSkillsState: StateFlow<SoftSkillsUiState> = _softSkillsState.asStateFlow()

    private val _workbookState = MutableStateFlow(WorkbookUiState())
    val workbookState: StateFlow<WorkbookUiState> = _workbookState.asStateFlow()

    private val _eventsFeed = MutableStateFlow<List<FeedEventItem>>(emptyList())
    val eventsFeed: StateFlow<List<FeedEventItem>> = _eventsFeed.asStateFlow()

    private val _isEventsFeedLoading = MutableStateFlow(false)
    val isEventsFeedLoading: StateFlow<Boolean> = _isEventsFeedLoading.asStateFlow()

    private val _aeGroups = MutableStateFlow<List<AeGroupItem>>(emptyList())
    val aeGroups: StateFlow<List<AeGroupItem>> = _aeGroups.asStateFlow()

    private val _circleSearchResults = MutableStateFlow<List<CircleItem>>(emptyList())
    val circleSearchResults: StateFlow<List<CircleItem>> = _circleSearchResults.asStateFlow()

    private val _isCircleSearching = MutableStateFlow(false)
    val isCircleSearching: StateFlow<Boolean> = _isCircleSearching.asStateFlow()

    private val _circleSearchError = MutableStateFlow<String?>(null)
    val circleSearchError: StateFlow<String?> = _circleSearchError.asStateFlow()

    private val _unauthorizedEvent = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unauthorizedEvent: kotlinx.coroutines.flow.SharedFlow<Unit> = _unauthorizedEvent.asSharedFlow()

    internal val _tokenRefreshedEvent = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
    val tokenRefreshedEvent: kotlinx.coroutines.flow.SharedFlow<String> = _tokenRefreshedEvent.asSharedFlow()

    @Volatile
    private var lastUnauthorizedNotifyMs: Long = 0L

    private val syncRefreshMutex = kotlinx.coroutines.sync.Mutex()

    internal fun isNetworkFailure(err: Throwable?): Boolean {
        var cur: Throwable? = err
        var depth = 0
        while (cur != null && depth < 8) {
            val name = cur::class.simpleName.orEmpty()
            if (name.contains("IOException", ignoreCase = true) ||
                name.contains("ConnectException", ignoreCase = true) ||
                name.contains("TimeoutException", ignoreCase = true) ||
                name.contains("UnresolvedAddress", ignoreCase = true)
            ) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    internal suspend fun refreshTokenWithOutcome(
        failedToken: String? = null,
        force: Boolean = false,
        is403Trigger: Boolean = false
    ): MeshNetworkClient.TokenRefreshOutcome = syncRefreshMutex.withLock {
        if (!sessionManager.isLoggedIn) {
            return@withLock MeshNetworkClient.TokenRefreshOutcome(
                newToken = null,
                shouldNotifyUnauthorized = false
            )
        }
        val prevToken = ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(sessionManager.authToken)
        val failedRaw = ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(failedToken)
        if (!force &&
            prevToken.length > 20 &&
            !ru.mesh.expressive.data.local.TokenUtils.isJwtExpired(prevToken) &&
            failedRaw.isNotEmpty() &&
            prevToken != failedRaw
        ) {
            return@withLock MeshNetworkClient.TokenRefreshOutcome(
                newToken = prevToken,
                shouldNotifyUnauthorized = false
            )
        }

        val region = sessionManager.getActiveRegion()
        if (region.isGosuslugiProvider) {
            val res = gosuslugiAuth.refreshSession(forceEsiaRefresh = true)
            val newToken = res.getOrNull()
                ?.let { ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(it) }
                ?.takeIf { it.isNotBlank() }
            return@withLock if (newToken != null) {
                sessionManager.authToken = newToken
                _tokenRefreshedEvent.tryEmit(newToken)
                MeshNetworkClient.TokenRefreshOutcome(
                    newToken = newToken,
                    shouldNotifyUnauthorized = false
                )
            } else {
                val netErr = isNetworkFailure(res.exceptionOrNull())
                MeshNetworkClient.TokenRefreshOutcome(
                    newToken = null,
                    shouldNotifyUnauthorized = !netErr,
                    networkError = netErr
                )
            }
        }

        val oauthRes = runCatching {
            ru.mesh.expressive.data.remote.OAuthManager(sessionManager).refreshTokens()
        }.getOrElse { Result.failure(it) }

        val refreshedByOAuth = oauthRes.getOrNull()
            ?.let { ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(it) }
            ?.takeIf { it.isNotBlank() }
        if (refreshedByOAuth != null) {
            sessionManager.authToken = refreshedByOAuth
            _tokenRefreshedEvent.tryEmit(refreshedByOAuth)
            return@withLock MeshNetworkClient.TokenRefreshOutcome(
                newToken = refreshedByOAuth,
                shouldNotifyUnauthorized = false
            )
        }

        val rawCookies = sessionManager.authCookies
        if (!rawCookies.isNullOrBlank()) {
            val refreshedByCookie = runCatching {
                val jar = ru.mesh.expressive.data.local.CookieRefresh.parseJar(rawCookies)
                ru.mesh.expressive.data.local.CookieRefresh.refresh(jar)
            }.getOrNull()
            if (refreshedByCookie != null) {
                sessionManager.authCookies = ru.mesh.expressive.data.local.CookieRefresh.jarToJson(refreshedByCookie.jar)
                val cleanCookieToken = ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(refreshedByCookie.token)
                sessionManager.authToken = cleanCookieToken
                _tokenRefreshedEvent.tryEmit(cleanCookieToken)
                return@withLock MeshNetworkClient.TokenRefreshOutcome(
                    newToken = cleanCookieToken,
                    shouldNotifyUnauthorized = false
                )
            }
        }

        val oauthNetErr = isNetworkFailure(oauthRes.exceptionOrNull())
        val curAfter = ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(sessionManager.authToken)
        if (curAfter.isNotBlank() &&
            curAfter != prevToken &&
            !ru.mesh.expressive.data.local.TokenUtils.isJwtExpired(curAfter)
        ) {
            _tokenRefreshedEvent.tryEmit(curAfter)
            return@withLock MeshNetworkClient.TokenRefreshOutcome(
                newToken = curAfter,
                shouldNotifyUnauthorized = false
            )
        }

        if (oauthNetErr) {
            return@withLock MeshNetworkClient.TokenRefreshOutcome(
                newToken = null,
                shouldNotifyUnauthorized = false,
                networkError = true
            )
        }

        val hasAnyRefreshMaterial = !sessionManager.meshRefreshToken.isNullOrBlank() ||
            (region.usesMosRuOAuth && !sessionManager.mosRefreshToken.isNullOrBlank()) ||
            (region.usesMosRuOAuth && !sessionManager.authCookies.isNullOrBlank())
        if (is403Trigger &&
            !hasAnyRefreshMaterial &&
            ru.mesh.expressive.data.local.TokenUtils.isTokenValidAndNotExpired(curAfter)
        ) {
            return@withLock MeshNetworkClient.TokenRefreshOutcome(
                newToken = null,
                shouldNotifyUnauthorized = false
            )
        }

        MeshNetworkClient.TokenRefreshOutcome(
            newToken = null,
            shouldNotifyUnauthorized = true
        )
    }

    internal suspend fun refreshAuthTokenSynchronously(
        failedToken: String? = null,
        force: Boolean = false
    ): String? = refreshTokenWithOutcome(failedToken = failedToken, force = force).newToken

    fun notifyUnauthorized() {
        if (!sessionManager.isLoggedIn) return
        val now = KmpDateHelpers.nowEpochMillis()
        if (now - lastUnauthorizedNotifyMs < 5_000L) return
        lastUnauthorizedNotifyMs = now
        _unauthorizedEvent.tryEmit(Unit)
    }

    init {
        MeshNetworkClient.currentAuthTokenProvider = {
            ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(sessionManager.authToken)
                .takeIf { it.isNotBlank() }
        }
        MeshNetworkClient.onUnauthorizedListener = {
            notifyUnauthorized()
        }
        if (sessionManager.isLoggedIn) {
            loadCachedData()
            CoroutineScope(Dispatchers.IO).launch {
                fetchRemoteData()
            }
        } else {
            loadDemoData()
        }
    }

    fun calculateLiveGpa(showWeighted: Boolean = sessionManager.showWeightedGpa): Double {
        if (_studentProfile.value.gpa > 0.0) return _studentProfile.value.gpa
        if (_ratingInfo.value.score > 0) return _ratingInfo.value.score / 20.0
        val validSubjAvgs = _subjectSummaries.value.map { it.averageMark }.filter { it > 0.0 }
        if (validSubjAvgs.isNotEmpty()) return validSubjAvgs.average()
        return 0.0
    }

    private fun sortServerRankItems(
        items: List<AcademicClassRankItem>,
        currentUserGuid: String
    ): List<AcademicClassRankItem> {
        if (items.isEmpty()) return emptyList()

        val normalized = items.map { item ->
            val isCurrent = item.isCurrentUser ||
                (currentUserGuid.isNotBlank() && item.personId.equals(currentUserGuid, ignoreCase = true)) ||
                item.displayName.contains("(Вы)", ignoreCase = true)
            if (isCurrent && !item.isCurrentUser) item.copy(isCurrentUser = true) else item
        }

        val rated = normalized
            .filter { it.averageMark > 0.0 || it.rankPlace > 0 }
            .sortedWith(
                compareBy<AcademicClassRankItem> { if (it.rankPlace > 0) it.rankPlace else Int.MAX_VALUE }
                    .thenByDescending { it.averageMark }
            )
        val unrated = normalized
            .filter { it.averageMark <= 0.0 && it.rankPlace <= 0 }
            .map { it.copy(rankPlace = 0) }

        return rated + unrated
    }

    fun refreshLiveGpaAndRating() {
        sessionManager.cachedRatingInfo?.let { _ratingInfo.value = it }
        sessionManager.cachedProfile?.let { _studentProfile.value = it }
    }

    private fun deduplicateDayLessons(lessons: List<LessonScheduleItem>): List<LessonScheduleItem> {
        if (lessons.size <= 1) return lessons
        val seenIds = mutableSetOf<String>()
        val seenSlots = mutableSetOf<String>()
        val result = mutableListOf<LessonScheduleItem>()
        for (l in lessons) {
            val idKey = l.id.trim()
            if (idKey.isNotEmpty() && !idKey.startsWith("ev_") && !seenIds.add(idKey)) {
                val prevIdx = result.indexOfFirst { it.id.trim() == idKey }
                if (prevIdx >= 0) {
                    val prev = result[prevIdx]
                    val nextReplaced = prev.isReplaced || l.isReplaced
                    val nextLessonType = prev.lessonType ?: l.lessonType
                    if (nextReplaced != prev.isReplaced || nextLessonType != prev.lessonType) {
                        result[prevIdx] = prev.copy(isReplaced = nextReplaced, lessonType = nextLessonType)
                    }
                }
                continue
            }
            val slotKey = "${l.startTime.trim()}|${l.endTime.trim()}|${l.subject.trim().lowercase()}|${l.homework.orEmpty().trim()}"
            if (l.startTime.isNotBlank() && !seenSlots.add(slotKey)) {
                val prevIdx = result.indexOfFirst {
                    "${it.startTime.trim()}|${it.endTime.trim()}|${it.subject.trim().lowercase()}|${it.homework.orEmpty().trim()}" == slotKey
                }
                if (prevIdx >= 0) {
                    val prev = result[prevIdx]
                    val nextReplaced = prev.isReplaced || l.isReplaced
                    val nextLessonType = prev.lessonType ?: l.lessonType
                    if (nextReplaced != prev.isReplaced || nextLessonType != prev.lessonType) {
                        result[prevIdx] = prev.copy(isReplaced = nextReplaced, lessonType = nextLessonType)
                    }
                }
                continue
            }
            result.add(l)
        }
        return result.mapIndexed { idx, item ->
            if (item.lessonNumber == idx + 1) item else item.copy(lessonNumber = idx + 1)
        }
    }

    private fun parseMealsMenuJson(
        el: JsonElement?,
        defaultCategory: String,
        fallbackDate: String,
        out: MutableList<MealMenuItem>
    ) {
        val arr = when {
            el == null || el is JsonNull -> null
            el is JsonArray -> el.jsonArray
            el is JsonObject -> {
                val o = el.jsonObject
                o.arr("items")
                    ?: o.arr("complexes")
                    ?: o.arr("menu")
                    ?: o.arr("payload")
                    ?: o.arr("dishes")
            }
            else -> null
        } ?: return

        fun extractDishes(obj: JsonObject): List<String> {
            val direct = (obj.arr("dishes") ?: obj.arr("items"))?.mapNotNull { dEl ->
                if (dEl is JsonObject) {
                    val dObj = dEl.jsonObject
                    val nestedDish = dObj.obj("dish")
                    (nestedDish?.get("name") ?: dObj["name"] ?: dObj["title"])
                        ?.takeIf { it !is JsonNull }?.strOrNull()?.trim()
                } else if (dEl is JsonPrimitive) dEl.jsonPrimitive.content.trim() else null
            }.orEmpty()
            val complexItems = obj.arr("complexItems")?.mapNotNull { ciEl ->
                if (ciEl is JsonObject) {
                    val ciObj = ciEl.jsonObject
                    val dishObj = ciObj.obj("dish")
                    (dishObj?.get("name") ?: ciObj["name"] ?: ciObj["title"])
                        ?.takeIf { it !is JsonNull }?.strOrNull()?.trim()
                } else null
            }.orEmpty()
            return (direct + complexItems).filter { it.isNotBlank() }.distinct()
        }

        fun resolveCategory(obj: JsonObject, title: String): String {
            val kind = (obj["mealType"] ?: obj["kind"] ?: obj["categoryName"] ?: obj["category"])
                ?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
            return when {
                kind == "0" || kind.contains("breakfast", ignoreCase = true) || title.contains("завтрак", ignoreCase = true) -> "Завтрак"
                kind == "1" || kind.contains("lunch", ignoreCase = true) || kind.contains("dinner", ignoreCase = true) || title.contains("обед", ignoreCase = true) -> "Обед"
                kind == "2" || kind.contains("snack", ignoreCase = true) || title.contains("полдник", ignoreCase = true) -> "Полдник"
                else -> defaultCategory
            }
        }

        arr.forEach { entry ->
            if (entry !is JsonObject) return@forEach
            val obj = entry.jsonObject
            val dateRaw = (obj["onDate"] ?: obj["date"] ?: obj["day"])
                ?.takeIf { it !is JsonNull }?.strOrNull().orEmpty().take(10).ifBlank { fallbackDate }

            val nestedComplexes = obj.arr("complexes")
            val dayItems = obj.arr("items")
            val addressesArr = obj.arr("addresses")

            if (nestedComplexes != null && nestedComplexes.size > 0) {
                nestedComplexes.forEach { cEl ->
                    if (cEl !is JsonObject) return@forEach
                    val cObj = cEl.jsonObject
                    val title = (cObj["name"] ?: cObj["title"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
                    val dishesList = extractDishes(cObj)
                    val rawPrice = (cObj["price"] ?: cObj["totalPrice"])?.takeIf { it !is JsonNull }?.asPrimOrNull()?.longOrNull
                    val priceRub = rawPrice?.let { if (it > 0) it / 100.0 else null }
                    if (title.isNotBlank() || dishesList.isNotEmpty()) {
                        val cat = resolveCategory(cObj, title)
                        out.add(MealMenuItem(date = dateRaw, category = cat, title = title.ifBlank { cat }, dishes = dishesList, priceRub = priceRub))
                    }
                }
            } else if (addressesArr != null && addressesArr.size > 0) {
                val firstAddr = addressesArr[0]?.takeIf { it is JsonObject }?.jsonObject
                val buffetItems = firstAddr?.arr("items")
                if (buffetItems != null && buffetItems.size > 0) {
                    val byCategory = linkedMapOf<String, MutableList<String>>()
                    buffetItems.forEach { bEl ->
                        val bObj = bEl?.takeIf { it is JsonObject }?.jsonObject ?: return@forEach
                        val dishObj = bObj.obj("dish") ?: bObj
                        val isDeleted = (bObj["isDeleted"] ?: dishObj["isDeleted"])
                            ?.takeIf { it !is JsonNull }?.asPrimOrNull()?.booleanOrNull == true
                        val isAvailable = (bObj["isAvailable"] ?: bObj["available"] ?: bObj["inStock"]
                            ?: dishObj["isAvailable"] ?: dishObj["available"] ?: dishObj["inStock"])
                            ?.takeIf { it !is JsonNull }?.asPrimOrNull()?.booleanOrNull
                        if (isDeleted || isAvailable == false) return@forEach
                        val dName = (dishObj["name"] ?: dishObj["title"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
                        if (dName.isBlank()) return@forEach
                        val dCat = dishObj.str("categoryName")?.trim().orEmpty().ifBlank { "Буфет" }
                        val dPrice = dishObj.longVal("price")
                        val line = if (dPrice != null && dPrice > 0) "$dName — ${dPrice / 100} ₽" else dName
                        byCategory.getOrPut(dCat) { mutableListOf() }.add(line)
                    }
                    byCategory.entries
                        .sortedBy { it.key.lowercase() }
                        .forEach { (catName, dishes) ->
                            out.add(
                                MealMenuItem(
                                    date = dateRaw,
                                    category = "Буфет",
                                    title = catName,
                                    dishes = dishes.distinct().sorted(),
                                    priceRub = null
                                )
                            )
                        }
                }
            } else if (dayItems != null && dayItems.size > 0 && obj["name"] == null && obj["title"] == null) {
                dayItems.forEach { cEl ->
                    if (cEl !is JsonObject) return@forEach
                    val cObj = cEl.jsonObject
                    val title = (cObj["name"] ?: cObj["title"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
                    val dishesList = extractDishes(cObj)
                    val rawPrice = (cObj["price"] ?: cObj["totalPrice"])?.takeIf { it !is JsonNull }?.asPrimOrNull()?.longOrNull
                    val priceRub = rawPrice?.let { if (it > 0) it / 100.0 else null }
                    if (title.isNotBlank() || dishesList.isNotEmpty()) {
                        val cat = resolveCategory(cObj, title)
                        out.add(MealMenuItem(date = dateRaw, category = cat, title = title.ifBlank { cat }, dishes = dishesList, priceRub = priceRub))
                    }
                }
            } else {
                val title = (obj["name"] ?: obj["title"])?.takeIf { it !is JsonNull }?.strOrNull()?.trim().orEmpty()
                val dishesList = extractDishes(obj)
                val rawPrice = (obj["price"] ?: obj["totalPrice"])?.takeIf { it !is JsonNull }?.asPrimOrNull()?.longOrNull
                val priceRub = rawPrice?.let { if (it > 0) it / 100.0 else null }
                if (title.isNotBlank() || dishesList.isNotEmpty()) {
                    val cat = resolveCategory(obj, title)
                    out.add(MealMenuItem(date = dateRaw, category = cat, title = title.ifBlank { cat }, dishes = dishesList, priceRub = priceRub))
                }
            }
        }
    }

    private fun formatFeedEventDateTime(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        return try {
            val tz = TimeZone.currentSystemDefault()
            val normalizedIso = trimmed.replace(" ", "T")
                .replace(Regex("([+-]\\d{2})(\\d{2})$"), "$1:$2")

            val localDateTime = runCatching {
                Instant.parse(normalizedIso).toLocalDateTime(tz)
            }.getOrNull() ?: runCatching {
                kotlinx.datetime.LocalDateTime.parse(normalizedIso.substringBefore("."))
            }.getOrNull()

            val date: LocalDate
            val timePart: String
            if (localDateTime != null) {
                date = localDateTime.date
                val hh = localDateTime.hour.toString().padStart(2, '0')
                val mm = localDateTime.minute.toString().padStart(2, '0')
                timePart = "$hh:$mm"
            } else {
                val dateOnly = normalizedIso.substringBefore("T").trim()
                date = runCatching { LocalDate.parse(dateOnly) }.getOrNull() ?: run {
                    val parts = dateOnly.split(".")
                    if (parts.size == 3) {
                        LocalDate(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
                    } else {
                        throw IllegalArgumentException("Invalid date")
                    }
                }
                timePart = ""
            }

            val today = KmpDateHelpers.today()
            val prefix = when (date) {
                today -> "Сегодня"
                today.minus(1, DateTimeUnit.DAY) -> "Вчера"
                else -> KmpDateHelpers.formatDayMonthShortRu(date.toString())
            }
            if (timePart.isNotBlank()) "$prefix в $timePart" else prefix
        } catch (_: Exception) {
            trimmed.take(16)
        }
    }

    suspend fun refreshEventsFeed() = withContext(Dispatchers.IO) {
        if (RegionRegistry.currentRegion.isGosuslugiProvider) return@withContext
        val rawToken = sessionManager.authToken?.removePrefix("Bearer ")?.trim().orEmpty()
        if (rawToken.isBlank()) return@withContext
        val studentId = sessionManager.studentId.takeIf { it > 0L }
            ?: _studentProfile.value.id.toLongOrNull()?.takeIf { it > 0L }
            ?: return@withContext
        val profileId = sessionManager.profileId?.toLongOrNull()?.takeIf { it > 0L } ?: studentId

        _isEventsFeedLoading.value = true
        try {
            val nowMs = KmpDateHelpers.nowEpochMillis()
            if (nowMs < eventsFeedBackoffUntilMs) {
                val fallback = buildLocalEventsFeedFallback()
                if (fallback.isNotEmpty() && _eventsFeed.value.isEmpty()) {
                    _eventsFeed.value = fallback
                    sessionManager.cachedEventsFeed = fallback
                }
                return@withContext
            }
            val resp = MeshNetworkClient.familyMobileApi.getNotificationsFeed(
                token = "Bearer $rawToken",
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentId = studentId
            )
            if (resp.isSuccessful && resp.body() != null) {
                eventsFeedBackoffUntilMs = 0L
                val root = resp.body()!!
                val arr = when {
                    root is JsonArray -> root.jsonArray
                    root is JsonObject && root.jsonObject.containsKey("payload") -> root.jsonObject.arr("payload")
                    root is JsonObject && root.jsonObject.containsKey("items") -> root.jsonObject.arr("items")
                    else -> null
                }
                if (arr != null) {
                    val list = mutableListOf<FeedEventItem>()
                    arr.forEachIndexed { idx, el ->
                        if (el !is JsonObject) return@forEachIndexed
                        val obj = el.jsonObject
                        fun str(key: String): String? =
                            obj.get(key)?.takeIf { it !is JsonNull && it is JsonPrimitive }?.strOrNull()?.trim()?.takeIf { it.isNotBlank() }

                        val eventType = str("event_type") ?: return@forEachIndexed
                        val dt = str("datetime") ?: str("created_at") ?: ""
                        val subject = str("subject_name") ?: "Предмет"
                        val teacher = str("teacher_name") ?: ""
                        val controlForm = str("control_form_name")
                        val newMark = str("new_mark_value")
                        val oldMark = str("old_mark_value")
                        val markWeight = obj["new_mark_weight"]?.takeIf { it !is JsonNull && it is JsonPrimitive }?.asPrimOrNull()?.doubleOrNull ?: 1.0
                        val isPoint = obj["new_mark_is_point"]?.takeIf { it !is JsonNull && it is JsonPrimitive }?.asPrimOrNull()?.booleanOrNull == true ||
                            newMark?.endsWith(".") == true
                        val newHw = str("new_hw_description")
                        val oldHw = str("old_hw_description")
                        val markComment = str("new_mark_comment") ?: str("old_mark_comment")
                        val lessonComment = str("new_lesson_comment") ?: str("old_lesson_comment")
                        val preparedFor = str("new_date_prepared_for")?.take(10)

                        val category = when {
                            eventType.contains("comment") -> "Комментарий"
                            eventType.contains("mark") -> "Оценка"
                            eventType.contains("homework") -> "Задание"
                            else -> "Событие"
                        }
                        val actionLabel = when {
                            eventType.startsWith("create") -> "Добавлено"
                            eventType.startsWith("update") -> "Изменено"
                            eventType.startsWith("delete") -> "Удалено"
                            else -> "Событие"
                        }
                        val desc = when (eventType) {
                            "create_mark" -> buildString {
                                if (!controlForm.isNullOrBlank()) append("$controlForm. ")
                                append(if (isPoint) "Выставлена точка" else "Получена новая оценка")
                            }
                            "update_mark" -> buildString {
                                if (!controlForm.isNullOrBlank()) append("$controlForm. ")
                                append("Оценка изменена")
                            }
                            "delete_mark" -> "Удалена оценка${if (!oldMark.isNullOrBlank()) " ($oldMark)" else ""}"
                            "create_homework", "update_homework" -> newHw ?: oldHw ?: "Домашнее задание"
                            "create_mark_comment", "update_mark_comment" -> markComment ?: "Комментарий к оценке"
                            "create_lesson_comment", "update_lesson_comment" -> lessonComment ?: "Комментарий к уроку"
                            "delete_lesson_comment" -> "Удалён комментарий${if (!lessonComment.isNullOrBlank()) ": $lessonComment" else ""}"
                            else -> newHw ?: markComment ?: lessonComment ?: controlForm ?: eventType
                        }

                        val idStr = str("id") ?: str("event_id") ?: "${eventType}_${dt}_${idx}"
                        list.add(
                            FeedEventItem(
                                id = idStr,
                                eventType = eventType,
                                category = category,
                                actionLabel = actionLabel,
                                subjectName = subject,
                                teacherName = teacher,
                                datetime = dt,
                                formattedTime = formatFeedEventDateTime(dt),
                                description = desc,
                                markValue = newMark,
                                oldMarkValue = oldMark,
                                markWeight = markWeight,
                                isPoint = isPoint,
                                controlFormName = controlForm,
                                preparedForDate = preparedFor
                            )
                        )
                    }
                    _eventsFeed.value = list
                    sessionManager.cachedEventsFeed = list
                }
            } else {
                val code = resp.code()
                val errBody = resp.errorBodyString().orEmpty()
                if (code in setOf(502, 503, 504) ||
                    (code == 500 && errBody.contains("BAD_GATEWAY", ignoreCase = true))
                ) {
                    eventsFeedBackoffUntilMs = KmpDateHelpers.nowEpochMillis() + 10L * 60L * 1000L
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "EVENTS_FEED",
                        "notifications/search HTTP $code (rgn=${RegionRegistry.currentRegion.rgn}), backoff 10m"
                    )
                }
                val fallback = buildLocalEventsFeedFallback()
                if (fallback.isNotEmpty() && _eventsFeed.value.isEmpty()) {
                    _eventsFeed.value = fallback
                    sessionManager.cachedEventsFeed = fallback
                }
            }
        } catch (_: Exception) {
            val fallback = buildLocalEventsFeedFallback()
            if (fallback.isNotEmpty() && _eventsFeed.value.isEmpty()) {
                _eventsFeed.value = fallback
                sessionManager.cachedEventsFeed = fallback
            }
        } finally {
            _isEventsFeedLoading.value = false
        }
    }

    private fun buildLocalEventsFeedFallback(): List<FeedEventItem> {
        val items = mutableListOf<FeedEventItem>()
        _subjectSummaries.value.forEach { subj ->
            subj.marks.forEach { m ->
                val dt = m.createdAt?.takeIf { it.isNotBlank() } ?: m.date
                val markStr = m.rawValue.ifBlank { m.value.toString() }
                val desc = buildString {
                    if (!m.controlFormName.isNullOrBlank()) append("${m.controlFormName}. ")
                    append(if (m.isPoint) "Выставлена точка" else "Получена оценка")
                    if (!m.comment.isNullOrBlank()) append(" (${m.comment})")
                }
                items.add(
                    FeedEventItem(
                        id = "local_mark_${m.id}_${subj.subjectId}",
                        eventType = "create_mark",
                        category = "Оценка",
                        actionLabel = "Добавлено",
                        subjectName = m.subject.ifBlank { subj.subject },
                        teacherName = "",
                        datetime = dt,
                        formattedTime = formatFeedEventDateTime(dt),
                        description = desc,
                        markValue = markStr,
                        markWeight = m.weight,
                        isPoint = m.isPoint,
                        controlFormName = m.controlFormName
                    )
                )
            }
        }
        _homeworkList.value.forEach { hw ->
            val dt = hw.createdAt?.takeIf { it.isNotBlank() }
                ?: hw.assignedDate.ifBlank { hw.rawTargetDate.ifBlank { hw.date } }
            items.add(
                FeedEventItem(
                    id = "local_hw_${hw.id}",
                    eventType = "create_homework",
                    category = "Задание",
                    actionLabel = "Добавлено",
                    subjectName = hw.subject.ifBlank { "Предмет" },
                    teacherName = "",
                    datetime = dt,
                    formattedTime = formatFeedEventDateTime(dt),
                    description = hw.description.ifBlank { "Домашнее задание" },
                    preparedForDate = hw.rawTargetDate.takeIf { it.isNotBlank() }
                )
            )
        }
        return items
            .sortedByDescending { it.datetime }
            .take(60)
    }

    suspend fun refreshAeGroups() = withContext(Dispatchers.IO) {
        try {
            val rawToken = sessionManager.authToken?.removePrefix("Bearer ")?.trim().orEmpty()
            val studentId = sessionManager.studentId.takeIf { it > 0L }
                ?: _studentProfile.value.id.toLongOrNull()?.takeIf { it > 0L }
                ?: return@withContext
            if (rawToken.isBlank()) return@withContext
            val resp = MeshNetworkClient.additionalEducationApi.getAeGroups(
                authToken = rawToken,
                studentId = studentId
            )
            if (resp.isSuccessful) {
                val root = resp.body()
                val arr = when {
                    root == null || root is JsonNull -> null
                    root is JsonArray -> root.jsonArray
                    root is JsonObject -> root.jsonObject.arr("items")
                        ?: root.jsonObject.arr("groups")
                        ?: root.jsonObject.arr("payload")
                    else -> null
                }
                val items = mutableListOf<AeGroupItem>()
                arr?.forEach { elem ->
                    if (elem !is JsonObject) return@forEach
                    val obj = elem.jsonObject
                    fun str(vararg keys: String): String {
                        for (k in keys) {
                            val v = obj.get(k)
                            if (v != null && v !is JsonNull) {
                                val s = v.jsonPrimitive.content.trim()
                                if (s.isNotBlank()) return s
                            }
                        }
                        return ""
                    }
                    val id = obj.longVal("id")
                        ?: obj.longVal("group_id")
                        ?: 0L
                    val name = str("name", "title", "group_name", "association_name")
                    if (name.isNotBlank() || id > 0L) {
                        items.add(
                            AeGroupItem(
                                id = id,
                                name = name.ifBlank { "Группа #$id" },
                                organizationName = str("organization_name", "school_name"),
                                address = str("address"),
                                teacherName = str("teacher_name", "teacher"),
                                scheduleText = str("schedule", "schedule_string")
                            )
                        )
                    }
                }
                _aeGroups.value = items
            }
        } catch (_: Exception) {
        }
    }

    suspend fun searchCircles(
        rawQuery: String,
        onlyOpen: Boolean? = null
    ): List<CircleItem> = withContext(Dispatchers.IO) {
        _isCircleSearching.value = true
        _circleSearchError.value = null
        try {
            val rawToken = sessionManager.authToken?.removePrefix("Bearer ")?.trim().orEmpty()
            if (rawToken.isBlank()) {
                _circleSearchError.value = "Требуется авторизация"
                return@withContext emptyList()
            }
            val bearerToken = "Bearer $rawToken"
            val trimmed = rawQuery.trim()
            val cleanedIdText = trimmed
                .removePrefix("#")
                .removePrefix("id:")
                .removePrefix("ID:")
                .trim()
            val numericId = cleanedIdText.toLongOrNull()?.takeIf { it > 0L }

            val combined = LinkedHashMap<Long, CircleItem>()

            if (numericId != null) {
                val byIdResp = runCatching {
                    MeshNetworkClient.circlesApi.getCirclesByIds(
                        token = bearerToken,
                        authToken = rawToken,
                        ids = numericId,
                        excludeScheduleSlots = false
                    )
                }.getOrNull()
                if (byIdResp?.isSuccessful == true) {
                    byIdResp.body()?.searchResItems?.forEach { item ->
                        combined[item.serviceId] = item
                    }
                }
            }

            if (numericId == null || cleanedIdText.length <= 5) {
                val textResp = runCatching {
                    MeshNetworkClient.circlesApi.searchCircles(
                        token = bearerToken,
                        authToken = rawToken,
                        body = CircleSearchRequest(
                            searchString = trimmed.takeIf { it.isNotBlank() },
                            searchResultLimit = CircleSearchLimit(1, 25),
                            isOpen = onlyOpen ?: if (trimmed.isBlank()) true else null,
                            excludeScheduleSlots = false
                        )
                    )
                }.getOrNull()
                if (textResp?.isSuccessful == true) {
                    textResp.body()?.searchResItems?.forEach { item ->
                        if (!combined.containsKey(item.serviceId)) {
                            combined[item.serviceId] = item
                        }
                    }
                } else if (combined.isEmpty() && textResp != null) {
                    _circleSearchError.value = "Ошибка поиска кружков (${textResp.code()})"
                }
            }

            val resultList = combined.values.toList()
            _circleSearchResults.value = resultList
            resultList
        } catch (e: Exception) {
            _circleSearchError.value = e.message ?: "Не удалось загрузить кружки"
            emptyList()
        } finally {
            _isCircleSearching.value = false
        }
    }

    suspend fun refreshMealsMenu() = withContext(Dispatchers.IO) {
        try {
            val rawToken = sessionManager.authToken?.removePrefix("Bearer ")?.trim().orEmpty()
            if (rawToken.isBlank()) return@withContext
            val bearerToken = "Bearer $rawToken"
            val mealsGuid = _studentProfile.value.contingentGuid.ifBlank { sessionManager.cachedProfile?.contingentGuid.orEmpty() }
            if (mealsGuid.isBlank()) return@withContext
            val todayStr = KmpDateHelpers.today().toString()
            val clientIdObjectJson = "{\"personId\":\"$mealsGuid\"}"
            val parsedMenu = mutableListOf<MealMenuItem>()

            val v3Complex = runCatching {
                MeshNetworkClient.mealsApi.getComplexMenu(bearerToken, "familymp", "diary-mobile", clientIdObjectJson, todayStr, todayStr, "in")
            }.getOrNull()
            if (v3Complex?.isSuccessful == true) {
                parseMealsMenuJson(v3Complex.body(), "Комплекс", todayStr, parsedMenu)
            } else {
                val v2Complex = runCatching {
                    MeshNetworkClient.mealsApi.getComplexMenuV2(bearerToken, "familymp", "diary-mobile", todayStr, mealsGuid)
                }.getOrNull()
                if (v2Complex?.isSuccessful == true) {
                    parseMealsMenuJson(v2Complex.body(), "Комплекс", todayStr, parsedMenu)
                }
            }

            val v3Buffet = runCatching {
                MeshNetworkClient.mealsApi.getBuffetMenu(bearerToken, "familymp", "diary-mobile", clientIdObjectJson, todayStr, todayStr, "in")
            }.getOrNull()
            if (v3Buffet?.isSuccessful == true) {
                parseMealsMenuJson(v3Buffet.body(), "Буфет", todayStr, parsedMenu)
            } else {
                val v2Buffet = runCatching {
                    MeshNetworkClient.mealsApi.getBuffetMenuV2(bearerToken, "familymp", "diary-mobile", todayStr, mealsGuid)
                }.getOrNull()
                if (v2Buffet?.isSuccessful == true) {
                    parseMealsMenuJson(v2Buffet.body(), "Буфет", todayStr, parsedMenu)
                }
            }

            if (parsedMenu.isNotEmpty()) {
                val updated = _mealsBalance.value.copy(menuItems = parsedMenu)
                _mealsBalance.value = updated
                sessionManager.cachedMealsBalance = updated
            }
        } catch (_: Exception) {}
    }

    private fun syncMarksIntoSchedule(
        summaries: List<SubjectSummary>,
        todayStr: String,
        tomorrowStr: String
    ) {
        val marksById = summaries
            .flatMap { it.marks }
            .filter { it.id.isNotBlank() }
            .associateBy { it.id }
        if (marksById.isEmpty()) return

        var changed = false
        val updatedWeek = _weekSchedule.value.mapValues { (_, lessons) ->
            lessons.map { lesson ->
                val updatedMarksList = lesson.marks.map { lm ->
                    val fresh = marksById[lm.id]
                    if (fresh != null && (fresh.value != lm.value || fresh.rawValue != lm.rawValue || fresh.isPoint != lm.isPoint)) {
                        changed = true
                        lm.copy(
                            value = fresh.value,
                            rawValue = fresh.rawValue,
                            isPoint = fresh.isPoint,
                            pointDate = fresh.pointDate,
                            isPointCorrected = fresh.isPointCorrected,
                            hasCorrection = fresh.hasCorrection
                        )
                    } else lm
                }
                val primaryId = lesson.markId?.toString()
                val freshPrimary = primaryId?.let { marksById[it] } ?: updatedMarksList.firstOrNull()
                if (freshPrimary != null && (freshPrimary.value != (lesson.mark ?: 0) || freshPrimary.rawValue != lesson.rawMark || freshPrimary.isPoint != lesson.isPoint)) {
                    changed = true
                    lesson.copy(
                        mark = if (freshPrimary.isPoint) null else freshPrimary.value.takeIf { it > 0 },
                        rawMark = freshPrimary.rawValue,
                        isPoint = freshPrimary.isPoint,
                        pointDate = freshPrimary.pointDate,
                        marks = updatedMarksList
                    )
                } else if (updatedMarksList != lesson.marks) {
                    lesson.copy(marks = updatedMarksList)
                } else {
                    lesson
                }
            }
        }
        if (changed) {
            _weekSchedule.value = updatedWeek
            sessionManager.cachedWeekSchedule = updatedWeek
            _scheduleToday.value = updatedWeek[todayStr].orEmpty()
            _scheduleTomorrow.value = updatedWeek[tomorrowStr].orEmpty()
            sessionManager.cachedScheduleToday = _scheduleToday.value
            sessionManager.cachedScheduleTomorrow = _scheduleTomorrow.value
        }
    }

    private fun mergeScheduleWeekAndCache(
        eventMap: Map<String, List<LessonScheduleItem>>,
        todayStr: String,
        tomorrowStr: String
    ) {
        if (eventMap.isEmpty()) return
        val cutoffStr = KmpDateHelpers.today().minus(21, DateTimeUnit.DAY).toString()
        val merged = _weekSchedule.value
            .filterKeys { it >= cutoffStr }
            .toMutableMap()
        eventMap.forEach { (dateKey, lessons) ->
            merged[dateKey] = deduplicateDayLessons(lessons)
        }
        _weekSchedule.value = merged
        sessionManager.cachedWeekSchedule = merged
        _scheduleToday.value = merged[todayStr].orEmpty()
        _scheduleTomorrow.value = merged[tomorrowStr].orEmpty()
        sessionManager.cachedScheduleToday = _scheduleToday.value
        sessionManager.cachedScheduleTomorrow = _scheduleTomorrow.value
    }

    fun loadCachedData() {
        cacheScope.launch {
            loadCachedDataInternal()
        }
    }

    private fun loadCachedDataInternal() {
        val todayDate = KmpDateHelpers.today()
        val todayStr = todayDate.toString()
        val tomorrowStr = todayDate.plus(1, DateTimeUnit.DAY).toString()
        val cutoffStr = todayDate.minus(21, DateTimeUnit.DAY).toString()

        sessionManager.cachedProfile?.let { _studentProfile.value = it }
        sessionManager.cachedWeekSchedule?.let { cachedWeek ->
            val normalizedWeek = cachedWeek
                .filterKeys { it >= cutoffStr }
                .mapValues { (_, lessons) ->
                    deduplicateDayLessons(lessons).map { l ->
                        val (nFiles, nTests) = partitionTestAndFileMaterials(l.fileMaterials, l.testMaterials)
                        l.copy(fileMaterials = nFiles, testMaterials = nTests)
                    }
                }
            _weekSchedule.value = normalizedWeek
        }
        val weekFromCache = _weekSchedule.value
        if (weekFromCache.containsKey(todayStr)) {
            _scheduleToday.value = weekFromCache[todayStr].orEmpty()
        } else {
            sessionManager.cachedScheduleToday?.let { today ->
                val validToday = today.filter { it.date.isBlank() || it.date == todayStr }
                _scheduleToday.value = deduplicateDayLessons(validToday).map { l ->
                    val (nFiles, nTests) = partitionTestAndFileMaterials(l.fileMaterials, l.testMaterials)
                    l.copy(fileMaterials = nFiles, testMaterials = nTests)
                }
            }
        }
        if (weekFromCache.containsKey(tomorrowStr)) {
            _scheduleTomorrow.value = weekFromCache[tomorrowStr].orEmpty()
        } else {
            sessionManager.cachedScheduleTomorrow?.let { tomorrow ->
                val validTomorrow = tomorrow.filter { it.date.isBlank() || it.date == tomorrowStr }
                _scheduleTomorrow.value = deduplicateDayLessons(validTomorrow).map { l ->
                    val (nFiles, nTests) = partitionTestAndFileMaterials(l.fileMaterials, l.testMaterials)
                    l.copy(fileMaterials = nFiles, testMaterials = nTests)
                }
            }
        }
        sessionManager.cachedHomeworkList?.let { cachedHw ->
            _homeworkList.value = cachedHw.map { hw ->
                val (nFiles, nTests) = partitionTestAndFileMaterials(hw.teacherFiles, hw.testMaterials)
                hw.copy(
                    teacherFiles = nFiles,
                    testMaterials = nTests,
                    hasDigitalTest = hw.hasDigitalTest || nTests.isNotEmpty()
                )
            }
        }
        sessionManager.cachedSubjectSummaries?.let { _subjectSummaries.value = it }
        sessionManager.cachedGamificationProfile?.let { cached ->
            if (cached.coinsCount != 999999999) {
                realCoinsCount = cached.coinsCount
            }
            _gamificationProfile.value = cached.copy(
                infiniteStarsOverride = sessionManager.infiniteStarsOverride,
                coinsCount = if (cached.coinsCount == 999999999) (realCoinsCount ?: 0) else cached.coinsCount
            )
        }
        sessionManager.cachedStarLeaders?.let { _starLeaders.value = it }
        sessionManager.cachedClassmates?.let { _classmates.value = it }
        sessionManager.cachedWorks?.let { _works.value = it }
        sessionManager.cachedRewards?.let { _rewards.value = it }
        sessionManager.cachedProfileRewards?.let { _profileRewards.value = it }
        sessionManager.cachedMealsBalance?.let { _mealsBalance.value = it }
        sessionManager.cachedRatingInfo?.let {
            _ratingInfo.value = it
        }
        val cachedRanks = sessionManager.cachedAcademicClassRanks
        if (!cachedRanks.isNullOrEmpty()) {
            val myGuid = sessionManager.cachedProfile?.contingentGuid.orEmpty()
            _academicClassRanks.value = sortServerRankItems(cachedRanks, myGuid)
        }
        sessionManager.cachedAttendance?.let { _attendance.value = it }
        sessionManager.cachedPeriodsSchedules?.let { raw ->
            val sanitized = sanitizePeriodSchedule(raw)
            _periodsSchedules.value = sanitized
            val vacs = calculateVacationPeriods(sanitized)
            _vacationPeriods.value = vacs
            _upcomingVacation.value = vacs.find { v -> v.isCurrent || v.isUpcoming }
        }
        sessionManager.cachedCorePeriods?.let { cachedCore ->
            _corePeriods.value = cachedCore
        }
        sessionManager.cachedPortfolioAchievements?.let { _portfolioAchievements.value = it }
        sessionManager.cachedPortfolioDiagnostics?.let { cached ->
            val valid = cached.filter { it.id > 0L || it.percent > 0.0 || it.resultMark > 0 }
            if (valid.isNotEmpty()) _portfolioDiagnostics.value = valid
        }
        sessionManager.cachedGovExams?.let { _govExams.value = it }
        sessionManager.cachedEgeOgeExams?.let { _egeOgeExams.value = it }
        sessionManager.cachedCollegeStudentCard?.let { _collegeStudentCard.value = it }
        sessionManager.cachedCollegeStudentCardQr?.let { _collegeStudentCardQr.value = it }
        sessionManager.cachedCollegeAttestations?.let { _collegeAttestations.value = it }
        sessionManager.cachedEventsFeed?.let { cached ->
            _eventsFeed.value = cached.map { item ->
                if (item.datetime.isNotBlank()) {
                    item.copy(formattedTime = formatFeedEventDateTime(item.datetime))
                } else {
                    item
                }
            }
        }
    }

    suspend fun saveAuthToken(token: String) {
        sessionManager.clearCache()
        launchUrlCache.clear()
        materialToHomeworkEntryCache.clear()
        entryStudentToHomeworkEntryCache.clear()
        challengeToMaterialEntryCache.clear()
        lastUnauthorizedNotifyMs = 0L
        MeshNetworkClient.resetAuthState()
        val clean = ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(token)
        sessionManager.authToken = clean
        clearToEmpty()
        fetchRemoteData(forceRefresh = true)
    }

    private fun clearToEmpty() {
        launchUrlCache.clear()
        materialToHomeworkEntryCache.clear()
        entryStudentToHomeworkEntryCache.clear()
        challengeToMaterialEntryCache.clear()
        _studentProfile.value = StudentProfile()
        _weekSchedule.value = emptyMap()
        _scheduleToday.value = emptyList()
        _scheduleTomorrow.value = emptyList()
        _homeworkList.value = emptyList()
        _subjectSummaries.value = emptyList()
        _gamificationProfile.value = GamificationProfile()
        _starLeaders.value = emptyList()
        _classmates.value = emptyList()
        _rewards.value = emptyList()
        _profileRewards.value = emptyList()
        _works.value = emptyList()
        _mealsBalance.value = MealsBalance()
        _ratingInfo.value = RatingInfo()
        _attendance.value = AttendanceSummary()
        _portfolioAchievements.value = emptyList()
        _portfolioDiagnostics.value = emptyList()
        _govExams.value = emptyList()
        _egeOgeExams.value = emptyList()
        _collegeStudentCard.value = null
        _collegeStudentCardQr.value = null
        _collegeStudentCardNotFound.value = false
        _collegeStudentCardError.value = null
        _collegeAttestations.value = emptyMap()
        _collegeAttestationError.value = null
        // Не оставляем демо/прошлогодние «Учебные навыки» после входа:
        // иначе первый экран показывает 2025-2026 и не запрашивает новый год.
        _softSkillsState.value = SoftSkillsUiState()
    }

    private val fetchStateMutex = Mutex()
    @Volatile
    private var isFetchingRemote = false
    private var pendingForceRefresh = false

    /**
     * Лёгкое фоновое обновление только оценок (отдельный поток раз в 2 мин).
     */
    suspend fun refreshMarksOnly() = withContext(Dispatchers.IO) {
        if (isFetchingRemote || !sessionManager.isLoggedIn) return@withContext
        if (RegionRegistry.currentRegion.isGosuslugiProvider) {
            fetchGosuslugiRemoteDataInternal()
            return@withContext
        }

        val dynamicStudentId = sessionManager.studentId
        val dynamicProfileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val rawToken = sessionManager.authToken?.takeIf { it.isNotBlank() } ?: return@withContext
        val bearerToken = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
        if (dynamicStudentId <= 0L) return@withContext
        runCatching {
            val marksResp = MeshNetworkClient.familyMobileApi.getSubjectMarksShort(
                bearerToken,
                dynamicProfileId,
                RegionRegistry.currentRegion.mesSubsystem,
                "diary-mobile",
                dynamicStudentId,
                "no-cache"
            )
            if (marksResp.isSuccessful && marksResp.body()?.payload != null) {
                val subjectsList = marksResp.body()!!.payload.orEmpty()
                val oldMap = _subjectSummaries.value.associateBy { it.subject }
                val summaries = subjectsList.map { subj ->
                    val sName = subj.subjectName ?: ""
                    val sId = subj.subjectId ?: 0L
                    val rawMarks = subj.marks.orEmpty().ifEmpty { subj.periods.orEmpty().flatMap { it.marks.orEmpty() } }
                    val mapped = rawMarks.map { m ->
                        val rawStr = m.value?.trim() ?: ""
                        val isPt = m.isPoint == true || !m.pointDate.isNullOrBlank() || rawStr.endsWith(".") || rawStr == "."
                        val cleanStr = rawStr.removeSuffix(".").removeSuffix("*").trim()
                        val cleanVal = cleanStr.toIntOrNull() ?: 0
                        val isPtCorrected = rawStr.contains("*") || rawStr.endsWith("*")
                        MarkItem(
                            id = m.id?.toString() ?: "",
                            subject = sName,
                            subjectId = sId,
                            value = cleanVal,
                            rawValue = rawStr,
                            isPoint = isPt,
                            pointDate = m.pointDate,
                            weight = m.weight ?: 1.0,
                            date = m.date ?: "",
                            topic = m.controlFormName ?: m.comment ?: "",
                            isExam = m.isExam == true,
                            controlFormName = m.controlFormName,
                            comment = m.comment,
                            createdAt = m.date,
                            isPointCorrected = isPtCorrected,
                            hasCorrection = isPtCorrected,
                            scale = MarkScale.fromValuesJson(m.values)
                        )
                    }.distinctBy { it.id.ifBlank { "${it.date}_${it.rawValue}_${it.topic}" } }
                    val prev = oldMap[sName]
                    val prevMarks = prev?.marks.orEmpty()
                    val finalMarks = if (mapped.isNotEmpty()) {
                        val mappedIds = mapped.mapNotNull { it.id.takeIf(String::isNotBlank) }.toHashSet()
                        val minMappedDate = mapped
                            .mapNotNull { it.date.substringBefore("T").trim().takeIf(String::isNotBlank) }
                            .minOrNull()
                        val preservedOlder = prevMarks.filter { oldM ->
                            val notInMapped = oldM.id.isBlank() || oldM.id !in mappedIds
                            val oldDate = oldM.date.substringBefore("T").trim()
                            notInMapped && (minMappedDate == null || (oldDate.isNotBlank() && oldDate < minMappedDate))
                        }
                        (mapped + preservedOlder)
                            .distinctBy { it.id.ifBlank { "${it.date}_${it.rawValue}_${it.topic}" } }
                            .sortedWith(
                                compareByDescending<MarkItem> { it.createdAt ?: it.date }
                                    .thenByDescending { it.id.toLongOrNull() ?: 0L }
                            )
                    } else {
                        prevMarks
                    }
                    val reportedAverage = subj.average?.replace(",", ".")?.toDoubleOrNull()?.takeIf { it > 0.0 }
                    val avg = reportedAverage ?: MarkScale.average(finalMarks, weighted = true).value
                    SubjectSummary(
                        subject = sName,
                        subjectId = if (sId > 0L) sId else (prev?.subjectId ?: 0L),
                        averageMark = avg,
                        serverAverage = reportedAverage,
                        marks = finalMarks,
                        periods = prev?.periods.orEmpty(),
                        targetMark = prev?.targetMark ?: 4.60,
                        finalMark = prev?.finalMark
                    )
                }
                if (summaries.isNotEmpty()) {
                    val oldSummaries = _subjectSummaries.value
                    _subjectSummaries.value = summaries
                    sessionManager.cachedSubjectSummaries = summaries
                }
            }
        }
    }

    suspend fun fetchRemoteData(
        forceRefresh: Boolean = false,
        onCriticalDataReady: (() -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val shouldStart = fetchStateMutex.withLock {
            if (isFetchingRemote) {
                if (forceRefresh) {
                    pendingForceRefresh = true
                }
                false
            } else {
                isFetchingRemote = true
                true
            }
        }
        if (!shouldStart) return@withContext
        try {
            fetchRemoteDataInternal(
                forceRefresh = forceRefresh,
                onCriticalDataReady = onCriticalDataReady
            )
            while (true) {
                val hasPending = fetchStateMutex.withLock {
                    val pending = pendingForceRefresh
                    pendingForceRefresh = false
                    pending
                }
                if (!hasPending) break
                fetchRemoteDataInternal(forceRefresh = true)
            }
            _isOffline.value = false
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            _isOffline.value = shouldMarkOffline(failure)
            runCatching {
                ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                    "REMOTE_REFRESH",
                    failure::class.simpleName ?: "Exception"
                )
            }
        } finally {
            fetchStateMutex.withLock {
                isFetchingRemote = false
            }
        }
    }

    private fun shouldMarkOffline(failure: Throwable): Boolean {
        var cur: Throwable? = failure
        var depth = 0
        while (cur != null && depth < 8) {
            val name = cur::class.simpleName.orEmpty()
            val msg = cur.message.orEmpty()
            if (name.contains("Timeout", ignoreCase = true) ||
                name.contains("Connect", ignoreCase = true) ||
                name.contains("UnknownHost", ignoreCase = true) ||
                name.contains("UnresolvedAddress", ignoreCase = true) ||
                name.contains("NoRouteToHost", ignoreCase = true) ||
                name.contains("Socket", ignoreCase = true) ||
                msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("Failed to connect", ignoreCase = true) ||
                msg.contains("Network is unreachable", ignoreCase = true) ||
                msg.contains("Software caused connection abort", ignoreCase = true)
            ) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    private val gosuslugiApi by lazy {
        ru.mesh.expressive.data.remote.GosuslugiApiClient.create(sessionManager)
    }

    private val esiaProfileApi by lazy {
        ru.mesh.expressive.data.remote.GosuslugiApiClient.createEsiaProfileApi(sessionManager)
    }

    private val gosuslugiAuth by lazy {
        ru.mesh.expressive.data.remote.GosuslugiAuthManager(sessionManager)
    }

    private suspend fun <T> executeGosuslugiWithRefresh(
        call: suspend () -> ApiResponse<T>
    ): ApiResponse<T> {
        val first = call()
        if (first.code() == 401) {
            val refreshRes = gosuslugiAuth.refreshSession()
            if (refreshRes.isSuccess) {
                val second = call()
                if (second.code() != 401) return second
            }
            val esiaRes = gosuslugiAuth.refreshSession(forceEsiaRefresh = true)
            if (esiaRes.isSuccess) {
                val third = call()
                if (third.code() != 401) return third
            }
            notifyUnauthorized()
        }
        return first
    }

    private suspend fun fetchRemoteDataInternal(
        forceRefresh: Boolean = false,
        onCriticalDataReady: (() -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        if (ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isGosuslugiProvider) {
            fetchGosuslugiRemoteDataInternal()
            return@withContext
        }
        val rawToken = sessionManager.authToken
        if (rawToken.isNullOrBlank()) {
            return@withContext
        }

        var cleanToken = ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(rawToken)
        if (ru.mesh.expressive.data.local.TokenUtils.isJwtExpired(cleanToken)) {
            val outcome = refreshTokenWithOutcome(failedToken = cleanToken)
            val refreshed = outcome.newToken
                ?.let { ru.mesh.expressive.data.local.TokenUtils.normalizeRawToken(it) }
                ?.takeIf { it.isNotBlank() }
            if (refreshed != null) {
                cleanToken = refreshed
            } else if (outcome.networkError) {
                _isOffline.value = true
                return@withContext
            } else {
                notifyUnauthorized()
                return@withContext
            }
        }
        fun currentRawAndBearer(): Pair<String, String> {
            val latest = sessionManager.authToken?.trim().orEmpty()
            val cleaned = if (latest.startsWith("Bearer ", ignoreCase = true)) {
                latest.substring(7).trim()
            } else {
                latest
            }.ifBlank { cleanToken }
            return cleaned to "Bearer $cleaned"
        }

        val bearerToken = "Bearer $cleanToken"

        val todayLocal = KmpDateHelpers.today()
        val todayStr = todayLocal.toString()
        val yesterdayStr = todayLocal.minus(1, DateTimeUnit.DAY).toString()
        val tomorrowStr = todayLocal.plus(1, DateTimeUnit.DAY).toString()
        val weekAgoStr = todayLocal.minus(7, DateTimeUnit.DAY).toString()
        val twoWeeksAheadStr = todayLocal.plus(14, DateTimeUnit.DAY).toString()

        val mondayLocal = KmpDateHelpers.mondayOfCurrentWeek()
        val mondayStr = mondayLocal.toString()
        val twoWeeksSundayStr = mondayLocal.plus(20, DateTimeUnit.DAY).toString()

        var dynamicProfileId = sessionManager.profileId.toLongOrNull() ?: 0L
        var dynamicStudentId = sessionManager.studentId
        var dynamicPersonId = sessionManager.personId

        // 1. Получение профиля (Mobile API / Profile Info)
        try {
            fun orderCandidates(items: List<ProfileInfoItemDTO>?): List<ProfileInfoItemDTO> {
                if (items.isNullOrEmpty()) return emptyList()
                return items.filter { it.id != 0L }
                    .sortedBy { item ->
                        when {
                            item.type.equals("StudentProfile", ignoreCase = true) -> 0
                            item.type.equals("ParentProfile", ignoreCase = true) -> 1
                            else -> 2
                        }
                    }
                    .distinctBy { "${it.id}_${it.type.orEmpty()}" }
            }

            fun roleIdFor(profile: ProfileInfoItemDTO?, isCollege: Boolean): String {
                return if (profile?.type.equals("ParentProfile", ignoreCase = true)) {
                    "2"
                } else if (isCollege) {
                    "32"
                } else {
                    "1"
                }
            }

            fun candidateRolesFor(profile: ProfileInfoItemDTO?, rawToken: String, isCollege: Boolean): List<String> {
                val jwtRoles = ru.mesh.expressive.data.local.TokenUtils.extractRoleIds(rawToken)
                val primary = roleIdFor(profile, isCollege)
                val defaults = if (isCollege) listOf("32", "2", "1") else listOf("1", "2")
                return (listOf(primary) + jwtRoles + defaults)
                    .filter { it == "1" || it == "2" || it == "32" }
                    .distinct()
            }

            fun applyRoleId(roleId: String): Boolean {
                val normalized = if (roleId == "2" || roleId == "1") roleId else "32"
                val changed = normalized != sessionManager.collegeRoleId
                if (changed) {
                    sessionManager.collegeRoleId = normalized
                } else {
                    RegionRegistry.setCollegeRoleId(normalized)
                }
                return changed
            }

            fun hasUsableProfileBody(resp: ApiResponse<WebProfileResponse>): Boolean {
                val body = resp.body() ?: return false
                return !body.children.isNullOrEmpty() || body.profile != null
            }

            suspend fun probeProfileCandidates(
                candidates: List<ProfileInfoItemDTO>,
                fallbackProfileId: Long,
                isCollege: Boolean
            ): Pair<ApiResponse<WebProfileResponse>, Long>? {
                val (latestRaw, latestBearer) = currentRawAndBearer()
                val idsToTry = candidates.ifEmpty {
                    listOfNotNull(fallbackProfileId.takeIf { it > 0L }?.let { ProfileInfoItemDTO(id = it, type = null) })
                }
                val preferredRoleId = idsToTry.firstOrNull()
                    ?.let { candidateRolesFor(it, latestRaw, isCollege).firstOrNull() }
                    ?: sessionManager.collegeRoleId
                var lastNonEmptyFailure: Pair<ApiResponse<WebProfileResponse>, Long>? = null
                for (cand in idsToTry) {
                    for (roleId in candidateRolesFor(cand, latestRaw, isCollege)) {
                        applyRoleId(roleId)
                        val resp = MeshNetworkClient.familyMobileApi.getMobileProfile(
                            token = latestBearer,
                            profileId = cand.id,
                            skipUnauthNotify = "1"
                        )
                        if (resp.isSuccessful && hasUsableProfileBody(resp)) {
                            return resp to cand.id
                        }
                        lastNonEmptyFailure = resp to cand.id
                        if (resp.code() != 401 && resp.code() != 403) break
                    }
                }
                applyRoleId(preferredRoleId)
                return lastNonEmptyFailure
            }

            val (initRaw, initBearer) = currentRawAndBearer()
            var cachedCandidates: List<ProfileInfoItemDTO> = emptyList()
            if (dynamicProfileId == 0L) {
                try {
                    val infoResp = if (RegionRegistry.currentRegion.isCollege) {
                        MeshNetworkClient.profileInfoApi.getCollegeProfileInfo(initBearer, initRaw)
                    } else {
                        MeshNetworkClient.profileInfoApi.getProfileInfo(initBearer, initRaw)
                    }
                    if (infoResp.isSuccessful && !infoResp.body().isNullOrEmpty()) {
                        cachedCandidates = orderCandidates(infoResp.body())
                        val firstProfile = cachedCandidates.firstOrNull()
                        if (firstProfile != null) {
                            dynamicProfileId = firstProfile.id
                            sessionManager.profileId = dynamicProfileId.toString()
                            applyRoleId(roleIdFor(firstProfile, RegionRegistry.currentRegion.isCollege))
                        }
                    }
                } catch (_: Exception) {}
                if (dynamicProfileId == 0L && !RegionRegistry.currentRegion.isCollege) {
                    try {
                        val fallbackInfoResp = MeshNetworkClient.profileInfoApi.getCollegeProfileInfo(initBearer, initRaw)
                        if (fallbackInfoResp.isSuccessful && !fallbackInfoResp.body().isNullOrEmpty()) {
                            val collegeCandidates = orderCandidates(fallbackInfoResp.body())
                            val firstProfile = collegeCandidates.firstOrNull()
                            if (firstProfile != null) {
                                cachedCandidates = collegeCandidates
                                dynamicProfileId = firstProfile.id
                                sessionManager.profileId = dynamicProfileId.toString()
                                sessionManager.selectedRegionId = RegionRegistry.REGION_MOSCOW_COLLEGE
                                RegionRegistry.setActiveRegion(RegionRegistry.REGION_MOSCOW_COLLEGE)
                                applyRoleId(roleIdFor(firstProfile, isCollege = true))
                            }
                        }
                    } catch (_: Exception) {}
                }
            }

            var mobileProfileResp = MeshNetworkClient.familyMobileApi.getMobileProfile(
                token = currentRawAndBearer().second,
                profileId = dynamicProfileId,
                skipUnauthNotify = "1"
            )
            if (!mobileProfileResp.isSuccessful || !hasUsableProfileBody(mobileProfileResp)) {
                try {
                    val (curRaw, curBearer) = currentRawAndBearer()
                    val infoResp = if (RegionRegistry.currentRegion.isCollege) {
                        MeshNetworkClient.profileInfoApi.getCollegeProfileInfo(curBearer, curRaw)
                    } else {
                        MeshNetworkClient.profileInfoApi.getProfileInfo(curBearer, curRaw)
                    }
                    if (infoResp.isSuccessful && !infoResp.body().isNullOrEmpty()) {
                        val candidates = orderCandidates(infoResp.body())
                        val probed = probeProfileCandidates(candidates, dynamicProfileId, RegionRegistry.currentRegion.isCollege)
                        if (probed != null && probed.first.isSuccessful && hasUsableProfileBody(probed.first)) {
                            mobileProfileResp = probed.first
                            if (probed.second != dynamicProfileId) {
                                dynamicProfileId = probed.second
                                sessionManager.profileId = probed.second.toString()
                                dynamicStudentId = 0L
                                dynamicPersonId = 0L
                            }
                        } else if (probed != null) {
                            mobileProfileResp = probed.first
                        }
                    }
                } catch (_: Exception) {}
            }

            // Автодетект Колледжа МЭШ (СПО), если пользователь вошёл с дефолтным регионом Москва (77),
            // но школьный профиль не найден или пуст
            if (RegionRegistry.currentRegion.rgn == RegionRegistry.REGION_MOSCOW &&
                (!mobileProfileResp.isSuccessful || mobileProfileResp.body()?.children.isNullOrEmpty())
            ) {
                val prevRoleId = sessionManager.collegeRoleId
                val prevProfileId = dynamicProfileId
                try {
                    RegionRegistry.setActiveRegion(RegionRegistry.REGION_MOSCOW_COLLEGE)
                    val (curRaw, curBearer) = currentRawAndBearer()
                    val collegeInfoResp = MeshNetworkClient.profileInfoApi.getCollegeProfileInfo(curBearer, curRaw)
                    val collegeCandidates = if (collegeInfoResp.isSuccessful) {
                        orderCandidates(collegeInfoResp.body())
                    } else {
                        emptyList()
                    }
                    val probedCollege = probeProfileCandidates(collegeCandidates, dynamicProfileId, isCollege = true)
                    val collegeMobileResp = probedCollege?.first
                    val hasCollegeMobileSuccess = collegeMobileResp != null && collegeMobileResp.isSuccessful && hasUsableProfileBody(collegeMobileResp)
                    val resolvedCollegeId = if (hasCollegeMobileSuccess) {
                        probedCollege!!.second
                    } else {
                        collegeCandidates.firstOrNull()?.id ?: dynamicProfileId
                    }
                    if (hasCollegeMobileSuccess || collegeCandidates.isNotEmpty()) {
                        val matchedRoleId = RegionRegistry.collegeRoleId
                        if (resolvedCollegeId != prevProfileId && resolvedCollegeId > 0L) {
                            dynamicStudentId = 0L
                            dynamicPersonId = 0L
                            sessionManager.clearSessionIdentity(clearProfileId = false)
                            _studentProfile.value = StudentProfile()
                        }
                        sessionManager.collegeRoleId = matchedRoleId
                        if (resolvedCollegeId > 0L) {
                            dynamicProfileId = resolvedCollegeId
                            sessionManager.profileId = resolvedCollegeId.toString()
                        }
                        sessionManager.selectedRegionId = RegionRegistry.REGION_MOSCOW_COLLEGE
                        if (collegeMobileResp != null) {
                            mobileProfileResp = collegeMobileResp
                        }
                        ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                            "COLLEGE_AUTO",
                            "Auto-switched region to MOSCOW_COLLEGE (profileId=$resolvedCollegeId, role=${RegionRegistry.collegeRoleId}, mobileOk=$hasCollegeMobileSuccess, ${ru.mesh.expressive.data.local.TokenUtils.describeJwtForDiagnostics(curRaw)})"
                        )
                    } else {
                        sessionManager.collegeRoleId = prevRoleId
                        RegionRegistry.setActiveRegion(RegionRegistry.REGION_MOSCOW)
                    }
                } catch (_: Exception) {
                    sessionManager.collegeRoleId = prevRoleId
                    RegionRegistry.setActiveRegion(RegionRegistry.REGION_MOSCOW)
                }
            }

            var collegeProfEduHealthy = false
            if (RegionRegistry.currentRegion.isCollege && mobileProfileResp.code() == 401) {
                val (curRaw, curBearer) = currentRawAndBearer()
                try {
                    val infoResp = MeshNetworkClient.profileInfoApi.getCollegeProfileInfo(curBearer, curRaw)
                    if (infoResp.isSuccessful && !infoResp.body().isNullOrEmpty()) {
                        collegeProfEduHealthy = true
                    }
                    val infoSummary = infoResp.body()?.joinToString(",") { "${it.id}:${it.type}" } ?: "null"
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "AUTH_PROBE",
                        "College profile_info -> HTTP ${infoResp.code()} [$infoSummary]"
                    )
                } catch (e: Exception) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log("AUTH_PROBE", "College profile_info err: ${e::class.simpleName}")
                }

                try {
                    val ayResp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.ejCoreExtendedApi.getAcademicYears(
                        token = curBearer,
                        profileId = dynamicProfileId
                    )
                    if (ayResp.isSuccessful) collegeProfEduHealthy = true
                    val aySnippet = ayResp.body()?.toString()?.take(80) ?: ayResp.errorBodyString()?.take(80) ?: ""
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "AUTH_PROBE",
                        "College profeducation/academic_years -> HTTP ${ayResp.code()} $aySnippet"
                    )
                } catch (e: Exception) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log("AUTH_PROBE", "College profeducation/academic_years err: ${e::class.simpleName}")
                }

                try {
                    val psResp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.ejCoreExtendedApi.getCorePeriodsSchedules(
                        token = curBearer,
                        profileId = dynamicProfileId,
                        studentProfileId = dynamicProfileId
                    )
                    if (psResp.isSuccessful) collegeProfEduHealthy = true
                    val psCount = psResp.body()?.size ?: -1
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "AUTH_PROBE",
                        "College profeducation/periods_schedules -> HTTP ${psResp.code()} size=$psCount"
                    )
                } catch (e: Exception) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log("AUTH_PROBE", "College profeducation/periods_schedules err: ${e::class.simpleName}")
                }

                val workarounds = listOf("1" to null, null to "familymp", "1" to "familymp")
                for ((tryAuthToken, trySubsystem) in workarounds) {
                    try {
                        val probeResp = MeshNetworkClient.familyMobileApi.getMobileProfile(
                            token = curBearer,
                            profileId = dynamicProfileId,
                            skipUnauthNotify = "1",
                            forceAuthToken = tryAuthToken,
                            forceSubsystem = trySubsystem
                        )
                        val body = probeResp.body()
                        val childrenCnt = body?.children?.size ?: 0
                        val profId = body?.profile?.id
                        ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                            "AUTH_PROBE",
                            "College mobile probe (authToken=${tryAuthToken == "1"}, sub=${trySubsystem ?: "familypom"}, pid=$dynamicProfileId, role=${RegionRegistry.collegeRoleId}) -> HTTP ${probeResp.code()} children=$childrenCnt profId=$profId"
                        )
                        if (probeResp.isSuccessful && childrenCnt > 0) {
                            RegionRegistry.collegeForceAuthToken = (tryAuthToken == "1")
                            RegionRegistry.collegeMobileSubsystemOverride = trySubsystem
                            mobileProfileResp = probeResp
                            break
                        }
                    } catch (_: Exception) {}
                }

                if (collegeProfEduHealthy && dynamicProfileId > 0L && (!mobileProfileResp.isSuccessful || mobileProfileResp.body()?.children.isNullOrEmpty())) {
                    if (dynamicStudentId == 0L) {
                        dynamicStudentId = dynamicProfileId
                        sessionManager.studentId = dynamicProfileId
                    }
                    if (dynamicPersonId == 0L) {
                        dynamicPersonId = dynamicProfileId
                        sessionManager.personId = dynamicProfileId
                    }
                    val jwtGuid = ru.mesh.expressive.data.local.TokenUtils.extractPersonGuid(curRaw)
                    val curProf = _studentProfile.value
                    val nextProf = curProf.copy(
                        id = curProf.id.ifBlank { dynamicProfileId.toString() },
                        personId = if (curProf.personId == 0L) dynamicProfileId else curProf.personId,
                        contingentGuid = curProf.contingentGuid.ifBlank { jwtGuid ?: "" }
                    )
                    _studentProfile.value = nextProf
                    sessionManager.cachedProfile = nextProf
                }
            }

            if (!mobileProfileResp.isSuccessful || mobileProfileResp.body() == null) {
                val (curRaw, curBearer) = currentRawAndBearer()
                try {
                    val webProfileResp = MeshNetworkClient.familyWebApi.getProfile(
                        token = curRaw,
                        profileId = dynamicProfileId,
                        bearerToken = curBearer,
                        skipUnauthNotify = "1"
                    )
                    val webChildren = webProfileResp.body()?.children?.size ?: 0
                    val webProfId = webProfileResp.body()?.profile?.id
                    if (webProfileResp.isSuccessful && webProfileResp.body() != null && (!RegionRegistry.currentRegion.isCollege || webChildren > 0)) {
                        if (mobileProfileResp.code() == 401) {
                            ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                                "AUTH_PROBE",
                                "mobile 401 while web 200 (rgn=${RegionRegistry.currentRegion.rgn}, college=${RegionRegistry.currentRegion.isCollege}, pid=$dynamicProfileId, webChildren=$webChildren, webProfId=$webProfId, role=${RegionRegistry.collegeRoleId}, ${ru.mesh.expressive.data.local.TokenUtils.describeJwtForDiagnostics(curRaw)})"
                            )
                        }
                        mobileProfileResp = webProfileResp
                    } else if ((mobileProfileResp.code() == 401 || webProfileResp.code() == 401) && !collegeProfEduHealthy) {
                        val prefix = if (RegionRegistry.currentRegion.isCollege) "College profile 401" else "Profile 401"
                        ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                            "AUTH_PROBE",
                            "$prefix (rgn=${RegionRegistry.currentRegion.rgn}, pid=$dynamicProfileId, webHttp=${webProfileResp.code()}, webChildren=$webChildren, webProfId=$webProfId, role=${RegionRegistry.collegeRoleId}, ${ru.mesh.expressive.data.local.TokenUtils.describeJwtForDiagnostics(curRaw)})"
                        )
                        notifyUnauthorized()
                    }
                } catch (_: Exception) {
                    if (mobileProfileResp.code() == 401 && !collegeProfEduHealthy) {
                        val prefix = if (RegionRegistry.currentRegion.isCollege) "College profile 401" else "Profile 401"
                        ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                            "AUTH_PROBE",
                            "$prefix (rgn=${RegionRegistry.currentRegion.rgn}, pid=$dynamicProfileId, role=${RegionRegistry.collegeRoleId}, ${ru.mesh.expressive.data.local.TokenUtils.describeJwtForDiagnostics(curRaw)})"
                        )
                        notifyUnauthorized()
                    }
                }
            }

            val profileResp = mobileProfileResp

            if (profileResp.isSuccessful && profileResp.body() != null) {
                val body = profileResp.body()!!
                val prof = body.profile
                val childrenSummaries = body.children.mapNotNull { c ->
                    val cid = c.id?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    ChildProfileSummary(
                        id = cid,
                        firstName = c.firstName.orEmpty(),
                        lastName = c.lastName.orEmpty(),
                        middleName = c.middleName.orEmpty(),
                        className = c.className.orEmpty(),
                        schoolName = c.school?.shortName ?: c.school?.name.orEmpty()
                    )
                }
                if (childrenSummaries.isNotEmpty()) {
                    _childrenList.value = childrenSummaries
                    sessionManager.cachedChildrenList = childrenSummaries
                }
                val isParent = RegionRegistry.collegeRoleId == "2" ||
                    body.children.size > 1 ||
                    (prof?.id != null && body.children.isNotEmpty() && prof.id != body.children.first().id)
                _isParentAccount.value = isParent
                sessionManager.isParentAccount = isParent

                val savedChildId = sessionManager.selectedChildId?.toLongOrNull()
                val child = body.children.firstOrNull { it.id == savedChildId }
                    ?: body.children.firstOrNull()
                if (child?.id != null) {
                    sessionManager.selectedChildId = child.id.toString()
                }

                if (prof?.id != null && (!RegionRegistry.currentRegion.isCollege || dynamicProfileId == 0L)) {
                    dynamicProfileId = prof.id
                    sessionManager.profileId = prof.id.toString()
                }

                if (child != null) {
                    val cUid = child.classUid ?: ""
                    val cUnitId = child.classUnitId ?: 0L
                    val sId = child.id ?: dynamicStudentId
                    val pId = child.id ?: dynamicProfileId

                    sessionManager.classUid = cUid
                    sessionManager.classUnitId = cUnitId
                    sessionManager.studentId = sId
                    sessionManager.personId = pId
                    if (dynamicProfileId == 0L) dynamicProfileId = pId
                    dynamicStudentId = sId
                    dynamicPersonId = pId

                    val profileObj = StudentProfile(
                        id = child.id?.toString() ?: "",
                        personId = child.id ?: 0L,
                        contingentGuid = child.contingentGuid ?: _studentProfile.value.contingentGuid,
                        classUid = cUid,
                        classUnitId = cUnitId,
                        classLevelId = child.classLevelId ?: 0,
                        schoolId = child.school?.id ?: child.school?.globalSchoolId ?: _studentProfile.value.schoolId,
                        globalSchoolId = child.school?.globalSchoolId ?: child.school?.id ?: _studentProfile.value.globalSchoolId,
                        firstName = child.firstName ?: "",
                        lastName = child.lastName ?: "",
                        middleName = child.middleName ?: "",
                        className = child.className ?: "",
                        schoolName = child.school?.shortName ?: child.school?.name ?: "",
                        gpa = _studentProfile.value.gpa,
                        gradeBookNumber = child.gradeBookNumber ?: _studentProfile.value.gradeBookNumber,
                        gradeBookDate = child.gradeBookDate ?: _studentProfile.value.gradeBookDate,
                        professionSpecialtyName = child.professionSpecialtyName ?: _studentProfile.value.professionSpecialtyName,
                        professionSpecialtyCode = child.professionSpecialtyCode ?: _studentProfile.value.professionSpecialtyCode
                    )
                    _studentProfile.value = profileObj
                    sessionManager.cachedProfile = profileObj
                } else if (prof != null) {
                    val fallbackId = prof.id ?: dynamicProfileId
                    val shouldUpdateCollegeStudent = RegionRegistry.currentRegion.isCollege &&
                        fallbackId != 0L &&
                        dynamicProfileId == fallbackId &&
                        dynamicStudentId != fallbackId
                    if ((dynamicStudentId == 0L && fallbackId != 0L) || shouldUpdateCollegeStudent) {
                        dynamicStudentId = fallbackId
                        sessionManager.studentId = fallbackId
                        sessionManager.personId = fallbackId
                    }
                    val profileObj = _studentProfile.value.copy(
                        id = prof.id?.toString() ?: "",
                        personId = fallbackId,
                        firstName = prof.firstName ?: "",
                        lastName = prof.lastName ?: "",
                        middleName = prof.middleName ?: ""
                    )
                    _studentProfile.value = profileObj
                    sessionManager.cachedProfile = profileObj
                }
            }
        } catch (_: Exception) {}

        val activeGuid = _studentProfile.value.contingentGuid
        val activeClassUid = _studentProfile.value.classUid

        val extraHwList = mutableListOf<HomeworkItem>()

        suspend fun <T> fetchMobileOrWeb(
            mobileCall: suspend (bearer: String) -> ApiResponse<T>,
            webCall: suspend (raw: String, bearer: String) -> ApiResponse<T>
        ): ApiResponse<T> {
            val (raw, bearer) = currentRawAndBearer()
            val mobileResp = try {
                mobileCall(bearer)
            } catch (_: Exception) {
                null
            }
            if (mobileResp != null && mobileResp.isSuccessful && mobileResp.body() != null) {
                return mobileResp
            }
            if (RegionRegistry.currentRegion.isCollege) {
                val webResp = try {
                    webCall(raw, bearer)
                } catch (_: Exception) {
                    null
                }
                if (webResp != null && webResp.isSuccessful && webResp.body() != null) {
                    return webResp
                }
                return mobileResp ?: webResp ?: mobileCall(bearer)
            }
            val webResp = try {
                webCall(raw, bearer)
            } catch (_: Exception) {
                null
            }
            if (webResp != null && webResp.isSuccessful && webResp.body() != null) {
                return webResp
            }
            return mobileResp ?: webResp ?: webCall(raw, bearer)
        }

        coroutineScope {
            val scheduleHomeworkJob = launch {
        // 2. Расписание уроков на неделю (для СПО — /api/profeducation/family/mobile/v1/schedule/short, иначе EventCalendar API)
        try {
            if (RegionRegistry.currentRegion.isCollege && dynamicStudentId > 0L) {
                val startD = LocalDate.parse(mondayStr)
                val datesCsv = (0 until 14).joinToString(",") { startD.plus(it, DateTimeUnit.DAY).toString() }
                val schResp = MeshNetworkClient.familyMobileApi.getScheduleShort(
                    token = currentRawAndBearer().second,
                    profileId = dynamicProfileId,
                    subsystem = RegionRegistry.currentRegion.mesSubsystem,
                    studentId = dynamicStudentId,
                    dates = datesCsv
                )
                val schBody = schResp.body()
                if (schResp.isSuccessful && schBody is JsonObject) {
                    val payloadArr = schBody.arr("payload")
                    val eventMap = mutableMapOf<String, MutableList<LessonScheduleItem>>()
                    payloadArr?.forEach { dayEl ->
                        val dayObj = dayEl.jsonObject
                        val dateKey = dayObj["date"]?.strOrNull() ?: return@forEach
                        val lessonsArr = dayObj.arr("lessons") ?: return@forEach
                        val dayLessons = eventMap.getOrPut(dateKey) { mutableListOf() }
                        lessonsArr.forEachIndexed { idx, lEl ->
                            val lObj = lEl.jsonObject
                            val subj = lObj.str("subject_name") ?: "Урок"
                            val bTime = lObj.str("begin_time") ?: ""
                            val eTime = lObj.str("end_time") ?: ""
                            val topic = lObj.str("lesson_name")
                            val lId = lObj.longVal("schedule_item_id")
                                ?: lObj.longVal("lesson_id")
                            val sId = lObj.longVal("subject_id") ?: 0L
                            val hwDesc = extractHomeworkDescriptionFromLessonJson(lObj)
                            val lReplaced = (lObj.boolVal("replaced") == true) ||
                                (lObj.boolVal("is_replaced") == true)
                            val lType = lObj.str("lesson_type")
                            dayLessons.add(
                                LessonScheduleItem(
                                    id = lId?.toString() ?: "po_${idx}_$dateKey",
                                    subject = subj,
                                    subjectId = sId,
                                    date = dateKey,
                                    lessonNumber = idx + 1,
                                    startTime = bTime,
                                    endTime = eTime,
                                    room = "",
                                    teacherName = "",
                                    isOngoing = false,
                                    isCanceled = false,
                                    isReplaced = lReplaced,
                                    homework = hwDesc,
                                    topic = topic,
                                    lessonType = lType
                                )
                            )
                            if (!hwDesc.isNullOrBlank()) {
                                val formattedDate = formatApiDateToReadable(dateKey, todayStr, tomorrowStr)
                                extraHwList.add(
                                    HomeworkItem(
                                        id = "po_hw_${lId ?: 0}_${dateKey}_${idx}_${hwDesc.hashCode()}",
                                        lessonId = lId,
                                        subject = subj,
                                        subjectId = sId,
                                        description = hwDesc,
                                        date = dateKey,
                                        dueDate = formattedDate,
                                        isDone = false,
                                        rawDueDate = dateKey,
                                        rawTargetDate = dateKey,
                                        targetDate = formattedDate,
                                        assignedDate = dateKey
                                    )
                                )
                            }
                        }
                    }
                    // Дополнительно пробуем /api/profeducation/eventcalendar/ для получения обычных ДЗ, если в schedule/short их нет
                    if (activeGuid.isNotBlank()) {
                        try {
                            val evResp = MeshNetworkClient.eventCalendarApi.getEvents(
                                token = currentRawAndBearer().second,
                                profileId = dynamicProfileId,
                                personIds = activeGuid,
                                beginDate = mondayStr,
                                endDate = twoWeeksSundayStr
                            )
                            if (evResp.isSuccessful && evResp.body()?.response != null) {
                                evResp.body()!!.response.orEmpty().forEach { ev ->
                                    val evStart = ev.startAt ?: ""
                                    val evDate = if (evStart.length >= 10) evStart.substring(0, 10) else todayStr
                                    val evStartTime = if (evStart.length >= 16) evStart.substring(11, 16) else ""
                                    val evRoom = ev.roomNumber?.takeIf { it.isNotBlank() }?.let { "Каб. $it" }
                                        ?: ev.roomName?.takeIf { it.isNotBlank() && !it.equals("Колледж", ignoreCase = true) }
                                        ?: ""
                                    val evHwDesc = ev.homework?.descriptions?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()?.joinToString("; ")?.ifBlank { null }
                                    val eventMatCount = (ev.homework?.materials?.let { (it.countHomework ?: 0) + (it.countLearn ?: 0) + (it.countExecute ?: 0) } ?: 0) +
                                        (ev.materials?.let { (it.countHomework ?: 0) + (it.countLearn ?: 0) + (it.countExecute ?: 0) } ?: 0)
                                    if (!evHwDesc.isNullOrBlank()) {
                                        val formattedDate = formatApiDateToReadable(evDate, todayStr, tomorrowStr)
                                        val executeMatCount = (ev.homework?.materials?.countExecute ?: 0) +
                                            (ev.materials?.countExecute ?: 0)
                                        extraHwList.add(
                                            HomeworkItem(
                                                id = "ev_hw_${ev.id ?: 0}_${evDate}_${evHwDesc.hashCode()}",
                                                lessonId = ev.id,
                                                subject = ev.subjectName ?: "Предмет",
                                                subjectId = ev.subjectId ?: 0L,
                                                description = evHwDesc,
                                                date = evDate,
                                                dueDate = formattedDate,
                                                isDone = (ev.homework?.executeCount ?: 0) >= (ev.homework?.totalCount ?: 1),
                                                hasDigitalTest = executeMatCount > 0,
                                                rawDueDate = evDate,
                                                rawTargetDate = evDate,
                                                targetDate = formattedDate,
                                                assignedDate = evDate,
                                                materialsCount = eventMatCount,
                                                type = when {
                                                    ev.source.equals("EC", ignoreCase = true) -> "EC"
                                                    ev.source.equals("AE", ignoreCase = true) -> "AE"
                                                    else -> "OO"
                                                }
                                            )
                                        )
                                    }
                                    val dayList = eventMap[evDate]
                                    if (dayList != null) {
                                        val exactMatches = dayList.indices.filter { idx ->
                                            val item = dayList[idx]
                                            (ev.id != null && item.id == ev.id.toString()) ||
                                                (evStartTime.isNotBlank() && item.startTime == evStartTime && item.subject.equals(ev.subjectName, ignoreCase = true))
                                        }
                                        val targetIndices = exactMatches.ifEmpty {
                                            dayList.indices.filter { idx ->
                                                dayList[idx].subject.equals(ev.subjectName, ignoreCase = true)
                                            }
                                        }
                                        targetIndices.forEach { matchIdx ->
                                            val cur = dayList[matchIdx]
                                            val cleanedCurRoom = if (cur.room.equals("Колледж", ignoreCase = true)) "" else cur.room
                                            dayList[matchIdx] = cur.copy(
                                                room = if (cleanedCurRoom.isBlank()) evRoom else cleanedCurRoom,
                                                homework = if (cur.homework.isNullOrBlank() && !evHwDesc.isNullOrBlank()) evHwDesc else cur.homework,
                                                materialsCount = maxOf(cur.materialsCount, eventMatCount)
                                            )
                                        }
                                    }
                                }
                            } else {
                                ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                                    "HOMEWORK",
                                    "College eventcalendar HTTP ${evResp.code()}"
                                )
                            }
                        } catch (e: Exception) {
                            ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                                "HOMEWORK",
                                "College eventcalendar err: ${e::class.simpleName}"
                            )
                        }
                    }
                    if (eventMap.isNotEmpty()) {
                        mergeScheduleWeekAndCache(eventMap, todayStr, tomorrowStr)
                    }
                }
            } else if (activeGuid.isNotBlank()) {
                val evResp = MeshNetworkClient.eventCalendarApi.getEvents(
                    token = currentRawAndBearer().second,
                    profileId = dynamicProfileId,
                    personIds = activeGuid,
                    beginDate = mondayStr,
                    endDate = twoWeeksSundayStr
                )
                if (evResp.isSuccessful && evResp.body()?.response != null) {
                    val eventsList = evResp.body()!!.response.orEmpty()
                    val eventMap = mutableMapOf<String, MutableList<LessonScheduleItem>>()

                    eventsList.sortedBy { it.startAt }.forEach { ev ->
                        val startIso = ev.startAt ?: ""
                        val dateKey = if (startIso.length >= 10) startIso.substring(0, 10) else todayStr
                        val startTime = if (startIso.length >= 16) startIso.substring(11, 16) else ""
                        val finishIso = ev.finishAt ?: ""
                        val endTime = if (finishIso.length >= 16) finishIso.substring(11, 16) else ""

                        val roomFormatted = when {
                            !ev.roomNumber.isNullOrBlank() -> "Каб. ${ev.roomNumber}"
                            !ev.roomName.isNullOrBlank() -> "Каб. ${ev.roomName}"
                            ev.lessonType.equals("ELECTRONIC", ignoreCase = true) -> ""
                            else -> "Кабинет"
                        }

                        val teacherObj = ev.teacher ?: ev.author
                        val teacherFormatted = if (teacherObj != null) {
                            val f = teacherObj.firstName?.firstOrNull()?.let { "$it." } ?: ""
                            val m = teacherObj.middleName?.firstOrNull()?.let { "$it." } ?: ""
                            "${teacherObj.lastName ?: ""} $f$m".trim()
                        } else "Учитель"

                        val hwDesc = ev.homework?.descriptions?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()?.joinToString("; ")?.ifBlank { null }
                        val mappedMarks = mapEventMarks(ev, dateKey)
                        val firstMark = ev.marks?.firstOrNull()
                        val rawMarkStr = firstMark?.value?.trim()
                        val isPt = firstMark?.isPoint == true || rawMarkStr?.endsWith(".") == true || rawMarkStr == "."
                        val markVal = rawMarkStr?.removeSuffix(".")?.removeSuffix("*")?.trim()?.toIntOrNull()
                        val markW = firstMark?.weight ?: 1.0

                        val currentDayLessons = eventMap.getOrPut(dateKey) { mutableListOf() }
                        val lessonNum = currentDayLessons.size + 1

                        val eventMatCount = (ev.homework?.materials?.let { (it.countHomework ?: 0) + (it.countLearn ?: 0) + (it.countExecute ?: 0) } ?: 0) +
                            (ev.materials?.let { (it.countHomework ?: 0) + (it.countLearn ?: 0) + (it.countExecute ?: 0) } ?: 0)

                        val lessonItem = LessonScheduleItem(
                            id = ev.id?.toString() ?: "ev_${lessonNum}_$dateKey",
                            subject = ev.subjectName ?: "Урок",
                            subjectId = ev.subjectId ?: 0L,
                            date = dateKey,
                            lessonNumber = lessonNum,
                            startTime = startTime,
                            endTime = endTime,
                            room = roomFormatted,
                            teacherName = if (teacherFormatted.isNotBlank()) teacherFormatted else "Учитель",
                            isOngoing = false,
                            isCanceled = ev.cancelled == true,
                            isReplaced = ev.replaced == true || ev.isReplacedField == true || !ev.replacementGroupsIds.isNullOrEmpty(),
                            attendanceStatus = if (ev.isMissedLesson == true) AttendanceType.ABSENT_UNEXCUSED else AttendanceType.PRESENT,
                            mark = markVal,
                            rawMark = rawMarkStr,
                            isPoint = isPt,
                            pointDate = firstMark?.pointDate,
                            markId = firstMark?.id,
                            markWeight = markW,
                            markComment = firstMark?.comment,
                            marks = mappedMarks,
                            homework = hwDesc,
                            topic = ev.lessonTheme ?: ev.title,
                            isControlWork = ev.courseLessonType == "THEMATIC_TEST" ||
                                ev.courseLessonType == "MODULE_TEST" ||
                                ev.lessonForm?.name?.contains("контрольн", ignoreCase = true) == true,
                            lessonFormName = ev.lessonForm?.name,
                            materialsCount = eventMatCount,
                            source = ev.source,
                            lessonType = ev.lessonType
                        )
                        currentDayLessons.add(lessonItem)

                        if (!hwDesc.isNullOrBlank()) {
                            val formattedDate = formatApiDateToReadable(dateKey, todayStr, tomorrowStr)
                            val executeMatCount = (ev.homework?.materials?.countExecute ?: 0) +
                                (ev.materials?.countExecute ?: 0)
                            extraHwList.add(
                                HomeworkItem(
                                    id = "ev_hw_${ev.id ?: 0}_${dateKey}_${lessonNum}_${hwDesc.hashCode()}",
                                    lessonId = ev.id,
                                    subject = ev.subjectName ?: "Предмет",
                                    description = hwDesc,
                                    date = dateKey,
                                    dueDate = formattedDate,
                                    isDone = (ev.homework.executeCount ?: 0) >= (ev.homework.totalCount ?: 1),
                                    hasDigitalTest = executeMatCount > 0,
                                    rawDueDate = dateKey,
                                    rawTargetDate = dateKey,
                                    targetDate = formattedDate,
                                    assignedDate = dateKey,
                                    materialsCount = eventMatCount,
                                    type = when {
                                        ev.source.equals("EC", ignoreCase = true) -> "EC"
                                        ev.source.equals("AE", ignoreCase = true) -> "AE"
                                        else -> "OO"
                                    }
                                )
                            )
                        }
                    }

                    if (eventMap.isNotEmpty()) {
                        mergeScheduleWeekAndCache(eventMap, todayStr, tomorrowStr)
                    }
                }
            }
        } catch (_: Exception) {}

        // 3. Домашние задания (Mobile API + Web fallback + EventCalendar)
        try {
            val primaryHwList = if (dynamicStudentId > 0) {
                val webHwDeferred = if (!RegionRegistry.currentRegion.isGosuslugiProvider && !RegionRegistry.currentRegion.isCollege) {
                    async {
                        runCatching {
                            val (rawTok, bearerTok) = currentRawAndBearer()
                            MeshNetworkClient.familyWebApi.getHomeworks(
                                token = rawTok,
                                profileId = dynamicProfileId,
                                studentId = dynamicStudentId,
                                from = weekAgoStr,
                                to = twoWeeksAheadStr,
                                bearerToken = bearerTok
                            )
                        }.getOrNull()
                    }
                } else null
                val hwResp = runCatching {
                    fetchMobileOrWeb(
                        mobileCall = { bearer ->
                            MeshNetworkClient.familyMobileApi.getHomeworksShort(
                                bearer,
                                dynamicProfileId,
                                RegionRegistry.currentRegion.mesSubsystem,
                                "diary-mobile",
                                dynamicStudentId,
                                weekAgoStr,
                                twoWeeksAheadStr
                            )
                        },
                        webCall = { raw, bearer ->
                            MeshNetworkClient.familyWebApi.getHomeworksShort(
                                token = raw,
                                profileId = dynamicProfileId,
                                studentId = dynamicStudentId,
                                from = weekAgoStr,
                                to = twoWeeksAheadStr,
                                bearerToken = bearer
                            )
                        }
                    )
                }.onFailure { err ->
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "HOMEWORK",
                        "homeworks/short error (${err::class.simpleName}: ${err.message?.take(120)}) college=${RegionRegistry.currentRegion.isCollege} sid=$dynamicStudentId pid=$dynamicProfileId"
                    )
                }.getOrNull()

                if (hwResp != null && !hwResp.isSuccessful) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "HOMEWORK",
                        "homeworks/short HTTP ${hwResp.code()} college=${RegionRegistry.currentRegion.isCollege} sid=$dynamicStudentId pid=$dynamicProfileId"
                    )
                }
                val webHwByEntryStudentId = mutableMapOf<Long, WebHomeworkItemDTO>()
                val webHwResp = runCatching { webHwDeferred?.await() }.getOrNull()
                if (webHwResp != null && webHwResp.isSuccessful) {
                    webHwResp.body()?.payload.orEmpty().forEach { wHw ->
                        val entryId = wHw.homeworkEntryId?.takeIf { it > 0L }
                        val esId = wHw.homeworkEntryStudentId?.takeIf { it > 0L }
                        if (entryId != null) {
                            if (esId != null) {
                                entryStudentToHomeworkEntryCache[esId] = entryId
                                webHwByEntryStudentId[esId] = wHw
                            }
                            (wHw.materials.orEmpty() + wHw.additionalMaterials.orEmpty()).forEach { mat ->
                                mat.uuid?.trim()?.takeIf { it.isNotBlank() }?.let { uuid ->
                                    materialToHomeworkEntryCache[uuid.lowercase()] = entryId
                                }
                            }
                        }
                    }
                }
                if (hwResp != null && hwResp.isSuccessful && hwResp.body() != null) {
                    val payload = hwResp.body()!!.payload.orEmpty()
                    payload.mapIndexed { idx, item ->
                        val dateAssigned = item.dateAssignedOn ?: ""
                        val dueDate = (item.date ?: "").substringBefore("T").trim()
                        val lessonDateTime = item.lessonDateTime ?: ""
                        val rawTargetDate = if (lessonDateTime.length >= 10) {
                            lessonDateTime.take(10)
                        } else {
                            dueDate
                        }
                        val formattedDueDate = formatApiDateToReadable(dueDate, todayStr, tomorrowStr)
                        val formattedTargetDate = formatApiDateToReadable(rawTargetDate, todayStr, tomorrowStr)
                        val (parsedHasDigitalTest, parsedMaterialRefs, parsedMatUuidsCount) =
                            parseHomeworkMaterialsAmount(item.materialsAmount, item.homeworkEntryStudentId)
                        val webHwMatch = item.homeworkEntryStudentId?.let { webHwByEntryStudentId[it] }
                        val resolvedHwEntryId = webHwMatch?.homeworkEntryId?.takeIf { it > 0L }
                            ?: item.homeworkEntryStudentId?.let { entryStudentToHomeworkEntryCache[it] }
                            ?: parsedMaterialRefs.firstNotNullOfOrNull { materialToHomeworkEntryCache[it.uuid.lowercase()] }
                        val effectiveMaterialRefs = if (parsedMaterialRefs.isNotEmpty()) {
                            parsedMaterialRefs
                        } else {
                            (webHwMatch?.materials.orEmpty() + webHwMatch?.additionalMaterials.orEmpty())
                                .mapNotNull { mat ->
                                    val uuid = mat.uuid?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                    HomeworkMaterialRef(
                                        uuid = uuid,
                                        selectedMode = mat.selectedMode?.takeIf { it.isNotBlank() } ?: "execute",
                                        homeworkEntryStudentId = item.homeworkEntryStudentId
                                    )
                                }.distinctBy { "${it.uuid}_${it.selectedMode}" }
                        }
                        HomeworkItem(
                            id = item.homeworkEntryStudentId?.toString()
                                ?: "hw_${item.lessonId ?: 0}_${item.subjectId ?: 0}_${dueDate}_${idx}",
                            homeworkEntryStudentId = item.homeworkEntryStudentId,
                            homeworkEntryId = resolvedHwEntryId,
                            lessonId = item.lessonId ?: webHwMatch?.lessonId,
                            subject = item.subjectName ?: "Предмет",
                            subjectId = item.subjectId ?: 0L,
                            description = deduplicateHomeworkText(item.description) ?: "Задание",
                            date = dateAssigned,
                            dueDate = formattedDueDate,
                            isDone = item.isDone == true,
                            hasDigitalTest = parsedHasDigitalTest ||
                                item.description?.contains("ЦДЗ", ignoreCase = true) == true ||
                                item.description?.contains("uchebnik.mos.ru", ignoreCase = true) == true,
                            createdAt = dateAssigned,
                            attachments = item.attachments.orEmpty().map { a ->
                                val baseSchoolUrl = RegionRegistry.currentRegion.apiSchoolUrl.trimEnd('/')
                                val downloadUrl = when {
                                    !a.url.isNullOrBlank() -> RegionRegistry.rewriteUrl(a.url)
                                    !a.link.isNullOrBlank() -> RegionRegistry.rewriteUrl(a.link)
                                    a.fileId != null && item.homeworkEntryStudentId != null ->
                                        "$baseSchoolUrl/api/family/mobile/v1/homeworks/${item.homeworkEntryStudentId}/attachment/${a.fileId}"
                                    a.id != null && item.homeworkEntryStudentId != null ->
                                        "$baseSchoolUrl/api/family/mobile/v1/homeworks/${item.homeworkEntryStudentId}/attachment/${a.id}"
                                    else -> ""
                                }
                                HomeworkAttachmentItem(
                                    id = a.id,
                                    fileId = a.fileId ?: a.id,
                                    name = a.name ?: a.fileName ?: "Файл",
                                    url = downloadUrl
                                )
                            },
                            materialRefs = effectiveMaterialRefs,
                            rawDueDate = dueDate,
                            rawTargetDate = rawTargetDate,
                            targetDate = formattedTargetDate,
                            assignedDate = dateAssigned,
                            materialsCount = maxOf(parsedMatUuidsCount, effectiveMaterialRefs.size) + (item.attachments?.size ?: 0),
                            type = item.type
                        )
                    }
                } else emptyList()
            } else {
                ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                    "HOMEWORK",
                    "skip homeworks/short: sid=$dynamicStudentId pid=$dynamicProfileId extra=${extraHwList.size}"
                )
                emptyList()
            }

            val combinedHw = mergeHomeworkLists(primaryHwList, extraHwList)
                .sortedWith(
                    compareBy<HomeworkItem> { it.isDone }
                        .thenBy { if (it.rawTargetDate.isNotBlank()) it.rawTargetDate else if (it.rawDueDate.isNotBlank()) it.rawDueDate else "9999-99-99" }
                        .thenBy { if (it.rawDueDate.isNotBlank()) it.rawDueDate else "9999-99-99" }
                        .thenBy { it.subject }
                )
            if (combinedHw.isNotEmpty()) {
                _homeworkList.value = combinedHw
                sessionManager.cachedHomeworkList = combinedHw
            }
        } catch (e: Exception) {
            ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                "HOMEWORK",
                "step3 exception: ${e::class.simpleName}: ${e.message?.take(120)}"
            )
        }
            }

            val periodsJob = launch {
        // 3.1. Каникулы и учебные периоды (Mobile API + Core API параллельно)
        try {
            if (dynamicStudentId > 0) {
                val academicStartYear = KmpDateHelpers.currentAcademicStartYear()
                val activeRegion = RegionRegistry.currentRegion
                val periodsDeferred = async {
                    runCatching {
                        fetchMobileOrWeb(
                            mobileCall = { bearer ->
                                MeshNetworkClient.familyMobileApi.getPeriodsSchedules(
                                    token = bearer,
                                    profileId = dynamicProfileId,
                                    subsystem = activeRegion.mesSubsystem,
                                    studentId = dynamicStudentId,
                                    from = "$academicStartYear-09-01",
                                    to = "${academicStartYear + 1}-05-31"
                                )
                            },
                            webCall = { raw, bearer ->
                                MeshNetworkClient.familyWebApi.getPeriodsSchedules(
                                    token = raw,
                                    profileId = dynamicProfileId,
                                    studentId = dynamicStudentId,
                                    from = "$academicStartYear-09-01",
                                    to = "${academicStartYear + 1}-05-31",
                                    bearerToken = bearer
                                )
                            }
                        )
                    }.getOrNull()
                }
                val corePeriodsDeferred = async {
                    runCatching {
                        MeshExtendedNetworkClient.ejCoreExtendedApi.getCorePeriodsSchedules(
                            ejPrefix = activeRegion.ejApiPrefix,
                            token = currentRawAndBearer().second,
                            profileId = dynamicProfileId,
                            subsystem = activeRegion.mesSubsystem,
                            studentProfileId = dynamicStudentId
                        )
                    }.getOrNull()
                }

                val periodsResp = periodsDeferred.await()
                if (periodsResp != null && periodsResp.isSuccessful && periodsResp.body() != null) {
                    val periods = sanitizePeriodSchedule(periodsResp.body()!!)
                    _periodsSchedules.value = periods
                    sessionManager.cachedPeriodsSchedules = periods
                    val vacs = calculateVacationPeriods(periods)
                    _vacationPeriods.value = vacs
                    _upcomingVacation.value = vacs.find { v -> v.isCurrent || v.isUpcoming }
                }

                val corePeriodsResp = corePeriodsDeferred.await()
                if (corePeriodsResp != null && corePeriodsResp.isSuccessful) {
                    val extractedCorePeriods = corePeriodsResp.body()
                        ?.firstOrNull()
                        ?.periods
                        .orEmpty()
                        .filter { it.isVacation != true && !it.name.isNullOrBlank() }
                    if (extractedCorePeriods.isNotEmpty()) {
                        _corePeriods.value = extractedCorePeriods
                        sessionManager.cachedCorePeriods = extractedCorePeriods
                    }
                }
            }
        } catch (_: Exception) {}
            }

            val portfolioExamsJob = launch {
        // 3.2. Портфолио, олимпиады, награды и диагностики (Portfolio Gateway API)
        try {
            fetchPortfolioInternal(bearerToken, dynamicProfileId, _studentProfile.value.contingentGuid)
        } catch (_: Exception) {}

        // 3.3. Экзамены ГИА / Пробные и Подготовка ЕГЭ/ОГЭ
        try {
            fetchExamsInternal(bearerToken, dynamicProfileId, _studentProfile.value.contingentGuid)
        } catch (_: Exception) {}
            }

            val marksJob = launch {
        // 4. Оценки и сводки по предметам (Mobile API)
        try {
            if (dynamicStudentId > 0) {
                // Fetch detailed marks to get accurate created_at with seconds
                val cacheControlHeader = if (forceRefresh) "no-cache" else null
                val rawMarksMap = mutableMapOf<String, MarkByDateItemDTO>()
                val marksFrom = ru.mesh.expressive.util.DateUtils.getAcademicYearStart()
                val marksTo = "${ru.mesh.expressive.util.DateUtils.getAcademicStartYear() + 1}-08-31"
                val rawMarksDeferred = async {
                    runCatching {
                        fetchMobileOrWeb(
                            mobileCall = { bearer ->
                                MeshNetworkClient.familyMobileApi.getMarks(
                                    bearer, dynamicProfileId, RegionRegistry.currentRegion.mesSubsystem, "diary-mobile", dynamicStudentId,
                                    marksFrom, marksTo, cacheControlHeader
                                )
                            },
                            webCall = { raw, bearer ->
                                MeshNetworkClient.familyWebApi.getMarks(
                                    token = raw,
                                    profileId = dynamicProfileId,
                                    studentId = dynamicStudentId,
                                    from = marksFrom,
                                    to = marksTo,
                                    cacheControl = cacheControlHeader,
                                    bearerToken = bearer
                                )
                            }
                        )
                    }.getOrNull()
                }
                val marksRespDeferred = async {
                    fetchMobileOrWeb(
                        mobileCall = { bearer ->
                            MeshNetworkClient.familyMobileApi.getSubjectMarksShort(
                                bearer, dynamicProfileId, RegionRegistry.currentRegion.mesSubsystem, "diary-mobile", dynamicStudentId, cacheControlHeader
                            )
                        },
                        webCall = { raw, bearer ->
                            MeshNetworkClient.familyWebApi.getSubjectMarksShort(
                                token = raw,
                                profileId = dynamicProfileId,
                                studentId = dynamicStudentId,
                                cacheControl = cacheControlHeader,
                                bearerToken = bearer
                            )
                        }
                    )
                }

                val rawMarksResp = rawMarksDeferred.await()
                if (rawMarksResp != null && rawMarksResp.isSuccessful && rawMarksResp.body()?.payload != null) {
                    rawMarksResp.body()!!.payload.orEmpty().forEach { rm ->
                        rm.id?.let { rawMarksMap[it.toString()] = rm }
                    }
                }
                val marksResp = marksRespDeferred.await()
                if (marksResp.isSuccessful && marksResp.body()?.payload != null) {
                    val subjectsList = marksResp.body()!!.payload.orEmpty()

                    val subjectIdsToFetch = subjectsList.mapNotNull { subj ->
                        val sId = subj.subjectId ?: 0L
                        if (sId <= 0L) return@mapNotNull null
                        val sName = subj.subjectName ?: ""
                        val rawCount = rawMarksMap.values.count { rm ->
                            rm.subjectId == sId || (sName.isNotBlank() && rm.subjectName.equals(sName, ignoreCase = true))
                        }
                        val shortCount = subj.marks?.size ?: 0
                        val declaredCount = subj.count ?: 0
                        val needsFull = declaredCount > maxOf(rawCount, shortCount) ||
                            (RegionRegistry.currentRegion.isCollege && (shortCount >= 5 || subj.periods.isNullOrEmpty())) ||
                            (subj.periods.isNullOrEmpty() && declaredCount > 0) ||
                            (rawCount == 0 && (subj.periods?.size ?: 0) <= 1)
                        if (needsFull) sId else null
                    }.distinct()

                    val forSubjectMap = mutableMapOf<Long, SubjectMarksForSubjectResponseDTO>()
                    subjectIdsToFetch.chunked(5).forEach { batch ->
                        val batchResults = batch.map { sId ->
                            async {
                                runCatching {
                                    val resp = fetchMobileOrWeb(
                                        mobileCall = { bearer ->
                                            MeshNetworkClient.familyMobileApi.getSubjectMarksForSubject(
                                                bearer, dynamicProfileId, RegionRegistry.currentRegion.mesSubsystem, "diary-mobile", dynamicStudentId, sId, cacheControlHeader
                                            )
                                        },
                                        webCall = { raw, bearer ->
                                            MeshNetworkClient.familyWebApi.getSubjectMarksForSubject(
                                                token = raw,
                                                profileId = dynamicProfileId,
                                                studentId = dynamicStudentId,
                                                subjectId = sId,
                                                cacheControl = cacheControlHeader,
                                                bearerToken = bearer
                                            )
                                        }
                                    )
                                    if (resp.isSuccessful) resp.body()?.let { sId to it } else null
                                }.getOrNull()
                            }
                        }.awaitAll().filterNotNull()
                        batchResults.forEach { (sId, body) -> forSubjectMap[sId] = body }
                    }

                    fun mapWithDateMark(m: MarkWithDateDTO, subjectName: String, subjectId: Long): MarkItem {
                        val mid = m.id?.toString() ?: ""
                        val detailed = rawMarksMap[mid]
                        val rawStr = m.value?.trim() ?: detailed?.value?.trim() ?: ""
                        val isPt = m.isPoint == true || detailed?.isPoint == true || !m.pointDate.isNullOrBlank() || !detailed?.pointDate.isNullOrBlank() || rawStr.endsWith(".") || rawStr == "."
                        val cleanStr = rawStr.removeSuffix(".").removeSuffix("*").trim()
                        val cleanVal = cleanStr.toIntOrNull() ?: 0
                        val ptDate = detailed?.pointDate ?: m.pointDate
                        val isPtCorrected = rawStr.contains("*") || rawStr.endsWith("*")
                        return MarkItem(
                            id = mid,
                            subject = subjectName,
                            subjectId = detailed?.subjectId ?: subjectId,
                            value = cleanVal,
                            rawValue = rawStr,
                            isPoint = isPt,
                            pointDate = ptDate,
                            weight = detailed?.weight ?: m.weight ?: 1.0,
                            date = detailed?.date ?: m.date ?: "",
                            topic = detailed?.controlFormName ?: m.controlFormName ?: detailed?.comment ?: m.comment ?: "",
                            isExam = detailed?.isExam ?: (m.isExam == true),
                            controlFormName = detailed?.controlFormName ?: m.controlFormName,
                            comment = detailed?.comment ?: m.comment,
                            createdAt = detailed?.createdAt,
                            isPointCorrected = isPtCorrected,
                            hasCorrection = isPtCorrected,
                            scale = MarkScale.merge(
                                MarkScale.fromValuesJson(m.values),
                                MarkScale.fromValuesJson(detailed?.values)
                            )
                        )
                    }

                    val summaries = subjectsList.map { subj ->
                        val sName = subj.subjectName ?: ""
                        val sId = subj.subjectId ?: 0L
                        val forSubj = forSubjectMap[sId]
                        val avg = (forSubj?.average ?: forSubj?.averageByAll ?: subj.average)
                            ?.replace(",", ".")?.toDoubleOrNull()
                            ?: subj.average?.replace(",", ".")?.toDoubleOrNull()
                            ?: 0.0

                        // 1. Сначала берём полные детальные оценки из /marks для данного предмета (если есть)
                        val marksForSubjFromAll = rawMarksMap.values.filter { rm ->
                            (sId > 0 && rm.subjectId == sId) ||
                            (sName.isNotBlank() && rm.subjectName.equals(sName, ignoreCase = true))
                        }

                        val mappedFromRaw = marksForSubjFromAll.map { rm ->
                            val mid = rm.id?.toString() ?: ""
                            val rawStr = rm.value?.trim() ?: ""
                            val isPt = rm.isPoint == true || !rm.pointDate.isNullOrBlank() || rawStr.endsWith(".") || rawStr == "."
                            val cleanStr = rawStr.removeSuffix(".").removeSuffix("*").trim()
                            val cleanVal = cleanStr.toIntOrNull() ?: 0
                            val isPtCorrected = rawStr.contains("*") || rawStr.endsWith("*")
                            MarkItem(
                                id = mid,
                                subject = sName.ifBlank { rm.subjectName ?: "" },
                                subjectId = if (sId > 0) sId else (rm.subjectId ?: 0L),
                                value = cleanVal,
                                rawValue = rawStr,
                                isPoint = isPt,
                                pointDate = rm.pointDate,
                                weight = rm.weight ?: 1.0,
                                date = rm.date ?: "",
                                topic = rm.controlFormName ?: rm.comment ?: "",
                                isExam = rm.isExam == true,
                                controlFormName = rm.controlFormName,
                                comment = rm.comment,
                                createdAt = rm.createdAt,
                                isPointCorrected = isPtCorrected,
                                hasCorrection = isPtCorrected,
                                scale = MarkScale.fromValuesJson(rm.values)
                            )
                        }
                        val sourcePeriods = forSubj?.periods?.takeIf { it.isNotEmpty() } ?: subj.periods.orEmpty()
                        val mappedFromForSubj = sourcePeriods.flatMap { it.marks.orEmpty() }.map { m ->
                            mapWithDateMark(m, sName, sId)
                        }
                        val mappedFromShort = subj.marks.orEmpty().map { m ->
                            mapWithDateMark(m, sName, sId)
                        }
                        val mergedMarks = LinkedHashMap<String, MarkItem>()
                        val unnamedMarks = mutableListOf<MarkItem>()
                        (mappedFromRaw + mappedFromForSubj + mappedFromShort).forEach { item ->
                            if (item.id.isBlank()) {
                                unnamedMarks.add(item)
                            } else if (!mergedMarks.containsKey(item.id)) {
                                mergedMarks[item.id] = item
                            }
                        }
                        val marksList = (mergedMarks.values + unnamedMarks)
                            .sortedWith(
                                compareByDescending<MarkItem> { it.createdAt ?: it.date }
                                    .thenByDescending { it.id.toLongOrNull() ?: 0L }
                            )

                        val fixedVal = subj.fixedValue?.trim()?.ifBlank { null }
                        val periodStartYear = ru.mesh.expressive.util.DateUtils.getAcademicStartYear()
                        val rawPeriodsInfo = sourcePeriods.map { p ->
                            val pAvg = p.value?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
                            val pFixed = p.fixedValue?.trim()?.ifBlank { null }
                            val pMarks = p.marks.orEmpty().map { pm -> mapWithDateMark(pm, sName, sId) }
                            val pStart = ru.mesh.expressive.util.DateUtils.normalizePeriodDate(p.startIso ?: p.start, periodStartYear)
                            val pEnd = ru.mesh.expressive.util.DateUtils.normalizePeriodDate(p.endIso ?: p.end, periodStartYear)
                            val pMarkIds = pMarks.mapNotNull { it.id.takeIf(String::isNotBlank) }.toHashSet()
                            val extraPeriodMarks = if (pStart.isNotBlank() && pEnd.isNotBlank()) {
                                mappedFromRaw.filter { m ->
                                    val mDate = m.date.substringBefore("T").trim()
                                    mDate.isNotBlank() && mDate in pStart..pEnd && (m.id.isBlank() || m.id !in pMarkIds)
                                }
                            } else emptyList()
                            val mergedPeriodMarks = (extraPeriodMarks + pMarks).sortedWith(
                                compareByDescending<MarkItem> { it.createdAt ?: it.date }
                                    .thenByDescending { it.id.toLongOrNull() ?: 0L }
                            )
                            SubjectPeriodInfo(
                                title = p.title.orEmpty(),
                                average = pAvg,
                                serverAverage = pAvg.takeIf { it > 0.0 },
                                fixedValue = pFixed,
                                startDate = pStart,
                                endDate = pEnd,
                                count = maxOf(p.count ?: 0, mergedPeriodMarks.size),
                                marks = mergedPeriodMarks
                            )
                        }
                        val periodsInfo = if (rawPeriodsInfo.isNotEmpty()) {
                            rawPeriodsInfo
                        } else if (!subj.period.isNullOrBlank()) {
                            val titleTrimmed = subj.period.trim()
                            val coreMatch = _corePeriods.value.firstOrNull {
                                it.isVacation != true &&
                                    (it.name.equals(titleTrimmed, ignoreCase = true) ||
                                        it.name?.contains(titleTrimmed, ignoreCase = true) == true ||
                                        titleTrimmed.contains(it.name.orEmpty(), ignoreCase = true))
                            }
                            val pStart = ru.mesh.expressive.util.DateUtils.normalizePeriodDate(
                                subj.start?.takeIf { it.isNotBlank() } ?: coreMatch?.beginDate,
                                periodStartYear
                            )
                            val pEnd = ru.mesh.expressive.util.DateUtils.normalizePeriodDate(
                                subj.end?.takeIf { it.isNotBlank() } ?: coreMatch?.endDate,
                                periodStartYear
                            )
                            val periodScopedMarks = if (pStart.isNotBlank() && pEnd.isNotBlank()) {
                                marksList.filter { m ->
                                    val mDate = m.date.substringBefore("T").trim()
                                    mDate.isNotBlank() && mDate in pStart..pEnd
                                }
                            } else {
                                mappedFromShort
                            }
                            listOf(
                                SubjectPeriodInfo(
                                    title = titleTrimmed,
                                    average = avg,
                                    serverAverage = avg.takeIf { it > 0.0 },
                                    fixedValue = fixedVal,
                                    startDate = pStart,
                                    endDate = pEnd,
                                    count = subj.count ?: periodScopedMarks.size,
                                    marks = periodScopedMarks
                                )
                            )
                        } else {
                            emptyList()
                        }

                        SubjectSummary(
                            subject = sName.ifBlank { "Предмет" },
                            subjectId = sId,
                            averageMark = avg,
                            serverAverage = avg.takeIf { it > 0.0 },
                            finalMark = fixedVal,
                            marks = marksList,
                            periods = periodsInfo,
                            targetMark = 4.60
                        )
                    }
                    if (summaries.isNotEmpty()) {
                        val oldSummaries = _subjectSummaries.value
                        _subjectSummaries.value = summaries
                        sessionManager.cachedSubjectSummaries = summaries
                        syncMarksIntoSchedule(summaries, todayStr, tomorrowStr)
                    }
                } else if (rawMarksMap.isNotEmpty()) {
                    val rawMarks = rawMarksMap.values.toList()
                    val grouped = rawMarks.groupBy { it.subjectName ?: "Предмет" }
                    val summaries = grouped.map { (subjName, markItems) ->
                        val marksList = markItems.map { m ->
                            val rawStr = m.value?.trim() ?: ""
                            val isPt = m.isPoint == true || rawStr.endsWith(".") || rawStr == "."
                            val cleanStr = rawStr.removeSuffix(".").removeSuffix("*").trim()
                            val cleanVal = cleanStr.toIntOrNull() ?: 0
                            val isPtCorrected = rawStr.contains("*") || rawStr.endsWith("*")
                            MarkItem(
                                id = m.id?.toString() ?: "",
                                subject = subjName,
                                subjectId = m.subjectId ?: 0L,
                                value = cleanVal,
                                rawValue = rawStr,
                                isPoint = isPt,
                                pointDate = m.pointDate,
                                weight = m.weight ?: 1.0,
                                date = m.date ?: "",
                                topic = m.controlFormName ?: m.comment ?: "",
                                isExam = m.isExam == true,
                                controlFormName = m.controlFormName,
                                comment = m.comment,
                                createdAt = m.createdAt,
                                isPointCorrected = isPtCorrected,
                                hasCorrection = isPtCorrected,
                                scale = MarkScale.fromValuesJson(m.values)
                            )
                        }
                        // Only per-mark data here: no server average, local value by confirmed rules.
                        val avg = MarkScale.average(marksList, weighted = true).value
                        SubjectSummary(
                            subject = subjName,
                            averageMark = avg,
                            marks = marksList,
                            targetMark = 4.60
                        )
                    }
                    if (summaries.isNotEmpty()) {
                        val oldSummaries = _subjectSummaries.value
                        _subjectSummaries.value = summaries
                        sessionManager.cachedSubjectSummaries = summaries
                        syncMarksIntoSchedule(summaries, todayStr, tomorrowStr)
                    }
                }
            }
        } catch (_: Exception) {}
            }

            val socialJob = launch {
        if (!RegionRegistry.currentRegion.isCollege) {
            try {
                // 5. Геймификация и Звезды
                var isGamificationProfileMissing = false
                if (activeGuid.isNotBlank()) {
                    val gamifResp = MeshNetworkClient.gamificationApi.getGamificationProfile(
                        bearerToken, dynamicProfileId, "familymp", "diary-mobile", activeGuid
                    )
                    if (gamifResp.isSuccessful && gamifResp.body() != null) {
                        val g = gamifResp.body()!!
                        realCoinsCount = g.coinsCount
                        val updated = g.copy(
                            infiniteStarsOverride = sessionManager.infiniteStarsOverride,
                            coinsCount = g.coinsCount,
                            dailyGiftAvailable = false
                        )
                        _gamificationProfile.value = updated
                        sessionManager.cachedGamificationProfile = updated
                    } else if (gamifResp.code() == 400) {
                        val errStr = try { gamifResp.errorBodyString().orEmpty() } catch (_: Exception) { "" }
                        if (errStr.contains("D001", ignoreCase = true)) {
                            isGamificationProfileMissing = true
                        }
                    }
                }

                // 5.1 Реальный рейтинг щедрости (POST /persons/rating) и одноклассники
                if (!isGamificationProfileMissing && activeClassUid.isNotBlank()) {
                _isClassmatesLoading.value = true
                try {
                    val (startOfMonthStr, endOfMonthStr) = KmpDateHelpers.monthStartEndIso()

                    val ratingResp = runCatching {
                        MeshNetworkClient.gamificationApi.getPersonsRating(
                            bearerToken, dynamicProfileId, "familymp", "diary-mobile",
                            PersonsRatingRequestBody(
                                filters = ClassUidFilter(
                                    classUid = activeClassUid,
                                    startedAt = startOfMonthStr,
                                    endedAt = endOfMonthStr
                                )
                            )
                        )
                    }.getOrNull()

                    // 5.2 Поиск одноклассников (POST /persons/search)
                    val searchResp = runCatching {
                        MeshNetworkClient.gamificationApi.getPersonsSearch(
                            bearerToken, dynamicProfileId, "familymp", "diary-mobile",
                            PersonsSearchFilterBody(filters = ClassUidFilter(classUid = activeClassUid))
                        )
                    }.getOrNull()

                    val searchItems = if (searchResp != null && searchResp.isSuccessful) {
                        searchResp.body().orEmpty()
                    } else {
                        emptyList()
                    }
                    val birthdayMap = searchItems.associate { it.gamificationId to it.isBirthdayToday }
                    val myGamifId = _gamificationProfile.value.gamificationId.orEmpty()
                    val myProfileId = _studentProfile.value.profileId.takeIf { it > 0L } ?: dynamicProfileId
                    val myFirstName = _studentProfile.value.firstName
                    val myLastName = _studentProfile.value.lastName

                    if (ratingResp != null && ratingResp.isSuccessful && ratingResp.body() != null && ratingResp.body()!!.content.isNotEmpty()) {
                        val items = ratingResp.body()!!.content

                        val leadersList = items.map { item ->
                            val isMe = isCurrentUserRatingItem(item, myGamifId, myProfileId, myFirstName, myLastName)
                            StarLeaderItem(
                                rank = item.rating,
                                name = if (isMe) "${item.firstName} ${item.lastName} (Вы)" else "${item.firstName} ${item.lastName}.",
                                className = _studentProfile.value.className,
                                spentStars = item.spentPoints,
                                gamificationId = item.gamificationId,
                                isCurrentUser = isMe
                            )
                        }
                        _starLeaders.value = leadersList
                        sessionManager.cachedStarLeaders = leadersList

                        val classmatesList = items.map { item ->
                            val isMe = isCurrentUserRatingItem(item, myGamifId, myProfileId, myFirstName, myLastName)
                            ClassmateItem(
                                profileId = item.profileId,
                                gamificationId = item.gamificationId,
                                firstName = item.firstName,
                                lastName = item.lastName,
                                rank = item.rating,
                                spentStars = item.spentPoints,
                                isBirthdayToday = birthdayMap[item.gamificationId] == true,
                                isCurrentUser = isMe
                            )
                        }
                        _classmates.value = classmatesList
                        sessionManager.cachedClassmates = classmatesList
                    } else if (searchItems.isNotEmpty()) {
                        val fallbackClassmates = searchItems.mapIndexed { idx, s ->
                            val pseudo = PersonRatingItem(
                                profileId = s.id,
                                gamificationId = s.gamificationId,
                                firstName = s.firstName,
                                lastName = s.lastName,
                                rating = idx + 1,
                                spentPoints = 0
                            )
                            val isMe = isCurrentUserRatingItem(pseudo, myGamifId, myProfileId, myFirstName, myLastName)
                            ClassmateItem(
                                profileId = s.id,
                                gamificationId = s.gamificationId,
                                firstName = s.firstName,
                                lastName = s.lastName,
                                rank = idx + 1,
                                spentStars = 0,
                                isBirthdayToday = s.isBirthdayToday,
                                isCurrentUser = isMe
                            )
                        }
                        _classmates.value = fallbackClassmates
                        sessionManager.cachedClassmates = fallbackClassmates
                    }

                    val birthdayNames = _classmates.value
                        .filter { it.isBirthdayToday && !it.isCurrentUser }
                        .map { "${it.firstName} ${it.lastName}".trim() }
                        .filter { it.isNotBlank() }
                    if (birthdayNames.isNotEmpty()) {
                    }
                } finally {
                    _isClassmatesLoading.value = false
                }
            } else {
                _isClassmatesLoading.value = false
            }

            val actualGamifId = (_gamificationProfile.value.id ?: dynamicProfileId).toString()
            if (!isGamificationProfileMissing && dynamicProfileId > 0L && actualGamifId != "0") {
                fetchGamificationWorksList(bearerToken, dynamicProfileId, actualGamifId)

                val rewardsResp = MeshNetworkClient.gamificationApi.searchRewards(
                    bearerToken, dynamicProfileId, "familymp", "diary-mobile", ru.mesh.expressive.data.remote.RewardsSearchRequestBody()
                )
                if (rewardsResp.isSuccessful && rewardsResp.body() != null && rewardsResp.body()!!.items.isNotEmpty()) {
                    _rewards.value = rewardsResp.body()!!.items
                    sessionManager.cachedRewards = rewardsResp.body()!!.items
                }

                val feedResp = MeshNetworkClient.gamificationApi.getProfileRewards(
                    token = bearerToken,
                    profileId = dynamicProfileId,
                    subsystem = "familymp",
                    clientType = "diary-mobile",
                    profileIdPath = actualGamifId,
                    request = ProfileRewardsRequestBody()
                )
                if (feedResp.isSuccessful && feedResp.body() != null) {
                    val feedItems = feedResp.body()!!.items
                    if (feedItems.isNotEmpty()) {
                        _profileRewards.value = feedItems
                        sessionManager.cachedProfileRewards = feedItems
                    }
                }
            }
            } catch (_: Exception) {}
        } else {
            _isClassmatesLoading.value = false
        }

        try {
            // 6. Москвёнок (Питание)
            val mealsGuid = activeGuid.ifBlank { sessionManager.cachedProfile?.contingentGuid.orEmpty() }
            if (mealsGuid.isNotBlank()) {
                val clientIdsArrayJson = "[{\"personId\":\"$mealsGuid\"}]"
                val clientIdObjectJson = "{\"personId\":\"$mealsGuid\"}"
                val mealsResp = MeshNetworkClient.mealsApi.getBalance(
                    bearerToken, "familymp", "diary-mobile", clientIdsArrayJson
                )
                if (mealsResp.isSuccessful && !mealsResp.body().isNullOrEmpty()) {
                    val b = mealsResp.body()!!.first()
                    if (b.balance != null) {
                        val rawBalance = b.balance
                        val balanceRub = rawBalance.toDouble() / 100.0
                        val updated = _mealsBalance.value.copy(
                            clientBalanceRub = balanceRub,
                            dailyLimitRub = b.expenseConstraints?.expenseDayLimit,
                            cardId = b.contractId?.toString() ?: _mealsBalance.value.cardId
                        )
                        _mealsBalance.value = updated
                        sessionManager.cachedMealsBalance = updated
                    }
                } else if (!mealsResp.isSuccessful) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "MEALS",
                        "getBalance failed: HTTP ${mealsResp.code()}"
                    )
                }

                val ordersResp = MeshNetworkClient.mealsApi.getOrders(
                    bearerToken, "familymp", "diary-mobile", clientIdObjectJson, "2026-01-01", todayStr, limit = 30
                )
                val txList = if (ordersResp.isSuccessful && ordersResp.body() != null) {
                    ordersResp.body()!!.orders.mapNotNull { order ->
                        val (title, receiptItems) = buildMealTransactionDetails(order)
                        val priceRub = (order.price ?: order.totalPrice ?: 0).toDouble() / 100.0
                        val isPreferentialOrder = order.orderType == 0 || priceRub <= 0.0
                        val rawDate = order.deliveredAt ?: order.createdAt ?: ""
                        val dateFormatted = if (rawDate.length >= 10) rawDate.substring(5, 10).replace("-", ".") else rawDate
                        MealTransaction(
                            id = order.orderId?.toString() ?: "",
                            title = title,
                            amountRub = if (isPreferentialOrder) 0.0 else priceRub.coerceAtLeast(0.0),
                            timestamp = dateFormatted,
                            isDebit = true,
                            isPreferential = isPreferentialOrder,
                            items = receiptItems
                        )
                    }
                } else {
                    _mealsBalance.value.transactions
                }

                val toPreorderStr = KmpDateHelpers.today().plus(14, DateTimeUnit.DAY).toString()
                val preordersResp = runCatching {
                    MeshNetworkClient.mealsApi.getOrders(
                        token = bearerToken,
                        clientId = clientIdObjectJson,
                        from = todayStr,
                        to = toPreorderStr,
                        limit = 50,
                        orderType = listOf(3),
                        status = listOf(0, 1, 2, 3)
                    )
                }.getOrNull()
                val preordersList = if (preordersResp != null && preordersResp.isSuccessful && preordersResp.body() != null) {
                    preordersResp.body()!!.orders
                        .filter { (it.status ?: 0) != 4 }
                        .map { order ->
                            val complexNames = order.items.mapNotNull { it.complex?.name?.takeIf { n -> n.isNotBlank() } }
                            val dishNames = order.items.flatMap { sub ->
                                val fromComplex = sub.complex?.complexItems.orEmpty().mapNotNull { ci ->
                                    ci.name?.takeIf { it.isNotBlank() }?.let { n ->
                                        val amt = ci.amount ?: 1
                                        if (amt > 1) "$n x$amt" else n
                                    }
                                }
                                val directDish = listOfNotNull(sub.dish?.name?.takeIf { it.isNotBlank() })
                                fromComplex + directDish
                            }
                            val title = complexNames.joinToString(", ").ifBlank {
                                dishNames.firstOrNull() ?: "Заказанный обед"
                            }
                            val rawDate = (order.onDate ?: order.deliveredAt ?: order.createdAt ?: "").take(10)
                            val priceRub = (order.price ?: order.totalPrice ?: 0).toDouble() / 100.0
                            MealPreorderItem(
                                id = order.orderId?.toString() ?: "",
                                date = rawDate,
                                title = title,
                                dishes = dishNames.distinct(),
                                priceRub = priceRub.coerceAtLeast(0.0),
                                status = order.status ?: 0
                            )
                        }
                        .sortedBy { it.date }
                } else {
                    _mealsBalance.value.preorders.orEmpty()
                }

                val updated = _mealsBalance.value.copy(
                    transactions = txList,
                    preorders = preordersList,
                    hotMealSubscribed = _mealsBalance.value.hotMealSubscribed || preordersList.isNotEmpty()
                )
                _mealsBalance.value = updated
                sessionManager.cachedMealsBalance = updated

                // Меню столовой на сегодня (комплексы + буфет)
                refreshMealsMenu()
            }
        } catch (_: Exception) {}

        try {
            // 7. Рейтинг успеваемости (GET /api/ej/rating/v1/rank/class — Москва и региональные ФГИС)
            val effectiveGuid = if (activeGuid.isNotBlank()) activeGuid else sessionManager.cachedProfile?.contingentGuid.orEmpty()
            val effectiveClassUnitId = if (_studentProfile.value.classUnitId > 0) _studentProfile.value.classUnitId else sessionManager.classUnitId
            if (!RegionRegistry.currentRegion.isGosuslugiProvider && !RegionRegistry.currentRegion.isCollege && effectiveGuid.isNotBlank() && effectiveClassUnitId > 0) {
                val ratingResp = MeshNetworkClient.ratingApi.getClassRank(
                    token = bearerToken,
                    subsystem = RegionRegistry.currentRegion.mesSubsystem,
                    clientType = "diary-mobile",
                    personId = effectiveGuid,
                    classUnitId = effectiveClassUnitId,
                    date = todayStr
                )
                if (ratingResp.isSuccessful && ratingResp.body() != null) {
                    val rankList = ratingResp.body()!!
                    val myItem = rankList.find { it.personId.equals(effectiveGuid, ignoreCase = true) }
                    val classRank = myItem?.rank?.rankPlace ?: 0
                    val avgMark = myItem?.rank?.averageMarkFive ?: 0.0
                    val rankDelta = if (myItem?.rank?.rankStatus.equals("UP", ignoreCase = true)) 1 else if (myItem?.rank?.rankStatus.equals("DOWN", ignoreCase = true)) -1 else 0

                    val classmatesMap = _classmates.value.associateBy { it.profileId }
                    val classmatesGamifMap = _classmates.value.associateBy { it.gamificationId }

                    val academicItems = coroutineScope {
                        rankList.map { item ->
                            async(Dispatchers.IO) {
                                val isMe = item.personId.equals(effectiveGuid, ignoreCase = true)
                                val place = item.rank?.rankPlace ?: 0
                                val guid = item.personId.orEmpty()

                                var name = if (isMe) "${_studentProfile.value.lastName} ${_studentProfile.value.firstName} (Вы)" else ""
                                var gamifId = if (isMe) _gamificationProfile.value.gamificationId.orEmpty() else ""
                                var pid = if (isMe) dynamicProfileId else 0L

                                if (!isMe && guid.isNotBlank()) {
                                    val resolved = resolveClassmateIdentity(
                                        bearerToken = bearerToken,
                                        dynamicProfileId = dynamicProfileId,
                                        guid = guid,
                                        classmatesByPid = classmatesMap,
                                        classmatesByGamif = classmatesGamifMap
                                    )
                                    name = resolved.displayName
                                    gamifId = resolved.gamificationId
                                    pid = resolved.profileId
                                }

                                AcademicClassRankItem(
                                    rankPlace = place,
                                    averageMark = item.rank?.averageMarkFive ?: 0.0,
                                    rankStatus = item.rank?.rankStatus ?: "stable",
                                    rankPlace30 = item.rank?.rankPlace30 ?: 0,
                                    averageMark30 = item.rank?.averageMarkFive30 ?: 0.0,
                                    rankStatus30 = item.rank?.rankStatus30 ?: "stable",
                                    isCurrentUser = isMe,
                                    personId = guid,
                                    imageId = item.imageId,
                                    displayName = name,
                                    gamificationId = gamifId,
                                    profileId = pid
                                )
                            }
                        }.awaitAll()
                    }.mapIndexed { idx, it ->
                        if (it.displayName.isBlank()) {
                            it.copy(displayName = "Ученик ${idx + 1}")
                        } else it
                    }

                    val reconciledAcademicItems = sortServerRankItems(academicItems, effectiveGuid)

                    _academicClassRanks.value = reconciledAcademicItems
                    sessionManager.cachedAcademicClassRanks = reconciledAcademicItems
                    RegionDiagnosticsLog.log("MeshRating", "Successfully loaded and resolved ${reconciledAcademicItems.size} academic ranks!")

                    val myItemInReconciled = reconciledAcademicItems.find { it.isCurrentUser }
                    val finalClassRank = myItemInReconciled?.rankPlace?.takeIf { it > 0 } ?: classRank
                    val finalAvgMark = myItemInReconciled?.averageMark?.takeIf { it > 0.0 } ?: avgMark
                    val finalRankDelta = if (myItemInReconciled?.rankStatus.equals("up", ignoreCase = true)) 1 else if (myItemInReconciled?.rankStatus.equals("down", ignoreCase = true)) -1 else rankDelta

                    val rInfo = RatingInfo(
                        classRank = finalClassRank,
                        totalInClass = reconciledAcademicItems.size,
                        score = (finalAvgMark * 20).toInt(),
                        rankChange = finalRankDelta
                    )
                    _ratingInfo.value = rInfo
                    sessionManager.cachedRatingInfo = rInfo

                    if (finalAvgMark > 0.0) {
                        _studentProfile.update { it.copy(gpa = finalAvgMark) }
                        sessionManager.cachedProfile = _studentProfile.value
                    }

                    // Также обновляем рейтинг и средний балл в списке одноклассников
                    if (reconciledAcademicItems.isNotEmpty()) {
                        if (_classmates.value.isEmpty()) {
                            val fallbackFromRanks = reconciledAcademicItems.mapIndexed { idx, item ->
                                val isMe = item.isCurrentUser || item.personId.equals(effectiveGuid, ignoreCase = true)
                                val firstName: String
                                val lastName: String
                                if (isMe) {
                                    firstName = _studentProfile.value.firstName
                                    lastName = _studentProfile.value.lastName
                                } else {
                                    val cleanName = item.displayName.removeSuffix(" (Вы)").trim()
                                    val parts = cleanName.split(" ", limit = 2)
                                    firstName = parts.getOrNull(0).orEmpty()
                                    lastName = parts.getOrNull(1).orEmpty()
                                }
                                val safeProfileId = if (item.profileId != 0L) {
                                    item.profileId
                                } else {
                                    (item.personId.ifBlank { "rank_$idx" }.hashCode().toLong() and 0x7FFFFFFFL).coerceAtLeast(1L) + idx
                                }
                                ClassmateItem(
                                    profileId = safeProfileId,
                                    gamificationId = item.gamificationId,
                                    contingentGuid = item.personId,
                                    firstName = firstName,
                                    lastName = lastName,
                                    rank = item.rankPlace,
                                    spentStars = 0,
                                    averageMark = item.averageMark,
                                    isBirthdayToday = false,
                                    isCurrentUser = isMe
                                )
                            }
                            _classmates.value = fallbackFromRanks
                            sessionManager.cachedClassmates = fallbackFromRanks
                        } else {
                            val rankByPid = reconciledAcademicItems.associateBy { it.profileId }
                            val rankByGamif = reconciledAcademicItems.associateBy { it.gamificationId }
                            val updated = _classmates.value.map { mate ->
                                val foundRank = rankByPid[mate.profileId] ?: rankByGamif[mate.gamificationId]
                                if (foundRank != null) {
                                    mate.copy(
                                        rank = foundRank.rankPlace,
                                        averageMark = foundRank.averageMark
                                    )
                                } else mate
                            }
                            _classmates.value = updated
                            sessionManager.cachedClassmates = updated
                        }
                    }
                }
            }
        } catch (_: Exception) {}
            }

            val attendanceJob = launch {
        scheduleHomeworkJob.join()
        // 8. Посещаемость (Mobile API: GET /api/family/mobile/v1/attendance)
        try {
            if (dynamicStudentId > 0) {
                val attFrom = ru.mesh.expressive.util.DateUtils.getAcademicYearStart()
                val attTo = ru.mesh.expressive.util.DateUtils.getAcademicYearEnd()
                val attResp = fetchMobileOrWeb(
                    mobileCall = { bearer ->
                        MeshNetworkClient.familyMobileApi.getAttendance(
                            token = bearer,
                            profileId = dynamicProfileId,
                            subsystem = RegionRegistry.currentRegion.mesSubsystem,
                            clientType = "diary-mobile",
                            studentId = dynamicStudentId,
                            from = attFrom,
                            to = attTo
                        )
                    },
                    webCall = { raw, bearer ->
                        MeshNetworkClient.familyWebApi.getAttendance(
                            token = raw,
                            profileId = dynamicProfileId,
                            studentId = dynamicStudentId,
                            from = attFrom,
                            to = attTo,
                            bearerToken = bearer
                        )
                    }
                )
                if (attResp.isSuccessful && attResp.body() != null) {
                    val attDto = attResp.body()!!
                    rawAttendanceDto = attDto
                    updateMergedAttendance(attDto = rawAttendanceDto)
                }
            }
        } catch (_: Exception) {}

        // 9. ЕМИАС (Медицинские рекомендации и справки: GET /api/ej/core/family/v1/emias_medical_recommendations)
        try {
            val emiasPersonId = if (activeGuid.isNotEmpty()) activeGuid else dynamicProfileId.toString()
            val emiasResp = MeshNetworkClient.emiasApi.getEmiasMedicalRecommendations(
                token = bearerToken,
                subsystem = "familymp",
                clientType = "diary-mobile",
                profileId = dynamicProfileId,
                personIds = emiasPersonId,
                classUnitId = if (_studentProfile.value.classUnitId > 0) _studentProfile.value.classUnitId else null,
                studentProfileId = if (dynamicProfileId > 0) dynamicProfileId else null,
                startDate = "2025-09-01",
                endDate = todayStr,
                page = 1,
                perPage = 100
            )
            if (emiasResp.isSuccessful && emiasResp.body() != null) {
                val recommendations = emiasResp.body()!!
                val sickDates = recommendations.filter { it.type == "SICK" }.mapNotNull { it.date.takeIf { d -> d.isNotBlank() } }.sorted()
                val exemptDates = recommendations.filter { it.type == "EXEMPT" }.mapNotNull { it.date.takeIf { d -> d.isNotBlank() } }.sorted()

                // Group illness dates with <= 3 day gap (handling weekends)
                val sickIntervals = mutableListOf<Pair<String, String>>()
                if (sickDates.isNotEmpty()) {
                    var start = sickDates[0]
                    var prev = sickDates[0]
                    for (i in 1 until sickDates.size) {
                        val curr = sickDates[i]
                        val diffDays = KmpDateHelpers.daysBetween(prev, curr)?.toLong() ?: 10L

                        if (diffDays <= 3) {
                            prev = curr
                        } else {
                            sickIntervals.add(start to prev)
                            start = curr
                            prev = curr
                        }
                    }
                    sickIntervals.add(start to prev)
                }

                val records = sickIntervals.mapIndexed { idx, (startD, endD) ->
                    val linkedExempt = exemptDates.filter { ed -> ed >= startD }
                    val exemptEnd = linkedExempt.maxOrNull()
                    val isRecentOrActive = (KmpDateHelpers.daysBetween(todayStr, endD) ?: -1) >= 0

                    val peExemptionText = if (exemptEnd != null) "до $exemptEnd" else "Не требуется"

                    EmiasRecord(
                        id = "emias_${startD}_$idx",
                        certificateNumber = "Справка 095/у (ЕМИАС)",
                        clinicName = "Детская городская поликлиника ДЗМ",
                        startDate = startD,
                        endDate = endD,
                        diagnosis = "Освобождение по болезни (ОРВИ)",
                        physicalCultureExemptionUntil = peExemptionText,
                        status = if (isRecentOrActive) "Действительна" else "Закрыта"
                    )
                }

                if (records.isNotEmpty()) {
                    val currentYearRecords = records.filter { it.startDate >= ru.mesh.expressive.util.DateUtils.getAcademicYearStart() }
                    updateMergedAttendance(emias = currentYearRecords)
                }
            }
        } catch (_: Exception) {}

        // 10. Проходы и турникеты (GET /api/pass/entrances/v1/visit_durations)
        // Note: Server enforces max 7 days per request
        try {
            if (activeGuid.isNotBlank()) {
                val allVisits = mutableListOf<SchoolVisitRecord>()

                for (chunk in 0 until 4) {
                    val toDate = todayLocal.minus(chunk * 7, DateTimeUnit.DAY)
                    val fromDate = toDate.minus(6, DateTimeUnit.DAY)

                    val chunkToStr = toDate.toString()
                    val chunkFromStr = fromDate.toString()

                    try {
                        val visitResp = MeshNetworkClient.entrancesApi.getVisitDurations(
                            token = bearerToken,
                            subsystem = "familymp",
                            clientType = "diary-mobile",
                            profileId = dynamicProfileId,
                            personId = activeGuid,
                            from = chunkFromStr,
                            to = chunkToStr
                        )
                        if (visitResp.isSuccessful && visitResp.body()?.payload != null) {
                            val payload = visitResp.body()!!.payload
                            payload.forEach { dateVisit ->
                                val dateStr = dateVisit.date
                                dateVisit.visits.forEach { v ->
                                    val inTime = v.timeIn?.takeIf { it != "-" } ?: "--:--"
                                    val isToday = (dateStr == todayStr)
                                    val isCurInSchool = isToday && (v.isIncomplete == true || v.timeOut == "-")
                                    val outTime = if (isCurInSchool) "В школе" else (v.timeOut?.takeIf { it != "-" } ?: "—")
                                    val dur = if (v.duration == "-") "" else (v.duration ?: "")

                                    val prettyDate = when (dateStr) {
                                        todayStr -> "Сегодня"
                                        yesterdayStr -> "Вчера"
                                        else -> KmpDateHelpers.formatDayMonthRu(dateStr)
                                    }

                                    allVisits.add(
                                        SchoolVisitRecord(
                                            date = prettyDate,
                                            timeIn = inTime,
                                            timeOut = outTime,
                                            duration = dur,
                                            isCurrentlyInSchool = isCurInSchool,
                                            rawDate = dateStr
                                        )
                                    )
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }

                if (allVisits.isNotEmpty()) {
                    updateMergedAttendance(visits = allVisits)
                }
            }
        } catch (_: Exception) {}
            }

            val avatarJob = launch {
        // 11. Аватарка профиля (GET /api/avatarmanagement/v1/{userUuid})
        try {
            if (activeGuid.isNotBlank()) {
                val avatarResp = MeshNetworkClient.avatarApi.getAvatars(
                    token = bearerToken,
                    authToken = cleanToken,
                    subsystem = "familymp",
                    clientType = "diary-mobile",
                    userUuid = activeGuid
                )
                if (avatarResp.isSuccessful && avatarResp.body() != null) {
                    val avatars = avatarResp.body()!!
                    val defaultAvatar = avatars.find { it.isDefault } ?: avatars.firstOrNull()
                    if (defaultAvatar != null) {
                        _studentProfile.update {
                            it.copy(
                                avatarUrl = defaultAvatar.url,
                                avatarId = defaultAvatar.id
                            )
                        }
                        sessionManager.cachedProfile = _studentProfile.value
                    }
                }
            }
        } catch (_: Exception) {}
            }

            joinAll(scheduleHomeworkJob, marksJob, periodsJob)
            syncMarksIntoSchedule(_subjectSummaries.value, todayStr, tomorrowStr)
            onCriticalDataReady?.invoke()
        }
    }

    private fun mapLessonDtoList(dtoList: List<LessonScheduleItemResponseDTO>): List<LessonScheduleItem> {
        return dtoList.mapIndexed { index, dto ->
            val teacherFormatted = if (dto.teacher != null) {
                val f = dto.teacher.firstName?.firstOrNull()?.let { "$it." } ?: ""
                val m = dto.teacher.middleName?.firstOrNull()?.let { "$it." } ?: ""
                "${dto.teacher.lastName ?: ""} $f$m".trim()
            } else ""

            val roomFormatted = when {
                !dto.roomNumber.isNullOrBlank() -> "Каб. ${dto.roomNumber}"
                !dto.roomName.isNullOrBlank() -> "Каб. ${dto.roomName}"
                else -> "Кабинет"
            }

            val hwText = deduplicateHomeworkText(dto.lessonHomeworks?.firstOrNull()?.homework)
            val mappedMarks = dto.marks.orEmpty().map { m ->
                val rawStr = m.value?.trim().orEmpty()
                val isPt = m.isPoint == true || rawStr.endsWith(".") || rawStr == "."
                val cleanVal = rawStr.removeSuffix(".").removeSuffix("*").trim().toIntOrNull() ?: 0
                val isCorrected = rawStr.contains("*") || rawStr.endsWith("*")
                MarkItem(
                    id = m.id?.toString() ?: "",
                    subject = dto.subjectName ?: "Урок",
                    subjectId = dto.subjectId ?: 0L,
                    value = cleanVal,
                    rawValue = rawStr,
                    isPoint = isPt,
                    pointDate = m.pointDate,
                    weight = m.weight ?: 1.0,
                    date = dto.date ?: "",
                    topic = m.controlFormName ?: m.comment ?: "",
                    isExam = m.isExam == true,
                    controlFormName = m.controlFormName,
                    comment = m.comment,
                    createdAt = m.createdAt,
                    isPointCorrected = isCorrected,
                    hasCorrection = isCorrected
                )
            }
            val firstMark = dto.marks?.firstOrNull()
            val markVal = firstMark?.value?.toIntOrNull()
            val markW = firstMark?.weight ?: 1.0

            LessonScheduleItem(
                id = dto.id?.toString() ?: "lesson_$index",
                subject = dto.subjectName ?: "Урок",
                lessonNumber = index + 1,
                startTime = dto.beginTime ?: "",
                endTime = dto.endTime ?: "",
                room = roomFormatted,
                teacherName = if (teacherFormatted.isNotBlank()) teacherFormatted else "Учитель",
                isOngoing = false,
                isCanceled = false,
                attendanceStatus = if (dto.isMissedLesson == true) AttendanceType.ABSENT_UNEXCUSED else AttendanceType.PRESENT,
                mark = markVal,
                markWeight = markW,
                marks = mappedMarks,
                homework = hwText
            )
        }
    }

    private fun formatApiDateToReadable(apiDate: String, todayStr: String = "", tomorrowStr: String = ""): String {
        if (apiDate.isBlank()) return ""
        if (todayStr.isNotBlank() && apiDate.startsWith(todayStr)) return "Сегодня"
        if (tomorrowStr.isNotBlank() && apiDate.startsWith(tomorrowStr)) return "Завтра"
        val cleanDate = if (apiDate.length >= 10) apiDate.substring(0, 10) else apiDate
        return KmpDateHelpers.formatDayMonthRu(cleanDate)
    }

    private fun loadDemoData() {
        _studentProfile.value = DemoMockDataProvider.studentProfile
        _scheduleToday.value = DemoMockDataProvider.scheduleToday
        _scheduleTomorrow.value = emptyList()
        _homeworkList.value = DemoMockDataProvider.homeworkList
        _subjectSummaries.value = DemoMockDataProvider.subjectSummaries
        _gamificationProfile.value = DemoMockDataProvider.gamificationProfile
        _starLeaders.value = DemoMockDataProvider.starLeaders
        _classmates.value = DemoMockDataProvider.classmates
        _rewards.value = DemoMockDataProvider.rewards
        _works.value = DemoMockDataProvider.works
        _mealsBalance.value = DemoMockDataProvider.mealsBalance
        _ratingInfo.value = DemoMockDataProvider.ratingInfo
        _attendance.value = DemoMockDataProvider.attendance
        _softSkillsState.value = SoftSkillsDataMapper.buildDemoState()
    }

    suspend fun claimDailyGift(): String = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken
        if (token.isNullOrBlank()) {
            val current = _gamificationProfile.value
            _gamificationProfile.value = current.copy(
                coinsCount = current.coinsCount + 150,
                dailyGiftAvailable = false
            )
            return@withContext "Демо-режим: 150 звезд успешно начислены!"
        }

        val cleanToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L

        try {
            val resp = MeshNetworkClient.gamificationApi.claimSystemGift(
                cleanToken, profileId, "familymp", "diary-mobile"
            )
            if (resp.isSuccessful) {
                val current = _gamificationProfile.value
                _gamificationProfile.value = current.copy(
                    coinsCount = current.coinsCount + 150,
                    dailyGiftAvailable = false
                )
                return@withContext "150 звезд успешно зачислены на ваш баланс!"
            } else {
                _gamificationProfile.value = _gamificationProfile.value.copy(
                    dailyGiftAvailable = false
                )
                return@withContext "Ежедневный подарок уже был получен ранее."
            }
        } catch (_: Exception) {
            _gamificationProfile.value = _gamificationProfile.value.copy(
                dailyGiftAvailable = false
            )
            return@withContext "Ежедневный подарок уже был получен ранее."
        }
    }

    private suspend fun fetchGamificationWorksList(
        bearerToken: String,
        profileId: Long,
        gamifProfileId: String
    ) = coroutineScope {
        if (profileId <= 0L || gamifProfileId.isBlank() || gamifProfileId == "0") {
            return@coroutineScope
        }
        val parallelIds = _studentProfile.value.classLevelId.takeIf { it > 0 }?.let { listOf(it) }
        val accessibleDeferred = async(Dispatchers.IO) {
            runCatching {
                MeshNetworkClient.gamificationApi.searchWorks(
                    token = bearerToken,
                    profileId = profileId,
                    gamificationProfileId = gamifProfileId,
                    request = WorksSearchRequest(
                        pagination = PaginationDTO(pageNumber = 1, pageSize = 20),
                        filters = WorksFiltersDTO(
                            states = listOf("ACCESSIBLE"),
                            workTypeIds = listOf(0),
                            parallelIds = parallelIds
                        )
                    )
                )
            }.getOrNull()
        }
        val wonDeferred = async(Dispatchers.IO) {
            runCatching {
                MeshNetworkClient.gamificationApi.searchWorks(
                    token = bearerToken,
                    profileId = profileId,
                    gamificationProfileId = gamifProfileId,
                    request = WorksSearchRequest(
                        pagination = PaginationDTO(pageNumber = 1, pageSize = 20),
                        filters = WorksFiltersDTO(
                            states = listOf("WON"),
                            workTypeIds = listOf(0),
                            parallelIds = parallelIds
                        )
                    )
                )
            }.getOrNull()
        }
        val accResp = accessibleDeferred.await()
        val wonResp = wonDeferred.await()
        val accItems = if (accResp?.isSuccessful == true) accResp.body()?.items.orEmpty() else null
        val wonItems = if (wonResp?.isSuccessful == true) wonResp.body()?.items.orEmpty() else emptyList()
        if (accItems != null) {
            val combined = (accItems + wonItems).distinctBy { it.id }
            _works.value = combined
            sessionManager.cachedWorks = combined
        }
    }

    suspend fun refreshGamificationWorks() = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken ?: return@withContext
        val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val actualGamifId = (_gamificationProfile.value.id ?: profileId).toString()
        if (profileId <= 0L || actualGamifId.isBlank() || actualGamifId == "0") return@withContext
        try {
            fetchGamificationWorksList(bearerToken, profileId, actualGamifId)
        } catch (_: Exception) {}
    }

    suspend fun launchGamificationWork(work: WorkItem): Result<String> = withContext(Dispatchers.IO) {
        val materialId = work.materialId
            ?: return@withContext Result.failure(IllegalStateException("У задания отсутствует materialId"))
        val token = sessionManager.authToken
            ?: return@withContext Result.failure(IllegalStateException("Требуется авторизация"))
        val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"

        try {
            val region = RegionRegistry.currentRegion
            val baseSchoolUrl = region.apiSchoolUrl.trimEnd('/')
            val launchUrl = "$baseSchoolUrl/${region.ejApiPrefix}/partners/v1/homeworks/launch"
            val profileId = sessionManager.profileId.ifBlank { _studentProfile.value.id }
            val resp = MeshNetworkClient.partnerLaunchApi.launchPartnerHomework(
                url = launchUrl,
                token = bearerToken,
                profileId = profileId,
                subsystem = region.mesSubsystem,
                clientType = "diary-mobile",
                materialId = materialId,
                workId = work.id
            )
            val code = resp.code()
            if (code in 300..399) {
                val resolvedLocation = resolveLaunchUrlCandidate(resp.header("Location"), baseSchoolUrl)
                if (!resolvedLocation.isNullOrBlank()) {
                    return@withContext Result.success(resolvedLocation)
                }
            }
            if (resp.isSuccessful || code in 300..399) {
                val rawBody = (resp.body() ?: resp.errorBodyString())?.trim().orEmpty()
                val jsonUrl = if (rawBody.startsWith("{")) {
                    runCatching {
                        val obj = meshJson.parseToJsonElement(rawBody).jsonObject
                        obj.str("url") ?: obj.str("link")
                    }.getOrNull()
                } else null
                val resolvedBodyUrl = resolveLaunchUrlCandidate(jsonUrl ?: rawBody, baseSchoolUrl)
                if (!resolvedBodyUrl.isNullOrBlank()) {
                    return@withContext Result.success(resolvedBodyUrl)
                }
            }
            Result.failure(IllegalStateException("Не удалось получить ссылку на задание (HTTP $code)"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun claimWorkPoints(work: WorkItem): Result<Int> = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken
        val bearerToken = if (token != null) {
            if (token.startsWith("Bearer ")) token else "Bearer $token"
        } else null

        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val gamifId = _gamificationProfile.value.id?.toString() ?: profileId.toString()

        if (bearerToken != null) {
            try {
                val resp = MeshNetworkClient.gamificationApi.updateWorkPoints(
                    bearerToken,
                    profileId,
                    "familymp",
                    "diary-mobile",
                    gamifId,
                    work.id
                )
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Не удалось начислить звезды (HTTP ${resp.code()})")
                    )
                }
            } catch (e: Exception) {
                return@withContext Result.failure(e)
            }
        }

        val updatedWorks = _works.value.map {
            if (it.id == work.id) it.copy(state = "WON", isPointsAvailable = false, isCompletedLegacy = true) else it
        }
        _works.value = updatedWorks
        sessionManager.cachedWorks = updatedWorks

        val updatedProfile = _gamificationProfile.value.copy(
            coinsCount = _gamificationProfile.value.coinsCount + work.rewardStars
        )
        _gamificationProfile.value = updatedProfile
        sessionManager.cachedGamificationProfile = updatedProfile

        if (bearerToken != null) {
            try {
                val personGuid = _studentProfile.value.contingentGuid
                    .ifBlank { sessionManager.cachedProfile?.contingentGuid.orEmpty() }
                if (personGuid.isNotBlank()) {
                    val profResp = MeshNetworkClient.gamificationApi.getGamificationProfile(
                        bearerToken, profileId, "familymp", "diary-mobile", personGuid
                    )
                    if (profResp.isSuccessful && profResp.body() != null) {
                        val g = profResp.body()!!
                        realCoinsCount = g.coinsCount
                        val synced = g.copy(
                            infiniteStarsOverride = sessionManager.infiniteStarsOverride,
                            coinsCount = g.coinsCount,
                            dailyGiftAvailable = false
                        )
                        _gamificationProfile.value = synced
                        sessionManager.cachedGamificationProfile = synced
                    }
                }
                fetchGamificationWorksList(bearerToken, profileId, gamifId)
            } catch (_: Exception) {}
        }

        Result.success(work.rewardStars)
    }

    suspend fun autoCompleteAllQuests(): AutoCompleteResult = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken
        val bearerToken = if (token != null) {
            if (token.startsWith("Bearer ")) token else "Bearer $token"
        } else null

        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val gamifId = _gamificationProfile.value.id?.toString() ?: profileId.toString()

        var completed = 0
        var starsEarned = 0
        val claimedIds = mutableSetOf<String>()

        val currentWorks = _works.value
        val readyToClaim = currentWorks.filter { it.status == WorkExecutionStatus.PENDING }

        for (work in readyToClaim) {
            if (bearerToken != null) {
                try {
                    val resp = MeshNetworkClient.gamificationApi.updateWorkPoints(
                        bearerToken,
                        profileId,
                        "familymp",
                        "diary-mobile",
                        gamifId,
                        work.id
                    )
                    if (resp.isSuccessful) {
                        completed++
                        starsEarned += work.rewardStars
                        claimedIds.add(work.id)
                    }
                } catch (_: Exception) {}
            } else {
                completed++
                starsEarned += work.rewardStars
                claimedIds.add(work.id)
            }
        }

        if (completed > 0) {
            val updatedWorks = currentWorks.map {
                if (it.id in claimedIds) it.copy(state = "WON", isPointsAvailable = false, isCompletedLegacy = true) else it
            }
            _works.value = updatedWorks
            sessionManager.cachedWorks = updatedWorks
            val currentCoins = _gamificationProfile.value.coinsCount
            val updatedProfile = _gamificationProfile.value.copy(
                coinsCount = currentCoins + starsEarned
            )
            _gamificationProfile.value = updatedProfile
            sessionManager.cachedGamificationProfile = updatedProfile
        }

        AutoCompleteResult(
            completedCount = completed,
            totalStarsEarned = starsEarned,
            message = if (completed > 0)
                "Успешно отправлено $completed заданий! Зачислено +$starsEarned звезд."
            else
                "Нет готовых к сдаче заданий. Сначала выполните доступные задания."
        )
    }

    fun toggleHomework(id: String) {
        val currentList = _homeworkList.value
        var targetHw: HomeworkItem? = null
        val updated = currentList.map {
            if (it.id == id) {
                val newState = !it.isDone
                val copy = it.copy(isDone = newState)
                targetHw = copy
                copy
            } else it
        }
        _homeworkList.value = updated
        sessionManager.cachedHomeworkList = updated

        if (RegionRegistry.currentRegion.isGosuslugiProvider) {
            val epguSid = sessionManager.epguStudentId
            val hwItem = targetHw
            if (hwItem != null && !epguSid.isNullOrBlank()) {
                val parsedDate = runCatching {
                    LocalDate.parse(hwItem.dueDate.ifBlank { hwItem.date }.take(10))
                }.getOrNull() ?: KmpDateHelpers.today()
                val intervalId = ru.mesh.expressive.data.remote.GosuslugiIntervalHelper.intervalIdForDate(parsedDate)
                val nowIso = KmpDateHelpers.nowIsoUtc()
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        executeGosuslugiWithRefresh {
                            gosuslugiApi.completeHomework(
                                EpguHomeworkCompleteRequest(
                                    studentId = epguSid,
                                    homeworks = listOf(
                                        kotlinx.serialization.json.Json.encodeToJsonElement(
                                            EpguHomeworkCompleteItem.serializer(),
                                            EpguHomeworkCompleteItem(
                                                homeworkId = hwItem.homeworkEntryStudentId?.toString() ?: id,
                                                intervalId = intervalId,
                                                completed = hwItem.isDone,
                                                completeDatetime = if (hwItem.isDone) nowIso else null
                                            )
                                        )
                                    )
                                )
                            )
                        }
                    }.onFailure {
                        ru.mesh.expressive.util.RegionDiagnosticsLog.log("HOMEWORK", "epgu completeHomework failed: ${it.message}")
                    }
                }
            }
            return
        }

        val hwItem = targetHw
        val token = sessionManager.authToken
        if (hwItem != null && !token.isNullOrBlank()) {
            val cleanToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
            val profileId = sessionManager.profileId.toLongOrNull()
                ?: _studentProfile.value.id.toLongOrNull()?.takeIf { it > 0L }
                ?: 0L
            val studentId = _studentProfile.value.id.toLongOrNull()?.takeIf { it > 0L } ?: profileId
            val lessonSource = hwItem.lessonId?.let { lid ->
                _weekSchedule.value.values.asSequence().flatten()
                    .firstOrNull { it.id == lid.toString() }?.source
            }
            var hwType = when {
                hwItem.type.equals("EC", ignoreCase = true) || lessonSource.equals("EC", ignoreCase = true) -> "EC"
                hwItem.type.equals("AE", ignoreCase = true) || lessonSource.equals("AE", ignoreCase = true) -> "AE"
                else -> "OO"
            }

            fun revertOptimisticToggle(desiredDone: Boolean) {
                val reverted = _homeworkList.value.map {
                    if (it.id == id) it.copy(isDone = !desiredDone) else it
                }
                _homeworkList.value = reverted
                sessionManager.cachedHomeworkList = reverted
            }

            CoroutineScope(Dispatchers.IO).launch {
                val desiredDone = hwItem.isDone
                try {
                    suspend fun sendMark(entryId: Long, eduType: String) = if (desiredDone) {
                        MeshNetworkClient.familyMobileApi.markHomeworkDone(
                            cleanToken, profileId, "familymp", "diary-mobile", entryId, eduType
                        )
                    } else {
                        MeshNetworkClient.familyMobileApi.markHomeworkUndone(
                            cleanToken, profileId, "familymp", "diary-mobile", entryId, eduType
                        )
                    }

                    suspend fun resolveFromHomeworksShort(): Pair<Long, String?>? {
                        val dateKey = (hwItem.rawTargetDate.ifBlank { hwItem.rawDueDate })
                            .substringBefore("T")
                            .trim()
                        if (dateKey.length != 10 || studentId <= 0L) return null
                        val freshResp = runCatching {
                            MeshNetworkClient.familyMobileApi.getHomeworksShort(
                                token = cleanToken,
                                profileId = profileId,
                                studentId = studentId,
                                from = dateKey,
                                to = dateKey
                            )
                        }.getOrNull()
                        val targetDescNorm = hwItem.description.trim().lowercase().replace(Regex("\\s+"), " ")
                        val matchedDto = freshResp?.body()?.payload.orEmpty().firstOrNull { dto ->
                            val sameLesson = hwItem.lessonId != null && dto.lessonId == hwItem.lessonId
                            val sameSubject = dto.subjectName.equals(hwItem.subject, ignoreCase = true)
                            val dtoDescNorm = dto.description.orEmpty().trim().lowercase().replace(Regex("\\s+"), " ")
                            val sameDesc = dtoDescNorm == targetDescNorm
                            (sameLesson && sameSubject) || (sameSubject && sameDesc)
                        }
                        val resolvedId = matchedDto?.homeworkEntryStudentId?.takeIf { it > 0L } ?: return null
                        return resolvedId to matchedDto.type
                    }

                    suspend fun resolveFromLessonDetails(): Long? {
                        val lid = hwItem.lessonId?.takeIf { it > 0L } ?: return null
                        val effectiveGuid = sessionManager.cachedProfile?.contingentGuid?.takeIf { it.isNotBlank() }
                            ?: _studentProfile.value.contingentGuid
                        val detailType = when (hwType) {
                            "EC" -> "EC"
                            "AE" -> "AE"
                            else -> "PLAN"
                        }
                        val resp = runCatching {
                            MeshNetworkClient.familyMobileApi.getLessonScheduleItemDetails(
                                token = cleanToken,
                                profileId = profileId,
                                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                                clientType = "diary-mobile",
                                lessonId = lid,
                                studentId = studentId,
                                personId = effectiveGuid,
                                type = detailType
                            )
                        }.getOrNull() ?: return null
                        if (!resp.isSuccessful) return null
                        return resp.body()?.lessonHomeworks?.firstOrNull()?.homeworkEntryStudentId?.takeIf { it > 0L }
                    }

                    var hId = hwItem.homeworkEntryStudentId ?: id.toLongOrNull()
                    if (hId == null) {
                        val fromShort = resolveFromHomeworksShort()
                        if (fromShort != null) {
                            hId = fromShort.first
                            fromShort.second?.takeIf { it.isNotBlank() }?.let { hwType = it }
                        } else {
                            hId = resolveFromLessonDetails()
                        }
                        if (hId != null) {
                            val patchedList = _homeworkList.value.map {
                                if (it.id == id) it.copy(homeworkEntryStudentId = hId, type = hwType) else it
                            }
                            _homeworkList.value = patchedList
                            sessionManager.cachedHomeworkList = patchedList
                        } else {
                            ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                                "HOMEWORK",
                                "markHomework skipped: cannot resolve homeworkEntryStudentId for id=$id type=$hwType"
                            )
                            revertOptimisticToggle(desiredDone)
                            return@launch
                        }
                    }

                    var resp = sendMark(hId, hwType)
                    if (!resp.isSuccessful && (resp.code() == 400 || resp.code() == 404 || resp.code() == 500)) {
                        val fromShort = resolveFromHomeworksShort()
                        if (fromShort != null && (fromShort.first != hId || !fromShort.second.isNullOrBlank())) {
                            val freshId = fromShort.first
                            val freshType = fromShort.second?.takeIf { it.isNotBlank() } ?: hwType
                            val patchedList = _homeworkList.value.map {
                                if (it.id == id) it.copy(homeworkEntryStudentId = freshId, type = freshType) else it
                            }
                            _homeworkList.value = patchedList
                            sessionManager.cachedHomeworkList = patchedList
                            resp = sendMark(freshId, freshType)
                        }
                    }

                    if (!resp.isSuccessful) {
                        ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                            "HOMEWORK",
                            "markHomework(done=$desiredDone, id=$hId, type=$hwType, pid=$profileId) -> HTTP ${resp.code()}"
                        )
                        revertOptimisticToggle(desiredDone)
                    }
                } catch (e: Exception) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log("HOMEWORK", "markHomework error: ${e.message}")
                    revertOptimisticToggle(desiredDone)
                }
            }
        }
    }

    fun setInfiniteStars(enabled: Boolean) {
        sessionManager.infiniteStarsOverride = enabled
        val current = _gamificationProfile.value
        val restoredCoins = if (current.coinsCount == 999999999) {
            realCoinsCount ?: 0
        } else {
            realCoinsCount = current.coinsCount
            current.coinsCount
        }
        val updated = current.copy(
            coinsCount = restoredCoins,
            infiniteStarsOverride = enabled
        )
        _gamificationProfile.value = updated
        sessionManager.cachedGamificationProfile = updated
    }

    fun unlockReward(id: String) {
        val reward = _rewards.value.find { it.id == id } ?: return
        val profile = _gamificationProfile.value
        if (profile.coinsCount >= reward.costStars || profile.infiniteStarsOverride) {
            val newSpent = profile.coinsSpent + reward.costStars
            if (!profile.infiniteStarsOverride) {
                _gamificationProfile.value = profile.copy(
                    coinsCount = profile.coinsCount - reward.costStars,
                    coinsSpent = newSpent
                )
            }
            _rewards.value = _rewards.value.map {
                if (it.id == id) it.copy(isUnlocked = true) else it
            }
        }
    }

    suspend fun fetchSchoolClasses(): List<SchoolClassSearchItem> = withContext(Dispatchers.IO) {
        if (RegionRegistry.currentRegion.isGosuslugiProvider) return@withContext emptyList()
        val token = sessionManager.authToken ?: return@withContext emptyList()
        val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        var orgId = _studentProfile.value.globalSchoolId
        if (orgId <= 0L) {
            runCatching {
                val rawToken = token.removePrefix("Bearer ").trim()
                val profResp = MeshNetworkClient.familyWebApi.getProfile(
                    token = rawToken,
                    profileId = profileId,
                    bearerToken = bearerToken
                )
                val child = profResp.body()?.children?.firstOrNull()
                orgId = child?.school?.globalSchoolId ?: child?.school?.id ?: 0L
                if (orgId > 0L) {
                    _studentProfile.value = _studentProfile.value.copy(globalSchoolId = orgId)
                }
            }
        }
        if (orgId <= 0L) return@withContext emptyList()
        runCatching {
            val resp = MeshNetworkClient.gamificationApi.searchClasses(
                token = bearerToken,
                profileId = profileId,
                request = ClassesSearchRequestBody(filters = ClassesSearchFilters(organizationId = orgId))
            )
            if (resp.isSuccessful) {
                resp.body().orEmpty()
                    .filter { it.uid.isNotBlank() }
                    .sortedWith(compareBy<SchoolClassSearchItem>({ it.parallelId ?: 99 }, { it.letter ?: "" }, { it.displayName }))
            } else emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun fetchClassStudents(classUid: String): List<ClassmateItem> = withContext(Dispatchers.IO) {
        if (classUid.isBlank() || RegionRegistry.currentRegion.isGosuslugiProvider) return@withContext emptyList()
        val token = sessionManager.authToken ?: return@withContext emptyList()
        val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val myGamifId = _gamificationProfile.value.gamificationId.orEmpty()
        runCatching {
            val resp = MeshNetworkClient.gamificationApi.getPersonsSearch(
                token = bearerToken,
                profileId = profileId,
                request = PersonsSearchFilterBody(filters = ClassUidFilter(classUid = classUid))
            )
            if (resp.isSuccessful) {
                resp.body().orEmpty().mapIndexed { idx, p ->
                    val fullName = "${p.firstName} ${p.lastName}".trim()
                    val isMe = myGamifId.isNotBlank() && p.gamificationId.equals(myGamifId, ignoreCase = true)
                    ClassmateItem(
                        profileId = idx.toLong(),
                        gamificationId = p.gamificationId,
                        firstName = p.firstName,
                        lastName = p.lastName,
                        isBirthdayToday = p.isBirthdayToday,
                        isCurrentUser = isMe
                    )
                }
            } else emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun sendGift(
        rewardId: String,
        costStars: Int,
        gamificationId: String,
        comment: String,
        isAnonymous: Boolean
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val rawToken = sessionManager.authToken
        if (rawToken.isNullOrBlank()) {
            return@withContext Pair(false, "Необходимо войти в аккаунт через mos.ru")
        }
        val cleanToken = if (rawToken.startsWith("Bearer ", ignoreCase = true)) {
            rawToken.substring(7).trim()
        } else {
            rawToken.trim()
        }
        val bearerToken = "Bearer $cleanToken"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val senderGamifId = _gamificationProfile.value.id?.toString() ?: profileId.toString()

        val currentStars = _gamificationProfile.value.coinsCount
        if (currentStars < costStars) {
            val msg = if (_gamificationProfile.value.infiniteStarsOverride) {
                "В режиме бесконечных звезд отправка подарка на сервер недоступна без реальных звезд"
            } else {
                "Недостаточно звезд на балансе"
            }
            return@withContext Pair(false, msg)
        }

        if (rawToken.isNullOrBlank()) {
            if (!_gamificationProfile.value.infiniteStarsOverride) {
                val newBalance = (_gamificationProfile.value.coinsCount - costStars).coerceAtLeast(0)
                val newSpent = _gamificationProfile.value.coinsSpent + costStars
                _gamificationProfile.value = _gamificationProfile.value.copy(
                    coinsCount = newBalance,
                    coinsSpent = newSpent
                )
            }
            val targetReward = _rewards.value.find { it.id == rewardId }
            val nowIso = KmpDateHelpers.nowIsoUtc()
            val localItem = ProfileRewardItem(
                id = KmpDateHelpers.nowEpochMillis(),
                name = targetReward?.title ?: "Подарок",
                comment = comment.ifBlank { null },
                sendingMode = if (isAnonymous) "PRIVATE" else "PUBLIC",
                imageUrl = targetReward?.iconName,
                animationUrl = targetReward?.animationUrl,
                purchasedAt = nowIso,
                from = PersonSearchItem(id = 1L, firstName = _studentProfile.value.firstName.ifBlank { "Я" }),
                to = PersonSearchItem(id = 2L, firstName = if (gamificationId == "SELF") "Себе" else gamificationId)
            )
            _profileRewards.value = listOf(localItem) + _profileRewards.value
            sessionManager.cachedProfileRewards = _profileRewards.value
            return@withContext Pair(true, "Подарок успешно подарен!")
        }

        try {
            val recipientId: Long
            val recipientName: String

            val isSelf = gamificationId.trim().uppercase() in listOf("SELF", "MY_SELF") ||
                         (_gamificationProfile.value.gamificationId != null && gamificationId.trim().equals(_gamificationProfile.value.gamificationId, ignoreCase = true))

            if (isSelf) {
                recipientId = _gamificationProfile.value.id ?: profileId
                recipientName = _studentProfile.value.firstName.ifBlank { "себя" }
            } else {
                val personResp = MeshNetworkClient.gamificationApi.getPersonByGamificationId(
                    bearerToken, profileId, "familymp", "diary-mobile", gamificationId.trim().uppercase()
                )
                if (!personResp.isSuccessful || personResp.body() == null) {
                    return@withContext Pair(false, "Ученик с ID $gamificationId не найден")
                }

                val recipient = personResp.body()!!
                if (!recipient.isReceiveRewardsAllowed) {
                    return@withContext Pair(false, "Пользователь ограничил получение подарков в настройках")
                }
                recipientId = recipient.id
                recipientName = "${recipient.firstName} ${recipient.lastName}"
            }

            val sendResp = MeshNetworkClient.gamificationApi.sendRewardGift(
                bearerToken, profileId, "familymp", "diary-mobile",
                senderGamifId,
                rewardId,
                SendRewardGiftRequest(
                    comment = comment,
                    recipientProfileIds = listOf(recipientId),
                    sendingMode = if (isAnonymous) "PRIVATE" else "PUBLIC"
                )
            )

            if (sendResp.isSuccessful) {
                val newBalance = (_gamificationProfile.value.coinsCount - costStars).coerceAtLeast(0)
                val newSpent = _gamificationProfile.value.coinsSpent + costStars
                realCoinsCount = newBalance
                val updated = _gamificationProfile.value.copy(
                    coinsCount = newBalance,
                    coinsSpent = newSpent
                )
                _gamificationProfile.value = updated
                sessionManager.cachedGamificationProfile = updated

                val targetReward = _rewards.value.find { it.id == rewardId }
                val nowIso = KmpDateHelpers.nowIsoUtc()
                val localItem = ProfileRewardItem(
                    id = KmpDateHelpers.nowEpochMillis(),
                    name = targetReward?.title ?: "Подарок",
                    comment = comment.ifBlank { null },
                    sendingMode = if (isAnonymous) "PRIVATE" else "PUBLIC",
                    imageUrl = targetReward?.iconName,
                    animationUrl = targetReward?.animationUrl,
                    purchasedAt = nowIso,
                    from = PersonSearchItem(id = _gamificationProfile.value.id ?: profileId, firstName = _studentProfile.value.firstName, lastName = _studentProfile.value.lastName),
                    to = PersonSearchItem(id = recipientId, firstName = recipientName)
                )
                _profileRewards.value = listOf(localItem) + _profileRewards.value
                sessionManager.cachedProfileRewards = _profileRewards.value

                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val refreshed = MeshNetworkClient.gamificationApi.getProfileRewards(
                            token = bearerToken,
                            profileId = profileId,
                            subsystem = "familymp",
                            clientType = "diary-mobile",
                            profileIdPath = senderGamifId,
                            request = ProfileRewardsRequestBody()
                        )
                        if (refreshed.isSuccessful && refreshed.body() != null) {
                            val items = refreshed.body()!!.items
                            if (items.isNotEmpty()) {
                                _profileRewards.value = items
                                sessionManager.cachedProfileRewards = items
                            }
                        }
                    } catch (_: Exception) {}
                }

                return@withContext Pair(true, "Подарок успешно отправлен для $recipientName!")
            } else {
                return@withContext Pair(false, "Ошибка сервера при отправке подарка (${sendResp.code()})")
            }
        } catch (e: Exception) {
            return@withContext Pair(false, "Ошибка: ${e.message ?: "не удалось отправить"}")
        }
    }

    private fun extractAvatarApiError(code: Int, rawBody: String?): String {
        val text = rawBody?.trim().orEmpty()
        if (text.isNotBlank()) {
            val parsed = runCatching {
                val obj = Json.parseToJsonElement(text).jsonObject
                obj.str("message")?.takeIf { it.isNotBlank() }
                    ?: obj.str("error")?.takeIf { it.isNotBlank() }
                    ?: obj.str("detail")?.takeIf { it.isNotBlank() }
            }.getOrNull()
            if (!parsed.isNullOrBlank()) return parsed
            if (text.length <= 160 && !text.startsWith("<")) return text
        }
        return "Ошибка сервера МЭШ (HTTP $code)"
    }

    suspend fun uploadAvatar(fileBytes: ByteArray, fileName: String): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        val activeGuid = _studentProfile.value.contingentGuid
        val token = sessionManager.authToken
        if (token.isNullOrBlank() || activeGuid.isBlank()) {
            val updated = _studentProfile.value.copy(
                avatarUrl = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=400",
                avatarId = 777L
            )
            _studentProfile.value = updated
            sessionManager.cachedProfile = updated
            return@withContext true to null
        }

        val bearerToken = if (token.startsWith("Bearer ", ignoreCase = true)) token else "Bearer $token"
        val cleanToken = token.removePrefix("Bearer ").removePrefix("bearer ").trim()

        try {
            val resp = MeshNetworkClient.avatarApi.uploadAvatar(
                token = bearerToken,
                authToken = cleanToken,
                subsystem = "familymp",
                clientType = "diary-mobile",
                userUuid = activeGuid,
                fileName = fileName,
                fileBytes = fileBytes
            )
            if (resp.isSuccessful && resp.body() != null) {
                val newAvatar = resp.body()!!
                if (!newAvatar.isDefault && newAvatar.id > 0L) {
                    val patchResp = runCatching {
                        MeshNetworkClient.avatarApi.setDefaultAvatar(
                            token = bearerToken,
                            authToken = cleanToken,
                            subsystem = "familymp",
                            clientType = "diary-mobile",
                            userUuid = activeGuid,
                            avatarId = newAvatar.id,
                            isDefault = true
                        )
                    }.getOrNull()
                    if (patchResp != null && !patchResp.isSuccessful) {
                        val err = extractAvatarApiError(patchResp.code(), patchResp.errorBodyString())
                        return@withContext false to err
                    }
                }
                val updated = _studentProfile.value.copy(
                    avatarUrl = newAvatar.url,
                    avatarId = newAvatar.id
                )
                _studentProfile.value = updated
                sessionManager.cachedProfile = updated
                true to null
            } else {
                val err = extractAvatarApiError(resp.code(), resp.errorBodyString())
                false to err
            }
        } catch (e: Exception) {
            false to (e.message ?: "Ошибка сети при загрузке аватара")
        }
    }

    suspend fun deleteAvatar(): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        val activeGuid = _studentProfile.value.contingentGuid
        val currentAvatarId = _studentProfile.value.avatarId
        val token = sessionManager.authToken

        if (token.isNullOrBlank() || activeGuid.isBlank() || currentAvatarId == 0L) {
            val updated = _studentProfile.value.copy(
                avatarUrl = null,
                avatarId = 0L
            )
            _studentProfile.value = updated
            sessionManager.cachedProfile = updated
            return@withContext true to null
        }

        val bearerToken = if (token.startsWith("Bearer ", ignoreCase = true)) token else "Bearer $token"
        val cleanToken = token.removePrefix("Bearer ").removePrefix("bearer ").trim()

        try {
            val resp = MeshNetworkClient.avatarApi.deleteAvatar(
                token = bearerToken,
                authToken = cleanToken,
                subsystem = "familymp",
                clientType = "diary-mobile",
                userUuid = activeGuid,
                avatarId = currentAvatarId
            )
            if (resp.isSuccessful) {
                val updated = _studentProfile.value.copy(
                    avatarUrl = null,
                    avatarId = 0L
                )
                _studentProfile.value = updated
                sessionManager.cachedProfile = updated
                true to null
            } else {
                val err = extractAvatarApiError(resp.code(), resp.errorBodyString())
                false to err
            }
        } catch (e: Exception) {
            false to (e.message ?: "Ошибка сети при удалении аватара")
        }
    }

    suspend fun fetchFeedRewards(
        targetProfileId: Long? = null,
        from: String? = null,
        to: String? = null
    ): List<ProfileRewardItem> = withContext(Dispatchers.IO) {
        val rawToken = sessionManager.authToken
        val bearerToken = if (!rawToken.isNullOrBlank() && !rawToken.startsWith("Bearer ")) "Bearer $rawToken" else rawToken.orEmpty()
        val profileIdLong = sessionManager.profileId.toLongOrNull() ?: 0L
        val gamifId = _gamificationProfile.value.id ?: profileIdLong
        val actualProfileId = (targetProfileId ?: gamifId).toString()

        if (bearerToken.isBlank()) return@withContext emptyList()

        try {
            val resp = MeshNetworkClient.gamificationApi.getProfileRewards(
                token = bearerToken,
                profileId = profileIdLong,
                subsystem = "familymp",
                clientType = "diary-mobile",
                profileIdPath = actualProfileId,
                from = from,
                to = to,
                request = ProfileRewardsRequestBody(
                    pagination = RewardsPaginationDTO(pageNumber = 1, pageSize = 50),
                    sorting = ProfileRewardsSortingDTO(orderBy = "purchasedAt", direction = "DESC")
                )
            )
            if (resp.isSuccessful && resp.body() != null) {
                return@withContext resp.body()!!.items
            }
        } catch (_: Exception) {}
        emptyList()
    }

    suspend fun fetchMyPersonalRewards(): List<ProfileRewardItem> = withContext(Dispatchers.IO) {
        val received = fetchFeedRewards(from = "ALL", to = "ME")
        val sent = fetchFeedRewards(from = "ME", to = "OTHERS")
        val combined = (received + sent).distinctBy { it.profileRewardId.takeIf { id -> id > 0 } ?: it.id }
            .sortedByDescending { it.purchasedAt.orEmpty() }
        combined
    }

    suspend fun fetchSubjectClassRank(
        subjectId: Long? = null,
        subjectName: String? = null,
        targetDate: String? = null
    ): List<AcademicClassRankItem> = withContext(Dispatchers.IO) {
        if (RegionRegistry.currentRegion.isGosuslugiProvider || RegionRegistry.currentRegion.isCollege) {
            return@withContext emptyList()
        }
        val token = sessionManager.authToken ?: return@withContext emptyList()
        val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val effectiveGuid = (sessionManager.cachedProfile?.contingentGuid
            ?: _studentProfile.value.contingentGuid).trim()
        if (effectiveGuid.isBlank()) {
            return@withContext emptyList()
        }
        val effectiveClassUnitId = if (_studentProfile.value.classUnitId > 0) _studentProfile.value.classUnitId else sessionManager.classUnitId
        val requestDate = targetDate?.takeIf { it.isNotBlank() }
            ?: KmpDateHelpers.todayIso()
        val dynamicProfileId = sessionManager.profileId.toLongOrNull() ?: 0L

        try {
            var resolvedSubjectId = subjectId
            var subjectsRankJson: JsonElement? = null

            suspend fun fetchSubjectsRankJson(): JsonElement? {
                if (subjectsRankJson != null) return subjectsRankJson
                val subjRankResp = runCatching {
                    MeshNetworkClient.ratingApi.getSubjectsRank(
                        token = bearerToken,
                        subsystem = RegionRegistry.currentRegion.mesSubsystem,
                        clientType = "diary-mobile",
                        personId = effectiveGuid,
                        beginDate = requestDate,
                        endDate = requestDate
                    )
                }.getOrNull()
                if (subjRankResp != null && subjRankResp.isSuccessful) {
                    subjectsRankJson = subjRankResp.body()
                }
                return subjectsRankJson
            }

            if (resolvedSubjectId != null && resolvedSubjectId <= 0L && !subjectName.isNullOrBlank()) {
                val arr = fetchSubjectsRankJson() as? JsonArray
                if (arr != null) {
                    for (el in arr) {
                        val obj = el as? JsonObject ?: continue
                        val sName = obj["subjectName"]?.strOrNull()?.trim()
                        val sId = obj["subjectId"]?.asPrimOrNull()?.longOrNull ?: 0L
                        if (sId > 0L && sName.equals(subjectName.trim(), ignoreCase = true)) {
                            resolvedSubjectId = sId
                            break
                        }
                    }
                }
            }

            var ratingResp = if (resolvedSubjectId == null || resolvedSubjectId > 0L) {
                MeshNetworkClient.ratingApi.getClassRank(
                    token = bearerToken,
                    subsystem = RegionRegistry.currentRegion.mesSubsystem,
                    clientType = "diary-mobile",
                    personId = effectiveGuid,
                    classUnitId = effectiveClassUnitId,
                    date = requestDate,
                    subjectId = resolvedSubjectId
                )
            } else null

            if (resolvedSubjectId != null && resolvedSubjectId > 0L &&
                (ratingResp == null || !ratingResp.isSuccessful || ratingResp.body().isNullOrEmpty())
            ) {
                val noClassResp = runCatching {
                    MeshNetworkClient.ratingApi.getClassRank(
                        token = bearerToken,
                        subsystem = RegionRegistry.currentRegion.mesSubsystem,
                        clientType = "diary-mobile",
                        personId = effectiveGuid,
                        classUnitId = null,
                        date = requestDate,
                        subjectId = resolvedSubjectId
                    )
                }.getOrNull()
                if (noClassResp != null && noClassResp.isSuccessful && !noClassResp.body().isNullOrEmpty()) {
                    ratingResp = noClassResp
                }
            }

            if (ratingResp != null && ratingResp.isSuccessful && !ratingResp.body().isNullOrEmpty()) {
                val rankList = ratingResp.body()!!
                val classmatesMap = _classmates.value.associateBy { it.profileId }
                val classmatesGamifMap = _classmates.value.associateBy { it.gamificationId }
                val cachedRanksMap = _academicClassRanks.value.associateBy { it.personId }

                val items = coroutineScope {
                    rankList.map { item ->
                        async(Dispatchers.IO) {
                            val isMe = item.personId.equals(effectiveGuid, ignoreCase = true)
                            val place = item.rank?.rankPlace ?: 0
                            val guid = item.personId.orEmpty()

                            val existing = cachedRanksMap[guid]
                            val rawExistingName = existing?.displayName.orEmpty()
                            var name = if (rawExistingName.startsWith("Ученик ") || rawExistingName == "Одноклассник") "" else rawExistingName
                            var gamifId = existing?.gamificationId ?: ""
                            var pid = existing?.profileId ?: 0L

                            if (isMe) {
                                name = "${_studentProfile.value.lastName} ${_studentProfile.value.firstName} (Вы)"
                                gamifId = _gamificationProfile.value.gamificationId.orEmpty()
                                pid = dynamicProfileId
                            } else if (name.isBlank() && guid.isNotBlank()) {
                                val resolved = resolveClassmateIdentity(
                                    bearerToken = bearerToken,
                                    dynamicProfileId = dynamicProfileId,
                                    guid = guid,
                                    classmatesByPid = classmatesMap,
                                    classmatesByGamif = classmatesGamifMap
                                )
                                name = resolved.displayName
                                if (resolved.gamificationId.isNotBlank()) gamifId = resolved.gamificationId
                                if (resolved.profileId > 0L) pid = resolved.profileId
                            }

                            AcademicClassRankItem(
                                rankPlace = place,
                                averageMark = item.rank?.averageMarkFive ?: 0.0,
                                rankStatus = item.rank?.rankStatus ?: "stable",
                                rankPlace30 = item.rank?.rankPlace30 ?: 0,
                                averageMark30 = item.rank?.averageMarkFive30 ?: 0.0,
                                rankStatus30 = item.rank?.rankStatus30 ?: "stable",
                                isCurrentUser = isMe,
                                personId = guid,
                                imageId = item.imageId,
                                displayName = name,
                                gamificationId = gamifId,
                                profileId = pid
                            )
                        }
                    }.awaitAll()
                }.mapIndexed { idx, it ->
                    if (it.displayName.isBlank()) {
                        it.copy(displayName = "Ученик ${idx + 1}")
                    } else it
                }

                val reconciledItems = sortServerRankItems(items, effectiveGuid)
                if (subjectId != null) {
                    _cachedSubjectRanksMap[subjectId] = reconciledItems
                }
                return@withContext reconciledItems
            }

            if (subjectId != null) {
                val arr = fetchSubjectsRankJson() as? JsonArray
                if (arr != null) {
                    val matchedObj = arr.asSequence()
                        .mapNotNull { it as? JsonObject }
                        .firstOrNull { obj ->
                            val sId = obj["subjectId"]?.asPrimOrNull()?.longOrNull ?: 0L
                            val sName = obj["subjectName"]?.strOrNull()?.trim()
                            (resolvedSubjectId != null && resolvedSubjectId > 0L && sId == resolvedSubjectId) ||
                                (!subjectName.isNullOrBlank() && sName.equals(subjectName.trim(), ignoreCase = true))
                        }
                    val rankObj = matchedObj?.get("rank") as? JsonObject
                    if (rankObj != null) {
                        val place = rankObj["rankPlace"]?.asPrimOrNull()?.intOrNull ?: 0
                        val avgFive = rankObj["averageMarkFive"]?.asPrimOrNull()?.doubleOrNull ?: 0.0
                        val status = rankObj["rankStatus"]?.strOrNull() ?: "stable"
                        val place30 = rankObj["rankPlace30"]?.asPrimOrNull()?.intOrNull ?: 0
                        val avgFive30 = rankObj["averageMarkFive30"]?.asPrimOrNull()?.doubleOrNull ?: 0.0
                        val status30 = rankObj["rankStatus30"]?.strOrNull() ?: "stable"
                        if (place > 0 || avgFive > 0.0 || place30 > 0 || avgFive30 > 0.0) {
                            val selfItem = AcademicClassRankItem(
                                rankPlace = place,
                                averageMark = avgFive,
                                rankStatus = status,
                                rankPlace30 = place30,
                                averageMark30 = avgFive30,
                                rankStatus30 = status30,
                                isCurrentUser = true,
                                personId = effectiveGuid,
                                imageId = null,
                                displayName = "${_studentProfile.value.lastName} ${_studentProfile.value.firstName} (Вы)".trim(),
                                gamificationId = _gamificationProfile.value.gamificationId.orEmpty(),
                                profileId = dynamicProfileId
                            )
                            val singleList = listOf(selfItem)
                            _cachedSubjectRanksMap[subjectId] = singleList
                            return@withContext singleList
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        val cached = if (subjectId != null) _cachedSubjectRanksMap[subjectId] else null
        if (!cached.isNullOrEmpty()) {
            return@withContext sortServerRankItems(cached, effectiveGuid)
        }
        emptyList()
    }

    suspend fun fetchMarkDetails(markId: Long): DetailedMarkResponseDTO? = withContext(Dispatchers.IO) {
        if (RegionRegistry.currentRegion.isGosuslugiProvider) {
            val idStr = markId.toString()
            val found = _subjectSummaries.value.flatMap { it.marks }.firstOrNull { it.id == idStr }
            return@withContext found?.let { m ->
                DetailedMarkResponseDTO(
                    id = markId,
                    value = m.rawValue,
                    weight = m.weight,
                    controlFormName = m.controlFormName,
                    comment = m.comment,
                    createdAt = m.createdAt ?: m.date
                )
            }
        }
        val token = sessionManager.authToken
        if (!token.isNullOrBlank()) {
            val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
            val dynamicProfileId = sessionManager.profileId.toLongOrNull() ?: 0L
            val effectiveGuid = sessionManager.cachedProfile?.contingentGuid
                ?: _studentProfile.value.contingentGuid
            if (effectiveGuid.isBlank()) return@withContext null
            return@withContext try {
                val resp = MeshNetworkClient.familyMobileApi.getMarkDetails(
                    token = bearerToken,
                    profileId = dynamicProfileId,
                    subsystem = "familymp",
                    clientType = "diary-mobile",
                    markId = markId,
                    personId = effectiveGuid
                )
                if (resp.isSuccessful) resp.body() else null
            } catch (_: Exception) {
                null
            }
        }
        // Fallback for demo mode and mock data with correction history
        DetailedMarkResponseDTO(
            id = markId,
            value = "5",
            weight = 1.5,
            controlFormName = "Контрольная работа",
            comment = "Работа пересдана, точка исправлена на отлично",
            createdAt = "2026-11-02T10:15:00Z",
            history = listOf(
                MarkHistoryItemDTO(
                    date = "2026-10-25T08:30:00Z",
                    before = SimpleMarkDTO(id = markId, value = ".", isPoint = true, weight = 1.5, createdAt = "2026-10-25T08:30:00Z"),
                    after = SimpleMarkDTO(id = markId, value = "5", isPoint = false, weight = 1.5, createdAt = "2026-11-02T10:15:00Z")
                )
            )
        )
    }

    suspend fun fetchLessonClassRank(lesson: LessonScheduleItem): List<AcademicClassRankItem> = withContext(Dispatchers.IO) {
        if (!RegionRegistry.currentRegion.supportsMoscowExclusiveFeatures) {
            return@withContext emptyList()
        }
        val token = sessionManager.authToken ?: return@withContext emptyList()
        val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val effectiveGuid = (sessionManager.cachedProfile?.contingentGuid
            ?: _studentProfile.value.contingentGuid).trim()
        if (effectiveGuid.isBlank()) {
            return@withContext emptyList()
        }
        val effectiveClassUnitId = if (_studentProfile.value.classUnitId > 0) _studentProfile.value.classUnitId else sessionManager.classUnitId
        val lessonDate = lesson.date.ifBlank {
            lesson.markCreatedAt?.take(10) ?: KmpDateHelpers.todayIso()
        }
        val cacheKey = "${lessonDate}_${lesson.subjectId}_${lesson.subject}_${lesson.id}"
        val dynamicProfileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val userLessonMark = lesson.mark ?: 0

        _cachedLessonRanksMap[cacheKey]?.let { return@withContext it }

        try {
            var rankList: List<ClassRankPersonItem>? = null
            if (lesson.subjectId > 0) {
                val subjResp = MeshNetworkClient.ratingApi.getClassRank(
                    token = bearerToken,
                    subsystem = "familymp",
                    clientType = "diary-mobile",
                    personId = effectiveGuid,
                    classUnitId = effectiveClassUnitId,
                    date = lessonDate,
                    subjectId = lesson.subjectId
                )
                if (subjResp.isSuccessful && !subjResp.body().isNullOrEmpty()) {
                    rankList = subjResp.body()
                }
            }

            if (rankList.isNullOrEmpty()) {
                val dateResp = MeshNetworkClient.ratingApi.getClassRank(
                    token = bearerToken,
                    subsystem = "familymp",
                    clientType = "diary-mobile",
                    personId = effectiveGuid,
                    classUnitId = effectiveClassUnitId,
                    date = lessonDate,
                    subjectId = null
                )
                if (dateResp.isSuccessful && dateResp.body() != null) {
                    rankList = dateResp.body()
                }
            }

            if (!rankList.isNullOrEmpty()) {
                val classmatesByGuid = _classmates.value.associateBy { it.contingentGuid.lowercase() }
                val classmatesByPid = _classmates.value.associateBy { it.profileId }
                val classmatesByGamif = _classmates.value.associateBy { it.gamificationId }
                val cachedRanksMap = _academicClassRanks.value.associateBy { it.personId.lowercase() }

                val items = coroutineScope {
                    rankList.map { item ->
                        async(Dispatchers.IO) {
                            val isMe = item.personId.equals(effectiveGuid, ignoreCase = true)
                            val guid = item.personId.orEmpty()
                            val lowerGuid = guid.lowercase()

                            val existing = cachedRanksMap[lowerGuid]
                            val cm = classmatesByGuid[lowerGuid] ?: (existing?.profileId?.let { classmatesByPid[it] })
                            val rawExistingName = existing?.displayName.orEmpty()
                            var name = if (rawExistingName.startsWith("Ученик ") || rawExistingName == "Одноклассник") "" else rawExistingName
                            var gamifId = existing?.gamificationId ?: cm?.gamificationId.orEmpty()
                            var pid = existing?.profileId ?: cm?.profileId ?: 0L

                            if (isMe) {
                                name = "${_studentProfile.value.lastName} ${_studentProfile.value.firstName} (Вы)"
                                gamifId = _gamificationProfile.value.gamificationId.orEmpty()
                                pid = dynamicProfileId
                            } else if (name.isBlank() && cm != null) {
                                name = "${cm.lastName} ${cm.firstName}".trim()
                            } else if (name.isBlank() && guid.isNotBlank()) {
                                val resolved = resolveClassmateIdentity(
                                    bearerToken = bearerToken,
                                    dynamicProfileId = dynamicProfileId,
                                    guid = guid,
                                    classmatesByPid = classmatesByPid,
                                    classmatesByGamif = classmatesByGamif
                                )
                                name = resolved.displayName
                                if (resolved.gamificationId.isNotBlank()) gamifId = resolved.gamificationId
                                if (resolved.profileId > 0L) pid = resolved.profileId
                            }

                            val serverAvg = item.rank?.averageMarkFive ?: 0.0
                            val assignedMark: Int? = if (isMe && userLessonMark > 0) userLessonMark else null
                            val finalScore = if (isMe && userLessonMark > 0) userLessonMark.toDouble() else serverAvg

                            AcademicClassRankItem(
                                rankPlace = item.rank?.rankPlace ?: 1,
                                averageMark = finalScore,
                                rankStatus = item.rank?.rankStatus ?: "stable",
                                isCurrentUser = isMe,
                                personId = guid,
                                imageId = item.imageId,
                                displayName = if (name.isNotBlank()) name else "Одноклассник",
                                gamificationId = gamifId,
                                profileId = pid,
                                lessonMark = assignedMark
                            )
                        }
                    }.awaitAll()
                }

                val rankedItems = items.sortedWith(
                    compareBy<AcademicClassRankItem> { it.rankPlace }
                        .thenByDescending { it.averageMark }
                )

                _cachedLessonRanksMap[cacheKey] = rankedItems
                return@withContext rankedItems
            }
        } catch (_: Exception) {}

        emptyList()
    }

    suspend fun fetchLessonDetails(lessonId: Long, lessonType: String? = null): LessonScheduleItem? = withContext(Dispatchers.IO) {
        val idStr = lessonId.toString()
        val cachedLesson = _weekSchedule.value.values.flatten().firstOrNull { it.id == idStr }
            ?: _scheduleToday.value.firstOrNull { it.id == idStr }
            ?: _scheduleTomorrow.value.firstOrNull { it.id == idStr }
        if (RegionRegistry.currentRegion.isGosuslugiProvider) {
            return@withContext cachedLesson
        }
        val token = sessionManager.authToken ?: return@withContext null
        val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val effectiveGuid = sessionManager.cachedProfile?.contingentGuid?.takeIf { it.isNotBlank() }
            ?: _studentProfile.value.contingentGuid
        val dynamicProfileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val studentId = sessionManager.studentId
        val effectiveType = lessonType?.takeIf { it.isNotBlank() }
            ?: cachedLesson?.source?.takeIf { it.isNotBlank() }
            ?: "PLAN"

        try {
            val resp = MeshNetworkClient.familyMobileApi.getLessonScheduleItemDetails(
                token = bearerToken,
                profileId = dynamicProfileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                clientType = "diary-mobile",
                lessonId = lessonId,
                studentId = studentId,
                personId = effectiveGuid,
                type = effectiveType
            )
            if (resp.isSuccessful && resp.body() != null) {
                val b = resp.body()!!
                val t = b.teacher
                val teacherName = "${t?.lastName.orEmpty()} ${t?.firstName.orEmpty()} ${t?.middleName.orEmpty()}".trim()
                val roomStr = listOfNotNull(b.roomNumber?.takeIf { it.isNotBlank() }?.let { "Каб. $it" }, b.roomName).joinToString(" • ")
                // «Место проведения»: только адрес здания и только для региона колледжа
                val locationInfoStr = if (sessionManager.selectedRegionId == RegionRegistry.REGION_MOSCOW_COLLEGE) b.buildingName?.trim()?.takeIf { it.isNotEmpty() } else null
                val hw = deduplicateHomeworkText(b.lessonHomeworks?.firstOrNull()?.homework)
                val mappedMarks = b.marks.orEmpty().map { m ->
                    val rawStr = m.value?.trim().orEmpty()
                    val isPt = m.isPoint == true || rawStr.endsWith(".") || rawStr == "."
                    val cleanVal = rawStr.removeSuffix(".").removeSuffix("*").trim().toIntOrNull() ?: 0
                    val isCorrected = rawStr.contains("*") || rawStr.endsWith("*")
                    MarkItem(
                        id = m.id?.toString() ?: "",
                        subject = b.subjectName.orEmpty(),
                        subjectId = b.subjectId ?: 0L,
                        value = cleanVal,
                        rawValue = rawStr,
                        isPoint = isPt,
                        pointDate = m.pointDate,
                        weight = m.weight ?: 1.0,
                        date = "",
                        topic = m.controlFormName ?: m.comment ?: "",
                        controlFormName = m.controlFormName,
                        comment = m.comment,
                        createdAt = m.createdAt,
                        isPointCorrected = isCorrected,
                        hasCorrection = isCorrected
                    )
                }
                val firstMark = b.marks?.firstOrNull()
                val rawMarkStr = firstMark?.value?.trim()
                val isPt = firstMark?.isPoint == true || rawMarkStr?.endsWith(".") == true || rawMarkStr == "."
                val markVal = rawMarkStr?.removeSuffix(".")?.toIntOrNull()
                val markW = firstMark?.weight ?: 1.0

                // Filter and enrich materials (including homework attachments and lesson materials)
                val lessonEntries = b.details?.additionalMaterials.orEmpty().map {
                    Triple(it, false, Pair<Long?, Long?>(null, null))
                }
                val hwEntries = b.lessonHomeworks.orEmpty().flatMap { hwItem ->
                    val realEntryId = hwItem.homeworkEntryId?.takeIf { it > 0L }
                        ?: hwItem.homeworkEntryStudentId?.let { entryStudentToHomeworkEntryCache[it] }
                    if (realEntryId != null && hwItem.homeworkEntryStudentId != null) {
                        entryStudentToHomeworkEntryCache[hwItem.homeworkEntryStudentId] = realEntryId
                    }
                    val hwIds = hwItem.homeworkEntryStudentId to realEntryId
                    hwItem.additionalMaterials.orEmpty().map { mat ->
                        val matUuid = mat.uuid?.trim()?.takeIf { it.isNotBlank() }
                        if (matUuid != null && realEntryId != null) {
                            materialToHomeworkEntryCache[matUuid.lowercase()] = realEntryId
                        }
                        Triple(mat, true, hwIds)
                    }
                }
                val rawMaterialEntries = (lessonEntries + hwEntries).distinctBy { (mat, isHw, hwIds) ->
                    "${isHw}_${hwIds.first ?: 0L}_${hwIds.second ?: 0L}_${mat.id ?: 0L}_${mat.uuid.orEmpty()}_${mat.urls?.firstOrNull()?.url.orEmpty()}_${mat.title.orEmpty()}"
                }
                val testMaterials = mutableListOf<LessonMaterialItem>()
                val fileMaterials = mutableListOf<LessonMaterialItem>()

                // Try to resolve exact launcher URLs via materialsApi
                val reqItems = rawMaterialEntries.mapNotNull { (mat, isHw, hwIds) ->
                    val uuid = mat.uuid?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    MaterialRequestItem(
                        uuid = uuid,
                        selectedMode = mat.selectedMode?.takeIf { it.isNotBlank() } ?: if (isHw) "execute" else "learn",
                        purpose = if (isHw) "for_home" else "for_lesson",
                        homeworkEntryStudentId = if (isHw) hwIds.first else null
                    )
                }.distinctBy { "${it.uuid}_${it.purpose}_${it.selectedMode}_${it.homeworkEntryStudentId ?: 0L}" }

                val region = RegionRegistry.currentRegion
                val baseSchoolUrl = region.apiSchoolUrl.trimEnd('/')
                val launcherPath = if (region.isMoscowRegion || region.isGosuslugiProvider) {
                    "/api/launcher/v1/launch"
                } else {
                    "/api/materials/launcher/v1/launch"
                }

                val hwDetailedMap = mutableMapOf<String, DetailedMaterialItem>()
                val lessonDetailedMap = mutableMapOf<String, DetailedMaterialItem>()
                if (reqItems.isNotEmpty() && !bearerToken.isNullOrBlank()) {
                    try {
                        val matReq = AdditionalMaterialsRequest(materials = reqItems)
                        val matResp = MeshNetworkClient.materialsApi.getAdditionalMaterials(
                            token = bearerToken,
                            profileId = dynamicProfileId,
                            subsystem = region.mesSubsystem,
                            globalRoleId = resolveMaterialsGlobalRoleId(region),
                            body = matReq
                        )
                        if (matResp.isSuccessful) {
                            matResp.body()?.additionalMaterials.orEmpty().forEach { wrapper ->
                                val isHwGroup = wrapper.purpose == "for_home"
                                val targetMap = if (isHwGroup) hwDetailedMap else lessonDetailedMap
                                wrapper.materialGroups.orEmpty().forEach { group ->
                                    group.materials.orEmpty().forEach { dMat ->
                                        dMat.uuid?.let { targetMap[it] = dMat }
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }

                val lrsWorkIds = rawMaterialEntries.mapNotNull { (_, isHw, hwIds) ->
                    if (isHw) hwIds.second ?: hwIds.first else null
                }
                val lrsResultsMap = if (lrsWorkIds.isNotEmpty() && !bearerToken.isNullOrBlank() && effectiveGuid.isNotBlank()) {
                    fetchLrsMaterialResults(
                        workIds = lrsWorkIds,
                        bearerToken = bearerToken,
                        personGuid = effectiveGuid
                    )
                } else {
                    emptyMap()
                }

                rawMaterialEntries.forEach { (mat, isHw, hwIds) ->
                    val detailed = mat.uuid?.let {
                        if (isHw) hwDetailedMap[it] ?: lessonDetailedMap[it]
                        else lessonDetailedMap[it] ?: hwDetailedMap[it]
                    }

                    val type = (detailed?.type?.takeIf { it.isNotBlank() } ?: mat.type).orEmpty().lowercase()
                    val typeName = (detailed?.typeName?.takeIf { it.isNotBlank() } ?: mat.typeName).orEmpty().lowercase()
                    val actionName = (detailed?.actionName?.takeIf { it.isNotBlank() } ?: mat.actionName).orEmpty().lowercase()
                    val actionId = detailed?.actionId ?: mat.actionId
                    val title = (detailed?.title?.takeIf { it.isNotBlank() } ?: mat.title).orEmpty().lowercase()

                    val hasFileExtension = Regex("\\.(pdf|doc|docx|odt|xls|xlsx|ppt|pptx|png|jpg|jpeg|zip|rar|7z|txt)$", RegexOption.IGNORE_CASE)
                        .containsMatchIn(detailed?.title ?: mat.title.orEmpty())
                    val hasFileLink = mat.urls?.any { it.type == "file_link" || it.url?.contains("/attachments/files/") == true } == true ||
                        detailed?.urls?.any { it.type == "file_link" || it.url?.contains("/attachments/files/") == true } == true
                    val isExplicitTest = isExplicitDigitalTest(type, typeName, actionId)
                    val isExplicitFile = !isExplicitTest && (type == "attachments" || type == "attachment" || type == "file" || hasFileLink || hasFileExtension)

                    if (isExplicitFile) {
                        val directFileUrl = mat.urls?.find { it.type == "file_link" }?.url
                            ?: mat.urls?.firstOrNull { it.url?.contains("/attachments/files/") == true }?.url
                            ?: mat.urls?.firstOrNull { !it.url.isNullOrBlank() }?.url

                        val cleanTitle = mat.title?.takeIf { it.isNotBlank() } ?: "Файл к уроку"
                        val ext = cleanTitle.substringAfterLast('.', "").lowercase()
                        val cleanTypeName = when (ext) {
                            "pdf" -> "PDF документ"
                            "odt" -> "Документ ODT"
                            "doc", "docx" -> "Документ Word"
                            "ppt", "pptx" -> "Презентация PowerPoint"
                            "xls", "xlsx" -> "Таблица Excel"
                            "zip", "rar", "7z" -> "Архив"
                            "png", "jpg", "jpeg" -> "Изображение"
                            else -> mat.typeName?.takeIf { it.isNotBlank() && it != "Прочее" } ?: "Материал к уроку"
                        }

                        if (!directFileUrl.isNullOrBlank()) {
                            fileMaterials.add(
                                LessonMaterialItem(
                                    title = cleanTitle,
                                    typeName = cleanTypeName,
                                    url = directFileUrl,
                                    isFile = true,
                                    isLessonMaterial = !isHw
                                )
                            )
                        }
                    } else {
                        val isTest = isDigitalTestMaterial(
                            isHomeworkMaterial = isHw,
                            selectedMode = mat.selectedMode,
                            type = type,
                            typeName = typeName,
                            actionName = actionName,
                            title = title,
                            actionId = actionId
                        )

                        if (isTest) {
                            val materialUuid = detailed?.uuid?.takeIf { it.isNotBlank() }
                                ?: mat.uuid?.takeIf { it.isNotBlank() }
                            val rawLink = detailed?.urls?.find { it.type == "launch" }?.url
                                ?: detailed?.urls?.find { it.type == "player" }?.url
                                ?: detailed?.urls?.find { it.type == "view" }?.url
                                ?: detailed?.urls?.firstOrNull { !it.url.isNullOrBlank() }?.url
                                ?: mat.urls?.find { it.type == "launch" }?.url
                                ?: mat.urls?.find { it.type == "player" }?.url
                                ?: mat.urls?.firstOrNull { !it.url.isNullOrBlank() }?.url

                            val isGosuslugiLink = rawLink?.contains("gosuslugi.ru") == true
                            val resolvedEntryIdForMat = hwIds.second
                                ?: materialUuid?.let { materialToHomeworkEntryCache[it.lowercase()] }
                            val launchHwEntryIds = listOfNotNull(resolvedEntryIdForMat).distinct()
                            val partnerLaunchUrl = if (isHw && !isGosuslugiLink && !materialUuid.isNullOrBlank() && !bearerToken.isNullOrBlank()) {
                                launchHwEntryIds.firstNotNullOfOrNull { entryId ->
                                    fetchHomeworkLaunchUrl(
                                        materialUuid = materialUuid,
                                        homeworkEntryId = entryId,
                                        bearerToken = bearerToken,
                                        profileId = dynamicProfileId
                                    )
                                }
                            } else null

                            val finalUrl = resolveMaterialLaunchUrl(
                                region = region,
                                baseSchoolUrl = baseSchoolUrl,
                                launcherPath = launcherPath,
                                partnerLaunchUrl = partnerLaunchUrl,
                                rawLink = rawLink,
                                materialUuid = materialUuid,
                                materialId = mat.id
                            )

                            val matTitle = detailed?.title?.takeIf { it.isNotBlank() }
                                ?: mat.title?.takeIf { it.isNotBlank() }
                                ?: detailed?.typeName?.takeIf { it.isNotBlank() }
                                ?: mat.typeName?.takeIf { it.isNotBlank() }
                                ?: "Тестовое задание"

                            val matTypeName = detailed?.typeName?.takeIf { it.isNotBlank() }
                                ?: mat.typeName?.takeIf { it.isNotBlank() }
                                ?: "Тест"

                            val lrsStatus = mat.uuid?.let { lrsResultsMap[it] }

                            if (!materialUuid.isNullOrBlank() && resolvedEntryIdForMat != null && resolvedEntryIdForMat > 0L) {
                                Regex("""/challenge/([0-9]+)""")
                                    .find(finalUrl.orEmpty())
                                    ?.groupValues?.getOrNull(1)
                                    ?.let { cid -> challengeToMaterialEntryCache[cid] = materialUuid to resolvedEntryIdForMat }
                            }
                            val testItem = ru.mesh.expressive.data.local.CdzLocalResultCache.applyToMaterial(
                                sessionManager = sessionManager,
                                item = LessonMaterialItem(
                                    title = matTitle,
                                    typeName = matTypeName,
                                    url = finalUrl,
                                    isFile = false,
                                    isDone = lrsStatus?.isDone == true,
                                    needsReview = lrsStatus?.needsReview == true,
                                    resultScoreText = lrsStatus?.scoreText,
                                    materialUuid = materialUuid,
                                    homeworkEntryId = resolvedEntryIdForMat
                                )
                            )
                            testMaterials.add(testItem)
                        } else {
                            val fileUrl = detailed?.urls?.find { it.type == "download" || it.type == "view" || it.type == "player" }?.url
                                ?: detailed?.urls?.firstOrNull()?.url
                                ?: mat.urls?.firstOrNull()?.url
                                ?: if (!mat.uuid.isNullOrBlank()) "https://uchebnik.mos.ru/cms/materials/${mat.uuid}/view" else null

                            val matTitle = detailed?.title?.takeIf { it.isNotBlank() }
                                ?: mat.title?.takeIf { it.isNotBlank() }
                                ?: "Материал к уроку"

                            val matTypeName = detailed?.typeName?.takeIf { it.isNotBlank() }
                                ?: mat.typeName?.takeIf { it.isNotBlank() }
                                ?: when {
                                    type.contains("pdf") -> "Документ PDF"
                                    type.contains("doc") -> "Документ"
                                    type.contains("presentation") || type.contains("ppt") -> "Презентация"
                                    type.contains("image") || type.contains("pic") -> "Изображение"
                                    else -> "Прикрепленный файл"
                                }

                            if (!fileUrl.isNullOrBlank()) {
                                fileMaterials.add(
                                    LessonMaterialItem(
                                        title = matTitle,
                                        typeName = matTypeName,
                                        url = fileUrl,
                                        isFile = true,
                                        isLessonMaterial = !isHw
                                    )
                                )
                            }
                        }
                    }
                }

                val mappedStudentWork = b.studentWork?.let { sw ->
                    val swId = sw.studentWorkId ?: sw.id ?: 0L
                    if (swId > 0L) lessonWorkIdCache[lessonId] = swId
                    val mappedFiles = sw.files.orEmpty().mapIndexed { fIdx, f ->
                        val ext = f.type?.trim()?.lowercase()?.ifBlank { "jpg" } ?: "jpg"
                        val ord = f.ordinal ?: (fIdx + 1)
                        StudentWorkAttachmentInfo(
                            id = f.fileUuid?.takeIf { it.isNotBlank() } ?: f.id.orEmpty(),
                            fileName = f.fileName?.takeIf { it.isNotBlank() } ?: "Файл $ord.$ext",
                            fileUrl = f.fileUrl.orEmpty(),
                            extension = ext,
                            ordinal = ord,
                            size = f.size ?: 0L,
                            uploadedBy = f.uploadedBy ?: "student"
                        )
                    }.sortedBy { it.ordinal }
                    StudentWorkInfo(
                        studentWorkId = swId,
                        variant = sw.variant,
                        files = mappedFiles
                    )
                }

                val (dedupFiles, dedupTests) = partitionTestAndFileMaterials(fileMaterials, testMaterials)
                return@withContext LessonScheduleItem(
                    id = b.id?.toString() ?: lessonId.toString(),
                    subject = b.subjectName.orEmpty(),
                    subjectId = b.subjectId ?: 0L,
                    date = cachedLesson?.date.orEmpty(),
                    lessonNumber = cachedLesson?.lessonNumber ?: 1,
                    startTime = cachedLesson?.startTime.orEmpty(),
                    endTime = cachedLesson?.endTime.orEmpty(),
                    room = roomStr,
                    locationInfo = locationInfoStr,
                    teacherName = teacherName.ifBlank { "Учитель" },
                    mark = markVal,
                    rawMark = rawMarkStr,
                    isPoint = isPt,
                    pointDate = firstMark?.pointDate,
                    markId = firstMark?.id,
                    markWeight = markW,
                    markComment = firstMark?.comment,
                    markControlForm = firstMark?.controlFormName,
                    markCreatedAt = firstMark?.createdAt,
                    marks = mappedMarks,
                    homework = hw,
                    topic = b.details?.lessonTopic,
                    isControlWork = b.courseLessonType == "THEMATIC_TEST" ||
                        b.courseLessonType == "MODULE_TEST" ||
                        b.lessonTypeNsi?.name?.contains("контрольн", ignoreCase = true) == true,
                    lessonFormName = b.lessonTypeNsi?.name,
                    testMaterials = dedupTests,
                    fileMaterials = dedupFiles,
                    materialsCount = dedupFiles.size + dedupTests.size,
                    beginUtcMs = b.beginUtc?.takeIf { it > 0L }?.let { it * 1000L },
                    endUtcMs = b.endUtc?.takeIf { it > 0L }?.let { it * 1000L },
                    studentWork = mappedStudentWork
                )
            }
        } catch (_: Exception) {}
        null
    }

    /**
     * Загружает материалы и тесты ЦДЗ для домашнего задания напрямую по UUID из materials_amount,
     * когда lesson_id отсутствует или не содержит материалов ДЗ.
     */
    suspend fun fetchHomeworkMaterials(
        homework: HomeworkItem
    ): Pair<List<LessonMaterialItem>, List<LessonMaterialItem>> = withContext(Dispatchers.IO) {
        val empty = emptyList<LessonMaterialItem>() to emptyList<LessonMaterialItem>()
        if (sessionManager.authToken.isNullOrBlank()) return@withContext empty
        val refs = homework.materialRefs.orEmpty()
        if (refs.isEmpty()) return@withContext empty

        val token = sessionManager.authToken ?: return@withContext empty
        val bearerToken = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val region = RegionRegistry.currentRegion
        if (region.isGosuslugiProvider) return@withContext empty

        val reqItems = refs.map { ref ->
            MaterialRequestItem(
                uuid = ref.uuid,
                selectedMode = ref.selectedMode,
                purpose = "for_home",
                homeworkEntryStudentId = ref.homeworkEntryStudentId ?: homework.homeworkEntryStudentId
            )
        }

        val testMaterials = mutableListOf<LessonMaterialItem>()
        val fileMaterials = mutableListOf<LessonMaterialItem>()
        val baseSchoolUrl = region.apiSchoolUrl.trimEnd('/')
        val launcherPath = if (region.isMoscowRegion) {
            "/api/launcher/v1/launch"
        } else {
            "/api/materials/launcher/v1/launch"
        }

        val effectiveGuid = sessionManager.cachedProfile?.contingentGuid?.takeIf { it.isNotBlank() }
            ?: _studentProfile.value.contingentGuid
        val lrsWorkIds = (listOfNotNull(homework.homeworkEntryStudentId) + refs.mapNotNull { it.homeworkEntryStudentId })
            .distinct()
        val lrsResultsMap = if (lrsWorkIds.isNotEmpty() && effectiveGuid.isNotBlank()) {
            fetchLrsMaterialResults(
                workIds = lrsWorkIds,
                bearerToken = bearerToken,
                personGuid = effectiveGuid
            )
        } else {
            emptyMap()
        }

        try {
            val matResp = MeshNetworkClient.materialsApi.getAdditionalMaterials(
                token = bearerToken,
                profileId = profileId,
                subsystem = region.mesSubsystem,
                globalRoleId = resolveMaterialsGlobalRoleId(region),
                body = AdditionalMaterialsRequest(materials = reqItems)
            )
            if (matResp.isSuccessful) {
                matResp.body()?.additionalMaterials.orEmpty().forEach { wrapper ->
                    val isHomeworkGroup = !wrapper.purpose.equals("for_lesson", ignoreCase = true)
                    wrapper.materialGroups.orEmpty().forEach { group ->
                        val hwEntryId = homework.homeworkEntryId ?: group.homeworkEntryStudentId ?: homework.homeworkEntryStudentId
                        val mode = group.selectedMode.orEmpty()
                        group.materials.orEmpty().forEach { dMat ->
                            val type = dMat.type.orEmpty().lowercase()
                            val typeName = dMat.typeName.orEmpty().lowercase()
                            val actionName = dMat.actionName.orEmpty().lowercase()
                            val title = dMat.title.orEmpty().lowercase()
                            val hasFileExtension = Regex("\\.(pdf|doc|docx|odt|xls|xlsx|ppt|pptx|png|jpg|jpeg|zip|rar|7z|txt)$", RegexOption.IGNORE_CASE)
                                .containsMatchIn(dMat.title.orEmpty())
                            val hasFileLink = dMat.urls?.any { it.type == "file_link" || it.url?.contains("/attachments/files/") == true } == true
                            val isExplicitTest = isExplicitDigitalTest(type, typeName, dMat.actionId)
                            val isExplicitFile = !isExplicitTest && (type == "attachments" || type == "attachment" || type == "file" || hasFileLink || hasFileExtension)

                            if (isExplicitFile) {
                                val directUrl = dMat.urls?.find { it.type == "file_link" }?.url
                                    ?: dMat.urls?.firstOrNull { !it.url.isNullOrBlank() }?.url
                                if (!directUrl.isNullOrBlank()) {
                                    fileMaterials.add(
                                        LessonMaterialItem(
                                            title = dMat.title?.takeIf { it.isNotBlank() } ?: "Файл к заданию",
                                            typeName = dMat.typeName?.takeIf { it.isNotBlank() } ?: "Файл",
                                            url = RegionRegistry.rewriteUrl(directUrl),
                                            isFile = true
                                        )
                                    )
                                }
                            } else {
                                val isTest = isDigitalTestMaterial(
                                    isHomeworkMaterial = isHomeworkGroup,
                                    selectedMode = mode,
                                    type = type,
                                    typeName = typeName,
                                    actionName = actionName,
                                    title = title,
                                    actionId = dMat.actionId
                                )

                                if (isTest) {
                                    val materialUuid = dMat.uuid?.takeIf { it.isNotBlank() }
                                    val rawLink = dMat.urls?.find { it.type == "launch" }?.url
                                        ?: dMat.urls?.find { it.type == "player" }?.url
                                        ?: dMat.urls?.find { it.type == "view" }?.url
                                        ?: dMat.urls?.firstOrNull { !it.url.isNullOrBlank() }?.url
                                    val isGosuslugiLink = rawLink?.contains("gosuslugi.ru") == true
                                    val partnerLaunchUrl = if (!isGosuslugiLink && hwEntryId != null && !materialUuid.isNullOrBlank()) {
                                        fetchHomeworkLaunchUrl(
                                            materialUuid = materialUuid,
                                            homeworkEntryId = hwEntryId,
                                            bearerToken = bearerToken,
                                            profileId = profileId
                                        )
                                    } else null
                                    val finalUrl = resolveMaterialLaunchUrl(
                                        region = region,
                                        baseSchoolUrl = baseSchoolUrl,
                                        launcherPath = launcherPath,
                                        partnerLaunchUrl = partnerLaunchUrl,
                                        rawLink = rawLink,
                                        materialUuid = materialUuid,
                                        materialId = null
                                    )
                                    val lrsStatus = dMat.uuid?.let { lrsResultsMap[it] }
                                    testMaterials.add(
                                        LessonMaterialItem(
                                            title = dMat.title?.takeIf { it.isNotBlank() }
                                                ?: dMat.typeName?.takeIf { it.isNotBlank() }
                                                ?: "Тестовое задание",
                                            typeName = dMat.typeName?.takeIf { it.isNotBlank() } ?: "Тест",
                                            url = finalUrl,
                                            isFile = false,
                                            isDone = lrsStatus?.isDone == true,
                                            needsReview = lrsStatus?.needsReview == true,
                                            resultScoreText = lrsStatus?.scoreText
                                        )
                                    )
                                } else {
                                    val fileUrl = dMat.urls?.find { it.type == "download" || it.type == "view" || it.type == "player" }?.url
                                        ?: dMat.urls?.firstOrNull { !it.url.isNullOrBlank() }?.url
                                        ?: dMat.uuid?.let { "https://uchebnik.mos.ru/cms/materials/$it/view" }
                                    if (!fileUrl.isNullOrBlank()) {
                                        fileMaterials.add(
                                            LessonMaterialItem(
                                                title = dMat.title?.takeIf { it.isNotBlank() } ?: "Материал к заданию",
                                                typeName = dMat.typeName?.takeIf { it.isNotBlank() } ?: "Материал",
                                                url = RegionRegistry.rewriteUrl(fileUrl),
                                                isFile = true
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        if (testMaterials.isEmpty() && fileMaterials.isEmpty()) {
            refs.filter { it.selectedMode.equals("execute", ignoreCase = true) }.forEach { ref ->
                val hwEntryId = homework.homeworkEntryId ?: ref.homeworkEntryStudentId ?: homework.homeworkEntryStudentId
                val partnerLaunchUrl = if (hwEntryId != null && ref.uuid.isNotBlank()) {
                    fetchHomeworkLaunchUrl(
                        materialUuid = ref.uuid,
                        homeworkEntryId = hwEntryId,
                        bearerToken = bearerToken,
                        profileId = profileId
                    )
                } else null
                val finalUrl = resolveMaterialLaunchUrl(
                    region = region,
                    baseSchoolUrl = baseSchoolUrl,
                    launcherPath = launcherPath,
                    partnerLaunchUrl = partnerLaunchUrl,
                    rawLink = null,
                    materialUuid = ref.uuid,
                    materialId = null
                )
                val lrsStatus = lrsResultsMap[ref.uuid]
                if (!finalUrl.isNullOrBlank()) {
                    testMaterials.add(
                        LessonMaterialItem(
                            title = "Тестовое задание",
                            typeName = "Тест",
                            url = finalUrl,
                            isFile = false,
                            isDone = lrsStatus?.isDone == true,
                            needsReview = lrsStatus?.needsReview == true,
                            resultScoreText = lrsStatus?.scoreText,
                            materialUuid = ref.uuid,
                            homeworkEntryId = hwEntryId
                        )
                    )
                }
            }
        }

        fileMaterials.distinctBy { "${it.title}_${it.url}" } to testMaterials.distinctBy { "${it.title}_${it.url}" }
    }

    private suspend fun fetchLrsMaterialResults(
        workIds: List<Long>,
        bearerToken: String,
        personGuid: String
    ): Map<String, LrsMaterialStatus> {
        val merged = mutableMapOf<String, LrsMaterialStatus>()
        for (workId in workIds.distinct().filter { it > 0L }) {
            try {
                val contextJson = buildJsonObject {
                    put("person_id", JsonPrimitive(personGuid))
                    put("work_id", JsonPrimitive(workId.toString()))
                    put("work_type", JsonPrimitive(1))
                }.toString()
                val resp = MeshExtendedNetworkClient.messagesAndKnowledgeApi.getLrsResults(
                    token = bearerToken,
                    subsystem = RegionRegistry.currentRegion.mesSubsystem,
                    context = contextJson,
                    size = 20,
                    page = 0
                )
                if (resp.isSuccessful && resp.body() != null) {
                    val parsed = parseLrsMaterialResultsJson(resp.body())
                    parsed.forEach { (matId, status) ->
                        val prev = merged[matId]
                        if (prev == null || status.bestScore > prev.bestScore || (!prev.isDone && status.isDone)) {
                            merged[matId] = status
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        return merged
    }

    internal fun parseLrsMaterialResultsJson(root: JsonElement?): Map<String, LrsMaterialStatus> =
        ru.mesh.expressive.data.repository.parseLrsResultsMap(root)

    fun updateHomeworkWithMaterials(
        homeworkId: String,
        lessonId: Long?,
        fileMaterials: List<LessonMaterialItem>,
        testMaterials: List<LessonMaterialItem>,
        digitalTestUrl: String?,
        replaceFiles: Boolean = false
    ) {
        val currentList = _homeworkList.value
        val updated = currentList.map { hw ->
            if (hw.id == homeworkId) {
                val baseFiles = if (replaceFiles) {
                    fileMaterials
                } else {
                    fileMaterials.ifEmpty { hw.teacherFiles }
                }
                val baseTests = testMaterials.ifEmpty { hw.testMaterials }
                val (mergedFiles, mergedTests) = partitionTestAndFileMaterials(baseFiles, baseTests)
                hw.copy(
                    lessonId = hw.lessonId ?: lessonId,
                    teacherFiles = mergedFiles,
                    testMaterials = mergedTests,
                    hasDigitalTest = hw.hasDigitalTest || mergedTests.isNotEmpty(),
                    digitalTestUrl = digitalTestUrl ?: mergedTests.firstOrNull { !it.url.isNullOrBlank() }?.url ?: hw.digitalTestUrl,
                    materialsCount = maxOf(hw.materialsCount, mergedFiles.size + mergedTests.size)
                )
            } else hw
        }
        _homeworkList.value = updated
        sessionManager.cachedHomeworkList = updated
    }

    private fun resolveMaterialsGlobalRoleId(region: RegionConfig): String =
        if (region.isCollege) RegionRegistry.collegeRoleId
        else if (RegionRegistry.collegeRoleId == "2") "2"
        else "1"

    private fun resolveMaterialLaunchUrl(
        region: RegionConfig,
        baseSchoolUrl: String,
        launcherPath: String,
        partnerLaunchUrl: String?,
        rawLink: String?,
        materialUuid: String?,
        materialId: Long?
    ): String? {
        if (!partnerLaunchUrl.isNullOrBlank()) return partnerLaunchUrl
        val normalizedRaw = rawLink?.trim()?.takeIf { it.isNotBlank() }?.let { link ->
            when {
                link.startsWith("//") -> "https:$link"
                link.startsWith("/cms/") || link.startsWith("/exam/") || link.startsWith("/catalogue") ->
                    "https://uchebnik.mos.ru$link"
                region.isGosuslugiProvider -> link
                else -> RegionRegistry.rewriteUrl(link)
            }
        }
        return when {
            !normalizedRaw.isNullOrBlank() && normalizedRaw.contains("/launcher/v1/launch") -> normalizedRaw
            !normalizedRaw.isNullOrBlank() && !region.isGosuslugiProvider ->
                "$baseSchoolUrl$launcherPath?activity_url=${urlEncodeUtf8(normalizedRaw)}"
            !normalizedRaw.isNullOrBlank() -> normalizedRaw
            !materialUuid.isNullOrBlank() ->
                "$baseSchoolUrl$launcherPath?activity_url=${urlEncodeUtf8("https://uchebnik.mos.ru/cms/materials/$materialUuid/launch")}"
            materialId != null ->
                "$baseSchoolUrl$launcherPath?activity_url=${urlEncodeUtf8("https://uchebnik.mos.ru/cms/materials/$materialId/launch")}"
            else -> null
        }
    }

    private suspend fun fetchHomeworkLaunchUrl(
        materialUuid: String,
        homeworkEntryId: Long,
        bearerToken: String,
        profileId: Long,
        bypassCache: Boolean = false
    ): String? {
        return try {
            val region = RegionRegistry.currentRegion
            if (region.isGosuslugiProvider) return null
            val cacheKey = "${region.rgn}_${profileId}_${materialUuid}_$homeworkEntryId"
            val nowMs = KmpDateHelpers.nowEpochMillis()
            if (!bypassCache) {
                val cached = launchUrlCache[cacheKey]
                if (cached != null && nowMs - cached.second < 300_000L) {
                    return cached.first
                }
            }

            val baseSchoolUrl = region.apiSchoolUrl.trimEnd('/')
            val encodedMaterialId = urlEncodeUtf8(materialUuid)
            val url = "$baseSchoolUrl/${region.ejApiPrefix}/partners/v1/homeworks/launch?material_id=$encodedMaterialId&homework_entry_id=$homeworkEntryId"
            val rawToken = bearerToken.removePrefix("Bearer ").trim()
            val pidCandidates = listOfNotNull(
                profileId.takeIf { it > 0L }?.toString(),
                sessionManager.studentId.takeIf { it > 0L }?.toString(),
                ru.mesh.expressive.data.local.TokenUtils.extractSub(rawToken)
            ).distinct().ifEmpty { listOf(profileId.toString()) }

            var lastCode = 0
            var lastBody = ""
            for (pid in pidCandidates) {
                val response = MeshNetworkClient.noRedirectHttpClient.get(url) {
                    header("Authorization", "Bearer $rawToken")
                    header("Auth-Token", rawToken)
                    header("Profile-Id", pid)
                    header("x-mes-subsystem", region.mesSubsystem)
                    header("client-type", "diary-mobile")
                    header("x-mes-role", "student")
                }

                lastCode = response.status.value
                val location = response.headers["Location"]?.trim()
                val rawBody = response.bodyAsText().trim()
                lastBody = rawBody
                val jsonUrl = if (rawBody.startsWith("{")) {
                    runCatching {
                        val obj = meshJson.parseToJsonElement(rawBody).jsonObject
                        obj.str("url")
                            ?: obj.str("link")
                    }.getOrNull()?.trim()
                } else null
                val resolvedJsonUrl = resolveLaunchUrlCandidate(jsonUrl, baseSchoolUrl)
                val resolvedBodyUrl = if (rawBody.startsWith("{")) null else resolveLaunchUrlCandidate(rawBody, baseSchoolUrl)
                val resolvedLocation = resolveLaunchUrlCandidate(location, baseSchoolUrl)
                val resolved = resolvedJsonUrl ?: resolvedBodyUrl ?: resolvedLocation
                if (!resolved.isNullOrBlank()) {
                    launchUrlCache[cacheKey] = resolved to nowMs
                    return resolved
                }
                val isAuthRetryable = response.status.value == 401 ||
                    response.status.value == 403 ||
                    rawBody.contains("access_denied", ignoreCase = true)
                if (!isAuthRetryable) {
                    RegionDiagnosticsLog.log(
                        "CDZ_LAUNCH",
                        "HTTP ${response.status.value} for homework_entry_id=$homeworkEntryId (${rawBody.take(160)})"
                    )
                    return null
                }
            }

            ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                "CDZ_LAUNCH",
                "HTTP $lastCode for homework_entry_id=$homeworkEntryId (${lastBody.take(160)})"
            )
            if (lastCode == 401) {
                notifyUnauthorized()
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Resolves an absolute or relative launch URL candidate against [baseSchoolUrl].
     */
    private fun resolveLaunchUrlCandidate(candidate: String?, baseSchoolUrl: String): String? {
        val cleaned = candidate?.trim()?.removeSurrounding("\"")?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return when {
            cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true) -> cleaned
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("/") -> "$baseSchoolUrl$cleaned"
            else -> null
        }
    }

    suspend fun resolveTestLaunchUrl(
        rawUrl: String,
        homeworkEntryId: Long? = null,
        materialUuid: String? = null,
        lessonId: Long? = null
    ): String = withContext(Dispatchers.IO) {
        if ((RegionRegistry.currentRegion.isGosuslugiProvider || rawUrl.contains("gosuslugi.ru")) &&
            rawUrl.startsWith("http") &&
            !sessionManager.epguSessionId.isNullOrBlank()
        ) {
            val mdmId = sessionManager.epguMdmId.orEmpty()
            val isParent = sessionManager.epguRole == "PARENT"
            val oidLong = sessionManager.epguUserId?.toLongOrNull()
            val studentOid = _studentProfile.value.contingentGuid.toLongOrNull() ?: oidLong
            val kidId = _studentProfile.value.personId.takeIf { it > 0L }
            val extResp = runCatching {
                executeGosuslugiWithRefresh {
                    gosuslugiApi.getMarketplaceExtLink(
                        ru.mesh.expressive.data.remote.EpguMarketplaceExtLinkRequest(
                            parentOid = if (isParent && studentOid == null) oidLong else null,
                            studentOid = studentOid,
                            kidId = kidId,
                            mdmId = mdmId,
                            externalLink = rawUrl,
                            hasAgreement = true
                        )
                    )
                }
            }.getOrNull()
            val signed = extResp?.body()?.externalLink?.takeIf { it.isNotBlank() }
            if (signed != null) return@withContext signed
        }
        if (!RegionRegistry.currentRegion.isGosuslugiProvider) {
            val token = sessionManager.authToken?.removePrefix("Bearer ")?.trim().orEmpty()
            val pid = sessionManager.profileId?.toLongOrNull()?.takeIf { it > 0L }
                ?: sessionManager.studentId.takeIf { it > 0L }
                ?: _studentProfile.value.id.toLongOrNull()?.takeIf { it > 0L }
                ?: 0L

            val decodedUrl = runCatching { rawUrl.decodeURLPart() }.getOrDefault(rawUrl)
            if (!decodedUrl.contains("gosuslugi.ru")) {
                var resolvedEntryId = homeworkEntryId?.takeIf { it > 0L }
                    ?: Regex("""homework_entry_id=(\d+)""").find(decodedUrl)?.groupValues?.getOrNull(1)?.toLongOrNull()
                var resolvedMaterialUuid = materialUuid?.takeIf { it.isNotBlank() }
                    ?: Regex("""/cms/materials/([0-9a-fA-F-]{8,})""").find(decodedUrl)?.groupValues?.getOrNull(1)
                    ?: Regex("""(?:material_id|materialId|uuid)=([0-9a-fA-F-]{8,})""").find(decodedUrl)?.groupValues?.getOrNull(1)
                if (resolvedEntryId != null && resolvedEntryId > 0L && !resolvedMaterialUuid.isNullOrBlank() && token.isNotBlank() && pid > 0L) {
                    val freshUrl = fetchHomeworkLaunchUrl(
                        materialUuid = resolvedMaterialUuid,
                        homeworkEntryId = resolvedEntryId,
                        bearerToken = "Bearer $token",
                        profileId = pid,
                        bypassCache = true
                    )
                    if (!freshUrl.isNullOrBlank()) {
                        return@withContext freshUrl
                    }
                }
                if (lessonId != null && lessonId > 0L && token.isNotBlank() && pid > 0L) {
                    val lessonDetails = runCatching { fetchLessonDetails(lessonId) }.getOrNull()
                    val matchedMat = lessonDetails?.testMaterials?.firstOrNull { mat ->
                        resolvedMaterialUuid != null && mat.materialUuid.equals(resolvedMaterialUuid, ignoreCase = true)
                    } ?: lessonDetails?.testMaterials?.firstOrNull { it.homeworkEntryId != null }
                    val realEntryId = matchedMat?.homeworkEntryId?.takeIf { it > 0L }
                    val realUuid = matchedMat?.materialUuid?.takeIf { it.isNotBlank() } ?: resolvedMaterialUuid
                    if (realEntryId != null && !realUuid.isNullOrBlank() && realEntryId != resolvedEntryId) {
                        val freshFromLesson = fetchHomeworkLaunchUrl(
                            materialUuid = realUuid,
                            homeworkEntryId = realEntryId,
                            bearerToken = "Bearer $token",
                            profileId = pid,
                            bypassCache = true
                        )
                        if (!freshFromLesson.isNullOrBlank()) {
                            return@withContext freshFromLesson
                        }
                    }
                    val alreadyFreshFromLesson = matchedMat?.url?.takeIf { u ->
                        u.contains("context=") || u.contains("registration=")
                    }
                    if (!alreadyFreshFromLesson.isNullOrBlank()) {
                        return@withContext alreadyFreshFromLesson
                    }
                }
            }
        }
        // Официальный клиент открывает /api/launcher/v1/launch и /api/materials/launcher/v1/launch
        // напрямую в WebView с cookies; эндпоинт /v1/url в API МЭШ не существует.
        rawUrl
    }

    private fun sanitizePeriodSchedule(items: List<PeriodScheduleItemDTO>): List<PeriodScheduleItemDTO> =
        items.map {
            PeriodScheduleItemDTO(
                date = (it.date as String?) ?: "",
                type = (it.type as String?) ?: "workday",
                title = (it.title as String?) ?: ""
            )
        }

    fun calculateVacationPeriods(items: List<PeriodScheduleItemDTO>): List<VacationPeriodInfo> {
        if (items.isEmpty()) return emptyList()
        val safeItems = sanitizePeriodSchedule(items)
        val vacations = mutableListOf<VacationPeriodInfo>()
        val vacationDays = safeItems.filter { it.type == "vacation" || it.title.contains("каникул", ignoreCase = true) }
        if (vacationDays.isEmpty()) return emptyList()

        val today = KmpDateHelpers.today()

        fun buildVacationInfo(group: List<PeriodScheduleItemDTO>): VacationPeriodInfo? {
            val start = group.first().date
            val end = group.last().date
            val title = group.first().title.ifBlank { "Каникулы" }
            return try {
                val dStart = LocalDate.parse(start.take(10))
                val dEnd = LocalDate.parse(end.take(10))
                val isCurrent = today >= dStart && today <= dEnd
                val isUpcoming = today < dStart
                val daysUntil = if (isUpcoming) today.daysUntil(dStart) else null
                VacationPeriodInfo(title, start, end, group.size, isCurrent, isUpcoming, daysUntil)
            } catch (_: Exception) {
                null
            }
        }

        var currentGroup = mutableListOf<PeriodScheduleItemDTO>()
        for (day in vacationDays) {
            if (currentGroup.isEmpty()) {
                currentGroup.add(day)
            } else {
                val last = currentGroup.last()
                try {
                    val d1 = LocalDate.parse(last.date.take(10))
                    val d2 = LocalDate.parse(day.date.take(10))
                    val diffDays = d1.daysUntil(d2)
                    if (diffDays <= 2 && (day.title == last.title || day.title.contains("каникул", ignoreCase = true))) {
                        currentGroup.add(day)
                    } else {
                        buildVacationInfo(currentGroup)?.let { vacations.add(it) }
                        currentGroup = mutableListOf(day)
                    }
                } catch (_: Exception) {
                    currentGroup.add(day)
                }
            }
        }
        if (currentGroup.isNotEmpty()) {
            buildVacationInfo(currentGroup)?.let { vacations.add(it) }
        }
        return vacations
    }

    suspend fun uploadHomeworkAttachment(
        homeworkEntryStudentId: Long,
        fileBytes: ByteArray,
        fileName: String,
        mimeType: String = "application/octet-stream",
        lessonType: String = "lesson"
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val rawToken = sessionManager.authToken ?: return@withContext false
            val cleanToken = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
            val profileId = sessionManager.profileId.toLongOrNull() ?: 0L

            val resp = MeshNetworkClient.familyMobileApi.uploadHomeworkAttachment(
                token = cleanToken,
                profileId = profileId,
                homeworkEntryStudentId = homeworkEntryStudentId,
                lessonType = lessonType,
                fileName = fileName,
                fileBytes = fileBytes,
                mimeType = mimeType
            )
            if (resp.isSuccessful) {
                fetchRemoteData()
                return@withContext true
            }
        } catch (_: Exception) {}
        false
    }

    suspend fun deleteHomeworkAttachment(
        homeworkEntryStudentId: Long,
        fileId: Long
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val rawToken = sessionManager.authToken ?: return@withContext false
            val cleanToken = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
            val profileId = sessionManager.profileId.toLongOrNull() ?: 0L

            val resp = MeshNetworkClient.familyMobileApi.deleteHomeworkAttachment(
                token = cleanToken,
                profileId = profileId,
                homeworkEntryStudentId = homeworkEntryStudentId,
                attachmentIds = fileId
            )
            if (resp.isSuccessful) {
                fetchRemoteData()
                return@withContext true
            }
        } catch (_: Exception) {}
        false
    }

    private suspend fun fetchGosuslugiRemoteDataInternal() = withContext(Dispatchers.IO) {
        try {
            _epguSyncError.value = null
            if ((sessionManager.epguSessionId?.trim()?.length ?: 0) < 8 || sessionManager.epguAccessToken.isNullOrBlank()) {
                val refreshRes = gosuslugiAuth.refreshSession()
                if (refreshRes.isFailure) {
                    notifyUnauthorized()
                    return@withContext
                }
            }

            // В ru.gosuslugi.school параметр role передается строго в верхнем регистре ("STUDENT" / "PARENT")
            var detectedRole = sessionManager.epguRole?.takeIf { it == "STUDENT" || it == "PARENT" } ?: "STUDENT"
            var studentsResp = executeGosuslugiWithRefresh { gosuslugiApi.getStudents(detectedRole) }
            if (!studentsResp.isSuccessful || studentsResp.body().isNullOrEmpty()) {
                ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                    "EPGU_SYNC",
                    "getStudents($detectedRole) -> code=${studentsResp.code()}, count=${studentsResp.body()?.size ?: -1}"
                )
                val altRole = if (detectedRole == "STUDENT") "PARENT" else "STUDENT"
                val altResp = executeGosuslugiWithRefresh { gosuslugiApi.getStudents(altRole) }
                if (altResp.isSuccessful && !altResp.body().isNullOrEmpty()) {
                    detectedRole = altRole
                    studentsResp = altResp
                } else {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "EPGU_SYNC",
                        "getStudents($altRole) -> code=${altResp.code()}, count=${altResp.body()?.size ?: -1}"
                    )
                }
            }
            if (!studentsResp.isSuccessful) {
                ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                    "EPGU_SYNC",
                    "getStudents failed: HTTP ${studentsResp.code()}"
                )
                _epguSyncError.value = "Ошибка ЕПГУ v2/auth/student: HTTP ${studentsResp.code()}"
                if (studentsResp.code() == 401) notifyUnauthorized()
                return@withContext
            }

            sessionManager.epguRole = detectedRole
            val students = studentsResp.body().orEmpty()
            val epguChildren = students.mapNotNull { s ->
                val sid = s.studentId.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ChildProfileSummary(
                    id = sid,
                    firstName = s.firstName.orEmpty(),
                    lastName = s.lastName.orEmpty(),
                    middleName = s.middleName.orEmpty(),
                    className = if (!s.region.isNullOrBlank()) "Регион ${s.region}" else "",
                    schoolName = "Госуслуги Моя школа"
                )
            }
            if (epguChildren.isNotEmpty()) {
                _childrenList.value = epguChildren
                sessionManager.cachedChildrenList = epguChildren
            }
            val isParent = (detectedRole == "PARENT") || (students.size > 1)
            _isParentAccount.value = isParent
            sessionManager.isParentAccount = isParent

            val savedStudentId = sessionManager.selectedChildId ?: sessionManager.epguStudentId
            val activeStudent = students.firstOrNull { it.studentId == savedStudentId }
                ?: students.firstOrNull()
                ?: run {
                    _epguSyncError.value = "Учётная запись обучающегося не найдена в ЕПГУ"
                    return@withContext
                }
            sessionManager.selectedChildId = activeStudent.studentId

            val studentId = activeStudent.studentId
            sessionManager.epguStudentId = studentId
            sessionManager.studentId = studentId.toLongOrNull() ?: 0L

            if (activeStudent.permissionMark == false) {
                runCatching {
                    executeGosuslugiWithRefresh {
                        gosuslugiApi.agreeParticipation(
                            ru.mesh.expressive.data.remote.EpguAgreeParticipationRequest(
                                studentId = studentId,
                                prnMark = true
                            )
                        )
                    }
                }
            }

            val schoolRegionActive = activeStudent.regionActive == true
            val collegeRegionActive = activeStudent.collegeRegionActive == true
            if (!schoolRegionActive && !collegeRegionActive) {
                ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                    "EPGU_SYNC",
                    "Region flag inactive for student=$studentId: region=${activeStudent.region}, regionActive=${activeStudent.regionActive}, collegeRegionActive=${activeStudent.collegeRegionActive}; continuing anyway"
                )
            }

            var isCollege = !schoolRegionActive && collegeRegionActive
            val rawStudentRegion = (if (isCollege) activeStudent.collegeRegion else activeStudent.region)
                ?.takeIf { it.isNotBlank() }
            var regionCode = rawStudentRegion
                ?: ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.rgn.toString()

            var mdmId = if (isCollege) activeStudent.mdmUniversalId else activeStudent.mdmId
            var welcomeNotFound = false

            if (_epguRegions.value.isEmpty() || mdmId.isNullOrBlank()) {
                runCatching {
                    val rResp = executeGosuslugiWithRefresh { gosuslugiApi.getRegions() }
                    if (rResp.isSuccessful && !rResp.body().isNullOrEmpty()) {
                        _epguRegions.value = rResp.body().orEmpty()
                    }
                }
            }

            // Welcome вызывается только если mdm_id / mdm_universal_id ещё не привязан, с поллингом HTTP 202
            if (mdmId.isNullOrBlank()) {
                val currentRegionCfg = ru.mesh.expressive.data.remote.RegionRegistry.currentRegion
                val matchedRegion = findMatchingEpguRegion(
                    regions = _epguRegions.value,
                    rawRegion = rawStudentRegion,
                    rgn = currentRegionCfg.rgn,
                    regionName = currentRegionCfg.name
                )
                val detectedCode = if (matchedRegion == null && rawStudentRegion == null) {
                    runCatching {
                        executeGosuslugiWithRefresh { gosuslugiApi.detectRegion() }.body()?.code?.takeIf { it.isNotBlank() }
                    }.getOrNull()
                } else null

                val schoolCandidates = buildEpguWelcomeRegionCandidates(
                    rawRegion = rawStudentRegion,
                    matchedRegion = matchedRegion,
                    rgn = currentRegionCfg.rgn,
                    detectedCode = detectedCode
                )
                if (schoolCandidates.isNotEmpty()) {
                    regionCode = schoolCandidates.first()
                }

                var lastWelcomeHttpCode = 0
                for (candidateRegion in schoolCandidates) {
                    val welcomeResult = runEpguWelcomeWithPolling(
                        studentId = studentId,
                        regionCode = candidateRegion,
                        studentType = if (isCollege) "college" else "school"
                    )
                    lastWelcomeHttpCode = welcomeResult.httpCode
                    if (welcomeResult.mdmId != null || welcomeResult.httpCode == 200) {
                        mdmId = welcomeResult.mdmId
                        regionCode = candidateRegion
                        break
                    }
                    if (welcomeResult.httpCode != 404) {
                        regionCode = candidateRegion
                        break
                    }
                }

                if (mdmId.isNullOrBlank() && lastWelcomeHttpCode == 404 && !isCollege &&
                    (!activeStudent.collegeRegion.isNullOrBlank() || matchedRegion?.collegeEnabled == true)
                ) {
                    val collegeCandidates = buildEpguWelcomeRegionCandidates(
                        rawRegion = activeStudent.collegeRegion?.takeIf { it.isNotBlank() } ?: rawStudentRegion,
                        matchedRegion = matchedRegion,
                        rgn = currentRegionCfg.rgn,
                        detectedCode = detectedCode
                    )
                    for (collegeCandidate in collegeCandidates) {
                        val collegeWelcome = runEpguWelcomeWithPolling(
                            studentId = studentId,
                            regionCode = collegeCandidate,
                            studentType = "college"
                        )
                        if (collegeWelcome.httpCode == 200 || !collegeWelcome.mdmId.isNullOrBlank()) {
                            isCollege = true
                            mdmId = collegeWelcome.mdmId
                            regionCode = collegeCandidate
                            break
                        }
                        if (collegeWelcome.httpCode == 404) {
                            welcomeNotFound = true
                        } else {
                            welcomeNotFound = false
                            break
                        }
                    }
                    if (mdmId.isNullOrBlank()) {
                        ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                            "EPGU_SYNC",
                            "welcome fallback college failed for candidates=$collegeCandidates, trying datamart anyway"
                        )
                    }
                } else if (mdmId.isNullOrBlank() && lastWelcomeHttpCode != 200) {
                    if (lastWelcomeHttpCode == 404) welcomeNotFound = true
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "EPGU_SYNC",
                        "welcome returned HTTP $lastWelcomeHttpCode for candidates=$schoolCandidates, trying datamart anyway"
                    )
                }
            }

            sessionManager.epguIsCollege = isCollege
            if (!mdmId.isNullOrBlank()) {
                sessionManager.epguMdmId = mdmId
            }

            val avatarUrl = runCatching {
                val oid = sessionManager.epguUserId?.takeIf { it.isNotBlank() } ?: activeStudent.studentOid
                if (!oid.isNullOrBlank()) {
                    val avResp = esiaProfileApi.getAvatarUrl(oid)
                    val rel = avResp.body()?.url?.takeIf { it.isNotBlank() }
                    rel?.let { "https://esia.gosuslugi.ru/useravatar$it" }
                } else null
            }.getOrNull()

            val today = KmpDateHelpers.today()
            val tomorrow = today.plus(1, DateTimeUnit.DAY)
            val todayStr = today.toString()
            val tomorrowStr = tomorrow.toString()

            val academicYearStart = LocalDate(
                if (today.monthNumber >= 9) today.year else today.year - 1,
                9,
                1
            )
            val currentYear = runCatching {
                executeGosuslugiWithRefresh { gosuslugiApi.getCurrentYear() }.body()?.currentYear
            }.getOrNull() ?: academicYearStart.year
            val yearIntervalId = currentYear.toString()

            val rangeStart = today.minus(14, DateTimeUnit.DAY)
            val rangeEnd = today.plus(14, DateTimeUnit.DAY)
            val weekIntervalIds = ru.mesh.expressive.data.remote.GosuslugiIntervalHelper
                .intervalIdsForRange(rangeStart, rangeEnd)
            val marksIntervalIds = ru.mesh.expressive.data.remote.GosuslugiIntervalHelper
                .intervalIdsForRange(academicYearStart, today)

            val classesObjType = if (isCollege) "student_classes_college" else "student_classes"
            val lessonsObjType = if (isCollege) "student_lessons_college" else "student_lessons"
            val hwObjType = if (isCollege) "student_homeworks_materials_college" else "student_homeworks_materials"
            val marksObjType = if (isCollege) "student_marks_college" else "student_marks"
            val eventsObjType = if (isCollege) "student_events_college" else "student_events"

            val coreRequests = buildList {
                add(ru.mesh.expressive.data.remote.EpguDatamartRequest(classesObjType, studentId, yearIntervalId))
                if (!isCollege) {
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest("student_pmarks", studentId, yearIntervalId))
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest("student_ymarks", studentId, yearIntervalId))
                }
                for (wId in weekIntervalIds) {
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest(lessonsObjType, studentId, wId))
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest(hwObjType, studentId, wId))
                }
                for (mId in marksIntervalIds) {
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest(marksObjType, studentId, mId))
                }
            }
            val currentWeekIntervalId = ru.mesh.expressive.data.remote.GosuslugiIntervalHelper.intervalIdForDate(today)
            val optionalRequests = buildList {
                if (!isCollege) {
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest("student_statsubject", studentId, currentWeekIntervalId))
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest("school_teaching_staff", studentId, yearIntervalId))
                }
                add(ru.mesh.expressive.data.remote.EpguDatamartRequest("student_menu", studentId, currentWeekIntervalId))
                for (wId in weekIntervalIds) {
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest(eventsObjType, studentId, wId))
                }
            }

            val dmList = mutableListOf<ru.mesh.expressive.data.remote.EpguDatamartResponse>()
            var lastCoreError: String? = null
            for (chunk in coreRequests.chunked(25)) {
                val dmResp = fetchDatamartChunkWithPolling(chunk)
                if (!dmResp.isSuccessful) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "EPGU_SYNC",
                        "fetchDatamart core failed: HTTP ${dmResp.code()}"
                    )
                    if (dmResp.code() == 401) {
                        notifyUnauthorized()
                        return@withContext
                    }
                    lastCoreError = "Ошибка витрины данных ЕПГУ: HTTP ${dmResp.code()}"
                } else if (dmResp.code() == 202) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "EPGU_SYNC",
                        "fetchDatamart core polling timed out on HTTP 202 for chunk(${chunk.size})"
                    )
                    lastCoreError = "Витрина данных ЕПГУ не ответила вовремя (202)"
                } else {
                    dmList.addAll(dmResp.body().orEmpty())
                }
            }
            if (dmList.isEmpty() && lastCoreError != null) {
                _epguSyncError.value = if (welcomeNotFound) {
                    "Ученик не найден в витрине Госуслуг (регион $regionCode). Проверьте привязку дневника на gosuslugi.ru"
                } else {
                    lastCoreError
                }
                return@withContext
            }

            for (chunk in optionalRequests.chunked(25)) {
                val dmResp = fetchDatamartChunkWithPolling(chunk)
                if (!dmResp.isSuccessful) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "EPGU_SYNC",
                        "fetchDatamart optional failed: HTTP ${dmResp.code()}"
                    )
                } else if (dmResp.code() == 202) {
                    ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                        "EPGU_SYNC",
                        "fetchDatamart optional polling timed out on HTTP 202 for chunk(${chunk.size})"
                    )
                } else {
                    dmList.addAll(dmResp.body().orEmpty())
                }
            }

            if (dmList.isEmpty()) {
                _epguSyncError.value = if (welcomeNotFound) {
                    "Ученик не найден в витрине Госуслуг (регион $regionCode). Проверьте привязку дневника на gosuslugi.ru"
                } else {
                    "Витрина данных ЕПГУ вернула пустой ответ"
                }
                return@withContext
            }

            val validDmResponses = dmList.filter { !it.dataStatus.equals("error", ignoreCase = true) }
            if (validDmResponses.isEmpty()) {
                ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                    "EPGU_SYNC",
                    "All ${dmList.size} datamart responses returned error status (region=$regionCode, welcomeNotFound=$welcomeNotFound)"
                )
                _epguSyncError.value = if (welcomeNotFound) {
                    "Ученик не найден в витрине Госуслуг (регион $regionCode). Проверьте привязку дневника на gosuslugi.ru"
                } else {
                    "Витрина данных ЕПГУ вернула ошибку для всех запросов (регион $regionCode)"
                }
                return@withContext
            }

            val hasClasses = validDmResponses.any { it.objType == classesObjType }
            val hasLessons = validDmResponses.any { it.objType == lessonsObjType }
            val hasMarks = validDmResponses.any { it.objType == marksObjType }
            val hasHomeworks = validDmResponses.any { it.objType == hwObjType }

            val classes = GosuslugiMapper.extractItems<EpguClassDto>(dmList, classesObjType)
            val lessons = if (isCollege) {
                GosuslugiMapper.convertCollegeLessons(
                    GosuslugiMapper.extractItems<EpguCollegeLessonDto>(dmList, lessonsObjType)
                )
            } else {
                GosuslugiMapper.extractItems<EpguLessonDto>(dmList, lessonsObjType)
            }
            val marks = if (isCollege) {
                GosuslugiMapper.convertCollegeMarks(
                    GosuslugiMapper.extractItems<EpguCollegeMarkDto>(dmList, marksObjType)
                )
            } else {
                GosuslugiMapper.extractItems<EpguMarkDto>(dmList, marksObjType)
            }
            val periodMarks = GosuslugiMapper.extractItems<EpguPeriodMarkDto>(dmList, "student_pmarks")
            val yearMarks = GosuslugiMapper.extractItems<EpguYearMarkDto>(dmList, "student_ymarks")
            val statSubjects = if (!isCollege) {
                GosuslugiMapper.extractItems<EpguStatSubjectDto>(dmList, "student_statsubject")
            } else emptyList()
            val homeworks = if (isCollege) {
                GosuslugiMapper.convertCollegeHomeworks(
                    GosuslugiMapper.extractItems<EpguCollegeHomeworkDto>(dmList, hwObjType)
                )
            } else {
                GosuslugiMapper.extractItems<EpguHomeworkDto>(dmList, hwObjType)
            }
            val teachingStaff = GosuslugiMapper.extractItems<ru.mesh.expressive.data.remote.EpguTeachingStaffDto>(dmList, "school_teaching_staff")
            val staffTeacherMap = GosuslugiMapper.buildTeacherMapFromStaff(teachingStaff)

            val summaries = if (hasMarks || periodMarks.isNotEmpty() || yearMarks.isNotEmpty() || statSubjects.isNotEmpty()) {
                GosuslugiMapper.mapSubjectSummaries(
                    marks = marks,
                    periodMarks = periodMarks,
                    yearMarks = yearMarks,
                    lessons = lessons,
                    staffTeachers = staffTeacherMap,
                    statSubjects = statSubjects,
                    targetStudentId = studentId
                )
            } else emptyList()

            val sampleMark = marks.firstOrNull()
            val dmMarksInfo = dmList.filter { it.objType == marksObjType }
                .joinToString(",") { "${it.intervalId}:${it.dataStatus}:${it.data?.size ?: 0}" }
            ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                "EPGU_MARKS",
                "raw=${marks.size}, pMarks=${periodMarks.size}, sum=${summaries.size}, mapped=${summaries.sumOf { it.marks.size }}, dm=[$dmMarksInfo]" +
                    if (sampleMark != null) {
                        ", sample(subj=${sampleMark.subjectName}, date=${sampleMark.markDate}, pid=${sampleMark.periodId}, lid=${sampleMark.lessonId}, v1=${sampleMark.markValue1}, tests=${sampleMark.studentsTest?.size ?: 0}, sidOk=${sampleMark.studentId.isNullOrBlank() || sampleMark.studentId.equals(studentId, ignoreCase = true)})"
                    } else ""
            )

            val validAvgs = summaries.map { it.averageMark }.filter { it > 0.0 }
            val overallGpa = if (validAvgs.isNotEmpty()) validAvgs.average() else _studentProfile.value.gpa

            if (hasClasses || _studentProfile.value.id.isBlank()) {
                val profileObj = GosuslugiMapper.mapStudentProfile(
                    student = activeStudent,
                    classes = classes,
                    gpa = overallGpa,
                    avatarUrl = avatarUrl,
                    isCollege = isCollege
                )
                _studentProfile.value = profileObj
                sessionManager.cachedProfile = profileObj
            }

            if (hasLessons || lessons.isNotEmpty()) {
                val mappedLessons = GosuslugiMapper.mapLessons(lessons, marks, homeworks)
                val weekMap = mappedLessons.groupBy { it.date }.toMutableMap()
                var cursor = rangeStart
                while (cursor <= rangeEnd) {
                    val dStr = cursor.toString()
                    if (!weekMap.containsKey(dStr)) {
                        weekMap[dStr] = emptyList()
                    }
                    cursor = cursor.plus(1, DateTimeUnit.DAY)
                }
                _weekSchedule.value = weekMap
                sessionManager.cachedWeekSchedule = weekMap

                _scheduleToday.value = weekMap[todayStr].orEmpty()
                _scheduleTomorrow.value = weekMap[tomorrowStr].orEmpty()
                sessionManager.cachedScheduleToday = _scheduleToday.value
                sessionManager.cachedScheduleTomorrow = _scheduleTomorrow.value

                val attendanceSummary = GosuslugiMapper.mapAttendance(lessons)
                _attendance.value = attendanceSummary
                sessionManager.cachedAttendance = attendanceSummary
            }

            if (hasHomeworks || homeworks.isNotEmpty()) {
                val mappedHw = GosuslugiMapper.mapHomeworks(homeworks)
                _homeworkList.value = mappedHw
                sessionManager.cachedHomeworkList = mappedHw
            }

            if (hasMarks || summaries.isNotEmpty()) {
                _subjectSummaries.value = summaries
                sessionManager.cachedSubjectSummaries = summaries
            }

            // Загрузка достижений ДСП (ГТО, волонтёрство, олимпиады)
            runCatching {
                val dspReq = listOf(
                    ru.mesh.expressive.data.remote.EpguDatamartRequest("gto", studentId, null),
                    ru.mesh.expressive.data.remote.EpguDatamartRequest("volunteer_activity", studentId, null),
                    ru.mesh.expressive.data.remote.EpguDatamartRequest("olympiads_information", studentId, null)
                )
                val dspResp = executeGosuslugiWithRefresh { gosuslugiApi.fetchDspAchievements(dspReq) }
                if (dspResp.isSuccessful) {
                    val dspBody = dspResp.body().orEmpty()
                    val gto = GosuslugiMapper.extractItems<ru.mesh.expressive.data.remote.EpguGtoDto>(dspBody, "gto")
                    val vol = GosuslugiMapper.extractItems<ru.mesh.expressive.data.remote.EpguVolunteerDto>(dspBody, "volunteer_activity")
                    val oly = GosuslugiMapper.extractItems<ru.mesh.expressive.data.remote.EpguOlympiadDto>(dspBody, "olympiads_information")
                    val achievements = GosuslugiMapper.mapDspAchievements(gto, vol, oly)
                    _portfolioAchievements.value = achievements
                    sessionManager.cachedPortfolioAchievements = achievements
                }
            }

            val mappedCorePeriods = GosuslugiMapper.mapCorePeriods(classes)
            if (mappedCorePeriods.isNotEmpty()) {
                _corePeriods.value = mappedCorePeriods
                sessionManager.cachedCorePeriods = mappedCorePeriods
            }

            val periodSchedule = GosuslugiMapper.mapPeriodSchedule(
                classes = classes,
                startDate = rangeStart.toString(),
                endDate = rangeEnd.toString()
            )
            if (periodSchedule.isNotEmpty()) {
                _periodsSchedules.value = periodSchedule
                sessionManager.cachedPeriodsSchedules = periodSchedule
                val vacs = calculateVacationPeriods(periodSchedule)
                _vacationPeriods.value = vacs
                _upcomingVacation.value = vacs.find { it.isCurrent || it.isUpcoming }
            }

            _isOffline.value = false
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            ru.mesh.expressive.util.RegionDiagnosticsLog.log(
                "EPGU_SYNC",
                "Throwable: ${t::class.simpleName}: ${t.message}"
            )
            val isNetError = shouldMarkOffline(t)
            _epguSyncError.value = if (isNetError) {
                "Нет связи с gosuslugi.ru. При включённом VPN добавьте приложение в исключения"
            } else {
                "Ошибка загрузки ЕПГУ: ${t.message ?: t::class.simpleName}"
            }
            _isOffline.value = isNetError
        }
    }

    private suspend fun fetchDatamartChunkWithPolling(
        chunk: List<ru.mesh.expressive.data.remote.EpguDatamartRequest>
    ): ApiResponse<List<ru.mesh.expressive.data.remote.EpguDatamartResponse>> {
        var lastResp = executeGosuslugiWithRefresh { gosuslugiApi.fetchDatamart(chunk) }
        var attempt = 0
        while (lastResp.code() == 202 && attempt < 19) {
            attempt++
            kotlinx.coroutines.delay(3000L)
            lastResp = executeGosuslugiWithRefresh { gosuslugiApi.fetchDatamart(chunk) }
        }
        return lastResp
    }

    private data class EpguWelcomeResult(val httpCode: Int, val mdmId: String?)

    private fun findMatchingEpguRegion(
        regions: List<ru.mesh.expressive.data.remote.EpguRegionModelDto>,
        rawRegion: String?,
        rgn: Int,
        regionName: String
    ): ru.mesh.expressive.data.remote.EpguRegionModelDto? {
        if (regions.isEmpty()) return null
        if (!rawRegion.isNullOrBlank()) {
            regions.firstOrNull {
                it.regionCode.equals(rawRegion, ignoreCase = true) ||
                    it.mdmCode.equals(rawRegion, ignoreCase = true)
            }?.let { return it }
        }
        if (rgn > 0 && rgn != ru.mesh.expressive.data.remote.RegionRegistry.REGION_GOSUSLUGI_RF) {
            val rgnStr = rgn.toString()
            val rgnPadded = rgnStr.padStart(2, '0')
            regions.firstOrNull { region ->
                val code = region.regionCode.orEmpty().trim()
                val mdm = region.mdmCode.orEmpty().trim()
                code == rgnStr || code == rgnPadded ||
                    mdm == rgnStr || mdm == rgnPadded ||
                    (code.length >= 11 && code.startsWith(rgnPadded)) ||
                    (mdm.length >= 11 && mdm.startsWith(rgnPadded))
            }?.let { return it }
            if (regionName.isNotBlank()) {
                regions.firstOrNull { region ->
                    val name = region.regionName.orEmpty().trim()
                    name.equals(regionName, ignoreCase = true) ||
                        (name.length >= 4 && regionName.contains(name, ignoreCase = true)) ||
                        (regionName.length >= 4 && name.contains(regionName, ignoreCase = true))
                }?.let { return it }
            }
        }
        return null
    }

    private fun buildEpguWelcomeRegionCandidates(
        rawRegion: String?,
        matchedRegion: ru.mesh.expressive.data.remote.EpguRegionModelDto?,
        rgn: Int,
        detectedCode: String?
    ): List<String> {
        val result = LinkedHashSet<String>()
        matchedRegion?.regionCode?.trim()?.takeIf { it.isNotBlank() }?.let { result.add(it) }
        rawRegion?.trim()?.takeIf { it.isNotBlank() }?.let { result.add(it) }
        matchedRegion?.mdmCode?.trim()?.takeIf { it.isNotBlank() }?.let { result.add(it) }
        detectedCode?.trim()?.takeIf { it.isNotBlank() }?.let { result.add(it) }
        if (rgn > 0 && rgn != ru.mesh.expressive.data.remote.RegionRegistry.REGION_GOSUSLUGI_RF) {
            result.add(rgn.toString())
        }
        return result.toList()
    }

    private suspend fun runEpguWelcomeWithPolling(
        studentId: String,
        regionCode: String,
        studentType: String
    ): EpguWelcomeResult {
        var lastCode = 0
        repeat(20) { attempt ->
            val resp = try {
                executeGosuslugiWithRefresh {
                    gosuslugiApi.sendWelcome(
                        ru.mesh.expressive.data.remote.EpguWelcomeRequest(
                            studentId = studentId,
                            region = regionCode,
                            studentType = studentType
                        )
                    )
                }
            } catch (_: Throwable) {
                return EpguWelcomeResult(lastCode, null)
            }

            lastCode = resp.code()
            val body = runCatching { resp.body() }.getOrNull()
            val extractedMdm = if (studentType == "college") {
                body?.mdmUniversalId?.takeIf { it.isNotBlank() } ?: body?.mdmId?.takeIf { it.isNotBlank() }
            } else {
                body?.mdmId?.takeIf { it.isNotBlank() } ?: body?.mdmUniversalId?.takeIf { it.isNotBlank() }
            }

            if (lastCode == 200 || extractedMdm != null) {
                return EpguWelcomeResult(lastCode, extractedMdm)
            }
            if (lastCode != 202) {
                return EpguWelcomeResult(lastCode, null)
            }
            if (attempt < 19) {
                kotlinx.coroutines.delay(3000L)
            }
        }
        return EpguWelcomeResult(lastCode, null)
    }

    suspend fun loadScheduleForDateRange(beginDate: String, endDate: String): Boolean = withContext(Dispatchers.IO) {
        if (ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isGosuslugiProvider) {
            return@withContext loadGosuslugiScheduleForDateRange(beginDate, endDate)
        }
        try {
            val rawToken = sessionManager.authToken ?: return@withContext false
            val bearerToken = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
            val activeGuid = _studentProfile.value.contingentGuid
            val dynamicProfileId = sessionManager.profileId.toLongOrNull() ?: 0L
            if (activeGuid.isBlank()) return@withContext false

            val evResp = MeshNetworkClient.eventCalendarApi.getEvents(
                token = bearerToken,
                profileId = dynamicProfileId,
                personIds = activeGuid,
                beginDate = beginDate,
                endDate = endDate
            )
            if (evResp.isSuccessful && evResp.body()?.response != null) {
                val eventsList = evResp.body()!!.response.orEmpty()
                val eventMap = mutableMapOf<String, MutableList<LessonScheduleItem>>()

                eventsList.sortedBy { it.startAt }.forEach { ev ->
                    val startIso = ev.startAt ?: ""
                    val dateKey = if (startIso.length >= 10) startIso.substring(0, 10) else beginDate
                    val startTime = if (startIso.length >= 16) startIso.substring(11, 16) else ""
                    val finishIso = ev.finishAt ?: ""
                    val endTime = if (finishIso.length >= 16) finishIso.substring(11, 16) else ""

                    val roomFormatted = when {
                        !ev.roomNumber.isNullOrBlank() -> "Каб. ${ev.roomNumber}"
                        !ev.roomName.isNullOrBlank() -> "Каб. ${ev.roomName}"
                        ev.lessonType.equals("ELECTRONIC", ignoreCase = true) -> ""
                        else -> "Кабинет"
                    }

                    val teacherObj = ev.teacher ?: ev.author
                    val teacherFormatted = if (teacherObj != null) {
                        val f = teacherObj.firstName?.firstOrNull()?.let { "$it." } ?: ""
                        val m = teacherObj.middleName?.firstOrNull()?.let { "$it." } ?: ""
                        "${teacherObj.lastName ?: ""} $f$m".trim()
                    } else "Учитель"

                    val hwDesc = ev.homework?.descriptions?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()?.joinToString("; ")?.ifBlank { null }
                    val mappedMarks = mapEventMarks(ev, dateKey)
                    val firstMark = ev.marks?.firstOrNull()
                    val rawMarkStr = firstMark?.value?.trim()
                    val isPt = firstMark?.isPoint == true || rawMarkStr?.endsWith(".") == true || rawMarkStr == "."
                    val markVal = rawMarkStr?.removeSuffix(".")?.removeSuffix("*")?.trim()?.toIntOrNull()
                    val markW = firstMark?.weight ?: 1.0

                    val currentDayLessons = eventMap.getOrPut(dateKey) { mutableListOf() }
                    val lessonNum = currentDayLessons.size + 1

                    val eventMatCount = (ev.homework?.materials?.let { (it.countHomework ?: 0) + (it.countLearn ?: 0) + (it.countExecute ?: 0) } ?: 0) +
                        (ev.materials?.let { (it.countHomework ?: 0) + (it.countLearn ?: 0) + (it.countExecute ?: 0) } ?: 0)

                    val lessonItem = LessonScheduleItem(
                        id = ev.id?.toString() ?: "ev_${lessonNum}_$dateKey",
                        subject = ev.subjectName ?: "Урок",
                        subjectId = ev.subjectId ?: 0L,
                        date = dateKey,
                        lessonNumber = lessonNum,
                        startTime = startTime,
                        endTime = endTime,
                        room = roomFormatted,
                        teacherName = if (teacherFormatted.isNotBlank()) teacherFormatted else "Учитель",
                        isOngoing = false,
                        isCanceled = ev.cancelled == true,
                        isReplaced = ev.replaced == true || ev.isReplacedField == true || !ev.replacementGroupsIds.isNullOrEmpty(),
                        attendanceStatus = if (ev.isMissedLesson == true) AttendanceType.ABSENT_UNEXCUSED else AttendanceType.PRESENT,
                        mark = markVal,
                        rawMark = rawMarkStr,
                        isPoint = isPt,
                        pointDate = firstMark?.pointDate,
                        markId = firstMark?.id,
                        markWeight = markW,
                        markComment = firstMark?.comment,
                        marks = mappedMarks,
                        homework = hwDesc,
                        topic = ev.lessonTheme ?: ev.title,
                        isControlWork = ev.courseLessonType == "THEMATIC_TEST" ||
                            ev.courseLessonType == "MODULE_TEST" ||
                            ev.lessonForm?.name?.contains("контрольн", ignoreCase = true) == true,
                        lessonFormName = ev.lessonForm?.name,
                        materialsCount = eventMatCount,
                        source = ev.source,
                        lessonType = ev.lessonType
                    )
                    currentDayLessons.add(lessonItem)
                }

                val updated = _weekSchedule.value.toMutableMap()
                try {
                    var walkDate = LocalDate.parse(beginDate)
                    val endLocalDate = LocalDate.parse(endDate)
                    while (walkDate <= endLocalDate) {
                        val dStr = walkDate.toString()
                        if (!eventMap.containsKey(dStr) && !updated.containsKey(dStr)) {
                            updated[dStr] = emptyList()
                        }
                        walkDate = walkDate.plus(1, DateTimeUnit.DAY)
                    }
                } catch (_: Exception) {}

                updated.putAll(eventMap)
                _weekSchedule.value = updated
                sessionManager.cachedWeekSchedule = updated
                return@withContext true
            }
        } catch (_: Exception) {}
        false
    }

    private suspend fun loadGosuslugiScheduleForDateRange(beginDate: String, endDate: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val studentId = sessionManager.epguStudentId?.takeIf { it.isNotBlank() }
                ?: _studentProfile.value.id.takeIf { it.isNotBlank() }
                ?: run {
                    val primaryRole = sessionManager.epguRole?.takeIf { it == "STUDENT" || it == "PARENT" } ?: "STUDENT"
                    val sResp = executeGosuslugiWithRefresh { gosuslugiApi.getStudents(primaryRole) }
                    val resolvedList = if (sResp.isSuccessful && !sResp.body().isNullOrEmpty()) {
                        sResp.body()
                    } else {
                        val fallbackRole = if (primaryRole == "STUDENT") "PARENT" else "STUDENT"
                        executeGosuslugiWithRefresh { gosuslugiApi.getStudents(fallbackRole) }.body()
                    }
                    resolvedList?.firstOrNull()?.studentId?.also { sessionManager.epguStudentId = it }
                }
                ?: return@withContext false

            val startLocal = runCatching { LocalDate.parse(beginDate.take(10)) }.getOrNull()
                ?: return@withContext false
            val endLocal = runCatching { LocalDate.parse(endDate.take(10)) }.getOrNull()
                ?: return@withContext false

            val intervalIds = ru.mesh.expressive.data.remote.GosuslugiIntervalHelper
                .intervalIdsForRange(startLocal, endLocal)
            val isCollege = sessionManager.epguIsCollege
            val lessonsObjType = if (isCollege) "student_lessons_college" else "student_lessons"
            val marksObjType = if (isCollege) "student_marks_college" else "student_marks"
            val hwObjType = if (isCollege) "student_homeworks_materials_college" else "student_homeworks_materials"

            val requests = buildList {
                for (wId in intervalIds) {
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest(lessonsObjType, studentId, wId))
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest(marksObjType, studentId, wId))
                    add(ru.mesh.expressive.data.remote.EpguDatamartRequest(hwObjType, studentId, wId))
                }
            }

            val dmList = mutableListOf<ru.mesh.expressive.data.remote.EpguDatamartResponse>()
            for (chunk in requests.chunked(25)) {
                val dmResp = fetchDatamartChunkWithPolling(chunk)
                if (dmResp.isSuccessful && dmResp.code() != 202) {
                    dmList.addAll(dmResp.body().orEmpty())
                }
            }
            if (dmList.isEmpty()) return@withContext false
            val lessons = if (isCollege) {
                GosuslugiMapper.convertCollegeLessons(
                    GosuslugiMapper.extractItems<EpguCollegeLessonDto>(dmList, lessonsObjType)
                )
            } else {
                GosuslugiMapper.extractItems<EpguLessonDto>(dmList, lessonsObjType)
            }
            val marks = if (isCollege) {
                GosuslugiMapper.convertCollegeMarks(
                    GosuslugiMapper.extractItems<EpguCollegeMarkDto>(dmList, marksObjType)
                )
            } else {
                GosuslugiMapper.extractItems<EpguMarkDto>(dmList, marksObjType)
            }
            val homeworks = if (isCollege) {
                GosuslugiMapper.convertCollegeHomeworks(
                    GosuslugiMapper.extractItems<EpguCollegeHomeworkDto>(dmList, hwObjType)
                )
            } else {
                GosuslugiMapper.extractItems<EpguHomeworkDto>(dmList, hwObjType)
            }

            val mapped = GosuslugiMapper.mapLessons(lessons, marks, homeworks)
            val eventMap = mapped.groupBy { it.date }

            val updated = _weekSchedule.value.toMutableMap()
            var cursor = startLocal
            while (cursor <= endLocal) {
                val dStr = cursor.toString()
                if (!eventMap.containsKey(dStr) && !updated.containsKey(dStr)) {
                    updated[dStr] = emptyList()
                }
                cursor = cursor.plus(1, DateTimeUnit.DAY)
            }
            updated.putAll(eventMap)
            _weekSchedule.value = updated
            sessionManager.cachedWeekSchedule = updated
            return@withContext true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun selectChild(childId: String) {
        if (childId.isBlank()) return
        val currentChildren = _childrenList.value
        val selected = currentChildren.firstOrNull { it.id == childId }
        sessionManager.selectedChildId = childId
        if (RegionRegistry.currentRegion.isGosuslugiProvider) {
            sessionManager.epguStudentId = childId
            sessionManager.epguMdmId = null
        } else {
            val numericId = childId.toLongOrNull() ?: 0L
            if (numericId > 0L) {
                sessionManager.studentId = numericId
                sessionManager.personId = numericId
            }
        }
        val savedChildren = _childrenList.value
        val savedParentFlag = _isParentAccount.value
        sessionManager.clearCache()
        sessionManager.cachedChildrenList = savedChildren
        sessionManager.isParentAccount = savedParentFlag
        if (selected != null) {
            _studentProfile.value = _studentProfile.value.copy(
                id = selected.id,
                firstName = selected.firstName,
                lastName = selected.lastName,
                middleName = selected.middleName,
                className = selected.className,
                schoolName = selected.schoolName
            )
        }
        _weekSchedule.value = emptyMap()
        _homeworkList.value = emptyList()
        _subjectSummaries.value = emptyList()
        fetchRemoteData()
    }

    fun logout() {
        _childrenList.value = emptyList()
        _isParentAccount.value = false
        sessionManager.logout()
        _corePeriods.value = emptyList()
        _epguRegions.value = emptyList()
        _epguSyncError.value = null
        _workbookState.value = WorkbookUiState()
        _cachedLessonRanksMap.clear()
        loadDemoData()
    }

    private fun updateMergedAttendance(
        attDto: AttendanceResponseDTO? = rawAttendanceDto,
        visits: List<SchoolVisitRecord> = _attendance.value.visits,
        emias: List<EmiasRecord> = _attendance.value.emiasCertificates
    ) {
        val todayLocal = KmpDateHelpers.today()
        val todayStr = todayLocal.toString()
        val yesterdayStr = todayLocal.minus(1, DateTimeUnit.DAY).toString()

        val visitsByDate = mutableMapOf<String, SchoolVisitRecord>()
        visits.forEach { v ->
            if (v.rawDate.isNotBlank()) {
                visitsByDate[v.rawDate] = v
            }
        }

        val attDays = attDto?.attendance.orEmpty()
        val attByDate = mutableMapOf<String, AttendanceDayItemDTO>()
        attDays.forEach { day ->
            if (day.date.isNotBlank()) {
                attByDate[day.date] = day
            }
        }

        // Planned Absences
        val plannedList = mutableListOf<PlannedAbsenceItem>()
        attDays.forEach { day ->
            val isPlanned = day.reasonId == 6 || day.reasonId == 9 || day.notified == true ||
                day.lessons.any { it.notified == true || it.reasonId == 6 || it.reasonId == 9 }
            if (isPlanned) {
                val missed = day.lessons.map { l ->
                    val sched = findLessonInSchedule(day.date, l.scheduleItemId, l.subjectName, l.bellId)
                    val tStr = when {
                        !l.beginTime.isNullOrBlank() && !l.endTime.isNullOrBlank() -> "${l.beginTime}—${l.endTime}"
                        sched != null && sched.startTime.isNotBlank() -> "${sched.startTime}—${sched.endTime}"
                        else -> ""
                    }
                    MissedLessonItem(
                        lessonNumber = sched?.lessonNumber ?: 1,
                        subjectName = l.subjectName ?: sched?.subject ?: "Урок",
                        timeStr = tStr,
                        theme = sched?.topic ?: "",
                        reason = getAttendanceReasonName(l.reasonId ?: day.reasonId, l.healthStatus, l.notified ?: day.notified),
                        description = l.description ?: day.description ?: "",
                        isExcused = true,
                        isNotified = l.notified == true || day.notified == true,
                        isPlanned = true
                    )
                }
                val cnt = if (missed.isNotEmpty()) missed.size else 1
                val cntFormatted = when {
                    cnt % 10 == 1 && cnt % 100 != 11 -> "$cnt урок"
                    cnt % 10 in 2..4 && (cnt % 100 < 10 || cnt % 100 >= 20) -> "$cnt урока"
                    else -> "$cnt уроков"
                }
                val shortDate = formatShortAbsenceDate(day.date)
                val desc = day.description?.takeIf { it.isNotBlank() }
                    ?: missed.mapNotNull { it.description.takeIf { d -> d.isNotBlank() } }.firstOrNull()
                    ?: "Запланированный пропуск"
                plannedList.add(
                    PlannedAbsenceItem(
                        id = "plan_${day.date}",
                        date = day.date,
                        dateFormatted = shortDate,
                        lessonsCount = cnt,
                        lessonsCountFormatted = cntFormatted,
                        description = desc,
                        reasonName = getAttendanceReasonName(day.reasonId, null, day.notified),
                        lessons = missed
                    )
                )
            }
        }
        val sortedPlanned = plannedList.sortedBy { it.date }

        // Merged Days Timeline
        val allDates = (visitsByDate.keys + attByDate.keys).distinct().sortedDescending()
        val timelineDays = allDates.map { dStr ->
            val visit = visitsByDate[dStr]
            val attDay = attByDate[dStr]
            val isToday = (dStr == todayStr)
            val isYesterday = (dStr == yesterdayStr)
            val isFuture = (dStr > todayStr)
            val (dateFmt, dow) = formatTimelineDay(dStr, isToday, isYesterday)

            val missed = attDay?.lessons.orEmpty().map { l ->
                val sched = findLessonInSchedule(dStr, l.scheduleItemId, l.subjectName, l.bellId)
                val tStr = when {
                    !l.beginTime.isNullOrBlank() && !l.endTime.isNullOrBlank() -> "${l.beginTime}—${l.endTime}"
                    sched != null && sched.startTime.isNotBlank() -> "${sched.startTime}—${sched.endTime}"
                    else -> ""
                }
                val isPlan = l.reasonId == 6 || l.reasonId == 9 || l.notified == true || attDay?.notified == true
                MissedLessonItem(
                    lessonNumber = sched?.lessonNumber ?: 1,
                    subjectName = l.subjectName ?: sched?.subject ?: "Урок",
                    timeStr = tStr,
                    theme = sched?.topic ?: "",
                    reason = getAttendanceReasonName(l.reasonId ?: attDay?.reasonId, l.healthStatus, l.notified ?: attDay?.notified),
                    description = l.description ?: attDay?.description ?: "",
                    isExcused = isAttendanceExcused(l.reasonId ?: attDay?.reasonId, l.healthStatus, l.notified ?: attDay?.notified),
                    isNotified = l.notified == true || attDay?.notified == true,
                    isPlanned = isPlan
                )
            }

            val plan = sortedPlanned.find { it.date == dStr }
            val hasIll = attDay?.lessons?.any { it.healthStatus != null } == true ||
                attDay?.reasonId == 1 || attDay?.reasonId == 5
            val allExcused = missed.isEmpty() || missed.all { it.isExcused }

            AttendanceDayRecord(
                rawDate = dStr,
                dateFormatted = dateFmt,
                dayOfWeek = dow,
                isToday = isToday,
                isFuture = isFuture,
                visit = visit,
                missedLessons = missed,
                plannedAbsence = plan,
                hasIllness = hasIll,
                isExcused = allExcused,
                summary = attDay?.summary ?: ""
            )
        }

        // Real attendance stats (up to today)
        var totalMissed = 0
        var excused = 0
        var unexcused = 0
        var illness = 0
        attDays.filter { it.date <= todayStr }.forEach { day ->
            if (day.lessons.isNotEmpty()) {
                day.lessons.forEach { l ->
                    totalMissed++
                    val isEx = isAttendanceExcused(l.reasonId ?: day.reasonId, l.healthStatus, l.notified ?: day.notified)
                    if (isEx) excused++ else unexcused++
                    if (l.healthStatus != null || l.reasonId == 1 || l.reasonId == 5) illness++
                }
            } else if (day.reasonId != null || day.notified == true) {
                totalMissed += 6
                val isEx = isAttendanceExcused(day.reasonId, null, day.notified)
                if (isEx) excused += 6 else unexcused += 6
                if (day.reasonId == 1 || day.reasonId == 5) illness += 6
            }
        }

        val updated = AttendanceSummary(
            totalLessons = totalMissed,
            attendedLessons = if (totalMissed > 0) 100 else 0,
            excusedAbsences = excused,
            unexcusedAbsences = unexcused,
            percentage = 100.0,
            totalAbsenceLessons = totalMissed,
            illnessAbsences = illness,
            plannedAbsencesCount = sortedPlanned.size,
            plannedAbsences = sortedPlanned,
            days = timelineDays,
            emiasCertificates = emias,
            visits = visits
        )

        _attendance.value = updated
        sessionManager.cachedAttendance = updated

        // Проставляем статусы отсутствия ("Н") на соответствующие уроки в расписании
        if (attByDate.isNotEmpty() && _weekSchedule.value.isNotEmpty()) {
            fun resolveAbsenceType(reasonId: Int?, healthStatus: String?, notified: Boolean?): AttendanceType {
                if (healthStatus == "SICK" || healthStatus == "SICK_WITH_INFECTION" || reasonId == 1 || reasonId == 5) {
                    return AttendanceType.ABSENT_ILLNESS
                }
                if (isAttendanceExcused(reasonId, healthStatus, notified)) {
                    return AttendanceType.ABSENT_EXCUSED
                }
                return AttendanceType.ABSENT_UNEXCUSED
            }

            var scheduleChanged = false
            val updatedWeek = _weekSchedule.value.mapValues { (dStr, dayLessons) ->
                val attDay = attByDate[dStr]
                if (attDay == null || dayLessons.isEmpty()) {
                    dayLessons
                } else {
                    val missedList = attDay.lessons
                    dayLessons.map { lesson ->
                        val matched = if (missedList.isNotEmpty()) {
                            ru.mesh.expressive.util.matchMissedLessonForScheduleItem(lesson, missedList, dayLessons)
                        } else null

                        val newStatus = when {
                            matched != null -> resolveAbsenceType(
                                matched.reasonId ?: attDay.reasonId,
                                matched.healthStatus,
                                matched.notified ?: attDay.notified
                            )
                            missedList.isEmpty() && (attDay.reasonId != null || attDay.notified == true) ->
                                resolveAbsenceType(attDay.reasonId, null, attDay.notified)
                            missedList.isNotEmpty() && lesson.attendanceStatus != AttendanceType.LATE ->
                                AttendanceType.PRESENT
                            else -> lesson.attendanceStatus
                        }
                        if (newStatus != lesson.attendanceStatus) {
                            scheduleChanged = true
                            lesson.copy(attendanceStatus = newStatus)
                        } else {
                            lesson
                        }
                    }
                }
            }
            if (scheduleChanged) {
                val tomorrowStr = KmpDateHelpers.today().plus(1, DateTimeUnit.DAY).toString()
                _weekSchedule.value = updatedWeek
                sessionManager.cachedWeekSchedule = updatedWeek
                _scheduleToday.value = updatedWeek[todayStr].orEmpty()
                _scheduleTomorrow.value = updatedWeek[tomorrowStr].orEmpty()
                sessionManager.cachedScheduleToday = _scheduleToday.value
                sessionManager.cachedScheduleTomorrow = _scheduleTomorrow.value
            }
        }
    }

    private fun findLessonInSchedule(date: String, scheduleItemId: Long?, subjectName: String?, bellId: Long?): LessonScheduleItem? {
        val dayLessons = _weekSchedule.value[date].orEmpty()
        if (dayLessons.isEmpty()) return null
        if (scheduleItemId != null && scheduleItemId > 0) {
            val byId = dayLessons.find { it.id == scheduleItemId.toString() || it.id.endsWith("_$scheduleItemId") }
            if (byId != null) return byId
        }
        if (!subjectName.isNullOrBlank()) {
            val bySubj = dayLessons.find { it.subject.equals(subjectName, ignoreCase = true) }
            if (bySubj != null) return bySubj
        }
        return null
    }

    private fun getAttendanceReasonName(reasonId: Int?, healthStatus: String?, notified: Boolean?): String {
        if (healthStatus == "SICK" || healthStatus == "SICK_WITH_INFECTION") return "Пропуск по болезни"
        if (healthStatus == "EXEMPT") return "Освобождение"
        return when (reasonId) {
            1 -> "Пропуск по болезни"
            2 -> "Пропуск по самочувствию"
            3 -> "Пропуск по семейным обстоятельствам"
            4 -> "Пропуск без уведомления"
            5 -> "Пропуск по болезни (ЕМИАС)"
            6 -> "Запланированный пропуск"
            7 -> "Карантин"
            8 -> "Пропуск без уведомления"
            9 -> "Запланированный пропуск"
            10 -> "Индивидуальный учебный план"
            11 -> "Каникулы"
            12 -> "Каникулы"
            else -> if (notified == true) "Запланированный пропуск" else "Пропуск без уведомления"
        }
    }

    private fun isAttendanceExcused(reasonId: Int?, healthStatus: String?, notified: Boolean?): Boolean {
        if (healthStatus != null) return true
        if (notified == true) return true
        return when (reasonId) {
            1, 2, 3, 5, 6, 7, 9, 10, 11, 12 -> true
            else -> false
        }
    }

    private fun formatShortAbsenceDate(isoDate: String): String {
        return KmpDateHelpers.formatDayMonthShortRu(isoDate)
    }

    private fun formatTimelineDay(isoDate: String, isToday: Boolean, isYesterday: Boolean): Pair<String, String> {
        val dateFmt = KmpDateHelpers.formatDayMonthRu(isoDate)
        val dow = when {
            isToday -> "сегодня"
            isYesterday -> "вчера"
            else -> KmpDateHelpers.dayOfWeekNameRu(isoDate)
        }
        return dateFmt to dow
    }

    private val lessonWorkIdCache = mutableMapOf<Long, Long>()
    private val workbookUploadMutex = kotlinx.coroutines.sync.Mutex()

    private suspend fun uploadBytesToStudentWorkStorage(
        workId: Long,
        fileName: String,
        bytes: ByteArray,
        mimeType: String
    ): Result<String> {
        val token = sessionManager.authToken
            ?: return Result.failure(IllegalStateException("Не выполнена авторизация"))
        val profileId = sessionManager.profileId
        val activeRegion = RegionRegistry.currentRegion
        val baseSchoolUrl = activeRegion.apiSchoolUrl.trimEnd('/')
        val ejPrefix = activeRegion.ejApiPrefix
        val client = MeshNetworkClient.httpClient

        val accessResp = client.post("$baseSchoolUrl/$ejPrefix/attachments/v1/files/by_student_work/$workId/storage_access") {
            header("Authorization", "Bearer $token")
            header("Profile-id", profileId)
            header("X-Mes-Subsystem", activeRegion.mesSubsystem)
            contentType(ContentType.Application.Json)
            setBody("{}")
        }
        val accessBody = accessResp.bodyAsText()
        if (!accessResp.status.isSuccess()) {
            return Result.failure(IllegalStateException("Ошибка доступа к хранилищу: HTTP ${accessResp.status.value} $accessBody"))
        }
        val accessJson = meshJson.parseToJsonElement(accessBody).jsonObject
        val fileUuid = accessJson["file_uuid"]?.strOrNull()
            ?: return Result.failure(IllegalStateException("Отсутствует file_uuid"))
        val fileLink = accessJson["file_link"]?.strOrNull()
            ?: return Result.failure(IllegalStateException("Отсутствует file_link"))
        val storageToken = accessJson["token"]?.strOrNull()
            ?: return Result.failure(IllegalStateException("Отсутствует токен хранилища"))

        val uploadResp = client.post(fileLink) {
            header("Authorization", "Bearer $storageToken")
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append(
                            "content",
                            bytes,
                            Headers.build {
                                append(HttpHeaders.ContentType, mimeType)
                                append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                            }
                        )
                    }
                )
            )
        }
        if (!uploadResp.status.isSuccess()) {
            val err = uploadResp.bodyAsText()
            return Result.failure(IllegalStateException("Ошибка загрузки файла: HTTP ${uploadResp.status.value} $err"))
        }
        return Result.success(fileUuid)
    }

    suspend fun uploadStudentWorkPhoto(
        lessonScheduleItemId: Long,
        fileName: String,
        bytes: ByteArray,
        mimeType: String = "image/jpeg",
        variant: Int? = 1,
        orderNumber: Int = 1
    ): Result<String> = withContext(Dispatchers.IO) {
        workbookUploadMutex.lock()
        try {
            if (bytes.size > WorkbookTimeUtils.MAX_FILE_SIZE_BYTES) {
                return@withContext Result.failure(IllegalStateException("Размер файла превышает 5 МБ"))
            }
            val token = sessionManager.authToken
                ?: return@withContext Result.failure(IllegalStateException("Не выполнена авторизация"))
            val studentId = sessionManager.studentId
            val profileId = sessionManager.profileId
            val client = MeshNetworkClient.httpClient

            var workId = lessonWorkIdCache[lessonScheduleItemId]
            if (workId == null) {
                val createJson = meshJson.encodeToString(
                    StudentWorkCreateRequest(
                        lessonScheduleItemId = lessonScheduleItemId,
                        studentProfileId = studentId,
                        workType = "INDEPENDENT_WORK",
                        variant = variant?.takeIf { it > 0 }
                    )
                )
                val activeRegion = RegionRegistry.currentRegion
                val baseSchoolUrl = activeRegion.apiSchoolUrl.trimEnd('/')
                val ejPrefix = activeRegion.ejApiPrefix
                val createResp = client.post("$baseSchoolUrl/$ejPrefix/attachments/v1/student_work") {
                    header("Authorization", "Bearer $token")
                    header("Profile-id", profileId)
                    header("X-Mes-Subsystem", activeRegion.mesSubsystem)
                    contentType(ContentType.Application.Json)
                    setBody(createJson)
                }
                val createBody = createResp.bodyAsText()
                RegionDiagnosticsLog.log("MeshWorkPhoto", "POST student_work HTTP ${createResp.status.value}: $createBody")
                if (createResp.status.isSuccess()) {
                    val parsedCreate = meshJson.parseToJsonElement(createBody).jsonObject
                    workId = parsedCreate["id"]?.asPrimOrNull()?.longOrNull
                } else {
                    val errMsg = try {
                        meshJson.parseToJsonElement(createBody)
                            .jsonObject.obj("error")?.get("errorText")?.strOrNull()
                            ?: "HTTP ${createResp.status.value}"
                    } catch (_: Exception) {
                        "HTTP ${createResp.status.value}"
                    }
                    return@withContext Result.failure(IllegalStateException(errMsg))
                }
                if (workId == null) {
                    return@withContext Result.failure(IllegalStateException("Создание работы недоступно"))
                }
                lessonWorkIdCache[lessonScheduleItemId] = workId
            }

            val fileUuid = uploadBytesToStudentWorkStorage(workId, fileName, bytes, mimeType)
                .getOrElse { return@withContext Result.failure(it) }

            val ext = fileName.substringAfterLast('.', "jpeg").lowercase()
            val attachJson = meshJson.encodeToString(
                StudentWorkFilesAttachRequest(
                    files = listOf(
                        StudentWorkFileItem(
                            fileUuid = fileUuid,
                            fileName = fileName,
                            orderNumber = orderNumber.coerceAtLeast(1),
                            size = bytes.size.toLong(),
                            extension = ext
                        )
                    )
                )
            )
            val attachResp = client.post("${RegionRegistry.currentRegion.apiSchoolUrl.trimEnd('/')}/${RegionRegistry.currentRegion.ejApiPrefix}/attachments/v1/files/by_student_work/$workId") {
                header("Authorization", "Bearer $token")
                header("Profile-id", profileId)
                header("X-Mes-Subsystem", RegionRegistry.currentRegion.mesSubsystem)
                contentType(ContentType.Application.Json)
                setBody(attachJson)
            }
            if (!attachResp.status.isSuccess()) {
                val err = attachResp.bodyAsText()
                return@withContext Result.failure(IllegalStateException("Ошибка прикрепления файла: HTTP ${attachResp.status.value} $err"))
            }

            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            workbookUploadMutex.unlock()
        }
    }

    suspend fun fetchRoundingLimits(): RoundingLimits = withContext(Dispatchers.IO) {
        val rawToken = sessionManager.authToken
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        if (!rawToken.isNullOrBlank() && profileId > 0L) {
            try {
                val bearer = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
                val studentId = _studentProfile.value.id.toLongOrNull()?.takeIf { it > 0L } ?: profileId
                val resp = MeshNetworkClient.emiasApi.getRoundingLimits(
                    token = bearer,
                    profileId = profileId,
                    studentId = studentId
                )
                if (resp.isSuccessful && resp.body() != null) {
                    val dto = resp.body()!!
                    val t3 = dto.for3?.takeIf { it in 2.0..3.4 }
                    val t4 = dto.for4?.takeIf { it in 3.0..4.4 }
                    val t5 = dto.for5?.takeIf { it in 4.0..5.0 }
                    if (t3 != null && t4 != null && t5 != null) {
                        sessionManager.serverRoundingLimit3 = t3.toFloat()
                        sessionManager.serverRoundingLimit4 = t4.toFloat()
                        sessionManager.serverRoundingLimit5 = t5.toFloat()
                        sessionManager.hasServerRoundingLimits = true
                    }
                }
            } catch (_: Exception) {}
        }
        getCachedRoundingLimits()
    }

    fun getCachedRoundingLimits(): RoundingLimits {
        return if (sessionManager.isManualRoundingOverride) {
            RoundingLimits(
                three = sessionManager.manualRoundingLimit3.toDouble(),
                four = sessionManager.manualRoundingLimit4.toDouble(),
                five = sessionManager.manualRoundingLimit5.toDouble(),
                isFromServer = sessionManager.hasServerRoundingLimits,
                isManualOverride = true
            )
        } else {
            RoundingLimits(
                three = sessionManager.serverRoundingLimit3.toDouble(),
                four = sessionManager.serverRoundingLimit4.toDouble(),
                five = sessionManager.serverRoundingLimit5.toDouble(),
                isFromServer = sessionManager.hasServerRoundingLimits,
                isManualOverride = false
            )
        }
    }

    private suspend fun fetchExamsInternal(
        bearerToken: String,
        profileId: Long,
        contingentGuid: String
    ) = kotlinx.coroutines.coroutineScope {
        val activeGuid = contingentGuid.trim()
        val mandatorySubjects = setOf(
            "русский язык",
            "математика",
            "математика базовая",
            "математика (базовый уровень)",
            "итоговое сочинение",
            "итоговое изложение",
            "итоговое собеседование"
        )

        val govJob = if (activeGuid.isNotBlank() && !RegionRegistry.currentRegion.isCollege) launch {
            try {
                val govResp = MeshNetworkClient.portfolioApi.getGovExamsList(
                    token = bearerToken,
                    profileId = profileId,
                    personGuid = activeGuid
                )
                RegionDiagnosticsLog.log("MeshExams", "govexams/list code=${govResp.code()} guid=$activeGuid size=${govResp.body()?.data?.size}")
                if (govResp.isSuccessful && govResp.body() != null) {
                    val list = govResp.body()!!.data.orEmpty().map { dto ->
                        val subjLower = dto.name.trim().lowercase()
                        GovExamItem(
                            id = dto.id,
                            examsId = dto.examsId ?: dto.id,
                            name = dto.name.ifBlank { "Экзамен" },
                            date = dto.date.orEmpty(),
                            formaGia = dto.formaGia.orEmpty(),
                            isApprobation = dto.approbation == true,
                            subjectId = dto.subjectId ?: 0L,
                            normalizedMarkValue = dto.normalizedMarkValue.orEmpty(),
                            normalizedMarkBasis = dto.normalizedMarkBasis.orEmpty(),
                            primaryMarkValue = dto.primaryMarkValue,
                            primaryMarkBasis = dto.primaryMarkBasis,
                            positiveResultThreshold = dto.positiveResultThreshold ?: 0,
                            percentMarkValue = dto.percentMarkValue,
                            isCredit = (dto.isCredit ?: 0) == 1,
                            variant = dto.examResult?.variant,
                            scoreA = dto.examResult?.scoreA,
                            scoreB = dto.examResult?.scoreB,
                            scoreC = dto.examResult?.scoreC,
                            scoreD = dto.examResult?.scoreD,
                            resultUrl = dto.examResult?.url?.takeIf { it.isNotBlank() },
                            isMandatory = mandatorySubjects.any { subjLower.contains(it) }
                        )
                    }.sortedByDescending { it.date }
                    _govExams.value = list
                    sessionManager.cachedGovExams = list
                }
            } catch (e: Exception) {
                RegionDiagnosticsLog.log("MeshExams", "govexams/list error" + ": " + (e).message)
            }
        } else null

        val prepJob = launch {
            try {
                var egeOgeResp = MeshNetworkClient.uchebnikExamsApi.getEgeOgeList(token = bearerToken)
                RegionDiagnosticsLog.log("MeshExams", "uchebnik egeoge code=${egeOgeResp.code()}")
                if (!egeOgeResp.isSuccessful) {
                    egeOgeResp = MeshNetworkClient.examsApi.getEgeOgeList(token = bearerToken)
                    RegionDiagnosticsLog.log("MeshExams", "school egeoge code=${egeOgeResp.code()}")
                }
                if (egeOgeResp.isSuccessful && egeOgeResp.body() != null) {
                    val root = egeOgeResp.body()!!
                    val levels: List<EgeOgeLevelDTO> = when (root) {
                        is JsonArray -> root.mapNotNull { el ->
                            try { meshJson.decodeFromJsonElement<EgeOgeLevelDTO>(el) } catch (_: Exception) { null }
                        }
                        is JsonObject -> listOfNotNull(
                            try { meshJson.decodeFromJsonElement<EgeOgeLevelDTO>(root) } catch (_: Exception) { null }
                        )
                        else -> emptyList()
                    }
                    val flattened = levels.flatMap { lvl ->
                        val lvlName = lvl.levelName
                        lvl.exam.orEmpty().map { ex ->
                            if (ex.levelName.isNullOrBlank() && !lvlName.isNullOrBlank()) {
                                ex.copy(levelName = lvlName)
                            } else ex
                        }
                    }
                    RegionDiagnosticsLog.log("MeshExams", "egeoge parsed count=${flattened.size}")
                    if (flattened.isNotEmpty()) {
                        _egeOgeExams.value = flattened
                        sessionManager.cachedEgeOgeExams = flattened
                    }
                }
            } catch (e: Exception) {
                RegionDiagnosticsLog.log("MeshExams", "egeoge error" + ": " + (e).message)
            }
        }

        govJob?.join()
        prepJob.join()
    }

    suspend fun refreshExams() = withContext(Dispatchers.IO) {
        val rawToken = sessionManager.authToken
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        if (!rawToken.isNullOrBlank() && profileId > 0L) {
            val bearer = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
            fetchExamsInternal(bearer, profileId, _studentProfile.value.contingentGuid)
        }
    }

    suspend fun fetchExamTasks(examId: Long): EgeOgeSubjectDetailDTO? = withContext(Dispatchers.IO) {
        try {
            val resp = MeshNetworkClient.uchebnikExamsApi.getExamTasks(examId = examId)
            if (resp.isSuccessful) resp.body() else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchTaskMaterials(examId: Long, taskId: Long): EgeOgeTaskMaterialsDTO? = withContext(Dispatchers.IO) {
        try {
            val resp = MeshNetworkClient.uchebnikExamsApi.getTaskMaterials(examId = examId, taskId = taskId)
            if (resp.isSuccessful) resp.body() else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun resolveExamMaterialUrl(materialType: String, materialId: Long): String? = withContext(Dispatchers.IO) {
        val rawToken = sessionManager.authToken ?: return@withContext null
        val bearer = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
        try {
            val resp = MeshNetworkClient.examsApi.getMaterialPreview(
                token = bearer,
                materialType = materialType,
                materialId = materialId
            )
            if (resp.isSuccessful) {
                resp.body()?.url?.takeIf { it.isNotBlank() } ?: resp.body()?.previewUrl?.takeIf { it.isNotBlank() }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchPortfolioInternal(
        bearerToken: String,
        profileId: Long,
        contingentGuid: String
    ) = kotlinx.coroutines.coroutineScope {
        if (RegionRegistry.currentRegion.isCollege) {
            return@coroutineScope
        }
        val activeGuid = contingentGuid.trim()
        if (activeGuid.isBlank()) {
            return@coroutineScope
        }

        val rewardsDeferred = async {
            try {
                MeshNetworkClient.portfolioApi.getRewardsList(
                    token = bearerToken,
                    profileId = profileId,
                    personGuid = activeGuid,
                    size = 9999
                ).body()?.data.orEmpty()
            } catch (_: Exception) { emptyList() }
        }

        val eventsDeferred = async {
            try {
                MeshNetworkClient.portfolioApi.getEventsList(
                    token = bearerToken,
                    profileId = profileId,
                    personGuid = activeGuid,
                    size = 200
                ).body()?.data.orEmpty()
            } catch (_: Exception) { emptyList() }
        }

        val diagDeferred = async {
            try {
                val resp = MeshNetworkClient.portfolioApi.getIndependentDiagnosticRating(
                    token = bearerToken,
                    profileId = profileId,
                    personGuid = activeGuid
                )
                RegionDiagnosticsLog.log("MeshPortfolio", "diagRating code=${resp.code()} years=${resp.body()?.data?.size}")
                resp.body()?.data.orEmpty()
            } catch (_: Exception) { emptyList() }
        }

        val rewards = rewardsDeferred.await()
        val events = eventsDeferred.await()
        val diagYears = diagDeferred.await()

        val rewardsByEntityId = rewards
            .filter { !it.entityId.isNullOrBlank() }
            .associateBy { it.entityId!!.trim() }
        val matchedRewardIds = mutableSetOf<Long>()

        val achievements = mutableListOf<PortfolioAchievementItem>()

        events.forEach { ev ->
            val linkedReward = rewardsByEntityId[ev.id.toString()]
            if (linkedReward != null) matchedRewardIds.add(linkedReward.id)

            val stages = ev.olympiadResult.orEmpty().map { res ->
                OlympiadStageResult(
                    name = res.nameContest?.takeIf { it.isNotBlank() } ?: "Этап",
                    score = res.contestScore ?: 0.0,
                    maxScore = res.maxContestScore ?: 0.0
                )
            }
            val totalScore = stages.lastOrNull()?.score
            val maxScore = stages.lastOrNull()?.maxScore?.takeIf { it > 0.0 } ?: ev.maxScore?.toDouble()
            val isOlympiad = ev.typeCode == 8 ||
                ev.name.contains("олимпиад", ignoreCase = true) ||
                ev.name.contains("всош", ignoreCase = true) ||
                ev.name.contains("мош", ignoreCase = true) ||
                stages.isNotEmpty()

            val evFiles = (ev.fileReferences.orEmpty() + linkedReward?.fileReferences.orEmpty())
                .filter { it.deleted != true && it.id > 0L }
                .distinctBy { it.id }
                .map { PortfolioFileAttachment(id = it.id, name = it.name.ifBlank { "Документ_${it.id}.pdf" }) }

            achievements.add(
                PortfolioAchievementItem(
                    id = ev.id,
                    title = ev.name.ifBlank { "Мероприятие" },
                    category = ev.category?.value ?: if (isOlympiad) "Наука" else "Мероприятие",
                    subcategory = ev.subcategory.orEmpty(),
                    level = ev.levelOlympiad?.value ?: ev.levelEvent?.value ?: linkedReward?.levelReward?.value ?: "Школьный",
                    type = if (isOlympiad) "Олимпиада" else "Мероприятие",
                    date = ev.startDate.orEmpty(),
                    endDate = ev.endDate.orEmpty(),
                    organization = ev.organizators.orEmpty(),
                    description = ev.description.orEmpty(),
                    format = ev.format?.value.orEmpty(),
                    profile = ev.profile.orEmpty(),
                    stageEvent = ev.stageEvent.orEmpty(),
                    location = ev.locationName ?: ev.location.orEmpty(),
                    resultText = ev.result.orEmpty(),
                    rewardName = linkedReward?.rewardType?.value ?: linkedReward?.name.orEmpty(),
                    rewardNumber = linkedReward?.rewardNumber.orEmpty(),
                    statusReward = linkedReward?.statusReward?.value.orEmpty(),
                    isVerified = ev.source?.code == 12 || linkedReward?.source?.code == 12,
                    isOlympiad = isOlympiad,
                    entityType = linkedReward?.entityType ?: if (isOlympiad) "study" else "event",
                    subjects = ev.subjects.orEmpty().mapNotNull { it.value?.takeIf { s -> s.isNotBlank() } },
                    olympiadResults = stages,
                    score = totalScore,
                    maxScore = maxScore,
                    files = evFiles
                )
            )
        }

        rewards.filter { it.id !in matchedRewardIds }.forEach { r ->
            val isOlympiad = r.name.contains("олимпиад", ignoreCase = true) ||
                r.name.contains("всош", ignoreCase = true) ||
                r.name.contains("мош", ignoreCase = true)
            val rFiles = r.fileReferences.orEmpty()
                .filter { it.deleted != true && it.id > 0L }
                .map { PortfolioFileAttachment(id = it.id, name = it.name.ifBlank { "Награда_${it.id}.pdf" }) }

            achievements.add(
                PortfolioAchievementItem(
                    id = r.id + 10_000_000L,
                    title = r.name.ifBlank { "Награда" },
                    category = r.category?.value ?: "Достижение",
                    subcategory = r.subcategory?.value.orEmpty(),
                    level = r.levelReward?.value ?: "Школьный",
                    type = r.rewardType?.value ?: "Награда",
                    date = r.date.orEmpty(),
                    organization = "",
                    description = r.description.orEmpty(),
                    rewardName = r.rewardType?.value ?: r.name,
                    rewardNumber = r.rewardNumber.orEmpty(),
                    statusReward = r.statusReward?.value.orEmpty(),
                    isVerified = r.source?.code == 12,
                    isOlympiad = isOlympiad,
                    entityType = r.entityType ?: "reward",
                    files = rFiles
                )
            )
        }

        if (achievements.isNotEmpty()) {
            val sorted = achievements.sortedByDescending { it.date }
            _portfolioAchievements.value = sorted
            sessionManager.cachedPortfolioAchievements = sorted
        }

        val diags = diagYears.flatMap { y ->
            val yearLabel = y.learningYear.orEmpty()
            y.independentDiagnosticRating.orEmpty().map { d ->
                val primaryScope = d.ratingClass ?: d.ratingSchool ?: d.ratingRegion
                val mark = primaryScope?.studentResultMarkValue ?: 0
                val maxRes = d.maxResult?.takeIf { it > 0.0 }
                    ?: primaryScope?.diagnosticMaxResult?.toDoubleOrNull()?.takeIf { it > 0.0 }
                    ?: 100.0
                val pct = primaryScope?.studentResult ?: if (maxRes > 0.0 && mark > 0) (mark / maxRes) * 100.0 else 0.0
                PortfolioDiagnosticItem(
                    id = d.workId ?: 0L,
                    learningYear = yearLabel,
                    subject = d.subject.orEmpty().ifBlank { "Диагностика МЦКО" },
                    resultMark = mark,
                    maxResult = maxRes,
                    percent = pct,
                    level = primaryScope?.studentLevel.orEmpty(),
                    classPlace = d.ratingClass?.studentPlace,
                    classBetterThan = d.ratingClass?.diagnosticPercentLowerOthers,
                    schoolPlace = d.ratingSchool?.studentPlace,
                    schoolBetterThan = d.ratingSchool?.diagnosticPercentLowerOthers,
                    regionPlace = d.ratingRegion?.studentPlace,
                    regionBetterThan = d.ratingRegion?.diagnosticPercentLowerOthers,
                    firstPlacePercent = primaryScope?.firstPlaceResult
                )
            }
        }.filter { it.subject.isNotBlank() && (it.id > 0L || it.percent > 0.0 || it.resultMark > 0) }
        if (diags.isNotEmpty()) {
            _portfolioDiagnostics.value = diags
            sessionManager.cachedPortfolioDiagnostics = diags
        }
    }

    suspend fun refreshPortfolio() = withContext(Dispatchers.IO) {
        val rawToken = sessionManager.authToken
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        if (!rawToken.isNullOrBlank() && profileId > 0L) {
            val bearer = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
            fetchPortfolioInternal(bearer, profileId, _studentProfile.value.contingentGuid)
        }
    }

    suspend fun fetchPortfolioItemDetail(entityType: String, id: Long): PortfolioItemDetailDTO? = withContext(Dispatchers.IO) {
        val rawToken = sessionManager.authToken ?: return@withContext null
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        if (profileId <= 0L) return@withContext null
        val bearer = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
        try {
            val resp = MeshNetworkClient.portfolioApi.getPortfolioItemDetails(
                token = bearer,
                profileId = profileId,
                entityType = entityType.ifBlank { "study" },
                id = id
            )
            if (resp.isSuccessful) resp.body()?.data else null
        } catch (_: Exception) {
            null
        }
    }

    // ======================== Расширенные региональные / СПО / МЭШ / ЕПГУ API ========================

    suspend fun fetchCollegeStudentCard(forceRefresh: Boolean = true): StudentCardDTO? = withContext(Dispatchers.IO) {
        if (!RegionRegistry.currentRegion.isCollege) return@withContext null
        val token = sessionManager.authToken ?: return@withContext null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val studentId = sessionManager.studentId.takeIf { it > 0L } ?: return@withContext null
        if (!forceRefresh && _collegeStudentCard.value != null) {
            return@withContext _collegeStudentCard.value
        }
        _isCollegeStudentCardLoading.value = true
        _collegeStudentCardError.value = null
        try {
            val resp = MeshNetworkClient.familyMobileApi.getStudentCard(
                token = bearer,
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentId = studentId
            )
            when {
                resp.isSuccessful && resp.body() != null -> {
                    val card = resp.body()!!
                    _collegeStudentCardNotFound.value = false
                    _collegeStudentCard.value = card
                    sessionManager.cachedCollegeStudentCard = card
                    card
                }
                resp.code() == 404 -> {
                    _collegeStudentCardNotFound.value = true
                    _collegeStudentCard.value = null
                    sessionManager.cachedCollegeStudentCard = null
                    null
                }
                else -> {
                    _collegeStudentCardError.value = "Ошибка загрузки билета (HTTP ${resp.code()})"
                    _collegeStudentCard.value
                }
            }
        } catch (e: Exception) {
            _collegeStudentCardError.value = e.message ?: "Сетевая ошибка"
            _collegeStudentCard.value
        } finally {
            _isCollegeStudentCardLoading.value = false
        }
    }

    suspend fun createCollegeStudentCardQr(): StudentCardQrDTO? = withContext(Dispatchers.IO) {
        if (!RegionRegistry.currentRegion.isCollege) return@withContext null
        val token = sessionManager.authToken ?: return@withContext null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val studentId = sessionManager.studentId.takeIf { it > 0L } ?: return@withContext null
        try {
            val resp = MeshNetworkClient.familyMobileApi.createStudentCardQr(
                token = bearer,
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentId = studentId
            )
            if (resp.isSuccessful && resp.body() != null) {
                val qr = resp.body()!!
                _collegeStudentCardQr.value = qr
                sessionManager.cachedCollegeStudentCardQr = qr
                qr
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchCollegeAttestation(
        cacheKey: String,
        attestationForms: List<String>,
        academicYearId: Int? = null,
        isCurrentYear: Boolean? = null,
        forceRefresh: Boolean = true
    ): AttestationResponseDTO? = withContext(Dispatchers.IO) {
        if (!RegionRegistry.currentRegion.isCollege) return@withContext null
        val token = sessionManager.authToken ?: return@withContext null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val studentId = sessionManager.studentId.takeIf { it > 0L } ?: return@withContext null
        val existing = _collegeAttestations.value[cacheKey]
        if (!forceRefresh && existing != null) {
            return@withContext existing
        }
        _isCollegeAttestationLoading.value = true
        _collegeAttestationError.value = null
        try {
            val resp = MeshNetworkClient.familyMobileApi.getAttestation(
                token = bearer,
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentId = studentId,
                attestationForms = attestationForms,
                academicYearId = academicYearId,
                isCurrentYear = isCurrentYear
            )
            if (resp.isSuccessful && resp.body() != null) {
                val body = resp.body()!!
                val updated = _collegeAttestations.value.toMutableMap().apply {
                    put(cacheKey, body)
                }
                _collegeAttestations.value = updated
                sessionManager.cachedCollegeAttestations = updated
                body
            } else {
                _collegeAttestationError.value = "Ошибка загрузки зачетной книжки (HTTP ${resp.code()})"
                existing
            }
        } catch (e: Exception) {
            _collegeAttestationError.value = e.message ?: "Сетевая ошибка"
            existing
        } finally {
            _isCollegeAttestationLoading.value = false
        }
    }

    suspend fun downloadCollegeAttestationPdf(): Result<Pair<String, ByteArray>> = withContext(Dispatchers.IO) {
        if (!RegionRegistry.currentRegion.isCollege) {
            return@withContext Result.failure(IllegalStateException("Доступно только для колледжа"))
        }
        val token = sessionManager.authToken
            ?: return@withContext Result.failure(IllegalStateException("Требуется авторизация"))
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val studentId = sessionManager.studentId.takeIf { it > 0L }
            ?: return@withContext Result.failure(IllegalStateException("Не определен ID студента"))
        val personGuid = _studentProfile.value.contingentGuid.ifBlank {
            ru.mesh.expressive.data.local.TokenUtils.extractPersonGuid(token).orEmpty()
        }
        if (personGuid.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Не определен GUID студента"))
        }
        val schoolId = (_studentProfile.value.schoolId.takeIf { it > 0L }
            ?: _studentProfile.value.globalSchoolId.takeIf { it > 0L })
            ?: return@withContext Result.failure(IllegalStateException("Не определен ID колледжа"))
        try {
            val resp = MeshNetworkClient.familyMobileApi.getAttestationFile(
                token = bearer,
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentId = studentId,
                personId = personGuid,
                schoolId = schoolId
            )
            if (!resp.isSuccessful) {
                return@withContext Result.failure(IllegalStateException("Ошибка выгрузки PDF (HTTP ${resp.code()})"))
            }
            val bytes = resp.body()
                ?: return@withContext Result.failure(IllegalStateException("Пустой ответ от сервера"))
            val gbNum = _studentProfile.value.gradeBookNumber.takeIf { it.isNotBlank() }?.let { "_$it" }.orEmpty()
            val fileName = "Зачетная_книжка${gbNum}.pdf"
            Result.success(fileName to bytes)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchLessonCompilations(
        lessonId: Long,
        date: String? = null
    ): ru.mesh.expressive.data.remote.CompilationsResponseDTO? = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken ?: return@withContext null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val region = RegionRegistry.currentRegion
        runCatching {
            val resp = if (region.isCollege) {
                MeshNetworkClient.materialsApi.getProfeducationCompilations(
                    token = bearer,
                    subsystem = region.mesSubsystem,
                    lessonId = lessonId,
                    studentProfileId = profileId,
                    date = date
                )
            } else {
                MeshNetworkClient.materialsApi.getCompilations(
                    token = bearer,
                    subsystem = region.mesSubsystem,
                    lessonId = lessonId,
                    studentProfileId = profileId,
                    date = date
                )
            }
            if (resp.isSuccessful) resp.body() else null
        }.getOrNull()
    }

    suspend fun fetchAdditionalEducationGroups(): JsonElement? = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken ?: return@withContext null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val studentId = sessionManager.studentId.takeIf { it > 0L } ?: return@withContext null
        runCatching {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.additionalServicesApi
                .getAdditionalEducationGroups(bearer, profileId, RegionRegistry.currentRegion.mesSubsystem, studentId.toString())
            if (resp.isSuccessful) resp.body() else null
        }.getOrNull()
    }

    suspend fun fetchIssuedBooks(): JsonElement? = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken ?: return@withContext null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val guid = _studentProfile.value.contingentGuid.takeIf { it.isNotBlank() } ?: return@withContext null
        runCatching {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.additionalServicesApi
                .getIssuedBooks(bearer, RegionRegistry.currentRegion.mesSubsystem, guid)
            if (resp.isSuccessful) resp.body() else null
        }.getOrNull()
    }

    suspend fun fetchCertificates(limit: Int = 20, offset: Int = 0): JsonElement? = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken ?: return@withContext null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val guid = _studentProfile.value.contingentGuid.takeIf { it.isNotBlank() } ?: return@withContext null
        runCatching {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.additionalServicesApi
                .getCertificates(bearer, guid, limit, offset)
            if (resp.isSuccessful) resp.body() else null
        }.getOrNull()
    }

    suspend fun fetchMessagesFeed(page: Int = 1, npp: Int = 20): JsonElement? = withContext(Dispatchers.IO) {
        val token = sessionManager.authToken ?: return@withContext null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        runCatching {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.messagesAndKnowledgeApi
                .getMessagesFeed(bearer, RegionRegistry.currentRegion.mesSubsystem, page, npp)
            if (resp.isSuccessful) resp.body() else null
        }.getOrNull()
    }

    suspend fun fetchEpguRegions(): List<ru.mesh.expressive.data.remote.EpguRegionModelDto> = withContext(Dispatchers.IO) {
        val resp = runCatching { executeGosuslugiWithRefresh { gosuslugiApi.getRegions() } }.getOrNull()
        val list = resp?.body().orEmpty()
        if (list.isNotEmpty()) _epguRegions.value = list
        list
    }

    suspend fun fetchEpguChecklists(): List<ru.mesh.expressive.data.remote.EpguChecklistDto> = withContext(Dispatchers.IO) {
        val sid = sessionManager.epguStudentId?.takeIf { it.isNotBlank() } ?: return@withContext emptyList()
        runCatching {
            val resp = executeGosuslugiWithRefresh { gosuslugiApi.getChecklists(sid) }
            if (resp.isSuccessful) resp.body().orEmpty() else emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun toggleEpguChecklistTask(
        intervalId: String,
        checklistId: String,
        taskId: String?,
        completed: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val sid = sessionManager.epguStudentId?.takeIf { it.isNotBlank() } ?: return@withContext false
        runCatching {
            executeGosuslugiWithRefresh {
                gosuslugiApi.checkChecklistTask(
                    ru.mesh.expressive.data.remote.EpguChecklistCheckRequest(
                        studentId = sid,
                        intervalId = intervalId,
                        checklistId = checklistId,
                        taskId = taskId,
                        completed = completed
                    )
                )
            }.isSuccessful
        }.getOrDefault(false)
    }

    suspend fun sendEpguFeedback(text: String): Boolean = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext false
        runCatching {
            executeGosuslugiWithRefresh {
                gosuslugiApi.sendFeedback(ru.mesh.expressive.data.remote.EpguFeedbackRequest(text = text))
            }.isSuccessful
        }.getOrDefault(false)
    }

    fun selectSoftSkillsTeacher(staffId: Long?) {
        _softSkillsState.value = _softSkillsState.value.copy(selectedStaffId = staffId)
    }

    fun clearSoftSkillsActionMessage() {
        _softSkillsState.value = _softSkillsState.value.copy(actionMessage = null)
    }

    suspend fun fetchSoftSkills(
        requestedAcademicYearId: Long? = null,
        requestedPeriodId: Long? = null
    ) = withContext(Dispatchers.IO) {
        if (!sessionManager.isLoggedIn) {
            _softSkillsState.value = SoftSkillsDataMapper.buildDemoState()
            return@withContext
        }
        if (ru.mesh.expressive.data.remote.RegionRegistry.currentRegion.isGosuslugiProvider) {
            _softSkillsState.value = _softSkillsState.value.copy(
                isLoading = false,
                error = "Раздел недоступен для провайдера Госуслуги Моя школа"
            )
            return@withContext
        }
        val rawToken = sessionManager.authToken?.trim().orEmpty()
        if (rawToken.isBlank()) return@withContext
        val cleanToken = if (rawToken.startsWith("Bearer ", ignoreCase = true)) {
            rawToken.substring(7).trim()
        } else rawToken
        val bearer = "Bearer $cleanToken"
        val profileId = sessionManager.profileId.toLongOrNull() ?: _studentProfile.value.profileId

        val cachedProf = sessionManager.cachedProfile
        val personGuid = _studentProfile.value.contingentGuid.ifBlank { cachedProf?.contingentGuid.orEmpty() }.trim()
        var orgId = _studentProfile.value.globalSchoolId.takeIf { it > 0L }
            ?: cachedProf?.globalSchoolId?.takeIf { it > 0L }
            ?: 0L
        val classLevel = _studentProfile.value.classLevelId.takeIf { it > 0 }
            ?: cachedProf?.classLevelId?.takeIf { it > 0 }
            ?: Regex("^\\d+").find(_studentProfile.value.className.ifBlank { cachedProf?.className.orEmpty() }.trim())
                ?.value?.toIntOrNull()

        if (personGuid.isBlank()) {
            _softSkillsState.value = _softSkillsState.value.copy(
                isLoading = false,
                error = "Идентификатор ученика (contingentGuid) ещё не загружен"
            )
            return@withContext
        }

        val prev = _softSkillsState.value
        _softSkillsState.value = prev.copy(
            isLoading = true,
            error = null,
            studentPersonId = personGuid,
            organizationId = orgId,
            parallel = classLevel
        )

        try {
            // 1. Учебные годы (для заголовка aid и переключателя годов)
            var academicYears = prev.academicYears
            if (academicYears.isEmpty() || requestedAcademicYearId == null) {
                val ayResp = runCatching {
                    MeshExtendedNetworkClient.ejCoreExtendedApi.getAcademicYears(
                        token = bearer,
                        profileId = profileId
                    )
                }.getOrNull()
                if (ayResp != null && ayResp.isSuccessful) {
                    val parsed = SoftSkillsDataMapper.parseAcademicYears(ayResp.body())
                    if (parsed.isNotEmpty()) academicYears = parsed
                }
            }

            val today = KmpDateHelpers.today()
            val selectedAyId = SoftSkillsPeriods.selectAcademicYearId(
                years = academicYears,
                requestedId = requestedAcademicYearId,
                previousId = prev.selectedAcademicYearId,
                today = today
            )

            // 2. Периоды SoftSkills: кэш обновляем только при смене периода
            val cachedPeriods = sessionManager.cachedSoftSkillsPeriods
                ?.takeIf { it.studentPersonId == personGuid }
                ?.takeIf { selectedAyId == null || it.academicYearId == null || it.academicYearId == selectedAyId }

            var periodsStudentId: String? = personGuid
            var resolvedAyId: Long? = selectedAyId
            var resolvedAyName: String = academicYears.firstOrNull { it.id == selectedAyId }?.name.orEmpty()
            var periods: List<SoftSkillsPeriod> = emptyList()

            val freshCache = cachedPeriods?.takeIf { SoftSkillsPeriods.isCacheFresh(it.periods, today) }
            if (freshCache != null) {
                periods = freshCache.periods
                resolvedAyId = freshCache.academicYearId ?: selectedAyId
                resolvedAyName = freshCache.academicYearName.ifBlank {
                    academicYears.firstOrNull { it.id == resolvedAyId }?.name.orEmpty()
                }
                periodsStudentId = freshCache.studentPersonId
            } else {
                val periodsResp = runCatching {
                    MeshNetworkClient.softSkillsApi.getPeriods(
                        token = bearer,
                        profileId = profileId,
                        aid = selectedAyId,
                        studentPersonId = personGuid
                    )
                }.getOrNull()

                if (periodsResp == null || !periodsResp.isSuccessful) {
                    if (cachedPeriods != null) {
                        periods = cachedPeriods.periods
                        resolvedAyId = cachedPeriods.academicYearId ?: selectedAyId
                        resolvedAyName = cachedPeriods.academicYearName.ifBlank {
                            academicYears.firstOrNull { it.id == resolvedAyId }?.name.orEmpty()
                        }
                        periodsStudentId = cachedPeriods.studentPersonId
                    } else {
                        val code = periodsResp?.code()
                        if (code == 401) notifyUnauthorized()
                        val errBody = runCatching { periodsResp?.errorBodyString()?.take(180) }.getOrNull()
                        _softSkillsState.value = _softSkillsState.value.copy(
                            isLoading = false,
                            academicYears = academicYears,
                            selectedAcademicYearId = selectedAyId,
                            error = "Не удалось загрузить периоды SoftSkills (HTTP ${code ?: "network"}${if (!errBody.isNullOrBlank()) ": $errBody" else ""})"
                        )
                        return@withContext
                    }
                } else {
                    val periodsDto = periodsResp.body()
                    resolvedAyId = periodsDto?.academicYearId ?: selectedAyId
                    resolvedAyName = periodsDto?.academicYearName
                        ?: academicYears.firstOrNull { it.id == resolvedAyId }?.name
                        ?: ""
                    periodsStudentId = periodsDto?.studentPersonId ?: personGuid
                    periods = periodsDto?.periods.orEmpty().map { p ->
                        SoftSkillsPeriod(
                            periodId = p.periodId,
                            periodName = p.periodName?.takeIf { it.isNotBlank() } ?: "Период #${p.periodId}",
                            existTeacherAnswer = p.existTeacherAnswer,
                            existStudentAnswer = p.existStudentAnswer,
                            isCurrent = p.isCurrent,
                            beginDate = p.beginDate.orEmpty(),
                            endDate = p.endDate.orEmpty()
                        )
                    }
                    if (periods.isNotEmpty()) {
                        sessionManager.cachedSoftSkillsPeriods = SoftSkillsPeriodsCache(
                            studentPersonId = periodsStudentId ?: personGuid,
                            academicYearId = resolvedAyId,
                            academicYearName = resolvedAyName,
                            periods = periods
                        )
                    }
                }
            }

            val targetPeriodId = requestedPeriodId?.takeIf { id -> periods.any { it.periodId == id } }
                ?: prev.selectedPeriodId?.takeIf { id -> periods.any { it.periodId == id } }
                ?: SoftSkillsPeriods.defaultPeriodId(periods, today)

            // 3. Параллельно: учителя + шаблон вопросов + анкета ученика
            coroutineScope {
                val teachersDeferred = async {
                    if (targetPeriodId == null) null
                    else runCatching {
                        MeshNetworkClient.softSkillsApi.getTeacherSubjectsForStudent(
                            token = bearer,
                            profileId = profileId,
                            aid = resolvedAyId,
                            studentPersonId = personGuid,
                            periodId = targetPeriodId
                        )
                    }.getOrNull()
                }
                val qaDeferred = async {
                    val primary = runCatching {
                        MeshNetworkClient.softSkillsApi.getQuestionsAnswers(
                            token = bearer,
                            profileId = profileId,
                            aid = resolvedAyId,
                            parallel = null
                        )
                    }.getOrNull()
                    if (primary != null && primary.isSuccessful && primary.body()?.questionGroups?.isNotEmpty() == true) {
                        primary
                    } else if (classLevel != null) {
                        runCatching {
                            MeshNetworkClient.softSkillsApi.getQuestionsAnswers(
                                token = bearer,
                                profileId = profileId,
                                aid = resolvedAyId,
                                parallel = classLevel
                            )
                        }.getOrNull() ?: primary
                    } else {
                        primary
                    }
                }
                val studentDeferred = async {
                    if (targetPeriodId == null || orgId <= 0L) null
                    else runCatching {
                        MeshNetworkClient.softSkillsApi.getStudentSurvey(
                            token = bearer,
                            profileId = profileId,
                            aid = resolvedAyId,
                            studentPersonId = personGuid,
                            organizationId = orgId,
                            periodId = targetPeriodId
                        )
                    }.getOrNull()
                }

                val teachersDto = teachersDeferred.await()?.takeIf { it.isSuccessful }?.body()
                val qaDto = qaDeferred.await()?.takeIf { it.isSuccessful }?.body()
                var studentDto = studentDeferred.await()?.takeIf { it.isSuccessful }?.body()

                val rawTeachers = teachersDto?.teachers.orEmpty()
                if (orgId <= 0L) {
                    orgId = rawTeachers.firstOrNull { it.organizationId > 0L }?.organizationId ?: 0L
                    if (orgId > 0L && targetPeriodId != null && studentDto == null) {
                        studentDto = runCatching {
                            MeshNetworkClient.softSkillsApi.getStudentSurvey(
                                token = bearer,
                                profileId = profileId,
                                aid = resolvedAyId,
                                studentPersonId = personGuid,
                                organizationId = orgId,
                                periodId = targetPeriodId
                            )
                        }.getOrNull()?.takeIf { it.isSuccessful }?.body()
                    }
                }

                // 4. Загружаем анкету КАЖДОГО учителя параллельно
                val teacherInfos = if (targetPeriodId != null && rawTeachers.isNotEmpty()) {
                    rawTeachers.map { t ->
                        async {
                            val effectiveOrgId = t.organizationId.takeIf { it > 0L } ?: orgId
                            val surveyResp = if (effectiveOrgId > 0L) {
                                runCatching {
                                    MeshNetworkClient.softSkillsApi.getTeacherSurvey(
                                        token = bearer,
                                        profileId = profileId,
                                        aid = resolvedAyId,
                                        studentPersonId = personGuid,
                                        staffId = t.staffId,
                                        organizationId = effectiveOrgId,
                                        periodId = targetPeriodId
                                    )
                                }.getOrNull()
                            } else null

                            val body = surveyResp?.takeIf { it.isSuccessful }?.body()
                            val results = body?.teacherResults.orEmpty()
                            val allQ = results.flatMap { it.questions.orEmpty() }
                            val gradedQ = allQ.filter { SoftSkillsDataMapper.isGraded(it) }
                            val avgWeight = gradedQ
                                .takeIf { it.isNotEmpty() }
                                ?.map { it.answerWeight }
                                ?.average()
                            val err = if (surveyResp != null && !surveyResp.isSuccessful) {
                                "HTTP ${surveyResp.code()}"
                            } else null

                            SoftSkillsTeacherInfo(
                                staffId = t.staffId,
                                organizationId = effectiveOrgId,
                                teacherFio = t.teacherFio?.takeIf { it.isNotBlank() } ?: "Учитель #${t.staffId}",
                                subjects = t.subjects.orEmpty().map { s ->
                                    SoftSkillsSubject(
                                        subjectId = s.subjectId,
                                        subjectName = s.subjectName.orEmpty()
                                    )
                                },
                                surveyId = body?.surveyId,
                                results = results,
                                averageWeight = avgWeight,
                                answeredCount = gradedQ.size,
                                error = err
                            )
                        }
                    }.awaitAll()
                } else emptyList()

                val selectedStaff = prev.selectedStaffId?.takeIf { id -> teacherInfos.any { it.staffId == id } }
                val mergedGroups = SoftSkillsDataMapper.buildGroups(
                    template = qaDto,
                    studentSurvey = studentDto,
                    teachers = teacherInfos
                )

                _softSkillsState.value = _softSkillsState.value.copy(
                    isLoading = false,
                    error = null,
                    studentPersonId = periodsStudentId ?: personGuid,
                    organizationId = studentDto?.organizationId ?: orgId,
                    parallel = classLevel,
                    academicYears = academicYears,
                    selectedAcademicYearId = resolvedAyId,
                    academicYearName = resolvedAyName,
                    periods = periods,
                    selectedPeriodId = targetPeriodId,
                    teachers = teacherInfos,
                    selectedStaffId = selectedStaff,
                    studentSurveyId = studentDto?.surveyId,
                    studentSurveyOrgId = studentDto?.organizationId,
                    groups = mergedGroups,
                    questionTemplateGroups = qaDto?.questionGroups.orEmpty(),
                    answerOptions = qaDto?.answers.orEmpty(),
                    totalQuestionsCount = qaDto?.totalQuestionsCount ?: mergedGroups.sumOf { it.questions.size }
                )
            }
        } catch (e: Exception) {
            _softSkillsState.value = _softSkillsState.value.copy(
                isLoading = false,
                error = e.message ?: e::class.simpleName
            )
        }
    }

    suspend fun saveSoftSkillsSurvey(answers: Map<Long, Long>): Boolean = withContext(Dispatchers.IO) {
        val state = _softSkillsState.value
        val periodId = state.selectedPeriodId ?: return@withContext false
        if (!sessionManager.isLoggedIn) {
            _softSkillsState.value = state.copy(actionMessage = "Демо-режим: отправка анкеты недоступна")
            return@withContext false
        }
        val rawToken = sessionManager.authToken?.trim().orEmpty()
        if (rawToken.isBlank()) return@withContext false
        val cleanToken = if (rawToken.startsWith("Bearer ", ignoreCase = true)) rawToken.substring(7).trim() else rawToken
        val bearer = "Bearer $cleanToken"
        val profileId = sessionManager.profileId.toLongOrNull() ?: _studentProfile.value.profileId
        val personGuid = state.studentPersonId.ifBlank {
            _studentProfile.value.contingentGuid.ifBlank { sessionManager.cachedProfile?.contingentGuid.orEmpty() }
        }.trim()

        if (personGuid.isBlank()) {
            _softSkillsState.value = state.copy(actionMessage = "Ошибка: не найден student_person_id")
            return@withContext false
        }

        // Официальный клиент в режиме редактирования шлет только изменённые ответы (getAnswersDiff)
        val existingAnswersMap = state.groups
            .flatMap { it.questions }
            .mapNotNull { q -> q.studentAnswerId?.let { ansId -> q.questionId to ansId } }
            .toMap()
        val isEdit = state.studentSurveyId != null && existingAnswersMap.isNotEmpty()
        val answersToSend = if (isEdit) {
            answers.filter { (qId, ansId) -> existingAnswersMap[qId] != ansId }
        } else {
            answers
        }

        if (answersToSend.isEmpty()) {
            _softSkillsState.value = state.copy(actionMessage = "Изменений в ответах нет")
            return@withContext true
        }

        _softSkillsState.value = state.copy(isSaving = true, actionMessage = null)
        return@withContext try {
            val payload = SoftSkillsSaveSurveyRequestDTO(
                studentPersonId = personGuid,
                periodId = periodId,
                answers = answersToSend.entries.map { (qId, aId) ->
                    SoftSkillsAnswerInputDTO(questionId = qId, answerId = aId)
                }
            )
            val resp = MeshNetworkClient.softSkillsApi.saveSurvey(
                token = bearer,
                profileId = profileId,
                aid = state.selectedAcademicYearId,
                body = payload
            )
            if (resp.isSuccessful) {
                val rawBody = resp.body().orEmpty()
                val parsedSurveyId = runCatching {
                    if (rawBody.isNotBlank()) {
                        meshJson.decodeFromString<SoftSkillsSaveSurveyResponseDTO>(rawBody).surveyId
                    } else null
                }.getOrNull()
                fetchSoftSkills(state.selectedAcademicYearId, periodId)
                _softSkillsState.value = _softSkillsState.value.copy(
                    isSaving = false,
                    actionMessage = "Самооценка сохранена${parsedSurveyId?.let { " (survey_id=$it)" } ?: ""}"
                )
                true
            } else {
                val err = runCatching { resp.errorBodyString()?.take(240) }.getOrNull()
                _softSkillsState.value = _softSkillsState.value.copy(
                    isSaving = false,
                    actionMessage = "Ошибка сохранения HTTP ${resp.code()}${if (!err.isNullOrBlank()) ": $err" else ""}"
                )
                false
            }
        } catch (e: Exception) {
            _softSkillsState.value = _softSkillsState.value.copy(
                isSaving = false,
                actionMessage = "Ошибка: ${e.message ?: e::class.simpleName}"
            )
            false
        }
    }

    suspend fun deleteSoftSkillsSurvey(): Boolean = withContext(Dispatchers.IO) {
        val state = _softSkillsState.value
        val surveyId = state.studentSurveyId ?: return@withContext false
        if (!sessionManager.isLoggedIn) {
            _softSkillsState.value = state.copy(actionMessage = "Демо-режим: удаление недоступно")
            return@withContext false
        }
        val rawToken = sessionManager.authToken?.trim().orEmpty()
        if (rawToken.isBlank()) return@withContext false
        val cleanToken = if (rawToken.startsWith("Bearer ", ignoreCase = true)) rawToken.substring(7).trim() else rawToken
        val bearer = "Bearer $cleanToken"
        val profileId = sessionManager.profileId.toLongOrNull() ?: _studentProfile.value.profileId

        _softSkillsState.value = state.copy(isSaving = true, actionMessage = null)
        return@withContext try {
            val resp = MeshNetworkClient.softSkillsApi.deleteSurvey(
                token = bearer,
                profileId = profileId,
                aid = state.selectedAcademicYearId,
                surveyId = surveyId
            )
            if (resp.isSuccessful) {
                fetchSoftSkills(state.selectedAcademicYearId, state.selectedPeriodId)
                _softSkillsState.value = _softSkillsState.value.copy(
                    isSaving = false,
                    actionMessage = "Самооценка удалена"
                )
                true
            } else {
                _softSkillsState.value = _softSkillsState.value.copy(
                    isSaving = false,
                    actionMessage = "Ошибка удаления (HTTP ${resp.code()})"
                )
                false
            }
        } catch (e: Exception) {
            _softSkillsState.value = _softSkillsState.value.copy(
                isSaving = false,
                actionMessage = "Ошибка: ${e.message ?: e::class.simpleName}"
            )
            false
        }
    }

    // ======================== Электронная тетрадь ========================

    private data class WorkbookRequestContext(
        val bearer: String,
        val personId: String,
        val subsystem: String,
        val roleId: String,
        val isCollege: Boolean
    )

    private fun resolveWorkbookContext(): WorkbookRequestContext? {
        val token = sessionManager.authToken?.takeIf { it.isNotBlank() } ?: return null
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val personId = _studentProfile.value.contingentGuid
            .ifBlank { sessionManager.cachedProfile?.contingentGuid.orEmpty() }
            .trim()
        if (personId.isBlank()) return null
        val region = RegionRegistry.currentRegion
        val roleId = if (region.isCollege) {
            RegionRegistry.collegeRoleId
        } else {
            if (RegionRegistry.collegeRoleId == "2") "2" else "1"
        }
        return WorkbookRequestContext(
            bearer = bearer,
            personId = personId,
            subsystem = region.mesSubsystem,
            roleId = roleId,
            isCollege = region.isCollege
        )
    }

    suspend fun fetchWorkbookOverview(forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        if (RegionRegistry.currentRegion.isGosuslugiProvider) {
            _workbookState.value = WorkbookUiState(isUnsupportedRegion = true)
            return@withContext
        }
        val current = _workbookState.value
        if (!forceRefresh && current.subjects.isNotEmpty() && current.periods.isNotEmpty()) {
            refreshActiveWorkbookLessons()
            return@withContext
        }
        val ctx = resolveWorkbookContext()
        if (ctx == null) {
            _workbookState.value = current.copy(
                isLoading = false,
                error = "Профиль или токен авторизации не найден"
            )
            return@withContext
        }

        _workbookState.value = current.copy(
            isLoading = true,
            isUnsupportedRegion = false,
            error = null
        )

        try {
            val api = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.workbookApi
            coroutineScope {
                val periodsDeferred = async {
                    runCatching { api.getPeriods(ctx.bearer, ctx.subsystem, ctx.roleId) }.getOrNull()
                }
                val subjectsDeferred = async {
                    runCatching {
                        if (ctx.isCollege) {
                            api.getSubjectsCollege(ctx.bearer, ctx.subsystem, ctx.roleId, ctx.personId)
                        } else {
                            api.getSubjects(ctx.bearer, ctx.subsystem, ctx.roleId, ctx.personId)
                        }
                    }.getOrNull()
                }
                val latestDeferred = async {
                    runCatching { api.getLatestWorks(ctx.bearer, ctx.subsystem, ctx.roleId, ctx.personId) }.getOrNull()
                }

                val periodsResp = periodsDeferred.await()
                val subjectsResp = subjectsDeferred.await()
                val latestResp = latestDeferred.await()

                val periods = if (periodsResp?.isSuccessful == true) {
                    WorkbookDataMapper.mapPeriods(periodsResp.body())
                } else {
                    current.periods
                }
                val subjects = if (subjectsResp?.isSuccessful == true) {
                    WorkbookDataMapper.mapSubjects(subjectsResp.body())
                } else {
                    current.subjects
                }
                val latest = if (latestResp?.isSuccessful == true) {
                    WorkbookDataMapper.mapLatestWorks(latestResp.body())
                } else {
                    current.latestWorks
                }

                val allFailed = periodsResp?.isSuccessful != true &&
                    subjectsResp?.isSuccessful != true &&
                    latestResp?.isSuccessful != true
                val firstCode = periodsResp?.code() ?: subjectsResp?.code() ?: latestResp?.code()

                _workbookState.value = _workbookState.value.copy(
                    isLoading = false,
                    periods = periods,
                    subjects = subjects,
                    latestWorks = latest,
                    error = if (allFailed) "Не удалось загрузить электронную тетрадь (HTTP ${firstCode ?: "network"})" else null
                )
            }
            refreshActiveWorkbookLessons()
        } catch (e: Exception) {
            _workbookState.value = _workbookState.value.copy(
                isLoading = false,
                error = "Ошибка загрузки электронной тетради: ${e.message ?: e::class.simpleName}"
            )
        }
    }

    suspend fun fetchWorkbookSubjectWorks(
        subjectId: Long,
        startDate: String,
        endDate: String
    ): List<WorkbookSubjectWorkItem> = withContext(Dispatchers.IO) {
        if (RegionRegistry.currentRegion.isGosuslugiProvider) return@withContext emptyList()
        val ctx = resolveWorkbookContext() ?: run {
            _workbookState.value = _workbookState.value.copy(
                isLoadingWorks = false,
                error = "Профиль или токен авторизации не найден"
            )
            return@withContext emptyList()
        }

        _workbookState.value = _workbookState.value.copy(isLoadingWorks = true, error = null)
        try {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.workbookApi.getSubjectWorks(
                token = ctx.bearer,
                subsystem = ctx.subsystem,
                roleId = ctx.roleId,
                subjectId = subjectId,
                personId = ctx.personId,
                startDate = startDate,
                endDate = endDate
            )
            if (resp.isSuccessful) {
                val mapped = WorkbookDataMapper.mapSubjectWorks(resp.body())
                _workbookState.value = _workbookState.value.copy(
                    isLoadingWorks = false,
                    subjectWorks = mapped
                )
                mapped
            } else {
                _workbookState.value = _workbookState.value.copy(
                    isLoadingWorks = false,
                    subjectWorks = emptyList(),
                    error = "Не удалось загрузить работы (HTTP ${resp.code()})"
                )
                emptyList()
            }
        } catch (e: Exception) {
            _workbookState.value = _workbookState.value.copy(
                isLoadingWorks = false,
                error = "Ошибка загрузки работ: ${e.message ?: e::class.simpleName}"
            )
            emptyList()
        }
    }

    suspend fun fetchWorkbookWorkDetail(
        lessonScheduleItemId: Long,
        workType: WorkbookWorkType
    ): WorkbookWorkDetail? = withContext(Dispatchers.IO) {
        if (RegionRegistry.currentRegion.isGosuslugiProvider) return@withContext null
        val ctx = resolveWorkbookContext() ?: run {
            _workbookState.value = _workbookState.value.copy(
                isLoadingDetail = false,
                error = "Профиль или токен авторизации не найден"
            )
            return@withContext null
        }

        _workbookState.value = _workbookState.value.copy(
            isLoadingDetail = true,
            isWorkNotFound = false,
            error = null
        )
        try {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.workbookApi.getWorkDetail(
                token = ctx.bearer,
                subsystem = ctx.subsystem,
                roleId = ctx.roleId,
                personId = ctx.personId,
                workType = workType.apiValue,
                lessonScheduleItemId = lessonScheduleItemId
            )
            when {
                resp.isSuccessful && resp.body() != null -> {
                    val detail = WorkbookDataMapper.mapWorkDetail(resp.body()!!)
                    _workbookState.value = _workbookState.value.copy(
                        isLoadingDetail = false,
                        selectedWorkDetail = detail,
                        isWorkNotFound = false
                    )
                    detail
                }
                resp.code() == 404 -> {
                    _workbookState.value = _workbookState.value.copy(
                        isLoadingDetail = false,
                        selectedWorkDetail = null,
                        isWorkNotFound = true
                    )
                    null
                }
                else -> {
                    _workbookState.value = _workbookState.value.copy(
                        isLoadingDetail = false,
                        error = "Не удалось загрузить работу (HTTP ${resp.code()})"
                    )
                    null
                }
            }
        } catch (e: Exception) {
            _workbookState.value = _workbookState.value.copy(
                isLoadingDetail = false,
                error = "Ошибка загрузки работы: ${e.message ?: e::class.simpleName}"
            )
            null
        }
    }

    fun clearWorkbookDetail() {
        _workbookState.value = _workbookState.value.copy(
            selectedWorkDetail = null,
            isWorkNotFound = false,
            error = null
        )
    }

    fun clearWorkbookUploadError() {
        _workbookState.value = _workbookState.value.copy(uploadError = null)
    }

    fun reportWorkbookUploadError(message: String) {
        _workbookState.value = _workbookState.value.copy(uploadError = message)
    }

    suspend fun refreshActiveWorkbookLessons(nowMs: Long = KmpDateHelpers.nowEpochMillis()) = withContext(Dispatchers.IO) {
        if (RegionRegistry.currentRegion.isGosuslugiProvider) return@withContext
        val todayStr = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
        val todayLessons = _weekSchedule.value[todayStr]
            ?.takeIf { it.isNotEmpty() }
            ?: _scheduleToday.value
        val candidateLessons = WorkbookTimeUtils.selectActiveLessons(todayLessons, nowMs)
        if (candidateLessons.isEmpty()) {
            _workbookState.value = _workbookState.value.copy(
                isLoadingActiveLessons = false,
                activeLessons = emptyList()
            )
            return@withContext
        }

        _workbookState.value = _workbookState.value.copy(isLoadingActiveLessons = true)
        val existingById = _workbookState.value.activeLessons.associateBy { it.lessonScheduleItemId }
        val enriched = coroutineScope {
            candidateLessons.map { base ->
                async {
                    val details = runCatching { fetchLessonDetails(base.lessonScheduleItemId) }.getOrNull()
                    val sw = details?.studentWork
                    val prev = existingById[base.lessonScheduleItemId]
                    val beginMs = details?.beginUtcMs ?: base.beginMs
                    val endMs = details?.endUtcMs ?: base.endMs
                    base.copy(
                        beginMs = beginMs,
                        endMs = endMs,
                        deadlineMs = endMs + WorkbookTimeUtils.ACTIVE_EDIT_AFTER_LESSON_END_MS,
                        room = details?.room?.takeIf { it.isNotBlank() } ?: base.room,
                        teacherName = details?.teacherName?.takeIf { it.isNotBlank() } ?: base.teacherName,
                        studentWorkId = sw?.studentWorkId?.takeIf { it > 0L } ?: prev?.studentWorkId,
                        variant = sw?.variant ?: prev?.variant,
                        files = sw?.files ?: prev?.files.orEmpty()
                    )
                }
            }.map { it.await() }
        }.filter { nowMs >= it.beginMs && nowMs < it.deadlineMs }

        _workbookState.value = _workbookState.value.copy(
            isLoadingActiveLessons = false,
            activeLessons = enriched
        )
    }

    suspend fun uploadWorkbookPhotos(
        lessonScheduleItemId: Long,
        files: List<Triple<String, ByteArray, String>>,
        variant: Int? = null
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (files.isEmpty()) return@withContext Result.success(emptyList())
        val existingLesson = _workbookState.value.activeLessons.firstOrNull { it.lessonScheduleItemId == lessonScheduleItemId }
        val existingFiles = existingLesson?.files.orEmpty()
        val availableSlots = (WorkbookTimeUtils.MAX_IMAGES_AMOUNT - existingFiles.size).coerceAtLeast(0)
        if (availableSlots == 0) {
            val err = "Можно прикрепить не более ${WorkbookTimeUtils.MAX_IMAGES_AMOUNT} файлов"
            _workbookState.value = _workbookState.value.copy(uploadError = err)
            return@withContext Result.failure(IllegalStateException(err))
        }
        val effectiveVariant = variant ?: existingLesson?.variant
        var nextOrder = (existingFiles.maxOfOrNull { it.ordinal } ?: 0) + 1
        existingLesson?.studentWorkId?.takeIf { it > 0L }?.let { lessonWorkIdCache[lessonScheduleItemId] = it }

        _workbookState.value = _workbookState.value.copy(
            uploadingLessonId = lessonScheduleItemId,
            uploadError = null
        )

        val uploaded = mutableListOf<String>()
        var lastError: Throwable? = null
        for ((fileName, bytes, mimeType) in files.take(availableSlots)) {
            val res = uploadStudentWorkPhoto(
                lessonScheduleItemId = lessonScheduleItemId,
                fileName = fileName,
                bytes = bytes,
                mimeType = mimeType,
                variant = effectiveVariant,
                orderNumber = nextOrder
            )
            res.onSuccess {
                uploaded.add(it)
                nextOrder += 1
            }.onFailure {
                lastError = it
            }
        }

        if (uploaded.isNotEmpty()) {
            refreshActiveWorkbookLessons()
        }
        _workbookState.value = _workbookState.value.copy(
            uploadingLessonId = null,
            uploadError = lastError?.let { it.message ?: "Ошибка загрузки файла" }
        )
        if (uploaded.isNotEmpty()) {
            Result.success(uploaded)
        } else {
            Result.failure(lastError ?: IllegalStateException("Ошибка загрузки файла"))
        }
    }

    suspend fun uploadWorkbookPhoto(
        lessonScheduleItemId: Long,
        fileName: String,
        bytes: ByteArray,
        mimeType: String = "image/jpeg",
        variant: Int? = null
    ): Result<String> {
        return uploadWorkbookPhotos(
            lessonScheduleItemId = lessonScheduleItemId,
            files = listOf(Triple(fileName, bytes, mimeType)),
            variant = variant
        ).map { it.firstOrNull() ?: fileName }
    }

    suspend fun updateWorkbookVariant(
        lessonScheduleItemId: Long,
        studentWorkId: Long?,
        variant: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val prevVariant = _workbookState.value.activeLessons
            .firstOrNull { it.lessonScheduleItemId == lessonScheduleItemId }
            ?.variant
        _workbookState.value = _workbookState.value.copy(
            activeLessons = _workbookState.value.activeLessons.map { item ->
                if (item.lessonScheduleItemId == lessonScheduleItemId) item.copy(variant = variant) else item
            },
            uploadError = null
        )
        val effectiveWorkId = studentWorkId?.takeIf { it > 0L } ?: lessonWorkIdCache[lessonScheduleItemId]
        if (effectiveWorkId == null || effectiveWorkId <= 0L) {
            return@withContext Result.success(Unit)
        }
        val token = sessionManager.authToken
            ?: return@withContext Result.failure(IllegalStateException("Не выполнена авторизация"))
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L
        val bodyJson = buildJsonObject {
            if (variant != null && variant > 0) {
                put("variant", JsonPrimitive(variant))
            } else {
                put("variant", JsonNull)
            }
        }
        return@withContext try {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.studentWorkApi.updateStudentWorkVariant(
                ejPrefix = RegionRegistry.currentRegion.ejApiPrefix,
                token = bearer,
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentWorkId = effectiveWorkId,
                body = bodyJson
            )
            if (resp.isSuccessful) {
                Result.success(Unit)
            } else {
                val err = "Не удалось обновить вариант (HTTP ${resp.code()})"
                _workbookState.value = _workbookState.value.copy(
                    activeLessons = _workbookState.value.activeLessons.map { item ->
                        if (item.lessonScheduleItemId == lessonScheduleItemId) item.copy(variant = prevVariant) else item
                    },
                    uploadError = err
                )
                Result.failure(IllegalStateException(err))
            }
        } catch (e: Exception) {
            val err = e.message ?: "Ошибка обновления варианта"
            _workbookState.value = _workbookState.value.copy(
                activeLessons = _workbookState.value.activeLessons.map { item ->
                    if (item.lessonScheduleItemId == lessonScheduleItemId) item.copy(variant = prevVariant) else item
                },
                uploadError = err
            )
            Result.failure(e)
        }
    }

    suspend fun replaceWorkbookFile(
        lessonScheduleItemId: Long,
        studentWorkId: Long,
        oldFileUuid: String,
        oldOrderNumber: Int,
        fileName: String,
        bytes: ByteArray,
        mimeType: String = "image/jpeg"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (bytes.size > WorkbookTimeUtils.MAX_FILE_SIZE_BYTES) {
            val err = "Размер файла превышает 5 МБ"
            _workbookState.value = _workbookState.value.copy(uploadError = err)
            return@withContext Result.failure(IllegalStateException(err))
        }
        val effectiveWorkId = studentWorkId.takeIf { it > 0L } ?: lessonWorkIdCache[lessonScheduleItemId] ?: 0L
        if (effectiveWorkId <= 0L || oldFileUuid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Некорректный файл или работа"))
        }

        _workbookState.value = _workbookState.value.copy(
            uploadingLessonId = lessonScheduleItemId,
            uploadError = null
        )

        workbookUploadMutex.lock()
        return@withContext try {
            val token = sessionManager.authToken
                ?: return@withContext Result.failure(IllegalStateException("Не выполнена авторизация"))
            val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
            val profileId = sessionManager.profileId.toLongOrNull() ?: 0L

            val newUuid = uploadBytesToStudentWorkStorage(effectiveWorkId, fileName, bytes, mimeType)
                .getOrElse { err ->
                    _workbookState.value = _workbookState.value.copy(
                        uploadingLessonId = null,
                        uploadError = err.message ?: "Ошибка загрузки файла"
                    )
                    return@withContext Result.failure(err)
                }

            val ext = fileName.substringAfterLast('.', "jpeg").lowercase()
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.studentWorkApi.attachStudentWorkFiles(
                ejPrefix = RegionRegistry.currentRegion.ejApiPrefix,
                token = bearer,
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentWorkId = effectiveWorkId,
                body = ru.mesh.expressive.data.remote.StudentWorkFilesAttachRequest(
                    files = listOf(
                        ru.mesh.expressive.data.remote.StudentWorkFileItem(
                            fileUuid = newUuid,
                            fileName = fileName,
                            orderNumber = oldOrderNumber.coerceAtLeast(1),
                            size = bytes.size.toLong(),
                            extension = ext
                        ),
                        ru.mesh.expressive.data.remote.StudentWorkFileItem(
                            fileUuid = oldFileUuid,
                            deleted = true
                        )
                    )
                )
            )
            if (resp.isSuccessful) {
                refreshActiveWorkbookLessons()
                _workbookState.value = _workbookState.value.copy(uploadingLessonId = null)
                Result.success(fileName)
            } else {
                val err = "Не удалось заменить файл (HTTP ${resp.code()})"
                _workbookState.value = _workbookState.value.copy(
                    uploadingLessonId = null,
                    uploadError = err
                )
                Result.failure(IllegalStateException(err))
            }
        } catch (e: Exception) {
            val err = e.message ?: "Ошибка замены файла"
            _workbookState.value = _workbookState.value.copy(
                uploadingLessonId = null,
                uploadError = err
            )
            Result.failure(e)
        } finally {
            workbookUploadMutex.unlock()
        }
    }

    suspend fun reorderWorkbookFiles(
        lessonScheduleItemId: Long,
        studentWorkId: Long,
        orderedFileUuids: List<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val effectiveWorkId = studentWorkId.takeIf { it > 0L } ?: lessonWorkIdCache[lessonScheduleItemId] ?: 0L
        if (effectiveWorkId <= 0L || orderedFileUuids.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Некорректные файлы или работа"))
        }
        val token = sessionManager.authToken
            ?: return@withContext Result.failure(IllegalStateException("Не выполнена авторизация"))
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L

        _workbookState.value = _workbookState.value.copy(
            uploadingLessonId = lessonScheduleItemId,
            uploadError = null
        )
        return@withContext try {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.studentWorkApi.attachStudentWorkFiles(
                ejPrefix = RegionRegistry.currentRegion.ejApiPrefix,
                token = bearer,
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentWorkId = effectiveWorkId,
                body = ru.mesh.expressive.data.remote.StudentWorkFilesAttachRequest(
                    files = orderedFileUuids.mapIndexed { idx, uuid ->
                        ru.mesh.expressive.data.remote.StudentWorkFileItem(
                            fileUuid = uuid,
                            orderNumber = idx + 1
                        )
                    }
                )
            )
            if (resp.isSuccessful) {
                refreshActiveWorkbookLessons()
                _workbookState.value = _workbookState.value.copy(uploadingLessonId = null)
                Result.success(Unit)
            } else {
                val err = "Не удалось изменить порядок (HTTP ${resp.code()})"
                _workbookState.value = _workbookState.value.copy(
                    uploadingLessonId = null,
                    uploadError = err
                )
                Result.failure(IllegalStateException(err))
            }
        } catch (e: Exception) {
            val err = e.message ?: "Ошибка изменения порядка"
            _workbookState.value = _workbookState.value.copy(
                uploadingLessonId = null,
                uploadError = err
            )
            Result.failure(e)
        }
    }

    suspend fun deleteWorkbookFile(
        lessonScheduleItemId: Long,
        studentWorkId: Long,
        fileUuid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val effectiveWorkId = studentWorkId.takeIf { it > 0L } ?: lessonWorkIdCache[lessonScheduleItemId] ?: 0L
        if (effectiveWorkId <= 0L || fileUuid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Некорректный файл или работа"))
        }
        val token = sessionManager.authToken
            ?: return@withContext Result.failure(IllegalStateException("Не выполнена авторизация"))
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val profileId = sessionManager.profileId.toLongOrNull() ?: 0L

        _workbookState.value = _workbookState.value.copy(
            uploadingLessonId = lessonScheduleItemId,
            uploadError = null
        )
        return@withContext try {
            val resp = ru.mesh.expressive.data.remote.MeshExtendedNetworkClient.studentWorkApi.attachStudentWorkFiles(
                ejPrefix = RegionRegistry.currentRegion.ejApiPrefix,
                token = bearer,
                profileId = profileId,
                subsystem = RegionRegistry.currentRegion.mesSubsystem,
                studentWorkId = effectiveWorkId,
                body = ru.mesh.expressive.data.remote.StudentWorkFilesAttachRequest(
                    files = listOf(
                        ru.mesh.expressive.data.remote.StudentWorkFileItem(
                            fileUuid = fileUuid,
                            deleted = true
                        )
                    )
                )
            )
            if (resp.isSuccessful) {
                _workbookState.value = _workbookState.value.copy(
                    uploadingLessonId = null,
                    activeLessons = _workbookState.value.activeLessons.map { item ->
                        if (item.lessonScheduleItemId == lessonScheduleItemId) {
                            item.copy(files = item.files.filterNot { it.id == fileUuid })
                        } else item
                    }
                )
                refreshActiveWorkbookLessons()
                Result.success(Unit)
            } else {
                val err = "Не удалось удалить файл (HTTP ${resp.code()})"
                _workbookState.value = _workbookState.value.copy(
                    uploadingLessonId = null,
                    uploadError = err
                )
                Result.failure(IllegalStateException(err))
            }
        } catch (e: Exception) {
            val err = e.message ?: "Ошибка удаления файла"
            _workbookState.value = _workbookState.value.copy(
                uploadingLessonId = null,
                uploadError = err
            )
            Result.failure(e)
        }
    }
}

private val LESSON_SCENARIO_MATERIAL_TYPES = setOf(
    "lesson_template",
    "lesson_template_meeting",
    "lesson_template_thematic",
    "interactive_presentation",
    "composed_document",
    "illustration_abstract",
    "video_lesson",
    "workbook",
    "self_education",
    "spec",
    "game_app",
    "laboratory",
    "laboratory_exercise"
)

private val DIGITAL_TEST_MATERIAL_TYPES = setOf(
    "kim_variant",
    "test_specification",
    "test_spec",
    "test",
    "final_test",
    "functional_grammar_test"
)

internal data class LrsMaterialStatus(
    val isDone: Boolean,
    val needsReview: Boolean,
    val scoreText: String?,
    val bestScore: Double
)

private val LRS_ACTIVITY_UUID_REGEX = Regex(
    "/materials/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})"
)

internal fun shouldReplaceLrsStatus(prev: LrsMaterialStatus?, candidate: LrsMaterialStatus): Boolean {
    if (prev == null) return true
    if (candidate.bestScore > prev.bestScore) return true
    if (candidate.bestScore < prev.bestScore) return false
    if (!prev.isDone && candidate.isDone) return true
    if (prev.isDone == candidate.isDone && !prev.needsReview && candidate.needsReview) return true
    return prev.scoreText == null && candidate.scoreText != null
}

private fun JsonObject.optFiniteDouble(key: String): Double? =
    get(key)?.asPrimOrNull()?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }

private fun formatLrsNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else KmpDateHelpers.formatOneDecimal(value)

internal fun parseLrsResultsMap(root: JsonElement?): Map<String, LrsMaterialStatus> {
    if (root == null || root is JsonNull) return emptyMap()
    val items = when {
        root is JsonArray -> root.jsonArray
        root is JsonObject -> root.jsonObject.arr("content")
            ?: root.jsonObject.arr("items")
            ?: return emptyMap()
        else -> return emptyMap()
    }
    val result = mutableMapOf<String, LrsMaterialStatus>()
    for (el in items) {
        if (el !is JsonObject) continue
        val obj = el.jsonObject
        val contextObj = obj.obj("context")
        val activityId = obj.str("activity_id")
        val materialId = contextObj?.str("material_id")?.takeIf { it.isNotBlank() }
            ?: activityId?.let { LRS_ACTIVITY_UUID_REGEX.find(it)?.groupValues?.getOrNull(1) }
            ?: continue

        val statusEl = obj["status"]?.asPrimOrNull()
        val statusInt = statusEl?.takeIf { !it.isString }?.intOrNull
        val statusStr = statusEl?.takeIf { it.isString }?.contentOrNull

        val needsReview = statusInt == 1 || statusInt == 3 ||
            statusStr.equals("allHomeworksWithoutDetailedAnswerChecked", ignoreCase = true) ||
            statusStr.equals("finalResults", ignoreCase = true)
        val isDone = statusInt == 2 ||
            statusStr.equals("allHomeworksChecked", ignoreCase = true)

        val recMark = obj.optFiniteDouble("recommended_mark")
        val recScale = obj.optFiniteDouble("recommended_mark_scale")
        val rawScore = obj.optFiniteDouble("score")
        val rawMaxScore = obj.optFiniteDouble("max_score")

        if (!isDone && !needsReview && recMark == null && rawScore == null) continue

        val effectivePair: Pair<Double, Double>? = when {
            recMark != null && recScale != null && recScale > 0.0 -> {
                if (recMark == 0.0 && rawScore != null && rawScore > 0.0 && rawMaxScore != null && rawMaxScore > 0.0) {
                    rawScore to rawMaxScore
                } else {
                    recMark to recScale
                }
            }
            rawScore != null && rawMaxScore != null && rawMaxScore > 0.0 -> rawScore to rawMaxScore
            else -> null
        }

        val scoreText = effectivePair?.let { (got, max) ->
            "${formatLrsNumber(got)}/${formatLrsNumber(max)}"
        }

        val candidate = LrsMaterialStatus(
            isDone = isDone,
            needsReview = needsReview,
            scoreText = scoreText,
            bestScore = effectivePair?.first ?: recMark ?: rawScore ?: -1.0
        )
        if (shouldReplaceLrsStatus(result[materialId], candidate)) {
            result[materialId] = candidate
        }
    }
    return result
}

internal fun buildMealTransactionDetails(order: OrderItemDTO): Pair<String, List<MealTransactionItem>> {
    val receiptItems = mutableListOf<MealTransactionItem>()
    order.items.forEach { sub ->
        val complex = sub.complex
        if (complex != null) {
            val complexAmount = (complex.amount ?: 1).coerceAtLeast(1)
            val subDishes = complex.complexItems.orEmpty().filter { !it.name.isNullOrBlank() }
            if (subDishes.isNotEmpty() && (complex.allowSelectItems == true || subDishes.size > 1 || complex.name.isNullOrBlank())) {
                subDishes.forEach { ci ->
                    receiptItems += MealTransactionItem(
                        name = ci.name!!.trim(),
                        amount = ((ci.amount ?: 1) * complexAmount).coerceAtLeast(1),
                        priceRub = ci.price?.takeIf { it > 0 }?.div(100.0)
                    )
                }
            } else {
                val cname = complex.name?.trim().takeIf { !it.isNullOrBlank() } ?: "Комплекс"
                receiptItems += MealTransactionItem(
                    name = cname,
                    amount = complexAmount,
                    priceRub = complex.price?.takeIf { it > 0 }?.div(100.0)
                )
            }
        }
        val dish = sub.dish
        if (dish != null) {
            val dname = dish.name?.trim().takeIf { !it.isNullOrBlank() } ?: "Буфет"
            receiptItems += MealTransactionItem(
                name = dname,
                amount = (dish.amount ?: 1).coerceAtLeast(1),
                priceRub = dish.price?.takeIf { it > 0 }?.div(100.0)
            )
        }
    }
    if (receiptItems.isEmpty()) {
        return "Буфет / Комплекс" to emptyList()
    }
    val title = receiptItems.joinToString(", ") { item ->
        if (item.amount > 1) "${item.name} ×${item.amount}" else item.name
    }
    return title to receiptItems
}
