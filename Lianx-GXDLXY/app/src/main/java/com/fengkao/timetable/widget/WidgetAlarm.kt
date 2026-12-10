package com.fengkao.timetable.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** A display refresh waits for the next minute or state boundary without waking a sleeping device. */
internal object WidgetAlarm {
    const val ACTION_TICK = "com.fengkao.timetable.widget.ALARM_TICK"

    fun scheduleNext(context: Context, target: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
                alarms.setExact(AlarmManager.RTC, target, pending)
            } else {
                alarms.set(AlarmManager.RTC, target, pending)
            }
        } catch (_: SecurityException) {
            alarms.set(AlarmManager.RTC, target, pending)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 42, Intent(context, WidgetEventsReceiver::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
