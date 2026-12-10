package com.fengkao.timetable.ui.profile

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.BuildConfig
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import com.fengkao.timetable.ui.MainUiState
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.theme.*
import kotlinx.coroutines.delay

@Composable
internal fun LoadingHint(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = BrandGreen)
        Text(text, color = InkGray, fontSize = 12.sp)
    }
}

@Composable
internal fun AboutPage(openLicenses: () -> Unit) {
    val context = LocalContext.current
    // 自适应图标（<adaptive-icon>）无法被 painterResource 加载，改用 PackageManager 取位图
    val appIcon = remember(context.packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName)
                .toBitmap()
                .asImageBitmap()
        }.getOrNull()
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (appIcon != null) {
            Image(
                bitmap = appIcon,
                contentDescription = "电院 Logo",
                modifier = Modifier.size(68.dp).clip(RoundedCornerShape(18.dp)),
            )
        } else {
            Icon(
                Icons.Outlined.School,
                contentDescription = "电院 Logo",
                modifier = Modifier.size(68.dp),
                tint = BrandGreen,
            )
        }
        Text("电院", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = InkDark)
        Text("版本 ${BuildConfig.VERSION_NAME}", color = InkGray, fontSize = 13.sp)
    }
    SettingsSection("隐私说明") {
        SettingsHint("课表、笔记与壁纸均保存在本机私有空间。电院无需注册，绝不保存教务密码，仅在教务导入与天气查询时联网。")
    }
    SettingsSection("支持与致谢") {
        SettingsItem("开源许可", Icons.Outlined.Description, "上游项目地址与致谢", onClick = openLicenses)
    }
}

@Composable
internal fun LicensesPage() {
    val context = LocalContext.current
    fun open(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        }
    }
    SettingsHint("电院基于以下开源项目二次开发，完整许可文本见各项目仓库。")
    SettingsSection("上游项目") {
        SettingsItem(
            "youwu", Icons.AutoMirrored.Outlined.OpenInNew,
            "主框架 · github.com/f3ngka0/youwu", divider = true,
        ) { open("https://github.com/f3ngka0/youwu") }
        SettingsItem(
            "WakeupSchedule_Kotlin", Icons.AutoMirrored.Outlined.OpenInNew,
            "教务导入 · github.com/YZune/WakeupSchedule_Kotlin", divider = true,
        ) { open("https://github.com/YZune/WakeupSchedule_Kotlin") }
        SettingsItem(
            "wakeup-course-schedule", Icons.AutoMirrored.Outlined.OpenInNew,
            "强智改造 · github.com/Matey-ace/wakeup-course-schedule",
        ) { open("https://github.com/Matey-ace/wakeup-course-schedule") }
    }
    SettingsHint("ZXing、backdrop 等第三方组件遵循各自开源协议。")
}

@Composable
internal fun CourseManagement(state: MainUiState, model: MainViewModel) {    val courses = state.schedule?.courses.orEmpty().sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod }))
    val custom = state.settings.customCourses
    val hidden = state.settings.hiddenCourses
    var pendingDelete by remember { mutableStateOf<com.fengkao.timetable.data.model.CustomCourse?>(null) }
    SettingsHint("教务课程隐藏仅影响本地显示，不影响同步数据")
    if (hidden.isNotEmpty()) TextButton(onClick = model::restoreAllCourses) { Text("恢复全部隐藏课程") }
    if (courses.isEmpty() && custom.isEmpty()) SettingsHint("暂无课程，可在课程页手动添加")
    if (courses.isNotEmpty()) SettingsSection("教务课程 · ${courses.size} 项") {
        courses.forEach { course ->
            val isHidden = course.stableKey in hidden
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(state.settings.nameOverrides[course.name] ?: course.name, color = if (isHidden) InkGray else InkDark, fontSize = 14.sp,
                        textDecoration = if (isHidden) TextDecoration.LineThrough else null)
                    val day = listOf("一", "二", "三", "四", "五", "六", "日").getOrElse(course.dayOfWeek - 1) { "?" }
                    Text("周$day 第${course.startPeriod}-${course.endPeriod}节 · ${course.place.ifBlank { "待定" }} · ${course.teacher.ifBlank { "—" }} · ${course.weeksText}",
                        color = InkGray, fontSize = 11.sp, lineHeight = 16.sp)
                }
                TextButton(onClick = { model.toggleCourseHidden(course.stableKey) }) { Text(if (isHidden) "显示" else "隐藏") }
            }
        }
    }
    if (custom.isNotEmpty()) SettingsSection("手动添加 · ${custom.size} 项") {
        custom.forEach { course ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(state.settings.nameOverrides[course.name] ?: course.name, color = InkDark, fontSize = 14.sp)
                    Text("第${course.startPeriod}-${course.endPeriod}节 · ${course.startWeek}-${course.endWeek}周", color = InkGray, fontSize = 11.sp)
                }
                TextButton(onClick = { pendingDelete = course }) { Text("删除", color = DangerFg) }
            }
        }
    }
    pendingDelete?.let { course ->
        AlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text("删除手动课程？") },
            text = { Text(course.name) }, confirmButton = { TextButton(onClick = { model.removeCustomCourse(course); pendingDelete = null }) { Text("删除", color = DangerFg) } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }, containerColor = CardWhite)
    }
}

/**
 * 多学期课表管理：列出本地已缓存的学期，支持切换与删除。
 * 删除只清本机课表快照，不影响教务系统数据，重新导入即可恢复。
 */
@Composable
internal fun TermManagementSection(state: MainUiState, model: MainViewModel, current: com.fengkao.timetable.data.TermSpec) {
    val terms = state.availableTerms.sortedByDescending { it.rank }
    var pendingDelete by remember { mutableStateOf<com.fengkao.timetable.data.TermSpec?>(null) }
    SettingsSection("多学期课表 · ${terms.size} 个学期") {
        if (terms.isEmpty()) SettingsHint("暂无已缓存的学期课表，先从教务导入一次")
        terms.forEach { t ->
            val isCurrent = t == current
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t.label, color = InkDark, fontSize = 14.sp)
                    Text(
                        if (isCurrent) "当前使用中 · ${state.schedule?.courses?.size ?: 0} 门课" else "点击切换到该学期",
                        color = if (isCurrent) BrandGreen else InkGray,
                        fontSize = 11.sp,
                    )
                }
                if (!isCurrent) TextButton(onClick = { model.selectTerm(t) }) { Text("切换") }
                TextButton(onClick = { pendingDelete = t }) { Text("删除", color = DangerFg) }
            }
        }
    }
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除该学期课表？") },
            text = { Text("将从本机清除「${target.label}」的课表缓存。教务系统数据不受影响，需要时可重新导入。") },
            confirmButton = {
                TextButton(onClick = {
                    model.removeTerm(target)
                    pendingDelete = null
                }) { Text("删除", color = DangerFg) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
            containerColor = CardWhite,
        )
    }
}

/**
 * 一键备考页面：按「结课前倒数第 N 节」批量排考，参数可调。
 * 本校考试多安排在结课前的最后两次课上，默认即倒数第 2 节、120 分钟、提前 3 天提醒。
 */
@Composable
internal fun ExamBatchPage(model: MainViewModel) {
    val context = LocalContext.current
    var leadPeriods by remember { mutableIntStateOf(2) }
    var duration by remember { mutableIntStateOf(120) }
    var remindDays by remember { mutableIntStateOf(3) }
    var onlyMissing by remember { mutableStateOf(true) }

    SettingsHint("以每门课结课周的那次课为基准，自动排到结课前的倒数第几节；生成后可到「日程」逐条修改。")

    SettingsSection("开考节次") {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (1..4).forEach { n ->
                FilterChip(
                    selected = leadPeriods == n,
                    onClick = { leadPeriods = n },
                    label = { Text(if (n == 1) "最后一节" else "倒数第${n}节", fontSize = 12.sp) },
                )
            }
        }
    }

    SettingsSection("考试时长") {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(60, 90, 120, 150).forEach { d ->
                FilterChip(
                    selected = duration == d,
                    onClick = { duration = d },
                    label = { Text("$d 分钟", fontSize = 12.sp) },
                )
            }
        }
    }

    SettingsSection("提前提醒") {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(0, 1, 3, 7).forEach { d ->
                FilterChip(
                    selected = remindDays == d,
                    onClick = { remindDays = d },
                    label = { Text(if (d == 0) "开考时" else "提前${d}天", fontSize = 12.sp) },
                )
            }
        }
    }

    SettingsSection {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = onlyMissing, onCheckedChange = { onlyMissing = it })
            Text("跳过已有备考提醒的课程", fontSize = 12.sp, color = InkGray)
        }
    }

    Button(
        onClick = {
            model.generateExamReminders(leadPeriods, duration, remindDays, onlyMissing) { added, skipped ->
                val message = when {
                    added == 0 && skipped > 0 -> "没有新增：$skipped 门课已有备考提醒"
                    added == 0 -> "当前学期没有可生成备考提醒的课程"
                    skipped > 0 -> "已生成 $added 门课程的备考提醒，跳过 $skipped 门已有提醒"
                    else -> "已生成 $added 门课程的备考提醒"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("为全部课程生成备考提醒") }
}
