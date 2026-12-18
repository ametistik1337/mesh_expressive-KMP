package ru.mesh.expressive.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import ru.mesh.expressive.data.model.CorePeriodsScheduleWrapperDTO
import ru.mesh.expressive.data.model.WorkbookLatestWorkDto
import ru.mesh.expressive.data.model.WorkbookPeriodDto
import ru.mesh.expressive.data.model.WorkbookSubjectDto
import ru.mesh.expressive.data.model.WorkbookSubjectWorkDto
import ru.mesh.expressive.data.model.WorkbookWorkDetailDto

// ======================== Колледж МЭШ (СПО) DTOs ========================

@Serializable
data class StudentCardSchoolDTO(
    @SerialName("name") val name: String? = null,
    @SerialName("founder_name") val founderName: String? = null
)

@Serializable
data class StudentCardDTO(
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("student_card_number") val studentCardNumber: String? = null,
    @SerialName("student_card_issue_date") val studentCardIssueDate: String? = null,
    @SerialName("student_card_valid_until") val studentCardValidUntil: String? = null,
    @SerialName("education_form_name") val educationFormName: String? = null,
    @SerialName("education_level_name") val educationLevelName: String? = null,
    @SerialName("class_level_name") val classLevelName: String? = null,
    @SerialName("profession_specialty_name") val professionSpecialtyName: String? = null,
    @SerialName("enrollment_order_number") val enrollmentOrderNumber: String? = null,
    @SerialName("enrollment_order_date") val enrollmentOrderDate: String? = null,
    @SerialName("school") val school: StudentCardSchoolDTO? = null
)

@Serializable
data class StudentCardQrDTO(
    @SerialName("qr_code") val qrCode: String? = null,
    @SerialName("qr_url") val qrUrl: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("ttl_seconds") val ttlSeconds: Int? = null
)

@Serializable
data class AttestationMarkDTO(
    @SerialName("final_mark_id") val finalMarkId: Long? = null,
    @SerialName("value") val value: Int? = null,
    @SerialName("attested") val attested: Boolean? = null,
    @SerialName("grade_system_type") val gradeSystemType: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("academic_debt") val academicDebt: Boolean? = null,
    @SerialName("academic_debt_final_mark_id") val academicDebtFinalMarkId: Long? = null,
    @SerialName("is_good_reason") val isGoodReason: Boolean? = null
)

@Serializable
data class AttestationSubjectDTO(
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("hours") val hours: Int? = null,
    @SerialName("mark") val mark: AttestationMarkDTO? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("teachers") val teachers: List<String>? = null,
    @SerialName("theme") val theme: String? = null
)

@Serializable
data class AttestationFormDTO(
    @SerialName("attestation_form_name") val attestationFormName: String? = null,
    @SerialName("subjects") val subjects: List<AttestationSubjectDTO>? = null
)

@Serializable
data class AttestationSemesterDTO(
    @SerialName("academic_year_id") val academicYearId: Int? = null,
    @SerialName("attestation_periods_id") val attestationPeriodsId: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("attestation_forms") val attestationForms: List<AttestationFormDTO>? = null
)

@Serializable
data class AttestationYearDTO(
    @SerialName("academic_year_name") val academicYearName: String? = null,
    @SerialName("class_level_name") val classLevelName: String? = null,
    @SerialName("class_level_id") val classLevelId: Int? = null,
    @SerialName("academic_year_id") val academicYearId: Int? = null,
    @SerialName("is_current_year") val isCurrentYear: Boolean? = null
)

@Serializable
data class AttestationGiaFormDTO(
    @SerialName("subject_id") val subjectId: Long? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("mark") val mark: AttestationMarkDTO? = null,
    @SerialName("exam_commission_chairman_name") val examCommissionChairmanName: String? = null,
    @SerialName("supervisor_name") val supervisorName: String? = null,
    @SerialName("theme") val theme: String? = null,
    @SerialName("defense_date") val defenseDate: String? = null,
    @SerialName("exam_date") val examDate: String? = null,
    @SerialName("order_date") val orderDate: String? = null,
    @SerialName("exam_protocol_id") val examProtocolId: Long? = null
)

@Serializable
data class AttestationDiplomaDTO(
    @SerialName("commission_decision_date") val commissionDecisionDate: String? = null,
    @SerialName("issue_date") val issueDate: String? = null,
    @SerialName("qualification_name") val qualificationName: String? = null,
    @SerialName("registration_number") val registrationNumber: String? = null
)

@Serializable
data class AttestationGiaDTO(
    @SerialName("academic_year_id") val academicYearId: Int? = null,
    @SerialName("gia_forms") val giaForms: List<AttestationGiaFormDTO>? = null,
    @SerialName("diploma") val diploma: AttestationDiplomaDTO? = null
)

@Serializable
data class AttestationResponseDTO(
    @SerialName("semesters") val semesters: List<AttestationSemesterDTO>? = null,
    @SerialName("years") val years: List<AttestationYearDTO>? = null,
    @SerialName("gia") val gia: AttestationGiaDTO? = null
)

@Serializable
data class CompilationMaterialDTO(
    @SerialName("id") val id: Long? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("business_type") val businessType: String? = null,
    @SerialName("business_type_name") val businessTypeName: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("author") val author: String? = null,
    @SerialName("rating") val rating: Double? = null,
    @SerialName("view_count") val viewCount: Int? = null,
    @SerialName("icon_url") val iconUrl: String? = null,
    @SerialName("full_cover_url") val fullCoverUrl: String? = null,
    @SerialName("launch_url") val launchUrl: String? = null
)

@Serializable
data class CompilationGroupDTO(
    @SerialName("groupValue") val groupValue: String? = null,
    @SerialName("materials") val materials: List<CompilationMaterialDTO>? = null
)

@Serializable
data class CompilationsResponseDTO(
    @SerialName("data") val data: List<CompilationGroupDTO>? = null,
    @SerialName("meta") val meta: JsonElement? = null
)

// ======================== Москва и ФГИС (Общие расширенные DTOs) ========================

@Serializable
data class StudentWorkCreateRequest(
    @SerialName("lesson_schedule_item_id") val lessonScheduleItemId: Long,
    @SerialName("student_profile_id") val studentProfileId: Long,
    @SerialName("work_type") val workType: String = "INDEPENDENT_WORK",
    @SerialName("variant") val variant: Int? = null
)

@Serializable
data class StudentWorkVariantRequest(
    @SerialName("variant") val variant: Int? = null
)

@Serializable
data class StudentWorkTokenDTO(
    @SerialName("token") val token: String? = null,
    @SerialName("file_link") val fileLink: String? = null,
    @SerialName("file_uuid") val fileUuid: String? = null
)

@Serializable
data class StudentWorkFileItem(
    @SerialName("file_uuid") val fileUuid: String,
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("order_number") val orderNumber: Int? = null,
    @SerialName("size") val size: Long? = null,
    @SerialName("extension") val extension: String? = null,
    @SerialName("deleted") val deleted: Boolean? = null
)

@Serializable
data class StudentWorkFilesAttachRequest(
    @SerialName("files") val files: List<StudentWorkFileItem>
)

@Serializable
data class AeLeaveGroupNotificationRequest(
    @SerialName("id") val id: Long,
    @SerialName("student_profile_id") val studentProfileId: Long,
    @SerialName("author_id") val authorId: Long,
    @SerialName("reason_id") val reasonId: Int
)

@Serializable
data class AeStorageAccessRequest(
    @SerialName("student_profile_id") val studentProfileId: Long,
    @SerialName("parent_profile_id") val parentProfileId: Long,
    @SerialName("file_uuid") val fileUuid: String? = null
)

@Serializable
data class CertificateCreateRequest(
    @SerialName("organizationId") val organizationId: Long,
    @SerialName("studentId") val studentId: String,
    @SerialName("isAcadem") val isAcadem: Boolean = false
)

// ======================== Ktor-сервисы ========================

class MeshCollegeIsppApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getCollegeVisits(
        token: String,
        subsystem: String = "familypom",
        clientType: String = "diary-mobile",
        contractId: String,
        from: String,
        to: String
    ): ApiResponse<VisitListResponseDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/profeducation/family/ispp/v1/visits",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("contract_id" to contractId, "from" to from, "to" to to)
    )
}

class MeshEjCoreExtendedApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getCorePeriodsSchedules(
        ejPrefix: String = "api/ej",
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile",
        studentProfileId: Long
    ): ApiResponse<List<CorePeriodsScheduleWrapperDTO>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}${ejPrefix.trimStart('/')}/core/family/v1/periods_schedules",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        ),
        queryParams = listOf("student_profile_id" to studentProfileId.toString())
    )

    suspend fun getAcademicYears(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/core/family/v1/academic_years",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun getTrainingCamp(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        clientType: String = "diary-mobile"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/core/family/v1/training_camp",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem,
            "client-type" to clientType
        )
    )

    suspend fun getNonattendanceReasons(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        aeOnly: Boolean = false
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/core/family/v1/nonattendance_reasons",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        queryParams = listOf("ae_only" to aeOnly.toString())
    )

    suspend fun getTeacherProfiles(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        schoolId: Long? = null,
        classUnitId: Long? = null,
        academicYearId: Long? = null,
        types: String = "teacher",
        page: Int = 1,
        perPage: Int = 50
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/core/family/v1/teacher_profiles",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        queryParams = listOf(
            "school_id" to schoolId?.toString(),
            "class_unit_id" to classUnitId?.toString(),
            "academic_year_id" to academicYearId?.toString(),
            "types" to types,
            "page" to page.toString(),
            "per_page" to perPage.toString()
        )
    )

    suspend fun getStudentPsychologist(
        token: String,
        subsystem: String = "familymp",
        schoolIntegrationId: String? = null
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/psychology/v1/studentPsychologist",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "schoolIntegrationId" to schoolIntegrationId
        )
    )

    suspend fun createPsychologistRequest(
        token: String,
        subsystem: String = "familymp",
        schoolIntegrationId: String? = null,
        body: JsonObject
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/ej/psychology/v1/psychologistRequests",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem,
            "schoolIntegrationId" to schoolIntegrationId
        ),
        bodyObj = body
    )
}

class MeshStudentWorkApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun createStudentWork(
        ejPrefix: String = "api/ej",
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        body: StudentWorkCreateRequest
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "$base${ejPrefix.trim('/')}/attachments/v1/student_work",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        bodyObj = body
    )

    suspend fun updateStudentWorkVariant(
        ejPrefix: String = "api/ej",
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        studentWorkId: Long,
        body: JsonObject
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Put,
        rawUrl = "$base${ejPrefix.trim('/')}/attachments/v1/student_work/$studentWorkId/variant",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        bodyObj = body
    )

    suspend fun getStudentWorkStorageAccess(
        ejPrefix: String = "api/ej",
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        studentWorkId: Long
    ): ApiResponse<StudentWorkTokenDTO> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "$base${ejPrefix.trim('/')}/attachments/v1/files/by_student_work/$studentWorkId/storage_access",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        )
    )

    suspend fun attachStudentWorkFiles(
        ejPrefix: String = "api/ej",
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        studentWorkId: Long,
        body: StudentWorkFilesAttachRequest
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "$base${ejPrefix.trim('/')}/attachments/v1/files/by_student_work/$studentWorkId",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        bodyObj = body
    )
}

class MeshAdditionalServicesApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getAdditionalEducationGroups(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        studentIds: String,
        includeFakeGroup: Boolean = false
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/additional_education/v1/ae_groups",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        queryParams = listOf("student_ids" to studentIds, "include_fake_group" to includeFakeGroup.toString())
    )

    suspend fun sendAeLeaveNotification(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        body: AeLeaveGroupNotificationRequest
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/additional_education/v1/ae_leave_group_notifications",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        bodyObj = body
    )

    suspend fun getAeStorageAccess(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        method: String,
        storage: String,
        body: AeStorageAccessRequest
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/additional_education/v1/ae_attachments/storage_access",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        queryParams = listOf("method" to method, "storage" to storage),
        bodyObj = body
    )

    suspend fun getIssuedBooks(
        token: String,
        subsystem: String = "familymp",
        personId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/education_books/v1/issued_materials",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("personId" to personId)
    )

    suspend fun getCertificates(
        token: String,
        studentId: String,
        limit: Int = 20,
        offset: Int = 0,
        requestDateFrom: String? = null
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/certificates/family/v1/certificates",
        headersMap = mapOf("Authorization" to token),
        queryParams = listOf(
            "studentId" to studentId,
            "limit" to limit.toString(),
            "offset" to offset.toString(),
            "requestDateFrom" to requestDateFrom
        )
    )

    suspend fun getCertificateDetails(
        token: String,
        certificateId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/certificates/family/v1/certificates/$certificateId",
        headersMap = mapOf("Authorization" to token)
    )

    suspend fun getCertificateStatuses(
        token: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/certificates/family/v1/certificates/statuses",
        headersMap = mapOf("Authorization" to token)
    )

    suspend fun createCertificate(
        token: String,
        body: CertificateCreateRequest
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/certificates/family/v1/certificates",
        headersMap = mapOf("Authorization" to token),
        bodyObj = body
    )

    suspend fun requestCertificateHardcopy(
        token: String,
        certificateId: String
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Patch,
        rawUrl = "${base}api/certificates/family/v1/certificates/$certificateId/hardcopy",
        headersMap = mapOf("Authorization" to token)
    )

    suspend fun getEntrancesStatus(
        token: String,
        subsystem: String = "familymp",
        personId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/pass/entrances/v1/status",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("personId" to personId)
    )

    suspend fun getLastClaimViolation(
        token: String,
        profileId: Long,
        subsystem: String = "familymp"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/claims/v1/violation/last",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        )
    )

    suspend fun sendClaimViolation(
        token: String,
        profileId: Long,
        subsystem: String = "familymp",
        fields: Map<String, String> = emptyMap(),
        filePartName: String? = null,
        fileName: String? = null,
        fileBytes: ByteArray? = null,
        fileMimeType: String = "application/octet-stream"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/claims/v1/violation",
        headersMap = mapOf(
            "Authorization" to token,
            "Profile-id" to profileId.toString(),
            "X-Mes-Subsystem" to subsystem
        ),
        isMultipart = true
    ) {
        setBody(
            MultiPartFormDataContent(
                formData {
                    fields.forEach { (k, v) -> append(k, v) }
                    if (filePartName != null && fileBytes != null) {
                        append(
                            filePartName,
                            fileBytes,
                            Headers.build {
                                append(HttpHeaders.ContentType, fileMimeType)
                                append(HttpHeaders.ContentDisposition, "filename=\"${fileName ?: "attachment"}\"")
                            }
                        )
                    }
                }
            )
        )
    }

    suspend fun getConsents(
        token: String,
        personIds: String,
        offset: Int = 0,
        limit: Int = 50
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/consents/consents",
        headersMap = mapOf("Authorization" to token),
        queryParams = listOf("person_ids" to personIds, "offset" to offset.toString(), "limit" to limit.toString())
    )

    suspend fun getConsentsPermissionStatus(
        token: String,
        personIds: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/consents/permission_status",
        headersMap = mapOf("Authorization" to token),
        queryParams = listOf("person_ids" to personIds)
    )

    suspend fun updateParentConsentStatus(
        token: String,
        body: JsonObject
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Post,
        rawUrl = "${base}api/consents/parent_consent_status",
        headersMap = mapOf("Authorization" to token),
        bodyObj = body
    )

    suspend fun getPersonData(
        token: String,
        personId: String,
        subsystem: String? = null
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/persondata/v1/persons/$personId",
        headersMap = mapOf(
            "Authorization" to token,
            "X-Mes-Subsystem" to subsystem
        )
    )

    suspend fun getFosUrl(token: String): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/fos/v1/url",
        headersMap = mapOf("Authorization" to token)
    )

    suspend fun checkMaxPartnerUser(
        token: String,
        personId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/aupd/v2/external-partners/check-for-max-user",
        headersMap = mapOf("Authorization" to token),
        queryParams = listOf("person_id" to personId)
    )

    suspend fun checkVkPartnerUser(
        token: String,
        personId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/aupd/v2/external-partners/check-for-vk-user",
        headersMap = mapOf("Authorization" to token),
        queryParams = listOf("person_id" to personId)
    )

    suspend fun getCreditOrganizations(token: String): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/nsi/dictionaries/v1/credit_organizations",
        headersMap = mapOf("Authorization" to token)
    )

    suspend fun getGamificationPartners(token: String): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/nsi/dictionaries/v1/GAMIFICATION_PARTNER",
        headersMap = mapOf("Authorization" to token)
    )
}

class MeshMessagesAndKnowledgeApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getMessagesFeed(
        token: String,
        subsystem: String = "familymp",
        page: Int = 1,
        npp: Int = 20,
        filterJson: String? = null
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/instantmessages/v1/feed",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("page" to page.toString(), "npp" to npp.toString(), "filter" to filterJson)
    )

    suspend fun getMessagesNewCount(
        token: String,
        subsystem: String = "familymp",
        roleId: Int = 1,
        filterJson: String? = null
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/instantmessages/v1/count_new",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("role_id" to roleId.toString(), "filter" to filterJson)
    )

    suspend fun getMessagesNewImportantCount(
        token: String,
        subsystem: String = "familymp",
        filterJson: String? = null
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/instantmessages/v1/count_new_important",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("filter" to filterJson)
    )

    suspend fun getKnowledgeMastery(
        token: String,
        personId: String,
        groupId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/knowledge_skill/v1/mastery",
        headersMap = mapOf("Authorization" to token),
        queryParams = listOf("personId" to personId, "groupId" to groupId)
    )

    suspend fun getKnowledgeSubjects(token: String): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/knowledge_skill/v1/subjects",
        headersMap = mapOf("Authorization" to token)
    )

    suspend fun getLrsResults(
        token: String,
        subsystem: String = "familymp",
        context: String,
        size: Int = 50,
        page: Int = 0
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/lrs/v2/results",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("context" to context, "size" to size.toString(), "page" to page.toString())
    )

    suspend fun getSfpSummaries(
        token: String,
        studentId: Long,
        from: String,
        to: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/sfp/service/v1/summaries",
        headersMap = mapOf("Authorization" to token),
        queryParams = listOf("studentId" to studentId.toString(), "from" to from, "to" to to)
    )

    suspend fun getSfpSummaryDetails(
        token: String,
        summaryId: String
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/sfp/service/v1/summaries/$summaryId",
        headersMap = mapOf("Authorization" to token)
    )

    suspend fun getNotificationSettings(
        token: String,
        subsystem: String = "familymp",
        mailTargetId: String = "6"
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/notifications/usersettings/v1/user/setting",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("mail_target_id" to mailTargetId)
    )

    suspend fun updateNotificationSetting(
        token: String,
        subsystem: String = "familymp",
        userSettingId: Long,
        isSubscribed: Boolean,
        timeTo: String? = null
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Put,
        rawUrl = "${base}api/notifications/usersettings/v1/user/setting/$userSettingId",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("is_subscribed" to isSubscribed.toString(), "time_to" to timeTo)
    )

    suspend fun getUserSettings(
        token: String,
        subsystem: String = "familymp",
        name: String,
        subsystemId: Int = 1,
        clientId: String? = null
    ): ApiResponse<JsonElement> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/usersettings/v1",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("name" to name, "subsystem_id" to subsystemId.toString(), "client_id" to clientId)
    )

    suspend fun updateUserSettings(
        token: String,
        subsystem: String = "familymp",
        name: String,
        subsystemId: Int = 1,
        clientId: String? = null,
        body: JsonObject
    ): ApiResponse<Unit> = executeMeshRequest(
        client = client,
        method = HttpMethod.Put,
        rawUrl = "${base}api/usersettings/v1",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem),
        queryParams = listOf("name" to name, "subsystem_id" to subsystemId.toString(), "client_id" to clientId),
        bodyObj = body
    )
}

class MeshWorkbookApi(private val client: HttpClient) {
    private val base = "https://school.mos.ru/"

    suspend fun getLatestWorks(
        token: String,
        subsystem: String = "familymp",
        roleId: String? = null,
        personId: String
    ): ApiResponse<List<WorkbookLatestWorkDto>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/workbook/v1/workBook/latest",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem, "x-mes-roleid" to roleId),
        queryParams = listOf("personId" to personId)
    )

    suspend fun getPeriods(
        token: String,
        subsystem: String = "familymp",
        roleId: String? = null
    ): ApiResponse<List<WorkbookPeriodDto>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/workbook/v1/workBook/periods",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem, "x-mes-roleid" to roleId)
    )

    suspend fun getSubjects(
        token: String,
        subsystem: String = "familymp",
        roleId: String? = null,
        personId: String
    ): ApiResponse<List<WorkbookSubjectDto>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/workbook/v1/workBook/subjects/all",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem, "x-mes-roleid" to roleId),
        queryParams = listOf("personId" to personId)
    )

    suspend fun getSubjectsCollege(
        token: String,
        subsystem: String = "familypom",
        roleId: String? = null,
        personId: String
    ): ApiResponse<List<WorkbookSubjectDto>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/workbook/v1/workbook/subjects/all",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem, "x-mes-roleid" to roleId),
        queryParams = listOf("personId" to personId)
    )

    suspend fun getSubjectWorks(
        token: String,
        subsystem: String = "familymp",
        roleId: String? = null,
        subjectId: Long,
        personId: String,
        startDate: String,
        endDate: String
    ): ApiResponse<List<WorkbookSubjectWorkDto>> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/workbook/v1/workBook/subjects/$subjectId",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem, "x-mes-roleid" to roleId),
        queryParams = listOf("personId" to personId, "startDate" to startDate, "endDate" to endDate)
    )

    suspend fun getWorkDetail(
        token: String,
        subsystem: String = "familymp",
        roleId: String? = null,
        personId: String,
        workType: String,
        lessonScheduleItemId: Long
    ): ApiResponse<WorkbookWorkDetailDto> = executeMeshRequest(
        client = client,
        method = HttpMethod.Get,
        rawUrl = "${base}api/ej/workbook/v1/workBook/work",
        headersMap = mapOf("Authorization" to token, "X-Mes-Subsystem" to subsystem, "x-mes-roleid" to roleId),
        queryParams = listOf(
            "personId" to personId,
            "workType" to workType,
            "lessonScheduleItemId" to lessonScheduleItemId.toString()
        )
    )
}

object MeshExtendedNetworkClient {
    val collegeIsppApi: MeshCollegeIsppApi by lazy { MeshCollegeIsppApi(MeshNetworkClient.httpClient) }
    val ejCoreExtendedApi: MeshEjCoreExtendedApi by lazy { MeshEjCoreExtendedApi(MeshNetworkClient.httpClient) }
    val studentWorkApi: MeshStudentWorkApi by lazy { MeshStudentWorkApi(MeshNetworkClient.httpClient) }
    val additionalServicesApi: MeshAdditionalServicesApi by lazy { MeshAdditionalServicesApi(MeshNetworkClient.httpClient) }
    val messagesAndKnowledgeApi: MeshMessagesAndKnowledgeApi by lazy { MeshMessagesAndKnowledgeApi(MeshNetworkClient.httpClient) }
    val workbookApi: MeshWorkbookApi by lazy { MeshWorkbookApi(MeshNetworkClient.httpClient) }
}
