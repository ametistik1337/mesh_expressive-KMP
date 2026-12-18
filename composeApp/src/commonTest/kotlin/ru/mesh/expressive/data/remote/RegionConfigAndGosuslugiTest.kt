package ru.mesh.expressive.data.remote

import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RegionConfigAndGosuslugiTest {

    @AfterTest
    fun resetRegion() {
        RegionRegistry.setActiveRegion(RegionRegistry.REGION_MOSCOW)
        RegionRegistry.setCollegeRoleId("32")
    }

    @Test
    fun fgisRegionsMatchDomainsAndAlternateCodes() {
        val kaluga = RegionRegistry.findById(40)
        assertEquals("https://education.admoblkaluga.ru", kaluga.apiSchoolUrl)
        assertEquals("https://dnevnik.admoblkaluga.ru", kaluga.apiBaseUrl)
        assertEquals("", kaluga.aupdRoleCookie)
        assertEquals("fgismobile", kaluga.fosSlug)
        assertTrue(kaluga.isRegionalFgisMesh)
        assertFalse(kaluga.supportsMoscowExclusiveFeatures)

        val mo = RegionRegistry.findById(50)
        assertEquals("https://authedu.mosreg.ru", mo.apiSchoolUrl)
        assertEquals("https://myschool.mosreg.ru", mo.apiBaseUrl)

        val tatarstan = RegionRegistry.findById(16)
        assertEquals("https://ms-edu.tatar.ru", tatarstan.apiSchoolUrl)
        assertEquals("https://school-edu.tatar.ru", tatarstan.apiBaseUrl)

        val dagestan = RegionRegistry.findById(5)
        assertEquals("https://myschool.05edu.ru", dagestan.apiSchoolUrl)
        assertEquals("https://education.05edu.ru", dagestan.apiBaseUrl)

        val tyumen = RegionRegistry.findById(72)
        assertEquals("https://myschool.72to.ru", tyumen.apiSchoolUrl)
        assertEquals("https://education.72to.ru", tyumen.apiBaseUrl)
        assertEquals("https://www.oao-tts.ru/ttshelp/getting/index.php", tyumen.transportStopListUrl)

        val yanaoByAlt = RegionRegistry.findById(189)
        assertEquals(89, yanaoByAlt.rgn)
        assertEquals("fgismobile_89", yanaoByAlt.fosSlug)

        val chechnyaByAlt = RegionRegistry.findById(195)
        assertEquals(20, chechnyaByAlt.rgn)
        assertEquals("fgismobile_95", chechnyaByAlt.fosSlug)
    }

    @Test
    fun qrLoginIsAvailableOnlyInMoscowSchoolRegion() {
        assertTrue(RegionRegistry.MOSCOW.supportsQrLogin)
        assertFalse(RegionRegistry.MOSCOW_COLLEGE.supportsQrLogin)
        assertFalse(RegionRegistry.findById(50).supportsQrLogin)
        assertFalse(RegionRegistry.findById(RegionRegistry.REGION_GOSUSLUGI_RF).supportsQrLogin)
        assertFalse(RegionRegistry.findById(RegionRegistry.REGION_CUSTOM, "https://example.org").supportsQrLogin)
    }

    @Test
    fun collegeAndMoscowRegionsExposeCorrectSubsystemsAndRewriteUrlTargets() {
        val college = RegionRegistry.setActiveRegion(RegionRegistry.REGION_MOSCOW_COLLEGE)
        assertTrue(college.isCollege)
        assertEquals("familypom", college.mesSubsystem)
        assertEquals("api/profeducation", college.ejApiPrefix)
        assertEquals("api/profeducation/eventcalendar", college.eventCalendarPrefix)
        assertEquals("59:32", college.aupdRoleCookie)
        assertEquals("mp_college", college.fosSlug)

        RegionRegistry.setActiveRegion(50)
        assertEquals(
            "https://authedu.mosreg.ru/api/ej/partners/v1/homeworks/launch",
            RegionRegistry.rewriteUrl("https://school.mos.ru/api/ej/partners/v1/homeworks/launch")
        )
        assertEquals(
            "https://myschool.mosreg.ru/diary/home",
            RegionRegistry.rewriteUrl("https://dnevnik.mos.ru/diary/home")
        )
    }

    @Test
    fun kurskAndOtherEpguRegionsUseGosuslugiProvider() {
        val kursk = RegionRegistry.findById(46)
        assertTrue(kursk.isGosuslugiProvider)
        assertEquals("https://www.gosuslugi.ru", kursk.apiSchoolUrl)
        assertEquals("https://lk.gosuslugi.ru", kursk.apiBaseUrl)
        assertEquals("https://esia.gosuslugi.ru", kursk.authBaseUrl)
    }

    @Test
    fun epguRoleSelectorRecoversParentAccountEvenWhenOldStudentRoleWasPersisted() {
        val today = LocalDate(2026, 12, 17)
        val parentAdultRecord = EpguStudentInfoDto(
            studentId = "ecfc4324-c319-4c6a-b845-d173a2daaaf0",
            birthDate = "1985-04-10",
            region = "48",
            regionActive = false,
            mdmId = null
        )
        val parentAdultActiveRegionNoMdm = parentAdultRecord.copy(regionActive = true)
        val linkedChild = EpguStudentInfoDto(
            studentId = "child-uuid-48",
            kidId = "kid-48",
            birthDate = "2014-05-01",
            region = "48",
            regionActive = true,
            mdmId = "mdm-48"
        )
        val childBeforeWelcome = EpguStudentInfoDto(
            studentId = "child-uuid-48",
            kidId = "kid-48",
            birthDate = "2014-05-01",
            region = "48",
            regionActive = false,
            mdmId = null
        )

        assertTrue(
            EpguStudentSelector.shouldProbeAlternateRole(
                primaryRole = "STUDENT",
                primarySuccess = true,
                primaryList = listOf(parentAdultRecord),
                hadSavedRole = "STUDENT",
                today = today
            )
        )
        assertTrue(
            EpguStudentSelector.shouldSwitchToAlternateRole(
                primaryRole = "STUDENT",
                primarySuccess = true,
                primaryList = listOf(parentAdultActiveRegionNoMdm),
                altSuccess = true,
                altList = listOf(linkedChild),
                today = today
            )
        )
        assertTrue(
            EpguStudentSelector.shouldSwitchToAlternateRole(
                primaryRole = "STUDENT",
                primarySuccess = true,
                primaryList = listOf(parentAdultActiveRegionNoMdm),
                altSuccess = true,
                altList = listOf(childBeforeWelcome),
                today = today
            )
        )
        assertFalse(
            EpguStudentSelector.shouldProbeAlternateRole(
                primaryRole = "STUDENT",
                primarySuccess = true,
                primaryList = listOf(linkedChild),
                hadSavedRole = "STUDENT",
                today = today
            )
        )
        val picked = EpguStudentSelector.pickBestStudent(
            students = listOf(parentAdultRecord, linkedChild),
            savedStudentId = parentAdultRecord.studentId,
            today = today
        )
        assertEquals(linkedChild.studentId, picked?.studentId)
    }

    @Test
    fun isDrawerTabSupportedHidesUnsupportedSectionsPerRegion() {
        assertTrue(RegionRegistry.MOSCOW.isDrawerTabSupported("MOSKVENOK"))
        assertTrue(RegionRegistry.MOSCOW.isDrawerTabSupported("MEALS"))
        assertTrue(RegionRegistry.MOSCOW.isDrawerTabSupported("GIFTS"))
        assertTrue(RegionRegistry.MOSCOW.isDrawerTabSupported("RATING"))
        assertFalse(RegionRegistry.MOSCOW.isDrawerTabSupported("GRADEBOOK"))
        assertFalse(RegionRegistry.MOSCOW.isDrawerTabSupported("STUDENT_CARD"))

        assertTrue(RegionRegistry.MOSCOW_COLLEGE.isDrawerTabSupported("GRADEBOOK"))
        assertTrue(RegionRegistry.MOSCOW_COLLEGE.isDrawerTabSupported("STUDENT_CARD"))
        assertTrue(RegionRegistry.MOSCOW_COLLEGE.isDrawerTabSupported("MEALS"))
        assertFalse(RegionRegistry.MOSCOW_COLLEGE.isDrawerTabSupported("MOSKVENOK"))
        assertFalse(RegionRegistry.MOSCOW_COLLEGE.isDrawerTabSupported("GIFTS"))
        assertFalse(RegionRegistry.MOSCOW_COLLEGE.isDrawerTabSupported("TOURNAMENTS"))
        assertFalse(RegionRegistry.MOSCOW_COLLEGE.isDrawerTabSupported("RATING"))
        assertFalse(RegionRegistry.MOSCOW_COLLEGE.isDrawerTabSupported("CLASSMATES"))

        val mo = RegionRegistry.findById(50)
        assertFalse(mo.isDrawerTabSupported("MOSKVENOK"))
        assertTrue(mo.isDrawerTabSupported("MEALS"))

        val lipetsk = RegionRegistry.findById(48)
        assertTrue(lipetsk.isDrawerTabSupported("DASHBOARD"))
        assertTrue(lipetsk.isDrawerTabSupported("PORTFOLIO"))
        assertFalse(lipetsk.isDrawerTabSupported("MEALS"))
        assertFalse(lipetsk.isDrawerTabSupported("MOSKVENOK"))
        assertFalse(lipetsk.isDrawerTabSupported("ATTENDANCE"))
        assertFalse(lipetsk.isDrawerTabSupported("CLASSMATES"))
        assertFalse(lipetsk.isDrawerTabSupported("CIRCLES"))
        assertFalse(lipetsk.isDrawerTabSupported("SOFT_SKILLS"))
        assertFalse(lipetsk.isDrawerTabSupported("WORKBOOK"))
        assertFalse(lipetsk.isDrawerTabSupported("EVENTS_FEED"))
        assertFalse(lipetsk.isDrawerTabSupported("GIFTS"))
        assertFalse(lipetsk.isDrawerTabSupported("TOURNAMENTS"))
        assertFalse(lipetsk.isDrawerTabSupported("RATING"))
        assertFalse(lipetsk.isDrawerTabSupported("GRADEBOOK"))
    }
}
