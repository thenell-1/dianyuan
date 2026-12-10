package com.fengkao.timetable.ui.tools

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fengkao.timetable.ui.profile.SettingsSection
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun ImagePdfScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var images by remember { mutableStateOf<List<PdfImage>>(emptyList()) }
    val cameraFiles = remember { mutableSetOf<File>() }
    var camera by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var adjust by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(Unit) { onDispose { if (!busy) cameraFiles.forEach { it.delete() } } }
    fun removeCameraImages() {
        cameraFiles.forEach { it.delete() }
        cameraFiles.clear()
        images = images.filter { it.local == null }
    }
    fun create(action: suspend (List<PdfImage>) -> Unit) {
        if (busy || images.isEmpty()) return
        val pages = images.toList()
        busy = true
        message = ""
        scope.launch {
            try {
                action(pages)
                message = "已生成 ${pages.size} 页 A4 PDF"
                removeCameraImages()
            } catch (e: CancellationException) {
                removeCameraImages()
                throw e
            } catch (_: Exception) {
                message = "无法生成 PDF，请检查图片或换一个保存位置。"
            } finally { busy = false }
        }
    }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { photos ->
        images = (images + photos.map { PdfImage(it) }).take(20)
    }
    val capture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        camera?.let { f ->
            if (ok) images = images + PdfImage(LocalImageTools.uri(context, f), f)
            else { f.delete(); cameraFiles.remove(f) }
        }
        camera = null
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) create { pages ->
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { LocalImageTools.pdf(context, pages, it) }
            }
        }
    }
    SettingsSection("多页 A4 · 最多 20 张") {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy && images.size < 20, onClick = {
                    photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("从相册选图") }
                OutlinedButton(enabled = !busy && images.size < 20, onClick = {
                    try {
                        val f = LocalImageTools.file(context, "camera_", ".jpg")
                        cameraFiles.add(f)
                        camera = f
                        capture.launch(LocalImageTools.uri(context, f))
                    } catch (_: Exception) {
                        camera?.let { it.delete(); cameraFiles.remove(it) }
                        camera = null
                        message = "系统相机不可用，可以从相册选图。"
                    }
                }) { Text("拍照") }
            }
            images.forEachIndexed { index, image ->
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ImagePreview(image.uri, image.edit, Modifier.size(55.dp))
                    Text("第 ${index + 1} 页", Modifier.weight(1f).padding(start = 8.dp))
                    TextButton(enabled = !busy && index > 0, onClick = {
                        images = images.toMutableList().apply { add(index - 1, removeAt(index)) }
                    }) { Text("上移") }
                    TextButton(enabled = !busy, onClick = { adjust = index }) { Text("裁剪") }
                    TextButton(enabled = !busy, onClick = {
                        images = images.toMutableList().apply { removeAt(index) }
                        image.local?.let { it.delete(); cameraFiles.remove(it) }
                    }) { Text("移除") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy && images.isNotEmpty(), onClick = { save.launch("文档扫描.pdf") }) { Text("保存 PDF") }
                OutlinedButton(enabled = !busy && images.isNotEmpty(), onClick = {
                    create { pages ->
                        val file = withContext(Dispatchers.IO) {
                            LocalImageTools.file(context, "scan_", ".pdf").also { target ->
                                try { target.outputStream().use { LocalImageTools.pdf(context, pages, it) } }
                                catch (e: Exception) { target.delete(); throw e }
                            }
                        }
                        val uri = LocalImageTools.uri(context, file)
                        val intent = Intent(Intent.ACTION_SEND).setType("application/pdf")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .also { it.clipData = ClipData.newRawUri("文档扫描", uri) }
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(intent, "分享 PDF"))
                    }
                }) { Text("分享 PDF") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (message.isNotBlank()) Text(message)
        }
    }
    adjust?.let { index ->
        val image = images.getOrNull(index)
        if (image != null) CropDialog(image, { adjust = null }) { edited ->
            images = images.toMutableList().apply { set(index, image.copy(edit = edited)) }
            adjust = null
        }
    }
}

@Composable
private fun ImagePreview(uri: Uri, edit: ImageEdit, modifier: Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, uri, edit) {
        value = withContext(Dispatchers.IO) { runCatching { LocalImageTools.bitmap(context, uri, 480, edit) }.getOrNull() }
    }
    bitmap?.let { Image(it.asImageBitmap(), "图片预览", modifier) }
}

@Composable
private fun CropDialog(image: PdfImage, dismiss: () -> Unit, save: (ImageEdit) -> Unit) {
    var edit by remember { mutableStateOf(image.edit) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("裁剪和旋转") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    ImagePreview(image.uri, edit, Modifier.height(130.dp).width(200.dp))
                }
                TextButton(onClick = { edit = ImageEdit(turns = (edit.turns + 1) % 4) }) { Text("顺时针旋转 90°") }
                CropSlider("左侧", edit.left, { edit = edit.copy(left = it) })
                CropSlider("上方", edit.top, { edit = edit.copy(top = it) })
                CropSlider("右侧", edit.right, { edit = edit.copy(right = it) })
                CropSlider("下方", edit.bottom, { edit = edit.copy(bottom = it) })
            }
        }, confirmButton = { TextButton(onClick = { save(edit) }) { Text("应用") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
    )
}

@Composable
private fun CropSlider(label: String, value: Float, change: (Float) -> Unit) {
    Text("$label ${(value * 100).roundToInt()}%")
    Slider(value, change, valueRange = 0f..0.40f, steps = 19)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhotoCompressionScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uri by remember { mutableStateOf<Uri?>(null) }
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    var cap by remember { mutableIntStateOf(200) }
    var dimensions by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) { uri = it; bytes = null; message = "" }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { output ->
        val image = bytes
        if (output != null && image != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { checkNotNull(context.contentResolver.openOutputStream(output, "wt")).use { it.write(image) } }.isSuccess
            }
            message = if (ok) "已保存 JPEG 副本（${image.size} 字节）" else "保存失败，请换一个位置。"
        }
    }
    SettingsSection("本机处理 · 输出 JPEG 副本") {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedButton(enabled = !busy, onClick = {
                photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("选择照片") }
            uri?.let { ImagePreview(it, ImageEdit(), Modifier.height(100.dp).fillMaxWidth()) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(200, 100, 50, 0).forEach { size ->
                    FilterChip(cap == size, { cap = size; bytes = null; message = "" },
                        { Text(if (size == 0) "不限体积" else "≤ ${size}KB") }, enabled = !busy)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("保留比例", "一寸 295×413", "二寸 413×579").forEachIndexed { index, label ->
                    FilterChip(dimensions == index, { dimensions = index; bytes = null; message = "" }, { Text(label) }, enabled = !busy)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = uri != null && !busy, onClick = {
                    val input = checkNotNull(uri)
                    val (w,h) = when (dimensions) { 1 -> 295 to 413; 2 -> 413 to 579; else -> null to null }
                    val limit = cap.takeIf { it > 0 }?.times(1000)
                    busy = true
                    scope.launch {
                        try {
                            bytes = withContext(Dispatchers.IO) { LocalImageTools.jpeg(context, input, limit, w, h) }
                            message = "已压缩至 ${bytes?.size} 字节，可保存副本。"
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { bytes = null; message = "无法达到所选条件，请换一张图或调整尺寸和上限。" }
                        finally { busy = false }
                    }
                }) { Text("压缩照片") }
                OutlinedButton(enabled = bytes != null && !busy, onClick = { save.launch("报名照片.jpg") }) { Text("保存副本") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (message.isNotBlank()) Text(message)
        }
    }
}
