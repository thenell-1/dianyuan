package com.fengkao.timetable.data.holiday

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 休/班角标口径（D-2 = A，2027-01-02 负责人确认）：法定假期优先。
 * 法定假日一律停课；调休补班日不自动补课，仅当天确有课才标「班」；学校临时补课走临时调课功能。
 */
class HolidayDataTest {

    @Test
    fun holidayRangeAlwaysShowsRest_evenWhenClassExists() {
        val holidayDay = LocalDate.of(2026, 10, 1) // 国庆节假期内
        assertEquals("休", HolidayData.badgeFor(holidayDay, hasClass = false))
        assertEquals("休", HolidayData.badgeFor(holidayDay, hasClass = true))
    }

    @Test
    fun makeupWorkdayShowsClassOnlyWhenHasClass() {
        val makeupDay = LocalDate.of(2026, 10, 10) // 国庆节补班（周六）
        assertTrue(HolidayData.isMakeupWorkday(makeupDay))
        assertEquals("班", HolidayData.badgeFor(makeupDay, hasClass = true))
        assertNull(HolidayData.badgeFor(makeupDay, hasClass = false))
    }

    @Test
    fun makeupWorkdayInJanuaryBelongsToSpringFestival() {
        val makeupDay = LocalDate.of(2027, 1, 31) // 2027 春节补班（周日，早于春节假期起始日）
        assertTrue(HolidayData.isMakeupWorkday(makeupDay))
        assertEquals("班", HolidayData.badgeFor(makeupDay, hasClass = true))
    }

    @Test
    fun normalDayHasNoBadge() {
        val normalDay = LocalDate.of(2026, 11, 11)
        assertNull(HolidayData.badgeFor(normalDay, hasClass = true))
        assertNull(HolidayData.badgeFor(normalDay, hasClass = false))
    }

    @Test
    fun holidayStopsClassesAndMakeupDayDoesNotAutoAddClass() {
        val firstDay = LocalDate.of(2026, 9, 7) // 第 1 周周一
        // 第 4 周周四（2026-10-01 国庆）本来有课，假期口径下应整日停课
        val thursdayCourse = com.fengkao.timetable.data.model.CourseBlock(
            "电力系统", "A101", "李老师", "", 4, 1, 2, listOf(3, 4), "第3-4周",
        )
        val snapshot = com.fengkao.timetable.data.model.CachedSchedule(
            xnm = 2026, term = 1, firstWeekMonday = firstDay.toEpochDay(), courses = listOf(thursdayCourse),
        )
        val calendar = com.fengkao.timetable.data.CampusSchedule(
            com.fengkao.timetable.data.TermSpec(2026, 1),
            com.fengkao.timetable.data.local.AppSettings(),
            snapshot,
        )
        assertTrue(calendar.classesOn(LocalDate.of(2026, 10, 1)).isEmpty())
        // 2026-10-10 是国庆调休补班（周六），课表本来没有周六课 → 不自动补课
        assertTrue(calendar.classesOn(LocalDate.of(2026, 10, 10)).isEmpty())
        // 非假期的同周周四照常上课，证明课程本身有效
        assertTrue(calendar.classesOn(LocalDate.of(2026, 9, 24)).any { it.course.name == "电力系统" })
    }
}
