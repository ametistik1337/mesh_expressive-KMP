package ru.mesh.expressive.data.model

/**
 * Категории персональной и учебной информации, которые можно скрыть в режиме приватности.
 */
enum class PrivacyMaskCategory {
    NAME,
    SCHOOL,
    LESSONS,
    HOMEWORK,
    MARKS
}

/**
 * Быстрые пресеты настроек режима скрытия.
 */
enum class PrivacyPreset {
    PROFILE_ONLY,
    STUDY_ONLY,
    HIDE_ALL
}

/**
 * Конфигурация режима скрытия личной информации (для скриншотов, демонстрации экрана и т.п.).
 */
data class PrivacyModeConfig(
    val isEnabled: Boolean = false,
    val hideName: Boolean = true,
    val hideSchool: Boolean = true,
    val hideLessons: Boolean = false,
    val hideHomework: Boolean = false,
    val hideMarks: Boolean = false
) {
    val shouldHideName: Boolean get() = isEnabled && hideName
    val shouldHideSchool: Boolean get() = isEnabled && hideSchool
    val shouldHideLessons: Boolean get() = isEnabled && hideLessons
    val shouldHideHomework: Boolean get() = isEnabled && hideHomework
    val shouldHideMarks: Boolean get() = isEnabled && hideMarks

    val selectedCategoryCount: Int
        get() = listOf(hideName, hideSchool, hideLessons, hideHomework, hideMarks).count { it }

    val activePresetOrNull: PrivacyPreset?
        get() = when {
            hideName && hideSchool && !hideLessons && !hideHomework && !hideMarks -> PrivacyPreset.PROFILE_ONLY
            !hideName && !hideSchool && hideLessons && hideHomework && hideMarks -> PrivacyPreset.STUDY_ONLY
            hideName && hideSchool && hideLessons && hideHomework && hideMarks -> PrivacyPreset.HIDE_ALL
            else -> null
        }

    fun isCategoryEnabled(category: PrivacyMaskCategory): Boolean = when (category) {
        PrivacyMaskCategory.NAME -> hideName
        PrivacyMaskCategory.SCHOOL -> hideSchool
        PrivacyMaskCategory.LESSONS -> hideLessons
        PrivacyMaskCategory.HOMEWORK -> hideHomework
        PrivacyMaskCategory.MARKS -> hideMarks
    }

    fun isCategoryMasked(category: PrivacyMaskCategory): Boolean =
        isEnabled && isCategoryEnabled(category)

    /**
     * Обновляет выбор категории.
     * Если пользователь включает хотя бы одну категорию при выключенном режиме,
     * режим скрытия активируется автоматически; если снимает последнюю — выключается.
     */
    fun withCategory(category: PrivacyMaskCategory, hidden: Boolean): PrivacyModeConfig {
        val updated = when (category) {
            PrivacyMaskCategory.NAME -> copy(hideName = hidden)
            PrivacyMaskCategory.SCHOOL -> copy(hideSchool = hidden)
            PrivacyMaskCategory.LESSONS -> copy(hideLessons = hidden)
            PrivacyMaskCategory.HOMEWORK -> copy(hideHomework = hidden)
            PrivacyMaskCategory.MARKS -> copy(hideMarks = hidden)
        }
        return when {
            hidden -> updated.copy(isEnabled = true)
            updated.selectedCategoryCount == 0 -> updated.copy(isEnabled = false)
            else -> updated
        }
    }

    /**
     * Включает режим скрытия; если ни одна категория не отмечена,
     * автоматически отмечает базовую приватность профиля (имя + школа).
     */
    fun withEnabled(enabled: Boolean): PrivacyModeConfig {
        if (!enabled) return copy(isEnabled = false)
        return if (selectedCategoryCount == 0) {
            copy(isEnabled = true, hideName = true, hideSchool = true)
        } else {
            copy(isEnabled = true)
        }
    }

    fun withPreset(preset: PrivacyPreset): PrivacyModeConfig = when (preset) {
        PrivacyPreset.PROFILE_ONLY -> PrivacyModeConfig(
            isEnabled = true,
            hideName = true,
            hideSchool = true,
            hideLessons = false,
            hideHomework = false,
            hideMarks = false
        )
        PrivacyPreset.STUDY_ONLY -> PrivacyModeConfig(
            isEnabled = true,
            hideName = false,
            hideSchool = false,
            hideLessons = true,
            hideHomework = true,
            hideMarks = true
        )
        PrivacyPreset.HIDE_ALL -> PrivacyModeConfig(
            isEnabled = true,
            hideName = true,
            hideSchool = true,
            hideLessons = true,
            hideHomework = true,
            hideMarks = true
        )
    }
}
