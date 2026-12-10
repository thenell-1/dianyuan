package com.fengkao.timetable.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fengkao.timetable.MainActivity
import com.fengkao.timetable.R
import com.fengkao.timetable.TimetableApp
import com.fengkao.timetable.data.CampusSchedule
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.ClassReminder
import com.fengkao.timetable.data.ClassReminderKind
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.widget.WidgetClicks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDateTime

object ClassReminders {
    private const val Tick = "io.dongdian.timetable.CLASS_REMINDER"
    private const val When = "epoch_millis"
    private const val Channel = "dongdian_class"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    fun exactAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun reschedule(context: Context) {
        scope.launch { lock.withLock { update(context.applicationContext, null) } }
    }

    internal fun handle(context: Context, intent: Intent, finished: () -> Unit) {
        scope.launch {
            try {
                val scheduled = intent.getLongExtra(When, 0L).takeIf { intent.action == Tick && it > 0 }
                lock.withLock { update(context.applicationContext, scheduled) }
            } finally {
                finished()
            }
        }
    }

    private suspend fun update(context: Context, scheduled: Long?) {
        val app = context as TimetableApp
        val now = LocalDateTime.now(CampusZone)
        val preferred = TermCalculator.autoTerm(now.toLocalDate())
        val cache = app.container.cache
        val snapshot = cache.load(preferred) ?: cache.load()
        val term = snapshot?.let { TermSpec(it.xnm, it.term) } ?: preferred
        val calendar = CampusSchedule(term, app.container.settings.first(), snapshot)
        val manager = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context, 8111, Intent(context, ClassReminderReceiver::class.java).setAction(Tick),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (scheduled != null) {
            val at = Instant.ofEpochMilli(scheduled).atZone(CampusZone).toLocalDateTime()
            if (at <= now && at >= now.minusHours(2)) {
                calendar.nextReminders(at.minusNanos(1)).filter { it.whenAt == at }
                    .forEachIndexed { index, event -> notify(context, event, index) }
            }
        }
        val next = calendar.nextReminders(now).firstOrNull()
        if (next == null) {
            pending?.let { manager.cancel(it); it.cancel() }
            return
        }
        val time = next.whenAt.atZone(CampusZone).toInstant().toEpochMilli()
        val alarm = PendingIntent.getBroadcast(
            context, 8111,
            Intent(context, ClassReminderReceiver::class.java).setAction(Tick).putExtra(When, time),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            if (exactAllowed(context)) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm)
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm)
        }
    }

    private fun notify(context: Context, event: ClassReminder, index: Int) {
        if (!NoteReminders.canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(Channel, "上课提醒", NotificationManager.IMPORTANCE_HIGH))
        val course = event.slot.course
        val where = course.place.ifBlank { "教室待定" }
        val heading = when (event.kind) {
            ClassReminderKind.Before -> "15 分钟后上课"
            ClassReminderKind.Start -> "现在上课"
            ClassReminderKind.Early -> "明天有早八"
        }
        val openCourse = PendingIntent.getActivity(
            context, 8140 + index,
            Intent(context, MainActivity::class.java).setAction(WidgetClicks.ACTION_OPEN_COURSE)
                .putExtra(WidgetClicks.EXTRA_COURSE_KEY, course.stableKey)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, Channel)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle("$where · $heading")
            .setContentText("${course.name} · ${event.slot.start.toLocalTime()}")
            .setContentIntent(openCourse).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).build()
        runCatching { NotificationManagerCompat.from(context).notify(8200 + index, n) }
    }
}

class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        ClassReminders.handle(context, intent) { pending.finish() }
    }
}
