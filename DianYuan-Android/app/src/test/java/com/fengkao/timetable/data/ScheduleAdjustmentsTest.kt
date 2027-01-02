package com.fengkao.timetable.data

import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.ScheduleAdjustment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleAdjustmentsTest {
    private val monday = LocalDate.of(2026, 9, 7)
    private val term = TermSpec(2026, 1)
    private val math = CourseBlock("高数", "A101", "张老师", "", 1, 1, 2, listOf(1, 2, 4), "1-4周")
    private val english = CourseBlock("英语", "B202", "李老师", "", 2, 3, 4, listOf(1, 2, 4), "1-4周")
    private val snapshot = CachedSchedule(2026, 1, firstWeekMonday = monday.toEpochDay(), courses = listOf(math, english))

    private fun extra(name: String, day: Int, start: Int, end: Int, place: String) =
        ScheduleAdjustment.AddExtra(week = 1, name = name, place = place, teacher = "", dayOfWeek = day, startPeriod = start, endPeriod = end)

    @Test fun upsertKeepsDifferentExtraClassesInSameWeek() {
        val first = extra("高数", 1, 1, 2, "A101")
        val second = extra("班会", 3, 5, 6, "B202")
        val merged = ScheduleAdjustments.upsert(ScheduleAdjustments.upsert(emptyList(), first), second)
        assertEquals(listOf(first, second), merged)
        // 同名不同地点也必须共存
        val third = extra("高数", 1, 1, 2, "C303")
        assertEquals(3, ScheduleAdjustments.upsert(merged, third).size)
    }

    @Test fun upsertReplacesOnlyIdenticalExtraTarget() {
        val first = extra("班会", 3, 5, 6, "B202")
        val same = extra("班会", 3, 5, 6, "B202")
        val merged = ScheduleAdjustments.upsert(ScheduleAdjustments.upsert(emptyList(), first), same)
        assertEquals(1, merged.size)
        // 同周同 stableKey 的 Cancel / Move 覆盖，但不同类型互不误伤
        val cancel = ScheduleAdjustment.Cancel(math.stableKey, 1)
        val move = ScheduleAdjustment.Move(math.stableKey, 1, 3, 5, 6)
        val all = ScheduleAdjustments.upsert(ScheduleAdjustments.upsert(listOf(cancel, first), move), cancel)
        assertEquals(3, all.size)
        assertTrue(all.contains(move))
        assertEquals(1, all.count { it is ScheduleAdjustment.Cancel })
    }

    @Test fun applyOutputsTwoExtraClassesInSameWeek() {
        val settings = AppSettings(scheduleAdjustments = listOf(
            extra("高数答疑", 1, 3, 4, "A101"),
            extra("班会", 3, 5, 6, "B202"),
        ))
        val calendar = CampusSchedule(term, settings, snapshot)
        val mondayNames = calendar.classesOn(monday).map { it.course.name }
        assertTrue(mondayNames.contains("高数答疑"))
        val wednesdayNames = calendar.classesOn(monday.plusDays(2)).map { it.course.name }
        assertTrue(wednesdayNames.contains("班会"))
        // 重启后仍在：同一份设置重新构造 CampusSchedule 结果一致
        assertEquals(mondayNames, CampusSchedule(term, settings, snapshot).classesOn(monday).map { it.course.name })
    }

    @Test fun crossDayMoveMovesClassInDayViewNextClassAndReminders() {
        val move = ScheduleAdjustment.Move(math.stableKey, week = 1, newDay = 3, newStartPeriod = 5, newEndPeriod = 6)
        val calendar = CampusSchedule(term, AppSettings(scheduleAdjustments = listOf(move)), snapshot)
        val wednesday = monday.plusDays(2)
        assertTrue(calendar.classesOn(monday).none { it.course.name == "高数" })
        assertEquals("高数", calendar.classesOn(wednesday).single { it.course.name == "高数" }.course.name)
        // 下一节课：周三早 8 点查询时，跨日调来的高数在当天 14:30（第 5 节）开始
        assertEquals(wednesday.atTime(14, 30), calendar.nextClass(wednesday.atTime(8, 0))?.start)
        // 提醒：周一不再出现高数提醒，周三出现
        assertTrue(calendar.remindersFor(monday).none { it.slot.course.name == "高数" })
        assertTrue(calendar.remindersFor(wednesday).any { it.slot.course.name == "高数" })
        // 跨周不生效：第 2 周周一仍有高数
        assertTrue(calendar.classesOn(monday.plusWeeks(1)).any { it.course.name == "高数" })
        // 删除调课后恢复原状
        val restored = CampusSchedule(term, AppSettings(), snapshot)
        assertTrue(restored.classesOn(monday).any { it.course.name == "高数" })
        assertTrue(restored.classesOn(wednesday).none { it.course.name == "高数" })
    }

    @Test fun waitCancelAndMoveAndExtraCoexist() {
        val adjustments = listOf(
            ScheduleAdjustment.Cancel(english.stableKey, week = 1),
            ScheduleAdjustment.Move(math.stableKey, week = 1, newDay = 3, newStartPeriod = 5, newEndPeriod = 6),
            extra("讲座", 5, 7, 8, "报告厅"),
        )
        val calendar = CampusSchedule(term, AppSettings(scheduleAdjustments = adjustments), snapshot)
        assertTrue(calendar.classesOn(monday).isEmpty())
        assertTrue(calendar.classesOn(monday.plusDays(1)).none { it.course.name == "英语" })
        assertTrue(calendar.classesOn(monday.plusDays(2)).any { it.course.name == "高数" })
        assertTrue(calendar.classesOn(monday.plusDays(4)).any { it.course.name == "讲座" })
    }

    @Test fun customCoursesAreScopedToTerm() {
        val oldTermCourse = com.fengkao.timetable.data.model.CustomCourse(
            "上学期自排", dayOfWeek = 5, startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 16,
            termKey = "2025_2",
        )
        val currentTermCourse = oldTermCourse.copy(name = "本学期自排", termKey = "2026_1")
        val settings = AppSettings(customCourses = listOf(oldTermCourse, currentTermCourse))
        assertEquals(listOf(currentTermCourse), settings.customCoursesFor(term))
        val calendar = CampusSchedule(term, settings, snapshot)
        val fridayNames = calendar.classesOn(monday.plusDays(4)).map { it.course.name }
        assertEquals(listOf("本学期自排"), fridayNames)
    }

    @Test fun legacyCustomCourseMigrationAssignsActiveTermOnce() {
        val legacy = com.fengkao.timetable.data.model.CustomCourse(
            "旧自排", dayOfWeek = 1, startPeriod = 3, endPeriod = 4, startWeek = 1, endWeek = 16,
        )
        val scoped = legacy.copy(name = "已归属", termKey = "2025_2")
        val migrated = com.fengkao.timetable.data.local.migrateCustomCourses(listOf(legacy, scoped), "2026_1")
        assertEquals(listOf("2026_1", "2025_2"), migrated.map { it.termKey })
        // 幂等：再次迁移不变
        assertEquals(migrated, com.fengkao.timetable.data.local.migrateCustomCourses(migrated, "2026_2"))
    }
}
