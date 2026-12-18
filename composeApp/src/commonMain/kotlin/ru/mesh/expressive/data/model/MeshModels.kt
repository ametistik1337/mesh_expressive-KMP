@file:OptIn(ExperimentalSerializationApi::class)

package ru.mesh.expressive.data.model

import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames

private fun checkPointExpired(
    isPoint: Boolean,
    pointDate: String?,
    rawValue: String?,
    date: String?
): Boolean {
    val hasPoint = isPoint || !pointDate.isNullOrBlank() || rawValue?.endsWith(".") == true || rawValue == "."
    if (!hasPoint) return false
    val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    val todayStr = today.toString()
    val pDate = pointDate?.substringBefore("T")?.trim()
    if (!pDate.isNullOrBlank()) {
        return pDate < todayStr
    }
    val mDate = date?.substringBefore("T")?.trim()
    if (!mDate.isNullOrBlank()) {
        val parsed = runCatching { LocalDate.parse(mDate) }.getOrNull()
        if (parsed != null) {
            val expDate = parsed.plus(14, DateTimeUnit.DAY)
            return expDate < today
        }
    }
    return false
}

/**
 * Профиль учащегося
 */
@Serializable
data class StudentProfile(
    val id: String = "",
    val profileId: Long = 0L,
    val personId: Long = 0L,
    val contingentGuid: String = "",
    val classUid: String = "",
    val classUnitId: Long = 0L,
    val classLevelId: Int = 0,
    val schoolId: Long = 0L,
    val globalSchoolId: Long = 0L,
    val firstName: String = "",
    val lastName: String = "",
    val middleName: String = "",
    val className: String = "",
    val schoolName: String = "",
    val gpa: Double = 0.0,
    val avatarUrl: String? = null,
    val avatarId: Long = 0L,
    val gradeBookNumber: String = "",
    val gradeBookDate: String = "",
    val professionSpecialtyName: String = "",
    val professionSpecialtyCode: String = ""
)

/**
 * Краткие данные ребёнка для переключения профилей в родительском аккаунте
 */
@Serializable
data class ChildProfileSummary(
    val id: String,
    val firstName: String = "",
    val lastName: String = "",
    val middleName: String = "",
    val className: String = "",
    val schoolName: String = ""
) {
    val fullName: String
        get() = listOf(lastName, firstName, middleName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "Ребёнок #$id" }
}

/**
 * Элемент расписания уроков
 */
@Serializable
data class LessonScheduleItem(
    val id: String = "",
    val subject: String = "",
    val subjectId: Long = 0L,
    val date: String = "",
    val lessonNumber: Int = 1,
    val startTime: String = "",
    val endTime: String = "",
    val room: String = "",
    val teacherName: String = "",
    val isOngoing: Boolean = false,
    val isCanceled: Boolean = false,
    val isReplaced: Boolean = false,
    val attendanceStatus: AttendanceType = AttendanceType.PRESENT,
    val mark: Int? = null,
    val rawMark: String? = null,
    val isPoint: Boolean = false,
    val pointDate: String? = null,
    val markId: Long? = null,
    val markWeight: Double = 1.0,
    val markComment: String? = null,
    val markControlForm: String? = null,
    val markCreatedAt: String? = null,
    val marks: List<MarkItem> = emptyList(),
    val homework: String? = null,
    val topic: String? = null,
    val isPointCorrected: Boolean = false,
    val hasCorrection: Boolean = false,
    val testMaterials: List<LessonMaterialItem> = emptyList(),
    val fileMaterials: List<LessonMaterialItem> = emptyList(),
    val materialsCount: Int = 0,
    val source: String? = null,
    val lessonType: String? = null,
    val isControlWork: Boolean = false,
    val lessonFormName: String? = null,
    /** Место проведения: только адрес здания (только для региона колледжа). */
    val locationInfo: String? = null,
    val beginUtcMs: Long? = null,
    val endUtcMs: Long? = null,
    val studentWork: StudentWorkInfo? = null,
    /** Исходные уроки при объединении двух одинаковых подряд идущих уроков в пару (колледж). */
    val mergedLessons: List<LessonScheduleItem>? = null
) {
    val isExtraActivity: Boolean
        get() = source.equals("AE", ignoreCase = true) || source.equals("EC", ignoreCase = true)

    val isElectronicLesson: Boolean
        get() = lessonType.equals("ELECTRONIC", ignoreCase = true)

    val isRemoteLesson: Boolean
        get() = lessonType.equals("REMOTE", ignoreCase = true)

    val isMergedPair: Boolean
        get() = (mergedLessons?.size ?: 0) > 1

    val isPointExpired: Boolean
        get() = checkPointExpired(
            isPoint = isPoint,
            pointDate = pointDate,
            rawValue = rawMark,
            date = date
        )
}

@Serializable
data class LessonMaterialItem(
    val title: String,
    val typeName: String = "Тест",
    val url: String? = null,
    val sizeText: String? = null,
    val isFile: Boolean = false,
    val isDone: Boolean = false,
    val needsReview: Boolean = false,
    val resultScoreText: String? = null,
    val materialUuid: String? = null,
    val homeworkEntryId: Long? = null,
    val isLessonMaterial: Boolean = false,
    val isCached: Boolean = false
)

@Serializable
data class StudentWorkFileDTO(
    @SerialName("id") val id: String? = null,
    @SerialName("file_uuid") val fileUuid: String? = null,
    @SerialName("file_url") val fileUrl: String? = null,
    @SerialName("ordinal") val ordinal: Int? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("size") val size: Long? = null,
    @SerialName("uploaded_by") val uploadedBy: String? = null,
    @SerialName("file_name") val fileName: String? = null
)

@Serializable
data class StudentWorkDTO(
    @SerialName("student_work_id") val studentWorkId: Long? = null,
    @SerialName("id") val id: Long? = null,
    @SerialName("variant") val variant: Int? = null,
    @SerialName("files") val files: List<StudentWorkFileDTO>? = null
)

@Serializable
data class StudentWorkAttachmentInfo(
    val id: String,
    val fileName: String,
    val fileUrl: String,
    val extension: String,
    val ordinal: Int,
    val size: Long,
    val uploadedBy: String
) {
    val isRemovable: Boolean get() = !uploadedBy.equals("teacher", ignoreCase = true)
    val isImage: Boolean get() = extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
}

@Serializable
data class StudentWorkInfo(
    val studentWorkId: Long,
    val variant: Int? = null,
    val files: List<StudentWorkAttachmentInfo> = emptyList()
)

@Serializable
data class LessonDetailDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("room_number") val roomNumber: String? = null,
    @SerialName("room_name") val roomName: String? = null,
    @SerialName("building_name") val buildingName: String? = null,
    @SerialName("teacher") val teacher: TeacherResponseDTO? = null,
    @SerialName("marks") val marks: List<LessonDetailMarkDTO>? = null,
    @SerialName("lesson_homeworks") val lessonHomeworks: List<LessonDetailHomeworkDTO>? = null,
    @SerialName("details") val details: LessonDetailInnerDTO? = null,
    @SerialName("course_lesson_type") val courseLessonType: String? = null,
    @SerialName("lesson_type_nsi") val lessonTypeNsi: LessonFormDTO? = null,
    @SerialName("begin_utc") val beginUtc: Long? = null,
    @SerialName("end_utc") val endUtc: Long? = null,
    @SerialName("student_work") val studentWork: StudentWorkDTO? = null
)

@Serializable
data class LessonFormDTO(
    @SerialName("name") val name: String? = null
)

@Serializable
data class LessonDetailInnerDTO(
    @SerialName("lesson_topic") val lessonTopic: String? = null,
    @SerialName("additional_materials") val additionalMaterials: List<LessonMaterialDTO>? = null
)

@Serializable
data class LessonDetailHomeworkDTO(
    @SerialName("homework") val homework: String? = null,
    @SerialName("homework_id") val homeworkId: Long? = null,
    @SerialName("homework_entry_id") val homeworkEntryId: Long? = null,
    @SerialName("homework_entry_student_id") val homeworkEntryStudentId: Long? = null,
    @SerialName("homework_created_at") val createdAt: String? = null,
    @SerialName("is_done") val isDone: Boolean? = null,
    @SerialName("additional_materials") val additionalMaterials: List<LessonMaterialDTO>? = null
)

@Serializable
data class LessonDetailMarkDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("value") val value: String? = null,
    @SerialName("weight") val weight: Double? = 1.0,
    @SerialName("comment") val comment: String? = null,
    @SerialName("control_form_name") val controlFormName: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("is_point") val isPoint: Boolean? = null,
    @SerialName("point_date") val pointDate: String? = null
)

@Serializable
data class LessonMaterialDTO(
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("id") val id: Long? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("type_name") val typeName: String? = null,
    @SerialName("action_name") val actionName: String? = null,
    @SerialName("action_id") val actionId: Int? = null,
    @SerialName("selected_mode") val selectedMode: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("urls") val urls: List<LessonMaterialUrlDTO>? = null
)

@Serializable
data class LessonMaterialUrlDTO(
    @SerialName("url") val url: String? = null,
    @SerialName("type") val type: String? = null
)

// ======================== Mobile API DTOs ========================

@Serializable
data class LessonScheduleItemResponseDTO(
    @SerialName("id") val id: JsonElement? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("begin_time") val beginTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("room_name") val roomName: String? = null,
    @SerialName("room_number") val roomNumber: String? = null,
    @SerialName("building_name") val buildingName: String? = null,
    @SerialName("teacher") val teacher: TeacherResponseDTO? = null,
    @SerialName("lesson_homeworks") val lessonHomeworks: List<LessonHomeworkResponseDTO>? = null,
    @SerialName("marks") val marks: List<SimpleMarkResponseDTO>? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("is_missed_lesson") val isMissedLesson: Boolean? = null,
    @SerialName("nonattendance_reason_id") val nonattendanceReasonId: Int? = null
)

@Serializable
data class TeacherResponseDTO(
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("middle_name") val middleName: String? = null
)

@Serializable
data class LessonHomeworkResponseDTO(
    @SerialName("homework") val homework: String? = null,
    @SerialName("homework_entry_student_id") val homeworkEntryStudentId: Long? = null,
    @SerialName("is_done") val isDone: Boolean? = null,
    @SerialName("date_assigned_on") val dateAssignedOn: String? = null,
    @SerialName("date_prepared_for") val datePreparedFor: String? = null
)

@Serializable
data class SimpleMarkResponseDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("value") val value: String? = null,
    @SerialName("weight") val weight: Double? = null,
    @SerialName("is_exam") val isExam: Boolean? = null,
    @SerialName("is_point") val isPoint: Boolean? = null,
    @SerialName("point_date") val pointDate: String? = null,
    @SerialName("control_form_name") val controlFormName: String? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class MarksResponseDTO(
    @SerialName("payload") val payload: List<MarkByDateItemDTO>? = null
)

@Serializable
data class MarkResultFileDTO(
    @SerialName("id") val id: String? = null,
    @SerialName("ordinal") val ordinal: Int? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("size") val size: String? = null,
    @SerialName("file_url") val fileUrl: String? = null,
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("uploaded_by") val uploadedBy: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class DetailedMarkResponseDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("value") val value: String? = null,
    @SerialName("weight") val weight: Double? = null,
    @SerialName("control_form_name") val controlFormName: String? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("is_point") val isPoint: Boolean? = null,
    @SerialName("point_date") val pointDate: String? = null,
    @SerialName("is_exam") val isExam: Boolean? = null,
    @SerialName("history") val history: List<MarkHistoryItemDTO>? = null,
    @SerialName("class_results") val classResults: ClassResultsDTO? = null,
    @SerialName("result_files") val resultFiles: List<MarkResultFileDTO>? = null,
    @SerialName("student_work_result_files") val studentWorkResultFiles: List<MarkResultFileDTO>? = null
) {
    val allResultFiles: List<MarkResultFileDTO>
        get() = (studentWorkResultFiles.orEmpty() + resultFiles.orEmpty())
            .filter { !it.fileUrl.isNullOrBlank() }
            .distinctBy { it.fileUrl }
            .sortedBy { it.ordinal ?: Int.MAX_VALUE }

    val isPointCorrected: Boolean
        get() = history?.any { item ->
            val b = item.before
            b?.isPoint == true || b?.value?.contains(".") == true || !b?.pointDate.isNullOrBlank()
        } == true

    val hasCorrection: Boolean
        get() = !history.isNullOrEmpty()

    val isPointExpired: Boolean
        get() = checkPointExpired(
            isPoint = isPoint == true,
            pointDate = pointDate,
            rawValue = value,
            date = date
        )
}

@Serializable
data class MarkHistoryItemDTO(
    @SerialName("date") val date: String? = null,
    @SerialName("before") val before: SimpleMarkDTO? = null,
    @SerialName("after") val after: SimpleMarkDTO? = null
)

@Serializable
data class SimpleMarkDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("value") val value: String? = null,
    @SerialName("weight") val weight: Double? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("control_form_name") val controlFormName: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("is_point") val isPoint: Boolean? = null,
    @SerialName("point_date") val pointDate: String? = null
)

@Serializable
data class ClassResultsDTO(
    @SerialName("total_students") val totalStudents: Int? = null,
    @SerialName("marks_distributions") val marksDistributions: List<ClassMarksDistributionDTO>? = null
)

@Serializable
data class ClassMarksDistributionDTO(
    @SerialName("percentage_of_students") val percentageOfStudents: Int? = null,
    @SerialName("number_of_students") val numberOfStudents: Int? = null,
    @SerialName("mark_value") val markValue: DistributionMarkValueDTO? = null
)

@Serializable
data class DistributionMarkValueDTO(
    @SerialName("five") val five: Int? = null,
    @SerialName("origin") val origin: String? = null
)

@Serializable
data class HomeworksShortResponseDTO(
    @SerialName("payload") val payload: List<HomeworksShortItemDTO>? = null
)

@Serializable
data class HomeworkAttachmentDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("file_id") val fileId: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("link") val link: String? = null,
    @SerialName("url") val url: String? = null
)

@Serializable
data class HomeworksShortItemDTO(
    @SerialName("homework_entry_student_id") val homeworkEntryStudentId: Long? = null,
    @SerialName("lesson_id") val lessonId: Long? = null,
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("date_assigned_on") val dateAssignedOn: String? = null,
    @SerialName("lesson_date_time") val lessonDateTime: String? = null,
    @SerialName("is_done") val isDone: Boolean? = null,
    @SerialName("materials_amount") val materialsAmount: JsonElement? = null,
    @SerialName("has_written_answer") val hasWrittenAnswer: Boolean? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("attachments") val attachments: List<HomeworkAttachmentDTO>? = null
)

@Serializable
data class WebHomeworksResponseDTO(
    @SerialName("payload") val payload: List<WebHomeworkItemDTO>? = null
)

@Serializable
data class WebHomeworkItemDTO(
    @SerialName("homework_entry_student_id") val homeworkEntryStudentId: Long? = null,
    @SerialName("homework_entry_id") val homeworkEntryId: Long? = null,
    @SerialName("homework_id") val homeworkId: Long? = null,
    @SerialName("lesson_id") val lessonId: Long? = null,
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("homework") val homework: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("date_assigned_on") val dateAssignedOn: String? = null,
    @SerialName("is_done") val isDone: Boolean? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("materials") val materials: List<LessonMaterialDTO>? = null,
    @SerialName("additional_materials") val additionalMaterials: List<LessonMaterialDTO>? = null
)

// ======================== EventCalendar API DTOs ========================

@Serializable
data class EventCalendarResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("response") val response: List<EventCalendarItemDTO>? = null
)

@Serializable
data class EventCalendarItemDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("source_id") val sourceId: String? = null,
    @SerialName("source") val source: String? = null,
    @SerialName("start_at") val startAt: String? = null,
    @SerialName("finish_at") val finishAt: String? = null,
    @SerialName("cancelled") val cancelled: Boolean? = false,
    @SerialName("replaced") val replaced: Boolean? = false,
    @SerialName("is_replaced") val isReplacedField: Boolean? = null,
    @SerialName("replacement_groups_ids") val replacementGroupsIds: List<Long>? = null,
    @SerialName("is_missed_lesson") val isMissedLesson: Boolean? = false,
    @SerialName("lesson_type") val lessonType: String? = null,
    @SerialName("room_name") val roomName: String? = null,
    @SerialName("room_number") val roomNumber: String? = null,
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("teacher") val teacher: TeacherResponseDTO? = null,
    @SerialName("author") val author: TeacherResponseDTO? = null,
    @SerialName("homework") val homework: EventHomeworkDTO? = null,
    @SerialName("materials") val materials: EventMaterialsCountDTO? = null,
    @SerialName("marks") val marks: List<EventMarkDTO>? = null,
    @SerialName("lesson_theme") val lessonTheme: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("bell_id") val bellId: Long? = null,
    @SerialName("course_lesson_type") val courseLessonType: String? = null,
    @SerialName("lesson_form") val lessonForm: LessonFormDTO? = null
)

@Serializable
data class EventMaterialsCountDTO(
    @SerialName("count_execute") val countExecute: Int? = null,
    @SerialName("count_learn") val countLearn: Int? = null,
    @SerialName("count_homework") val countHomework: Int? = null
)

@Serializable
data class EventHomeworkDTO(
    @SerialName("presence_status_id") val presenceStatusId: Int? = null,
    @SerialName("total_count") val totalCount: Int? = null,
    @SerialName("execute_count") val executeCount: Int? = null,
    @SerialName("descriptions") val descriptions: List<String>? = null,
    @SerialName("materials") val materials: EventMaterialsCountDTO? = null
)

@Serializable
data class EventMarkDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("value") val value: String? = null,
    @SerialName("weight") val weight: Double? = 1.0,
    @SerialName("comment") val comment: String? = null,
    @SerialName("is_exam") val isExam: Boolean? = false,
    @SerialName("is_point") val isPoint: Boolean? = false,
    @SerialName("point_date") val pointDate: String? = null,
    @SerialName("values") val values: kotlinx.serialization.json.JsonElement? = null
)

@Serializable
data class SubjectMarksShortResponseDTO(
    @SerialName("payload") val payload: List<SubjectMarksShortItemDTO>? = null
)

@Serializable
data class SubjectMarksForSubjectResponseDTO(
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("average") val average: String? = null,
    @SerialName("average_by_all") val averageByAll: String? = null,
    @SerialName("dynamic") val dynamic: String? = null,
    @SerialName("periods") val periods: List<SubjectMarksPeriodItemDTO>? = null
)

@Serializable
data class SubjectMarksShortItemDTO(
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("average") val average: String? = null,
    @SerialName("dynamic") val dynamic: String? = null,
    @SerialName("count") val count: Int? = null,
    @SerialName("fixed_value") val fixedValue: String? = null,
    @SerialName("period") val period: String? = null,
    @SerialName("start") val start: String? = null,
    @SerialName("end") val end: String? = null,
    @SerialName("marks") val marks: List<MarkWithDateDTO>? = null,
    @SerialName("periods") val periods: List<SubjectMarksPeriodItemDTO>? = null
)

@Serializable
data class MarkWithDateDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("value") val value: String? = null,
    @SerialName("weight") val weight: Double? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("control_form_name") val controlFormName: String? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("is_exam") val isExam: Boolean? = null,
    @SerialName("is_point") val isPoint: Boolean? = null,
    @SerialName("point_date") val pointDate: String? = null,
    /** Raw `values` array (grade system per mark); kept as JSON so an unexpected shape cannot break parsing. */
    @SerialName("values") val values: kotlinx.serialization.json.JsonElement? = null
)

@Serializable
data class SubjectMarksPeriodItemDTO(
    @SerialName("title") val title: String? = null,
    @SerialName("value") val value: String? = null,
    @SerialName("fixed_value") val fixedValue: String? = null,
    @SerialName("count") val count: Int? = null,
    @SerialName("start") val start: String? = null,
    @SerialName("end") val end: String? = null,
    @SerialName("start_iso") val startIso: String? = null,
    @SerialName("end_iso") val endIso: String? = null,
    @SerialName("dynamic") val dynamic: String? = null,
    @SerialName("marks") val marks: List<MarkWithDateDTO>? = null
)

@Serializable
data class SubjectPeriodInfo(
    val title: String = "",
    val average: Double = 0.0,
    val value: String = "",
    val fixedValue: String? = null,
    val startDate: String = "",
    val endDate: String = "",
    val count: Int = 0,
    val marks: List<MarkItem> = emptyList(),
    /** Period average sent by the server; null when the average was computed locally. */
    val serverAverage: Double? = null
)

@Serializable
data class MarkByDateItemDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("value") val value: String? = null,
    @SerialName("weight") val weight: Double? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("control_form_name") val controlFormName: String? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("is_exam") val isExam: Boolean? = null,
    @SerialName("is_point") val isPoint: Boolean? = null,
    @SerialName("point_date") val pointDate: String? = null,
    /** Raw `values` array (grade system per mark); kept as JSON so an unexpected shape cannot break parsing. */
    @SerialName("values") val values: kotlinx.serialization.json.JsonElement? = null
)

@Serializable
enum class AttendanceType {
    PRESENT, ABSENT_EXCUSED, ABSENT_ILLNESS, ABSENT_UNEXCUSED, LATE
}

/**
 * Домашнее задание
 */
@Serializable
data class HomeworkAttachmentItem(
    val id: Long? = null,
    val fileId: Long? = null,
    val name: String = "",
    val url: String = ""
)

@Serializable
data class HomeworkMaterialRef(
    val uuid: String = "",
    val selectedMode: String = "execute",
    val homeworkEntryStudentId: Long? = null
)

@Serializable
data class HomeworkItem(
    val id: String = "",
    val homeworkEntryStudentId: Long? = null,
    val homeworkEntryId: Long? = null,
    val lessonId: Long? = null,
    val subject: String = "",
    val subjectId: Long = 0L,
    val description: String = "",
    val date: String = "",
    val dueDate: String = "",
    var isDone: Boolean = false,
    val hasDigitalTest: Boolean = false,
    val digitalTestUrl: String? = null,
    val createdAt: String? = null,
    val attachments: List<HomeworkAttachmentItem> = emptyList(),
    val teacherFiles: List<LessonMaterialItem> = emptyList(),
    val testMaterials: List<LessonMaterialItem> = emptyList(),
    val materialRefs: List<HomeworkMaterialRef>? = emptyList(),
    val materialsCount: Int = 0,
    val rawDueDate: String = "",
    val rawTargetDate: String = "",
    val targetDate: String = "",
    val assignedDate: String = "",
    val type: String? = null
)

/**
 * Оценка
 */
@Serializable
data class MarkItem(
    val id: String = "",
    val subject: String = "",
    val subjectId: Long = 0L,
    val value: Int = 5,
    val rawValue: String = "5",
    val isPoint: Boolean = false,
    val pointDate: String? = null,
    val weight: Double = 1.0,
    val date: String = "",
    val topic: String = "",
    val isExam: Boolean = false,
    val controlFormName: String? = null,
    val comment: String? = null,
    val createdAt: String? = null,
    val isPointCorrected: Boolean = false,
    val hasCorrection: Boolean = false,
    /** Explicit scale from the API for this mark; UNKNOWN when the API did not send it. */
    val scale: GradeScale = GradeScale.UNKNOWN
) {
    val isPointLike: Boolean
        get() = isPoint || !pointDate.isNullOrBlank() || rawValue.endsWith(".") || rawValue == "."

    val isPointExpired: Boolean
        get() = checkPointExpired(
            isPoint = isPointLike,
            pointDate = pointDate,
            rawValue = rawValue,
            date = date
        )

    val effectiveValue: Int
        get() {
            if (isPointLike && value <= 0) return if (isPointExpired) 2 else 0
            return value
        }
}

/**
 * Сводка по предмету
 */
@Serializable
data class SubjectSummary(
    val subject: String = "",
    val subjectId: Long = 0L,
    val averageMark: Double = 0.0,
    val finalMark: String? = null,
    val marks: List<MarkItem> = emptyList(),
    val periods: List<SubjectPeriodInfo> = emptyList(),
    val targetMark: Double = 4.60,
    val teacher: String = "Учитель предмета",
    /** Average sent by the server for this subject and the current period scope; null when absent. */
    val serverAverage: Double? = null
) {
    fun localAverage(showWeighted: Boolean): MarkAverage = MarkScale.average(marks, showWeighted)

    /**
     * Weighted mode: the server average wins when the server sent one (MESH averages are weighted).
     * Arithmetic mode, or no server value: local average by confirmed rules, flagged as partial
     * when some marks could not be counted.
     */
    fun displayedAverage(showWeighted: Boolean): DisplayedAverage {
        val local = localAverage(showWeighted)
        val server = serverAverage?.takeIf { it > 0.0 }
        return when {
            server != null && (showWeighted || !local.hasValue) ->
                DisplayedAverage(server, AverageSource.SERVER, scale = local.scale)
            local.hasValue -> DisplayedAverage(
                value = local.value,
                source = AverageSource.LOCAL,
                isPartial = local.isPartial,
                countedMarks = local.countedMarks,
                droppedMarks = local.droppedMarks,
                scale = local.scale
            )
            // Old cache: no serverAverage field and no marks.
            marks.isEmpty() && averageMark > 0.0 ->
                DisplayedAverage(averageMark, AverageSource.LOCAL, scale = local.scale)
            else -> DisplayedAverage.NONE.copy(scale = local.scale)
        }
    }

    fun getEffectiveAverage(showWeighted: Boolean): Double = displayedAverage(showWeighted).value
}

/**
 * Учебный период для селектора четвертей/семестров
 */
@Serializable
data class StudyPeriodOption(
    val id: String = "",
    val title: String = "",
    val shortTitle: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val isCurrent: Boolean = false
)

/**
 * Геймификация: Профиль и звезды
 */
@Serializable
data class GamificationProfile(
    @SerialName("id")
    val id: Long? = null,

    @SerialName("gamificationId")
    val gamificationId: String? = null,

    @SerialName("firstName")
    val firstName: String? = null,

    @SerialName("lastName")
    val lastName: String? = null,

    @SerialName("balance")
    val coinsCount: Int = 0,

    @SerialName("spentPoints")
    val coinsSpent: Int = 0,

    @SerialName("level")
    val level: Int = 1,

    @SerialName("points")
    val currentXp: Int = 0,

    @SerialName("nextLevelXp")
    val nextLevelXp: Int = 1000,

    val dailyGiftAvailable: Boolean = false,

    val infiniteStarsOverride: Boolean = false
)

/**
 * Одноклассник (Мой класс)
 */
@Serializable
data class ClassmateItem(
    val profileId: Long = 0L,
    val gamificationId: String = "",
    val contingentGuid: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val rank: Int = 0,
    val spentStars: Int = 0,
    val averageMark: Double = 0.0,
    val isBirthdayToday: Boolean = false,
    val isCurrentUser: Boolean = false
)

@Serializable
data class RewardsPaginationDTO(
    @SerialName("pageNumber")
    val pageNumber: Int = 1,
    @SerialName("pageSize")
    val pageSize: Int = 50
)

/**
 * DTO для POST /persons/rating
 */
@Serializable
data class PersonsRatingRequestBody(
    @SerialName("filters")
    val filters: ClassUidFilter,
    @SerialName("pagination")
    val pagination: RewardsPaginationDTO = RewardsPaginationDTO(pageNumber = 1, pageSize = 999),
    @SerialName("sorting")
    val sorting: ProfileRewardsSortingDTO = ProfileRewardsSortingDTO(orderBy = "rating", direction = "ASC")
)

@Serializable
data class ClassUidFilter(
    @SerialName("classUid")
    val classUid: String,
    @SerialName("startedAt")
    val startedAt: String? = null,
    @SerialName("endedAt")
    val endedAt: String? = null
)

@Serializable
data class ClassesSearchRequestBody(
    @SerialName("filters")
    val filters: ClassesSearchFilters
)

@Serializable
data class ClassesSearchFilters(
    @SerialName("organizationId")
    val organizationId: Long
)

@Serializable
data class SchoolClassSearchItem(
    @SerialName("uid")
    val uid: String = "",
    @SerialName("parallelId")
    val parallelId: Int? = null,
    @SerialName("letter")
    val letter: String? = null,
    @SerialName("name")
    val name: String? = null
) {
    val displayName: String
        get() = name?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(parallelId?.toString(), letter?.takeIf { it.isNotBlank() }).joinToString("-")
                .ifBlank { uid }
}

@Serializable
data class ClassRankPersonItem(
    @SerialName("personId")
    val personId: String? = null,
    @SerialName("imageId")
    val imageId: Int? = null,
    @SerialName("rank")
    val rank: ClassRankDetail? = null
)

@Serializable
data class AcademicClassRankItem(
    val rankPlace: Int = 0,
    val averageMark: Double = 0.0,
    val rankStatus: String = "stable",
    val rankPlace30: Int = 0,
    val averageMark30: Double = 0.0,
    val rankStatus30: String = "stable",
    val isCurrentUser: Boolean = false,
    val personId: String = "",
    val imageId: Int? = null,
    val displayName: String = "",
    val gamificationId: String = "",
    val profileId: Long = 0L,
    val lessonMark: Int? = null
)

@Serializable
data class ClassRankDetail(
    @SerialName("rankPlace")
    val rankPlace: Int? = null,
    @SerialName("rankPlace30")
    val rankPlace30: Int? = null,
    @SerialName("averageMarkFive")
    val averageMarkFive: Double? = null,
    @SerialName("averageMarkFive30")
    val averageMarkFive30: Double? = null,
    @SerialName("rankStatus")
    val rankStatus: String? = null,
    @SerialName("rankStatus30")
    val rankStatus30: String? = null
)

@Serializable
data class PersonsRatingResponse(
    @SerialName("totalItems")
    val totalItems: Int = 0,
    @SerialName("pageNumber")
    val pageNumber: Int = 1,
    @SerialName("pageSize")
    val pageSize: Int = 50,
    @SerialName("content")
    val content: List<PersonRatingItem> = emptyList()
)

@Serializable
data class PersonRatingItem(
    @SerialName("profileId")
    val profileId: Long = 0L,
    @SerialName("gamificationId")
    val gamificationId: String = "",
    @SerialName("rating")
    val rating: Int = 0,
    @SerialName("spentPoints")
    val spentPoints: Int = 0,
    @SerialName("firstName")
    val firstName: String = "",
    @SerialName("lastName")
    val lastName: String = "",
    @SerialName("isReceiveRewardsAllowed")
    val isReceiveRewardsAllowed: Boolean = true,
    @SerialName("isShowRewardsAllowed")
    val isShowRewardsAllowed: Boolean = true
)

/**
 * DTO для POST /persons/search
 */
@Serializable
data class PersonsSearchFilterBody(
    @SerialName("filters")
    val filters: ClassUidFilter,
    @SerialName("sorting")
    val sorting: PersonsSorting = PersonsSorting()
)

@Serializable
data class PersonsSorting(
    @SerialName("orderBy")
    val orderBy: String = "firstName",
    @SerialName("direction")
    val direction: String = "ASC"
)

@Serializable
data class PersonSearchItem(
    @SerialName("id")
    val id: Long = 0L,
    @SerialName("gamificationId")
    val gamificationId: String = "",
    @SerialName("firstName")
    val firstName: String = "",
    @SerialName("lastName")
    val lastName: String = "",
    @SerialName("isReceiveRewardsAllowed")
    val isReceiveRewardsAllowed: Boolean = true,
    @SerialName("isShowRewardsAllowed")
    val isShowRewardsAllowed: Boolean = true,
    @SerialName("isBirthdayToday")
    val isBirthdayToday: Boolean = false
)

/**
 * Лидер в рейтинге щедрости
 */
@Serializable
data class StarLeaderItem(
    val rank: Int = 0,
    val name: String = "",
    val className: String = "",
    val spentStars: Int = 0,
    val gamificationId: String = "",
    val isCurrentUser: Boolean = false
)

/**
 * Награда магазина
 */
@Serializable
data class RewardItem(
    @SerialName("id")
    val id: String = "",
    @SerialName("name")
    val title: String = "",
    @SerialName("description")
    val description: String? = null,
    @SerialName("points")
    val costStars: Int = 100,
    @SerialName("imageUrl")
    val iconName: String? = null,
    @SerialName("animationUrl")
    val animationUrl: String? = null,
    @SerialName("rewardType")
    val rewardType: String? = "GIFT",
    @SerialName("balance")
    val remainingStock: Int? = null,
    @SerialName("isUnlocked")
    val isUnlocked: Boolean = false
)

@Serializable
data class ProfileRewardsRequestBody(
    @SerialName("pagination")
    val pagination: RewardsPaginationDTO = RewardsPaginationDTO(pageNumber = 1, pageSize = 50),
    @SerialName("sorting")
    val sorting: ProfileRewardsSortingDTO = ProfileRewardsSortingDTO()
)

@Serializable
data class ProfileRewardsSortingDTO(
    @SerialName("orderBy")
    val orderBy: String = "purchasedAt",
    @SerialName("direction")
    val direction: String = "DESC"
)

@Serializable
data class ProfileRewardsResponse(
    @SerialName("data")
    val data: List<ProfileRewardItem>? = null,
    @SerialName("content")
    val content: List<ProfileRewardItem>? = null,
    @SerialName("items")
    val rawItems: List<ProfileRewardItem>? = null,
    @SerialName("pagination")
    val pagination: RewardsPaginationDTO? = null
) {
    val items: List<ProfileRewardItem>
        get() = data ?: content ?: rawItems ?: emptyList()
}

@Serializable
data class ProfileRewardItem(
    @SerialName("id")
    val id: Long = 0L,
    @SerialName("profileRewardId")
    val profileRewardId: Long = 0L,
    @SerialName("name")
    val name: String = "",
    @SerialName("comment")
    val comment: String? = null,
    @SerialName("sendingMode")
    val sendingMode: String = "PUBLIC",
    @SerialName("from")
    val from: PersonSearchItem? = null,
    @SerialName("to")
    val to: PersonSearchItem? = null,
    @SerialName("imageUrl")
    val imageUrl: String? = null,
    @SerialName("animationUrl")
    val animationUrl: String? = null,
    @SerialName("purchasedAt")
    val purchasedAt: String? = null
)

@Serializable
data class SendRewardGiftRequest(
    @SerialName("comment")
    val comment: String = "",
    @SerialName("recipientProfileIds")
    val recipientProfileIds: List<Long> = emptyList(),
    @SerialName("sendingMode")
    val sendingMode: String = "PUBLIC"
)

/**
 * Статус выполнения задания за звезды
 */
@Serializable
enum class WorkExecutionStatus {
    INCOMPLETE,
    PENDING,
    COMPLETED
}

@Serializable
data class WorkMaterialItem(
    @SerialName("id")
    val id: String? = null,
    @SerialName("externalId")
    val externalId: String? = null,
    @SerialName("title")
    @JsonNames("name")
    val title: String? = null,
    @SerialName("subsequence")
    val subsequence: Int? = null,
    @SerialName("workId")
    val workId: String? = null,
    @SerialName("executionResult")
    val executionResult: String? = null
)

@Serializable
data class WorkSubTypeDTO(
    @SerialName("id")
    val id: Int? = null,
    @SerialName("name")
    val name: String? = null
)

/**
 * Задание за звезды
 */
@Serializable
data class WorkItem(
    @SerialName("id")
    val id: String = "",
    @SerialName("name")
    @JsonNames("title")
    val title: String = "",
    @SerialName("description")
    val description: String? = null,
    @SerialName("points")
    @JsonNames("coinsCount")
    val rewardStars: Int = 50,
    @SerialName("imageUrl")
    val imageUrl: String? = null,
    @SerialName("state")
    val state: String? = null,
    @SerialName("isPointsAvailable")
    val isPointsAvailable: Boolean? = null,
    @SerialName("executionStatus")
    val executionStatus: String? = null,
    @SerialName("executionResult")
    val executionResult: String? = null,
    @SerialName("materials")
    val materials: List<WorkMaterialItem>? = null,
    @SerialName("workSubType")
    val workSubType: WorkSubTypeDTO? = null,
    @SerialName("isCompleted")
    val isCompletedLegacy: Boolean? = null
) {
    val materialId: String?
        get() = materials?.firstOrNull()?.externalId?.takeIf { it.isNotBlank() }

    val periodLabel: String?
        get() = when (workSubType?.id) {
            1 -> "Задание дня"
            null, 0 -> null
            else -> "Задание недели"
        }

    val status: WorkExecutionStatus
        get() = when {
            state != null -> when {
                state == "ACCESSIBLE" && isPointsAvailable == true -> WorkExecutionStatus.PENDING
                state == "ACCESSIBLE" && materialId != null -> WorkExecutionStatus.INCOMPLETE
                else -> WorkExecutionStatus.COMPLETED
            }
            isCompletedLegacy == true -> WorkExecutionStatus.COMPLETED
            materialId != null -> WorkExecutionStatus.INCOMPLETE
            else -> WorkExecutionStatus.PENDING
        }

    val isCompleted: Boolean
        get() = status == WorkExecutionStatus.COMPLETED
}

/**
 * Рейтинг успеваемости
 */
@Serializable
data class RatingInfo(
    @SerialName("rankPlace")
    val classRank: Int = 0,

    @SerialName("studentsCount")
    val totalInClass: Int = 0,

    @SerialName("parallelRank")
    val parallelRank: Int = 0,

    @SerialName("totalInParallel")
    val totalInParallel: Int = 0,

    @SerialName("rankFigure")
    val score: Int = 0,

    @SerialName("rankDelta")
    val rankChange: Int = 0
)

/**
 * Москвёнок (Питание и карта)
 */
@Serializable
data class MealsBalance(
    val clientBalanceRub: Double = 0.0,
    val dailyLimitRub: Double? = null,
    val hotMealSubscribed: Boolean = false,
    val cardId: String = "",
    val transactions: List<MealTransaction> = emptyList(),
    val menuItems: List<MealMenuItem>? = emptyList(),
    val preorders: List<MealPreorderItem>? = emptyList()
)

@Serializable
data class MealPreorderItem(
    val id: String = "",
    val date: String = "",
    val title: String = "",
    val dishes: List<String> = emptyList(),
    val priceRub: Double = 0.0,
    val status: Int = 0
)

@Serializable
data class MealMenuItem(
    val date: String = "",
    val category: String = "",
    val title: String = "",
    val dishes: List<String> = emptyList(),
    val priceRub: Double? = null
)

@Serializable
data class MealTransactionItem(
    @SerialName("name")
    val name: String = "",
    @SerialName("amount")
    val amount: Int = 1,
    @SerialName("price")
    val priceRub: Double? = null
)

@Serializable
data class MealTransaction(
    @SerialName("id")
    val id: String = "",
    @SerialName("title")
    val title: String = "",
    @SerialName("amount")
    val amountRub: Double = 0.0,
    @SerialName("date")
    val timestamp: String = "",
    @SerialName("isDebit")
    val isDebit: Boolean = true,
    @SerialName("isPreferential")
    val isPreferential: Boolean = false,
    @SerialName("items")
    val items: List<MealTransactionItem> = emptyList()
)

/**
 * Посещаемость и ЕМИАС
 */
@Serializable
data class AttendanceSummary(
    val totalLessons: Int = 0,
    val attendedLessons: Int = 0,
    val excusedAbsences: Int = 0,
    val unexcusedAbsences: Int = 0,
    val percentage: Double = 100.0,
    val emiasCertificates: List<EmiasRecord> = emptyList(),
    val visits: List<SchoolVisitRecord> = emptyList(),
    val plannedAbsences: List<PlannedAbsenceItem> = emptyList(),
    val plannedAbsencesCount: Int = 0,
    val totalAbsenceLessons: Int = 0,
    val illnessAbsences: Int = 0,
    val days: List<AttendanceDayRecord> = emptyList()
)

@Serializable
data class PlannedAbsenceItem(
    val id: String = "",
    val date: String = "",
    val dateFormatted: String = "",
    val lessonsCount: Int = 0,
    val lessonsCountFormatted: String = "",
    val description: String = "",
    val reasonName: String = "Запланированный пропуск",
    val lessons: List<MissedLessonItem> = emptyList()
)

@Serializable
data class MissedLessonItem(
    val lessonNumber: Int = 0,
    val subjectName: String = "",
    val timeStr: String = "",
    val theme: String = "",
    val reason: String = "",
    val description: String = "",
    val isExcused: Boolean = true,
    val isNotified: Boolean = false,
    val isPlanned: Boolean = false
)

@Serializable
data class AttendanceDayRecord(
    val rawDate: String = "",
    val dateFormatted: String = "",
    val dayOfWeek: String = "",
    val isToday: Boolean = false,
    val isFuture: Boolean = false,
    val visit: SchoolVisitRecord? = null,
    val missedLessons: List<MissedLessonItem> = emptyList(),
    val plannedAbsence: PlannedAbsenceItem? = null,
    val hasIllness: Boolean = false,
    val isExcused: Boolean = true,
    val summary: String = ""
)

@Serializable
data class SchoolVisitRecord(
    val date: String = "",
    val timeIn: String = "",
    val timeOut: String = "",
    val duration: String = "",
    val isCurrentlyInSchool: Boolean = false,
    val rawDate: String = ""
)

@Serializable
data class EmiasRecord(
    @SerialName("id")
    val id: String = "",
    @SerialName("certificateNumber")
    val certificateNumber: String = "",
    @SerialName("clinicName")
    val clinicName: String = "",
    @SerialName("startDate")
    val startDate: String = "",
    @SerialName("endDate")
    val endDate: String = "",
    @SerialName("diagnosis")
    val diagnosis: String = "",
    @SerialName("physicalCultureExemptionUntil")
    val physicalCultureExemptionUntil: String = "",
    @SerialName("status")
    val status: String = "Действительна"
)

object MarkDateFormatter {
    private val RUSSIAN_MONTHS_GENITIVE = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )

    fun formatDateTime(isoDateStr: String?): String {
        if (isoDateStr.isNullOrBlank()) return ""
        return try {
            val clean = isoDateStr.substringBefore("+").substringBefore("Z").replace(" ", "T")
            val parts = clean.split("T")
            val datePart = parts[0]
            val timePart = if (parts.size > 1) parts[1] else "00:00:00"

            val timeSubparts = timePart.split(":")
            val hours = timeSubparts.getOrNull(0) ?: "00"
            val minutes = timeSubparts.getOrNull(1) ?: "00"
            val seconds = timeSubparts.getOrNull(2) ?: "00"

            val parsedDate = runCatching { LocalDate.parse(datePart) }.getOrNull()
            val dateFormatted = if (parsedDate != null) {
                "${parsedDate.dayOfMonth} ${RUSSIAN_MONTHS_GENITIVE[parsedDate.monthNumber - 1]} ${parsedDate.year}"
            } else {
                datePart
            }

            if (seconds == "00") {
                "$dateFormatted, $hours:$minutes"
            } else {
                "$dateFormatted, $hours:$minutes:$seconds"
            }
        } catch (_: Exception) {
            isoDateStr
        }
    }
}

// ======================== Periods & Vacations ========================

@Serializable
data class PeriodScheduleItemDTO(
    @SerialName("date") val date: String = "",
    @SerialName("type") val type: String = "workday", // "workday", "vacation", "holiday"
    @SerialName("title") val title: String = ""
)

@Serializable
data class CorePeriodsScheduleWrapperDTO(
    @SerialName("periods") val periods: List<CorePeriodItemDTO>? = null
)

@Serializable
data class CorePeriodItemDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("begin_date") val beginDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("is_vacation") val isVacation: Boolean? = false
)

@Serializable
data class VacationPeriodInfo(
    val title: String,
    val startDate: String,
    val endDate: String,
    val daysTotal: Int,
    val isCurrent: Boolean = false,
    val isUpcoming: Boolean = false,
    val daysUntilStart: Int? = null
)

// ======================== Portfolio & Olympiads ========================

@Serializable
data class PortfolioRewardResponse(
    @SerialName("result") val result: String? = null,
    @SerialName("data") val data: List<PortfolioRewardDTO>? = null
)

@Serializable
data class PortfolioRewardDTO(
    @SerialName("id") val id: Long = 0L,
    @SerialName("name") val name: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("rewardNumber") val rewardNumber: String? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("category") val category: PortfolioNamedItemDTO? = null,
    @SerialName("subcategory") val subcategory: PortfolioNamedItemDTO? = null,
    @SerialName("levelReward") val levelReward: PortfolioNamedItemDTO? = null,
    @SerialName("rewardType") val rewardType: PortfolioNamedItemDTO? = null,
    @SerialName("statusReward") val statusReward: PortfolioNamedItemDTO? = null,
    @SerialName("source") val source: PortfolioNamedItemDTO? = null,
    @SerialName("entityType") val entityType: String? = null,
    @SerialName("entityId") val entityId: String? = null,
    @SerialName("fileReferences") val fileReferences: List<PortfolioFileRefDTO>? = null
)

@Serializable
data class PortfolioEventResponse(
    @SerialName("result") val result: String? = null,
    @SerialName("data") val data: List<PortfolioEventDTO>? = null
)

@Serializable
data class PortfolioEventDTO(
    @SerialName("id") val id: Long = 0L,
    @SerialName("name") val name: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("typeCode") val typeCode: Int? = null,
    @SerialName("entityTypeCode") val entityTypeCode: Int? = null,
    @SerialName("startDate") val startDate: String? = null,
    @SerialName("endDate") val endDate: String? = null,
    @SerialName("category") val category: PortfolioNamedItemDTO? = null,
    @SerialName("subcategory") val subcategory: String? = null,
    @SerialName("levelEvent") val levelEvent: PortfolioNamedItemDTO? = null,
    @SerialName("levelOlympiad") val levelOlympiad: PortfolioNamedItemDTO? = null,
    @SerialName("format") val format: PortfolioNamedItemDTO? = null,
    @SerialName("source") val source: PortfolioNamedItemDTO? = null,
    @SerialName("organizators") val organizators: String? = null,
    @SerialName("profile") val profile: String? = null,
    @SerialName("location") val location: String? = null,
    @SerialName("locationName") val locationName: String? = null,
    @SerialName("stageEvent") val stageEvent: String? = null,
    @SerialName("result") val result: String? = null,
    @SerialName("maxScore") val maxScore: Int? = null,
    @SerialName("olympiadResult") val olympiadResult: List<OlympiadResultDTO>? = null,
    @SerialName("subjects") val subjects: List<PortfolioNamedItemDTO>? = null,
    @SerialName("fileReferences") val fileReferences: List<PortfolioFileRefDTO>? = null
)

@Serializable
data class OlympiadResultDTO(
    @SerialName("contestScoreId") val contestScoreId: Long? = null,
    @SerialName("olympiadTypeCode") val olympiadTypeCode: Int? = null,
    @SerialName("nameContest") val nameContest: String? = null,
    @SerialName("contestScore") val contestScore: Double? = null,
    @SerialName("maxContestScore") val maxContestScore: Double? = null
)

@Serializable
data class PortfolioFileRefDTO(
    @SerialName("id") val id: Long = 0L,
    @SerialName("name") val name: String = "",
    @SerialName("deleted") val deleted: Boolean? = null
)

@Serializable
data class PortfolioNamedItemDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("code") val code: Int? = null,
    @SerialName("value") val value: String? = null
)

@Serializable
data class PortfolioFileAttachment(
    val id: Long = 0L,
    val name: String = ""
)

@Serializable
data class OlympiadStageResult(
    val name: String = "",
    val score: Double = 0.0,
    val maxScore: Double = 0.0
)

@Serializable
data class PortfolioAchievementItem(
    val id: Long = 0L,
    val title: String = "",
    val category: String = "Достижение",
    val subcategory: String = "",
    val level: String = "Школьный",
    val type: String = "Награда",
    val date: String = "",
    val endDate: String = "",
    val organization: String = "",
    val description: String = "",
    val format: String = "",
    val profile: String = "",
    val stageEvent: String = "",
    val location: String = "",
    val resultText: String = "",
    val rewardName: String = "",
    val rewardNumber: String = "",
    val statusReward: String = "",
    val isVerified: Boolean = false,
    val isOlympiad: Boolean = false,
    val entityType: String = "",
    val subjects: List<String> = emptyList(),
    val olympiadResults: List<OlympiadStageResult> = emptyList(),
    val score: Double? = null,
    val maxScore: Double? = null,
    val files: List<PortfolioFileAttachment> = emptyList()
)

@Serializable
data class PortfolioItemDetailResponse(
    @SerialName("result") val result: String? = null,
    @SerialName("data") val data: PortfolioItemDetailDTO? = null
)

@Serializable
data class PortfolioItemDetailDTO(
    @SerialName("id") val id: Long = 0L,
    @SerialName("name") val name: String? = null,
    @SerialName("entityType") val entityType: String? = null,
    @SerialName("entityName") val entityName: String? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("startDate") val startDate: String? = null,
    @SerialName("endDate") val endDate: String? = null,
    @SerialName("creationDate") val creationDate: String? = null,
    @SerialName("editDate") val editDate: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("rewardNumber") val rewardNumber: String? = null,
    @SerialName("organizators") val organizators: String? = null,
    @SerialName("location") val location: String? = null,
    @SerialName("eventNumber") val eventNumber: String? = null,
    @SerialName("stageEvent") val stageEvent: String? = null,
    @SerialName("stageStartDate") val stageStartDate: String? = null,
    @SerialName("stageEndDate") val stageEndDate: String? = null,
    @SerialName("actionStage") val actionStage: String? = null,
    @SerialName("actionDate") val actionDate: String? = null,
    @SerialName("participantNumber") val participantNumber: String? = null,
    @SerialName("subcategory") val subcategory: String? = null,
    @SerialName("level") val level: String? = null,
    @SerialName("levelOlympiad") val levelOlympiad: String? = null,
    @SerialName("disciplines") val disciplines: String? = null,
    @SerialName("format") val format: String? = null,
    @SerialName("profile") val profile: String? = null,
    @SerialName("result") val result: String? = null,
    @SerialName("maxScore") val maxScore: Double? = null,
    @SerialName("source") val source: PortfolioNamedItemDTO? = null,
    @SerialName("olympiadResult") val olympiadResult: List<OlympiadResultDTO>? = null,
    @SerialName("fileReferences") val fileReferences: List<PortfolioFileRefDTO>? = null
)

@Serializable
data class PortfolioDiagnosticGroupedResponse(
    @SerialName("result") val result: String? = null,
    @SerialName("data") val data: List<PortfolioDiagnosticGroupDTO>? = null
)

@Serializable
data class PortfolioDiagnosticGroupDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("subject") val subject: PortfolioNamedItemDTO? = null,
    @SerialName("subjectName") val subjectName: String? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("resultValue") val resultValue: String? = null,
    @SerialName("maxResultValue") val maxResultValue: String? = null,
    @SerialName("percent") val percent: Int? = null,
    @SerialName("level") val level: String? = null
)

@Serializable
data class PortfolioDiagnosticRatingResponse(
    @SerialName("result") val result: String? = null,
    @SerialName("data") val data: List<PortfolioDiagnosticYearDTO>? = null
)

@Serializable
data class PortfolioDiagnosticYearDTO(
    @SerialName("learningYear") val learningYear: String? = null,
    @SerialName("independentDiagnosticRating") val independentDiagnosticRating: List<IndependentDiagnosticRatingDTO>? = null
)

@Serializable
data class IndependentDiagnosticRatingDTO(
    @SerialName("workId") val workId: Long? = null,
    @SerialName("subject") val subject: String? = null,
    @SerialName("maxResult") val maxResult: Double? = null,
    @SerialName("ratingRegion") val ratingRegion: DiagnosticRatingScopeDTO? = null,
    @SerialName("ratingSchool") val ratingSchool: DiagnosticRatingScopeDTO? = null,
    @SerialName("ratingClass") val ratingClass: DiagnosticRatingScopeDTO? = null
)

@Serializable
data class DiagnosticRatingScopeDTO(
    @SerialName("studentPlace") val studentPlace: Int? = null,
    @SerialName("studentResultMarkValue") val studentResultMarkValue: Int? = null,
    @SerialName("studentResult") val studentResult: Double? = null,
    @SerialName("studentLevel") val studentLevel: String? = null,
    @SerialName("diagnosticMaxResult") val diagnosticMaxResult: String? = null,
    @SerialName("diagnosticPercentLowerOthers") val diagnosticPercentLowerOthers: Double? = null,
    @SerialName("firstPlaceResult") val firstPlaceResult: Double? = null,
    @SerialName("firstDiagnosticExecutionResultMarkValue") val firstPlaceMarkValue: Int? = null
)

@Serializable
data class PortfolioDiagnosticItem(
    val id: Long = 0L,
    val learningYear: String = "",
    val subject: String = "",
    val resultMark: Int = 0,
    val maxResult: Double = 100.0,
    val percent: Double = 0.0,
    val level: String = "",
    val classPlace: Int? = null,
    val classBetterThan: Double? = null,
    val schoolPlace: Int? = null,
    val schoolBetterThan: Double? = null,
    val regionPlace: Int? = null,
    val regionBetterThan: Double? = null,
    val firstPlacePercent: Double? = null
)

@Serializable
data class RoundingLimitsDTO(
    @SerialName("rounding_limits_for_estimates_for_2") val for2: Double? = null,
    @SerialName("rounding_limits_for_estimates_for_3") val for3: Double? = null,
    @SerialName("rounding_limits_for_estimates_for_4") val for4: Double? = null,
    @SerialName("rounding_limits_for_estimates_for_5") val for5: Double? = null,
    @SerialName("rounding_limits_for_estimates_for_approve") val forApprove: Double? = null
)

@Serializable
data class RoundingLimits(
    val two: Double = 0.0,
    val three: Double = 2.60,
    val four: Double = 3.60,
    val five: Double = 4.60,
    val isFromServer: Boolean = false,
    val isManualOverride: Boolean = false
) {
    fun resolveFinalMark(average: Double): Int {
        if (average <= 0.0) return 0
        return when {
            average >= five -> 5
            average >= four -> 4
            average >= three -> 3
            else -> 2
        }
    }

    fun thresholdFor(mark: Int): Double = when (mark) {
        5 -> five
        4 -> four
        3 -> three
        else -> two
    }
}

// ======================== Exams & GIA (ЕГЭ / ОГЭ / ГВЭ) ========================

@Serializable
data class GovExamResponse(
    @SerialName("result") val result: String? = null,
    @SerialName("data") val data: List<GovExamDTO>? = null
)

@Serializable
data class GovExamDTO(
    @SerialName("id") val id: Long = 0L,
    @SerialName("examsId") val examsId: Long? = null,
    @SerialName("name") val name: String = "",
    @SerialName("date") val date: String? = null,
    @SerialName("formaGia") val formaGia: String? = null,
    @SerialName("approbation") val approbation: Boolean? = null,
    @SerialName("subjectID") val subjectId: Long? = null,
    @SerialName("normalizedMarkValue") val normalizedMarkValue: String? = null,
    @SerialName("normalizedMarkBasis") val normalizedMarkBasis: String? = null,
    @SerialName("primaryMarkValue") val primaryMarkValue: Int? = null,
    @SerialName("primaryMarkBasis") val primaryMarkBasis: Int? = null,
    @SerialName("positiveResultThreshold") val positiveResultThreshold: Int? = null,
    @SerialName("percentMarkValue") val percentMarkValue: Int? = null,
    @SerialName("isCredit") val isCredit: Int? = null,
    @SerialName("timeStamp") val timeStamp: Long? = null,
    @SerialName("examResult") val examResult: GovExamResultDTO? = null
)

@Serializable
data class GovExamResultDTO(
    @SerialName("variant") val variant: Int? = null,
    @SerialName("scoreA") val scoreA: Int? = null,
    @SerialName("scoreB") val scoreB: Int? = null,
    @SerialName("scoreC") val scoreC: Int? = null,
    @SerialName("scoreD") val scoreD: Int? = null,
    @SerialName("url") val url: String? = null
)

@Serializable
data class GovExamItem(
    val id: Long = 0L,
    val examsId: Long = 0L,
    val name: String = "",
    val date: String = "",
    val formaGia: String = "",
    val isApprobation: Boolean = false,
    val subjectId: Long = 0L,
    val normalizedMarkValue: String = "",
    val normalizedMarkBasis: String = "",
    val primaryMarkValue: Int? = null,
    val primaryMarkBasis: Int? = null,
    val positiveResultThreshold: Int = 0,
    val percentMarkValue: Int? = null,
    val isCredit: Boolean = false,
    val variant: Int? = null,
    val scoreA: Int? = null,
    val scoreB: Int? = null,
    val scoreC: Int? = null,
    val scoreD: Int? = null,
    val resultUrl: String? = null,
    val isMandatory: Boolean = false
) {
    val tagLabel: String
        get() = when {
            formaGia.equals("ОГЭ", ignoreCase = true) && isApprobation -> "Пробный ОГЭ"
            formaGia.equals("ЕГЭ", ignoreCase = true) && isApprobation -> "Пробный ЕГЭ"
            formaGia.isNotBlank() -> formaGia
            else -> "Другое"
        }

    val numericMark: Int?
        get() = normalizedMarkValue.toIntOrNull()

    val numericBasis: Int?
        get() = normalizedMarkBasis.toIntOrNull()
}

@Serializable
data class EgeOgeLevelDTO(
    @SerialName("levelId") val levelId: Int? = null,
    @SerialName("levelName") val levelName: String? = null,
    @SerialName("exam") val exam: List<EgeOgeExamDTO>? = null
)

@Serializable
data class EgeOgeExamDTO(
    @SerialName("examId") val examId: Long = 0L,
    @SerialName("examName") val examName: String = "",
    @SerialName("examRequired") val examRequired: Boolean? = null,
    @SerialName("levelName") val levelName: String? = null,
    @SerialName("tasks") val tasks: List<EgeOgeTaskDTO>? = null
)

@Serializable
data class EgeOgeSubjectDetailDTO(
    @SerialName("examId") val examId: Long? = null,
    @SerialName("examName") val examName: String? = null,
    @SerialName("tasks") val tasks: List<EgeOgeTaskDTO>? = null,
    @SerialName("materials") val materials: List<EgeOgeMaterialRefDTO>? = null
)

@Serializable
data class EgeOgeTaskDTO(
    @SerialName("taskId") val taskId: Long? = null,
    @SerialName("id") val id: Long? = null,
    @SerialName("taskNumber") val taskNumber: Int? = null,
    @SerialName("number") val number: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("description") val description: String? = null
) {
    val effectiveId: Long
        get() = taskId ?: id ?: 0L
    val effectiveTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Задание ${taskNumber ?: number ?: effectiveId}"
}

@Serializable
data class EgeOgeTaskMaterialsDTO(
    @SerialName("taskNumber") val taskNumber: Int? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("videoMaterials") val videoMaterials: List<EgeOgeMaterialRefDTO>? = null,
    @SerialName("workbookMaterial") val workbookMaterial: EgeOgeMaterialRefDTO? = null,
    @SerialName("executionMaterial") val executionMaterial: EgeOgeMaterialRefDTO? = null,
    @SerialName("testMaterials") val testMaterials: List<EgeOgeMaterialRefDTO>? = null
)

@Serializable
data class EgeOgeMaterialRefDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("materialId") val materialId: Long? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("url") val url: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("materialType") val materialType: String? = null
) {
    val effectiveId: Long
        get() = materialId ?: id ?: 0L
    val effectiveTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Материал"
}

@Serializable
data class EgeOgePreviewResponse(
    @SerialName("url") val url: String? = null,
    @SerialName("previewUrl") val previewUrl: String? = null
)

@Serializable
data class FeedEventItem(
    val id: String = "",
    val eventType: String = "",
    val category: String = "Событие",
    val actionLabel: String = "Добавлено",
    val subjectName: String = "",
    val teacherName: String = "",
    val datetime: String = "",
    val formattedTime: String = "",
    val description: String = "",
    val markValue: String? = null,
    val oldMarkValue: String? = null,
    val markWeight: Double = 1.0,
    val isPoint: Boolean = false,
    val controlFormName: String? = null,
    val preparedForDate: String? = null
)

@Serializable
data class CircleSearchLimit(
    @SerialName("minValue") val minValue: Int = 1,
    @SerialName("maxValue") val maxValue: Int = 25
)

@Serializable
data class CircleSearchRequest(
    @SerialName("searchString") val searchString: String? = null,
    @SerialName("searchResultLimit") val searchResultLimit: CircleSearchLimit = CircleSearchLimit(1, 25),
    @SerialName("isOpen") val isOpen: Boolean? = null,
    @SerialName("excludeScheduleSlots") val excludeScheduleSlots: Boolean = false
)

@Serializable
data class CircleSearchResponse(
    @SerialName("searchState") val searchState: Int = 0,
    @SerialName("searchMessage") val searchMessage: String? = null,
    @SerialName("totalRowCount") val totalRowCount: Int = 0,
    @SerialName("countOfMatchesToCondition") val countOfMatchesToCondition: Int = 0,
    @SerialName("searchResItems") val searchResItems: List<CircleItem> = emptyList()
)

@Serializable
data class CircleAgeRange(
    @SerialName("minValue") val minValue: Int? = null,
    @SerialName("maxValue") val maxValue: Int? = null
)

@Serializable
data class CircleResourceContact(
    @SerialName("name") val name: String? = null,
    @SerialName("position") val position: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("email") val email: String? = null
)

@Serializable
data class CircleOrganization(
    @SerialName("name") val name: String? = null,
    @SerialName("inn") val inn: String? = null
)

@Serializable
data class CircleAddress(
    @SerialName("fullAddress") val fullAddress: String? = null
)

@Serializable
data class CirclePlaceService(
    @SerialName("placeServiceId") val placeServiceId: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("address") val address: CircleAddress? = null
)

@Serializable
data class CircleLearnSchedule(
    @SerialName("scheduleString") val scheduleString: String? = null
)

@Serializable
data class CircleServiceClass(
    @SerialName("serviceClassId") val serviceClassId: Long? = null,
    @SerialName("serviceClassCode") val serviceClassCode: String? = null,
    @SerialName("serviceClassName") val serviceClassName: String? = null,
    @SerialName("teacher") val teacher: String? = null,
    @SerialName("learnSchedule") val learnSchedule: List<CircleLearnSchedule> = emptyList()
)

@Serializable
data class CircleSlot(
    @SerialName("slotId") val slotId: String? = null,
    @SerialName("volume") val volume: Int? = null,
    @SerialName("volumeUsed") val volumeUsed: Int? = null,
    @SerialName("serviceClass") val serviceClass: CircleServiceClass? = null
)

@Serializable
data class CirclePayment(
    @SerialName("sumPerPeriod") val sumPerPeriod: Double? = null,
    @SerialName("sumPerLesson") val sumPerLesson: Double? = null
)

@Serializable
data class CircleDuration(
    @SerialName("years") val years: Int? = null,
    @SerialName("months") val months: Int? = null,
    @SerialName("weeks") val weeks: Int? = null,
    @SerialName("days") val days: Int? = null
)

@Serializable
data class CircleItem(
    @SerialName("serviceId") val serviceId: Long = 0L,
    @SerialName("isOpen") val isOpen: Boolean = false,
    @SerialName("classificatorName") val classificatorName: String? = null,
    @SerialName("programmShortName") val programmShortName: String? = null,
    @SerialName("programmService") val programmService: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("educationType") val educationType: String? = null,
    @SerialName("programmLevel") val programmLevel: String? = null,
    @SerialName("typeFinancing") val typeFinancing: Int = 0,
    @SerialName("financingDescription") val financingDescription: String? = null,
    @SerialName("scheduleOfService") val scheduleOfService: String? = null,
    @SerialName("availablePlaces") val availablePlaces: Int = 0,
    @SerialName("ageMale") val ageMale: CircleAgeRange? = null,
    @SerialName("ageFemale") val ageFemale: CircleAgeRange? = null,
    @SerialName("organizationResourceType") val contacts: List<CircleResourceContact> = emptyList(),
    @SerialName("organization") val organization: CircleOrganization? = null,
    @SerialName("placeService") val placeService: CirclePlaceService? = null,
    @SerialName("slots") val slots: List<CircleSlot> = emptyList(),
    @SerialName("payment") val payment: CirclePayment? = null,
    @SerialName("duration") val duration: CircleDuration? = null
)

@Serializable
data class AeGroupItem(
    val id: Long = 0L,
    val name: String = "",
    val organizationName: String = "",
    val address: String = "",
    val teacherName: String = "",
    val scheduleText: String = ""
)

@Serializable
enum class DashboardBlockType(
    val title: String,
    val subtitle: String,
    val isCompact: Boolean,
    val collegeOnly: Boolean = false
) {
    PROFILE_HEADER("Профиль", "Имя, класс и учебное заведение", isCompact = false),
    GPA_CARD("Средний балл", "Текущий средний балл и переход к оценкам", isCompact = true),
    MEALS_CARD("Москвёнок", "Баланс карты питания", isCompact = true),
    COLLEGE_STUDENT_CARD("Студенческий", "QR-код и номер билета", isCompact = true, collegeOnly = true),
    COLLEGE_GRADEBOOK_CARD("Зачётка", "Аттестация и ГИА", isCompact = true, collegeOnly = true),
    RECENT_MARKS("Последние оценки", "Горизонтальная лента с указанием предмета", isCompact = false),
    SCHEDULE("Расписание", "Уроки на сегодня и завтра", isCompact = false),
    HOMEWORK("Домашние задания", "Ближайшие невыполненные задания", isCompact = false),
    VACATIONS("Каникулы", "Ближайший период отдыха", isCompact = false);

    companion object {
        fun defaultOrder(isCollegeRegion: Boolean): List<DashboardBlockType> = buildList {
            add(PROFILE_HEADER)
            add(GPA_CARD)
            add(MEALS_CARD)
            if (isCollegeRegion) {
                add(COLLEGE_STUDENT_CARD)
                add(COLLEGE_GRADEBOOK_CARD)
            }
            add(SCHEDULE)
            add(HOMEWORK)
            add(VACATIONS)
        }
    }
}
