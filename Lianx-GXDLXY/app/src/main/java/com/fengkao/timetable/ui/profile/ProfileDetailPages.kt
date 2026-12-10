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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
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

@Composable
internal fun ToolOrderPage(settings: com.fengkao.timetable.data.local.AppSettings, model: MainViewModel) {
    val order = settings.toolOrder
    val persisted = if (order.isEmpty()) {
        com.fengkao.timetable.ui.tools.DEFAULT_GRID_TOOLS
    } else {
        com.fengkao.timetable.ui.tools.DEFAULT_GRID_TOOLS.sortedBy {
            order.indexOf(it.name).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE
        }
    }
    var local by remember(persisted) { mutableStateOf(persisted) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragFromIndex by remember { mutableIntStateOf(-1) }
    var dragToIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val itemHeight = 54.dp
    // 行高 + 8dp 间距，用于按整行换算拖动目标
    val rowStepPx = with(LocalDensity.current) { (itemHeight + 8.dp).toPx() }

    SettingsHint("长按条目拖动排序，其余条目平滑让位，松手后自动保存。")

    Text(
        "工具箱顺序",
        color = InkGray,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
    // 拖动期间不重排列表，仅按位移让位，避免被拖行下方出现空白
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        local.forEachIndexed { index, tool ->
            // 按工具名固定组合身份，重排后状态不串位
            key(tool.name) {
            val dragging = tool.name == draggingKey
            val scale by animateFloatAsState(if (dragging) 1.03f else 1f, label = "toolOrderScale")
            // 被拖行越过的行平滑移动一格
            val shiftSteps = when {
                dragging || draggingKey == null -> 0f
                dragFromIndex < dragToIndex && index in (dragFromIndex + 1)..dragToIndex -> -1f
                dragFromIndex > dragToIndex && index in dragToIndex until dragFromIndex -> 1f
                else -> 0f
            }
            val shiftPx by animateFloatAsState(
                targetValue = shiftSteps * rowStepPx,
                animationSpec = tween(180),
                label = "toolOrderShift",
            )
            val yOffset = if (dragging) dragOffset else shiftPx
            val latest by rememberUpdatedState(local)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .zIndex(if (dragging) 1f else 0f)
                    // 先按位移布局，再绘制缩放与阴影，阴影才能跟随拖动
                    .offset { IntOffset(0, yOffset.roundToInt()) }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        shadowElevation = if (dragging) 6.dp.toPx() else 0f
                        shape = RoundedCornerShape(16.dp)
                        clip = false
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardWhite)
                    .border(1.dp, GlassEdge, RoundedCornerShape(16.dp))
                    // 以工具名作为手势 key：列表重排后重建，避免组合复用导致拖错行
                    .pointerInput(tool.name) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                val i = latest.indexOfFirst { it.name == tool.name }
                                draggingKey = tool.name
                                dragFromIndex = i
                                dragToIndex = i
                                dragOffset = 0f
                            },
                            onDrag = { change, drag ->
                                change.consume()
                                dragOffset += drag.y
                                dragToIndex = (dragFromIndex + (dragOffset / rowStepPx).roundToInt())
                                    .coerceIn(0, latest.lastIndex)
                            },
                            onDragEnd = {
                                val from = dragFromIndex
                                val to = dragToIndex
                                draggingKey = null
                                dragFromIndex = -1
                                dragToIndex = -1
                                dragOffset = 0f
                                if (from >= 0 && to >= 0 && from != to) {
                                    local = local.toMutableList().apply { add(to, removeAt(from)) }
                                    model.setToolOrder(local.map { it.name })
                                }
                            },
                            onDragCancel = {
                                draggingKey = null
                                dragFromIndex = -1
                                dragToIndex = -1
                                dragOffset = 0f
                            },
                        )
                    }
                    .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tool.title, Modifier.weight(1f), color = InkDark, fontSize = 14.sp)
                    Icon(
                        Icons.Outlined.DragHandle,
                        contentDescription = "拖动排序",
                        tint = InkGray,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            }
        }
}

/**
 * 一键备考页面：设定考试周 → 按工作日自动排定 → 逐条预览编辑 → 确认写入。
 * 支持按课程勾选参与科目，可选生成考前 3 天、1 天复习提醒。
 */
@Composable
internal fun ExamBatchPage(model: MainViewModel) {
    val context = LocalContext.current
    val state by model.state.collectAsStateWithLifecycle()

    val courses = remember(state.schedule?.courses) {
        state.schedule?.courses.orEmpty().map { it.name }.distinct()
    }
    val selected = remember(courses) {
        mutableStateMapOf<String, Boolean>().apply { courses.forEach { put(it, true) } }
    }

    var examStart by remember { mutableStateOf(java.time.LocalDate.now().plusDays(7)) }
    var examEnd by remember { mutableStateOf(java.time.LocalDate.now().plusDays(13)) }
    var duration by remember { mutableIntStateOf(120) }
    var reviewReminder by remember { mutableStateOf(true) }
    val drafts = remember { mutableStateListOf<com.fengkao.timetable.data.todo.ExamDraft>() }
    var editingIndex by remember { mutableIntStateOf(-1) }

    fun pickDate(initial: java.time.LocalDate, onPick: (java.time.LocalDate) -> Unit) {
        android.app.DatePickerDialog(
            context,
            { _, y, m, d -> onPick(java.time.LocalDate.of(y, m + 1, d)) },
            initial.year, initial.monthValue - 1, initial.dayOfMonth,
        ).show()
    }

    SettingsHint("设定考试周后，系统按工作日每天两场（09:00 / 14:30）自动排定；生成后可逐条修改日期、时间、地点，确认后才写入日程。")

    SettingsSection("考试周") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { pickDate(examStart) { examStart = it } }) {
                Text("开始 ${examStart.monthValue}月${examStart.dayOfMonth}日", fontSize = 12.sp)
            }
            Text("—", color = InkGray)
            TextButton(onClick = { pickDate(examEnd) { examEnd = it } }) {
                Text("结束 ${examEnd.monthValue}月${examEnd.dayOfMonth}日", fontSize = 12.sp)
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

    SettingsSection("参与科目（${selected.count { it.value }}/${courses.size}）") {
        if (courses.isEmpty()) {
            SettingsHint("当前学期暂无课程，请先导入课表")
        }
        courses.forEach { name ->
            val checked = selected[name] == true
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { selected[name] = !checked }
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = { selected[name] = it })
                Text(state.settings.nameOverrides[name] ?: name, fontSize = 13.sp, color = InkDark)
            }
        }
    }

    SettingsSection {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = reviewReminder, onCheckedChange = { reviewReminder = it })
            Text("同时生成考前 3 天、1 天复习提醒", fontSize = 12.sp, color = InkGray)
        }
    }

    Button(
        onClick = {
            val picked = courses.filter { selected[it] == true }
            when {
                picked.isEmpty() -> Toast.makeText(context, "请先选择至少一门课程", Toast.LENGTH_SHORT).show()
                examEnd.isBefore(examStart) -> Toast.makeText(context, "考试周结束日期不能早于开始日期", Toast.LENGTH_SHORT).show()
                else -> {
                    val generated = model.buildExamDrafts(examStart, examEnd, picked, duration)
                    if (generated.isEmpty()) {
                        Toast.makeText(context, "考试周内没有工作日，请调整区间", Toast.LENGTH_SHORT).show()
                    } else {
                        drafts.clear()
                        drafts.addAll(generated)
                    }
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (drafts.isEmpty()) "生成考试安排预览" else "重新生成预览") }

    if (drafts.isNotEmpty()) {
        SettingsSection("预览 · 共 ${drafts.size} 场") {
            drafts.forEachIndexed { index, d ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.settings.nameOverrides[d.courseName] ?: d.courseName,
                            color = InkDark,
                            fontSize = 13.sp,
                        )
                        val timeText = "%02d:%02d".format(d.startHour, d.startMinute)
                        val locationText = if (d.location.isNotBlank()) " · ${d.location}" else ""
                        Text(
                            "${d.date.monthValue}月${d.date.dayOfMonth}日 $timeText · ${d.durationMinutes}分钟$locationText",
                            color = InkGray,
                            fontSize = 11.sp,
                        )
                    }
                    TextButton(onClick = { editingIndex = index }) { Text("编辑") }
                }
            }
        }
        Button(
            onClick = {
                val snapshot = drafts.toList()
                model.saveExamDrafts(snapshot, reviewReminder) { exams, reviews ->
                    val extra = if (reviews > 0) "、$reviews 条复习提醒" else ""
                    Toast.makeText(context, "已保存 $exams 场考试$extra", Toast.LENGTH_LONG).show()
                }
                drafts.clear()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("确认保存") }
    }

    if (editingIndex in drafts.indices) {
        DraftEditDialog(
            draft = drafts[editingIndex],
            onConfirm = { updated ->
                drafts[editingIndex] = updated
                editingIndex = -1
            },
            onDismiss = { editingIndex = -1 },
        )
    }
}

@Composable
private fun DraftEditDialog(
    draft: com.fengkao.timetable.data.todo.ExamDraft,
    onConfirm: (com.fengkao.timetable.data.todo.ExamDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var current by remember { mutableStateOf(draft) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑考试安排") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    current.courseName,
                    color = InkDark,
                    fontSize = 14.sp,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        android.app.DatePickerDialog(
                            context,
                            { _, y, m, d -> current = current.copy(date = java.time.LocalDate.of(y, m + 1, d)) },
                            current.date.year, current.date.monthValue - 1, current.date.dayOfMonth,
                        ).show()
                    }) { Text("日期 ${current.date.monthValue}月${current.date.dayOfMonth}日", fontSize = 12.sp) }
                    TextButton(onClick = {
                        android.app.TimePickerDialog(
                            context,
                            { _, hour, minute -> current = current.copy(startHour = hour, startMinute = minute) },
                            current.startHour, current.startMinute, true,
                        ).show()
                    }) { Text("时间 %02d:%02d".format(current.startHour, current.startMinute), fontSize = 12.sp) }
                }
                OutlinedTextField(
                    value = current.location,
                    onValueChange = { current = current.copy(location = it) },
                    label = { Text("考场（可留空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(current) }) { Text("完成") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        containerColor = CardWhite,
    )
}
