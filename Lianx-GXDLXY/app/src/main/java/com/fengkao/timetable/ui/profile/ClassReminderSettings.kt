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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

@Composable
internal fun ClassReminderSettings(settings: AppSettings, model: MainViewModel) {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var exact by remember { mutableStateOf(ClassReminders.exactAllowed(context)) }
    var notify by remember { mutableStateOf(NoteReminders.canNotify(context)) }
    var ignoringBattery by remember {
        mutableStateOf(power?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }
    LifecycleResumeEffect(context) {
        exact = ClassReminders.exactAllowed(context)
        notify = NoteReminders.canNotify(context)
        ignoringBattery = power?.isIgnoringBatteryOptimizations(context.packageName) == true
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
            ReminderSwitch("课前 15 分钟提醒", settings.remindBefore) { change(ClassReminderKind.Before, it) }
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
            TextButton(onClick = { ClassReminders.notifyTest(context) }) { Text("发送测试提醒") }
        }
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
