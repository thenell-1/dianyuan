package com.fengkao.timetable.ui.profile

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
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
    var exact by remember { mutableStateOf(ClassReminders.exactAllowed(context)) }
    var notify by remember { mutableStateOf(NoteReminders.canNotify(context)) }
    LifecycleResumeEffect(context) {
        exact = ClassReminders.exactAllowed(context)
        notify = NoteReminders.canNotify(context)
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
        }
    }
}

@Composable
private fun ReminderSwitch(label: String, value: Boolean, onToggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = InkDark, fontSize = 14.sp)
        Switch(value, onToggle, modifier = Modifier.semantics { contentDescription = label })
    }
}
