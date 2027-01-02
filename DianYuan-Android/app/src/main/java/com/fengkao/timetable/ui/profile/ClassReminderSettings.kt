package com.fengkao.timetable.ui.profile

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.fengkao.timetable.data.ClassReminderKind
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.notify.ClassReminders
import com.fengkao.timetable.notify.NoteReminders
import com.fengkao.timetable.notify.ReminderCheckLevel
import com.fengkao.timetable.notify.ReminderHealth
import com.fengkao.timetable.notify.ReminderStatus
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.glass.GlassCard
import com.fengkao.timetable.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassReminderSettings(settings: AppSettings, model: MainViewModel) {
    val context = LocalContext.current
    var showLeadDialog by remember { mutableStateOf(false) }
    val enabled = settings.remindBefore || settings.remindAtStart || settings.remindEarly
    // 状态刷新：ON_RESUME（从系统设置返回）或授权回调后重新读取真实系统状态
    var refreshKey by remember { mutableStateOf(0) }
    LifecycleResumeEffect(context) {
        refreshKey++
        onPauseOrDispose {}
    }
    val facts = remember(refreshKey, enabled) { ReminderStatus.facts(context, enabled) }
    val checks = remember(facts) { ReminderHealth.checks(facts) }
    val warning = remember(facts) { ReminderHealth.warningText(facts) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshKey++
    }
    fun change(kind: ClassReminderKind, value: Boolean) {
        model.setClassReminder(kind, value)
        if (value && !facts.notificationAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    fun openCheck(key: String) {
        when (key) {
            ReminderHealth.KEY_NOTIFICATION -> when {
                facts.notificationAllowed -> openAppNotificationSettings(context)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> openAppNotificationSettings(context)
            }
            ReminderHealth.KEY_SOUND -> openAppNotificationSettings(context)
            ReminderHealth.KEY_EXACT -> com.fengkao.timetable.ui.requestExactAlarmSettings(context)
            ReminderHealth.KEY_BATTERY -> requestIgnoreBattery(context)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // —— 提醒可用性检查：4 项真实状态 + 操作入口 ——
        GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.padding(vertical = 6.dp)) {
                Text(
                    "提醒可用性检查",
                    color = InkDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
                checks.forEachIndexed { index, check ->
                    val statusColor = when (check.level) {
                        ReminderCheckLevel.Ok -> BrandGreen
                        ReminderCheckLevel.Warning, ReminderCheckLevel.Error -> Color(0xFFC53030)
                        ReminderCheckLevel.Unknown -> Color(0xFFB26A00)
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { openCheck(check.key) }
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(check.title, color = InkDark, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(check.statusText, color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(" ›", color = InkGray, fontSize = 14.sp)
                        }
                        Text(check.detail, color = InkGray, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    if (index < checks.lastIndex) HorizontalDivider(color = GlassEdge)
                }
            }
        }

        // —— 醒目警告：开启任一提醒且存在异常 / 需确认状态时，置于三个开关上方 ——
        if (enabled && warning != null) {
            val warnings = ReminderHealth.warnings(facts)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFFFF5F5))
                    .border(1.dp, Color(0xFFFED7D7), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = Color(0xFFC53030), modifier = Modifier.size(16.dp))
                    Text(warning, color = Color(0xFF9B2C2C), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    warnings.take(3).forEach { check ->
                        val label = when (check.key) {
                            ReminderHealth.KEY_NOTIFICATION -> "去授权通知"
                            ReminderHealth.KEY_SOUND -> "通知设置"
                            ReminderHealth.KEY_EXACT -> "精确闹钟"
                            else -> "电池白名单"
                        }
                        TextButton(
                            onClick = { openCheck(check.key) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) { Text(label, color = Color(0xFFC53030), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
                Text(
                    "若通知只有弹窗没有声音：请到「系统通知设置 → 电院」打开响铃/振动、关闭勿扰模式，再发送测试提醒确认。",
                    color = Color(0xFF9B2C2C), fontSize = 11.sp, lineHeight = 16.sp,
                )
            }
        }

        // —— 三个提醒开关（课前 / 上课时刻 / 早八） ——
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("课前提醒", color = InkDark, fontSize = 14.sp)
                        Text(
                            if (settings.remindBefore) "上课前 ${settings.remindBeforeMinutes} 分钟通知" else "已关闭",
                            color = InkGray,
                            fontSize = 11.sp,
                        )
                    }
                    if (settings.remindBefore) {
                        TextButton(
                            onClick = { showLeadDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text("${settings.remindBeforeMinutes} 分钟", color = BrandGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Switch(
                        settings.remindBefore,
                        { change(ClassReminderKind.Before, it) },
                        modifier = Modifier.semantics { contentDescription = "课前提醒" },
                    )
                }
                HorizontalDivider(color = GlassEdge)
                ReminderSwitch("上课时刻提醒", settings.remindAtStart) { change(ClassReminderKind.Start, it) }
                HorizontalDivider(color = GlassEdge)
                ReminderSwitch("有早八时，前晚 22:00 提醒", settings.remindEarly) { change(ClassReminderKind.Early, it) }
                HorizontalDivider(color = GlassEdge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { ClassReminders.notifyTest(context) }) { Text("发送测试提醒") }
                    TextButton(onClick = { openAppNotificationSettings(context) }) { Text("系统通知设置") }
                    TextButton(onClick = { openAutoStartSettings(context) }) { Text("自启动设置") }
                }
                if (enabled) {
                    // 通知有弹窗但没声音：多半是系统把本应用的「响铃/振动」关掉了
                    Text(
                        "若通知只有弹窗、没有提示音：请到「系统通知设置 → 电院」打开「响铃」与「悬浮通知」，并确认未开启静音/勿扰。",
                        color = InkGray,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                    )
                }
            }
        }
    }
    if (showLeadDialog) {
        var custom by remember { mutableStateOf(settings.remindBeforeMinutes.toString()) }
        val customValue = custom.toIntOrNull()?.takeIf { it in 1..120 }
        AlertDialog(
            onDismissRequest = { showLeadDialog = false },
            title = { Text("课前提醒提前多久", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(5, 10, 15, 20, 30, 45, 60).forEach { m ->
                            FilterChip(
                                selected = settings.remindBeforeMinutes == m,
                                onClick = {
                                    model.setRemindBeforeMinutes(m)
                                    showLeadDialog = false
                                },
                                label = { Text("$m 分钟", fontSize = 12.sp) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { value -> custom = value.filter(Char::isDigit).take(3) },
                        label = { Text("自定义分钟数（1–120）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = customValue != null,
                    onClick = {
                        customValue?.let { model.setRemindBeforeMinutes(it) }
                        showLeadDialog = false
                    },
                ) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showLeadDialog = false }) { Text("取消") } },
            containerColor = CardWhite,
        )
    }
}

/** 跳转本应用的系统通知设置页（各厂商入口不同，失败时退回应用详情页）。 */
private fun openAppNotificationSettings(context: Context) {
    val candidates = listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)),
    )
    for (intent in candidates) {
        if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

/** 申请忽略电池优化；部分系统不支持直达时退回电池优化列表。 */
private fun requestIgnoreBattery(context: Context) {
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:" + context.packageName),
    )
    if (runCatching { context.startActivity(direct) }.isFailure) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

/** 打开厂商自启动管理页；适配 vivo/iQOO，失败时退回应用详情页。 */
private fun openAutoStartSettings(context: Context) {
    val candidates = listOf(
        ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
        ComponentName("com.vivo.abe", "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity"),
    )
    for (component in candidates) {
        val intent = Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.packageName),
            ),
        )
    }
}

@Composable
private fun ReminderSwitch(label: String, value: Boolean, onToggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = InkDark, fontSize = 14.sp)
        Switch(value, onToggle, modifier = Modifier.semantics { contentDescription = label })
    }
}
