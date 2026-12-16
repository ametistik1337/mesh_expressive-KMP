package ru.mesh.expressive.util

import ru.mesh.expressive.data.model.StudentProfile

/**
 * Безопасное форматирование имени профиля.
 *
 * Если сервер вернул пустое имя или пунктуационную заглушку вроде «.», нельзя
 * показывать точку или выдуманные инициалы «МЭ». Пока профиль грузится UI
 * показывает статус загрузки, а если профиль уже есть, но имя мусорное —
 * явную ошибку.
 */
object ProfileNameFormatter {

    const val LOADING_NAME = "Загрузка профиля…"
    const val ERROR_NAME = "Ошибка данных профиля"

    @kotlin.concurrent.Volatile
    var customDisplayNameOverride: String = ""

    private val edgePunctuation = charArrayOf(
        '.', ',', ';', ':', '·', '•', '…', '-', '–', '—', '(', ')', '[', ']', '"', '\'', '«', '»'
    )

    data class ProfileDisplay(
        val name: String,
        val initials: String,
        val isLoading: Boolean,
        val isError: Boolean
    )

    fun cleanPart(raw: String?): String {
        val trimmed = raw.orEmpty()
            .replace('\u00A0', ' ')
            .trim()
            .trim(*edgePunctuation)
            .trim()
        return if (trimmed.any { it.isLetter() }) trimmed else ""
    }

    fun fullName(firstName: String?, lastName: String?, middleName: String? = null): String =
        listOf(firstName, lastName, middleName)
            .map(::cleanPart)
            .filter { it.isNotBlank() }
            .joinToString(" ")

    fun initials(firstName: String?, lastName: String?): String {
        val first = cleanPart(firstName).firstOrNull { it.isLetter() }
        val last = cleanPart(lastName).firstOrNull { it.isLetter() }
        return buildString {
            if (first != null) append(first.uppercaseChar())
            if (last != null) append(last.uppercaseChar())
        }
    }

    fun hasIdentity(profile: StudentProfile): Boolean =
        profile.id.isNotBlank() || profile.personId > 0L || profile.profileId > 0L

    fun resolve(profile: StudentProfile): ProfileDisplay =
        resolve(profile.firstName, profile.lastName, hasIdentity(profile))

    fun resolve(firstName: String?, lastName: String?, hasIdentity: Boolean): ProfileDisplay {
        val custom = customDisplayNameOverride.trim()
        if (custom.isNotBlank()) {
            val parts = custom.split(Regex("\\s+")).filter { it.isNotBlank() }
            val customInitials = buildString {
                parts.getOrNull(0)?.firstOrNull { it.isLetter() }?.let { append(it.uppercaseChar()) }
                parts.getOrNull(1)?.firstOrNull { it.isLetter() }?.let { append(it.uppercaseChar()) }
            }
            return ProfileDisplay(
                name = custom,
                initials = customInitials,
                isLoading = false,
                isError = false
            )
        }
        val name = fullName(firstName, lastName)
        if (name.isNotBlank()) {
            return ProfileDisplay(
                name = name,
                initials = initials(firstName, lastName),
                isLoading = false,
                isError = false
            )
        }
        return if (hasIdentity) {
            ProfileDisplay(ERROR_NAME, "", isLoading = false, isError = true)
        } else {
            ProfileDisplay(LOADING_NAME, "", isLoading = true, isError = false)
        }
    }
}
