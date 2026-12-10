package com.fengkao.timetable.ui.tools

import com.fengkao.timetable.data.ClassSlot
import com.fengkao.timetable.data.model.CourseBlock
import java.time.LocalDateTime
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class CampusToolsTest {
    @Test fun scoreRoundsUpAndRejectsImpossibleTarget() {
        assertEquals("期末至少 90 分", targetGrade("80", "40", "86"))
        assertEquals("期末至少 91 分", targetGrade("80", "40", "86.1"))
        assertTrue(targetGrade("60", "80", "95").contains("无法"))
        assertTrue(targetGrade("90", "100", "90").contains("已达成"))
    }

    @Test fun mealFiltersRecentAndGroupsAreBalanced() {
        val meals = listOf(Meal("盖饭", "食堂", 13, "家常"), Meal("米线", "食堂", 12, "辣"))
        assertEquals("米线", pickMeal(meals, listOf("盖饭"), Random(2))?.name)
        assertNotNull(pickMeal(meals, listOf("盖饭", "米线"), Random(2)))
        val names = (1..7).map { "学生 $it" }
        val groups = classroomGroups(names, 3, Random(4))
        assertEquals(listOf(3, 2, 2), groups.map { it.size })
        assertEquals(names.toSet(), groups.flatten().toSet())
    }

    @Test fun hydrationDelaysAndCoalescesRemindersDuringClass() {
        val start = LocalDateTime.of(2026, 11, 23, 8, 0)
        val classSlot = ClassSlot(CourseBlock("高数", "", "", "", 1, 1, 2, listOf(1), ""),
            start, start.plusMinutes(95))
        val settings = HydrationSettings(enabled = true, start = 480, end = 600, interval = 30)
        val schedule = { date: java.time.LocalDate -> listOf(classSlot).filter { it.start.toLocalDate() == date } }
        assertEquals(start.plusMinutes(95), hydrationAfter(start.minusMinutes(1), settings, schedule))
        assertEquals(start.plusHours(2), hydrationAfter(start.plusMinutes(95), settings, schedule))
        assertEquals(start, hydrationAfter(start.minusMinutes(1), settings.copy(quietInClass = false), schedule))
        assertNull(hydrationAfter(start, settings.copy(enabled = false), schedule))
    }

    @Test fun campusPortalUrlsAreValidHttpsLinks() {
        assertTrue(CampusWebActivity.isSafeHttpUrl(CampusWebLinks.JWXT_URL))
        assertFalse(CampusWebActivity.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(CampusWebActivity.isSafeHttpUrl("file:///etc/passwd"))
    }

    @Test fun schoolAuthHostOnlyMatchesCampusCasDomains() {
        // 我校真实金智 CAS 主机（明文 http，已在 network_security_config 单独放行）
        assertTrue(CampusWebActivity.isSchoolAuthHost("http://ids.gxdlxy.com/authserver/login?service=http://jw.gxdlxy.com/"))
        assertTrue(CampusWebActivity.isSchoolAuthHost("https://cas.gxdlxy.edu.cn/authserver/login"))
        assertTrue(CampusWebActivity.isSchoolAuthHost("https://authserver.gxdlxy.edu.cn/login"))
        // 教务业务域不是认证主机，不应触发电脑版 UA 切换
        assertFalse(CampusWebActivity.isSchoolAuthHost("https://jw.gxdlxy.com/"))
        // 外校域名与后缀拼接误伤防护
        assertFalse(CampusWebActivity.isSchoolAuthHost("https://cas.neepu.edu.cn/login"))
        assertFalse(CampusWebActivity.isSchoolAuthHost("https://evilgxdlxy.com/login"))
    }
}
