package com.fengkao.timetable.widget

import android.content.Context
import android.content.res.Configuration
import com.fengkao.timetable.R

internal enum class WidgetStyle(
    val label: String,
    val provider: Class<out BaseWidgetProvider>,
    val columns: Int,
    val rows: Int,
    val layout: Int,
) {
    VerticalDay("竖版课表", WidgetVerticalDayProvider::class.java, 2, 3, R.layout.widget_glass_vertical_day),
    Today("今日课程", Widget2x2Provider::class.java, 2, 2, R.layout.widget_glass_small),
    Near("近日课程", Widget4x2Provider::class.java, 4, 2, R.layout.widget_glass_near),
    Week("一周课程", Widget4x4Provider::class.java, 4, 4, R.layout.widget_glass_week),
    Focus("日视图", WidgetDayFocusProvider::class.java, 4, 2, R.layout.widget_glass_focus),
}

internal data class WidgetAppearance(
    val opacity: Int = 79,
    val theme: String = "system",
    val weather: Boolean = true,
) {
    fun dark(context: Context): Boolean = when (theme) {
        "dark" -> true
        "light" -> false
        else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    fun save(context: Context) {
        store(context).edit().putInt("opacity", opacity).putString("theme", theme)
            .putBoolean("weather", weather).apply()
        WidgetUpdater.requestUpdateAll(context)
    }

    companion object {
        private fun store(context: Context) = context.getSharedPreferences("widget_appearance", Context.MODE_PRIVATE)

        fun load(context: Context): WidgetAppearance {
            val prefs = store(context)
            return WidgetAppearance(
                prefs.getInt("opacity", 79).coerceIn(55, 92),
                prefs.getString("theme", "system") ?: "system",
                prefs.getBoolean("weather", true),
            )
        }
    }
}
