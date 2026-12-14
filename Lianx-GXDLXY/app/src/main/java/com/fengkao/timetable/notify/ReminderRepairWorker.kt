package com.fengkao.timetable.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * 课前提醒兜底：每 15 分钟重排一次闹钟。
 * 即使进程被清理或某次闹钟广播被系统丢弃，也能在一个周期内自动恢复，不再依赖单条闹钟链。
 */
class ReminderRepairWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        ClassReminders.reschedule(applicationContext)
        return Result.success()
    }
}

object ReminderRepairScheduler {
    private const val NAME = "class_reminder_repair"

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderRepairWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
