package com.fengkao.timetable.ui.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.local.DocBoxBuiltins
import com.fengkao.timetable.data.local.DocBoxFile
import com.fengkao.timetable.data.local.DocBoxStore
import com.fengkao.timetable.ui.profile.SettingsHint
import com.fengkao.timetable.ui.profile.SettingsSection
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private data class DocDraft(
    val editingId: String? = null,
    val title: String = "",
    val docNo: String = "",
    val category: String = "学校文件",
    val date: String = "",
    val note: String = "",
    val fileName: String = "",
)

/** 文件匣：集中存放学校常用红头文件，支持导入 PDF 与手动建条目。 */
@Composable
internal fun DocBoxScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { DocBoxStore(context) }
    val userDocs by store.userDocuments.collectAsStateWithLifecycle(initialValue = emptyList())
    val docs = DocBoxBuiltins.items + userDocs
    var draft by remember { mutableStateOf<DocDraft?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = withContext(Dispatchers.IO) { copyPdfToFiles(context, uri) }
                if (copied == null) {
                    Toast.makeText(context, "读取 PDF 失败", Toast.LENGTH_SHORT).show()
                } else {
                    val current = draft ?: DocDraft()
                    draft = current.copy(
                        fileName = copied.first,
                        title = current.title.ifBlank { copied.second },
                    )
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { draft = DocDraft(); picker.launch(arrayOf("application/pdf")) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) { Text("导入 PDF", fontSize = 13.sp) }
            OutlinedButton(
                onClick = { draft = DocDraft() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) { Text("手动建条目", fontSize = 13.sp) }
        }

        SettingsSection("全部文件") {
            Column(Modifier.fillMaxWidth()) {
                docs.forEachIndexed { index, doc ->
                    DocRow(
                        doc = doc,
                        onOpen = { openDoc(context, doc) },
                        onEdit = if (doc.builtin) null else ({
                            draft = DocDraft(
                                editingId = doc.id, title = doc.title, docNo = doc.docNo,
                                category = doc.category, date = doc.date, note = doc.note,
                                fileName = doc.fileName,
                            )
                        }),
                        onDelete = if (doc.builtin) null else ({
                            scope.launch {
                                store.save(userDocs.filterNot { it.id == doc.id })
                                File(File(context.filesDir, "docbox"), doc.fileName).delete()
                            }
                        }),
                    )
                    if (index != docs.lastIndex) {
                        HorizontalDivider(color = Color.Gray.copy(alpha = 0.12f))
                    }
                }
            }
        }

        SettingsHint("内置三份常用规则；导入的 PDF 仅保存在本机，不会上传。")
    }

    draft?.let { current ->
        DocEditorDialog(
            draft = current,
            onChange = { draft = it },
            onPickFile = { picker.launch(arrayOf("application/pdf")) },
            onDismiss = {
                if (current.editingId == null && current.fileName.isNotBlank()) {
                    File(File(context.filesDir, "docbox"), current.fileName).delete()
                }
                draft = null
            },
            onSave = {
                scope.launch {
                    val saved = DocBoxFile(
                        id = current.editingId ?: UUID.randomUUID().toString(),
                        title = current.title.trim(),
                        docNo = current.docNo.trim(),
                        category = current.category.trim().ifBlank { "学校文件" },
                        date = current.date.trim(),
                        note = current.note.trim(),
                        fileName = current.fileName,
                    )
                    store.save(userDocs.filterNot { it.id == saved.id } + saved)
                    draft = null
                }
            },
        )
    }
}

@Composable
private fun DocRow(
    doc: DocBoxFile,
    onOpen: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(doc.title, color = InkDark, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(doc.category, color = Color(0xFF3B82F6), fontSize = 10.sp)
                if (doc.docNo.isNotBlank()) Text(doc.docNo, color = InkGray, fontSize = 10.sp)
                if (doc.date.isNotBlank()) Text(doc.date, color = InkGray, fontSize = 10.sp)
            }
            if (doc.note.isNotBlank()) Text(doc.note, color = InkGray, fontSize = 10.5.sp)
        }
        if (onEdit != null) IconButton(onClick = onEdit) {
            Icon(Icons.Outlined.Edit, "编辑", tint = InkGray, modifier = Modifier.size(18.dp))
        }
        if (onDelete != null) IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.Delete, "删除", tint = InkGray, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DocEditorDialog(
    draft: DocDraft,
    onChange: (DocDraft) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (draft.editingId == null) "添加文件" else "编辑文件", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DocField("标题", draft.title) { onChange(draft.copy(title = it)) }
                DocField("文号（选填）", draft.docNo) { onChange(draft.copy(docNo = it)) }
                DocField("分类", draft.category) { onChange(draft.copy(category = it)) }
                DocField("日期，如 2025-10-01（选填）", draft.date) { onChange(draft.copy(date = it)) }
                DocField("备注（选填）", draft.note) { onChange(draft.copy(note = it)) }
                OutlinedButton(
                    onClick = onPickFile,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) { Text(if (draft.fileName.isBlank()) "选择 PDF 文件" else "已选择文件，可重新选择", fontSize = 12.5.sp) }
                if (draft.fileName.isNotBlank()) {
                    Text("文件已就绪，保存后可在列表中直接打开。", color = InkGray, fontSize = 10.5.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (draft.title.isNotBlank() && draft.fileName.isNotBlank()) onSave()
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun DocField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 11.5.sp) },
        singleLine = true,
        textStyle = TextStyle(fontSize = 13.sp, color = InkDark),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 把选中的 PDF 复制到 files/docbox，返回（存储文件名，原文件名去扩展名）。 */
private fun copyPdfToFiles(context: Context, uri: Uri): Pair<String, String>? = runCatching {
    val displayName = context.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        .orEmpty()
    val storedName = "${UUID.randomUUID()}.pdf"
    val dir = File(context.filesDir, "docbox").apply { mkdirs() }
    context.contentResolver.openInputStream(uri)?.use { input ->
        File(dir, storedName).outputStream().use { output -> input.copyTo(output) }
    } ?: return null
    storedName to displayName.substringBeforeLast('.').ifBlank { "未命名文件" }
}.getOrNull()

/** 打开文件匣中的 PDF：内置文件先释放到缓存，用户文件读取 files/docbox。 */
private fun openDoc(context: Context, doc: DocBoxFile) {
    runCatching {
        val file = if (doc.builtin) {
            val dir = File(context.cacheDir, "tool-docs").apply { mkdirs() }
            val target = File(dir, doc.fileName)
            context.assets.open(doc.assetName).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target
        } else {
            File(File(context.filesDir, "docbox"), doc.fileName)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.campus-tool-files", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }.onFailure {
        Toast.makeText(context, "未找到可打开 PDF 的应用", Toast.LENGTH_SHORT).show()
    }
}
