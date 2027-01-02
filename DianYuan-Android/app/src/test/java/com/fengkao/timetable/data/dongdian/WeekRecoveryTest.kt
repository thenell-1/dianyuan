package com.fengkao.timetable.data.dongdian

import com.fengkao.timetable.data.model.CourseBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekRecoveryTest {
    private fun course(
        name: String,
        weeks: List<Int> = (1..16).toList(),
        weeksText: String = "",
        estimated: Boolean = false,
    ) = CourseBlock(name, "A101", "张老师", "", 1, 1, 2, weeks, weeksText, "", estimated)

    @Test fun estimatedFlagCountsDirectly() {
        val list = listOf(
            course("高数", estimated = true),
            course("英语", weeks = listOf(1, 3, 5), weeksText = "1-5单周"),
        )
        val summary = WeekRecovery.summarize(list)
        assertEquals(1, summary.estimated)
        assertEquals(0, summary.legacySuspicious)
        assertEquals(1, summary.warningCount)
        assertTrue(summary.shouldWarn)
    }

    @Test fun legacySuspiciousNeedsAtLeastThreeCourses() {
        val two = listOf(
            course("高数", weeksText = "1-16周"),
            course("英语", weeksText = "1-16周"),
            course("物理", weeks = listOf(1, 3, 5), weeksText = "1-5单周"),
        )
        assertEquals(2, WeekRecovery.summarize(two).legacySuspicious)
        assertEquals(0, WeekRecovery.summarize(two).warningCount)
        assertFalse(WeekRecovery.summarize(two).shouldWarn)

        val three = two + course("体育", weeksText = "1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16周")
        val summary = WeekRecovery.summarize(three)
        assertEquals(3, summary.legacySuspicious)
        assertEquals(3, summary.warningCount)
        assertTrue(summary.shouldWarn)
    }

    @Test fun normalWeeksDoNotWarn() {
        val list = listOf(
            course("高数", weeks = (1..12).toList(), weeksText = "1-12周"),
            course("英语", weeks = listOf(1, 3, 5, 7), weeksText = "1-7单周"),
            course("自习", weeks = (1..16).toList(), weeksText = "1-16周", estimated = true),
        )
        val summary = WeekRecovery.summarize(list)
        // 显式标记为估算的仍计入提示；其余正常课程不触发旧缓存启发式
        assertEquals(1, summary.estimated)
        assertEquals(0, summary.legacySuspicious)
        assertEquals(1, summary.warningCount)
    }

    @Test fun emptyAndFullyNormalNoWarn() {
        assertFalse(WeekRecovery.summarize(emptyList()).shouldWarn)
        val normal = listOf(course("高数", weeks = (1..16).toList(), weeksText = "1-16周"))
        // 单门 1-16 周在旧缓存启发式里可疑，但未达 3 门阈值
        assertEquals(1, WeekRecovery.summarize(normal).legacySuspicious)
        assertFalse(WeekRecovery.summarize(normal).shouldWarn)
    }
}
