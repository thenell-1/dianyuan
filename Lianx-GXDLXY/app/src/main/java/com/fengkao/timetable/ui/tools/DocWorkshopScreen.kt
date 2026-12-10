package com.fengkao.timetable.ui.tools

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DocWorkshopScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val pillBg = if (IsDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE5ECF5)
    val activeBg = if (IsDark) Color(0xFF2B3447) else Color.White

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(pillBg)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf("Word (.docx) 转 PDF", "多图扫描转 PDF").forEachIndexed { idx, label ->
            val selected = tab == idx
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) activeBg else Color.Transparent)
                    .clickable { tab = idx }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (selected) InkDark else InkGray,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }

    Spacer(Modifier.height(4.dp))
    if (tab == 0) WordToPdfPanel() else ImagePdfScreen()
}

@Composable
private fun WordToPdfPanel() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var doc by remember { mutableStateOf<DocxDocument?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        status = ""
        isError = false
        scope.launch {
            try {
                doc = withContext(Dispatchers.IO) { LocalDocxTools.parse(context, uri) }
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                doc = null
                isError = true
                status = e.message ?: "无法解析该文件，请选择标准 .docx 文档。"
            } finally {
                busy = false
            }
        }
    }

    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { outUri ->
        val current = doc ?: return@rememberLauncherForActivityResult
        if (outUri == null) return@rememberLauncherForActivityResult
        busy = true
        status = ""
        isError = false
        scope.launch {
            try {
                val pages = withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(outUri, "wt")).use {
                        LocalDocxTools.exportPdf(current, it)
                    }
                }
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                status = "已导出 $pages 页高清 A4 PDF"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                isError = true
                status = "保存 PDF 失败，请更换保存路径重试。"
            } finally {
                busy = false
            }
        }
    }

    val cardShape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(BrandGreen.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Description, null, tint = BrandGreen, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("离线 Word 转 A4 PDF", color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("纯本机解析段落与表格 · 零上传零隐私泄露", color = InkGray, fontSize = 12.sp)
            }
        }

        OutlinedButton(
            enabled = !busy,
            onClick = {
                picker.launch(
                    arrayOf(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/octet-stream",
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Outlined.FileOpen, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (doc == null) "选择手机里的 .docx 文档" else "重新选择 .docx 文档")
        }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)))

        doc?.let { current ->
            val paperShape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(paperShape)
                    .background(Color.White)
                    .border(1.dp, Color(0xFFE2E8F0), paperShape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        current.fileName,
                        color = Color(0xFF0F172A),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${current.charCount} 字 · 约 ${current.estimatedPages} 页",
                        color = Color(0xFF64748B),
                        fontSize = 11.sp,
                    )
                }
                HorizontalDivider(color = Color(0xFFF1F5F9))
                current.blocks.take(5).forEach { block ->
                    when (block) {
                        is DocxBlock.Paragraph -> Text(
                            block.text,
                            color = if (block.headingLevel > 0) Color(0xFF0F172A) else Color(0xFF334155),
                            fontSize = if (block.headingLevel == 1) 14.sp else 12.sp,
                            fontWeight = if (block.headingLevel > 0 || block.bold) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        is DocxBlock.Table -> Text(
                            "▤ 表格（${block.rows.size} 行 × ${block.rows.maxOfOrNull { it.size } ?: 0} 列）",
                            color = Color(0xFF2563EB),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (current.blocks.size > 5) {
                    Text("…… 还有 ${current.blocks.size - 5} 段内容", color = Color(0xFF94A3B8), fontSize = 11.sp)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    enabled = !busy,
                    onClick = {
                        val base = current.fileName.substringBeforeLast('.').ifBlank { "我的文档" }
                        savePdf.launch("$base.pdf")
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("保存为 PDF", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        status = ""
                        isError = false
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    LocalImageTools.file(context, "word_", ".pdf").also { target ->
                                        try {
                                            target.outputStream().use { LocalDocxTools.exportPdf(current, it) }
                                        } catch (e: Exception) {
                                            target.delete()
                                            throw e
                                        }
                                    }
                                }
                                val shareUri = LocalImageTools.uri(context, file)
                                val intent = Intent(Intent.ACTION_SEND)
                                    .setType("application/pdf")
                                    .putExtra(Intent.EXTRA_STREAM, shareUri)
                                    .also { it.clipData = ClipData.newRawUri(current.fileName, shareUri) }
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(intent, "分享 PDF"))
                                status = "已准备好分享 PDF"
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                isError = true
                                status = "导出分享失败，请重试。"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("发打印店")
                }
            }
        }

        if (status.isNotBlank()) {
            Text(
                status,
                color = if (isError) Color(0xFFDC2626) else Color(0xFF059669),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
