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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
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
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.glass.GlassCard
import com.fengkao.timetable.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassReminderSettings(settings: AppSettings, model: MainViewModel) {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var showLeadDialog by remember { mutableStateOf(false) }
    var exact by remember { mutableStateOf(ClassReminders.exactAllowed(context)) }
    var notify by remember { mutableStateOf(NoteReminders.canNotify(context)) }
    var ignoringBattery by remember {
        mutableStateOf(power?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }
    var channelSilent by remember { mutableStateOf(ClassReminders.channelSilent(context)) }
    LifecycleResumeEffect(context) {
        exact = ClassReminders.exactAllowed(context)
        notify = NoteReminders.canNotify(context)
        ignoringBattery = power?.isIgnoringBatteryOptimizations(context.packageName) == true
        channelSilent = ClassReminders.channelSilent(context)
        onPauseOrDispose {}
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notify = NoteReminders.canNotify(context)
    }
    fun change(kind: ClassReminderKind, enabled: Boolean) {
        model.setClassReminder(kind, enabled)
        if (enabled && !notify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val enabled = settings.remindBefore || settings.remindAtStart || settings.remindEarly
    GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column {
            // 课前提醒：一个开关 + 可自定义提前分钟数（不再写死 15 分钟）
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
            if (enabled && !exact) {
                Text("提醒可能延后。可在系统设置中允许精确闹钟。", color = InkGray, fontSize = 12.sp)
                TextButton(onClick = {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
                    runCatching { context.startActivity(intent) }
                }) { Text("授予精确闹钟权限") }
            }
            if (enabled && !notify) TextButton(onClick = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                runCatching { context.startActivity(intent) }
            }) { Text("打开系统通知设置") }
            if (enabled && !ignoringBattery) {
                Text(
                    "系统可能限制后台运行，导致提醒到点不响。建议把应用加入电池优化白名单并允许自启动。",
                    color = InkGray, fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { requestIgnoreBattery(context) }) { Text("忽略电池优化") }
                    TextButton(onClick = { openAutoStartSettings(context) }) { Text("自启动设置") }
                }
            }
            HorizontalDivider(color = GlassEdge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { ClassReminders.notifyTest(context) }) { Text("发送测试提醒") }
                TextButton(onClick = { openAppNotificationSettings(context) }) { Text("系统通知设置") }
            }
            // 通知有弹窗但没声音：多半是系统把本应用的「响铃/振动」关掉了
            if (enabled && (channelSilent || !notify)) {
                Text(
                    "若通知只有弹窗、没有提示音：请到「系统通知设置 → 电院」打开「响铃」与「悬浮通知」，并确认未开启静音/勿扰。",
                    color = InkGray,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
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
