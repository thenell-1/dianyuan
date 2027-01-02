package com.fengkao.timetable.data.dongdian

import com.fengkao.timetable.data.model.CourseBlock

/**
 * P1-03：课表周次完整性提示判定（纯函数，课表页与单测共用）。
 *
 * 新数据看显式标记 `weeksEstimated`；旧缓存没有该字段，用保守启发式识别
 * 「周次恰为 1..16 且文案为空 / 规范化后就是 1-16 周」的可疑课程，只提示不改数据。
 */
object WeekRecovery {
    private val fullWeeks = (1..16).toList()

    fun isLegacySuspicious(course: CourseBlock): Boolean {
        if (course.weeksEstimated) return false
        if (course.weeks != fullWeeks) return false
        val text = course.weeksText.trim().replace(" ", "")
        if (text.isEmpty()) return true
        val body = text.removeSuffix("周").replace('，', ',').replace('、', ',')
        return body == "1-16" || body == fullWeeks.joinToString(",")
    }

    data class Summary(val estimated: Int, val legacySuspicious: Int) {
        /** 需提示的课程数：有显式估算标记按标记数；旧缓存可疑数 ≥ 3 才提示；正常数据为 0 */
        val warningCount: Int
            get() = when {
                estimated > 0 -> estimated
                legacySuspicious >= 3 -> legacySuspicious
                else -> 0
            }
        val shouldWarn: Boolean get() = warningCount > 0
    }

    fun summarize(courses: List<CourseBlock>): Summary =
        Summary(
            estimated = courses.count { it.weeksEstimated },
            legacySuspicious = courses.count(::isLegacySuspicious),
        )
}
