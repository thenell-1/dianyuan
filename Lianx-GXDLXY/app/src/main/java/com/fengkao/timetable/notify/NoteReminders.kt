package com.fengkao.timetable.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fengkao.timetable.MainActivity
import com.fengkao.timetable.R
import com.fengkao.timetable.data.local.CampusTodoStore
import com.fengkao.timetable.data.local.CourseNoteStore
import com.fengkao.timetable.data.model.CourseNote
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.data.todo.TodoCategory

/**
 * 课程笔记与课表待办 / 活动截止 / 备考提醒的统一精确闹钟。
 *
 * 不用 WorkManager：它的最小周期是 15 分钟，而待办与笔记提醒是分钟级时刻，
 * 只能靠 AlarmManager 精确闹钟。每次增删改都整批重排，只留最近一条未来提醒，
 * 到点后由 [NoteReminderReceiver] 发通知并把下一条排上。
 */
object NoteReminders {

    const val CHANNEL_ID = "note_reminders"
    const val ACTION_OPEN_NOTES = "com.fengkao.timetable.OPEN_COURSE_NOTES"
    const val ACTION_OPEN_TODOS = "com.fengkao.timetable.OPEN_CAMPUS_TODOS"
    const val EXTRA_COURSE = "com.fengkao.timetable.EXTRA_NOTE_COURSE"

    private const val RC_ALARM = 7301
    private const val NOTIFY_ID = 7302
    private const val RC_NOTIFY = 7303
    private const val NOTIFY_TODO_ID = 7304
    private const val RC_NOTIFY_TODO = 7305

    /** 取消旧闹钟，按「未完成 + 未到点」的最近一条笔记或待办重排。 */
    fun reschedule(
        context: Context,
        notes: List<CourseNote>? = null,
        todos: List<CampusTodo>? = null,
    ) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = alarmIntent(app)
        am.cancel(pi)
        val noteList = notes ?: CourseNoteStore(app).all()
        val todoList = todos ?: CampusTodoStore(app).all()
        val now = System.currentTimeMillis()
        val nextNoteAt = noteList
            .asSequence()
            .filter { !it.done && it.remindAt != null && it.remindAt > now }
            .mapNotNull { it.remindAt }
            .minOrNull()
        val nextTodoAt = todoList
            .asSequence()
            .mapNotNull { it.nextReminderAfter(now) }
            .minOrNull()
        val target = listOfNotNull(nextNoteAt, nextTodoAt).minOrNull() ?: return
        runCatching {
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi)
            }
        }
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(alarmIntent(app))
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "待办、备考与笔记提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "课表待办、活动截止、备考倒计时与课堂笔记提醒"
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** 到点发课程笔记通知：单条给足正文，多条合并成一句。 */
    fun notifyDue(context: Context, due: List<CourseNote>) {
        if (due.isEmpty() || !canNotify(context)) return
        ensureChannel(context)
        val first = due.first()
        val title = if (due.size == 1) {
            "${first.course} · ${first.kind.label}提醒"
        } else {
            "${due.size} 条课程提醒"
        }
        val text = first.content.ifBlank { first.kind.label }.replace('\n', ' ')
        val bigText = due.take(3).joinToString("\n") { note ->
            "· ${note.course}：${note.content.ifBlank { note.kind.label }.replace('\n', ' ')}"
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_NOTES
            putExtra(EXTRA_COURSE, first.course)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            RC_NOTIFY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFY_ID, notification) }
    }

    /** 到点发课表待办 / 活动截止 / 备考提醒通知。 */
    fun notifyDueTodos(context: Context, due: List<CampusTodo>, nowMillis: Long) {
        if (due.isEmpty() || !canNotify(context)) return
        ensureChannel(context)
        val first = due.first()
        val title = if (due.size == 1) {
            when (first.category) {
                TodoCategory.EXAM -> "备考提醒 · ${first.title}（${first.countdownText(nowMillis)}）"
                TodoCategory.ACTIVITY -> "截止提醒 · ${first.title}"
                TodoCategory.TODO -> "待办提醒 · ${first.title}"
            }
        } else {
            "${due.size} 项提醒"
        }
        val singleBody = listOf(first.formattedDeadline(), first.location, first.detail)
            .filter { it.isNotBlank() && it != "未设截止时间" }
            .joinToString(" · ")
            .ifBlank { "查看待办" }
        val bigText = due.take(4).joinToString("\n") { item ->
            "· [${item.category.label}] ${item.title}（${item.countdownText(nowMillis)}）"
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_TODOS
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            RC_NOTIFY_TODO,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle(title)
            .setContentText(singleBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFY_TODO_ID, notification) }
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            RC_ALARM,
            Intent(context, NoteReminderReceiver::class.java)
                .setAction(NoteReminderReceiver.ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

/** 闹钟到点：先发现在该提醒的笔记和待办，再把下一条排上。 */
class NoteReminderReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TICK = "com.fengkao.timetable.NOTE_REMINDER_TICK"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val noteStore = CourseNoteStore(app)
        val todoStore = CampusTodoStore(app)
        val notes = noteStore.all()
        val todos = todoStore.all()
        if (intent.action != ACTION_TICK) {
            NoteReminders.reschedule(app, notes, todos)
            return
        }
        val now = System.currentTimeMillis()
        val dueNotes = notes.filter { !it.done && it.remindAt != null && (it.remindAt ?: 0L) <= now + 60_000L }
        if (dueNotes.isNotEmpty()) NoteReminders.notifyDue(app, dueNotes)

        val dueTodos = todos.filter { it.reminderDue(now) }
        if (dueTodos.isNotEmpty()) {
            NoteReminders.notifyDueTodos(app, dueTodos, now)
            todoStore.markReminded(dueTodos.mapTo(HashSet()) { it.id }, now)
        }
        NoteReminders.reschedule(app, notes, todoStore.all())
    }
}
