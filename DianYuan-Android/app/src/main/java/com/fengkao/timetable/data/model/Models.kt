package com.fengkao.timetable.data.model

import kotlinx.serialization.Serializable
import java.time.LocalTime

/**
 * 一门课程在课表中的一个“格子”：第 dayOfWeek 天的第 startPeriod..endPeriod 节，
 * 在 weeks 中的每一周上课。字段名与 new-school-sdk 解析结果保持一致。
 */
@Serializable
data class CourseBlock(
    val name: String,
    val place: String,
    val teacher: String,
    val campus: String,
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val weeks: List<Int>,
    val weeksText: String,
    val className: String = "",
    /** 抓取脚本没拿到周次、按 1–16 周兜底时为 true；旧缓存/旧分享默认 false */
    val weeksEstimated: Boolean = false,
) {
    fun coversWeek(week: Int): Boolean = week in weeks

    /** 本地管理（隐藏/恢复）用的稳定标识：同一门课的同一格子 */
    val stableKey: String
        get() = listOf(name, dayOfWeek, startPeriod, endPeriod, teacher, className).joinToString("|")
}

@Serializable
data class StudentInfo(
    val name: String = "",
    val studentId: String = "",
    val className: String = "",
    val department: String = "",
    val major: String = "",
    val grade: String = "",
)

/**
 * 统计页「空闲时间块分析」：用户手动添加的事务占用（每周重复）。
 * startMin / endMin 为当日 0 点起的分钟数，[startMin, endMin) 视为被占用。
 */
@Serializable
data class BusyBlock(
    val id: Long,
    val title: String,
    val dayOfWeek: Int,   // 1=周一 .. 7=周日
    val startMin: Int,
    val endMin: Int,
)

@Serializable
data class CachedSchedule(
    val xnm: Int = 0,
    val term: Int = 1,
    val fetchedAt: Long = 0L,
    val student: StudentInfo = StudentInfo(),
    val courses: List<CourseBlock> = emptyList(),
    val firstWeekMonday: Long? = null,
    val importedWeekCount: Int = 0,
    val practiceNotes: String = "",
) {
    fun isEmpty() = courses.isEmpty()
}

/** 单节课的作息时间（24 小时制） */
@Serializable
data class PeriodTime(
    val period: Int,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
) {
    val start: LocalTime get() = LocalTime.of(startHour, startMinute)
    val end: LocalTime get() = LocalTime.of(endHour, endMinute)

    fun startText(): String = start.toString()
    fun endText(): String = end.toString()
}

/** 用户手动添加的课程（本地，独立于教务同步数据，合并进课表显示） */
@Serializable
data class CustomCourse(
    val name: String,
    val place: String = "",
    val teacher: String = "",
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val startWeek: Int,
    val endWeek: Int,
    val oddOnly: Boolean = false,
    val evenOnly: Boolean = false,
    /** 所属学期（TermSpec.storageKey 格式，如 2026_1）；旧数据为空，由一次性迁移归入当时激活学期 */
    val termKey: String = "",
) {
    fun toCourseBlock(): CourseBlock {
        val weeks = (startWeek..endWeek).filter {
            if (oddOnly) it % 2 == 1 else if (evenOnly) it % 2 == 0 else true
        }
        return CourseBlock(
            name = name, place = place, teacher = teacher, campus = "",
            dayOfWeek = dayOfWeek, startPeriod = startPeriod, endPeriod = endPeriod,
            weeks = weeks, weeksText = "",
        )
    }
}

/**
 * 临时调课记录：独立于教务同步数据，渲染时在对应周生效，绝不覆盖原始课表。
 *
 * 三种规则：
 *   Cancel   —— 某门课某周被取消（停课 / 放假）
 *   Move     —— 某门课某周换时间（如某周到另一教室 / 时段）
 *   AddExtra —— 某周一节临时课（如讲座 / 班会）
 *
 * 调课记录按周生效，原始课表仍然完整保留；课表退出后重进也不会丢。
 */
@Serializable
sealed class ScheduleAdjustment {
    abstract val week: Int

    @Serializable
    data class Cancel(
        val stableKey: String,
        override val week: Int,
    ) : ScheduleAdjustment()

    @Serializable
    data class Move(
        val stableKey: String,
        override val week: Int,
        val newDay: Int,
        val newStartPeriod: Int,
        val newEndPeriod: Int,
        val newPlace: String = "",
    ) : ScheduleAdjustment()

    @Serializable
    data class AddExtra(
        override val week: Int,
        val name: String,
        val place: String = "",
        val teacher: String = "",
        val dayOfWeek: Int,
        val startPeriod: Int,
        val endPeriod: Int,
    ) : ScheduleAdjustment()

    /** 生成一次性 CourseBlock（仅那一周） */
    fun toCourseBlock(original: CourseBlock): CourseBlock {
        val w = week // 在 sealed class 上下文取，避免 when 智能转换后父类成员解析丢失
        return when (this) {
            is Cancel -> original.copy(weeks = original.weeks - w)
            is Move -> original.copy(
                dayOfWeek = newDay,
                startPeriod = newStartPeriod,
                endPeriod = newEndPeriod,
                place = newPlace.ifBlank { original.place },
                weeks = listOf(w),
                weeksText = "临时调课（第${w}周）",
            )
            is AddExtra -> CourseBlock(
                name = name,
                place = place,
                teacher = teacher,
                campus = original.campus,
                dayOfWeek = dayOfWeek,
                startPeriod = startPeriod,
                endPeriod = endPeriod,
                weeks = listOf(w),
                weeksText = "临时课（第${w}周）",
                className = original.className,
            )
        }
    }
}

/**
 * 默认作息（1–11 节），取自广西电力职业技术学院官方课表作息。
 * 第 7 节 16:10–16:50 与第 8 节 16:51–17:30 之间仅 1 分钟，经产品负责人 2027-01-02 确认属校方实际作息，并非笔误。
 * 如有不同校区 / 特殊安排，用户可在「我的 → 课表设置 → 上课时间」中自行修改。
 */
fun defaultPeriodTimes(): List<PeriodTime> = listOf(
    PeriodTime(1, 8, 30, 9, 10),
    PeriodTime(2, 9, 20, 10, 0),
    PeriodTime(3, 10, 20, 11, 0),
    PeriodTime(4, 11, 10, 11, 50),
    PeriodTime(5, 14, 30, 15, 10),
    PeriodTime(6, 15, 20, 16, 0),
    PeriodTime(7, 16, 10, 16, 50),
    PeriodTime(8, 16, 51, 17, 30),
    PeriodTime(9, 19, 40, 20, 20),
    PeriodTime(10, 20, 30, 21, 10),
    PeriodTime(11, 21, 20, 22, 0),
)

fun validPeriodTimes(periods: List<PeriodTime>): Boolean = periods.isNotEmpty() &&
    periods.size <= 20 && periods.map { it.period } == (1..periods.size).toList() &&
    runCatching {
        periods.all { it.start < it.end } && periods.zipWithNext().all { (before, after) -> before.end <= after.start }
    }.getOrDefault(false)

// A prior untouched default (including old versions that stored a copy).
internal val legacyDefaultPeriods = listOf(
    PeriodTime(1, 8, 0, 8, 40),
    PeriodTime(2, 8, 45, 9, 25),
    PeriodTime(3, 9, 35, 10, 15),
    PeriodTime(4, 10, 25, 11, 5),
    PeriodTime(5, 11, 10, 11, 50),
    PeriodTime(6, 14, 30, 15, 10),
    PeriodTime(7, 15, 15, 15, 55),
    PeriodTime(8, 16, 5, 16, 45),
    PeriodTime(9, 16, 50, 17, 30),
    PeriodTime(10, 19, 30, 20, 10),
    PeriodTime(11, 20, 15, 20, 55),
    PeriodTime(12, 21, 5, 21, 45),
)
