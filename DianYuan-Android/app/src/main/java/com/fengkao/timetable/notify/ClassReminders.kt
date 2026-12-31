package com.fengkao.timetable.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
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
    private const val Tag = "ClassReminders"
    private const val Tick = "io.dongdian.timetable.CLASS_REMINDER"
    private const val When = "epoch_millis"
    /**
     * 渠道 ID 带 v2：Android 8+ 渠道创建后铃声/重要级别不可由应用修改，
     * 老渠道（dongdian_class）曾被系统记为静音/无振动，必须换新 ID 重建。
     */
    private const val Channel = "dongdian_class_v2"
    private const val LegacyChannel = "dongdian_class"

    /** 一次预排未来多条提醒：某一条被厂商省电策略丢弃时，后续提醒仍然有效。 */
    private const val BATCH = 6
    private const val RC_BASE = 8111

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
                Log.d(Tag, "tick received, scheduled=$scheduled action=${intent.action}")
                lock.withLock { update(context.applicationContext, scheduled) }
            } finally {
                finished()
            }
        }
    }

    private fun pending(context: Context, slot: Int, whenMillis: Long?): PendingIntent? {
        val intent = Intent(context, ClassReminderReceiver::class.java).setAction(Tick)
        if (whenMillis != null) intent.putExtra(When, whenMillis)
        val flags = if (whenMillis == null) {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(context, RC_BASE + slot, intent, flags)
    }

    private fun cancelAll(manager: AlarmManager, context: Context) {
        for (slot in 0 until BATCH) {
            pending(context, slot, null)?.let {
                manager.cancel(it)
                it.cancel()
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
        if (scheduled != null) {
            val at = Instant.ofEpochMilli(scheduled).atZone(CampusZone).toLocalDateTime()
            if (at <= now && at >= now.minusHours(2)) {
                val events = calendar.nextReminders(at.minusNanos(1)).filter { it.whenAt == at }
                Log.d(Tag, "due events at $at: ${events.size}")
                events.forEachIndexed { index, event -> notify(context, event, index) }
            }
        }
        cancelAll(manager, context)
        val upcoming = calendar.upcomingReminders(now, BATCH)
        if (upcoming.isEmpty()) {
            Log.d(Tag, "no upcoming reminders")
            return
        }
        upcoming.forEachIndexed { index, event ->
            val time = event.whenAt.atZone(CampusZone).toInstant().toEpochMilli()
            val alarm = pending(context, index, time) ?: return@forEachIndexed
            try {
                if (exactAllowed(context)) {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm)
                } else {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm)
                }
            } catch (_: SecurityException) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm)
            }
            Log.d(Tag, "scheduled #$index ${event.kind} ${event.slot.course.name} at ${event.whenAt}")
        }
    }

    /** 显式写入系统默认提示音、振动与锁屏可见，避免厂商默认把渠道建成静音。 */
    internal fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val sound = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
        val attrs = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(Channel, "上课提醒", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "课前提醒、上课时刻与早八提醒"
            setSound(sound, attrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 150, 300)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
        // 老渠道已不可修改，直接删除，避免系统通知设置里出现两个同名开关
        nm.deleteNotificationChannel(LegacyChannel)
    }

    /** 渠道是否被系统调成静音/无振动（无法检测厂商应用级静音，仅作提示依据）。 */
    internal fun channelSilent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        val channel = nm.getNotificationChannel(Channel) ?: return true
        return channel.importance < NotificationManager.IMPORTANCE_HIGH ||
            channel.sound == null || !channel.shouldVibrate()
    }

    private fun notify(context: Context, event: ClassReminder, index: Int) {
        if (!NoteReminders.canNotify(context)) {
            Log.w(Tag, "notification blocked: permission or switch disabled")
            return
        }
        ensureChannel(context)
        val course = event.slot.course
        val where = course.place.ifBlank { "教室待定" }
        val heading = when (event.kind) {
            ClassReminderKind.Before -> "${event.minutesBefore.coerceAtLeast(1)} 分钟后上课"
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
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).build()
        val posted = runCatching { NotificationManagerCompat.from(context).notify(8200 + index, n) }
        Log.d(Tag, "notify ${course.name} posted=${posted.isSuccess} err=${posted.exceptionOrNull()?.message}")
    }

    /** 发送一条带提示音的测试通知，用于确认渠道、权限与后台限制是否正常。 */
    fun notifyTest(context: Context) {
        if (!NoteReminders.canNotify(context)) {
            Log.w(Tag, "test notification blocked: permission or switch disabled")
            return
        }
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, 8299,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, Channel)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle("测试提醒 · 课前通知已就绪")
            .setContentText("看到这条通知并听到提示音，说明提醒配置正常")
            .setContentIntent(open).setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).build()
        val posted = runCatching { NotificationManagerCompat.from(context).notify(8299, n) }
        Log.d(Tag, "test notification posted=${posted.isSuccess} err=${posted.exceptionOrNull()?.message}")
    }
}

class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        ClassReminders.handle(context, intent) { pending.finish() }
    }
}
