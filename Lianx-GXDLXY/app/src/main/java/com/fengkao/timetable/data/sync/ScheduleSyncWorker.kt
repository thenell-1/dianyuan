package com.fengkao.timetable.data.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fengkao.timetable.BuildConfig
import com.fengkao.timetable.R
import com.fengkao.timetable.TimetableApp
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.notify.ClassReminders
import com.fengkao.timetable.notify.NoteReminders
import com.fengkao.timetable.ui.import.NationalImportActivity
import com.fengkao.timetable.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * 课表自动同步调度。
 *
 * 用周期任务而不是固定闹钟：WorkManager 会把执行时间分散在 flex 窗口内，
 * 天然带一点随机抖动，也更容易被系统合并调度，减少对教务服务器的压力。
 */
internal object ScheduleSyncScheduler {

    private const val WORK_NAME = "schedule_auto_sync"

    /** 允许 WorkManager 在周期末尾 90 分钟内挑时间执行，避免每天同一秒抓取 */
    private const val FLEX_MINUTES = 90L

    /**
     * @param update true 时按最新间隔重排（设置变更用）；false 时只在任务不存在时入队，
     *               避免每次打开 App 都重置周期、把后台任务一直往后推。
     */
    suspend fun ensureScheduled(context: Context, update: Boolean = false) {
        if (BuildConfig.BUILD_TYPE == "demo") return
        val settings = (context.applicationContext as? TimetableApp)
            ?.container?.settings?.first() ?: return
        if (!settings.autoSyncEnabled) {
            cancel(context)
            return
        }
        val request = PeriodicWorkRequestBuilder<ScheduleSyncWorker>(
            settings.syncIntervalDays.toLong(), TimeUnit.DAYS,
            FLEX_MINUTES, TimeUnit.MINUTES,
        )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        val policy = if (update) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, policy, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

class ScheduleSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TimetableApp ?: return Result.success()
        val settings = app.container.settings.first()
        if (!settings.autoSyncEnabled) {
            ScheduleSyncScheduler.cancel(applicationContext)
            return Result.success()
        }
        if (BuildConfig.BUILD_TYPE == "demo") return Result.success()

        // 教务 8:00–9:00、12:00–13:00 是选课/查询高峰：先退避，30 分钟后再试。
        if (isScheduleSyncPeak(LocalDateTime.now(CampusZone)) && runAttemptCount < 2) {
            return Result.retry()
        }

        // 刚同步或刚尝试过就不再打扰教务（周期任务首次入队会立即执行）
        val lastAttempt = maxOf(settings.scheduleSyncedAt, settings.scheduleSyncTriedAt)
        if (lastAttempt > 0 && System.currentTimeMillis() - lastAttempt < MIN_GAP_MS) {
            return Result.success()
        }

        val hasSchedule = withContext(Dispatchers.IO) { app.container.cache.load() != null }
        if (!hasSchedule) return Result.success()

        return when (val outcome = ScheduleSyncEngine.sync(applicationContext)) {
            is SyncOutcome.Success -> {
                WidgetUpdater.requestUpdateAll(applicationContext)
                ClassReminders.reschedule(applicationContext)
                Result.success()
            }

            SyncOutcome.NotLoggedIn -> {
                ScheduleSyncNotifier.loginExpired(applicationContext)
                Result.success()
            }

            is SyncOutcome.Failed -> {
                // 只对网络类瞬时故障重试一次；登录过期、接口错误、解析失败不重试，
                // 避免后台反复请求教务造成「一直失败、一直重试」的连锁问题。
                if (outcome.retryable && runAttemptCount < 1) Result.retry() else Result.success()
            }
        }
    }

    private companion object {
        /** 与上一次同步至少间隔 6 小时，避免前台同步后周期任务立刻重复抓取 */
        val MIN_GAP_MS: Long = TimeUnit.HOURS.toMillis(6)
    }
}

/** 教务高峰：避开整点前后的查询高峰 */
internal fun isScheduleSyncPeak(now: LocalDateTime): Boolean =
    now.hour == 8 || now.hour == 12

/** 登录态失效通知：点一下回到教务导入页，重新登录后每日同步自动恢复 */
internal object ScheduleSyncNotifier {

    private const val CHANNEL_ID = "schedule_sync"
    private const val NOTIFICATION_ID = 9301

    fun loginExpired(context: Context) {
        if (!NoteReminders.canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "课表自动同步", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, NationalImportActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle("教务登录已过期")
            .setContentText("点此重新登录一次，之后会自动恢复每日同步")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }
}
