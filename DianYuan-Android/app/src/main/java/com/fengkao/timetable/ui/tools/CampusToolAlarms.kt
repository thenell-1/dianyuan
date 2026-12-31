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
import com.fengkao.timetable.notify.ClassReminders
import com.fengkao.timetable.notify.NoteReminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class FocusSession(val endWall: Long, val endElapsed: Long, val boot: Int,
    val duration: Long, val label: String) {
    fun remaining(context: Context): Long = if (boot >= 0 && boot == bootCount(context))
        endElapsed - SystemClock.elapsedRealtime() else endWall - System.currentTimeMillis()
}

private fun bootCount(context: Context): Int = Settings.Global.getInt(context.contentResolver, "boot_count", -1)

/** 番茄专注闹钟：日程页待办「专注」入口复用，只负责专注计时与到点提醒。 */
internal object CampusToolAlarms {
    private const val Focus = "io.dongdian.timetable.FOCUS"
    private const val Channel = "campus_tools"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val focusLock = Any()
    private fun prefs(context: Context) = context.getSharedPreferences("campus_tool_alarms", Context.MODE_PRIVATE)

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

    fun reschedule(context: Context) = dispatch(context.applicationContext) {}

    fun dispatch(context: Context, done: () -> Unit) {
        scope.launch {
            try {
                lock.withLock { synchronized(focusLock) { updateFocus(context) } }
            } finally { done() }
        }
    }

    private fun updateFocus(context: Context) {
        val session = focus(context)
        if (session == null) {
            cancel(context)
            return
        }
        val remaining = session.remaining(context)
        if (remaining <= 0) {
            clearFocus(context)
            cancel(context)
            if (remaining >= -3_600_000) notify(context, 8212, "专注完成", "起来活动一下，休息片刻。")
            return
        }
        schedule(context, AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + remaining, session.endWall)
    }

    private fun pending(context: Context, flags: Int) =
        PendingIntent.getBroadcast(context, 8212,
            Intent(context, CampusToolAlarmReceiver::class.java).setAction(Focus),
            flags or PendingIntent.FLAG_IMMUTABLE)

    private fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java)
        pending(context, PendingIntent.FLAG_NO_CREATE)?.let { manager.cancel(it); it.cancel() }
    }

    private fun schedule(context: Context, type: Int, at: Long, stamp: Long) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val alarm = pending(context, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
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
        CampusToolAlarms.dispatch(context.applicationContext, pending::finish)
    }
}
