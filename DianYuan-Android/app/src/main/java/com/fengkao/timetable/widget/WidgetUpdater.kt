package com.fengkao.timetable.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.widget.RemoteViews
import com.fengkao.timetable.R
import com.fengkao.timetable.TimetableApp
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.ui.tools.CampusToolAlarms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    private const val VDAY_PREFS = "widget_vday_offset"

    internal fun vdayOffset(context: Context, id: Int): Int {
        if (id <= 0) return 0
        val prefs = context.getSharedPreferences(VDAY_PREFS, Context.MODE_PRIVATE)
        val savedDay = prefs.getLong("day_$id", Long.MIN_VALUE)
        val todayEpoch = TermCalculator.today().toEpochDay()
        if (savedDay != todayEpoch) return 0
        return prefs.getInt("off_$id", 0).coerceIn(-7, 14)
    }

    internal suspend fun vdayShift(context: Context, id: Int, delta: Int) {
        if (id > 0) {
            val prefs = context.getSharedPreferences(VDAY_PREFS, Context.MODE_PRIVATE)
            val next = (vdayOffset(context, id) + delta).coerceIn(-7, 14)
            prefs.edit()
                .putLong("day_$id", TermCalculator.today().toEpochDay())
                .putInt("off_$id", next)
                .apply()
        }
        updateAll(context, enqueueWeather = false)
    }

    internal suspend fun vdayReset(context: Context, id: Int) {
        if (id > 0) {
            context.getSharedPreferences(VDAY_PREFS, Context.MODE_PRIVATE).edit()
                .putLong("day_$id", TermCalculator.today().toEpochDay())
                .putInt("off_$id", 0)
                .apply()
        }
        updateAll(context, enqueueWeather = false)
    }

    fun requestUpdateAll(context: Context) {
        scope.launch { updateAll(context.applicationContext) }
    }

    internal suspend fun updateAll(context: Context, enqueueWeather: Boolean = true) = lock.withLock {
        val manager = AppWidgetManager.getInstance(context) ?: return@withLock
        val ids = BaseWidgetProvider.providers.associateWith { manager.getAppWidgetIds(ComponentName(context, it)) }
        if (ids.values.all { it.isEmpty() }) {
            WidgetAlarm.cancel(context)
            return@withLock
        }
        val app = (context.applicationContext as TimetableApp).container
        val settings = app.settings.first()
        val now = LocalDateTime.now(CampusZone)
        val preferred = TermCalculator.autoTerm(now.toLocalDate())
        val schedule = app.cache.load(preferred) ?: app.cache.load()
        val term = schedule?.let { TermSpec(it.xnm, it.term) } ?: preferred
        val appearance = WidgetAppearance.load(context)
        val weather = app.weather.cached().takeIf { appearance.weather }
        val glass = CampusWidgetSnapshot.make(
            now,
            term,
            settings,
            schedule,
            weather,
        )
        val dark = appearance.dark(context)
        for ((cls, widgets) in ids) for (id in widgets) {
            val o = manager.getAppWidgetOptions(id)
            val size = WidgetSizing.resolve(
                o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
                o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
                o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
                context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
                cls != Widget2x2Provider::class.java,
            )
            val style = WidgetStyle.entries.first { it.provider == cls }
            val view = GlassWidgetRenderer.render(style, context, glass, dark, id, size.height, appearance.opacity)
            manager.updateAppWidget(id, view)
        }
        val next = minOf(glass.nextRefresh, now.plusMinutes(30))
        WidgetAlarm.scheduleNext(context, next.atZone(CampusZone).toInstant().toEpochMilli())
        val showsWeather = ids[Widget4x2Provider::class.java]?.isNotEmpty() == true ||
            ids[WidgetDayFocusProvider::class.java]?.isNotEmpty() == true ||
            ids[WidgetVerticalDayProvider::class.java]?.isNotEmpty() == true
        if (enqueueWeather && appearance.weather && showsWeather) {
            val remainingTtl = (weather?.savedAt ?: 0L) + 45 * 60_000L - System.currentTimeMillis()
            WidgetWeather.enqueue(context, remainingTtl)
        }
    }
}
