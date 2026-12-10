package com.fengkao.timetable.ui.profile

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.data.local.OnboardingTip
import com.fengkao.timetable.ui.navigation.LocalPageActive
import com.fengkao.timetable.ui.onboarding.GuideCard
import com.fengkao.timetable.ui.onboarding.GuideMessage
import com.fengkao.timetable.widget.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.roundToInt

@Composable
internal fun WidgetStyleCenter(model: MainViewModel) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val state by model.state.collectAsStateWithLifecycle()
    val weather by model.weather.collectAsStateWithLifecycle()
    var style by remember { mutableStateOf(WidgetAppearance.load(context)) }
    val pager = rememberPagerState { WidgetStyle.entries.size }
    val scope = rememberCoroutineScope()
    var help by remember { mutableStateOf(false) }
    val now = remember { LocalDateTime.now(CampusZone) }
    val term = state.term ?: TermCalculator.autoTerm(now.toLocalDate())
    val snapshot = remember(now, term, state.settings, state.schedule, weather, style.weather) {
        CampusWidgetSnapshot.make(
            now,
            term,
            state.settings,
            state.schedule,
            weather.takeIf { style.weather },
        )
    }
    val dark = style.dark(context)
    LaunchedEffect(style) {
        delay(120)
        style.save(context)
    }

    if (LocalPageActive.current && state.bootstrapped && !state.settings.widgetsTipSeen) {
        GuideCard(
            GuideMessage("把课表放到桌面", "选一个样式，预览后点「一键添加到桌面」。",
                "知道了") { model.hideOnboardingTip(OnboardingTip.Widgets) },
            Modifier.fillMaxWidth(),
        )
    }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WidgetStyle.entries.forEachIndexed { index, widget ->
            FilterChip(
                selected = pager.currentPage == index,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch { pager.animateScrollToPage(index) }
                },
                label = { Text(widget.label, fontSize = 12.5.sp, maxLines = 1) },
            )
        }
    }

    HorizontalPager(pager, Modifier.fillMaxWidth().height(284.dp)) { index ->
        val widget = WidgetStyle.entries[index]
        val tall = widget.rows >= 3
        val size = when (widget.rows) {
            4 -> 264
            3 -> 236
            else -> 148
        }
        val wallpaper = Brush.linearGradient(
            if (dark) listOf(Color(0xff151b29), Color(0xff3b526a), Color(0xff1c2635))
            else listOf(Color(0xff89b7e5), Color(0xffe4effb), Color(0xffa5bfed)),
            start = Offset.Zero,
            end = Offset(900f, 580f),
        )
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(25.dp)).background(wallpaper),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { FrameLayout(it).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS } },
                update = { host ->
                    host.removeAllViews()
                    val view = runCatching {
                        GlassWidgetRenderer.render(widget, context, snapshot, dark, 0, size, style.opacity)
                            .apply(context, host)
                    }.getOrElse { error ->
                        android.util.Log.w("WidgetStyleCenter", "Could not render widget preview", error)
                        android.widget.TextView(context).apply { text = "此设备无法显示小组件预览" }
                    }
                    host.setBackgroundColor(AndroidColor.TRANSPARENT)
                    host.addView(view)
                },
                modifier = Modifier.width(if (widget.columns == 2) 156.dp else 292.dp).height(size.dp),
            )
        }
    }

    SettingsSection("玻璃外观") {
        SettingsValue("玻璃透明度", "${style.opacity}%")
        Slider(
            style.opacity.toFloat(),
            { style = style.copy(opacity = it.roundToInt()) },
            valueRange = 55f..92f,
            onValueChangeFinished = { style.save(context) },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (value, label) ->
                FilterChip(style.theme == value, { style = style.copy(theme = value); style.save(context) }, { Text(label) })
            }
        }
        SettingsSwitchItem(
            "显示实时天气", Icons.Outlined.WbSunny, "使用已有的南宁市天气缓存", style.weather,
            { style = style.copy(weather = it); style.save(context) },
        )
    }

    Button(
        onClick = {
            style.save(context)
            val chosen = WidgetStyle.entries[pager.currentPage]
            val preview = runCatching {
                GlassWidgetRenderer.render(chosen, context, snapshot, dark, 0, if (chosen.rows == 4) 264 else 148, style.opacity)
            }.getOrNull()
            if (WidgetPinning.request(context, chosen, preview)) {
                Toast.makeText(context, "请在桌面确认添加（国产机首次请开启「桌面快捷方式」权限）", Toast.LENGTH_LONG).show()
            } else help = true
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("一键添加到桌面") }

    TextButton(onClick = { help = true }, modifier = Modifier.fillMaxWidth()) { Text("添加遇到问题？点此开启桌面快捷方式权限") }

    if (help) AlertDialog(
        onDismissRequest = { help = false },
        title = { Text("如何添加小组件") },
        text = { Text("在系统应用权限中为电院开启「桌面快捷方式」（如有）。也可长按手机桌面空白处 → 添加小组件 → 安卓小组件，找到电院并拖到桌面。") },
        confirmButton = {
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }) { Text("打开应用权限") }
        },
        dismissButton = { TextButton(onClick = { help = false }) { Text("知道了") } },
    )
}
