package com.fengkao.timetable.data

import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.data.model.defaultPeriodTimes
import com.fengkao.timetable.data.model.legacyDefaultPeriods
import com.fengkao.timetable.data.model.validPeriodTimes
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CampusScheduleTest {
    private val monday = LocalDate.of(2026, 9, 7)
    private val term = TermSpec(2026, 1)
    private val morning = CourseBlock("电机学", "电教201", "", "", 1, 1, 2, listOf(1, 3), "单周")
    private val afternoon = CourseBlock("电力系统分析", "一教302", "", "", 1, 5, 6, listOf(1), "第1周")
    private val snapshot = CachedSchedule(
        2026, 1, firstWeekMonday = monday.toEpochDay(), courses = listOf(morning, afternoon),
    )
    private val settings = AppSettings(remindBefore = true, remindAtStart = true, remindEarly = true)
    private val schedule = CampusSchedule(term, settings, snapshot)

    @Test fun exactSchoolPeriodsAndUntouchedDefaultMigration() {
        val expected = listOf("08:30–09:10", "09:20–10:00", "10:20–11:00", "11:10–11:50", "14:30–15:10",
            "15:20–16:00", "16:10–16:50", "16:51–17:30", "19:40–20:20", "20:30–21:10", "21:20–22:00")
        assertEquals(expected, AppSettings().periodTimes().map { "${it.startText()}–${it.endText()}" })
        val serializer = ListSerializer(PeriodTime.serializer())
        val old = Json.encodeToString(serializer, legacyDefaultPeriods)
        assertEquals(defaultPeriodTimes(), AppSettings(periodTimesJson = old).periodTimes())
        val edited = legacyDefaultPeriods.map { if (it.period == 1) it.copy(startMinute = 5) else it }
        assertEquals(edited, AppSettings(periodTimesJson = Json.encodeToString(serializer, edited)).periodTimes())
        assertFalse(validPeriodTimes(listOf(PeriodTime(1, 8, 45, 8, 0))))
    }

    @Test fun sharedTimelineUsesExactTimesAndKeepsOddWeekRules() {
        assertEquals("08:30", schedule.nextClass(monday.atTime(7, 59))!!.start.toLocalTime().toString())
        assertEquals("10:00", schedule.currentClass(monday.atTime(8, 52))!!.end.toLocalTime().toString())
        assertNull(schedule.currentClass(monday.atTime(10, 0)))
        assertTrue(schedule.classesOn(monday.plusWeeks(1)).isEmpty())
        assertEquals(morning, schedule.nextClass(monday.plusWeeks(1).atStartOfDay())!!.course)
        val hidden = CampusSchedule(term, settings.copy(hiddenCourses = setOf(morning.stableKey)), snapshot)
        assertEquals(afternoon, hidden.classesOn(monday).single().course)
    }

    @Test fun lunchStaysClearWhenOneCourseHasPeriodsOnBothSides() {
        val laboratory = morning.copy(startPeriod = 3, endPeriod = 5)
        val withLab = CampusSchedule(term, settings, snapshot.copy(courses = listOf(laboratory)))
        assertEquals(2, withLab.classesOn(monday).size)
        assertNull(withLab.currentClass(monday.atTime(12, 0)))
        assertEquals(monday.atTime(14, 30), withLab.nextClass(monday.atTime(12, 0))?.start)
    }

    @Test fun remindersUsePreviousEveningClassStartAndFifteenMinutesBefore() {
        val early = schedule.nextReminders(monday.minusDays(1).atTime(21, 30)).single()
        assertEquals(ClassReminderKind.Early, early.kind)
        assertEquals(monday.minusDays(1).atTime(22, 0), early.whenAt)
        assertEquals("电教201", early.slot.course.place)
        val before = schedule.nextReminders(early.whenAt).single()
        assertEquals(ClassReminderKind.Before, before.kind)
        assertEquals(monday.atTime(8, 15), before.whenAt)
        assertEquals(monday.atTime(8, 30), schedule.nextReminders(before.whenAt).single().whenAt)
        // 默认设置已改为「课前 15 分钟 + 上课时」提醒开启，因此 8:15 之后最近一条应为 8:30 的上课时提醒
        val defaultReminders = CampusSchedule(term, AppSettings(), snapshot).nextReminders(before.whenAt)
        assertEquals(ClassReminderKind.Start, defaultReminders.single().kind)
        assertEquals(monday.atTime(8, 30), defaultReminders.single().whenAt)
        // 三项提醒全部关闭时不再产生任何提醒
        assertTrue(CampusSchedule(term, AppSettings(remindBefore = false, remindAtStart = false, remindEarly = false), snapshot)
            .nextReminders(before.whenAt).isEmpty())
    }

    @Test fun openMeteoParsesRoundedTemperatureAndWmoCode() {
        val current = CampusWeather.fromOpenMeteo("""{"current":{"weather_code":3,"temperature_2m":-3.6,"time":"2026-11-24T08:00"}}""", 1000L)
        assertEquals("南宁市 · -4° 阴", current.label)
        assertEquals(1000L, current.savedAt)
    }
}
