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

/**
 * 「我的课程」精简区：恢复被隐藏的教务课程、删除手动添加的自排课程。
 * 完整课程编辑/隐藏入口在课程页的课程详情内，这里只做兜底管理。
 */
@Composable
internal fun MyCoursesSection(state: MainUiState, model: MainViewModel) {
    // 只列出当前学期的自排课程
    val term = state.term ?: com.fengkao.timetable.data.TermCalculator.autoTerm()
    val custom = state.settings.customCoursesFor(term)
    val hidden = state.settings.hiddenCourses
    if (custom.isEmpty() && hidden.isEmpty()) return
    var pendingDelete by remember { mutableStateOf<List<com.fengkao.timetable.data.model.CustomCourse>>(emptyList()) }
    val groups = custom.groupBy { listOf(it.name, it.place, it.teacher, it.startWeek, it.endWeek, it.oddOnly, it.evenOnly) }.values.toList()
    SettingsSection("我的课程") {
        if (hidden.isNotEmpty()) {
            SettingsItem(
                "恢复全部隐藏课程",
                Icons.Outlined.Visibility,
                "已隐藏 ${hidden.size} 门教务课程",
                divider = groups.isNotEmpty(),
            ) { model.restoreAllCourses() }
        }
        groups.forEachIndexed { index, group ->
            val first = group.first()
            val day = listOf("一", "二", "三", "四", "五", "六", "日").getOrElse(first.dayOfWeek - 1) { "?" }
            SettingsItem(
                state.settings.nameOverrides[first.name] ?: first.name,
                Icons.Outlined.Edit,
                "手动添加 · 周$day 第${first.startPeriod}-${first.endPeriod}节 · ${first.startWeek}-${first.endWeek}周",
                value = "删除",
                valueColor = DangerFg,
                divider = index < groups.lastIndex,
            ) { pendingDelete = group }
        }
    }
    if (pendingDelete.isNotEmpty()) {
        val group = pendingDelete
        AlertDialog(
            onDismissRequest = { pendingDelete = emptyList() },
            title = { Text("删除手动课程？") },
            text = { Text("将删除《${group.first().name}》的全部 ${group.size} 个时段。") },
            confirmButton = {
                TextButton(onClick = {
                    model.replaceCustomCourses(group, emptyList())
                    pendingDelete = emptyList()
                }) { Text("删除", color = DangerFg) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = emptyList() }) { Text("取消") } },
            containerColor = CardWhite,
        )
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
        if (terms.isEmpty()) {
            SettingsHint("暂无已缓存的学期课表，先从教务导入一次")
        } else {
            terms.forEach { t ->
                val isCurrent = t == current
                val start = state.settings.customTermStart(t)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isCurrent) BrandGreen.copy(alpha = 0.10f) else Color.Transparent)
                        .clickable(enabled = !isCurrent) { model.selectTerm(t) }
                        .padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        if (isCurrent) Icons.Outlined.CheckCircle else Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = if (isCurrent) BrandGreen else InkGray,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                t.label,
                                color = InkDark,
                                fontSize = 14.sp,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            if (isCurrent) {
                                Text(
                                    "当前",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(BrandGreen)
                                        .padding(horizontal = 6.dp, vertical = 1.5.dp),
                                )
                            }
                        }
                        Text(
                            buildString {
                                if (isCurrent) append("使用中 · ${state.schedule?.courses?.size ?: 0} 门课")
                                else append("点按切换到该学期")
                                if (start != null) append(" · 第一周 ${start.monthValue}/${start.dayOfMonth}")
                            },
                            color = if (isCurrent) BrandGreen else InkGray,
                            fontSize = 11.sp,
                        )
                    }
                    if (!isCurrent) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = BrandGreen.copy(alpha = 0.12f),
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { model.selectTerm(t) },
                        ) {
                            Text(
                                "切换",
                                color = InkDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                    IconButton(onClick = { pendingDelete = t }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "删除该学期",
                            tint = DangerFg,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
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


