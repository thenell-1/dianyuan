package com.fengkao.timetable.widget

import com.fengkao.timetable.data.CampusSchedule
import com.fengkao.timetable.data.CampusWeather
import com.fengkao.timetable.data.ClassSlot
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseBlock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal data class CampusWidgetSnapshot(
    val term: TermSpec,
    val now: LocalDateTime,
    val monday: LocalDate,
    val week: Int?,
    val periods: Int,
    val days: Int,
    val weekly: List<CourseBlock>,
    val nameOverrides: Map<String, String>,
    val remaining: List<ClassSlot>,
    val highlighted: ClassSlot?,
    val inClass: Boolean,
    val minutes: Long?,
    val progress: Float,
    val weather: CampusWeather?,
    val nextRefresh: LocalDateTime,
    val totalToday: Int,
    val tomorrow: List<ClassSlot>,
    val periodStarts: List<String>,
    val todayAll: List<ClassSlot> = emptyList(),
    val daySlots: Map<Int, List<ClassSlot>> = emptyMap(),
    val firstDay: LocalDate = LocalDate.now(),
) {
    companion object {
        fun make(
            now: LocalDateTime,
            term: TermSpec,
            settings: AppSettings,
            snapshot: CachedSchedule?,
            weather: CampusWeather?,
        ): CampusWidgetSnapshot {
            val today = now.toLocalDate()
            val monday = today.with(DayOfWeek.MONDAY)
            val calendar = CampusSchedule(term, settings, snapshot)
            val active = calendar.currentClass(now)
            val next = calendar.nextClass(now)
            val focus = active ?: next
            val classes = calendar.classesOn(today)
            val week = if (today in calendar.firstDay..calendar.lastDay)
                TermCalculator.weekOf(calendar.firstDay, today) else null
            val weekCourses = (snapshot?.courses.orEmpty() + settings.customCoursesFor(term).map { it.toCourseBlock() })
                .filterNot { it.stableKey in settings.hiddenCourses }
            val courses = (if (week != null) {
                com.fengkao.timetable.data.ScheduleAdjustments.apply(weekCourses, settings.scheduleAdjustments, week)
            } else emptyList())
                .distinctBy { it.stableKey }
                .sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod }, { it.name }))
            val days = if (settings.showWeekend || courses.any { it.dayOfWeek > 5 }) 7 else 5
            val minutes = focus?.let {
                val seconds = Duration.between(now, if (active != null) it.end else it.start).seconds.coerceAtLeast(0)
                (seconds + 59) / 60
            }
            val progress = when {
                active != null -> Duration.between(now, active.end).seconds.toFloat() /
                    Duration.between(active.start, active.end).seconds.coerceAtLeast(1)
                next != null -> Duration.between(now, next.start).seconds / 1800f
                else -> 0f
            }.coerceIn(0f, 1f)
            val firstTick = now.plusMinutes(1).withSecond(0).withNano(0)
            val classTick = when {
                active != null -> minOf(active.end, firstTick)
                next == null -> null
                minutes != null && minutes <= 30 -> minOf(next.start, firstTick)
                next.start.toLocalDate() == today -> minOf(next.start.minusMinutes(30), now.plusMinutes(5))
                else -> next.start.minusMinutes(30)
            }
            val boundaries = listOf(
                today.plusDays(1).atStartOfDay(), today.atTime(LocalTime.of(6, 0)),
                today.atTime(com.fengkao.timetable.data.LunchStart), today.atTime(com.fengkao.timetable.data.LunchEnd),
                today.atTime(LocalTime.of(22, 0)),
            )
            return CampusWidgetSnapshot(
                term, now, monday, week,
                maxOf(settings.periodTimes().size, courses.maxOfOrNull { it.endPeriod } ?: 0),
                days, courses, settings.nameOverrides, classes.filter { it.end > now }, focus, active != null,
                minutes, progress, weather,
                (boundaries + listOfNotNull(classTick)).filter { it > now }.minOrNull() ?: firstTick,
                classes.size, calendar.classesOn(today.plusDays(1)), settings.periodTimes().map { it.startText() }, classes,
                (-7..14).associateWith { offset -> calendar.classesOn(today.plusDays(offset.toLong())) },
                calendar.firstDay,
            )
        }
    }
}
