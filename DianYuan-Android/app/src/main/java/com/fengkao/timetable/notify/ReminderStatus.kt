package com.fengkao.timetable.notify

import android.content.Context
import android.media.AudioManager
import android.os.PowerManager

/** 从系统读取提醒可用性的真实状态（P1-05）。 */
object ReminderStatus {
    fun facts(context: Context, anyReminderEnabled: Boolean): ReminderFacts {
        val audio = context.getSystemService(AudioManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        return ReminderFacts(
            anyReminderEnabled = anyReminderEnabled,
            notificationAllowed = NoteReminders.canNotify(context),
            channelSilent = ClassReminders.channelSilent(context),
            // 响铃模式正常才认为系统未静音；勿扰模式另由通知渠道/系统拦截，页面提示用户确认
            ringerNormal = audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL,
            exactAllowed = ClassReminders.exactAllowed(context),
            ignoringBattery = power?.isIgnoringBatteryOptimizations(context.packageName) == true,
        )
    }
}
