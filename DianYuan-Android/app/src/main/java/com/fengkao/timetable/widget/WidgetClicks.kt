package com.fengkao.timetable.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.fengkao.timetable.MainActivity
import com.fengkao.timetable.data.TermSpec

object WidgetClicks {
    const val ACTION_OPEN_COURSE = "com.fengkao.timetable.widget.OPEN_COURSE"
    const val ACTION_OPEN_WEEK = "com.fengkao.timetable.widget.OPEN_WEEK"
    const val ACTION_OPEN_DAY = "com.fengkao.timetable.widget.OPEN_DAY"
    internal const val ACTION_VDAY_PREV = "com.fengkao.timetable.widget.VDAY_PREV"
    internal const val ACTION_VDAY_NEXT = "com.fengkao.timetable.widget.VDAY_NEXT"
    internal const val ACTION_VDAY_TODAY = "com.fengkao.timetable.widget.VDAY_TODAY"
    const val EXTRA_COURSE_KEY = "com.fengkao.timetable.widget.EXTRA_COURSE_KEY"
    private const val Year = "widget_year"
    private const val Semester = "widget_semester"
    private const val Flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun term(intent: Intent): TermSpec? {
        val year = intent.getIntExtra(Year, 0)
        val semester = intent.getIntExtra(Semester, 0)
        return if (year in 2000..2099 && semester in 1..3) TermSpec(year, semester) else null
    }

    fun openApp(context: Context): PendingIntent = openWeek(context, null)
    fun openWeek(context: Context, term: TermSpec?): PendingIntent = activity(context, ACTION_OPEN_WEEK, term, null)
    fun openDay(context: Context, term: TermSpec?): PendingIntent = activity(context, ACTION_OPEN_DAY, term, null)

    fun openCourse(context: Context, courseKey: String, term: TermSpec? = null): PendingIntent =
        activity(context, ACTION_OPEN_COURSE, term, courseKey)

    private fun activity(context: Context, action: String, term: TermSpec?, key: String?): PendingIntent {
        val data = Uri.Builder().scheme("timetable").authority(context.packageName).appendPath(action)
        if (term != null) data.appendQueryParameter("term", "${term.xnm}-${term.term}")
        if (key != null) data.appendQueryParameter("course", key)
        val intent = Intent(context, MainActivity::class.java).setAction(action).setData(data.build())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (term != null) intent.putExtra(Year, term.xnm).putExtra(Semester, term.term)
        if (key != null) intent.putExtra(EXTRA_COURSE_KEY, key)
        return PendingIntent.getActivity(context, 1001, intent, Flags)
    }

    internal fun vdayPrev(context: Context, widgetId: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        widgetId + 30_000,
        Intent(context, WidgetEventsReceiver::class.java).setAction(ACTION_VDAY_PREV)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
        Flags,
    )

    internal fun vdayNext(context: Context, widgetId: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        widgetId + 40_000,
        Intent(context, WidgetEventsReceiver::class.java).setAction(ACTION_VDAY_NEXT)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
        Flags,
    )

    internal fun vdayToday(context: Context, widgetId: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        widgetId + 50_000,
        Intent(context, WidgetEventsReceiver::class.java).setAction(ACTION_VDAY_TODAY)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
        Flags,
    )
}
