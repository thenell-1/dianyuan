package com.fengkao.timetable.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews

internal object WidgetPinning {
    const val Pinned = "io.dongdian.timetable.widget.PINNED"

    fun request(context: Context, style: WidgetStyle, preview: RemoteViews? = null): Boolean = try {
        val manager = AppWidgetManager.getInstance(context)
        val callback = PendingIntent.getBroadcast(
            context,
            style.ordinal + 1200,
            Intent(context, WidgetEventsReceiver::class.java).setAction(Pinned),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val extras = preview?.let { Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, it) } }
        manager != null && manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(context, style.provider), extras, callback)
    } catch (_: RuntimeException) {
        false
    }
}
