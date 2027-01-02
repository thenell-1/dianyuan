package com.fengkao.timetable.ui.schedule

import java.time.LocalDate

/**
 * 课表周标题：展示「本周日期范围」而不是只取周一月份。
 * 跨月/跨年周两个月份都会出现在文案里（如 12/28–1/3），不再把 1 月 2 日所在周误标成「12 DEC」。
 */
data class WeekRangeHeader(
    val startLabel: String,
    val endLabel: String,
    val text: String,
    val crossMonth: Boolean,
)

fun weekRangeHeader(weekStart: LocalDate): WeekRangeHeader {
    val end = weekStart.plusDays(6)
    val startLabel = "${weekStart.monthValue}/${weekStart.dayOfMonth}"
    val endLabel = "${end.monthValue}/${end.dayOfMonth}"
    return WeekRangeHeader(
        startLabel = startLabel,
        endLabel = endLabel,
        text = "$startLabel–$endLabel",
        crossMonth = weekStart.monthValue != end.monthValue,
    )
}
