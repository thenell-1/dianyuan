package com.fengkao.timetable.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.fengkao.timetable.data.local.ScheduleBackup
import com.fengkao.timetable.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun BackupActions(model: MainViewModel) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<ScheduleBackup?>(null) }
    fun run(failure: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                result = failure
            } finally {
                busy = false
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) run("导出失败，请换一个保存位置。") {
            model.backupTo(uri)
            result = "课表备份已保存"
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run("无法读取备份。请选择电院导出的 JSON 文件。") {
            preview = model.readBackup(uri)
        }
    }
    SettingsSection("课表备份") {
        SettingsItem("导出课表 JSON", Icons.Outlined.FileUpload, enabled = !busy, divider = true) {
            export.launch("电院备份.json")
        }
        SettingsItem("导入课表 JSON", Icons.Outlined.FileDownload, enabled = !busy) {
            restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
    }
    preview?.let { data ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("导入本地课表") },
            text = {
                Text("备份包含 ${data.semesters.size} 个学期和 ${data.manualCourses.size} 条手动课程。缺失学期将加入本机，已有学期保留，手动课程去重合并。备份作息仅在本机使用默认作息时恢复。")
            },
            confirmButton = { TextButton(onClick = {
                preview = null
                run("备份未完全导入，可再次选择同一文件恢复剩余课表。") {
                    val count = model.applyBackup(data)
                    result = "已导入 $count 个新学期，并合并手动课程"
                }
            }) { Text("确认合并") } },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("取消") } },
        )
    }
    result?.let { message ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text("课表备份") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { result = null }) { Text("完成") } },
        )
    }
}
