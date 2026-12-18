package ru.mesh.expressive.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlinx.datetime.Clock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import ru.mesh.expressive.data.model.*
import kotlin.concurrent.Volatile

@Serializable
data class WorksSortingDTO(
    @SerialName("orderBy") val orderBy: String = "publishedAt",
    @SerialName("direction") val direction: String = "DESC"
)

@Serializable
data class WorksSearchRequest(
    @SerialName("pagination") val pagination: PaginationDTO = PaginationDTO(),
    @SerialName("sorting") val sorting: WorksSortingDTO? = null,
    @SerialName("filters") val filters: WorksFiltersDTO = WorksFiltersDTO()
)

@Serializable
data class PaginationDTO(
    @SerialName("pageNumber") val pageNumber: Int = 1,
    @SerialName("pageSize") val pageSize: Int = 20
)

@Serializable
data class WorksFiltersDTO(
    @SerialName("states") val states: List<String> = listOf("ACCESSIBLE"),
    @SerialName("workTypeIds") val workTypeIds: List<Int>? = listOf(0),
    @SerialName("parallelIds") val parallelIds: List<Int>? = null,
    @SerialName("executionStatuses") val executionStatuses: List<String>? = null
)

@Serializable
data class WorksSearchResponse(
    @SerialName("content") val items: List<WorkItem> = emptyList()
)

@Serializable
data class RewardsSearchResponse(
    @SerialName("content") val items: List<RewardItem> = emptyList()
)

@Serializable
data class RewardsSearchRequestBody(
    @SerialName("pagination") val pagination: RewardsPaginationDTO = RewardsPaginationDTO(pageNumber = 1, pageSize = 50),
    @SerialName("filters") val filters: RewardsFiltersDTO = RewardsFiltersDTO()
)

@Serializable
data class RewardsFiltersDTO(
    @SerialName("rewardTypes") val rewardTypes: List<String> = listOf("GIFT"),
    @SerialName("statuses") val statuses: List<String> = listOf("ACTIVE"),
    @SerialName("isEmptyHidden") val isEmptyHidden: Boolean = true
)

@Serializable
data class WebProfileResponse(
    @SerialName("profile") val profile: WebUserProfile? = null,
    @SerialName("children") val children: List<WebChildData> = emptyList()
)

@Serializable
data class WebUserProfile(
    @SerialName("id") val id: Long? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("middle_name") val middleName: String? = null
)

@Serializable
data class WebChildData(
    @SerialName("id") val id: Long? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("class_name") val className: String? = null,
    @SerialName("class_uid") val classUid: String? = null,
    @SerialName("class_unit_id") val classUnitId: Long? = null,
    @SerialName("class_level_id") val classLevelId: Int? = null,
    @SerialName("school") val school: WebSchoolData? = null,
    @SerialName("contingent_guid") val contingentGuid: String? = null,
    @SerialName("grade_book_number") val gradeBookNumber: String? = null,
    @SerialName("grade_book_date") val gradeBookDate: String? = null,
    @SerialName("profession_specialty_name") val professionSpecialtyName: String? = null,
    @SerialName("profession_specialty_code") val professionSpecialtyCode: String? = null
)

@Serializable
data class WebSchoolData(
    @SerialName("id") val id: Long? = null,
    @SerialName("global_school_id") val globalSchoolId: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("short_name") val shortName: String? = null
)

@Serializable
data class ClientBalanceResponse(
    @SerialName("balance") val balance: Int? = null,
    @SerialName("contractId") val contractId: Long? = null,
    @SerialName("clientId") val clientId: JsonElement? = null,
    @SerialName("expenseConstraints") val expenseConstraints: ExpenseConstraintsDTO? = null
)

@Serializable
data class ExpenseConstraintsDTO(
    @SerialName("expenseDayLimit") val expenseDayLimit: Double? = null,
    @SerialName("balanceThreshold") val balanceThreshold: Double? = null
)

@Serializable
data class OrdersHistoryResponse(
    @SerialName("hasNext") val hasNext: Boolean = false,
    @SerialName("orders") val orders: List<OrderItemDTO> = emptyList()
)

@Serializable
data class OrderItemDTO(
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("orderType") val orderType: Int? = null,
    @SerialName("status") val status: Int? = null,
    @SerialName("onDate") val onDate: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("deliveredAt") val deliveredAt: String? = null,
    @SerialName("price") val price: Int? = null,
    @SerialName("totalPrice") val totalPrice: Int? = null,
    @SerialName("items") val items: List<OrderSubItemDTO> = emptyList()
)

@Serializable
data class OrderSubItemDTO(
    @SerialName("complex") val complex: ComplexDTO? = null,
    @SerialName("dish") val dish: DishDTO? = null
)

@Serializable
data class ComplexDTO(
    @SerialName("name") val name: String? = null,
    @SerialName("price") val price: Int? = null,
    @SerialName("amount") val amount: Int? = null,
    @SerialName("allowSelectItems") val allowSelectItems: Boolean? = null,
    @SerialName("complexItems") val complexItems: List<ComplexItemDTO>? = null
)

@Serializable
data class ComplexItemDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("price") val price: Int? = null,
    @SerialName("categoryName") val categoryName: String? = null,
    @SerialName("amount") val amount: Int? = null
)

@Serializable
data class DishDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("price") val price: Int? = null,
    @SerialName("amount") val amount: Int? = null,
    @SerialName("categoryName") val categoryName: String? = null
)

@Serializable
data class DayBalanceResponse(
    @SerialName("items") val items: List<MealTransaction> = emptyList()
)

@Serializable
data class AttendanceResponseDTO(
    @SerialName("attendance") val attendance: List<AttendanceDayItemDTO> = emptyList(),
    @SerialName("days_count") val daysCount: Int? = null,
    @SerialName("year_description") val yearDescription: String? = null
)

@Serializable
data class AttendanceDayItemDTO(
    @SerialName("date") val date: String = "",
    @SerialName("summary") val summary: String? = null,
    @SerialName("notified") val notified: Boolean? = null,
    @SerialName("reason_id") val reasonId: Int? = null,
    @SerialName("is_system") val isSystem: Boolean? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("parent_profile_id") val parentProfileId: Long? = null,
    @SerialName("lessons") val lessons: List<AttendanceLessonItemDTO> = emptyList()
)

@Serializable
data class AttendanceLessonItemDTO(
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("bell_id") val bellId: Long? = null,
    @SerialName("notified") val notified: Boolean? = null,
    @SerialName("reason_id") val reasonId: Int? = null,
    @SerialName("schedule_item_id") val scheduleItemId: Long? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("lesson_education_type") val lessonEducationType: String? = null,
    @SerialName("health_status") val healthStatus: String? = null,
    @SerialName("begin_time") val beginTime: String? = null,
    @SerialName("end_time") val endTime: String? = null
)

@Serializable
data class EmiasMedicalRecommendationDTO(
    @SerialName("id") val id: Long = 0L,
    @SerialName("date") val date: String = "",
    @SerialName("student_profile_id") val studentProfileId: Long = 0L,
    @SerialName("subject_ids") val subjectIds: List<Long> = emptyList(),
    @SerialName("type") val type: String = "SICK"
)

@Serializable
data class ProfileInfoItemDTO(
    @SerialName("id") val id: Long = 0L,
    @SerialName("type") val type: String? = null
)

@Serializable
data class VisitListResponseDTO(
    @SerialName("payload") val payload: List<DateVisitsDTO> = emptyList()
)

@Serializable
data class DateVisitsDTO(
    @SerialName("date") val date: String = "",
    @SerialName("visits") val visits: List<VisitItemDTO> = emptyList()
)

@Serializable
data class VisitItemDTO(
    @SerialName("in") val timeIn: String? = null,
    @SerialName("out") val timeOut: String? = null,
    @SerialName("duration") val duration: String? = null,
    @SerialName("isIncomplete") val isIncomplete: Boolean? = false
)

@Serializable
data class MeshAvatarDTO(
    @SerialName("id") val id: Long = 0L,
    @SerialName("url") val url: String = "",
    @SerialName("default") val isDefault: Boolean = false
)

@Serializable
data class AdditionalMaterialsRequest(
    @SerialName("materials") val materials: List<MaterialRequestItem>
)

@Serializable
data class MaterialRequestItem(
    @SerialName("uuid") val uuid: String,
    @SerialName("selected_mode") val selectedMode: String = "learn",
    @SerialName("purpose") val purpose: String = "for_lesson",
    @SerialName("homework_entry_student_id") val homeworkEntryStudentId: Long? = null
)

@Serializable
data class AdditionalMaterialsResponse(
    @SerialName("additional_materials") val additionalMaterials: List<AdditionalMaterialGroupWrapper>? = null
)

@Serializable
data class AdditionalMaterialGroupWrapper(
    @SerialName("purpose") val purpose: String? = null,
    @SerialName("material_groups") val materialGroups: List<MaterialGroupItem>? = null
)

@Serializable
data class MaterialGroupItem(
    @SerialName("selected_mode") val selectedMode: String? = null,
    @SerialName("homework_entry_student_id") val homeworkEntryStudentId: Long? = null,
    @SerialName("materials") val materials: List<DetailedMaterialItem>? = null
)

@Serializable
data class DetailedMaterialItem(
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("type_name") val typeName: String? = null,
    @SerialName("urls") val urls: List<LessonMaterialUrlDTO>? = null,
    @SerialName("action_name") val actionName: String? = null,
    @SerialName("action_id") val actionId: Int? = null
)

class MeshFamilyWebApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/family/web/v1/"

    suspend fun getProfile(
        token: String,
        profileId: Long = 0L,
        subsystem: String = "familyweb",
        bearerToken: String? = null,
        skipUnauthNotify: String? = null
    ): ApiResponse<WebProfileResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}profile",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Authorization" to bearerToken,
            "X-Skip-Unauth-Notify" to skipUnauthNotify
        )
    )

    suspend fun getAttendance(
        token: String,
        profileId: Long,
        subsystem: String = "familyweb",
        studentId: Long,
        from: String,
        to: String,
        bearerToken: String? = null
    ): ApiResponse<AttendanceResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}attendance",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Authorization" to bearerToken
        ),
        queryParams = listOf("student_id" to studentId.toString(), "from" to from, "to" to to)
    )

    suspend fun getHomeworksShort(
        token: String,
        profileId: Long,
        subsystem: String = "familyweb",
        studentId: Long,
        from: String,
        to: String,
        sortColumn: String = "date",
        sortDirection: String = "asc",
        bearerToken: String? = null
    ): ApiResponse<HomeworksShortResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}homeworks/short",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Authorization" to bearerToken
        ),
        queryParams = listOf(
            "student_id" to studentId.toString(),
            "from" to from,
            "to" to to,
            "sort_column" to sortColumn,
            "sort_direction" to sortDirection
        )
    )

    suspend fun getHomeworks(
        token: String,
        profileId: Long,
        subsystem: String = "familyweb",
        clientType: String = "web",
        studentId: Long,
        from: String,
        to: String,
        bearerToken: String? = null
    ): ApiResponse<WebHomeworksResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}homeworks",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Client-Type" to clientType,
            "Authorization" to bearerToken
        ),
        queryParams = listOf(
            "student_id" to studentId.toString(),
            "from" to from,
            "to" to to
        )
    )

    suspend fun getMarks(
        token: String,
        profileId: Long,
        subsystem: String = "familyweb",
        studentId: Long,
        from: String,
        to: String,
        cacheControl: String? = null,
        bearerToken: String? = null
    ): ApiResponse<MarksResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}marks",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Cache-Control" to cacheControl,
            "Authorization" to bearerToken
        ),
        queryParams = listOf("student_id" to studentId.toString(), "from" to from, "to" to to)
    )

    suspend fun getSubjectMarksShort(
        token: String,
        profileId: Long,
        subsystem: String = "familyweb",
        studentId: Long,
        cacheControl: String? = null,
        bearerToken: String? = null
    ): ApiResponse<SubjectMarksShortResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}subject_marks/short",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Cache-Control" to cacheControl,
            "Authorization" to bearerToken
        ),
        queryParams = listOf("student_id" to studentId.toString())
    )

    suspend fun getSubjectMarksForSubject(
        token: String,
        profileId: Long,
        subsystem: String = "familyweb",
        studentId: Long,
        subjectId: Long,
        cacheControl: String? = null,
        bearerToken: String? = null
    ): ApiResponse<SubjectMarksForSubjectResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}subject_marks/for_subject",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Cache-Control" to cacheControl,
            "Authorization" to bearerToken
        ),
        queryParams = listOf("student_id" to studentId.toString(), "subject_id" to subjectId.toString())
    )

    suspend fun getPeriodsSchedules(
        token: String,
        profileId: Long,
        subsystem: String = "familyweb",
        studentId: Long,
        from: String,
        to: String,
        bearerToken: String? = null
    ): ApiResponse<List<PeriodScheduleItemDTO>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}periods_schedules",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Authorization" to bearerToken
        ),
        queryParams = listOf("student_id" to studentId.toString(), "from" to from, "to" to to)
    )
}

class MeshProfileInfoApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getProfileInfo(
        bearerToken: String,
        authToken: String,
        partnerSourceId: String = "MOBILE",
        subsystem: String = "familymp"
    ): ApiResponse<List<ProfileInfoItemDTO>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/acl/v1/mod-acl/users/profile_info",
        headersMap = mapOf(
            "Authorization" to bearerToken,
            "Auth-Token" to authToken,
            "Partner-Source-Id" to partnerSourceId,
            "x-mes-subsystem" to subsystem
        )
    )

    suspend fun getCollegeProfileInfo(
        bearerToken: String,
        authToken: String,
        partnerSourceId: String = "MOBILE",
        subsystem: String = "familypom"
    ): ApiResponse<List<ProfileInfoItemDTO>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/profeducation/acl/v1/mod-acl/users/profile_info",
        headersMap = mapOf(
            "Authorization" to bearerToken,
            "Auth-Token" to authToken,
            "Partner-Source-Id" to partnerSourceId,
            "x-mes-subsystem" to subsystem
        )
    )
}

class MeshEmiasApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getEmiasMedicalRecommendations(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        profileId: Long = 0L,
        personIds: String? = null,
        classUnitId: Long? = null,
        studentProfileId: Long? = null,
        startDate: String? = null,
        endDate: String? = null,
        page: Int = 1,
        perPage: Int = 50
    ): ApiResponse<List<EmiasMedicalRecommendationDTO>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/core/family/v1/emias_medical_recommendations",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType,
            "Profile-Id" to profileId.toString()
        ),
        queryParams = listOf(
            "person_ids" to personIds,
            "class_unit_id" to classUnitId?.toString(),
            "student_profile_id" to studentProfileId?.toString(),
            "start_date" to startDate,
            "end_date" to endDate,
            "page" to page.toString(),
            "per_page" to perPage.toString()
        )
    )

    suspend fun getRoundingLimits(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        profileId: Long = 0L,
        studentId: Long? = null
    ): ApiResponse<RoundingLimitsDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/core/family/v1/school_settings/rounding_limits",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType,
            "Profile-Id" to profileId.toString()
        ),
        queryParams = listOf("student_id" to studentId?.toString())
    )
}

class MeshEntrancesApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getVisitDurations(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        profileId: Long = 0L,
        personId: String,
        from: String,
        to: String
    ): ApiResponse<VisitListResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/pass/entrances/v1/visit_durations",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType,
            "Profile-Id" to profileId.toString()
        ),
        queryParams = listOf("personId" to personId, "from" to from, "to" to to)
    )
}

class MeshAvatarApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getAvatars(
        token: String,
        authToken: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        userUuid: String
    ): ApiResponse<List<MeshAvatarDTO>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/avatarmanagement/v1/$userUuid",
        headersMap = mapOf(
            "Authorization" to token,
            "Auth-Token" to authToken,
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun uploadAvatar(
        token: String,
        authToken: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        userUuid: String,
        fileName: String,
        fileBytes: ByteArray,
        mimeType: String = "image/jpeg",
        isDefault: Boolean = true
    ): ApiResponse<MeshAvatarDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/avatarmanagement/v1/$userUuid",
        headersMap = mapOf(
            "Authorization" to token,
            "Auth-Token" to authToken,
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        isMultipart = true
    ) {
        setBody(
            MultiPartFormDataContent(
                formData {
                    append(
                        "file",
                        fileBytes,
                        Headers.build {
                            append(HttpHeaders.ContentType, mimeType)
                            append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                        }
                    )
                    append("is_default", isDefault.toString())
                }
            )
        )
    }

    suspend fun deleteAvatar(
        token: String,
        authToken: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        userUuid: String,
        avatarId: Long
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Delete,
        rawUrl = "${base}api/avatarmanagement/v1/$userUuid/$avatarId",
        headersMap = mapOf(
            "Authorization" to token,
            "Auth-Token" to authToken,
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun setDefaultAvatar(
        token: String,
        authToken: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        userUuid: String,
        avatarId: Long,
        isDefault: Boolean = true
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Patch,
        rawUrl = "${base}api/avatarmanagement/v1/$userUuid/$avatarId",
        headersMap = mapOf(
            "Authorization" to token,
            "Auth-Token" to authToken,
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("is_default" to isDefault.toString())
    )
}

class MeshFamilyMobileApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/family/mobile/v1/"

    suspend fun getMobileProfile(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        skipUnauthNotify: String? = null,
        forceAuthToken: String? = null,
        forceSubsystem: String? = null,
        skipProfeducationRewrite: String? = null
    ): ApiResponse<WebProfileResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}profile",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType,
            "X-Skip-Unauth-Notify" to skipUnauthNotify,
            "X-Force-Auth-Token" to forceAuthToken,
            "X-Force-Subsystem" to forceSubsystem,
            "X-Skip-Profeducation-Rewrite" to skipProfeducationRewrite
        )
    )

    suspend fun getAttendance(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        from: String,
        to: String
    ): ApiResponse<AttendanceResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}attendance",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString(), "from" to from, "to" to to)
    )

    suspend fun getLessonScheduleItems(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        personId: String,
        date: String
    ): ApiResponse<List<LessonScheduleItemResponseDTO>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}lesson_schedule_items",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString(), "person_id" to personId, "date" to date)
    )

    suspend fun getLessonScheduleItemDetails(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        lessonId: Long,
        studentId: Long,
        personId: String,
        type: String = "PLAN"
    ): ApiResponse<LessonDetailDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}lesson_schedule_items/$lessonId",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString(), "person_id" to personId, "type" to type)
    )

    suspend fun getHomeworksShort(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        from: String,
        to: String,
        sortColumn: String = "date",
        sortDirection: String = "asc"
    ): ApiResponse<HomeworksShortResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}homeworks/short",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf(
            "student_id" to studentId.toString(),
            "from" to from,
            "to" to to,
            "sort_column" to sortColumn,
            "sort_direction" to sortDirection
        )
    )

    suspend fun getHomeworks(
        token: String,
        profileId: Long,
        subsystem: String = "familyweb",
        clientType: String = "web",
        studentId: Long,
        from: String,
        to: String,
        bearerToken: String? = null
    ): ApiResponse<WebHomeworksResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}homeworks",
        headersMap = mapOf(
            "Auth-Token" to token,
            "Profile-Id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "Client-Type" to clientType,
            "Authorization" to bearerToken
        ),
        queryParams = listOf(
            "student_id" to studentId.toString(),
            "from" to from,
            "to" to to
        )
    )

    suspend fun markHomeworkDone(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        homeworkId: Long,
        type: String = "OO"
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}homeworks/$homeworkId/done",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("type" to type)
    )

    suspend fun markHomeworkUndone(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        homeworkId: Long,
        type: String = "OO"
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Delete,
        rawUrl = "${base}homeworks/$homeworkId/done",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("type" to type)
    )

    suspend fun getMarks(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        from: String,
        to: String,
        cacheControl: String? = null
    ): ApiResponse<MarksResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}marks",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType,
            "Cache-Control" to cacheControl
        ),
        queryParams = listOf("student_id" to studentId.toString(), "from" to from, "to" to to)
    )

    suspend fun getMarkDetails(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        markId: Long,
        personId: String
    ): ApiResponse<DetailedMarkResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}marks/$markId",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("person_id" to personId)
    )

    suspend fun getSubjectMarksShort(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        cacheControl: String? = null
    ): ApiResponse<SubjectMarksShortResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}subject_marks/short",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType,
            "Cache-Control" to cacheControl
        ),
        queryParams = listOf("student_id" to studentId.toString())
    )

    suspend fun getSubjectMarksForSubject(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        subjectId: Long,
        cacheControl: String? = null
    ): ApiResponse<SubjectMarksForSubjectResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}subject_marks/for_subject",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType,
            "Cache-Control" to cacheControl
        ),
        queryParams = listOf("student_id" to studentId.toString(), "subject_id" to subjectId.toString())
    )

    suspend fun getPeriodsSchedules(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        from: String,
        to: String
    ): ApiResponse<List<PeriodScheduleItemDTO>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}periods_schedules",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString(), "from" to from, "to" to to)
    )

    suspend fun uploadHomeworkAttachment(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        homeworkEntryStudentId: Long,
        lessonType: String = "lesson",
        fileName: String,
        fileBytes: ByteArray,
        mimeType: String = "application/octet-stream"
    ): ApiResponse<String> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}homeworks/$homeworkEntryStudentId/attachment",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("type" to lessonType),
        isMultipart = true
    ) {
        setBody(
            MultiPartFormDataContent(
                formData {
                    append(
                        "file",
                        fileBytes,
                        Headers.build {
                            append(HttpHeaders.ContentType, mimeType)
                            append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                        }
                    )
                }
            )
        )
    }

    suspend fun deleteHomeworkAttachment(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        homeworkEntryStudentId: Long,
        attachmentIds: Long,
        lessonType: String = "lesson"
    ): ApiResponse<String> = executeMeshRequest(
        client = client,
        method = HttpMethod.Delete,
        rawUrl = "${base}homeworks/$homeworkEntryStudentId/attachment",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("attachment_ids" to attachmentIds.toString(), "type" to lessonType)
    )

    suspend fun getStudentCard(
        token: String,
        profileId: Long = 0L,
        subsystem: String = "familypom",
        clientType: String = "diary-mobile",
        studentId: Long
    ): ApiResponse<StudentCardDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}student-card",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString())
    )

    suspend fun createStudentCardQr(
        token: String,
        profileId: Long = 0L,
        subsystem: String = "familypom",
        clientType: String = "diary-mobile",
        studentId: Long
    ): ApiResponse<StudentCardQrDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}student-card/qr",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString())
    )

    suspend fun getFinalMarksV2(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}final_marks/v2",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString())
    )

    suspend fun getNotificationsFeed(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}notifications/search",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString())
    )

    suspend fun getAttestation(
        token: String,
        profileId: Long,
        subsystem: String = "familypom",
        clientType: String = "diary-mobile",
        studentId: Long,
        attestationForms: List<String>,
        academicYearId: Int? = null,
        isCurrentYear: Boolean? = null
    ): ApiResponse<AttestationResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}attestation",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = buildList {
            add("student_id" to studentId.toString())
            attestationForms.forEach { add("attestation_forms" to it) }
            academicYearId?.let { add("academic_year_id" to it.toString()) }
            isCurrentYear?.let { add("is_current_year" to it.toString()) }
        }
    )

    suspend fun getAttestationFile(
        token: String,
        profileId: Long,
        subsystem: String = "familypom",
        clientType: String = "diary-mobile",
        studentId: Long,
        personId: String,
        schoolId: Long
    ): ApiResponse<ByteArray> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}attestation/file",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf(
            "student_id" to studentId.toString(),
            "person_id" to personId,
            "school_id" to schoolId.toString()
        )
    )

    suspend fun getScheduleShort(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        dates: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}schedule/short",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString(), "dates" to dates)
    )

    suspend fun getSchoolInfo(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        schoolId: Long
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}school_info",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString(), "school_id" to schoolId.toString())
    )

    suspend fun getAttendanceV2(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long,
        from: String,
        to: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}attendance/v2",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString(), "from" to from, "to" to to)
    )

    suspend fun getGiaApplications(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentId: Long
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}gia_applications",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString())
    )

    suspend fun getMobileSettings(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}settings",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        )
    )
}

class MeshEventCalendarApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/eventcalendar/v1/"

    suspend fun getEvents(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        role: String = "student",
        personIds: String,
        beginDate: String,
        endDate: String,
        expand: String = "homework,materials,marks",
        withReplacementGroups: Boolean = true
    ): ApiResponse<EventCalendarResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/events",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType,
            "x-mes-role" to role
        ),
        queryParams = listOf(
            "person_ids" to personIds,
            "begin_date" to beginDate,
            "end_date" to endDate,
            "expand" to expand,
            "with_replacement_groups" to withReplacementGroups.toString()
        )
    )

    suspend fun getEventById(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        eventId: Long,
        source: String? = null
    ): ApiResponse<EventCalendarItemDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/events/$eventId",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("source" to source)
    )

    suspend fun getSchedulePdf(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        beginDate: String,
        endDate: String,
        sourceTypes: String? = null,
        personIds: String,
        fio: String? = null
    ): ApiResponse<ByteArray> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/events/schedule/pdf",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem
        ),
        queryParams = listOf(
            "begin_date" to beginDate,
            "end_date" to endDate,
            "source_types" to sourceTypes,
            "person_ids" to personIds,
            "fio" to fio
        )
    )
}

class MeshRatingApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/ej/rating/v1/"

    suspend fun getClassRank(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        personId: String,
        classUnitId: Long?,
        date: String,
        subjectId: Long? = null
    ): ApiResponse<List<ClassRankPersonItem>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}rank/class",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf(
            "personId" to personId,
            "classUnitId" to classUnitId?.toString(),
            "date" to date,
            "subjectId" to subjectId?.toString()
        )
    )

    suspend fun getRatingShort(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "mobile",
        personId: String,
        beginDate: String,
        endDate: String
    ): ApiResponse<RatingInfo> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}rank/rankShort",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("personId" to personId, "beginDate" to beginDate, "endDate" to endDate)
    )

    suspend fun getSubjectsRank(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        personId: String,
        beginDate: String,
        endDate: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}rank/subjects",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("personId" to personId, "beginDate" to beginDate, "endDate" to endDate)
    )

    suspend fun getSubjectsDynamics(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        personId: String,
        beginDate: String,
        endDate: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}rank/subjectsDynamics",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("personId" to personId, "beginDate" to beginDate, "endDate" to endDate)
    )
}

class MeshGamificationApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/gamification/v1/"

    suspend fun getGamificationProfile(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        personId: String
    ): ApiResponse<GamificationProfile> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}profiles",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("personId" to personId)
    )

    suspend fun claimSystemGift(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile"
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}rewards/system_gift",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun searchWorks(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        gamificationProfileId: String,
        request: WorksSearchRequest = WorksSearchRequest()
    ): ApiResponse<WorksSearchResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}profiles/$gamificationProfileId/works/search",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        bodyObj = request
    )

    suspend fun getWorkDetails(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        gamificationProfileId: String,
        workId: String
    ): ApiResponse<WorkItem> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}profiles/$gamificationProfileId/works/$workId",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun joinWork(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        gamificationProfileId: String,
        workId: String
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}profiles/$gamificationProfileId/works/$workId",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun updateWorkPoints(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        gamificationProfileId: String,
        workId: String
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Patch,
        rawUrl = "${base}profiles/$gamificationProfileId/works/$workId/points",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun searchRewards(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        request: RewardsSearchRequestBody = RewardsSearchRequestBody()
    ): ApiResponse<RewardsSearchResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}rewards/search",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        bodyObj = request
    )

    suspend fun getPersonsRating(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        request: PersonsRatingRequestBody
    ): ApiResponse<PersonsRatingResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}persons/rating",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        bodyObj = request
    )

    suspend fun getPersonsSearch(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        request: PersonsSearchFilterBody
    ): ApiResponse<List<PersonSearchItem>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}persons/search",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        bodyObj = request
    )

    suspend fun searchClasses(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        request: ClassesSearchRequestBody
    ): ApiResponse<List<SchoolClassSearchItem>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}classes/search",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        bodyObj = request
    )

    suspend fun getPersonByGamificationId(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        gamificationId: String
    ): ApiResponse<PersonSearchItem> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}persons",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("gamificationId" to gamificationId)
    )

    suspend fun sendRewardGift(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        senderProfileId: String,
        rewardId: String,
        request: SendRewardGiftRequest
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}profiles/$senderProfileId/rewards/$rewardId",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        bodyObj = request
    )

    suspend fun getProfileRewards(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        profileIdPath: String,
        from: String? = null,
        to: String? = null,
        request: ProfileRewardsRequestBody = ProfileRewardsRequestBody()
    ): ApiResponse<ProfileRewardsResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}profiles/$profileIdPath/rewards",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("from" to from, "to" to to),
        bodyObj = request
    )
}

class MeshPartnerLaunchApi(private val client: HttpClient) {
    suspend fun launchPartnerHomework(
        url: String,
        token: String,
        profileId: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        materialId: String,
        workId: String? = null
    ): ApiResponse<String> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = url,
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId,
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("material_id" to materialId, "work_id" to workId)
    )
}

class MeshMealsApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/food/meals/v3/"

    suspend fun getBalance(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        clientIds: String
    ): ApiResponse<List<ClientBalanceResponse>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}clients/balance",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("clientIds" to clientIds)
    )

    suspend fun getOrders(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        clientId: String,
        from: String,
        to: String,
        limit: Int? = null,
        orderType: List<Int>? = null,
        status: List<Int>? = null
    ): ApiResponse<OrdersHistoryResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}orders",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = buildList {
            add("clientId" to clientId)
            add("from" to from)
            add("to" to to)
            limit?.let { add("limit" to it.toString()) }
            orderType?.forEach { add("orderType" to it.toString()) }
            status?.forEach { add("status" to it.toString()) }
        }
    )

    suspend fun getComplexMenu(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        clientId: String,
        from: String,
        to: String,
        withPreorder: String = "in"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}menu/complexes",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("clientId" to clientId, "from" to from, "to" to to, "withPreorder" to withPreorder)
    )

    suspend fun getBuffetMenu(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        clientId: String,
        from: String,
        to: String,
        withFoodbox: String = "in"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}menu/buffet",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("clientId" to clientId, "from" to from, "to" to to, "withFoodbox" to withFoodbox)
    )

    suspend fun getComplexMenuV2(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        onDate: String,
        personId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "https://school.mos.ru/api/meals/v2/menu/complexes",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("onDate" to onDate, "personId" to personId)
    )

    suspend fun getBuffetMenuV2(
        token: String,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        onDate: String,
        personId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "https://school.mos.ru/api/meals/v2/menu/buffet",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("onDate" to onDate, "personId" to personId)
    )
}

class MeshMaterialsApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getAdditionalMaterials(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        globalRoleId: String = "2",
        body: AdditionalMaterialsRequest
    ): ApiResponse<AdditionalMaterialsResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/family/materials/v1/additional_materials",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType,
            "x-mes-globalroleid" to globalRoleId
        ),
        bodyObj = body
    )

    suspend fun getAdditionalMaterialsCount(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        body: AdditionalMaterialsRequest
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/family/materials/v1/additional_materials/count",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        bodyObj = body
    )

    suspend fun getCompilations(
        token: String,
        subsystem: String = "familymp",
        globalRoleId: String = "1",
        lessonId: Long,
        studentProfileId: Long,
        date: String? = null,
        classLevelIds: String? = null,
        subjectIds: String? = null
    ): ApiResponse<CompilationsResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/family/materials/v1/compilations",
        headersMap = mapOf(
            "Authorization" to token,
            "x-mes-subsystem" to subsystem,
            "x-mes-globalroleid" to globalRoleId
        ),
        queryParams = listOf(
            "lesson_id" to lessonId.toString(),
            "student_profile_id" to studentProfileId.toString(),
            "date" to date,
            "class_level_ids" to classLevelIds,
            "subject_ids" to subjectIds
        )
    )

    suspend fun getProfeducationCompilations(
        token: String,
        subsystem: String = "familypom",
        globalRoleId: String = "32",
        lessonId: Long,
        studentProfileId: Long,
        date: String? = null,
        classLevelIds: String? = null,
        subjectIds: String? = null
    ): ApiResponse<CompilationsResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/family/materials/v1/profeducation/compilations",
        headersMap = mapOf(
            "Authorization" to token,
            "x-mes-subsystem" to subsystem,
            "x-mes-globalroleid" to globalRoleId
        ),
        queryParams = listOf(
            "lesson_id" to lessonId.toString(),
            "student_profile_id" to studentProfileId.toString(),
            "date" to date,
            "class_level_ids" to classLevelIds,
            "subject_ids" to subjectIds
        )
    )

    suspend fun getMaterialSelections(
        token: String,
        subsystem: String = "familymp",
        studentProfileId: Long
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/family/materials/v1/material_selections",
        headersMap = mapOf("Authorization" to token, "x-mes-subsystem" to subsystem),
        queryParams = listOf("student_profile_id" to studentProfileId.toString())
    )
}

class MeshPortfolioApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getRewardsList(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        personGuid: String,
        size: Int = 50
    ): ApiResponse<PortfolioRewardResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/portfolio/app/persons/$personGuid/rewards/list",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("size" to size.toString())
    )

    suspend fun getEventsList(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        personGuid: String,
        size: Int = 50
    ): ApiResponse<PortfolioEventResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/portfolio/app/persons/$personGuid/events/list",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("size" to size.toString())
    )

    suspend fun getGovExamsList(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        personGuid: String
    ): ApiResponse<GovExamResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/portfolio/app/persons/$personGuid/govexams/list",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun getIndependentDiagnosticRating(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        personGuid: String
    ): ApiResponse<PortfolioDiagnosticRatingResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/portfolio/app/persons/$personGuid/diagnostic/independent-rating",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun getPortfolioItemDetails(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        entityType: String,
        id: Long
    ): ApiResponse<PortfolioItemDetailResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/portfolio/app/portfolio/v2/items/$entityType/$id",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-Id" to profileId.toString(),
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        )
    )
}

class MeshExamsApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getEgeOgeList(
        token: String,
        subsystem: String = "familymp"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/nsicache/v1/egeoge",
        headersMap = mapOf("Authorization" to token, "x-mes-subsystem" to subsystem)
    )

    suspend fun getMaterialPreview(
        token: String,
        profileRoleId: Long = 1L,
        materialType: String,
        materialId: Long
    ): ApiResponse<EgeOgePreviewResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/exam/v1/rest/secure/challenge/stateexam/$materialType/$materialId/preview",
        headersMap = mapOf("Authorization" to token, "x-mes-globalRoleId" to profileRoleId.toString())
    )
}

class MeshUchebnikExamsApi(private val client: HttpClient) {
    private val base = "https://uchebnik.mos.ru/"

    suspend fun getEgeOgeList(
        token: String,
        subsystem: String = "familymp"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/nsicache/v1/egeoge",
        headersMap = mapOf("Authorization" to token, "x-mes-subsystem" to subsystem)
    )

    suspend fun getExamTasks(
        cacheControl: String = "no-cache",
        examId: Long
    ): ApiResponse<EgeOgeSubjectDetailDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}egeoge/$examId.json",
        headersMap = mapOf("Cache-Control" to cacheControl)
    )

    suspend fun getTaskMaterials(
        cacheControl: String = "no-cache",
        examId: Long,
        taskId: Long
    ): ApiResponse<EgeOgeTaskMaterialsDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}egeoge/$examId/$taskId.json",
        headersMap = mapOf("Cache-Control" to cacheControl)
    )
}

object MeshNetworkClient {
    data class TokenRefreshOutcome(
        val newToken: String?,
        val shouldNotifyUnauthorized: Boolean,
        val networkError: Boolean = false
    )

    internal const val REFRESH_403_COOLDOWN_MS = 1_800_000L

    var onUnauthorizedListener: (() -> Unit)? = null
    var currentAuthTokenProvider: (() -> String?)? = null
    var synchronousTokenRefresher: ((failedToken: String?, is403Refresh: Boolean) -> TokenRefreshOutcome)? = null

    @Volatile
    private var lastUnauthorizedNotifyMs: Long = 0L

    @Volatile
    private var last403RefreshMs: Long = 0L

    fun resetAuthState() {
        lastUnauthorizedNotifyMs = 0L
        last403RefreshMs = 0L
    }

    internal fun isAuthOrRefreshPath(path: String): Boolean {
        return path.endsWith("/v3/token/refresh") ||
            path.endsWith("/v2/token/refresh") ||
            path.contains("/v3/auth/") ||
            path.startsWith("/v1/token/") ||
            path.startsWith("/.well-known/jwks") ||
            path.contains("/sps/oauth/")
    }

    internal fun isCoreDiaryEndpoint(path: String): Boolean {
        val normalizedPath = path.removePrefix("/api/profeducation")
        return normalizedPath.startsWith("/api/family/mobile/v1/profile") ||
            normalizedPath.startsWith("/api/family/web/v1/profile") ||
            normalizedPath.startsWith("/api/family/mobile/v1/marks") ||
            normalizedPath.startsWith("/api/family/mobile/v1/schedule") ||
            normalizedPath.startsWith("/api/family/mobile/v1/homeworks") ||
            normalizedPath.startsWith("/api/family/mobile/v1/lesson_schedule_items") ||
            normalizedPath.startsWith("/api/family/mobile/v1/subject_marks")
    }

    internal fun is403RefreshCandidatePath(path: String): Boolean {
        return path.startsWith("/api/family/mobile/") ||
            path.startsWith("/api/profeducation/family/mobile/") ||
            path.startsWith("/api/family/web/")
    }

    internal fun shouldAttemptTokenRefreshOnResponse(
        statusCode: Int,
        path: String,
        hasAuthHeader: Boolean,
        hasSkipUnauthTag: Boolean,
        isAlreadyRetried: Boolean,
        tokenExpiredLocally: Boolean,
        last403RefreshMs: Long,
        nowMs: Long
    ): Boolean {
        if (!hasAuthHeader || hasSkipUnauthTag || isAlreadyRetried || isAuthOrRefreshPath(path)) {
            return false
        }
        return when (statusCode) {
            401 -> true
            403 -> is403RefreshCandidatePath(path) && (
                tokenExpiredLocally ||
                    last403RefreshMs == 0L ||
                    (nowMs - last403RefreshMs) >= REFRESH_403_COOLDOWN_MS
                )
            else -> false
        }
    }

    internal fun notifyUnauthorizedIfDue() {
        val now = Clock.System.now().toEpochMilliseconds()
        if (now - lastUnauthorizedNotifyMs > 30_000L) {
            lastUnauthorizedNotifyMs = now
            onUnauthorizedListener?.invoke()
        }
    }

    internal fun computeRowLimit(profileId: Long, studentId: Long): String {
        var sum = 0
        for (ch in profileId.toString()) {
            if (ch.isDigit()) sum += ch - '0'
        }
        if (studentId > 0L) {
            for (ch in studentId.toString()) {
                if (ch.isDigit()) sum += ch - '0'
            }
        }
        return sum.toString()
    }

    val httpClient: HttpClient by lazy { createConfiguredHttpClient(followRedirects = true) }
    val noRedirectHttpClient: HttpClient by lazy { createConfiguredHttpClient(followRedirects = false) }

    val familyWebApi: MeshFamilyWebApi by lazy { MeshFamilyWebApi(httpClient) }
    val familyMobileApi: MeshFamilyMobileApi by lazy { MeshFamilyMobileApi(httpClient) }
    val profileInfoApi: MeshProfileInfoApi by lazy { MeshProfileInfoApi(httpClient) }
    val eventCalendarApi: MeshEventCalendarApi by lazy { MeshEventCalendarApi(httpClient) }
    val gamificationApi: MeshGamificationApi by lazy { MeshGamificationApi(httpClient) }
    val partnerLaunchApi: MeshPartnerLaunchApi by lazy { MeshPartnerLaunchApi(noRedirectHttpClient) }
    val ratingApi: MeshRatingApi by lazy { MeshRatingApi(httpClient) }
    val mealsApi: MeshMealsApi by lazy { MeshMealsApi(httpClient) }
    val emiasApi: MeshEmiasApi by lazy { MeshEmiasApi(httpClient) }
    val entrancesApi: MeshEntrancesApi by lazy { MeshEntrancesApi(httpClient) }
    val avatarApi: MeshAvatarApi by lazy { MeshAvatarApi(httpClient) }
    val materialsApi: MeshMaterialsApi by lazy { MeshMaterialsApi(httpClient) }
    val portfolioApi: MeshPortfolioApi by lazy { MeshPortfolioApi(httpClient) }
    val examsApi: MeshExamsApi by lazy { MeshExamsApi(httpClient) }
    val uchebnikExamsApi: MeshUchebnikExamsApi by lazy { MeshUchebnikExamsApi(httpClient) }
    val softSkillsApi: MeshSoftSkillsApi by lazy { MeshSoftSkillsApi(httpClient) }
    val circlesApi: MeshCirclesApi by lazy { MeshCirclesApi(httpClient) }
    val additionalEducationApi: MeshAdditionalEducationApi by lazy { MeshAdditionalEducationApi(httpClient) }
}

class MeshSoftSkillsApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/soft_skills/v1/"

    suspend fun getPeriods(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        aid: Long? = null,
        studentPersonId: String,
        softSkillsCompleted: Boolean = false
    ): ApiResponse<SoftSkillsPeriodsResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}periods",
        headersMap = mapOf(
            "Authorization" to token,
            "profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "aid" to aid?.toString()
        ),
        queryParams = listOf(
            "student_person_id" to studentPersonId,
            "soft_skills_completed" to softSkillsCompleted.toString()
        )
    )

    suspend fun getTeacherSubjectsForStudent(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        aid: Long? = null,
        studentPersonId: String,
        periodId: Long
    ): ApiResponse<SoftSkillsTeacherSubjectsResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}teacherSubjects/forStudent",
        headersMap = mapOf(
            "Authorization" to token,
            "profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "aid" to aid?.toString()
        ),
        queryParams = listOf("student_person_id" to studentPersonId, "period_id" to periodId.toString())
    )

    suspend fun getTeacherSurvey(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        aid: Long? = null,
        studentPersonId: String,
        staffId: Long,
        organizationId: Long,
        periodId: Long
    ): ApiResponse<SoftSkillsTeacherSurveyResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}survey/teacherSurvey",
        headersMap = mapOf(
            "Authorization" to token,
            "profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "aid" to aid?.toString()
        ),
        queryParams = listOf(
            "student_person_id" to studentPersonId,
            "staff_id" to staffId.toString(),
            "organization_id" to organizationId.toString(),
            "period_id" to periodId.toString()
        )
    )

    suspend fun getStudentSurvey(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        aid: Long? = null,
        studentPersonId: String,
        organizationId: Long,
        periodId: Long
    ): ApiResponse<SoftSkillsStudentSurveyResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}survey/studentSurvey",
        headersMap = mapOf(
            "Authorization" to token,
            "profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "aid" to aid?.toString()
        ),
        queryParams = listOf(
            "student_person_id" to studentPersonId,
            "organization_id" to organizationId.toString(),
            "period_id" to periodId.toString()
        )
    )

    suspend fun getQuestionsAnswers(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        aid: Long? = null,
        parallel: Int? = null
    ): ApiResponse<SoftSkillsQuestionsAnswersResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}survey/questionsAnswers",
        headersMap = mapOf(
            "Authorization" to token,
            "profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "aid" to aid?.toString()
        ),
        queryParams = listOf("parallel" to parallel?.toString())
    )

    suspend fun saveSurvey(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        aid: Long? = null,
        body: SoftSkillsSaveSurveyRequestDTO
    ): ApiResponse<String> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}survey",
        headersMap = mapOf(
            "Authorization" to token,
            "profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "aid" to aid?.toString()
        ),
        bodyObj = body
    )

    suspend fun deleteSurvey(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        aid: Long? = null,
        surveyId: Long
    ): ApiResponse<String> = executeMeshRequest(
        client = client,
        method = HttpMethod.Delete,
        rawUrl = "${base}survey/$surveyId",
        headersMap = mapOf(
            "Authorization" to token,
            "profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "aid" to aid?.toString()
        )
    )
}

class MeshCirclesApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/circles/family/v1/"

    suspend fun searchCircles(
        token: String,
        authToken: String,
        subsystem: String = "familymp",
        body: CircleSearchRequest
    ): ApiResponse<CircleSearchResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}circles",
        headersMap = mapOf(
            "Authorization" to token,
            "Auth-Token" to authToken,
            "x-mes-subsystem" to subsystem
        ),
        bodyObj = body
    )

    suspend fun getCirclesByIds(
        token: String,
        authToken: String,
        subsystem: String = "familymp",
        ids: Long,
        excludeScheduleSlots: Boolean = false
    ): ApiResponse<CircleSearchResponse> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}circles/ids",
        headersMap = mapOf(
            "Authorization" to token,
            "Auth-Token" to authToken,
            "x-mes-subsystem" to subsystem
        ),
        queryParams = listOf("ids" to ids.toString(), "excludeScheduleSlots" to excludeScheduleSlots.toString())
    )
}

class MeshAdditionalEducationApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/api/additional_education/v1/"

    suspend fun getAeGroups(
        authToken: String,
        subsystem: String = "familymp",
        clientType: String = "mobile",
        studentId: Long
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}ae_groups",
        headersMap = mapOf(
            "Auth-Token" to authToken,
            "x-mes-subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_id" to studentId.toString())
    )
}
