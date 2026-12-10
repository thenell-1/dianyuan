package com.fengkao.timetable.ui.tools

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.notify.ClassReminders
import com.fengkao.timetable.notify.NoteReminders
import com.fengkao.timetable.ui.profile.SettingsSection
import com.fengkao.timetable.ui.profile.SettingsSwitchItem
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.GlassSurfaceColor
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.glassRim
import kotlinx.coroutines.delay

@Composable
internal fun HydrationScreen() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val initial = remember { CampusToolAlarms.hydration(context) }
    var enabled by rememberSaveable { mutableStateOf(initial.enabled) }
    var quiet by rememberSaveable { mutableStateOf(initial.quietInClass) }
    var date by remember { mutableStateOf(TermCalculator.today()) }
    var glasses by remember { mutableIntStateOf(CampusToolAlarms.glasses(context, date)) }
    var goal by remember { mutableIntStateOf(CampusToolAlarms.hydrationGoal(context)) }
    LifecycleResumeEffect(context) {
        date = TermCalculator.today()
        glasses = CampusToolAlarms.glasses(context, date)
        goal = CampusToolAlarms.hydrationGoal(context)
        onPauseOrDispose {}
    }

    val fillRatio by animateFloatAsState(
        targetValue = (glasses.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f),
        label = "水位",
    )

    // 1. Hero Interactive Pet + Thought Bubble + Liquid Glass Cup
    val cardShape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), cardShape)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Liquid Glass Cup
        val cupShape = RoundedCornerShape(30.dp)
        Box(
            Modifier
                .width(168.dp)
                .height(188.dp)
                .clip(cupShape)
                .background(Color.White.copy(alpha = 0.35f))
                .border(1.5.dp, glassRim(), cupShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fillRatio)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF38BDF8).copy(alpha = 0.55f),
                                Color(0xFF0284C7).copy(alpha = 0.82f),
                            ),
                        ),
                    ),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "$glasses / $goal 杯",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = InkDark,
                )
                Text("今日已喝 ${glasses * 250} ml", fontSize = 12.sp, color = InkGray)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                enabled = glasses > 0,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    date = TermCalculator.today()
                    glasses = CampusToolAlarms.undoDrink(context, date)
                },
                shape = CircleShape,
                modifier = Modifier.height(46.dp),
            ) { Text("-1") }

            Button(
                modifier = Modifier.weight(1f).height(46.dp),
                shape = CircleShape,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    date = TermCalculator.today()
                    glasses = CampusToolAlarms.drink(context, date)
                },
            ) { Text("💧 喝了一杯 (+250ml)", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
        }
    }

    // 2. Effortless 1-Tap Goal & Smart Break Reminder
    SettingsSection("每日目标与课间提醒") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(6 to "6杯·1.5L", 8 to "8杯·2.0L", 10 to "10杯·2.5L").forEach { (g, label) ->
                val selected = goal == g
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) BrandGreen else Color.Gray.copy(alpha = 0.12f))
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            goal = g
                            CampusToolAlarms.saveHydrationGoal(context, g)
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (selected) Color.White else InkDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        HorizontalDivider(color = com.fengkao.timetable.ui.theme.GlassEdge)
        SettingsSwitchItem(
            "课间自动提醒喝水",
            Icons.Outlined.WaterDrop,
            "08:00–22:00 每 90 分钟轻提醒",
            enabled,
            {
                enabled = it
                CampusToolAlarms.saveHydration(context, HydrationSettings(it, 480, 1320, 90, quiet))
            },
            divider = true,
        )
        SettingsSwitchItem(
            "上课时自动静音",
            Icons.Outlined.Schedule,
            "自动读取课表，下课后再冒泡提醒",
            quiet,
            {
                quiet = it
                CampusToolAlarms.saveHydration(context, HydrationSettings(enabled, 480, 1320, 90, it))
            },
        )
    }
    ReminderAccess()
}

@Composable
internal fun FocusTimerScreen(task: String?) {
    val context = LocalContext.current
    var session by remember { mutableStateOf(CampusToolAlarms.focus(context)) }
    var minutes by rememberSaveable { mutableStateOf("25") }
    var remaining by remember { mutableLongStateOf(session?.remaining(context)?.coerceAtLeast(0) ?: 0L) }
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(session) {
        val active = session ?: return@LaunchedEffect
        while (true) {
            remaining = active.remaining(context).coerceAtLeast(0)
            if (remaining == 0L) {
                finished = true
                session = null
                CampusToolAlarms.reschedule(context)
                break
            }
            delay(250)
        }
    }
    val n = minutes.toIntOrNull()
    val active = session
    val label = active?.label?.takeIf(String::isNotBlank) ?: task
    val seconds = if (active == null && !finished) (n ?: 0) * 60L else (remaining + 999) / 1000
    SettingsSection {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            if (!label.isNullOrBlank()) Text(label.take(150), fontWeight = FontWeight.SemiBold)
            Box(Modifier.size(166.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { if (active == null) 1f else (remaining.toFloat() / active.duration).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize(),
                    strokeWidth = 7.dp,
                )
                Text(
                    "%02d:%02d".format(seconds / 60, seconds % 60),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (active == null) {
                OutlinedTextField(
                    minutes,
                    { if (it.length <= 3) minutes = it; finished = false },
                    label = { Text("专注时长（分钟）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                if (finished) Text("本轮专注完成")
                Button(
                    enabled = (n ?: 0) in 1..180,
                    onClick = {
                        finished = false
                        session = CampusToolAlarms.startFocus(context, checkNotNull(n), task)
                        remaining = checkNotNull(session).duration
                    },
                ) { Text("开始专注") }
            } else {
                OutlinedButton(
                    onClick = {
                        CampusToolAlarms.stopFocus(context)
                        session = null
                        remaining = 0
                        finished = false
                    },
                ) { Text("结束计时") }
            }
        }
    }
    ReminderAccess()
}

@Composable
private fun ReminderAccess() {
    val context = LocalContext.current
    var notify by remember { mutableStateOf(NoteReminders.canNotify(context)) }
    var exact by remember { mutableStateOf(ClassReminders.exactAllowed(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notify = NoteReminders.canNotify(context)
    }
    LifecycleResumeEffect(context) {
        notify = NoteReminders.canNotify(context)
        exact = ClassReminders.exactAllowed(context)
        onPauseOrDispose {}
    }
    if (!notify || !exact) SettingsSection("系统提醒") {
        if (!notify) TextButton(onClick = {
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }) { Text("开启通知") }
        if (!exact && Build.VERSION.SDK_INT >= 31) TextButton(onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
        }) { Text("允许精确闹钟，避免熄屏时提醒延后") }
    }
}
