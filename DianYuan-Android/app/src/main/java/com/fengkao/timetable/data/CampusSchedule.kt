package com.fengkao.timetable.data

import com.fengkao.timetable.data.holiday.HolidayData
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.ScheduleAdjustment
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

val CampusZone: ZoneId = ZoneId.of("Asia/Shanghai")
val LunchStart: LocalTime = LocalTime.of(11, 50)
val LunchEnd: LocalTime = LocalTime.of(14, 30)

data class ClassSlot(val course: CourseBlock, val start: LocalDateTime, val end: LocalDateTime)
enum class ClassReminderKind { Before, Start, Early }
data class ClassReminder(
    val kind: ClassReminderKind,
    val whenAt: LocalDateTime,
    val slot: ClassSlot,
    /** 课前提醒提前的分钟数（Start / Early 为 0） */
    val minutesBefore: Int = 0,
)

class CampusSchedule(
    val term: TermSpec,
    val settings: AppSettings,
    snapshot: CachedSchedule?,
) {
    val firstDay: LocalDate = settings.termStartFor(term, snapshot)
    val lastDay: LocalDate = firstDay.plusWeeks(settings.effectiveTermWeeks(snapshot).toLong()).minusDays(1)
    private val periods = settings.periodTimes().associateBy { it.period }
    private val courses = (snapshot?.courses.orEmpty() + settings.customCourses.map { it.toCourseBlock() })
        .filterNot { it.stableKey in settings.hiddenCourses }
        .groupBy { it.dayOfWeek }

    fun classesOn(day: LocalDate): List<ClassSlot> {
        if (day < firstDay || day > lastDay) return emptyList()
        // 法定假期不上课：日程、提醒、下一节课、桌面组件统一按这一处判断
        if (HolidayData.holidayOn(day) != null) return emptyList()
        val week = TermCalculator.weekOf(firstDay, day)
        val raw = courses[day.dayOfWeek.value].orEmpty().filter { it.coversWeek(week) }
        val adjusted = applyAdjustments(raw, week)
        return adjusted.mapNotNull { course ->
            val start = periods[course.startPeriod]?.start ?: return@mapNotNull null
            val end = periods[course.endPeriod]?.end ?: return@mapNotNull null
            ClassSlot(course, day.atTime(start), day.atTime(end))
        }.flatMap(::splitAcrossLunch).distinct().sortedBy { it.start }
    }

    /** 临时调课 merge：Cancel 删除 / Move 替换 / AddExtra 追加（独立于原始数据） */
    private fun applyAdjustments(raw: List<CourseBlock>, week: Int): List<CourseBlock> {
        val adj = settings.scheduleAdjustments.filter { it.week == week }
        if (adj.isEmpty()) return raw
        val out = raw.toMutableList()
        adj.filterIsInstance<ScheduleAdjustment.Cancel>().forEach { c -> out.retainAll { it.stableKey != c.stableKey } }
        adj.filterIsInstance<ScheduleAdjustment.Move>().forEach { m ->
            val idx = out.indexOfFirst { it.stableKey == m.stableKey }
            if (idx >= 0) out[idx] = m.toCourseBlock(out[idx])
        }
        adj.filterIsInstance<ScheduleAdjustment.AddExtra>().forEach { e ->
            out += CourseBlock(
                name = e.name, place = e.place, teacher = e.teacher, campus = "",
                dayOfWeek = e.dayOfWeek, startPeriod = e.startPeriod, endPeriod = e.endPeriod,
                weeks = listOf(week), weeksText = "临时课（第${week}周）",
                className = "tmp_adj_${week}_${e.dayOfWeek}",
            )
        }
        return out
    }

    private fun splitAcrossLunch(slot: ClassSlot): List<ClassSlot> {
        val endBeforeLunch = periods[4]?.end ?: return listOf(slot)
        val startAfterLunch = periods[5]?.start ?: return listOf(slot)
        if (slot.course.startPeriod > 4 || slot.course.endPeriod < 5 ||
            java.time.Duration.between(endBeforeLunch, startAfterLunch).toMinutes() < 30) return listOf(slot)
        val day = slot.start.toLocalDate()
        return listOf(slot.copy(end = day.atTime(endBeforeLunch)), slot.copy(start = day.atTime(startAfterLunch)))
    }

    fun firstEarlyClass(day: LocalDate): ClassSlot? = classesOn(day).firstOrNull { it.course.startPeriod <= 2 }

    fun currentClass(now: LocalDateTime): ClassSlot? =
        classesOn(now.toLocalDate()).firstOrNull { now >= it.start && now < it.end }

    fun nextClass(now: LocalDateTime): ClassSlot? {
        var day = maxOf(firstDay, now.toLocalDate())
        while (day <= lastDay) {
            classesOn(day).firstOrNull { it.start > now }?.let { return it }
            day = day.plusDays(1)
        }
        return null
    }

    fun remindersFor(day: LocalDate): List<ClassReminder> = buildList {
        for (slot in classesOn(day)) {
            if (settings.remindBefore) {
                val lead = settings.remindBeforeMinutes.coerceIn(1, 120)
                add(ClassReminder(ClassReminderKind.Before, slot.start.minusMinutes(lead.toLong()), slot, lead))
            }
            if (settings.remindAtStart) add(ClassReminder(ClassReminderKind.Start, slot.start, slot))
        }
        if (settings.remindEarly) firstEarlyClass(day.plusDays(1))?.let { slot ->
            add(ClassReminder(ClassReminderKind.Early, day.atTime(22, 0), slot))
        }
    }

    fun nextReminders(after: LocalDateTime): List<ClassReminder> {
        if (!settings.remindBefore && !settings.remindAtStart && !settings.remindEarly) return emptyList()
        var day = maxOf(after.toLocalDate().minusDays(1), firstDay.minusDays(1))
        while (day <= lastDay.plusDays(1)) {
            // 早八提醒排在前一晚 22:00，跨天，所以要多看一天。
            val pending = (remindersFor(day) + remindersFor(day.plusDays(1)))
                .filter { it.whenAt.toLocalDate() == day && it.whenAt > after }
            val soonest = pending.minOfOrNull { it.whenAt }
            if (soonest != null) return pending.filter { it.whenAt == soonest }
            day = day.plusDays(1)
        }
        return emptyList()
    }

    /** 按时间顺序返回未来提醒（最多 limit 条），用于批量预排闹钟，避免单条链断裂后提醒永久失效。 */
    fun upcomingReminders(after: LocalDateTime, limit: Int): List<ClassReminder> {
        if (limit <= 0) return emptyList()
        if (!settings.remindBefore && !settings.remindAtStart && !settings.remindEarly) return emptyList()
        val out = ArrayList<ClassReminder>()
        var day = maxOf(after.toLocalDate().minusDays(1), firstDay.minusDays(1))
        while (day <= lastDay.plusDays(1)) {
            out += (remindersFor(day) + remindersFor(day.plusDays(1)))
                .filter { it.whenAt.toLocalDate() == day && it.whenAt > after }
            if (out.size >= limit) break
            day = day.plusDays(1)
        }
        return out.sortedBy { it.whenAt }.take(limit)
    }
}
