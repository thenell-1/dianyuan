package com.fengkao.timetable.ui.tools

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.fengkao.timetable.MainActivity
import com.fengkao.timetable.R
import com.fengkao.timetable.TimetableApp
import com.fengkao.timetable.data.CampusSchedule
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.ClassSlot
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.notify.ClassReminders
import com.fengkao.timetable.notify.NoteReminders
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class HydrationSettings(val enabled: Boolean = false, val start: Int = 480, val end: Int = 1320,
    val interval: Int = 90, val quietInClass: Boolean = true)

internal fun hydrationAfter(now: LocalDateTime, settings: HydrationSettings,
    classesOn: (LocalDate) -> List<ClassSlot>): LocalDateTime? {
    if (!settings.enabled || settings.interval !in 15..360 || settings.start !in 0..1438 ||
        settings.end !in (settings.start + 1)..1439) return null
    for (offset in 0L..2L) {
        val date = now.toLocalDate().plusDays(offset)
        val anchor = date.atStartOfDay()
        val deadline = anchor.plusMinutes(settings.end.toLong())
        val classes = if (settings.quietInClass) classesOn(date) else emptyList()
        val next = (settings.start..settings.end step settings.interval).asSequence()
            .map { minute -> delayUntilClassEnds(anchor.plusMinutes(minute.toLong()), classes) }
            .filter { it > now && it <= deadline }.minOrNull()
        if (next != null) return next
    }
    return null
}

private fun delayUntilClassEnds(proposed: LocalDateTime, classes: List<ClassSlot>): LocalDateTime {
    var at = proposed
    for (slot in classes.sortedBy { it.start }) {
        if (at >= slot.start && at < slot.end) at = slot.end
    }
    return at
}

internal data class FocusSession(val endWall: Long, val endElapsed: Long, val boot: Int,
    val duration: Long, val label: String) {
    fun remaining(context: Context): Long = if (boot >= 0 && boot == bootCount(context))
        endElapsed - SystemClock.elapsedRealtime() else endWall - System.currentTimeMillis()
}

private fun bootCount(context: Context): Int = Settings.Global.getInt(context.contentResolver, "boot_count", -1)

internal object CampusToolAlarms {
    private const val Water = "io.dongdian.timetable.HYDRATION"
    private const val Focus = "io.dongdian.timetable.FOCUS"
    private const val Stamp = "alarm_stamp"
    private const val Channel = "campus_tools"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val focusLock = Any()
    private fun prefs(context: Context) = context.getSharedPreferences("campus_tool_alarms", Context.MODE_PRIVATE)

    fun hydration(context: Context): HydrationSettings = prefs(context).let {
        HydrationSettings(it.getBoolean("enabled", false), it.getInt("start", 480), it.getInt("end", 1320),
            it.getInt("interval", 90), it.getBoolean("quiet", true))
    }

    fun saveHydration(context: Context, settings: HydrationSettings) {
        prefs(context).edit().putBoolean("enabled", settings.enabled).putInt("start", settings.start)
            .putInt("end", settings.end).putInt("interval", settings.interval)
            .putBoolean("quiet", settings.quietInClass).apply()
        reschedule(context)
    }

    fun hydrationGoal(context: Context): Int = prefs(context).getInt("water_goal", 8).coerceIn(4, 16)
    fun saveHydrationGoal(context: Context, goal: Int) {
        prefs(context).edit().putInt("water_goal", goal.coerceIn(4, 16)).apply()
        com.fengkao.timetable.widget.WidgetUpdater.requestUpdateAll(context)
    }

    fun glasses(context: Context, date: LocalDate): Int = prefs(context).getInt("water_$date", 0)
    fun drink(context: Context, date: LocalDate): Int {
        val updated = (glasses(context, date) + 1).coerceAtMost(99)
        val prefs = prefs(context)
        val keepFrom = "water_${date.minusDays(30)}"
        val edit = prefs.edit().putInt("water_$date", updated)
        prefs.all.keys.filter { it.startsWith("water_") && it < keepFrom }.forEach { edit.remove(it) }
        edit.apply()
        com.fengkao.timetable.widget.WidgetUpdater.requestUpdateAll(context)
        return updated
    }

    fun undoDrink(context: Context, date: LocalDate): Int {
        val updated = (glasses(context, date) - 1).coerceAtLeast(0)
        prefs(context).edit().putInt("water_$date", updated).apply()
        com.fengkao.timetable.widget.WidgetUpdater.requestUpdateAll(context)
        return updated
    }

    fun focus(context: Context): FocusSession? {
        val p = prefs(context)
        val wall = p.getLong("focus_wall", 0)
        if (wall == 0L) return null
        return FocusSession(wall, p.getLong("focus_elapsed", 0), p.getInt("focus_boot", -1),
            p.getLong("focus_duration", 1), p.getString("focus_label", "").orEmpty())
    }

    fun startFocus(context: Context, minutes: Int, task: String?): FocusSession = synchronized(focusLock) {
        val duration = minutes.coerceIn(1, 180) * 60_000L
        FocusSession(System.currentTimeMillis() + duration, SystemClock.elapsedRealtime() + duration,
            bootCount(context), duration, task.orEmpty().take(150)).also {
            prefs(context).edit().putLong("focus_wall", it.endWall).putLong("focus_elapsed", it.endElapsed)
                .putInt("focus_boot", it.boot).putLong("focus_duration", it.duration).putString("focus_label", it.label).apply()
            reschedule(context)
        }
    }

    fun stopFocus(context: Context) {
        synchronized(focusLock) { clearFocus(context) }
        reschedule(context)
    }

    private fun clearFocus(context: Context) {
        prefs(context).edit().remove("focus_wall").remove("focus_elapsed").remove("focus_boot")
            .remove("focus_duration").remove("focus_label").apply()
    }

    fun reschedule(context: Context) = dispatch(context.applicationContext, null) {}

    fun dispatch(context: Context, intent: Intent?, done: () -> Unit) {
        scope.launch {
            try {
                lock.withLock {
                    synchronized(focusLock) { updateFocus(context) }
                    updateWater(context, intent?.takeIf { it.action == Water }?.getLongExtra(Stamp, 0L))
                }
            } finally { done() }
        }
    }

    private fun updateFocus(context: Context) {
        val session = focus(context)
        if (session == null) {
            cancel(context, Focus)
            return
        }
        val remaining = session.remaining(context)
        if (remaining <= 0) {
            clearFocus(context)
            cancel(context, Focus)
            if (remaining >= -3_600_000) notify(context, 8212, "专注完成", "起来活动一下，休息片刻。")
            return
        }
        schedule(context, Focus, AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + remaining, session.endWall)
    }

    private suspend fun updateWater(context: Context, fired: Long?) {
        val settings = hydration(context)
        if (!settings.enabled) {
            cancel(context, Water)
            return
        }
        val container = (context as TimetableApp).container
        val now = LocalDateTime.now(CampusZone)
        val preferred = TermCalculator.autoTerm(now.toLocalDate())
        val saved = container.cache.load(preferred) ?: container.cache.load()
        val calendar = CampusSchedule(saved?.let { TermSpec(it.xnm, it.term) } ?: preferred, container.settings.first(), saved)
        val current = now.atZone(CampusZone).toInstant().toEpochMilli()
        val p = prefs(context)
        val expected = p.getLong("water_next", 0L)
        if (fired != null && fired == expected && current - fired in 0L..3_600_000L) {
            val delayed = if (settings.quietInClass) delayUntilClassEnds(now, calendar.classesOn(now.toLocalDate())) else now
            if (delayed > now) {
                val time = delayed.atZone(CampusZone).toInstant().toEpochMilli()
                p.edit().putLong("water_next", time).apply()
                schedule(context, Water, AlarmManager.RTC_WAKEUP, time, time)
                return
            }
            notify(context, 8213, "该喝水啦", "休息一下，喝口水。")
        }
        // Keep a due alarm when another event (for example focus completion) arrives first.
        if (fired == null && expected > 0 && current - expected in 0L..60_000L) return
        val next = hydrationAfter(now, settings, calendar::classesOn)
        if (next == null) {
            cancel(context, Water)
            return
        }
        val time = next.atZone(CampusZone).toInstant().toEpochMilli()
        p.edit().putLong("water_next", time).apply()
        schedule(context, Water, AlarmManager.RTC_WAKEUP, time, time)
    }

    private fun pending(context: Context, action: String, flags: Int, stamp: Long = 0) =
        PendingIntent.getBroadcast(context, if (action == Water) 8213 else 8212,
            Intent(context, CampusToolAlarmReceiver::class.java).setAction(action).putExtra(Stamp, stamp),
            flags or PendingIntent.FLAG_IMMUTABLE)

    private fun cancel(context: Context, action: String) {
        val manager = context.getSystemService(AlarmManager::class.java)
        pending(context, action, PendingIntent.FLAG_NO_CREATE)?.let { manager.cancel(it); it.cancel() }
        if (action == Water) prefs(context).edit().remove("water_next").apply()
    }

    private fun schedule(context: Context, action: String, type: Int, at: Long, stamp: Long) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val alarm = pending(context, action, PendingIntent.FLAG_UPDATE_CURRENT, stamp) ?: return
        try {
            if (ClassReminders.exactAllowed(context)) manager.setExactAndAllowWhileIdle(type, at, alarm)
            else manager.setAndAllowWhileIdle(type, at, alarm)
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(type, at, alarm)
        }
    }

    private fun notify(context: Context, id: Int, title: String, text: String) {
        if (!NoteReminders.canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(Channel, "校园工具提醒", NotificationManager.IMPORTANCE_DEFAULT))
        val pending = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(id, NotificationCompat.Builder(context, Channel)
            .setSmallIcon(R.drawable.ic_stat_notice).setContentTitle(title).setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(pending).setAutoCancel(true).build())
    }
}

class CampusToolAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CampusToolAlarms.dispatch(context.applicationContext, intent, pending::finish)
    }
}
