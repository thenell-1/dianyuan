package com.fengkao.timetable.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

abstract class BaseWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle,
    ) = refresh(context)

    override fun onDisabled(context: Context) {
        if (!anyBound(context)) WidgetAlarm.cancel(context)
        else WidgetUpdater.requestUpdateAll(context)
    }

    private fun refresh(context: Context) {
        val result = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetUpdater.updateAll(app)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        internal val providers get() = WidgetStyle.entries.map { it.provider }
        fun anyBound(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context) ?: return false
            return providers.any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
        }
    }
}

class Widget2x2Provider : BaseWidgetProvider()
class Widget4x2Provider : BaseWidgetProvider()
class Widget4x4Provider : BaseWidgetProvider()
class WidgetDayFocusProvider : BaseWidgetProvider()
class WidgetVerticalDayProvider : BaseWidgetProvider()

class WidgetEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
                when {
                    intent.action == WidgetClicks.ACTION_VDAY_PREV -> WidgetUpdater.vdayShift(app, id, -1)
                    intent.action == WidgetClicks.ACTION_VDAY_NEXT -> WidgetUpdater.vdayShift(app, id, 1)
                    intent.action == WidgetClicks.ACTION_VDAY_TODAY -> WidgetUpdater.vdayReset(app, id)
                    else -> WidgetUpdater.updateAll(app)
                }
            } finally {
                result.finish()
            }
        }
    }
}
