package com.fengkao.timetable.data.todo

import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.model.PeriodTime
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

@Serializable
enum class TodoCategory(val label: String) {
    TODO("待办"),
    ACTIVITY("活动截止"),
    EXAM("考试"),
}

/**
 * 统一本机事项：覆盖日常待办、群通知活动截止、以及带起止时间段和课表映射的考试备考提醒。
 */
@Serializable
data class CampusTodo(
    val id: String,
    val title: String,
    val detail: String = "",
    val category: TodoCategory = TodoCategory.TODO,
    val courseName: String = "",
    /** 截止时刻或考试开始时刻（毫秒）；null 表示无明确截止时间的随手待办 */
    val deadlineMillis: Long? = null,
    /** 考试或事项结束时刻（毫秒）；考试未填时默认按开始后 2 小时展示 */
    val endTimeMillis: Long? = null,
    /** 提醒提前分钟数：-1 表示不提醒，0 表示准点提醒，120 表示提前 2 小时，1440 表示提前 1 天 */
    val remindLeadMinutes: Int = 60,
    /** 实际触发提醒的毫秒时间戳 */
    val remindAtMillis: Long? = null,
    /** 已发送提醒的时间戳，避免备考提前提醒触发后重复刷屏 */
    val remindedAt: Long = 0L,
    /** 按教学周创建的考试/事项记录周次与星期（1=周一..7=周日） */
    val examWeek: Int? = null,
    val examDayOfWeek: Int? = null,
    val done: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val location: String = "",
    val dailyReminderMinute: Int? = null,
) {
    val deadlineDate: LocalDate?
        get() = deadlineMillis?.let {
            Instant.ofEpochMilli(it).atZone(CampusZone).toLocalDate()
        }

    val effectiveEndMillis: Long?
        get() {
            val start = deadlineMillis ?: return null
            val explicit = endTimeMillis?.takeIf { it > start }
            if (explicit != null) return explicit
            return if (category == TodoCategory.EXAM) start + 120L * 60_000L else null
        }

    private fun dailyReminderOn(date: LocalDate): Long? {
        val minute = dailyReminderMinute?.takeIf { it in 0..1439 } ?: return null
        return millisOf(date, minute / 60, minute % 60)
    }

    fun nextReminderAfter(now: Long): Long? {
        if (done) return null
        if (dailyReminderMinute == null) return remindAtMillis?.takeIf { it > maxOf(now, remindedAt) }
        val deadline = deadlineMillis ?: return null
        val after = maxOf(now, remindedAt, createdAt)
        val date = Instant.ofEpochMilli(after).atZone(CampusZone).toLocalDate()
        val today = dailyReminderOn(date) ?: return null
        val next = if (today > after) today else dailyReminderOn(date.plusDays(1))
        return next?.takeIf { it <= deadline }
    }

    fun reminderDue(now: Long): Boolean {
        if (done || (deadlineMillis != null && now - deadlineMillis > 60_000L)) return false
        if (dailyReminderMinute == null) return remindAtMillis?.let { it > remindedAt && it <= now } == true
        val deadline = deadlineMillis ?: return false
        val date = Instant.ofEpochMilli(now).atZone(CampusZone).toLocalDate()
        val target = dailyReminderOn(date) ?: return false
        return target <= minOf(now, deadline) && target > maxOf(remindedAt, createdAt)
    }

    fun isOverdue(nowMillis: Long): Boolean =
        !done && (effectiveEndMillis ?: deadlineMillis)?.let { it < nowMillis } == true

    fun isUrgent(nowMillis: Long): Boolean =
        !done && deadlineMillis != null && deadlineMillis >= nowMillis &&
            (deadlineMillis - nowMillis) <= 24L * 3_600_000L

    fun timeRangeText(): String {
        val startMs = deadlineMillis ?: return ""
        val startZdt = Instant.ofEpochMilli(startMs).atZone(CampusZone)
        val startStr = startZdt.format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
        val endMs = effectiveEndMillis ?: return startStr
        val endZdt = Instant.ofEpochMilli(endMs).atZone(CampusZone)
        val endStr = endZdt.format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
        return "$startStr–$endStr"
    }

    fun formattedDeadline(): String {
        val ms = deadlineMillis ?: return "未设截止时间"
        val zdt = Instant.ofEpochMilli(ms).atZone(CampusZone)
        val dayStr = zdt.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA))
        val timeStr = timeRangeText()
        val weekPrefix = if (examWeek != null && examDayOfWeek != null) {
            "第${examWeek}周${weekdayShort(examDayOfWeek)} · "
        } else {
            ""
        }
        return "$weekPrefix$dayStr $timeStr"
    }

    fun reminderSummary(): String {
        val daily = dailyReminderMinute
        if (daily != null && daily in 0..1439) {
            return "每天 %02d:%02d 提醒".format(daily / 60, daily % 60)
        }
        return when {
            remindLeadMinutes < 0 || remindAtMillis == null -> "不提醒"
            remindLeadMinutes == 0 -> if (category == TodoCategory.EXAM) "开考时提醒" else "到点提醒"
            else -> "${leadLabel(remindLeadMinutes)}提醒"
        }
    }

    /** 计算考试在课表网格中覆盖的节次范围（1..periodTimes.size）。 */
    fun overlappingPeriods(periodTimes: List<PeriodTime>): IntRange {
        if (periodTimes.isEmpty()) return 1..2
        val startMs = deadlineMillis ?: return 1..2
        val endMs = effectiveEndMillis ?: (startMs + 90L * 60_000L)
        val startTime = Instant.ofEpochMilli(startMs).atZone(CampusZone).toLocalTime()
        val endRaw = Instant.ofEpochMilli(endMs).atZone(CampusZone).toLocalTime()
        val endTime = if (endRaw > startTime) endRaw else LocalTime.of(23, 59)

        val matched = periodTimes.filter { pt ->
            pt.end > startTime && pt.start < endTime
        }
        if (matched.isNotEmpty()) {
            return matched.minOf { it.period }..matched.maxOf { it.period }
        }
        val nearest = periodTimes.minBy { pt ->
            abs(pt.start.toSecondOfDay() - startTime.toSecondOfDay())
        }.period
        val last = (nearest + 1).coerceAtMost(periodTimes.maxOf { it.period })
        return nearest..last
    }

    fun countdownText(nowMillis: Long): String {
        val ms = deadlineMillis ?: return ""
        if (done) return "已完成"
        val endMs = effectiveEndMillis
        if (category == TodoCategory.EXAM && endMs != null && nowMillis in ms..endMs) {
            return "正在考试"
        }
        val diff = ms - nowMillis
        if (diff <= 0L) {
            val overdueHours = (-diff) / 3_600_000L
            return if (overdueHours < 24L) {
                if (category == TodoCategory.EXAM) "已开考" else "已截止"
            } else {
                "已过 ${overdueHours / 24L} 天"
            }
        }
        val minutes = (diff + 59_999L) / 60_000L
        if (minutes < 60L) return "剩 ${minutes} 分钟"
        val hours = minutes / 60L
        if (hours < 24L) {
            val remMin = minutes % 60L
            return if (remMin == 0L || hours >= 6L) "剩 ${hours} 小时" else "剩 ${hours} 小时 ${remMin} 分钟"
        }
        val nowDate = Instant.ofEpochMilli(nowMillis).atZone(CampusZone).toLocalDate()
        val targetDate = Instant.ofEpochMilli(ms).atZone(CampusZone).toLocalDate()
        val days = ChronoUnit.DAYS.between(nowDate, targetDate).coerceAtLeast(1L)
        return when {
            days == 1L -> "明天${if (category == TodoCategory.EXAM) "考试" else "截止"}"
            days == 2L -> "后天${if (category == TodoCategory.EXAM) "考试" else "截止"}"
            else -> "剩 ${days} 天"
        }
    }

    companion object {
        fun computeRemindAt(deadlineMillis: Long?, leadMinutes: Int): Long? {
            if (deadlineMillis == null || leadMinutes < 0) return null
            return deadlineMillis - leadMinutes * 60_000L
        }

        fun dateForTeachingWeek(termStart: LocalDate, week: Int, dayOfWeek: Int): LocalDate =
            termStart.plusWeeks((week - 1).coerceAtLeast(0).toLong())
                .plusDays((dayOfWeek.coerceIn(1, 7) - 1).toLong())

        fun millisOf(date: LocalDate, hour: Int, minute: Int): Long =
            LocalDateTime.of(date.year, date.month, date.dayOfMonth, hour.coerceIn(0, 23), minute.coerceIn(0, 59))
                .atZone(CampusZone)
                .toInstant()
                .toEpochMilli()

        fun weekdayShort(dayOfWeek: Int): String = when (dayOfWeek) {
            1 -> "周一"
            2 -> "周二"
            3 -> "周三"
            4 -> "周四"
            5 -> "周五"
            6 -> "周六"
            else -> "周日"
        }

        fun leadLabel(leadMinutes: Int): String = when {
            leadMinutes < 0 -> "不提醒"
            leadMinutes == 0 -> "准点"
            leadMinutes < 60 -> "提前 ${leadMinutes} 分钟"
            leadMinutes % 1440 == 0 -> "提前 ${leadMinutes / 1440} 天"
            leadMinutes % 60 == 0 -> "提前 ${leadMinutes / 60} 小时"
            else -> "提前 ${leadMinutes / 60}小时${leadMinutes % 60}分"
        }

        fun sortComparator(nowMillis: Long): Comparator<CampusTodo> = Comparator { a, b ->
            if (a.done != b.done) return@Comparator if (a.done) 1 else -1
            val aOver = a.isOverdue(nowMillis)
            val bOver = b.isOverdue(nowMillis)
            if (aOver != bOver) return@Comparator if (aOver) 1 else -1
            val aDead = a.deadlineMillis ?: Long.MAX_VALUE
            val bDead = b.deadlineMillis ?: Long.MAX_VALUE
            val cmp = aDead.compareTo(bDead)
            if (cmp != 0) cmp else b.updatedAt.compareTo(a.updatedAt)
        }
    }
}
