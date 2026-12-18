package ru.mesh.expressive.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearsUntil
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.util.RegionDiagnosticsLog

@Serializable
data class EpguStudentInfoDto(
    @SerialName("student_id") val studentId: String = "",
    @SerialName("kid_id") val kidId: String? = null,
    @SerialName("student_oid") val studentOid: String? = null,
    @SerialName("student_last_name") val lastName: String? = null,
    @SerialName("student_first_name") val firstName: String? = null,
    @SerialName("student_middle_name") val middleName: String? = null,
    @SerialName("student_gender") val gender: String? = null,
    @SerialName("student_birth_date") val birthDate: String? = null,
    @SerialName("permission_mark") val permissionMark: Boolean? = null,
    @SerialName("trusted") val trusted: Boolean? = null,
    @SerialName("disabled") val disabled: Boolean? = null,
    @SerialName("student_region") val region: String? = null,
    @SerialName("student_region_active") val regionActive: Boolean? = null,
    @SerialName("mdm_id") val mdmId: String? = null,
    @SerialName("vk_id") val vkId: String? = null,
    @SerialName("student_college_region") val collegeRegion: String? = null,
    @SerialName("student_college_region_active") val collegeRegionActive: Boolean? = null,
    @SerialName("mdm_universal_id") val mdmUniversalId: String? = null,
    @SerialName("empty_snils") val emptySnils: Boolean? = null
)

@Serializable
data class EpguWelcomeRequest(
    @SerialName("student_id") val studentId: String,
    @SerialName("region") val region: String,
    @SerialName("student_type") val studentType: String = "school"
)

@Serializable
data class EpguWelcomeResponse(
    @SerialName("mdm_id") val mdmId: String? = null,
    @SerialName("mdm_universal_id") val mdmUniversalId: String? = null
)

@Serializable
data class EpguRegionModelDto(
    @SerialName("regionname") val regionName: String? = null,
    @SerialName("regioncode") val regionCode: String? = null,
    @SerialName("mdmcode") val mdmCode: String? = null,
    @SerialName("enabled") val enabled: Boolean? = null,
    @SerialName("collegeEnabled") val collegeEnabled: Boolean? = null
)

@Serializable
data class EpguDetectRegionResponse(
    @SerialName("code") val code: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("path") val path: String? = null,
    @SerialName("codes") val codes: List<String>? = null,
    @SerialName("timeZone") val timeZone: String? = null,
    @SerialName("detectedBy") val detectedBy: String? = null
)

@Serializable
data class EpguEsiaAvatarResponse(
    @SerialName("url") val url: String? = null
)

@Serializable
data class EpguEsiaProfileResponse(
    @SerialName("avatarUuid") val avatarUuid: String? = null,
    @SerialName("birthDate") val birthDate: String? = null,
    @SerialName("birthPlace") val birthPlace: String? = null,
    @SerialName("firstName") val firstName: String? = null,
    @SerialName("gender") val gender: String? = null,
    @SerialName("lastName") val lastName: String? = null,
    @SerialName("middleName") val middleName: String? = null,
    @SerialName("regCtxCfmSte") val regCtxCfmSte: String? = null,
    @SerialName("trusted") val trusted: Boolean? = null
)

@Serializable
data class EpguCurrentYearDto(
    @SerialName("current_year") val currentYear: Int = 2026
)

object EpguDatamartRequestSerializer : KSerializer<EpguDatamartRequest> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("EpguDatamartRequest") {
        element<String>("obj_type")
        element<String>("student_id")
        element<String?>("interval_id", isOptional = true)
        element<String?>("hash")
    }

    override fun serialize(encoder: Encoder, value: EpguDatamartRequest) {
        val jsonEncoder = encoder as? JsonEncoder
        if (jsonEncoder != null) {
            val obj = buildJsonObject {
                put("obj_type", JsonPrimitive(value.objType))
                put("student_id", JsonPrimitive(value.studentId))
                value.intervalId?.takeIf { it.isNotBlank() }?.let { put("interval_id", JsonPrimitive(it)) }
                put("hash", if (value.hash != null) JsonPrimitive(value.hash) else JsonNull)
            }
            jsonEncoder.encodeJsonElement(obj)
        } else {
            val composite = encoder.beginStructure(descriptor)
            composite.encodeStringElement(descriptor, 0, value.objType)
            composite.encodeStringElement(descriptor, 1, value.studentId)
            if (!value.intervalId.isNullOrBlank()) {
                composite.encodeStringElement(descriptor, 2, value.intervalId)
            }
            composite.encodeSerializableElement(descriptor, 3, String.serializer().nullable, value.hash)
            composite.endStructure(descriptor)
        }
    }

    override fun deserialize(decoder: Decoder): EpguDatamartRequest {
        val elem = (decoder as io.ktor.utils.io.errors.IOException?)?.let { null }
        val jsonDecoder = decoder as kotlinx.serialization.json.JsonDecoder
        val obj = jsonDecoder.decodeJsonElement() as JsonObject
        return EpguDatamartRequest(
            objType = (obj["obj_type"] as? JsonPrimitive)?.content ?: "",
            studentId = (obj["student_id"] as? JsonPrimitive)?.content ?: "",
            intervalId = (obj["interval_id"] as? JsonPrimitive)?.content,
            hash = (obj["hash"] as? JsonPrimitive)?.takeIf { it != JsonNull }?.content
        )
    }
}

@Serializable(with = EpguDatamartRequestSerializer::class)
data class EpguDatamartRequest(
    @SerialName("obj_type") val objType: String,
    @SerialName("student_id") val studentId: String,
    @SerialName("interval_id") val intervalId: String? = null,
    @SerialName("hash") val hash: String? = null
)

@Serializable
data class EpguDatamartResponse(
    @SerialName("obj_type") val objType: String = "",
    @SerialName("student_id") val studentId: String = "",
    @SerialName("interval_id") val intervalId: String = "",
    @SerialName("hash") val hash: String? = null,
    @SerialName("prev_hash") val prevHash: String? = null,
    @SerialName("data_status") val dataStatus: String? = null,
    @SerialName("data") val data: List<JsonObject>? = null
)

@Serializable
data class EpguClassDto(
    @SerialName("class_id") val classId: String? = null,
    @SerialName("academ_year") val academYear: Int? = null,
    @SerialName("class_num") val classNum: Int? = null,
    @SerialName("class_letter") val classLetter: String? = null,
    @SerialName("school_id") val schoolId: String? = null,
    @SerialName("diary_id") val diaryId: String? = null,
    @SerialName("periods") val periods: List<EpguPeriodDto>? = null
)

@Serializable
data class EpguPeriodDto(
    @SerialName("period_id") val periodId: String? = null,
    @SerialName("period_num") val periodNum: Int? = null,
    @SerialName("period_type_value") val periodTypeValue: String? = null,
    @SerialName("period_start_date") val periodStartDate: String? = null,
    @SerialName("period_end_date") val periodEndDate: String? = null,
    @SerialName("period_is_study") val periodIsStudy: Boolean? = null
)

@Serializable
data class EpguLessonDto(
    @SerialName("lesson_id") val lessonId: String? = null,
    @SerialName("theme") val theme: String? = null,
    @SerialName("subject_id") val subjectId: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("room") val room: String? = null,
    @SerialName("start_datetime") val startDatetime: String? = null,
    @SerialName("end_datetime") val endDatetime: String? = null,
    @SerialName("is_distant") val isDistant: Boolean? = null,
    @SerialName("link") val link: String? = null,
    @SerialName("firstname") val firstName: String? = null,
    @SerialName("lastname") val lastName: String? = null,
    @SerialName("patronymic") val patronymic: String? = null,
    @SerialName("teacher_id") val teacherId: String? = null,
    @SerialName("lesson_type") val lessonType: Int? = null,
    @SerialName("skipping_id") val skippingId: String? = null,
    @SerialName("skip_date") val skipDate: String? = null,
    @SerialName("type_value") val typeValue: Int? = null,
    @SerialName("create_datetime") val createDatetime: String? = null,
    @SerialName("active") val active: Boolean? = null
)

@Serializable
data class EpguNestedMarkDto(
    @SerialName("student_id") val studentId: String? = null,
    @SerialName("mark_value1") val markValue1: String? = null,
    @SerialName("mark_value2") val markValue2: String? = null,
    @SerialName("weight") val weight: String? = null
)

@Serializable
data class EpguMarkDto(
    @SerialName("marks_id") val marksId: String? = null,
    @SerialName("student_id") val studentId: String? = null,
    @SerialName("period_id") val periodId: String? = null,
    @SerialName("lesson_id") val lessonId: String? = null,
    @SerialName("subject_id") val subjectId: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("mark_date") val markDate: String? = null,
    @SerialName("correction_maybe") val correctionMaybe: Int? = null,
    @SerialName("correction_date") val correctionDate: String? = null,
    @SerialName("work_kind") val workKind: String? = null,
    @SerialName("work_name") val workName: String? = null,
    @SerialName("students_test") val studentsTest: List<EpguNestedMarkDto>? = null,
    @SerialName("mark_value1") val markValue1: String? = null,
    @SerialName("mark_value2") val markValue2: String? = null,
    @SerialName("weight") val weight: String? = null,
    @SerialName("work_type_value") val workTypeValue: Int? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("create_datetime") val createDatetime: String? = null
)

@Serializable
data class EpguPeriodMarkDto(
    @SerialName("class_id") val classId: String? = null,
    @SerialName("academ_year") val academYear: Int? = null,
    @SerialName("periods") val periods: List<EpguPeriodMarkItemDto>? = null
)

@Serializable
data class EpguPeriodMarkItemDto(
    @SerialName("period_id") val periodId: String? = null,
    @SerialName("period_num") val periodNum: Int? = null,
    @SerialName("period_type_value") val periodTypeValue: String? = null,
    @SerialName("period_start_date") val periodStartDate: String? = null,
    @SerialName("period_end_date") val periodEndDate: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("fact") val fact: String? = null,
    @SerialName("recent_plan") val recentPlan: String? = null,
    @SerialName("class_num") val classNum: Int? = null
)

@Serializable
data class EpguYearMarkDto(
    @SerialName("class_id") val classId: String? = null,
    @SerialName("academ_year") val academYear: Int? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("fact") val fact: String? = null,
    @SerialName("recent_plan") val recentPlan: String? = null,
    @SerialName("final_fact") val finalFact: String? = null
)

@Serializable
data class EpguHomeworkAttachmentDto(
    @SerialName("id") val id: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("size") val size: Double? = null,
    @SerialName("link") val link: String? = null
)

@Serializable
data class EpguHomeworkMaterialDto(
    @SerialName("id") val id: String? = null,
    @SerialName("material_name") val materialName: String? = null,
    @SerialName("active") val active: Boolean? = null,
    @SerialName("material_url") val materialUrl: String? = null
)

@Serializable
data class EpguHomeworkDto(
    @SerialName("homeworks_id") val homeworksId: String? = null,
    @SerialName("subject_id") val subjectId: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("plan_ready_date") val planReadyDate: String? = null,
    @SerialName("issue_lesson_id") val issueLessonId: String? = null,
    @SerialName("ready_lesson_id") val readyLessonId: String? = null,
    @SerialName("create_datetime") val createDatetime: String? = null,
    @SerialName("additional_content") val additionalContent: List<EpguHomeworkMaterialDto>? = null,
    @SerialName("materials") val materials: List<EpguHomeworkAttachmentDto>? = null
)

@Serializable
data class EpguAgreeParticipationRequest(
    @SerialName("student_id") val studentId: String,
    @SerialName("prn_mark") val prnMark: Boolean = true
)

@Serializable
data class EpguHomeworkCompleteItem(
    @SerialName("homework_id") val homeworkId: String,
    @SerialName("interval_id") val intervalId: String,
    @SerialName("completed") val completed: Boolean? = null,
    @SerialName("complete_datetime") val completeDatetime: String? = null
)

@Serializable
data class EpguHomeworkCompleteRequest(
    @SerialName("student_id") val studentId: String,
    @SerialName("homeworks") val homeworks: List<JsonElement>
)

@Serializable
data class EpguCollegeLessonDto(
    @SerialName("lesson_id") val lessonId: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("room") val room: String? = null,
    @SerialName("start_datetime") val startDatetime: String? = null,
    @SerialName("end_datetime") val endDatetime: String? = null,
    @SerialName("is_distant") val isDistant: Boolean? = null,
    @SerialName("link") val link: String? = null,
    @SerialName("firstname") val firstName: String? = null,
    @SerialName("lastname") val lastName: String? = null,
    @SerialName("patronymic") val patronymic: String? = null,
    @SerialName("lesson_type") val lessonType: Int? = null,
    @SerialName("skipping_id") val skippingId: String? = null,
    @SerialName("skip_date") val skipDate: String? = null,
    @SerialName("create_datetime") val createDatetime: String? = null,
    @SerialName("active") val active: Boolean? = null,
    @SerialName("room_id") val roomId: String? = null,
    @SerialName("campus_id") val campusId: String? = null,
    @SerialName("campus_name") val campusName: String? = null,
    @SerialName("campus_address") val campusAddress: String? = null,
    @SerialName("participants_type") val participantsType: String? = null,
    @SerialName("skip_lesson") val skipLesson: Boolean? = null,
    @SerialName("skip_respectful") val skipRespectful: Boolean? = null
)

@Serializable
data class EpguCollegeHomeworkDto(
    @SerialName("homeworks_id") val homeworksId: String? = null,
    @SerialName("issue_lesson_id") val issueLessonId: String? = null,
    @SerialName("ready_lesson_id") val readyLessonId: String? = null,
    @SerialName("issue_date") val issueDate: String? = null,
    @SerialName("plan_ready_date") val planReadyDate: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("subject_id") val subjectId: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("teacher_id") val teacherId: String? = null,
    @SerialName("firstname") val firstName: String? = null,
    @SerialName("lastname") val lastName: String? = null,
    @SerialName("patronymic") val patronymic: String? = null,
    @SerialName("lesson_type") val lessonType: Int? = null,
    @SerialName("materials") val materials: List<EpguHomeworkAttachmentDto>? = null,
    @SerialName("create_datetime") val createDatetime: String? = null
)

@Serializable
data class EpguCollegeMarkDto(
    @SerialName("marks_id") val marksId: String? = null,
    @SerialName("student_id") val studentId: String? = null,
    @SerialName("period_id") val periodId: String? = null,
    @SerialName("lesson_id") val lessonId: String? = null,
    @SerialName("teacher_id") val teacherId: String? = null,
    @SerialName("firstname") val firstName: String? = null,
    @SerialName("lastname") val lastName: String? = null,
    @SerialName("patronymic") val patronymic: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("mark_date") val markDate: String? = null,
    @SerialName("mark_value1") val markValue1: String? = null,
    @SerialName("work_type_value") val workTypeValue: Int? = null,
    @SerialName("practic_type") val practicType: String? = null,
    @SerialName("work_name") val workName: String? = null,
    @SerialName("work_kind") val workKind: String? = null,
    @SerialName("correction_maybe") val correctionMaybe: Int? = null,
    @SerialName("correction_date") val correctionDate: String? = null,
    @SerialName("create_datetime") val createDatetime: String? = null
)

@Serializable
data class EpguEventDto(
    @SerialName("event_id") val eventId: String? = null,
    @SerialName("college_id") val collegeId: String? = null,
    @SerialName("group_id") val groupId: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("place") val place: String? = null,
    @SerialName("start_datetime") val startDatetime: String? = null,
    @SerialName("end_datetime") val endDatetime: String? = null,
    @SerialName("link") val link: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("type_value") val typeValue: String? = null,
    @SerialName("status_code") val statusCode: String? = null,
    @SerialName("is_mandatory") val isMandatory: Boolean? = null,
    @SerialName("firstname") val firstName: String? = null,
    @SerialName("lastname") val lastName: String? = null,
    @SerialName("patronymic") val patronymic: String? = null,
    @SerialName("create_datetime") val createDatetime: String? = null
)

@Serializable
data class EpguMenuItemDto(
    @SerialName("id") val id: String? = null,
    @SerialName("menu_section") val menuSection: String? = null,
    @SerialName("dish_name") val dishName: String? = null,
    @SerialName("total_weight") val totalWeight: String? = null,
    @SerialName("recipe") val recipe: String? = null,
    @SerialName("price") val price: Double? = null,
    @SerialName("fat_weight") val fatWeight: Double? = null,
    @SerialName("protein_weight") val proteinWeight: Double? = null,
    @SerialName("carbohydrate_weight") val carbohydrateWeight: Double? = null,
    @SerialName("calories") val calories: Double? = null
)

@Serializable
data class EpguMenuDto(
    @SerialName("menu_id") val menuId: String? = null,
    @SerialName("school_id") val schoolId: String? = null,
    @SerialName("class_id") val classId: String? = null,
    @SerialName("student_id") val studentId: String? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("eating_num") val eatingNum: Int? = null,
    @SerialName("eating_type") val eatingType: String? = null,
    @SerialName("discount_type") val discountType: String? = null,
    @SerialName("items") val items: List<EpguMenuItemDto>? = null
)

@Serializable
data class EpguStatSubjectItemDto(
    @SerialName("subject_id") val subjectId: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("total") val total: Double? = null,
    @SerialName("fivepoint_total") val fivepointTotal: Double? = null
)

@Serializable
data class EpguStatSubjectDto(
    @SerialName("period_id") val periodId: String? = null,
    @SerialName("fivepoint_total") val fivepointTotal: Double? = null,
    @SerialName("student") val student: List<EpguStatSubjectItemDto>? = null
)

@Serializable
data class EpguTeachingStaffItemDto(
    @SerialName("firstname") val firstName: String? = null,
    @SerialName("lastname") val lastName: String? = null,
    @SerialName("patronymic") val patronymic: String? = null,
    @SerialName("teacher_id") val teacherId: String? = null,
    @SerialName("code") val code: String? = null,
    @SerialName("name") val name: String? = null
)

@Serializable
data class EpguTeachingStaffDto(
    @SerialName("teaching_staff") val teachingStaff: List<EpguTeachingStaffItemDto>? = null
)

@Serializable
data class EpguGtoEventDto(
    @SerialName("uuid_gto") val uuidGto: String? = null,
    @SerialName("gto_type") val gtoType: String? = null,
    @SerialName("gto_pass_year") val gtoPassYear: Int? = null,
    @SerialName("gto_license") val gtoLicense: String? = null,
    @SerialName("gto_age_level") val gtoAgeLevel: String? = null,
    @SerialName("gto_pass_organization") val gtoPassOrganization: String? = null
)

@Serializable
data class EpguGtoDto(
    @SerialName("uin_sp") val uinSp: String? = null,
    @SerialName("events") val events: List<EpguGtoEventDto>? = null
)

@Serializable
data class EpguVolunteerEventDto(
    @SerialName("event_id") val eventId: String? = null,
    @SerialName("event_name") val eventName: String? = null,
    @SerialName("event_type") val eventType: String? = null,
    @SerialName("event_verified_hours") val verifiedHours: Double? = null,
    @SerialName("event_worked_hours") val workedHours: Double? = null,
    @SerialName("event_date_start") val dateStart: String? = null,
    @SerialName("event_date_end") val dateEnd: String? = null
)

@Serializable
data class EpguVolunteerDto(
    @SerialName("event_count") val eventCount: Int? = null,
    @SerialName("verified_hours") val verifiedHours: Double? = null,
    @SerialName("worked_hours") val workedHours: Double? = null,
    @SerialName("events") val events: List<EpguVolunteerEventDto>? = null
)

@Serializable
data class EpguOlympiadEventDto(
    @SerialName("event_name") val eventName: String? = null,
    @SerialName("event_achievement") val eventAchievement: String? = null,
    @SerialName("event_class") val eventClass: String? = null,
    @SerialName("study_year") val studyYear: String? = null,
    @SerialName("event_level") val eventLevel: String? = null,
    @SerialName("event_subject") val eventSubject: String? = null,
    @SerialName("event_result_id") val eventResultId: String? = null,
    @SerialName("event_type") val eventType: String? = null
)

@Serializable
data class EpguOlympiadDto(
    @SerialName("events") val events: List<EpguOlympiadEventDto>? = null
)

@Serializable
data class EpguMarketplaceExtLinkRequest(
    @SerialName("teacher_oid") val teacherOid: Long? = null,
    @SerialName("parent_oid") val parentOid: Long? = null,
    @SerialName("student_oid") val studentOid: Long? = null,
    @SerialName("kid_id") val kidId: Long? = null,
    @SerialName("mdm_id") val mdmId: String,
    @SerialName("external_link") val externalLink: String,
    @SerialName("has_agreement") val hasAgreement: Boolean? = true
)

@Serializable
data class EpguMarketplaceExtLinkResponse(
    @SerialName("externalLink") val externalLink: String? = null,
    @SerialName("errorComment") val errorComment: String? = null
)

@Serializable
data class EpguMarketplaceQrRequest(
    @SerialName("parent_oid") val parentOid: Long? = null,
    @SerialName("student_oid") val studentOid: Long? = null,
    @SerialName("mdm_id") val mdmId: String,
    @SerialName("kid_id") val kidId: Long? = null,
    @SerialName("order_link") val orderLink: String,
    @SerialName("has_agreement") val hasAgreement: Boolean? = true
)

@Serializable
data class EpguMarketplaceQrIdResponse(
    @SerialName("requestId") val requestId: String? = null
)

@Serializable
data class EpguCustomEventRequest(
    @SerialName("event_id") val eventId: String? = null,
    @SerialName("student_id") val studentId: String,
    @SerialName("interval_id") val intervalId: String,
    @SerialName("new_interval_id") val newIntervalId: String? = null,
    @SerialName("create_datetime") val createDatetime: String,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @SerialName("name") val name: String,
    @SerialName("place") val place: String = "",
    @SerialName("important") val important: Boolean = false,
    @SerialName("all_day") val allDay: Boolean = false,
    @SerialName("repeat") val repeat: String? = null,
    @SerialName("series_id") val seriesId: String? = null,
    @SerialName("series_edit_type") val seriesEditType: String? = null,
    @SerialName("original_date") val originalDate: String? = null
)

@Serializable
data class EpguCustomEventDto(
    @SerialName("event_id") val eventId: String? = null,
    @SerialName("event_type") val eventType: String? = null,
    @SerialName("interval_id") val intervalId: String? = null,
    @SerialName("create_datetime") val createDatetime: String? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("place") val place: String? = null,
    @SerialName("important") val important: Boolean = false,
    @SerialName("all_day") val allDay: Boolean = false,
    @SerialName("repeat") val repeat: String? = null,
    @SerialName("series_id") val seriesId: String? = null
)

@Serializable
data class EpguImportantEventRequest(
    @SerialName("event_id") val eventId: String,
    @SerialName("interval_id") val intervalId: String,
    @SerialName("event_type") val eventType: String = "custom"
)

@Serializable
data class EpguGeoPermissionStatusDto(
    @SerialName("code") val code: Int? = null
)

@Serializable
data class EpguGeoDataDto(
    @SerialName("permission_status") val permissionStatus: EpguGeoPermissionStatusDto? = null,
    @SerialName("lat") val lat: Double? = null,
    @SerialName("lon") val lon: Double? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("timestamp") val timestamp: Long? = null,
    @SerialName("actual") val actual: Boolean? = null
)

@Serializable
data class EpguGeoStudentDto(
    @SerialName("student_id") val studentId: String = "",
    @SerialName("geo_data") val geoData: EpguGeoDataDto? = null
)

@Serializable
data class EpguGeoTransactionRequest(
    @SerialName("student_id") val studentId: String,
    @SerialName("device_id") val deviceId: String
)

@Serializable
data class EpguGeoTransactionResponse(
    @SerialName("transaction_id") val transactionId: String? = null
)

@Serializable
data class EpguGeoPostRequest(
    @SerialName("transaction_id") val transactionId: String,
    @SerialName("timestamp") val timestamp: Long,
    @SerialName("permission_status") val permissionStatus: Int,
    @SerialName("lat") val lat: Double? = null,
    @SerialName("lon") val lon: Double? = null
)

@Serializable
data class EpguTeacherVotingGetResponse(
    @SerialName("ids") val ids: List<String> = emptyList()
)

@Serializable
data class EpguTeacherVotingPostRequest(
    @SerialName("teacher_id") val teacherId: String,
    @SerialName("mdmcode") val mdmCode: String,
    @SerialName("response_1") val response1: Int,
    @SerialName("response_2") val response2: Int,
    @SerialName("response_3") val response3: Int,
    @SerialName("response_4") val response4: Int,
    @SerialName("response_5") val response5: Int
)

@Serializable
data class EpguChecklistTaskDto(
    @SerialName("task_id") val taskId: String? = null,
    @SerialName("order") val order: Int = 0,
    @SerialName("task_name") val taskName: String = "",
    @SerialName("completed") val completed: Boolean = false
)

@Serializable
data class EpguChecklistDto(
    @SerialName("student_id") val studentId: String? = null,
    @SerialName("interval_id") val intervalId: String? = null,
    @SerialName("checklist_id") val checklistId: String? = null,
    @SerialName("checklist_name") val checklistName: String? = null,
    @SerialName("completed") val completed: Boolean = false,
    @SerialName("private") val isPrivate: Boolean = false,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("tasks") val tasks: List<EpguChecklistTaskDto>? = null
)

@Serializable
data class EpguChecklistRequest(
    @SerialName("checklist_id") val checklistId: String? = null,
    @SerialName("student_id") val studentId: String,
    @SerialName("interval_id") val intervalId: String? = null,
    @SerialName("checklist_name") val checklistName: String,
    @SerialName("private") val isPrivate: Boolean = false,
    @SerialName("end_date") val endDate: String,
    @SerialName("tasks") val tasks: List<EpguChecklistTaskDto> = emptyList()
)

@Serializable
data class EpguChecklistCheckRequest(
    @SerialName("student_id") val studentId: String,
    @SerialName("interval_id") val intervalId: String,
    @SerialName("checklist_id") val checklistId: String,
    @SerialName("task_id") val taskId: String? = null,
    @SerialName("completed") val completed: Boolean
)

@Serializable
data class EpguPushConfigItem(
    @SerialName("mnemonic") val mnemonic: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("group") val group: String? = null,
    @SerialName("send") val send: Boolean = false
)

@Serializable
data class EpguPushSettingsResponse(
    @SerialName("UTC_offset") val utcOffset: String? = null,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @SerialName("push_config") val pushConfig: List<EpguPushConfigItem>? = null
)

@Serializable
data class EpguPushTimeRequest(
    @SerialName("UTC_offset") val utcOffset: String,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String
)

@Serializable
data class EpguPushMnemonicRequest(
    @SerialName("role") val role: String,
    @SerialName("mnemonic") val mnemonic: String,
    @SerialName("send") val send: Boolean
)

@Serializable
data class EpguFeedbackRequest(
    @SerialName("text") val text: String
)

@Serializable
data class EpguHomeworkReminderRequest(
    @SerialName("student_id") val studentId: String,
    @SerialName("interval_id") val intervalId: String,
    @SerialName("plan_ready_date") val planReadyDate: String,
    @SerialName("reminder_date") val reminderDate: String
)

@Serializable
data class EpguFavoriteSubjectRequest(
    @SerialName("subject_id") val subjectId: String,
    @SerialName("student_id") val studentId: String
)

@Serializable
data class EpguLikeRequest(
    @SerialName("student_id") val studentId: String,
    @SerialName("interval_id") val intervalId: String,
    @SerialName("obj_interval_id") val objIntervalId: String,
    @SerialName("like_datetime") val likeDatetime: String,
    @SerialName("type") val type: String,
    @SerialName("ids") val ids: List<String>,
    @SerialName("chips") val chips: String = "",
    @SerialName("comment") val comment: String = ""
)

@Serializable
data class EpguCodeFutureResponse(
    @SerialName("student_id") val studentId: String? = null,
    @SerialName("code_future_status") val codeFutureStatus: JsonElement? = null
)

@Serializable
data class EpguDspStatusResponse(
    @SerialName("student_id") val studentId: String? = null,
    @SerialName("dsp_register_status") val dspRegisterStatus: Boolean? = null,
    @SerialName("no_career_guidance") val noCareerGuidance: Boolean? = null
)

class GosuslugiApiService(
    private val sessionManager: SessionManager,
    private val httpClient: HttpClient = createConfiguredHttpClient()
) {
    private val baseUrl = "https://www.gosuslugi.ru/"
    private val userAgent = "mp_gosuslugi_android_school/5.3.0.486"
    private val dynamicCookies = LinkedHashMap<String, String>()

    fun clearCookies() {
        dynamicCookies.clear()
    }

    private suspend inline fun <reified T> epguRequest(
        method: HttpMethod,
        path: String,
        queryParams: List<Pair<String, String?>> = emptyList(),
        bodyObj: Any? = null
    ): ApiResponse<T> {
        val userId = sessionManager.epguUserId?.trim().orEmpty()
        val sessionId = sessionManager.epguSessionId?.trim().orEmpty()
        val accessToken = sessionManager.epguAccessToken?.trim().orEmpty()

        val cookieMap = LinkedHashMap<String, String>(dynamicCookies)
        if (userId.isNotBlank()) cookieMap["u"] = userId else cookieMap.remove("u")
        if (sessionId.isNotBlank()) cookieMap["sp_session"] = sessionId else cookieMap.remove("sp_session")
        if (accessToken.isNotBlank()) cookieMap["acc_t"] = accessToken else cookieMap.remove("acc_t")

        val url = buildString {
            append(baseUrl).append(path.trimStart('/'))
            val nonNull = queryParams.filter { it.second != null }
            if (nonNull.isNotEmpty()) {
                append('?')
                nonNull.forEachIndexed { idx, (k, v) ->
                    if (idx > 0) append('&')
                    append(urlEncodeUtf8(k)).append('=').append(urlEncodeUtf8(v!!))
                }
            }
        }

        return try {
            val resp: HttpResponse = httpClient.request(url) {
                this.method = method
                header("User-Agent", userAgent)
                if (cookieMap.isNotEmpty()) {
                    header("Cookie", cookieMap.entries.joinToString("; ") { "${it.key}=${it.value}" })
                }
                if (bodyObj != null) {
                    contentType(ContentType.Application.Json)
                    setBody(bodyObj)
                }
            }

            val setCookies = resp.headers.getAll("Set-Cookie").orEmpty()
            for (setCookie in setCookies) {
                val pair = setCookie.substringBefore(';').trim()
                val eqIdx = pair.indexOf('=')
                if (eqIdx > 0) {
                    val cName = pair.substring(0, eqIdx).trim()
                    val cVal = pair.substring(eqIdx + 1).trim().removeSurrounding("\"")
                    val isDeleted = cVal.isEmpty() || cVal.equals("deleted", ignoreCase = true) || cVal.equals("null", ignoreCase = true)
                    if (cName.isNotEmpty() && cName != "sp_session" && cName != "acc_t" && !isDeleted) {
                        dynamicCookies[cName] = cVal
                    }
                }
            }

            val status = resp.status.value
            val respHeaders = resp.headers.entries().associate { it.key to it.value }
            if (status !in 200..399) {
                val snippet = runCatching { resp.bodyAsText() }.getOrDefault("")
                RegionDiagnosticsLog.log("EPGU_HTTP", "${method.value} /$path -> $status ${snippet.take(512).replace("\n", " ")}")
                return ApiResponse(statusCode = status, data = null, errorText = snippet, headers = respHeaders)
            }

            val parsed: T? = when (T::class) {
                Unit::class -> Unit as T
                ByteArray::class -> resp.bodyAsBytes() as T
                String::class -> resp.bodyAsText() as T
                JsonElement::class -> {
                    val txt = resp.bodyAsText()
                    if (txt.isBlank()) null else meshJson.parseToJsonElement(txt) as T
                }
                else -> {
                    val txt = resp.bodyAsText()
                    if (txt.isBlank()) null else meshJson.decodeFromString<T>(txt)
                }
            }
            ApiResponse(statusCode = status, data = parsed, headers = respHeaders)
        } catch (e: Exception) {
            RegionDiagnosticsLog.log("EPGU_HTTP_ERR", "${method.value} /$path -> ${e::class.simpleName}: ${e.message}")
            ApiResponse(statusCode = 0, data = null, errorText = e.message)
        }
    }

    suspend fun getStudents(role: String): ApiResponse<List<EpguStudentInfoDto>> =
        epguRequest(HttpMethod.Get, "api/myschool/v2/auth/student", listOf("role" to role))

    suspend fun agreeParticipation(request: EpguAgreeParticipationRequest): ApiResponse<Unit> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/auth/prn", bodyObj = request)

    suspend fun getRegions(): ApiResponse<List<EpguRegionModelDto>> =
        epguRequest(HttpMethod.Get, "api/myschool/v1/regions")

    suspend fun detectRegion(): ApiResponse<EpguDetectRegionResponse> =
        epguRequest(HttpMethod.Get, "api/nsi/v1/epgu/detectRegion")

    suspend fun getCurrentYear(): ApiResponse<EpguCurrentYearDto> =
        epguRequest(HttpMethod.Get, "api/myschool/v1/current_year")

    suspend fun sendWelcome(body: EpguWelcomeRequest): ApiResponse<EpguWelcomeResponse> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/datamart/welcome", bodyObj = body)

    suspend fun fetchDatamart(requests: List<EpguDatamartRequest>): ApiResponse<List<EpguDatamartResponse>> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/datamart", bodyObj = requests)

    suspend fun fetchDspAchievements(requests: List<EpguDatamartRequest>): ApiResponse<List<EpguDatamartResponse>> =
        epguRequest(HttpMethod.Post, "api/myschool/dsp/v1/achievements", bodyObj = requests)

    suspend fun getCodeFutureStatus(studentId: String): ApiResponse<EpguCodeFutureResponse> =
        epguRequest(HttpMethod.Get, "api/myschool/dsp/v1/code-future", listOf("studentId" to studentId))

    suspend fun getDspStatus(studentId: String): ApiResponse<EpguDspStatusResponse> =
        epguRequest(HttpMethod.Get, "api/myschool/dsp/v1/dsp-status", listOf("student_id" to studentId))

    suspend fun getCustomServices(
        studentId: String,
        intervalId: Set<String>,
        obj: List<String>
    ): ApiResponse<JsonElement> {
        val params = buildList {
            intervalId.forEach { add("intervalId" to it) }
            obj.forEach { add("object" to it) }
        }
        return epguRequest(HttpMethod.Get, "api/myschool/v2/customservices/$studentId", params)
    }

    suspend fun completeHomework(request: EpguHomeworkCompleteRequest): ApiResponse<Unit> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/homework", bodyObj = request)

    suspend fun getMarketplaceExtLink(request: EpguMarketplaceExtLinkRequest): ApiResponse<EpguMarketplaceExtLinkResponse> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/marketplace/mobile-ext-link", bodyObj = request)

    suspend fun requestMarketplaceQr(request: EpguMarketplaceQrRequest): ApiResponse<EpguMarketplaceQrIdResponse> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/marketplace/qr", bodyObj = request)

    suspend fun pollMarketplaceQr(requestId: String): ApiResponse<ByteArray> =
        epguRequest(HttpMethod.Get, "api/myschool/v1/marketplace/qr", listOf("requestId" to requestId))

    suspend fun createCalendarEvent(request: EpguCustomEventRequest): ApiResponse<List<EpguCustomEventDto>> =
        epguRequest(HttpMethod.Post, "api/myschool/v2/calendar", bodyObj = request)

    suspend fun updateCalendarEvent(eventId: String, request: EpguCustomEventRequest): ApiResponse<List<EpguCustomEventDto>> =
        epguRequest(HttpMethod.Put, "api/myschool/v2/calendar/$eventId", bodyObj = request)

    suspend fun deleteCalendarEvent(studentId: String, intervalId: String, eventId: String): ApiResponse<Unit> =
        epguRequest(HttpMethod.Delete, "api/myschool/v1/calendar/$studentId/$intervalId/$eventId")

    suspend fun deleteCalendarSeries(studentId: String, seriesId: String, seriesEditType: String, date: String): ApiResponse<Unit> =
        epguRequest(HttpMethod.Delete, "api/myschool/v2/calendar/$studentId/$seriesId/$seriesEditType/$date")

    suspend fun markImportantEvent(request: EpguImportantEventRequest): ApiResponse<Unit> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/calendar/important", bodyObj = request)

    suspend fun unmarkImportantEvent(studentId: String, intervalId: String, eventType: String, eventId: String): ApiResponse<Unit> =
        epguRequest(HttpMethod.Delete, "api/myschool/v1/calendar/important/$studentId/$intervalId/$eventType/$eventId")

    suspend fun getGeolocation(studentIds: List<String>): ApiResponse<List<EpguGeoStudentDto>> =
        epguRequest(HttpMethod.Get, "api/myschool/v1/geolocation", studentIds.map { "studentIds" to it })

    suspend fun postGeolocation(request: EpguGeoPostRequest): ApiResponse<Unit> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/geolocation", bodyObj = request)

    suspend fun requestGeoTransaction(request: EpguGeoTransactionRequest): ApiResponse<EpguGeoTransactionResponse> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/geolocation/transaction", bodyObj = request)

    suspend fun requestGeoStudent(studentId: String): ApiResponse<EpguGeoStudentDto> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/geolocation/$studentId")

    suspend fun requestGeoAll(): ApiResponse<List<EpguGeoStudentDto>> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/geolocation/all")

    suspend fun getTeacherVoting(): ApiResponse<EpguTeacherVotingGetResponse> =
        epguRequest(HttpMethod.Get, "api/myschool/v1/teacher-voting")

    suspend fun submitTeacherVoting(request: EpguTeacherVotingPostRequest): ApiResponse<Unit> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/teacher-voting", bodyObj = request)

    suspend fun getChecklists(studentId: String): ApiResponse<List<EpguChecklistDto>> =
        epguRequest(HttpMethod.Get, "api/myschool/v1/checklist/$studentId")

    suspend fun createChecklist(request: EpguChecklistRequest): ApiResponse<EpguChecklistDto> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/checklist", bodyObj = request)

    suspend fun updateChecklist(request: EpguChecklistRequest): ApiResponse<EpguChecklistDto> =
        epguRequest(HttpMethod.Put, "api/myschool/v1/checklist", bodyObj = request)

    suspend fun deleteChecklist(studentId: String, intervalId: String, checklistId: String): ApiResponse<Unit> =
        epguRequest(HttpMethod.Delete, "api/myschool/v1/checklist/$studentId/$intervalId/$checklistId")

    suspend fun checkChecklistTask(request: EpguChecklistCheckRequest): ApiResponse<EpguChecklistDto> =
        epguRequest(HttpMethod.Put, "api/myschool/v1/checklist/check", bodyObj = request)

    suspend fun getPushSettings(role: String): ApiResponse<EpguPushSettingsResponse> =
        epguRequest(HttpMethod.Get, "api/myschool/v1/push-settings", listOf("role" to role))

    suspend fun updatePushTime(request: EpguPushTimeRequest): ApiResponse<Unit> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/push-settings/time", bodyObj = request)

    suspend fun updatePushMnemonic(request: EpguPushMnemonicRequest): ApiResponse<Unit> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/push-settings/mnemonic", bodyObj = request)

    suspend fun sendFeedback(request: EpguFeedbackRequest): ApiResponse<Unit> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/feedback", bodyObj = request)

    suspend fun createHomeworkReminder(request: EpguHomeworkReminderRequest): ApiResponse<JsonElement> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/homework-reminder", bodyObj = request)

    suspend fun addFavoriteSubject(request: EpguFavoriteSubjectRequest): ApiResponse<JsonElement> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/favorite_subject", bodyObj = request)

    suspend fun removeFavoriteSubject(studentId: String, subjectId: String): ApiResponse<Unit> =
        epguRequest(HttpMethod.Delete, "api/myschool/v1/favorite_subject/$studentId/$subjectId")

    suspend fun sendLike(request: EpguLikeRequest): ApiResponse<JsonElement> =
        epguRequest(HttpMethod.Post, "api/myschool/v1/like", bodyObj = request)
}

class EsiaProfileApiService(
    private val sessionManager: SessionManager,
    private val httpClient: HttpClient = createConfiguredHttpClient()
) {
    private val userAgent = "mp_gosuslugi_android_school/5.3.0.486"

    suspend fun getPersonProfile(
        oid: String,
        embed: String = "(contacts.elements)"
    ): ApiResponse<EpguEsiaProfileResponse> = getEsia("https://esia.gosuslugi.ru/esia-rs/api/public/v3/prns/$oid?embed=$embed")

    suspend fun getAvatarUrl(oid: String): ApiResponse<EpguEsiaAvatarResponse> =
        getEsia("https://esia.gosuslugi.ru/esia-rs/api/public/v1/pso/$oid/avt/square")

    private suspend inline fun <reified T> getEsia(url: String): ApiResponse<T> {
        val accessToken = sessionManager.epguAccessToken.orEmpty()
        return try {
            val resp = httpClient.request(url) {
                method = HttpMethod.Get
                header("User-Agent", userAgent)
                if (accessToken.isNotBlank()) {
                    header("Authorization", "Bearer $accessToken")
                }
            }
            val status = resp.status.value
            if (status !in 200..399) {
                return ApiResponse(statusCode = status, errorText = runCatching { resp.bodyAsText() }.getOrDefault(""))
            }
            val txt = resp.bodyAsText()
            val parsed = if (txt.isBlank()) null else meshJson.decodeFromString<T>(txt)
            ApiResponse(statusCode = status, data = parsed)
        } catch (e: Exception) {
            ApiResponse(statusCode = 0, errorText = e.message)
        }
    }
}

object GosuslugiApiClient {
    fun create(sessionManager: SessionManager): GosuslugiApiService =
        GosuslugiApiService(sessionManager)

    fun createEsiaProfileApi(sessionManager: SessionManager): EsiaProfileApiService =
        EsiaProfileApiService(sessionManager)
}

object GosuslugiIntervalHelper {
    private fun weekStartMonday(date: LocalDate): LocalDate {
        val offset = date.dayOfWeek.isoDayNumber - DayOfWeek.MONDAY.isoDayNumber
        return date.plus(-offset, DateTimeUnit.DAY)
    }

    fun intervalIdForDate(date: LocalDate): String {
        val weekMonday = weekStartMonday(date)
        val weekSunday = weekMonday.plus(6, DateTimeUnit.DAY)
        // WeekFields.of(Locale("ru", "RU")): firstDay = Monday, minimalDaysInFirstWeek = 1
        // A week belongs to the year of its Sunday (or Jan 1 if Jan 1 is in this week)
        val weekBasedYear = weekSunday.year
        val jan1 = LocalDate(weekBasedYear, 1, 1)
        val firstWeekMonday = weekStartMonday(jan1)
        val week = (firstWeekMonday.daysUntil(weekMonday) / 7) + 1
        return "${if (week < 10) "0" else ""}$week$weekBasedYear"
    }

    fun intervalIdsForRange(startDate: LocalDate, endDate: LocalDate): List<String> {
        if (endDate < startDate) return listOf(intervalIdForDate(startDate))
        val result = LinkedHashSet<String>()
        var cursor = startDate
        while (cursor <= endDate) {
            result.add(intervalIdForDate(cursor))
            cursor = cursor.plus(1, DateTimeUnit.DAY)
        }
        return result.toList()
    }
}

/**
 * Выбор роли (STUDENT / PARENT) и активного обучающегося ЕПГУ по правилам официального клиента.
 */
object EpguStudentSelector {

    private fun todayLocalDate(): LocalDate =
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

    fun isLinkedToMdm(s: EpguStudentInfoDto): Boolean =
        !s.mdmId.isNullOrBlank() || !s.mdmUniversalId.isNullOrBlank()

    fun ageYears(s: EpguStudentInfoDto, today: LocalDate = todayLocalDate()): Int? {
        val birth = s.birthDate?.take(10)?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        } ?: return null
        return birth.yearsUntil(today)
    }

    fun isUsableStudent(s: EpguStudentInfoDto, today: LocalDate = todayLocalDate()): Boolean {
        if (s.studentId.isBlank() || s.disabled == true) return false
        val age = ageYears(s, today)
        if (age != null && age < 6) return false
        return isLinkedToMdm(s) ||
            s.regionActive == true ||
            s.collegeRegionActive == true ||
            !s.region.isNullOrBlank() ||
            !s.collegeRegion.isNullOrBlank()
    }

    fun scoreStudent(s: EpguStudentInfoDto, today: LocalDate = todayLocalDate()): Int {
        var score = 0
        if (isLinkedToMdm(s)) score += 16
        if (s.regionActive == true || s.collegeRegionActive == true) score += 8
        val age = ageYears(s, today)
        if (!s.kidId.isNullOrBlank() || (age != null && age < 18)) score += 4
        if (!s.region.isNullOrBlank() || !s.collegeRegion.isNullOrBlank()) score += 2
        if (s.trusted != false) score += 1
        return score
    }

    fun pickBestStudent(
        students: List<EpguStudentInfoDto>,
        savedStudentId: String?,
        today: LocalDate = todayLocalDate()
    ): EpguStudentInfoDto? {
        val usable = students.filter { isUsableStudent(it, today) }
        val bestOverall = usable.maxByOrNull { scoreStudent(it, today) }
        if (!savedStudentId.isNullOrBlank()) {
            val saved = usable.firstOrNull { it.studentId == savedStudentId }
            if (saved != null && (bestOverall == null || isLinkedToMdm(saved) || !isLinkedToMdm(bestOverall))) {
                return saved
            }
        }
        return bestOverall ?: students.firstOrNull { it.disabled != true } ?: students.firstOrNull()
    }

    fun shouldProbeAlternateRole(
        primaryRole: String,
        primarySuccess: Boolean,
        primaryList: List<EpguStudentInfoDto>,
        hadSavedRole: String?,
        today: LocalDate = todayLocalDate()
    ): Boolean {
        if (!primarySuccess || primaryList.isEmpty()) return true
        if (hadSavedRole == null) return true
        if (primaryList.none { isUsableStudent(it, today) }) return true
        return primaryRole == "STUDENT" && primaryList.none(::isLinkedToMdm)
    }

    fun shouldSwitchToAlternateRole(
        primaryRole: String,
        primarySuccess: Boolean,
        primaryList: List<EpguStudentInfoDto>,
        altSuccess: Boolean,
        altList: List<EpguStudentInfoDto>,
        today: LocalDate = todayLocalDate()
    ): Boolean {
        if (!altSuccess || altList.isEmpty()) return false
        if (!primarySuccess || primaryList.isEmpty()) return true
        val primaryUsable = primaryList.filter { isUsableStudent(it, today) }
        val altUsable = altList.filter { isUsableStudent(it, today) }
        if (primaryUsable.isEmpty()) {
            return altUsable.isNotEmpty() || altList.any { it.disabled != true }
        }
        if (primaryRole == "STUDENT") {
            val primaryHasMdm = primaryUsable.any(::isLinkedToMdm)
            if (primaryHasMdm) return false
            if (altUsable.any(::isLinkedToMdm)) return true
            val allPrimaryAdults = primaryList.all { (ageYears(it, today) ?: 0) >= 18 }
            if (allPrimaryAdults && altList.any { it.disabled != true }) return true
            val primaryHasActiveRegion = primaryUsable.any { it.regionActive == true || it.collegeRegionActive == true }
            if (!primaryHasActiveRegion && altUsable.isNotEmpty()) return true
        }
        return false
    }
}
