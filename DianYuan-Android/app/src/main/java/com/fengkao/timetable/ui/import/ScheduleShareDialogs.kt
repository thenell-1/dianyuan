package com.fengkao.timetable.ui.import

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ClipDescription
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
    // 只用于首屏判断是否有内容；真正导出/复制时重新生成，避免课表更新后仍写出旧内容
    val initial = remember(model) { runCatching { model.createShareToken() } }
    val hasContent = initial.isSuccess
    val scope = rememberCoroutineScope()
    fun freshContent(): String? = runCatching { model.createShareToken() }.getOrNull()
    fun freshToken(): String? = runCatching { model.createShareTokenCompact() }.getOrNull()
    fun copyToClipboard(label: String, content: String, toast: String) {
        val clip = ClipData.newPlainText(label, content)
        if (Build.VERSION.SDK_INT >= 33) clip.description.extras =
            PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val text = freshContent()
            if (text == null) {
                Toast.makeText(context, "当前没有可导出的课程", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val error = withContext(Dispatchers.IO) {
                runCatching { writeShareFile(context, uri, text) }.exceptionOrNull()
            }
            Toast.makeText(
                context,
                if (error == null) "课表 JSON 已保存" else "保存失败：${error.message ?: "无法写入文件"}",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("分享课表给室友") },
        text = { Text(if (!hasContent) "本学期没有可分享的课程，或课表内容过大。"
            else "将导出一份标准 JSON 课表，包含课程、老师、教室和第一周周一。个人笔记与账号信息留在本机。\n\n通过微信 / QQ 粘贴文本时建议用「复制口令」，内容更短，不易被聊天软件截断。") },
        confirmButton = {
            if (hasContent) TextButton(onClick = { save.launch("电院课表.json") }) { Text("导出 JSON 文件") }
            else TextButton(onClick = dismiss) { Text("关闭") }
        },
        dismissButton = {
            if (hasContent) Row {
                TextButton(onClick = {
                    val content = freshContent() ?: return@TextButton
                    copyToClipboard("电院课表 JSON", content, "课表 JSON 已复制")
                }) { Text("复制 JSON") }
                TextButton(onClick = {
                    val content = freshToken() ?: return@TextButton
                    copyToClipboard("电院课表口令", content, "课表口令已复制")
                }) { Text("复制口令") }
            }
        },
    )
}

/**
 * 覆盖写入分享文件：优先走文件描述符一次性写满并 flush，
 * 写完后由 ParcelFileDescriptor 统一关闭 fd（不重复 close），
 * 避免旧实现二次关闭失败后回落重写、或部分提供方忽略 "wt" 截断导致文件损坏。
 */
private fun writeShareFile(context: Context, uri: android.net.Uri, text: String) {
    val bytes = text.toByteArray(Charsets.UTF_8)
    val resolver = context.contentResolver
    val pfd = runCatching { resolver.openFileDescriptor(uri, "wt") }.getOrNull()
    if (pfd != null) {
        pfd.use { desc ->
            val out = java.io.FileOutputStream(desc.fileDescriptor)
            out.write(bytes)
            out.flush()
        }
        return
    }
    val stream = checkNotNull(resolver.openOutputStream(uri, "wt")) { "无法打开目标文件" }
    stream.use { it.write(bytes); it.flush() }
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
                        if (it.length <= ScheduleShareCodec.MaxInput) input = it
                        else error = "内容太长，无法解析。"
                    }, label = { Text("粘贴课表 JSON / 口令") }, modifier = Modifier.heightIn(max = 160.dp))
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
                if (data == null) run("课表内容无效或被聊天软件截断，请重新粘贴或改用 .json 文件。") {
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
