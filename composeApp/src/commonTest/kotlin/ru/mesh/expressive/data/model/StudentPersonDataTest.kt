package ru.mesh.expressive.data.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StudentPersonDataTest {

    @Test
    fun parseFullOfficialPersonDataSchema() {
        val json = """
            {
              "id": 123,
              "person_id": "26b5e6be-1d73-43ab-9eb3-20545a2874ea",
              "lastname": "Смирнов",
              "firstname": "Александр",
              "patronymic": "Дмитриевич",
              "birthdate": "2009-05-14",
              "snils": "12345678901",
              "gender_id": 1,
              "citizenship": { "id": 1, "name": "Российская Федерация" },
              "contacts": [
                {
                  "type_id": 3,
                  "data": "student@example.ru",
                  "default": true,
                  "validation_state_id": 1,
                  "type": { "id": 3, "name": "e-mail" }
                },
                {
                  "type_id": 1,
                  "data": "   ",
                  "type": { "id": 1, "name": "Телефон" }
                }
              ],
              "documents": [
                {
                  "document_type_id": 1,
                  "series": "4521",
                  "number": "123456",
                  "subdivision_code": "770-001",
                  "issuer": "ГУ МВД",
                  "issued": "2023-06-01",
                  "expiration": null,
                  "validation_state_id": 1,
                  "document_type": { "id": 1, "name": "Паспорт РФ" }
                }
              ],
              "addresses": [
                {
                  "address": { "address": "г. Москва, ул. Примерная, д. 10, кв. 25", "flat": "25" },
                  "address_type": { "id": 2, "name": "Постоянная регистрация" }
                }
              ],
              "education": [
                {
                  "class": { "name": "10 «А»" },
                  "education_form": { "name": "Очная" },
                  "financing_type": { "name": "Бюджет" },
                  "service_type": { "name": "Основное образование" }
                }
              ],
              "agents": [
                {
                  "agent_type": { "name": "Мать" },
                  "agent_person": { "lastname": "Смирнова", "firstname": "Елена", "patronymic": "Игоревна" }
                }
              ]
            }
        """.trimIndent()

        val parsed = parseStudentPersonData(Json.parseToJsonElement(json))
        assertNotNull(parsed)
        assertEquals("26b5e6be-1d73-43ab-9eb3-20545a2874ea", parsed.personId)
        assertEquals("Смирнов Александр Дмитриевич", parsed.fullName)
        assertEquals("12345678901", parsed.snils)
        assertEquals("2009-05-14", parsed.birthDate)
        assertEquals(1, parsed.genderId)
        assertEquals("Российская Федерация", parsed.citizenship)
        assertEquals(1, parsed.contacts.size)
        assertEquals("e-mail", parsed.contacts[0].typeName)
        assertEquals("student@example.ru", parsed.contacts[0].value)
        assertTrue(parsed.contacts[0].isValidated)
        assertTrue(parsed.contacts[0].isDefault)
        assertEquals(1, parsed.documents.size)
        assertEquals("4521 123456", parsed.documents[0].formattedNumber)
        assertEquals("770-001", parsed.documents[0].subdivisionCode)
        assertEquals(1, parsed.addresses.size)
        assertEquals("Постоянная регистрация", parsed.addresses[0].typeName)
        assertEquals(1, parsed.education.size)
        assertEquals("Очная", parsed.education[0].educationForm)
        assertEquals(1, parsed.agents.size)
        assertEquals("Смирнова Елена Игоревна", parsed.agents[0].fullName)
    }

    @Test
    fun parseNullOrNonObjectReturnsNull() {
        assertNull(parseStudentPersonData(null))
        assertNull(parseStudentPersonData(Json.parseToJsonElement("null")))
        assertNull(parseStudentPersonData(Json.parseToJsonElement("[]")))
    }

    @Test
    fun formattersProduceExpectedOutput() {
        assertEquals("123-456-789 01", formatSnils("12345678901"))
        assertEquals("123-456-789 01", formatSnils("123-456-789 01"))
        assertEquals("12345", formatSnils("12345"))
        assertEquals("", formatSnils(null))
        assertEquals("14.05.2009", formatPersonDate("2009-05-14T00:00:00Z"))
        assertEquals("", formatPersonDate(""))
        assertEquals("Мужской", formatGenderLabel(1))
        assertEquals("Женский", formatGenderLabel(2))
        assertEquals("", formatGenderLabel(null))
    }
}
