package com.fengkao.timetable.data

import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.ScheduleAdjustment

/**
 * 临时调课规则的唯一应用入口。
 *
 * 输入必须是「整张课表」（含自排课）而不是某一天的分组：
 * `Move` 是跨日操作，只有先在整周集合上应用，再按目标星期过滤，
 * 周视图、日视图、下一节课、上课提醒与桌面组件才会得到一致结果。
 */
object ScheduleAdjustments {

    /** 应用当周全部调课规则（Cancel 删除 / Move 替换 / AddExtra 追加），返回调整后的整周课程。 */
    fun apply(
        courses: List<CourseBlock>,
        adjustments: List<ScheduleAdjustment>,
        week: Int,
    ): List<CourseBlock> {
        val out = courses.filter { it.coversWeek(week) }.toMutableList()
        val adj = adjustments.filter { it.week == week }
        if (adj.isEmpty()) return out
        adj.filterIsInstance<ScheduleAdjustment.Cancel>().forEach { c ->
            out.removeAll { it.stableKey == c.stableKey }
        }
        adj.filterIsInstance<ScheduleAdjustment.Move>().forEach { m ->
            val idx = out.indexOfFirst { it.stableKey == m.stableKey }
            if (idx >= 0) out[idx] = m.toCourseBlock(out[idx])
        }
        adj.filterIsInstance<ScheduleAdjustment.AddExtra>().forEach { e ->
            out += e.toCourseBlock(week)
        }
        return out
    }

    /** AddExtra 生成的临时课卡片（仅当周生效）。 */
    fun ScheduleAdjustment.AddExtra.toCourseBlock(week: Int): CourseBlock = CourseBlock(
        name = name,
        place = place,
        teacher = teacher,
        campus = "",
        dayOfWeek = dayOfWeek,
        startPeriod = startPeriod,
        endPeriod = endPeriod,
        weeks = listOf(week),
        weeksText = "临时课（第${week}周）",
        className = "tmp_adj_${week}_${dayOfWeek}",
    )

    /**
     * 是否为「同一条调课目标」——仅用于新增时覆盖旧规则，避免重复添加。
     * - Cancel / Move 按 stableKey 匹配；
     * - AddExtra 按完整字段匹配（名称+星期+起止节次+地点+教师），
     *   不同时间/地点/名称的多次加课必须共存；
     * - 三种类型互不误伤。
     */
    fun isSameTarget(a: ScheduleAdjustment, b: ScheduleAdjustment): Boolean {
        if (a.week != b.week) return false
        return when {
            a is ScheduleAdjustment.Cancel && b is ScheduleAdjustment.Cancel -> a.stableKey == b.stableKey
            a is ScheduleAdjustment.Move && b is ScheduleAdjustment.Move -> a.stableKey == b.stableKey
            a is ScheduleAdjustment.AddExtra && b is ScheduleAdjustment.AddExtra ->
                a.name == b.name && a.dayOfWeek == b.dayOfWeek &&
                    a.startPeriod == b.startPeriod && a.endPeriod == b.endPeriod &&
                    a.place == b.place && a.teacher == b.teacher
            else -> false
        }
    }

    /** 新增或覆盖同目标规则，其余规则原样保留。 */
    fun upsert(existing: List<ScheduleAdjustment>, adj: ScheduleAdjustment): List<ScheduleAdjustment> =
        existing.filterNot { isSameTarget(it, adj) } + adj
}
