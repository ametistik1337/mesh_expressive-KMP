package ru.mesh.expressive.data.remote

import kotlin.concurrent.Volatile

enum class ProviderType {
    MESH,
    GOSUSLUGI_MY_SCHOOL
}

private fun parseSchemeAndHost(rawUrl: String): Pair<String, String>? {
    val idx = rawUrl.indexOf("://")
    if (idx <= 0) return null
    val scheme = rawUrl.substring(0, idx).lowercase()
    if (scheme != "http" && scheme != "https") return null
    val rest = rawUrl.substring(idx + 3)
    if (rest.isBlank()) return null
    val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfterLast('@')
    val host = if (hostPort.startsWith('[')) {
        hostPort.substringAfter('[').substringBefore(']')
    } else {
        hostPort.substringBefore(':')
    }
    if (host.isBlank() || host.any { it.isWhitespace() }) return null
    return scheme to host
}

/**
 * Конфигурация региона ФГИС «Моя школа» / МЭШ / Госуслуги Моя школа.
 */
data class RegionConfig(
    val rgn: Int,
    val name: String,
    val shortName: String,
    val apiSchoolUrl: String,
    val apiBaseUrl: String,
    val authBaseUrl: String = apiSchoolUrl,
    val usesMosRuOAuth: Boolean = false,
    val providerType: ProviderType = ProviderType.MESH,
    val mesSubsystem: String = "familymp",
    val isCollege: Boolean = false,
    val aliases: List<String> = emptyList(),
    val alternateRgnCodes: List<Int> = emptyList(),
    val fosSlug: String = "fgismobile",
    val aupdRoleCookie: String = "",
    val deeplinkScheme: String = "dnevnik-myschool",
    val transportStopListLabel: String? = null,
    val transportStopListUrl: String? = null
) {
    val isGosuslugiProvider: Boolean
        get() = providerType == ProviderType.GOSUSLUGI_MY_SCHOOL

    val isMoscowRegion: Boolean
        get() = rgn == RegionRegistry.REGION_MOSCOW || rgn == RegionRegistry.REGION_MOSCOW_COLLEGE

    val isRegionalFgisMesh: Boolean
        get() = providerType == ProviderType.MESH && !isMoscowRegion

    val supportsMoscowExclusiveFeatures: Boolean
        get() = isMoscowRegion && !isCollege

    val campusCardRechargeUrl: String
        get() = "https://newpay.mos.ru/services/PIP"

    val supportsCampusCardQr: Boolean
        get() = isMoscowRegion && !isCollege

    val supportsCampusCardTab: Boolean
        get() = supportsCampusCardQr

    val supportsMealsTab: Boolean
        get() = !isGosuslugiProvider

    val supportsAttendanceTab: Boolean
        get() = !isGosuslugiProvider

    val supportsClassmatesTab: Boolean
        get() = !isGosuslugiProvider && !isCollege

    val supportsCirclesTab: Boolean
        get() = !isGosuslugiProvider

    val supportsSoftSkillsTab: Boolean
        get() = !isGosuslugiProvider

    val supportsWorkbookTab: Boolean
        get() = !isGosuslugiProvider

    val supportsEventsFeedTab: Boolean
        get() = !isGosuslugiProvider

    val supportsGamificationTabs: Boolean
        get() = !isGosuslugiProvider && !isCollege

    val supportsRatingTab: Boolean
        get() = !isGosuslugiProvider && !isCollege

    val supportsCollegeTabs: Boolean
        get() = isCollege

    fun isDrawerTabSupported(tabName: String): Boolean = when (tabName) {
        "STUDENT_CARD", "GRADEBOOK" -> supportsCollegeTabs
        "MEALS" -> supportsMealsTab
        "MOSKVENOK" -> supportsCampusCardTab
        "ATTENDANCE" -> supportsAttendanceTab
        "CLASSMATES" -> supportsClassmatesTab
        "CIRCLES" -> supportsCirclesTab
        "SOFT_SKILLS" -> supportsSoftSkillsTab
        "WORKBOOK" -> supportsWorkbookTab
        "EVENTS_FEED" -> supportsEventsFeedTab
        "GIFTS", "TOURNAMENTS" -> supportsGamificationTabs
        "RATING" -> supportsRatingTab
        else -> true
    }

    /**
     * QR-вход через login.mos.ru выдаёт токен только для московского школьного
     * контура (client_id=dnevnik.mos.ru). В регионах и колледже кнопку нельзя
     * показывать: попытка всё равно закончится ошибкой.
     */
    val supportsQrLogin: Boolean
        get() = supportsMoscowExclusiveFeatures

    val ejApiPrefix: String
        get() = if (isCollege) "api/profeducation" else "api/ej"

    val eventCalendarPrefix: String
        get() = if (isCollege) "api/profeducation/eventcalendar" else "api/eventcalendar"

    val aliceHostPath: String
        get() = if (isRegionalFgisMesh) "api/voice_helper/region/v1" else "api/alice/v1"

    val apiHost: String
        get() = parseSchemeAndHost(apiSchoolUrl)?.second ?: "school.mos.ru"

    val portalHost: String
        get() = parseSchemeAndHost(apiBaseUrl)?.second ?: apiHost
}

object RegionRegistry {
    const val REGION_MOSCOW = 77
    const val REGION_MOSCOW_COLLEGE = 7701
    const val REGION_GOSUSLUGI_CHUVASHIA = 21
    const val REGION_GOSUSLUGI_KRASNODAR = 23
    const val REGION_GOSUSLUGI_RF = 99
    const val REGION_CUSTOM = 0

    val MOSCOW = RegionConfig(
        rgn = 77,
        name = "Москва (МЭШ)",
        shortName = "Москва",
        apiSchoolUrl = "https://school.mos.ru",
        apiBaseUrl = "https://dnevnik.mos.ru",
        authBaseUrl = "https://school.mos.ru",
        usesMosRuOAuth = true,
        aliases = listOf("мэш", "москва", "mos", "moscow"),
        fosSlug = "familymp",
        aupdRoleCookie = "7:1",
        deeplinkScheme = "dnevnik-mes"
    )

    val MOSCOW_COLLEGE = RegionConfig(
        rgn = REGION_MOSCOW_COLLEGE,
        name = "Москва (Колледж МЭШ)",
        shortName = "Колледж МЭШ",
        apiSchoolUrl = "https://school.mos.ru",
        apiBaseUrl = "https://school.mos.ru",
        authBaseUrl = "https://school.mos.ru",
        usesMosRuOAuth = true,
        mesSubsystem = "familypom",
        isCollege = true,
        aliases = listOf("колледж", "колледж мэш", "мой колледж", "спо", "college", "profeducation", "diary-po", "москва"),
        fosSlug = "mp_college",
        aupdRoleCookie = "59:32",
        deeplinkScheme = "diary-po"
    )

    private fun gosuslugiRegion(
        rgn: Int,
        name: String,
        shortName: String,
        aliases: List<String> = emptyList()
    ) = RegionConfig(
        rgn = rgn,
        name = "$name (Госуслуги Моя школа)",
        shortName = shortName,
        apiSchoolUrl = "https://www.gosuslugi.ru",
        apiBaseUrl = "https://lk.gosuslugi.ru",
        authBaseUrl = "https://esia.gosuslugi.ru",
        providerType = ProviderType.GOSUSLUGI_MY_SCHOOL,
        aliases = aliases + listOf("госуслуги", "моя школа", rgn.toString())
    )

    val GOSUSLUGI_CHUVASHIA = gosuslugiRegion(
        21, "Чувашская Республика", "Чувашия",
        listOf("чувашия", "чувашская", "чебоксары", "новочебоксарск", "chuvashia", "cap.ru", "net-school.cap.ru")
    )

    val GOSUSLUGI_KRASNODAR = gosuslugiRegion(
        REGION_GOSUSLUGI_KRASNODAR, "Краснодарский край", "Краснодар",
        listOf("краснодар", "краснодарский", "кубань", "сочи", "rso23", "kuban", "krasnodar")
    )

    val GOSUSLUGI_RF = RegionConfig(
        rgn = REGION_GOSUSLUGI_RF,
        name = "Госуслуги Моя школа (Вся РФ)",
        shortName = "Госуслуги",
        apiSchoolUrl = "https://www.gosuslugi.ru",
        apiBaseUrl = "https://lk.gosuslugi.ru",
        authBaseUrl = "https://esia.gosuslugi.ru",
        providerType = ProviderType.GOSUSLUGI_MY_SCHOOL,
        aliases = listOf("госуслуги", "моя школа", "епгу", "есиа", "рф", "gosuslugi", "epgu", "esia", "myschool")
    )

    private val GOSUSLUGI_OTHER_REGIONS: List<RegionConfig> = listOf(
        gosuslugiRegion(1, "Республика Адыгея", "Адыгея", listOf("адыгея", "майкоп", "01")),
        gosuslugiRegion(3, "Республика Бурятия", "Бурятия", listOf("бурятия", "улан-удэ", "03")),
        gosuslugiRegion(4, "Республика Алтай", "Алтай", listOf("горный алтай", "горно-алтайск", "04")),
        gosuslugiRegion(6, "Республика Ингушетия", "Ингушетия", listOf("ингушетия", "магас", "назрань", "06")),
        gosuslugiRegion(7, "Кабардино-Балкарская Республика", "КБР", listOf("кабардино-балкария", "нальчик", "кбр", "07")),
        gosuslugiRegion(8, "Республика Калмыкия", "Калмыкия", listOf("калмыкия", "элиста", "08")),
        gosuslugiRegion(9, "Карачаево-Черкесская Республика", "КЧР", listOf("карачаево-черкесия", "черкесск", "кчр", "09")),
        gosuslugiRegion(11, "Республика Коми", "Коми", listOf("коми", "сыктывкар", "ухта")),
        gosuslugiRegion(12, "Республика Марий Эл", "Марий Эл", listOf("марий эл", "йошкар-ола")),
        gosuslugiRegion(13, "Республика Мордовия", "Мордовия", listOf("мордовия", "саранск")),
        gosuslugiRegion(14, "Республика Саха (Якутия)", "Якутия", listOf("якутия", "саха", "якутск")),
        gosuslugiRegion(15, "Республика Северная Осетия — Алания", "Осетия", listOf("осетия", "владикавказ", "алания")),
        gosuslugiRegion(17, "Республика Тыва", "Тыва", listOf("тыва", "тува", "кызыл")),
        gosuslugiRegion(18, "Удмуртская Республика", "Удмуртия", listOf("удмуртия", "ижевск")),
        gosuslugiRegion(19, "Республика Хакасия", "Хакасия", listOf("хакасия", "абакан")),
        gosuslugiRegion(20, "Чеченская Республика", "Чечня", listOf("чечня", "грозный", "195")),
        gosuslugiRegion(22, "Алтайский край", "Алтайский край", listOf("алтайский", "барнаул", "бийск")),
        gosuslugiRegion(24, "Красноярский край", "Красноярск", listOf("красноярск", "красноярский", "норильск")),
        gosuslugiRegion(25, "Приморский край", "Приморье", listOf("приморье", "приморский", "владивосток")),
        gosuslugiRegion(26, "Ставропольский край", "Ставрополье", listOf("ставрополь", "ставропольский", "пятигорск")),
        gosuslugiRegion(27, "Хабаровский край", "Хабаровск", listOf("хабаровск", "хабаровский")),
        gosuslugiRegion(28, "Амурская область", "Амурская обл.", listOf("амурская", "благовещенск")),
        gosuslugiRegion(29, "Архангельская область", "Архангельск", listOf("архангельск", "архангельская", "северодвинск")),
        gosuslugiRegion(30, "Астраханская область", "Астрахань", listOf("астрахань", "астраханская")),
        gosuslugiRegion(31, "Белгородская область", "Белгород", listOf("белгород", "белгородская")),
        gosuslugiRegion(32, "Брянская область", "Брянск", listOf("брянск", "брянская")),
        gosuslugiRegion(33, "Владимирская область", "Владимир", listOf("владимир", "владимирская")),
        gosuslugiRegion(34, "Волгоградская область", "Волгоград", listOf("волгоград", "волгоградская")),
        gosuslugiRegion(36, "Воронежская область", "Воронеж", listOf("воронеж", "воронежская")),
        gosuslugiRegion(37, "Ивановская область", "Иваново", listOf("иваново", "ивановская")),
        gosuslugiRegion(38, "Иркутская область", "Иркутск", listOf("иркутск", "иркутская", "братск")),
        gosuslugiRegion(39, "Калининградская область", "Калининград", listOf("калининград", "калининградская")),
        gosuslugiRegion(41, "Камчатский край", "Камчатка", listOf("камчатка", "петропавловск-камчатский")),
        gosuslugiRegion(42, "Кемеровская область — Кузбасс", "Кузбасс", listOf("кемерово", "кузбасс", "новокузнецк")),
        gosuslugiRegion(43, "Кировская область", "Киров", listOf("киров", "кировская", "вятка")),
        gosuslugiRegion(44, "Костромская область", "Кострома", listOf("кострома", "костромская")),
        gosuslugiRegion(45, "Курганская область", "Курган", listOf("курган", "курганская")),
        gosuslugiRegion(46, "Курская область", "Курск", listOf("курск", "курская")),
        gosuslugiRegion(47, "Ленинградская область", "Ленобласть", listOf("ленинградская", "ленобласть", "гатчина", "выборг")),
        gosuslugiRegion(48, "Липецкая область", "Липецк", listOf("липецк", "липецкая")),
        gosuslugiRegion(49, "Магаданская область", "Магадан", listOf("магадан", "магаданская")),
        gosuslugiRegion(52, "Нижегородская область", "Нижний Новгород", listOf("нижний новгород", "нижегородская", "нн")),
        gosuslugiRegion(53, "Новгородская область", "Великий Новгород", listOf("новгородская", "великий новгород")),
        gosuslugiRegion(54, "Новосибирская область", "Новосибирск", listOf("новосибирск", "новосибирская", "нск")),
        gosuslugiRegion(55, "Омская область", "Омск", listOf("омск", "омская")),
        gosuslugiRegion(56, "Оренбургская область", "Оренбург", listOf("оренбург", "оренбургская")),
        gosuslugiRegion(57, "Орловская область", "Орёл", listOf("орел", "орёл", "орловская")),
        gosuslugiRegion(58, "Пензенская область", "Пенза", listOf("пенза", "пензенская")),
        gosuslugiRegion(59, "Пермский край", "Пермь", listOf("пермь", "пермский")),
        gosuslugiRegion(60, "Псковская область", "Псков", listOf("псков", "псковская")),
        gosuslugiRegion(61, "Ростовская область", "Ростов-на-Дону", listOf("ростов", "ростовская", "ростов-на-дону", "таганрог")),
        gosuslugiRegion(62, "Рязанская область", "Рязань", listOf("рязань", "рязанская")),
        gosuslugiRegion(63, "Самарская область", "Самара", listOf("самара", "самарская", "тольятти")),
        gosuslugiRegion(64, "Саратовская область", "Саратов", listOf("саратов", "саратовская", "энгельс")),
        gosuslugiRegion(65, "Сахалинская область", "Сахалин", listOf("сахалин", "южно-сахалинск")),
        gosuslugiRegion(66, "Свердловская область", "Екатеринбург", listOf("свердловская", "екатеринбург", "екб", "нижний тагил")),
        gosuslugiRegion(67, "Смоленская область", "Смоленск", listOf("смоленск", "смоленская")),
        gosuslugiRegion(68, "Тамбовская область", "Тамбов", listOf("тамбов", "тамбовская")),
        gosuslugiRegion(70, "Томская область", "Томск", listOf("томск", "томская")),
        gosuslugiRegion(71, "Тульская область", "Тула", listOf("тула", "тульская")),
        gosuslugiRegion(73, "Ульяновская область", "Ульяновск", listOf("ульяновск", "ульяновская")),
        gosuslugiRegion(74, "Челябинская область", "Челябинск", listOf("челябинск", "челябинская", "магнитогорск")),
        gosuslugiRegion(75, "Забайкальский край", "Забайкалье", listOf("забайкалье", "забайкальский", "чита")),
        gosuslugiRegion(76, "Ярославская область", "Ярославль", listOf("ярославль", "ярославская")),
        gosuslugiRegion(78, "Санкт-Петербург", "СПб", listOf("санкт-петербург", "спб", "питер", "петербург", "spb")),
        gosuslugiRegion(79, "Еврейская автономная область", "ЕАО", listOf("еао", "биробиджан")),
        gosuslugiRegion(82, "Республика Крым", "Крым", listOf("крым", "симферополь", "ялта")),
        gosuslugiRegion(83, "Ненецкий автономный округ", "НАО", listOf("нао", "нарьян-мар")),
        gosuslugiRegion(86, "Ханты-Мансийский автономный округ — Югра", "ХМАО", listOf("хмао", "югра", "сургут", "ханты-мансийск")),
        gosuslugiRegion(87, "Чукотский автономный округ", "Чукотка", listOf("чукотка", "анадырь")),
        gosuslugiRegion(92, "Севастополь", "Севастополь", listOf("севастополь")),
        gosuslugiRegion(93, "Донецкая Народная Республика", "ДНР", listOf("днр", "донецк")),
        gosuslugiRegion(94, "Луганская Народная Республика", "ЛНР", listOf("лнр", "луганск")),
        gosuslugiRegion(95, "Запорожская область", "Запорожье", listOf("запорожье", "запорожская", "мелитополь")),
        gosuslugiRegion(98, "Херсонская область", "Херсон", listOf("херсон", "херсонская"))
    )

    val PRESET_REGIONS: List<RegionConfig> = listOf(
        MOSCOW,
        MOSCOW_COLLEGE,
        GOSUSLUGI_KRASNODAR,
        GOSUSLUGI_CHUVASHIA,
        GOSUSLUGI_RF,
        RegionConfig(
            rgn = 50,
            name = "Московская область",
            shortName = "Подмосковье",
            apiSchoolUrl = "https://authedu.mosreg.ru",
            apiBaseUrl = "https://myschool.mosreg.ru",
            aliases = listOf("мо", "подмосковье", "мособласть", "mosreg")
        ),
        RegionConfig(
            rgn = 16,
            name = "Республика Татарстан",
            shortName = "Татарстан",
            apiSchoolUrl = "https://ms-edu.tatar.ru",
            apiBaseUrl = "https://school-edu.tatar.ru",
            aliases = listOf("татарстан", "казань", "tatar", "tatarstan")
        ),
        RegionConfig(
            rgn = 2,
            name = "Республика Башкортостан",
            shortName = "Башкортостан",
            apiSchoolUrl = "https://dnevnik.edurb.ru",
            apiBaseUrl = "https://dnevnik.edurb.ru",
            aliases = listOf("башкортостан", "башкирия", "уфа", "edurb", "02")
        ),
        RegionConfig(
            rgn = 72,
            name = "Тюменская область",
            shortName = "Тюмень",
            apiSchoolUrl = "https://myschool.72to.ru",
            apiBaseUrl = "https://education.72to.ru",
            aliases = listOf("тюмень", "тюменская", "72to"),
            transportStopListLabel = "Подробная информация доступна на сайте ОАО «ТТС»",
            transportStopListUrl = "https://www.oao-tts.ru/ttshelp/getting/index.php"
        ),
        RegionConfig(
            rgn = 40,
            name = "Калужская область",
            shortName = "Калуга",
            apiSchoolUrl = "https://education.admoblkaluga.ru",
            apiBaseUrl = "https://dnevnik.admoblkaluga.ru",
            aliases = listOf("калуга", "калужская", "admoblkaluga")
        ),
        RegionConfig(
            rgn = 5,
            name = "Республика Дагестан",
            shortName = "Дагестан",
            apiSchoolUrl = "https://myschool.05edu.ru",
            apiBaseUrl = "https://education.05edu.ru",
            aliases = listOf("дагестан", "махачкала", "05edu", "05")
        ),
        RegionConfig(
            rgn = 89,
            name = "Ямало-Ненецкий автономный округ",
            shortName = "ЯНАО",
            apiSchoolUrl = "https://school.yanao.ru",
            apiBaseUrl = "https://yanao.ru",
            aliases = listOf("янао", "ямал", "ямало-ненецкий", "салехард", "yanao", "189"),
            alternateRgnCodes = listOf(189),
            fosSlug = "fgismobile_89"
        ),
        RegionConfig(
            rgn = 35,
            name = "Вологодская область",
            shortName = "Вологда",
            apiSchoolUrl = "https://dnevnik.edu35.ru",
            apiBaseUrl = "https://dnevnik.edu35.ru",
            aliases = listOf("вологда", "вологодская", "череповец", "edu35")
        ),
        RegionConfig(
            rgn = 10,
            name = "Республика Карелия",
            shortName = "Карелия",
            apiSchoolUrl = "https://karelia.minedu.ru",
            apiBaseUrl = "https://karelia.minedu.ru",
            aliases = listOf("карелия", "петрозаводск", "karelia")
        ),
        RegionConfig(
            rgn = 51,
            name = "Мурманская область",
            shortName = "Мурманск",
            apiSchoolUrl = "https://edu.mso51.ru",
            apiBaseUrl = "https://edu.mso51.ru",
            aliases = listOf("мурманск", "мурманская", "mso51")
        ),
        RegionConfig(
            rgn = 69,
            name = "Тверская область",
            shortName = "Тверь",
            apiSchoolUrl = "https://dnevnik.tvobr.ru",
            apiBaseUrl = "https://dnevnik.tvobr.ru",
            aliases = listOf("тверь", "тверская", "tvobr")
        )
    ) + GOSUSLUGI_OTHER_REGIONS.map { cfg ->
        if (cfg.rgn == 20) cfg.copy(alternateRgnCodes = listOf(195), fosSlug = "fgismobile_95") else cfg
    }

    @Volatile
    var currentRegion: RegionConfig = MOSCOW
        private set

    private val _activeRegionFlow = kotlinx.coroutines.flow.MutableStateFlow(MOSCOW)
    val activeRegionFlow: kotlinx.coroutines.flow.StateFlow<RegionConfig> = _activeRegionFlow

    @Volatile
    var collegeRoleId: String = "32"
        private set

    @Volatile
    var collegeForceAuthToken: Boolean = false

    @Volatile
    var collegeMobileSubsystemOverride: String? = null

    @Volatile
    var collegeUseDirectFamilyMobile: Boolean = false

    fun setCollegeRoleId(roleId: String) {
        collegeRoleId = if (roleId == "2" || roleId == "1") roleId else "32"
    }

    fun findById(rgn: Int, customUrl: String? = null): RegionConfig {
        if (rgn == REGION_CUSTOM) {
            val normalized = normalizeBaseUrl(customUrl)
            if (normalized != null) {
                return RegionConfig(
                    rgn = REGION_CUSTOM,
                    name = "Другой регион",
                    shortName = parseSchemeAndHost(normalized)?.second ?: "Свой сервер",
                    apiSchoolUrl = normalized,
                    apiBaseUrl = normalized,
                    authBaseUrl = normalized,
                    usesMosRuOAuth = false
                )
            }
        }
        return PRESET_REGIONS.firstOrNull { it.rgn == rgn || rgn in it.alternateRgnCodes } ?: MOSCOW
    }

    fun setActiveRegion(rgn: Int, customUrl: String? = null): RegionConfig {
        val resolved = findById(rgn, customUrl)
        currentRegion = resolved
        _activeRegionFlow.value = resolved
        return resolved
    }

    fun normalizeBaseUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.trimEnd('/') ?: return null
        if (trimmed.isBlank()) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val (scheme, host) = parseSchemeAndHost(withScheme) ?: return null
        return "$scheme://$host"
    }

    fun rewriteUrl(url: String): String {
        val targetSchool = currentRegion.apiSchoolUrl.trimEnd('/')
        val targetBase = currentRegion.apiBaseUrl.trimEnd('/')
        return when {
            targetSchool != "https://school.mos.ru" && url.startsWith("https://school.mos.ru") ->
                targetSchool + url.removePrefix("https://school.mos.ru")
            targetSchool != "https://school.mos.ru" && url.startsWith("http://school.mos.ru") ->
                targetSchool + url.removePrefix("http://school.mos.ru")
            targetBase != "https://dnevnik.mos.ru" && url.startsWith("https://dnevnik.mos.ru") ->
                targetBase + url.removePrefix("https://dnevnik.mos.ru")
            targetBase != "https://dnevnik.mos.ru" && url.startsWith("http://dnevnik.mos.ru") ->
                targetBase + url.removePrefix("http://dnevnik.mos.ru")
            url.startsWith("/") -> "$targetSchool$url"
            else -> url
        }
    }

    fun isKnownSchoolHost(host: String): Boolean {
        val h = host.trim().lowercase()
        if (h.isEmpty()) return false
        if (h == "mos.ru" || h.endsWith(".mos.ru")) return true
        if (h == currentRegion.apiHost.lowercase() || h == currentRegion.portalHost.lowercase()) return true
        return PRESET_REGIONS.any {
            h == it.apiHost.lowercase() || h == it.portalHost.lowercase()
        }
    }

    fun searchRegions(query: String): List<RegionConfig> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return PRESET_REGIONS
        val normalizedHost = normalizeBaseUrl(trimmed)?.let { parseSchemeAndHost(it)?.second }?.lowercase()
        return PRESET_REGIONS.filter { region ->
            region.name.lowercase().contains(trimmed) ||
                region.shortName.lowercase().contains(trimmed) ||
                region.rgn.toString() == trimmed ||
                region.apiHost.lowercase().contains(trimmed) ||
                region.portalHost.lowercase().contains(trimmed) ||
                region.aliases.any { it.lowercase().contains(trimmed) } ||
                (normalizedHost != null && (
                    region.apiHost.equals(normalizedHost, ignoreCase = true) ||
                        region.portalHost.equals(normalizedHost, ignoreCase = true)
                    ))
        }
    }

    fun detectDomainFromQuery(query: String): String? {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() } || !trimmed.contains('.')) {
            return null
        }
        val normalized = normalizeBaseUrl(trimmed) ?: return null
        val host = parseSchemeAndHost(normalized)?.second ?: return null
        val parts = host.split('.')
        if (parts.size < 2 || parts.any { it.isBlank() } || parts.last().length < 2) {
            return null
        }
        return normalized
    }
}
