package ru.mesh.expressive.data.model

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Персональные данные учащегося из официального эндпоинта
 * GET /api/persondata/v1/persons/{personId} (схема PersonData).
 */
@Serializable
data class StudentPersonData(
    val personId: String = "",
    val lastName: String = "",
    val firstName: String = "",
    val patronymic: String = "",
    val birthDate: String = "",
    val snils: String = "",
    val genderId: Int? = null,
    val citizenship: String = "",
    val contacts: List<PersonContactInfo> = emptyList(),
    val documents: List<PersonDocumentInfo> = emptyList(),
    val addresses: List<PersonAddressInfo> = emptyList(),
    val education: List<PersonEducationInfo> = emptyList(),
    val agents: List<PersonAgentInfo> = emptyList()
) {
    val fullName: String
        get() = listOf(lastName, firstName, patronymic)
            .filter { it.isNotBlank() }
            .joinToString(" ")
}

@Serializable
data class PersonContactInfo(
    val typeId: Int? = null,
    val typeName: String = "",
    val value: String = "",
    val isDefault: Boolean = false,
    val isValidated: Boolean = false
)

@Serializable
data class PersonDocumentInfo(
    val typeId: Int? = null,
    val typeName: String = "",
    val series: String = "",
    val number: String = "",
    val subdivisionCode: String = "",
    val issuer: String = "",
    val issued: String = "",
    val expiration: String = "",
    val isValidated: Boolean = false
) {
    val formattedNumber: String
        get() = listOf(series, number)
            .filter { it.isNotBlank() }
            .joinToString(" ")
}

@Serializable
data class PersonAddressInfo(
    val typeName: String = "",
    val address: String = "",
    val flat: String = ""
)

@Serializable
data class PersonEducationInfo(
    val className: String = "",
    val educationForm: String = "",
    val financingType: String = "",
    val serviceType: String = "",
    val trainingBeginAt: String = "",
    val trainingEndAt: String = ""
)

@Serializable
data class PersonAgentInfo(
    val roleName: String = "",
    val fullName: String = ""
)

/**
 * Парсер ответа GET /api/persondata/v1/persons/{personId} согласно схеме PersonData.
 */
fun parseStudentPersonData(element: JsonElement?): StudentPersonData? {
    val obj = element as? JsonObject ?: return null

    val contacts = obj.optArray("contacts").mapNotNull { el ->
        val c = el as? JsonObject ?: return@mapNotNull null
        val data = c.optString("data")
        if (data.isBlank()) return@mapNotNull null
        val typeObj = c.optObject("type")
        PersonContactInfo(
            typeId = c.optInt("type_id") ?: typeObj?.optInt("id"),
            typeName = typeObj?.optString("name").orEmpty(),
            value = data,
            isDefault = c.optBoolean("default") == true,
            isValidated = (c.optInt("validation_state_id") ?: 0) == 1
        )
    }

    val documents = obj.optArray("documents").mapNotNull { el ->
        val d = el as? JsonObject ?: return@mapNotNull null
        val series = d.optString("series")
        val number = d.optString("number")
        if (series.isBlank() && number.isBlank()) return@mapNotNull null
        val typeObj = d.optObject("document_type")
        PersonDocumentInfo(
            typeId = d.optInt("document_type_id") ?: typeObj?.optInt("id"),
            typeName = typeObj?.optString("name").orEmpty(),
            series = series,
            number = number,
            subdivisionCode = d.optString("subdivision_code"),
            issuer = d.optString("issuer"),
            issued = d.optString("issued"),
            expiration = d.optString("expiration"),
            isValidated = (d.optInt("validation_state_id") ?: 0) == 1
        )
    }

    val addresses = obj.optArray("addresses").mapNotNull { el ->
        val a = el as? JsonObject ?: return@mapNotNull null
        val addrObj = a.optObject("address")
        val fullAddress = addrObj?.optString("address").orEmpty()
        if (fullAddress.isBlank()) return@mapNotNull null
        val typeObj = a.optObject("address_type")
        PersonAddressInfo(
            typeName = typeObj?.optString("name").orEmpty(),
            address = fullAddress,
            flat = addrObj?.optString("flat").orEmpty()
        )
    }

    val education = obj.optArray("education").mapNotNull { el ->
        val e = el as? JsonObject ?: return@mapNotNull null
        val classObj = e.optObject("class")
        val info = PersonEducationInfo(
            className = classObj?.optString("name").orEmpty(),
            educationForm = e.optObject("education_form")?.optString("name").orEmpty(),
            financingType = e.optObject("financing_type")?.optString("name").orEmpty(),
            serviceType = e.optObject("service_type")?.optString("name").orEmpty(),
            trainingBeginAt = e.optString("training_begin_at"),
            trainingEndAt = e.optString("training_end_at")
        )
        if (info.className.isBlank() &&
            info.educationForm.isBlank() &&
            info.financingType.isBlank() &&
            info.serviceType.isBlank()
        ) {
            null
        } else {
            info
        }
    }

    val agents = obj.optArray("agents").mapNotNull { el ->
        val ag = el as? JsonObject ?: return@mapNotNull null
        val personObj = ag.optObject("agent_person")
        val name = listOf(
            personObj?.optString("lastname").orEmpty(),
            personObj?.optString("firstname").orEmpty(),
            personObj?.optString("patronymic").orEmpty()
        ).filter { it.isNotBlank() }.joinToString(" ")
        if (name.isBlank()) return@mapNotNull null
        PersonAgentInfo(
            roleName = ag.optObject("agent_type")?.optString("name").orEmpty(),
            fullName = name
        )
    }

    return StudentPersonData(
        personId = obj.optString("person_id"),
        lastName = obj.optString("lastname"),
        firstName = obj.optString("firstname"),
        patronymic = obj.optString("patronymic"),
        birthDate = obj.optString("birthdate"),
        snils = obj.optString("snils"),
        genderId = obj.optInt("gender_id"),
        citizenship = obj.optObject("citizenship")?.optString("name").orEmpty(),
        contacts = contacts,
        documents = documents,
        addresses = addresses,
        education = education,
        agents = agents
    )
}

/**
 * Форматирует СНИЛС по маске XXX-XXX-XXX XX (как snilsFormatter в официальном клиенте).
 */
fun formatSnils(raw: String?): String {
    val digits = raw.orEmpty().filter(Char::isDigit)
    if (digits.length != 11) return raw?.trim().orEmpty()
    return "${digits.substring(0, 3)}-${digits.substring(3, 6)}-${digits.substring(6, 9)} ${digits.substring(9, 11)}"
}

fun formatPersonDate(raw: String?): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isBlank()) return ""
    return try {
        val parsed = LocalDate.parse(trimmed.substringBefore("T").trim())
        val dd = parsed.dayOfMonth.toString().padStart(2, '0')
        val mm = parsed.monthNumber.toString().padStart(2, '0')
        "$dd.$mm.${parsed.year}"
    } catch (_: Exception) {
        trimmed
    }
}

fun formatGenderLabel(genderId: Int?): String = when (genderId) {
    1 -> "Мужской"
    2 -> "Женский"
    else -> ""
}

private fun JsonObject.optString(key: String): String {
    val el = get(key) as? JsonPrimitive ?: return ""
    if (el is JsonNull) return ""
    return runCatching { el.content.trim() }.getOrDefault("")
}

private fun JsonObject.optInt(key: String): Int? {
    val el = get(key) as? JsonPrimitive ?: return null
    if (el is JsonNull) return null
    return el.intOrNull
}

private fun JsonObject.optBoolean(key: String): Boolean? {
    val el = get(key) as? JsonPrimitive ?: return null
    if (el is JsonNull) return null
    return el.booleanOrNull
}

private fun JsonObject.optObject(key: String): JsonObject? {
    return get(key) as? JsonObject
}

private fun JsonObject.optArray(key: String): List<JsonElement> {
    return (get(key) as? JsonArray)?.toList() ?: emptyList()
}
