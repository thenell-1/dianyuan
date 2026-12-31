package com.fengkao.timetable.data.holiday

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 休/班角标口径：以教务课表（当天是否有课）为准，国务院节假日安排为辅。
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
}
