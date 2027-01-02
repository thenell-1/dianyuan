package com.fengkao.timetable.widget

import com.fengkao.timetable.data.CampusWeather
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.CustomCourse
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CampusWidgetSnapshotTest {
    private val monday = LocalDate.of(2026, 11, 23)
    private val term = TermSpec(2026, 1)
    private val morning = CourseBlock("电机学", "一教302", "", "", 1, 1, 2, listOf(1), "第1周")
    private val saturday = morning.copy(name = "高电压技术", dayOfWeek = 6)
    private val afternoon = morning.copy(name = "实验", startPeriod = 5, endPeriod = 6)
    private val cache = CachedSchedule(2026, 1, firstWeekMonday = monday.toEpochDay(), courses = listOf(morning, saturday, afternoon))
    private val weather = CampusWeather(-8, 2, 100L)

    @Test fun todayCardUsesSameClockBoundaryAsMainApp() {
        val waiting = CampusWidgetSnapshot.make(monday.atTime(8, 15), term, AppSettings(), cache, weather)
        assertEquals(15L, waiting.minutes)
        assertEquals(0.5f, waiting.progress, 0.01f)
        assertEquals(monday.atTime(8, 16), waiting.nextRefresh)
        assertEquals("南宁市 · -8° 少云", waiting.weather?.label)
        assertEquals(listOf(morning, afternoon), waiting.remaining.map { it.course })

        val active = CampusWidgetSnapshot.make(monday.atTime(9, 55), term, AppSettings(), cache, null)
        assertTrue(active.inClass)
        assertEquals(5L, active.minutes)
        assertEquals("一教302", active.highlighted?.course?.place)

        val lunch = CampusWidgetSnapshot.make(monday.atTime(13, 0), term, AppSettings(), cache, null)
        assertEquals(listOf(afternoon), lunch.remaining.map { it.course })
    }

    @Test fun weeklyCardUsesCurrentWeekAndRespectsHiddenAndManualCourses() {
        val manual = CustomCourse("自习", dayOfWeek = 2, startPeriod = 4, endPeriod = 4, startWeek = 1, endWeek = 2, termKey = "2026_1")
        val settings = AppSettings(hiddenCourses = setOf(morning.stableKey), customCourses = listOf(manual))
        val current = CampusWidgetSnapshot.make(monday.atTime(10, 0), term, settings, cache, null)
        assertEquals(7, current.days)
        assertEquals(11, current.periods)
        assertEquals(1, current.week)
        assertEquals(listOf("实验", "自习", "高电压技术"), current.weekly.map { it.name })

        val nextWeek = CampusWidgetSnapshot.make(monday.plusWeeks(1).atTime(10, 0), term, settings, cache, null)
        assertEquals(2, nextWeek.week)
        assertEquals(monday.plusWeeks(1), nextWeek.monday)
        assertEquals(5, nextWeek.days)
        assertEquals(listOf("自习"), nextWeek.weekly.map { it.name })
    }

    @Test fun preTermWeekHasNoScheduleAndRefreshesAtBoundary() {
        val beforeTerm = CampusWidgetSnapshot.make(monday.minusDays(1).atTime(23, 59), term, AppSettings(), cache, null)
        assertNull(beforeTerm.week)
        assertTrue(beforeTerm.weekly.isEmpty())
        assertEquals(monday.atStartOfDay(), beforeTerm.nextRefresh)
    }
}
