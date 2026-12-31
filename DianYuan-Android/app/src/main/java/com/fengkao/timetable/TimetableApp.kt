package com.fengkao.timetable

import android.app.Application
import android.content.Context
import com.fengkao.timetable.data.dongdian.DongdianImportRepository
import com.fengkao.timetable.data.local.CampusTodoStore
import com.fengkao.timetable.data.local.CourseChangeStore
import com.fengkao.timetable.data.local.GradeCache
import com.fengkao.timetable.data.local.ScheduleCache
import com.fengkao.timetable.data.local.SettingsStore

/** 手工依赖容器（规模小，不引入 Hilt） */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val settings = SettingsStore(appContext)
    internal val weather = com.fengkao.timetable.data.CampusWeatherRepository(appContext)
    val cache = ScheduleCache(appContext)
    internal val grades = GradeCache(appContext)
    internal val dongdian = DongdianImportRepository(cache)
    val changes = CourseChangeStore(appContext)
    val todos = CampusTodoStore(appContext)
    internal val update = com.fengkao.timetable.data.update.AppUpdateRepository(appContext)
}

class TimetableApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.fengkao.timetable.security.AppSecurityGuard.verify(this)
        container = AppContainer(this)
        // Clean up the periodic job and notification channel left by older versions.
        val upgrade = getSharedPreferences("integration_cleanup", Context.MODE_PRIVATE)
        if (!upgrade.getBoolean("legacy_notice_removed", false)) {
            val work = androidx.work.WorkManager.getInstance(this).cancelUniqueWork("xuexitong_notice_poll")
            work.result.addListener({
                if (runCatching { work.result.get() }.isSuccess) {
                    getSystemService(android.app.NotificationManager::class.java)
                        ?.deleteNotificationChannel("xuexitong_notices")
                    upgrade.edit().putBoolean("legacy_notice_removed", true).apply()
                }
            }, androidx.core.content.ContextCompat.getMainExecutor(this))
        }
        // 启动即重建提醒渠道（新渠道显式带铃声/振动，并清理旧静音渠道）
        runCatching { com.fengkao.timetable.notify.ClassReminders.ensureChannel(this) }
        runCatching { com.fengkao.timetable.notify.NoteReminders.ensureChannel(this) }
        Thread { runCatching { com.fengkao.timetable.notify.NoteReminders.reschedule(this) } }.start()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        com.fengkao.timetable.widget.WidgetUpdater.requestUpdateAll(this)
    }
}
