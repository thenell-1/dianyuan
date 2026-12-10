package com.fengkao.timetable.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.widget.RemoteViews
import com.fengkao.timetable.R
import com.fengkao.timetable.data.ClassSlot
import com.fengkao.timetable.data.TermCalculator
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal object GlassWidgetRenderer {
    private val shortDay = DateTimeFormatter.ofPattern("M/d")

    fun render(
        style: WidgetStyle,
        context: Context,
        data: CampusWidgetSnapshot,
        dark: Boolean,
        id: Int,
        height: Int,
        opacity: Int,
    ): RemoteViews = when (style) {
        WidgetStyle.VerticalDay -> verticalDay(context, data, dark, id, height, opacity)
        WidgetStyle.Today -> focus(context, data, dark, id, opacity, small = true)
        WidgetStyle.Near -> near(context, data, dark, id, height, opacity)
        WidgetStyle.Week -> week(context, data, dark, id, height, opacity)
        WidgetStyle.Focus -> focus(context, data, dark, id, opacity, small = false)
    }

    private fun verticalDay(
        context: Context,
        data: CampusWidgetSnapshot,
        dark: Boolean,
        id: Int,
        height: Int,
        opacity: Int,
    ): RemoteViews {
        val colors = Colors(dark)
        val view = RemoteViews(context.packageName, R.layout.widget_glass_vertical_day)
        view.setImageViewResource(R.id.widget_glass_fill, if (dark) R.drawable.widget_glass_night else R.drawable.widget_glass_day)
        view.setInt(R.id.widget_glass_fill, "setImageAlpha", opacity * 255 / 100)

        val offset = WidgetUpdater.vdayOffset(context, id)
        val targetDate = data.now.toLocalDate().plusDays(offset.toLong())
        val slots = data.daySlots[offset] ?: if (offset == 0) data.todayAll.ifEmpty { data.remaining } else emptyList()

        val targetWeek = TermCalculator.weekOf(data.firstDay, targetDate).takeIf { it in 1..30 } ?: data.week
        view.text(R.id.widget_vday_week, targetWeek?.let { "第 $it 周" } ?: "课程表", colors.ink)
        val weatherLabel = data.weather?.label
            ?: "${targetDate.format(shortDay)} 周${"一二三四五六日"[targetDate.dayOfWeek.value - 1]}"
        view.text(R.id.widget_vday_weather, weatherLabel, colors.secondary)

        val relTag = when (offset) {
            -1 -> "昨天"
            0 -> "今天"
            1 -> "明天"
            2 -> "后天"
            3 -> "大后天"
            else -> if (offset > 0) "${offset}天后" else "${-offset}天前"
        }
        val dateText = "$relTag · ${targetDate.format(shortDay)} 周${"一二三四五六日"[targetDate.dayOfWeek.value - 1]}" +
            if (offset != 0) " (回今天)" else ""
        view.text(R.id.widget_vday_date, dateText, if (offset == 0) colors.secondary else colors.blue)
        view.text(R.id.widget_vday_prev, "‹", colors.blue)
        view.text(R.id.widget_vday_next, "›", colors.blue)

        val safeId = if (id > 0) id else 998
        view.setOnClickPendingIntent(R.id.widget_vday_prev, WidgetClicks.vdayPrev(context, safeId))
        view.setOnClickPendingIntent(R.id.widget_vday_next, WidgetClicks.vdayNext(context, safeId))
        view.setOnClickPendingIntent(
            R.id.widget_vday_date,
            if (offset != 0) WidgetClicks.vdayToday(context, safeId) else WidgetClicks.openDay(context, data.term),
        )

        val cardBgs = if (dark) intArrayOf(
            R.drawable.widget_vcard_blue_night,
            R.drawable.widget_vcard_yellow_night,
            R.drawable.widget_vcard_green_night,
            R.drawable.widget_vcard_purple_night,
        ) else intArrayOf(
            R.drawable.widget_vcard_blue_day,
            R.drawable.widget_vcard_yellow_day,
            R.drawable.widget_vcard_green_day,
            R.drawable.widget_vcard_purple_day,
        )
        val cardInks = if (dark) intArrayOf(
            0xFF93C5FD.toInt(),
            0xFFFCD34D.toInt(),
            0xFF6EE7B7.toInt(),
            0xFFD8B4FE.toInt(),
        ) else intArrayOf(
            0xFF1557D0.toInt(),
            0xFFA85800.toInt(),
            0xFF0D7A52.toInt(),
            0xFF732AD8.toInt(),
        )

        val dayClick = WidgetClicks.openDay(context, data.term)
        view.setOnClickPendingIntent(android.R.id.background, dayClick)
        view.removeAllViews(R.id.widget_vday_list)

        if (slots.isEmpty()) {
            view.setViewVisibility(R.id.widget_vday_list, View.GONE)
            view.setViewVisibility(R.id.widget_vday_empty, View.VISIBLE)
            view.text(R.id.widget_vday_empty, "${relTag}暂无课程安排", colors.secondary)
            return view
        }

        view.setViewVisibility(R.id.widget_vday_list, View.VISIBLE)
        view.setViewVisibility(R.id.widget_vday_empty, View.GONE)

        val maxCards = when {
            height >= 340 -> 5
            height in 1..220 -> 3
            else -> 4
        }
        slots.take(maxCards).forEachIndexed { idx, slot ->
            val item = RemoteViews(context.packageName, R.layout.widget_glass_vertical_item)
            val paletteIdx = idx % cardBgs.size
            item.setInt(R.id.widget_vday_card, "setBackgroundResource", cardBgs[paletteIdx])
            val ink = cardInks[paletteIdx]
            item.text(R.id.widget_vday_course_title,
                WidgetText.shortName(WidgetText.cleanName(slot.course.name), data.nameOverrides), ink)
            val timeRange = "${slot.start.toLocalTime()}–${slot.end.toLocalTime()}"
            val meta = if (slot.course.place.isNotBlank()) "${slot.course.place} • $timeRange" else timeRange
            item.text(R.id.widget_vday_course_meta, meta, ink)
            item.setOnClickPendingIntent(
                R.id.widget_vday_card,
                WidgetClicks.openCourse(context, slot.course.stableKey, data.term),
            )
            view.addView(R.id.widget_vday_list, item)
        }
        return view
    }

    private fun header(data: CampusWidgetSnapshot, showWeather: Boolean): String = buildList {
        add("${data.now.format(shortDay)} 周${"一二三四五六日"[data.now.dayOfWeek.value - 1]}")
        data.week?.takeIf { showWeather }?.let { add("第 ${it} 周") }
        data.weather?.takeIf { showWeather }?.let { add(it.label) }
    }.joinToString(" · ")

    private fun focus(
        context: Context,
        data: CampusWidgetSnapshot,
        dark: Boolean,
        id: Int,
        opacity: Int,
        small: Boolean,
    ): RemoteViews {
        val colors = Colors(dark)
        val view = RemoteViews(context.packageName, if (small) R.layout.widget_glass_small else R.layout.widget_glass_focus)
        val today = data.now.toLocalDate()
        val nowSlot = data.highlighted?.takeIf { it.start.toLocalDate() == today }
        val slot = nowSlot ?: if (small) null else data.tomorrow.firstOrNull()
        val preview = nowSlot == null && !small
        paintCard(context, view, data, colors, id, opacity)
        view.text(R.id.widget_focus_header, header(data, !small), colors.secondary)
        val heading = slot?.course?.name ?: if (small && data.totalToday > 0) "今日课程已结束" else if (preview) "明天没有课程" else "今天没有课程"
        view.text(R.id.widget_focus_title, heading, colors.ink)
        val place = slot?.course?.let {
            if (small) it.place
            else listOf(it.place.takeIf(String::isNotBlank)?.let { p -> "⌖ $p" }, it.teacher.takeIf(String::isNotBlank)).filterNotNull().joinToString(" · ")
        }
        view.optional(R.id.widget_focus_place, place, colors.secondary)
        view.optional(R.id.widget_focus_times, slot?.let {
            (if (preview) "明日 · " else "") + "${it.start.toLocalTime()}–${it.end.toLocalTime()}"
        }, colors.blue)
        view.setInt(R.id.widget_focus_stripe, "setBackgroundColor", colors.accentFor(slot?.course?.name))
        val day = WidgetClicks.openDay(context, data.term)
        view.text(
            R.id.widget_focus_footer,
            if (small) "今日共 ${data.totalToday} 门 ›"
            else if (preview) "明日共 ${data.tomorrow.size} 门课 ›" else "今日还有 ${data.remaining.size} 门课 ›",
            colors.blue,
        )
        view.setOnClickPendingIntent(android.R.id.background, day)
        view.setOnClickPendingIntent(R.id.widget_focus_footer, day)
        view.setOnClickPendingIntent(R.id.widget_focus_card, slot?.let { WidgetClicks.openCourse(context, it.course.stableKey, data.term) } ?: day)
        if (!small) {
            view.text(R.id.widget_shortcut, "↗", colors.blue)
            view.setOnClickPendingIntent(R.id.widget_shortcut, day)
            view.text(R.id.widget_focus_period, slot?.course?.let {
                if (it.startPeriod == it.endPeriod) it.startPeriod.toString() else "${it.startPeriod}/${it.endPeriod}"
            } ?: "—", colors.blue)
            if (nowSlot != null && data.minutes != null) {
                view.setViewVisibility(R.id.widget_focus_ring, View.VISIBLE)
                view.setImageViewBitmap(R.id.widget_focus_ring, ring(context, clockLabel(data.minutes), data.progress, colors))
            }
        }
        return view
    }

    private fun near(
        context: Context,
        data: CampusWidgetSnapshot,
        dark: Boolean,
        id: Int,
        height: Int,
        opacity: Int,
    ): RemoteViews {
        val colors = Colors(dark)
        val view = RemoteViews(context.packageName, R.layout.widget_glass_near)
        paintCard(context, view, data, colors, id, opacity)
        view.text(R.id.widget_focus_header, header(data, true), colors.secondary)
        val early = data.tomorrow.any { it.course.startPeriod <= 2 }
        view.text(R.id.widget_near_today_title, "今天 · 剩余 ${data.remaining.size}", colors.blue)
        view.text(R.id.widget_near_tomorrow_title, "明天 · ${data.tomorrow.size} 门" + if (early) "  早八" else "", colors.blue)
        val maxRows = if (height >= 165) 3 else 2
        fun fill(target: Int, slots: List<ClassSlot>) {
            view.removeAllViews(target)
            for (slot in slots.take(maxRows)) {
                val row = RemoteViews(context.packageName, R.layout.widget_glass_today_row)
                row.text(R.id.widget_row_title,
                    "${slot.start.toLocalTime()} · ${WidgetText.shortName(WidgetText.cleanName(slot.course.name), data.nameOverrides)}",
                    colors.ink)
                row.optional(R.id.widget_row_subtitle, slot.course.place.takeIf { height >= 145 }, colors.secondary)
                row.setOnClickPendingIntent(R.id.widget_row, WidgetClicks.openCourse(context, slot.course.stableKey, data.term))
                view.addView(target, row)
            }
            if (slots.isEmpty() || slots.size > maxRows) {
                val row = RemoteViews(context.packageName, R.layout.widget_glass_today_row)
                row.text(R.id.widget_row_title, if (slots.isEmpty()) "暂无安排" else "另有 ${slots.size - maxRows} 门 ›", colors.secondary)
                row.setViewVisibility(R.id.widget_row_subtitle, View.GONE)
                row.setOnClickPendingIntent(R.id.widget_row, WidgetClicks.openDay(context, data.term))
                view.addView(target, row)
            }
        }
        fill(R.id.widget_near_today_list, data.remaining)
        fill(R.id.widget_near_tomorrow_list, data.tomorrow)
        view.setOnClickPendingIntent(android.R.id.background, WidgetClicks.openDay(context, data.term))
        return view
    }

    fun week(context: Context, data: CampusWidgetSnapshot, dark: Boolean, id: Int, height: Int = 0, opacity: Int = 79): RemoteViews {
        val view = RemoteViews(context.packageName, R.layout.widget_glass_week)
        val palette = Colors(dark)
        paintCard(context, view, data, palette, id, opacity)
        view.text(R.id.widget_week_title, data.week?.let { "第 ${it} 周课表" } ?: "本周课表", palette.ink)
        view.text(R.id.widget_week_dates, header(data, false) + " · ${data.monday.format(shortDay)}–${data.monday.plusDays(data.days - 1L).format(shortDay)}", palette.secondary)
        view.text(R.id.widget_week_shortcut, "↗", palette.blue)
        view.setOnClickPendingIntent(R.id.widget_week_shortcut, WidgetClicks.openWeek(context, data.term))
        if (data.weekly.isEmpty()) {
            view.optional(R.id.widget_week_empty, if (data.week == null) "当前学期暂无安排" else "本周暂无课程", palette.secondary)
        }
        view.removeAllViews(R.id.widget_week_grid)
        val axis = RemoteViews(context.packageName, R.layout.widget_glass_week_axis)
        val byName = data.weekly.map { it.name }.distinct().sorted().withIndex().associate { it.value to it.index }
        val colors = palette.courses
        val roomLine = height >= 235 && data.periods <= 12
        val today = data.now.dayOfWeek.value
        val periods = data.periods.coerceIn(1, 20)
        for (period in 1..periods) {
            val tick = data.periodStarts.getOrNull(period - 1)?.let { "$period · $it" } ?: period.toString()
            axis.addView(R.id.widget_week_column, slotView(context, tick, palette.secondary))
        }
        view.addView(R.id.widget_week_grid, axis)
        for (day in 1..data.days) {
            val column = RemoteViews(context.packageName, R.layout.widget_glass_week_column)
            column.text(R.id.widget_day_title, "周${"一二三四五六日"[day - 1]}", if (day == today) palette.blue else palette.secondary)
            if (day == today) column.setInt(R.id.widget_week_column, "setBackgroundColor", palette.today)
            val courses = data.weekly.filter { it.dayOfWeek == day }
            for (period in 1..periods) {
                val matches = courses.filter { period in it.startPeriod..it.endPeriod }
                val course = matches.firstOrNull()
                val display = when {
                    course == null -> ""
                    course.startPeriod == period -> {
                        val short = WidgetText.shortName(WidgetText.cleanName(course.name), data.nameOverrides)
                        if (matches.size > 1) "$short＋" else short
                    }
                    roomLine && course.startPeriod + 1 == period -> "@${WidgetText.abbrRoom(course.place)}"
                    else -> ""
                }
                val cell = slotView(context, display, palette.cellInk)
                if (course != null) {
                    val index = byName.getValue(course.name) % colors.size
                    cell.setInt(R.id.widget_slot, "setBackgroundResource", colors[index])
                    cell.setContentDescription(R.id.widget_slot, "周${"一二三四五六日"[day - 1]}第 $period 节 · ${WidgetText.shortName(WidgetText.cleanName(course.name), data.nameOverrides)} ${course.place}")
                    cell.setOnClickPendingIntent(R.id.widget_slot, WidgetClicks.openCourse(context, course.stableKey, data.term))
                } else {
                    cell.setInt(R.id.widget_slot, "setBackgroundColor", palette.blank)
                }
                column.addView(R.id.widget_week_column, cell)
            }
            view.addView(R.id.widget_week_grid, column)
        }
        return view
    }

    private fun paintCard(context: Context, view: RemoteViews, data: CampusWidgetSnapshot, colors: Colors, id: Int, opacity: Int = 79) {
        view.setImageViewResource(R.id.widget_glass_fill, if (colors.dark) R.drawable.widget_glass_night else R.drawable.widget_glass_day)
        view.setInt(R.id.widget_glass_fill, "setImageAlpha", opacity * 255 / 100)
        view.setOnClickPendingIntent(android.R.id.background, WidgetClicks.openWeek(context, data.term))
    }

    private fun slotView(context: Context, label: String, color: Int) =
        RemoteViews(context.packageName, R.layout.widget_glass_week_slot).apply {
            text(R.id.widget_slot, label, color)
        }

    private fun RemoteViews.text(id: Int, s: String, color: Int) {
        setTextViewText(id, s)
        setTextColor(id, color)
    }

    private fun RemoteViews.optional(id: Int, s: String?, color: Int) {
        text(id, s.orEmpty(), color)
        setViewVisibility(id, if (s.isNullOrBlank()) View.GONE else View.VISIBLE)
    }

    private fun ring(context: Context, label: String, ratio: Float, colors: Colors): Bitmap {
        val size = (46 * context.resources.displayMetrics.density).roundToInt().coerceAtMost(180)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scale = size / 46f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f * scale
            strokeCap = Paint.Cap.ROUND
            color = colors.edge
        }
        val bounds = RectF(4f * scale, 4f * scale, 42f * scale, 42f * scale)
        canvas.drawOval(bounds, paint)
        paint.color = colors.blue
        if (ratio > 0f) canvas.drawArc(bounds, -90f, 360f * ratio, false, paint)
        paint.style = Paint.Style.FILL
        paint.color = colors.ink
        paint.textSize = (if (label.length > 4) 9.5f else 11f) * scale
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(label, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
        return bitmap
    }

    private fun clockLabel(minutes: Long): String = when {
        minutes < 60 -> "${minutes}m"
        else -> "${minutes / 60}h${(minutes % 60).toString().padStart(2, '0')}"
    }

    private class Colors(val dark: Boolean) {
        fun accentFor(name: String?): Int = accents[Math.floorMod(name.orEmpty().hashCode(), accents.size)]
        private val accents = intArrayOf(0xff679cd3.toInt(), 0xff66a891.toInt(), 0xffd39b70.toInt(), 0xffa38bb9.toInt())
        val ink = if (dark) 0xFFF2F7FF.toInt() else 0xFF162C47.toInt()
        val secondary = if (dark) 0xFFBED0E3.toInt() else 0xFF3D566E.toInt()
        val blue = if (dark) 0xFF8FCAFF.toInt() else 0xFF1D68C1.toInt()
        val edge = if (dark) 0x554E81AA else 0x55A2BADA
        val today = if (dark) 0x4D537DAA else 0x6EA9CDEE
        val blank = if (dark) 0x26A0BEDB else 0x6BFFFFFF
        val cellInk = if (dark) 0xFFF2F7FF.toInt() else 0xFF1C3651.toInt()
        val courses = if (dark) intArrayOf(
            R.drawable.widget_week_cell_blue_night, R.drawable.widget_week_cell_green_night,
            R.drawable.widget_week_cell_orange_night, R.drawable.widget_week_cell_purple_night,
        ) else intArrayOf(
            R.drawable.widget_week_cell_blue_day, R.drawable.widget_week_cell_green_day,
            R.drawable.widget_week_cell_orange_day, R.drawable.widget_week_cell_purple_day,
        )
    }
}
