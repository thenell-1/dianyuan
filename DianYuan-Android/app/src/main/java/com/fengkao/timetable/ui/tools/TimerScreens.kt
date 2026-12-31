package com.fengkao.timetable.ui.tools

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.fengkao.timetable.notify.ClassReminders
import com.fengkao.timetable.notify.NoteReminders
import com.fengkao.timetable.ui.profile.SettingsSection
import kotlinx.coroutines.delay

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
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(13.dp),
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
