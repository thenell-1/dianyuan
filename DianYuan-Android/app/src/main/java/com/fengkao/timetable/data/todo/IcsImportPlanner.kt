package com.fengkao.timetable.data.todo

import java.time.LocalDate

/**
 * P2-06：ICS 导入计划（纯函数）。
 *
 * 按勾选顺序展开事件，达到总上限后立即停止，不预先构建超大列表；
 * 返回的条数就是界面显示与实际写入的条数，`truncated` 为 true 时提示用户超出部分不导入。
 */
object IcsImportPlanner {
    const val MAX_PER_EVENT = 60
    const val MAX_TOTAL = 200

    data class PlannedOccurrence(
        val eventIndex: Int,
        val event: IcsCalendar.IcsEvent,
        val startMillis: Long,
        val endMillis: Long,
    )

    data class ImportPlan(
        val occurrences: List<PlannedOccurrence>,
        val truncated: Boolean,
    )

    fun plan(
        events: List<IcsCalendar.IcsEvent>,
        selected: Set<Int>,
        today: LocalDate,
        maxPerEvent: Int = MAX_PER_EVENT,
        maxTotal: Int = MAX_TOTAL,
    ): ImportPlan {
        val out = ArrayList<PlannedOccurrence>()
        var truncated = false
        for (i in events.indices) {
            if (i !in selected) continue
            val remaining = maxTotal - out.size
            if (remaining <= 0) {
                truncated = true
                break
            }
            val event = events[i]
            // 多展开 1 条用于判断是否被总量截断；per-event 上限仍保留
            val limit = minOf(maxPerEvent, remaining + 1)
            val occurrences = event.expandOccurrences(today, maxCount = limit)
            if (occurrences.size > remaining) {
                truncated = true
                occurrences.take(remaining).forEach { out += PlannedOccurrence(i, event, it.first, it.second) }
                break
            }
            occurrences.forEach { out += PlannedOccurrence(i, event, it.first, it.second) }
        }
        return ImportPlan(out, truncated)
    }
}
