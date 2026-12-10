package com.fengkao.timetable.data.todo

import com.fengkao.timetable.data.model.defaultPeriodTimes
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CampusTodoReminderTest {
    private val day = LocalDate.of(2026, 11, 26)

    private fun at(dayOffset: Long, hour: Int, minute: Int = 0) =
        CampusTodo.millisOf(day.plusDays(dayOffset), hour, minute)

    private val exam = CampusTodo(
        id = "1",
        title = "电机学",
        category = TodoCategory.EXAM,
        createdAt = at(0, 8),
        deadlineMillis = at(2, 9),
        dailyReminderMinute = 20 * 60,
    )

    @Test fun recursBeforeExamAndStopsAtExam() {
        assertEquals(at(0, 20), exam.nextReminderAfter(at(0, 12)))
        assertTrue(exam.reminderDue(at(0, 20)))
        val reminded = exam.copy(remindedAt = at(0, 20))
        assertFalse(reminded.reminderDue(at(0, 22)))
        assertEquals(at(1, 20), reminded.nextReminderAfter(at(0, 22)))
        assertNull(reminded.nextReminderAfter(at(1, 20)))
        assertFalse(reminded.reminderDue(at(2, 20)))
        assertNull(exam.copy(done = true).nextReminderAfter(at(0, 12)))
    }

    @Test fun dailyReminderCanFireOnExamMorning() {
        val morning = exam.copy(dailyReminderMinute = 8 * 60)
        assertEquals(at(2, 8), morning.nextReminderAfter(at(1, 8)))
        assertTrue(morning.reminderDue(at(2, 8)))
        assertFalse(morning.reminderDue(at(2, 10)))
        assertFalse(morning.reminderDue(at(0, 12)))
    }

    @Test fun advanceReminderOnlyFiresOnceAndLegacyJsonStillLoads() {
        val legacy = Json.decodeFromString<CampusTodo>("""{"id":"1","title":"交报告","remindAtMillis":1234}""")
        assertEquals("", legacy.location)
        assertNull(legacy.dailyReminderMinute)
        assertEquals(1234L, legacy.nextReminderAfter(1233L))
        assertTrue(legacy.reminderDue(1234L))
        assertFalse(legacy.copy(remindedAt = 1234L).reminderDue(1235L))
        val first = at(1, 9)
        assertEquals(first, CampusTodo.computeRemindAt(exam.deadlineMillis, 1440))
    }

    @Test fun examTimeRangeMapsOntoTimetablePeriodsAndFormatsCleanly() {
        val periods = defaultPeriodTimes()
        val morningExam = exam.copy(
            deadlineMillis = at(2, 9, 0),
            endTimeMillis = at(2, 11, 0),
            location = "电教 201",
            remindLeadMinutes = 180,
            remindAtMillis = at(2, 6, 0),
            dailyReminderMinute = null,
        )
        assertEquals("09:00–11:00", morningExam.timeRangeText())
        assertTrue(morningExam.formattedDeadline().contains("09:00–11:00"))
        assertEquals(1..3, morningExam.overlappingPeriods(periods))
        assertEquals("提前 3 小时提醒", morningExam.reminderSummary())

        val afternoonExam = morningExam.copy(
            deadlineMillis = at(2, 14, 0),
            endTimeMillis = at(2, 16, 0),
        )
        assertEquals(5..6, afternoonExam.overlappingPeriods(periods))

        val dailyTodo = CampusTodo(
            id = "todo_daily",
            title = "挑战杯报名",
            category = TodoCategory.ACTIVITY,
            createdAt = at(0, 8),
            deadlineMillis = at(3, 18, 0),
            dailyReminderMinute = 19 * 60 + 30,
        )
        assertEquals("每天 19:30 提醒", dailyTodo.reminderSummary())
        assertEquals(at(0, 19, 30), dailyTodo.nextReminderAfter(at(0, 10)))
    }
}
