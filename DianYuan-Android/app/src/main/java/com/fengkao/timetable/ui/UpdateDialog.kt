package com.fengkao.timetable.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.BuildConfig
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.InkGray
import kotlin.math.roundToInt

/**
 * 应用更新对话框。
 *
 * @param state       更新状态（包含版本信息、下载进度、提示文案）
 * @param onUpdate    立即更新（应用内下载并安装）
 * @param onLater     稍后：本次启动不再提示
 * @param onSkip      跳过此版本：持久化，之后该版本不再提示
 */
@Composable
internal fun UpdateDialog(
    state: UpdateUiState,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
) {
    val info = state.info ?: return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { if (!state.downloading) onLater() },
        title = { Text("发现新版本 v${info.versionName.ifBlank { info.versionCode.toString() }}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "当前版本 v${BuildConfig.VERSION_NAME} · 最新版本 v${info.versionName.ifBlank { info.versionCode.toString() }}",
                    fontSize = 12.sp,
                    color = InkGray,
                )
                if (info.changelog.isNotBlank()) {
                    Text(
                        info.changelog,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
                if (state.downloading) {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = BrandGreen,
                    )
                    Text("正在下载 ${(state.progress * 100).roundToInt()}%", fontSize = 12.sp, color = InkGray)
                }
                state.message?.let { Text(it, fontSize = 12.sp, color = BrandGreen) }
                if (info.apkUrl.isNotBlank() || info.giteeUrl.isNotBlank() || info.quarkUrl.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        // 应用内所有镜像都失败时，交给系统浏览器下载（可走系统下载器与代理）
                        if (info.apkUrl.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)))
                                    }
                                },
                                modifier = Modifier.padding(0.dp),
                            ) { Text("浏览器下载", fontSize = 12.sp) }
                        }
                        if (info.giteeUrl.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.giteeUrl)))
                                    }
                                },
                                modifier = Modifier.padding(0.dp),
                            ) { Text("Gitee 下载", fontSize = 12.sp) }
                        }
                        if (info.quarkUrl.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.quarkUrl)))
                                    }
                                },
                                modifier = Modifier.padding(0.dp),
                            ) { Text("夸克网盘下载", fontSize = 12.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUpdate, enabled = !state.downloading) {
                Text(if (state.downloading) "下载中…" else "立即更新")
            }
        },
        dismissButton = {
            if (!info.force) {
                Row {
                    TextButton(onClick = onSkip, enabled = !state.downloading) { Text("跳过此版本") }
                    TextButton(onClick = onLater, enabled = !state.downloading) { Text("稍后") }
                }
            }
        },
    )
}
