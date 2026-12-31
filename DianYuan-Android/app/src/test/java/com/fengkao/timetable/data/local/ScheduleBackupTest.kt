package com.fengkao.timetable.data.local

import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.StudentInfo
import com.fengkao.timetable.data.model.CustomCourse
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.data.model.defaultPeriodTimes
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class ScheduleBackupTest {
    @get:Rule val folders = TemporaryFolder()

    @Test fun exportAndRestoreKeepPrivateStudentFieldsOutAndDoNotReplaceExistingSemesters() {
        val source = ScheduleCache(folders.newFolder("source"))
        val monday = LocalDate.of(2026, 9, 7).toEpochDay()
        val course = CourseBlock("示例课程", "一教302", "甲老师", "", 3, 1, 2, listOf(1, 3), "单周")
        source.save(CachedSchedule(2026, 1, student = StudentInfo("不应导出的姓名", "不应导出的学号"),
            courses = listOf(course), firstWeekMonday = monday, practiceNotes = "实践说明"))
        val manual = CustomCourse("自习", dayOfWeek = 5, startPeriod = 4, endPeriod = 4, startWeek = 1, endWeek = 10)
        val customTimes = defaultPeriodTimes().map { if (it.period == 1) it.copy(startMinute = 5) else it }
        val settings = AppSettings(customCourses = listOf(manual),
            periodTimesJson = Json.encodeToString(ListSerializer(PeriodTime.serializer()), customTimes))
        val json = ScheduleBackup.from(source, settings).encode()
        assertFalse(json.contains("不应导出"))
        val backup = ScheduleBackup.read(json.byteInputStream())
        assertEquals(listOf(manual), backup.manualCourses)
        assertEquals(customTimes, backup.customPeriods)
        assertEquals(monday, backup.semesters.single().firstWeekMonday)
        val target = ScheduleCache(folders.newFolder("target"))
        val term = TermSpec(2026, 1)
        assertEquals(1, target.importMissing(backup.semesters))
        assertEquals(0, target.importMissing(backup.semesters.map { it.copy(practiceNotes = "保留本机") }))
        assertEquals("实践说明", target.load(term)?.practiceNotes)
    }

    @Test fun rejectsUnknownBackupFormatsAndInvalidCourses() {
        val invalid = """{"version":9,"semesters":[],"manualCourses":[]}"""
        assertThrows(IllegalArgumentException::class.java) { ScheduleBackup.read(invalid.byteInputStream()) }
        val invalidCourse = CustomCourse("自习", dayOfWeek = 8, startPeriod = 1, endPeriod = 1, startWeek = 1, endWeek = 1)
        assertThrows(IllegalArgumentException::class.java) {
            ScheduleBackup(semesters = emptyList(), manualCourses = listOf(invalidCourse)).encode().byteInputStream()
                .use { ScheduleBackup.read(it) }
        }
    }
}
