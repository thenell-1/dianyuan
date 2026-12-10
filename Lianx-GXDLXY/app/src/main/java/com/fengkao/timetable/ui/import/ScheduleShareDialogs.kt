package com.fengkao.timetable.ui.import

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.local.ScheduleShareCodec
import com.fengkao.timetable.data.local.SharedSchedule
import com.fengkao.timetable.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ScheduleShareDialog(model: MainViewModel, dismiss: () -> Unit) {
    val context = LocalContext.current
    val content = remember(model) { runCatching { model.createShareToken() }.getOrNull() }
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && content != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                    stream.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                }.isSuccess
            }
            Toast.makeText(context, if (saved) "课表 JSON 已保存" else "保存失败", Toast.LENGTH_SHORT).show()
        }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("分享课表给室友") },
        text = { Text(if (content == null) "本学期没有可分享的课程，或课表内容过大。"
            else "将导出一份标准 JSON 课表，包含课程、老师、教室和第一周周一。个人笔记与账号信息留在本机。") },
        confirmButton = {
            if (content != null) TextButton(onClick = { save.launch("电院课表.json") }) { Text("导出 JSON 文件") }
            else TextButton(onClick = dismiss) { Text("关闭") }
        },
        dismissButton = {
            if (content != null) TextButton(onClick = {
                val clip = ClipData.newPlainText("电院课表 JSON", content)
                if (Build.VERSION.SDK_INT >= 33) clip.description.extras =
                    PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(clip)
                Toast.makeText(context, "课表 JSON 已复制", Toast.LENGTH_SHORT).show()
            }) { Text("复制 JSON") }
        },
    )
}

@Composable
internal fun ScheduleReceiveDialog(model: MainViewModel, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<SharedSchedule?>(null) }
    var destination by remember { mutableStateOf<TermSpec?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun run(message: String, block: suspend () -> Unit) {
        if (busy) return
        error = null
        busy = true
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = message }
            finally { busy = false }
        }
    }
    fun show(value: SharedSchedule) {
        preview = value
        destination = value.suggestedTerm()
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run("无法读取课表文件，请选择电院导出的 .json 文件。") {
            show(withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openInputStream(uri)).use(ScheduleShareCodec::read)
            })
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) dismiss() },
        title = { Text(if (preview == null) "导入室友课表" else "确认同步课表") },
        text = {
            Column {
                val data = preview
                val term = destination
                if (data == null) {
                    OutlinedTextField(input, {
                        if (it.length <= 400_000) input = it
                        else error = "内容太长，无法解析。"
                    }, label = { Text("粘贴课表 JSON") }, modifier = Modifier.heightIn(max = 160.dp))
                    TextButton(onClick = {
                        open.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    }, enabled = !busy) { Text("打开 .json 文件") }
                } else {
                    Text("${data.courses.size} 条课程安排 · 第一周周一 ${data.monday}")
                    Text("同步到 ${term?.label}。替换该学期的导入课程，保留本机笔记和个人设置。")
                    val current = model.state.value.term
                    if (current != null && current != data.suggestedTerm()) {
                        TextButton(onClick = { destination = if (destination == current) data.suggestedTerm() else current }) {
                            Text(if (term == current) "使用推荐学期" else "同步到当前学期")
                        }
                    }
                }
                error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (preview != null || input.isNotBlank()), onClick = {
                val data = preview
                val term = destination
                if (data == null) run("课表 JSON 无效或内容损坏，请重新选择完整文件。") {
                    show(withContext(Dispatchers.Default) { ScheduleShareCodec.decode(input) })
                } else if (term != null) run("保存失败，请重试。") {
                    model.applySharedSchedule(data, term)
                    dismiss()
                    Toast.makeText(context, "室友课表已同步", Toast.LENGTH_SHORT).show()
                }
            }) { Text(if (preview == null) "解析课表" else "确认同步") }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !busy) { Text("取消") } },
    )
}
