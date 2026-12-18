package ru.mesh.expressive.data.local

import com.russhwolf.settings.Settings
import kotlinx.serialization.encodeToString
import ru.mesh.expressive.data.model.AcademicClassRankItem
import ru.mesh.expressive.data.model.AttendanceSummary
import ru.mesh.expressive.data.model.ChildProfileSummary
import ru.mesh.expressive.data.model.ClassmateItem
import ru.mesh.expressive.data.model.CorePeriodItemDTO
import ru.mesh.expressive.data.model.CustomClubItem
import ru.mesh.expressive.data.model.EgeOgeExamDTO
import ru.mesh.expressive.data.model.FeedEventItem
import ru.mesh.expressive.data.model.GamificationProfile
import ru.mesh.expressive.data.model.GovExamItem
import ru.mesh.expressive.data.model.HomeworkItem
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.MealsBalance
import ru.mesh.expressive.data.model.PeriodScheduleItemDTO
import ru.mesh.expressive.data.model.PortfolioAchievementItem
import ru.mesh.expressive.data.model.PortfolioDiagnosticItem
import ru.mesh.expressive.data.model.ProfileRewardItem
import ru.mesh.expressive.data.model.RatingInfo
import ru.mesh.expressive.data.model.RewardItem
import ru.mesh.expressive.data.model.SoftSkillsPeriodsCache
import ru.mesh.expressive.data.model.StarLeaderItem
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.SubjectSummary
import ru.mesh.expressive.data.model.WorkItem
import ru.mesh.expressive.data.remote.AttestationResponseDTO
import ru.mesh.expressive.data.remote.RegionConfig
import ru.mesh.expressive.data.remote.RegionRegistry
import ru.mesh.expressive.data.remote.StudentCardDTO
import ru.mesh.expressive.data.remote.StudentCardQrDTO
import ru.mesh.expressive.data.remote.meshJson

class SessionManager(
    private val settings: Settings = Settings()
) {
    init {
        RegionRegistry.setActiveRegion(selectedRegionId, customRegionUrl)
        RegionRegistry.setCollegeRoleId(collegeRoleId)
        if (settings.getStringOrNull("epgu_refresh_state") == null &&
            !settings.getStringOrNull("epgu_session_id").isNullOrBlank()
        ) {
            settings.getStringOrNull("oauth_state")
                ?.takeIf { it.isNotBlank() }
                ?.let { settings.putString("epgu_refresh_state", it) }
        }
    }

    var selectedRegionId: Int
        get() = settings.getInt("selected_region_id", RegionRegistry.REGION_MOSCOW)
        set(value) {
            settings.putInt("selected_region_id", value)
            RegionRegistry.setActiveRegion(value, customRegionUrl)
        }

    var bypassVpnForNetwork: Boolean
        get() = settings.getBoolean("bypass_vpn_for_network", false)
        set(value) = settings.putBoolean("bypass_vpn_for_network", value)

    var customRegionUrl: String?
        get() = settings.getStringOrNull("custom_region_url")
        set(value) {
            if (value == null) settings.remove("custom_region_url")
            else settings.putString("custom_region_url", value)
            RegionRegistry.setActiveRegion(selectedRegionId, value)
        }

    fun getActiveRegion(): RegionConfig {
        return RegionRegistry.setActiveRegion(selectedRegionId, customRegionUrl)
    }

    var authToken: String?
        get() = settings.getStringOrNull("auth_token")
        set(value) {
            if (value == null) settings.remove("auth_token")
            else settings.putString("auth_token", value)
        }

    var authCookies: String?
        get() = settings.getStringOrNull("auth_cookies")
        set(value) {
            if (value.isNullOrBlank()) settings.remove("auth_cookies")
            else settings.putString("auth_cookies", value)
        }

    var jwtToken: String?
        get() = authToken
        set(value) { authToken = value }

    var cookieSessionLogin: Boolean
        get() = settings.getBoolean("cookie_session_login", false)
        set(value) = settings.putBoolean("cookie_session_login", value)

    private var migratedCookieSessionLoginV1: Boolean
        get() = settings.getBoolean("migrated_cookie_session_login_v1", false)
        set(value) = settings.putBoolean("migrated_cookie_session_login_v1", value)

    fun resolveCookieSessionLogin(): Boolean {
        if (migratedCookieSessionLoginV1) return cookieSessionLogin
        val jar = CookieRefresh.parseJar(authCookies)
        cookieSessionLogin = CookieJarStore.hasQrCookieSession(jar)
        migratedCookieSessionLoginV1 = true
        return cookieSessionLogin
    }

    var mosIdSession: String?
        get() = settings.getStringOrNull("mos_id_session")
        set(value) {
            if (value.isNullOrBlank()) settings.remove("mos_id_session")
            else settings.putString("mos_id_session", value)
        }

    var oauthClientId: String?
        get() = settings.getStringOrNull("oauth_client_id")
        set(value) {
            if (value == null) settings.remove("oauth_client_id")
            else settings.putString("oauth_client_id", value)
        }

    var oauthClientSecret: String?
        get() = settings.getStringOrNull("oauth_client_secret")
        set(value) {
            if (value == null) settings.remove("oauth_client_secret")
            else settings.putString("oauth_client_secret", value)
        }

    var oauthClientIdPo: String?
        get() = settings.getStringOrNull("oauth_client_id_po")
        set(value) {
            if (value == null) settings.remove("oauth_client_id_po")
            else settings.putString("oauth_client_id_po", value)
        }

    var oauthClientSecretPo: String?
        get() = settings.getStringOrNull("oauth_client_secret_po")
        set(value) {
            if (value == null) settings.remove("oauth_client_secret_po")
            else settings.putString("oauth_client_secret_po", value)
        }

    var oauthClientRegisteredAt: Long
        get() = settings.getLong("oauth_client_registered_at", 0L)
        set(value) = settings.putLong("oauth_client_registered_at", value)

    var oauthClientRegisteredAtPo: Long
        get() = settings.getLong("oauth_client_registered_at_po", 0L)
        set(value) = settings.putLong("oauth_client_registered_at_po", value)

    var oauthClientDeviceType: String?
        get() = settings.getStringOrNull("oauth_client_device_type")
        set(value) {
            if (value == null) settings.remove("oauth_client_device_type")
            else settings.putString("oauth_client_device_type", value)
        }

    var oauthClientDeviceTypePo: String?
        get() = settings.getStringOrNull("oauth_client_device_type_po")
        set(value) {
            if (value == null) settings.remove("oauth_client_device_type_po")
            else settings.putString("oauth_client_device_type_po", value)
        }

    var oauthCodeVerifier: String?
        get() = settings.getStringOrNull("oauth_code_verifier")
        set(value) {
            if (value == null) settings.remove("oauth_code_verifier")
            else settings.putString("oauth_code_verifier", value)
        }

    var oauthState: String?
        get() = settings.getStringOrNull("oauth_state")
        set(value) {
            if (value == null) settings.remove("oauth_state")
            else settings.putString("oauth_state", value)
        }

    var oauthAttemptGeneration: Long
        get() = settings.getLong("oauth_attempt_generation", 0L)
        set(value) = settings.putLong("oauth_attempt_generation", value)

    var mosAccessToken: String?
        get() = settings.getStringOrNull("mos_access_token")
        set(value) {
            if (value == null) settings.remove("mos_access_token")
            else settings.putString("mos_access_token", value)
        }

    var mosRefreshToken: String?
        get() = settings.getStringOrNull("mos_refresh_token")
        set(value) {
            if (value == null) settings.remove("mos_refresh_token")
            else settings.putString("mos_refresh_token", value)
        }

    var meshRefreshToken: String?
        get() = settings.getStringOrNull("mesh_refresh_token")
        set(value) {
            if (value == null) settings.remove("mesh_refresh_token")
            else settings.putString("mesh_refresh_token", value)
        }

    var epguUserId: String?
        get() = settings.getStringOrNull("epgu_user_id")
        set(value) {
            if (value == null) settings.remove("epgu_user_id")
            else settings.putString("epgu_user_id", value)
        }

    var epguSessionId: String?
        get() = settings.getStringOrNull("epgu_session_id")
        set(value) {
            if (value == null) settings.remove("epgu_session_id")
            else settings.putString("epgu_session_id", value)
        }

    var epguAccessToken: String?
        get() = settings.getStringOrNull("epgu_access_token")
        set(value) {
            if (value == null) settings.remove("epgu_access_token")
            else settings.putString("epgu_access_token", value)
        }

    var epguRefreshToken: String?
        get() = settings.getStringOrNull("epgu_refresh_token")
        set(value) {
            if (value == null) settings.remove("epgu_refresh_token")
            else settings.putString("epgu_refresh_token", value)
        }

    var epguEntToken: String?
        get() = settings.getStringOrNull("epgu_ent_token")
        set(value) {
            if (value == null) settings.remove("epgu_ent_token")
            else settings.putString("epgu_ent_token", value)
        }

    var epguDeviceId: String?
        get() = settings.getStringOrNull("epgu_device_id")
        set(value) {
            if (value == null) settings.remove("epgu_device_id")
            else settings.putString("epgu_device_id", value)
        }

    var epguStudentId: String?
        get() = settings.getStringOrNull("epgu_student_id")
        set(value) {
            if (value == null) settings.remove("epgu_student_id")
            else settings.putString("epgu_student_id", value)
        }

    var epguRefreshState: String?
        get() = settings.getStringOrNull("epgu_refresh_state")
        set(value) {
            if (value == null) settings.remove("epgu_refresh_state")
            else settings.putString("epgu_refresh_state", value)
        }

    var epguTimeMarker: String?
        get() = settings.getStringOrNull("epgu_time_marker")
        set(value) {
            if (value == null) settings.remove("epgu_time_marker")
            else settings.putString("epgu_time_marker", value)
        }

    var epguClientSecret: String?
        get() = settings.getStringOrNull("epgu_client_secret")
        set(value) {
            if (value == null) settings.remove("epgu_client_secret")
            else settings.putString("epgu_client_secret", value)
        }

    var epguRole: String?
        get() = settings.getStringOrNull("epgu_role")
        set(value) {
            if (value == null) settings.remove("epgu_role")
            else settings.putString("epgu_role", value)
        }

    var epguMdmId: String?
        get() = settings.getStringOrNull("epgu_mdm_id")
        set(value) {
            if (value == null) settings.remove("epgu_mdm_id")
            else settings.putString("epgu_mdm_id", value)
        }

    var epguIsCollege: Boolean
        get() = settings.getBoolean("epgu_is_college", false)
        set(value) = settings.putBoolean("epgu_is_college", value)

    var personId: Long
        get() = settings.getLong("person_id", 0L)
        set(value) = settings.putLong("person_id", value)

    var profileId: String
        get() = settings.getString("profile_id", "")
        set(value) = settings.putString("profile_id", value)

    var studentId: Long
        get() = settings.getLong("student_id", 0L)
        set(value) = settings.putLong("student_id", value)

    var classUid: String
        get() = settings.getString("class_uid", "")
        set(value) = settings.putString("class_uid", value)

    var classUnitId: Long
        get() = settings.getLong("class_unit_id", 0L)
        set(value) = settings.putLong("class_unit_id", value)

    var collegeRoleId: String
        get() = settings.getString("college_role_id", "32")
        set(value) {
            val normalized = if (value == "2" || value == "1") value else "32"
            settings.putString("college_role_id", normalized)
            RegionRegistry.setCollegeRoleId(normalized)
        }

    var oauthClientScopeIsCollege: Boolean
        get() = settings.getBoolean("oauth_client_is_college", getActiveRegion().isCollege)
        set(value) = settings.putBoolean("oauth_client_is_college", value)

    var selectedChildId: String?
        get() = settings.getStringOrNull("selected_child_id")
        set(value) {
            if (value == null) settings.remove("selected_child_id")
            else settings.putString("selected_child_id", value)
        }

    var isParentAccount: Boolean
        get() = settings.getBoolean("is_parent_account", false)
        set(value) = settings.putBoolean("is_parent_account", value)

    var cachedChildrenList: List<ChildProfileSummary>?
        get() = getJson("cached_children_list")
        set(value) = saveJson("cached_children_list", value)

    fun clearSessionIdentity(clearProfileId: Boolean = true) {
        if (clearProfileId) settings.remove("profile_id")
        settings.remove("person_id")
        settings.remove("student_id")
        settings.remove("class_uid")
        settings.remove("class_unit_id")
        settings.remove("college_role_id")
        settings.remove("mos_id_session")
        settings.remove("selected_child_id")
        settings.remove("is_parent_account")
        settings.remove("cached_children_list")
        settings.remove("epgu_student_id")
        settings.remove("epgu_mdm_id")
        settings.remove("epgu_role")
        settings.remove("epgu_is_college")
        RegionRegistry.setCollegeRoleId("32")
    }

    val isLoggedIn: Boolean
        get() = if (getActiveRegion().isGosuslugiProvider) {
            !epguSessionId.isNullOrBlank() && !epguAccessToken.isNullOrBlank()
        } else {
            !authToken.isNullOrBlank()
        }

    var infiniteStarsOverride: Boolean
        get() = settings.getBoolean("infinite_stars_override", false)
        set(value) = settings.putBoolean("infinite_stars_override", value)

    var isMonetEnabled: Boolean
        get() = settings.getBoolean("is_monet_enabled", true)
        set(value) = settings.putBoolean("is_monet_enabled", value)

    var isCompactSchedule: Boolean
        get() = settings.getBoolean("is_compact_schedule", false)
        set(value) = settings.putBoolean("is_compact_schedule", value)

    var hideExtraActivities: Boolean
        get() = settings.getBoolean("hide_extra_activities", false)
        set(value) = settings.putBoolean("hide_extra_activities", value)

    var showWeightedGpa: Boolean
        get() = settings.getBoolean("show_weighted_gpa", true)
        set(value) = settings.putBoolean("show_weighted_gpa", value)

    var hideCompletedQuests: Boolean
        get() = settings.getBoolean("hide_completed_quests", false)
        set(value) = settings.putBoolean("hide_completed_quests", value)

    var enableSpringPhysics: Boolean
        get() = settings.getBoolean("enable_spring_physics", true)
        set(value) = settings.putBoolean("enable_spring_physics", value)

    var hideEmptyScheduleDays: Boolean
        get() = settings.getBoolean("hide_empty_schedule_days", false)
        set(value) = settings.putBoolean("hide_empty_schedule_days", value)

    var gpaTargetScore: Float
        get() = settings.getFloat("gpa_target_score", 4.60f)
        set(value) = settings.putFloat("gpa_target_score", value)

    var fiveColorThreshold: Float
        get() = settings.getFloat("five_color_threshold", 4.50f).coerceIn(4.00f, 5.00f)
        set(value) = settings.putFloat("five_color_threshold", value.coerceIn(4.00f, 5.00f))

    var serverRoundingLimit3: Float
        get() = settings.getFloat("server_rounding_limit_3", 2.60f)
        set(value) = settings.putFloat("server_rounding_limit_3", value)

    var serverRoundingLimit4: Float
        get() = settings.getFloat("server_rounding_limit_4", 3.60f)
        set(value) = settings.putFloat("server_rounding_limit_4", value)

    var serverRoundingLimit5: Float
        get() = settings.getFloat("server_rounding_limit_5", 4.60f)
        set(value) = settings.putFloat("server_rounding_limit_5", value)

    var hasServerRoundingLimits: Boolean
        get() = settings.getBoolean("has_server_rounding_limits", false)
        set(value) = settings.putBoolean("has_server_rounding_limits", value)

    var isManualRoundingOverride: Boolean
        get() = settings.getBoolean("is_manual_rounding_override", false)
        set(value) = settings.putBoolean("is_manual_rounding_override", value)

    var manualRoundingLimit3: Float
        get() = settings.getFloat("manual_rounding_limit_3", 2.60f)
        set(value) = settings.putFloat("manual_rounding_limit_3", value)

    var manualRoundingLimit4: Float
        get() = settings.getFloat("manual_rounding_limit_4", 3.60f)
        set(value) = settings.putFloat("manual_rounding_limit_4", value)

    var manualRoundingLimit5: Float
        get() = settings.getFloat("manual_rounding_limit_5", 4.60f)
        set(value) = settings.putFloat("manual_rounding_limit_5", value)

    var autoRefreshIntervalMinutes: Int
        get() = settings.getInt("auto_refresh_interval_minutes", 15)
        set(value) = settings.putInt("auto_refresh_interval_minutes", value)

    var isOnboardingCompleted: Boolean
        get() = settings.getBoolean("is_onboarding_completed", false)
        set(value) = settings.putBoolean("is_onboarding_completed", value)

    var isAutoUpdatesAndCounterEnabled: Boolean
        get() = settings.getBoolean("is_auto_updates_counter_enabled", true)
        set(value) = settings.putBoolean("is_auto_updates_counter_enabled", value)

    var dismissedUpdateVersion: String
        get() = settings.getString("dismissed_update_version", "")
        set(value) = settings.putString("dismissed_update_version", value)

    var marksViewMode: String
        get() = settings.getString("marks_view_mode", "BY_SUBJECT")
        set(value) = settings.putString("marks_view_mode", value)

    var startTab: String
        get() = settings.getString("start_tab", "DASHBOARD")
        set(value) = settings.putString("start_tab", value)

    var homeworkTabsOrder: List<String>
        get() {
            val raw = settings.getString("homework_tabs_order", "")
            val parsed = raw.split("|").map { it.trim() }.filter { it in DEFAULT_HOMEWORK_TABS }.distinct()
            val missing = DEFAULT_HOMEWORK_TABS.filterNot { it in parsed }
            return if (parsed.isEmpty()) DEFAULT_HOMEWORK_TABS else parsed + missing
        }
        set(value) {
            val cleaned = value.filter { it in DEFAULT_HOMEWORK_TABS }.distinct()
            val missing = DEFAULT_HOMEWORK_TABS.filterNot { it in cleaned }
            settings.putString("homework_tabs_order", (cleaned + missing).joinToString("|"))
        }

    var homeworkDefaultTab: String
        get() {
            val saved = settings.getString("homework_default_tab", "На завтра")
            return if (saved in DEFAULT_HOMEWORK_TABS) saved else "На завтра"
        }
        set(value) {
            val normalized = if (value in DEFAULT_HOMEWORK_TABS) value else "На завтра"
            settings.putString("homework_default_tab", normalized)
        }

    var customDisplayName: String
        get() = settings.getString("custom_display_name", "")
        set(value) = settings.putString("custom_display_name", value.trim())

    var hapticFeedbackEnabled: Boolean
        get() = settings.getBoolean("haptic_feedback_enabled", true)
        set(value) = settings.putBoolean("haptic_feedback_enabled", value)

    var hideCompletedHomework: Boolean
        get() = settings.getBoolean("hide_completed_homework", false)
        set(value) = settings.putBoolean("hide_completed_homework", value)

    var privacyModeConfig: ru.mesh.expressive.data.model.PrivacyModeConfig
        get() = ru.mesh.expressive.data.model.PrivacyModeConfig(
            isEnabled = settings.getBoolean("privacy_mode_enabled", false),
            hideName = settings.getBoolean("privacy_hide_name", true),
            hideSchool = settings.getBoolean("privacy_hide_school", true),
            hideLessons = settings.getBoolean("privacy_hide_lessons", false),
            hideHomework = settings.getBoolean("privacy_hide_homework", false),
            hideMarks = settings.getBoolean("privacy_hide_marks", false)
        )
        set(value) {
            settings.putBoolean("privacy_mode_enabled", value.isEnabled)
            settings.putBoolean("privacy_hide_name", value.hideName)
            settings.putBoolean("privacy_hide_school", value.hideSchool)
            settings.putBoolean("privacy_hide_lessons", value.hideLessons)
            settings.putBoolean("privacy_hide_homework", value.hideHomework)
            settings.putBoolean("privacy_hide_marks", value.hideMarks)
        }

    var themeMode: String
        get() = settings.getString("theme_mode", "SYSTEM")
        set(value) = settings.putString("theme_mode", value)

    var visualStyle: String
        get() = settings.getString("visual_style", "CLASSIC")
        set(value) = settings.putString("visual_style", value)

    var isAmoledDark: Boolean
        get() = settings.getBoolean("is_amoled_dark", false)
        set(value) = settings.putBoolean("is_amoled_dark", value)

    var appFontId: String
        get() = settings.getString("app_font_id", "SYSTEM")
        set(value) = settings.putString("app_font_id", value)

    var appFontScale: Float
        get() = settings.getFloat("app_font_scale", 1.0f).coerceIn(0.8f, 1.3f)
        set(value) = settings.putFloat("app_font_scale", value.coerceIn(0.8f, 1.3f))

    var appFontWeightDelta: Int
        get() = settings.getInt("app_font_weight_delta", 0).coerceIn(-100, 200)
        set(value) = settings.putInt("app_font_weight_delta", value.coerceIn(-100, 200))

    var sfProHeadingsEnabled: Boolean
        get() = settings.getBoolean("sf_pro_headings_enabled", false)
        set(value) = settings.putBoolean("sf_pro_headings_enabled", value)

    var widgetFontId: String
        get() = settings.getString("widget_font_id", "SYSTEM")
        set(value) = settings.putString("widget_font_id", value)

    var widgetFontScale: Float
        get() = settings.getFloat("widget_font_scale", 1.0f).coerceIn(0.8f, 1.3f)
        set(value) = settings.putFloat("widget_font_scale", value.coerceIn(0.8f, 1.3f))

    var widgetFontWeightDelta: Int
        get() = settings.getInt("widget_font_weight_delta", 0).coerceIn(-100, 200)
        set(value) = settings.putInt("widget_font_weight_delta", value.coerceIn(-100, 200))

    var carouselWidgetIndex: Int
        get() = settings.getInt("carousel_widget_index", 0)
        set(value) = settings.putInt("carousel_widget_index", value)

    var carouselWidgetDirection: Int
        get() = settings.getInt("carousel_widget_direction", 1)
        set(value) = settings.putInt("carousel_widget_direction", value)

    var widgetWavyProgress: Boolean
        get() = settings.getBoolean("widget_wavy_progress", true)
        set(value) = settings.putBoolean("widget_wavy_progress", value)

    var widgetLiveProgressBg: Boolean
        get() = settings.getBoolean("widget_live_progress_bg", true)
        set(value) = settings.putBoolean("widget_live_progress_bg", value)

    var widgetShowRoom: Boolean
        get() = settings.getBoolean("widget_show_room", true)
        set(value) = settings.putBoolean("widget_show_room", value)

    var showScheduleRoom: Boolean
        get() = settings.getBoolean("show_schedule_room", true)
        set(value) = settings.putBoolean("show_schedule_room", value)

    var showScheduleReplacement: Boolean
        get() = settings.getBoolean("show_schedule_replacement", true)
        set(value) = settings.putBoolean("show_schedule_replacement", value)

    var showCollegeIcons: Boolean
        get() = settings.getBoolean("show_college_icons", true)
        set(value) = settings.putBoolean("show_college_icons", value)

    var mergeCollegePairs: Boolean
        get() = settings.getBoolean("merge_college_pairs", true)
        set(value) = settings.putBoolean("merge_college_pairs", value)

    var showScheduleTeacher: Boolean
        get() = settings.getBoolean("show_schedule_teacher", true)
        set(value) = settings.putBoolean("show_schedule_teacher", value)

    var widgetHideBalance: Boolean
        get() = settings.getBoolean("widget_hide_balance", false)
        set(value) = settings.putBoolean("widget_hide_balance", value)

    var widgetAutoTomorrow: Boolean
        get() = settings.getBoolean("widget_auto_tomorrow", true)
        set(value) = settings.putBoolean("widget_auto_tomorrow", value)

    var widgetUseAppTheme: Boolean
        get() = settings.getBoolean("widget_use_app_theme", true)
        set(value) = settings.putBoolean("widget_use_app_theme", value)

    var widgetTickIntervalSec: Int
        get() = settings.getInt("widget_tick_interval_sec", 60)
        set(value) = settings.putInt("widget_tick_interval_sec", value)

    var widgetAlphaPercent: Int
        get() = settings.getInt("widget_alpha_percent", 100)
        set(value) = settings.putInt("widget_alpha_percent", value)

    var dockStyle: String
        get() = settings.getString("dock_style", "CONNECTED")
        set(value) = settings.putString("dock_style", value)

    var dockRightAction: String
        get() = settings.getString("dock_right_action", "SETTINGS")
        set(value) = settings.putString("dock_right_action", value)

    var searchPlacement: String
        get() = settings.getString("search_placement", "HEADER_LEFT")
        set(value) = settings.putString("search_placement", value)

    var eventsFeedPlacement: String
        get() = settings.getString("events_feed_placement", "HEADER_PROFILE_LEFT")
        set(value) = settings.putString("events_feed_placement", value)

    var accentPresetId: String
        get() {
            val saved = settings.getStringOrNull("accent_preset_id")
            if (!saved.isNullOrBlank()) return saved
            return "MONET"
        }
        set(value) = settings.putString("accent_preset_id", value)

    var customAccentArgb: Int
        get() = settings.getInt("custom_accent_argb", 0xFF6750A4.toInt())
        set(value) = settings.putInt("custom_accent_argb", value)

    var wallpaperAccentArgb: Int
        get() = settings.getInt("wallpaper_accent_argb", 0xFF6750A4.toInt())
        set(value) = settings.putInt("wallpaper_accent_argb", value)

    var wallpaperPath: String?
        get() = settings.getStringOrNull("wallpaper_path")
        set(value) {
            if (value == null) settings.remove("wallpaper_path")
            else settings.putString("wallpaper_path", value)
        }

    var wallpaperDim: Float
        get() = settings.getFloat("wallpaper_dim", 0.35f)
        set(value) = settings.putFloat("wallpaper_dim", value)

    var wallpaperBlur: Float
        get() = settings.getFloat("wallpaper_blur", 0f)
        set(value) = settings.putFloat("wallpaper_blur", value)

    var isTranslucentCards: Boolean
        get() = settings.getBoolean("is_translucent_cards", false)
        set(value) = settings.putBoolean("is_translucent_cards", value)

    var cardOpacity: Float
        get() = settings.getFloat("card_opacity", 0.75f)
        set(value) = settings.putFloat("card_opacity", value)

    var dockOpacity: Float
        get() = settings.getFloat("dock_opacity", 1f)
        set(value) = settings.putFloat("dock_opacity", value)

    var dockTabsOrder: String
        get() = settings.getString("dock_tabs_order", "DASHBOARD,SCHEDULE,HOMEWORK,MARKS")
        set(value) = settings.putString("dock_tabs_order", value)

    var dashboardBlocksOrder: String?
        get() = settings.getStringOrNull("dashboard_blocks_order")
        set(value) {
            if (value == null) settings.remove("dashboard_blocks_order")
            else settings.putString("dashboard_blocks_order", value)
        }

    var drawerVisibleTabs: String
        get() = settings.getString(
            "drawer_visible_tabs",
            "MEALS,MOSKVENOK,ATTENDANCE,CLASSMATES,CIRCLES,SOFT_SKILLS,WORKBOOK,PORTFOLIO,GIFTS,RATING,SETTINGS"
        )
        set(value) = settings.putString("drawer_visible_tabs", value)

    var menuStyle: String
        get() = settings.getString("menu_style", "NEW")
        set(value) = settings.putString("menu_style", value)

    var migratedSoftSkillsDrawerV1: Boolean
        get() = settings.getBoolean("migrated_soft_skills_drawer_v1", false)
        set(value) = settings.putBoolean("migrated_soft_skills_drawer_v1", value)

    var migratedCollegeDrawerV1: Boolean
        get() = settings.getBoolean("migrated_college_drawer_v1", false)
        set(value) = settings.putBoolean("migrated_college_drawer_v1", value)

    var migratedCirclesDrawerV1: Boolean
        get() = settings.getBoolean("migrated_circles_drawer_v1", false)
        set(value) = settings.putBoolean("migrated_circles_drawer_v1", value)

    var migratedMoskvenokDrawerV1: Boolean
        get() = settings.getBoolean("migrated_moskvenok_drawer_v1", false)
        set(value) = settings.putBoolean("migrated_moskvenok_drawer_v1", value)

    var migratedWorkbookDrawerV1: Boolean
        get() = settings.getBoolean("migrated_workbook_drawer_v1", false)
        set(value) = settings.putBoolean("migrated_workbook_drawer_v1", value)

    var studyPeriodMode: String
        get() = settings.getString("study_period_mode", "AUTO")
        set(value) = settings.putString("study_period_mode", value)

    var isSnowEnabled: Boolean
        get() = settings.getBoolean("is_snow_enabled", false)
        set(value) = settings.putBoolean("is_snow_enabled", value)

    var snowMode: String
        get() = settings.getString("snow_mode", "HEADER")
        set(value) = settings.putString("snow_mode", value)

    var snowOverCards: Boolean
        get() = settings.getBoolean("snow_over_cards", false)
        set(value) = settings.putBoolean("snow_over_cards", value)

    var snowShape: String
        get() = settings.getString("snow_shape", "CIRCLE")
        set(value) = settings.putString("snow_shape", value)

    var snowCustomCount: Int
        get() = settings.getInt("snow_custom_count", 60)
        set(value) = settings.putInt("snow_custom_count", value)

    var snowCustomSpeed: Float
        get() = settings.getFloat("snow_custom_speed", 65f)
        set(value) = settings.putFloat("snow_custom_speed", value)

    var snowCustomWind: Float
        get() = settings.getFloat("snow_custom_wind", 25f)
        set(value) = settings.putFloat("snow_custom_wind", value)

    var snowCustomSize: Float
        get() = settings.getFloat("snow_custom_size", 1.0f)
        set(value) = settings.putFloat("snow_custom_size", value)

    // ======================== Cache Storage ========================

    private inline fun <reified T> saveJson(key: String, value: T?) {
        if (value == null) {
            settings.remove(key)
        } else {
            try {
                val encoded = meshJson.encodeToString(value)
                settings.putString(key, encoded)
            } catch (_: Exception) {}
        }
    }

    private inline fun <reified T> getJson(key: String): T? {
        val raw = settings.getStringOrNull(key) ?: return null
        return try {
            meshJson.decodeFromString<T>(raw)
        } catch (_: Exception) {
            null
        }
    }

    var cachedProfile: StudentProfile?
        get() = getJson("cached_profile")
        set(value) = saveJson("cached_profile", value)

    var cachedScheduleToday: List<LessonScheduleItem>?
        get() = getJson("cached_schedule_today")
        set(value) = saveJson("cached_schedule_today", value)

    var cachedScheduleTomorrow: List<LessonScheduleItem>?
        get() = getJson("cached_schedule_tomorrow")
        set(value) = saveJson("cached_schedule_tomorrow", value)

    var cachedWeekSchedule: Map<String, List<LessonScheduleItem>>?
        get() = getJson("cached_week_schedule")
        set(value) = saveJson("cached_week_schedule", value)

    var cachedHomeworkList: List<HomeworkItem>?
        get() = getJson("cached_homework_list")
        set(value) = saveJson("cached_homework_list", value)

    var cachedSubjectSummaries: List<SubjectSummary>?
        get() = getJson("cached_subject_summaries")
        set(value) = saveJson("cached_subject_summaries", value)

    var cachedGamificationProfile: GamificationProfile?
        get() = getJson("cached_gamification_profile")
        set(value) = saveJson("cached_gamification_profile", value)

    var cachedStarLeaders: List<StarLeaderItem>?
        get() = getJson("cached_star_leaders")
        set(value) = saveJson("cached_star_leaders", value)

    var cachedClassmates: List<ClassmateItem>?
        get() = getJson("cached_classmates")
        set(value) = saveJson("cached_classmates", value)

    var cachedWorks: List<WorkItem>?
        get() = getJson("cached_works")
        set(value) = saveJson("cached_works", value)

    var cachedRewards: List<RewardItem>?
        get() = getJson("cached_rewards")
        set(value) = saveJson("cached_rewards", value)

    var cachedProfileRewards: List<ProfileRewardItem>?
        get() = getJson("cached_profile_rewards")
        set(value) = saveJson("cached_profile_rewards", value)

    var cachedMealsBalance: MealsBalance?
        get() = getJson("cached_meals_balance")
        set(value) = saveJson("cached_meals_balance", value)

    var cachedRatingInfo: RatingInfo?
        get() = getJson("cached_rating_info")
        set(value) = saveJson("cached_rating_info", value)

    var cachedAcademicClassRanks: List<AcademicClassRankItem>?
        get() = getJson("cached_academic_ranks")
        set(value) = saveJson("cached_academic_ranks", value)

    var cachedAttendance: AttendanceSummary?
        get() = getJson("cached_attendance")
        set(value) = saveJson("cached_attendance", value)

    var cachedPeriodsSchedules: List<PeriodScheduleItemDTO>?
        get() = getJson("cached_periods_schedules")
        set(value) = saveJson("cached_periods_schedules", value)

    var cachedSoftSkillsPeriods: SoftSkillsPeriodsCache?
        get() = getJson("cached_soft_skills_periods")
        set(value) = saveJson("cached_soft_skills_periods", value)

    var cachedCorePeriods: List<CorePeriodItemDTO>?
        get() = getJson("cached_core_periods")
        set(value) = saveJson("cached_core_periods", value)

    var cachedPortfolioAchievements: List<PortfolioAchievementItem>?
        get() = getJson("cached_portfolio_achievements")
        set(value) = saveJson("cached_portfolio_achievements", value)

    var cachedPortfolioDiagnostics: List<PortfolioDiagnosticItem>?
        get() = getJson("cached_portfolio_diagnostics")
        set(value) = saveJson("cached_portfolio_diagnostics", value)

    var cachedGovExams: List<GovExamItem>?
        get() = getJson("cached_gov_exams")
        set(value) = saveJson("cached_gov_exams", value)

    var cachedEgeOgeExams: List<EgeOgeExamDTO>?
        get() = getJson("cached_ege_oge_exams")
        set(value) = saveJson("cached_ege_oge_exams", value)

    var cachedCollegeStudentCard: StudentCardDTO?
        get() = getJson("cached_college_student_card")
        set(value) = saveJson("cached_college_student_card", value)

    var cachedCollegeStudentCardQr: StudentCardQrDTO?
        get() = getJson("cached_college_student_card_qr")
        set(value) = saveJson("cached_college_student_card_qr", value)

    var cachedCollegeAttestations: Map<String, AttestationResponseDTO>?
        get() = getJson("cached_college_attestations")
        set(value) = saveJson("cached_college_attestations", value)

    var cachedEventsFeed: List<FeedEventItem>?
        get() = getJson("cached_events_feed")
        set(value) = saveJson("cached_events_feed", value)

    // --- Настройки уведомлений об оценках ---
    var marksNotifyEnabled: Boolean
        get() = settings.getBoolean("marks_notify_enabled", false)
        set(value) = settings.putBoolean("marks_notify_enabled", value)

    var marksNotifyNew: Boolean
        get() = settings.getBoolean("marks_notify_new", true)
        set(value) = settings.putBoolean("marks_notify_new", value)

    var marksNotifyChanged: Boolean
        get() = settings.getBoolean("marks_notify_changed", true)
        set(value) = settings.putBoolean("marks_notify_changed", value)

    var marksNotifyPoint: Boolean
        get() = settings.getBoolean("marks_notify_point", true)
        set(value) = settings.putBoolean("marks_notify_point", value)

    var marksNotifyPointExpiring: Boolean
        get() = settings.getBoolean("marks_notify_point_expiring", true)
        set(value) = settings.putBoolean("marks_notify_point_expiring", value)

    var marksNotifyFinal: Boolean
        get() = settings.getBoolean("marks_notify_final", true)
        set(value) = settings.putBoolean("marks_notify_final", value)

    var marksNotifyBirthdays: Boolean
        get() = settings.getBoolean("marks_notify_birthdays", true)
        set(value) = settings.putBoolean("marks_notify_birthdays", value)

    var marksNotifyValues: Set<Int>
        get() {
            val raw = settings.getString("marks_notify_values", "2,3,4,5")
            return raw.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        }
        set(value) {
            settings.putString("marks_notify_values", value.sorted().joinToString(","))
        }

    var marksNotifyShowDetails: Boolean
        get() = settings.getBoolean("marks_notify_show_details", true)
        set(value) = settings.putBoolean("marks_notify_show_details", value)

    var marksNotifyShowGpaDelta: Boolean
        get() = settings.getBoolean("marks_notify_show_gpa_delta", true)
        set(value) = settings.putBoolean("marks_notify_show_gpa_delta", value)

    var marksNotifyQuietHours: Boolean
        get() = settings.getBoolean("marks_notify_quiet_hours", true)
        set(value) = settings.putBoolean("marks_notify_quiet_hours", value)

    var marksNotifyIntervalMin: Int
        get() = settings.getInt("marks_notify_interval_min", 2)
        set(value) = settings.putInt("marks_notify_interval_min", value)

    var dashboardGpaScope: String
        get() = settings.getString("dashboard_gpa_scope", "PERIOD")
        set(value) = settings.putString("dashboard_gpa_scope", value)

    var marksNotifySeenIds: Set<String>
        get() {
            val ordered = settings.getStringOrNull("marks_notify_seen_ids_ordered")
            if (!ordered.isNullOrBlank()) {
                return ordered.split('\n').filter { it.isNotBlank() }.toCollection(LinkedHashSet())
            }
            return getJson<List<String>>("marks_notify_seen_ids")?.toCollection(LinkedHashSet()) ?: linkedSetOf()
        }
        set(value) {
            val trimmed = value.filter { it.isNotBlank() }.takeLast(3000)
            settings.putString("marks_notify_seen_ids_ordered", trimmed.joinToString("\n"))
        }

    var marksNotifyBaselineInitialized: Boolean
        get() = settings.getBoolean("marks_notify_baseline_init", false)
        set(value) = settings.putBoolean("marks_notify_baseline_init", value)

    var marksNotifyLastExpiringDate: String?
        get() = settings.getStringOrNull("marks_notify_last_expiring_date")
        set(value) {
            if (value == null) settings.remove("marks_notify_last_expiring_date")
            else settings.putString("marks_notify_last_expiring_date", value)
        }

    var marksNotifyLastBirthdayDate: String?
        get() = settings.getStringOrNull("marks_notify_last_birthday_date")
        set(value) {
            if (value == null) settings.remove("marks_notify_last_birthday_date")
            else settings.putString("marks_notify_last_birthday_date", value)
        }

    var eventsFeedSeenIds: Set<String>
        get() {
            val ordered = settings.getStringOrNull("events_feed_seen_ids_ordered")
            if (!ordered.isNullOrBlank()) {
                return ordered.split('\n').filter { it.isNotBlank() }.toCollection(LinkedHashSet())
            }
            return linkedSetOf()
        }
        set(value) {
            val trimmed = value.filter { it.isNotBlank() }.takeLast(500)
            settings.putString("events_feed_seen_ids_ordered", trimmed.joinToString("\n"))
        }

    var customClubs: List<CustomClubItem>
        get() = getJson("custom_clubs_json") ?: emptyList()
        set(value) = saveJson("custom_clubs_json", value)

    var aiEndpointsJson: String?
        get() = settings.getStringOrNull("ai_endpoints_json")
        set(value) {
            if (value.isNullOrBlank()) settings.remove("ai_endpoints_json")
            else settings.putString("ai_endpoints_json", value)
        }

    fun getCdzRaw(key: String): String? = settings.getStringOrNull(key)

    fun putCdzRaw(key: String, value: String) {
        settings.putString(key, value)
    }

    fun logout() {
        listOf(
            "auth_token", "auth_cookies", "cookie_session_login", "profile_id", "person_id", "student_id", "class_uid",
            "class_unit_id", "college_role_id", "mos_access_token", "mos_refresh_token",
            "mesh_refresh_token", "mos_id_session", "oauth_client_is_college", "oauth_code_verifier",
            "oauth_state", "epgu_user_id", "epgu_session_id", "epgu_access_token",
            "epgu_refresh_token", "epgu_ent_token", "epgu_device_id", "epgu_student_id",
            "epgu_time_marker", "epgu_refresh_state", "epgu_client_secret", "epgu_role", "epgu_mdm_id",
            "epgu_is_college", "selected_child_id", "is_parent_account", "cached_children_list"
        ).forEach { settings.remove(it) }
        RegionRegistry.setCollegeRoleId("32")
        clearCache()
    }

    fun clearCache() {
        listOf(
            "cached_profile", "cached_schedule_today", "cached_schedule_tomorrow",
            "cached_week_schedule", "cached_homework_list", "cached_subject_summaries",
            "cached_gamification_profile", "cached_star_leaders", "cached_classmates",
            "cached_works", "cached_rewards", "cached_profile_rewards",
            "cached_meals_balance", "cached_rating_info", "cached_academic_ranks",
            "cached_attendance", "cached_periods_schedules", "cached_core_periods",
            "cached_portfolio_achievements", "cached_portfolio_diagnostics",
            "cached_gov_exams", "cached_ege_oge_exams", "cached_college_student_card",
            "cached_college_student_card_qr", "cached_events_feed", "events_feed_seen_ids_ordered",
            "cached_college_attestations", "marks_notify_seen_ids", "marks_notify_seen_ids_ordered",
            "marks_notify_baseline_init", "marks_notify_last_expiring_date",
            "marks_notify_last_birthday_date", "has_server_rounding_limits",
            "server_rounding_limit_3", "server_rounding_limit_4", "server_rounding_limit_5"
        ).forEach { settings.remove(it) }
    }

    fun clear() {
        settings.clear()
    }

    companion object {
        val DEFAULT_HOMEWORK_TABS = listOf("На сегодня", "На завтра", "Все", "Прошлые", "Активные", "с ЦДЗ")
    }
}
