package com.fengkao.timetable.ui.schedule

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AddTask
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.CampusWeather
import com.fengkao.timetable.data.holiday.HolidayData
import com.fengkao.timetable.ui.onboarding.GuideAnchor
import com.fengkao.timetable.ui.onboarding.GuideMessage
import com.fengkao.timetable.ui.navigation.LocalPageActive
import com.fengkao.timetable.ui.campus.CampusPresentation
import com.fengkao.timetable.ui.campus.ClassPreview
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.data.model.ScheduleAdjustment
import com.fengkao.timetable.data.model.CourseMeta
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.data.todo.TodoCategory
import com.fengkao.timetable.ui.todo.CampusTodoDetailSheet
import com.fengkao.timetable.ui.todo.CampusTodoEditorSheet
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.LocalArrangeMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.fengkao.timetable.ui.glass.GlassElevation
import com.fengkao.timetable.ui.glass.liquidGlassSurface
import com.fengkao.timetable.ui.GlassBarState
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.IsDark
import com.fengkao.timetable.ui.theme.BrandGreenSoft
import com.fengkao.timetable.ui.theme.GlassControlColor
import com.fengkao.timetable.ui.theme.GlassEdge
import com.fengkao.timetable.ui.theme.GlassSelectedColor
import com.fengkao.timetable.ui.theme.SheetColor
import com.fengkao.timetable.ui.theme.GlassSurfaceColor
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.InkMid
import com.fengkao.timetable.ui.theme.appBackground
import com.fengkao.timetable.ui.theme.brandGradient
import com.fengkao.timetable.ui.theme.CoursePalette
import com.fengkao.timetable.ui.theme.paletteFor
import com.fengkao.timetable.ui.theme.paletteMapForCourses
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.collectLatest

private val DAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

// 学期/周次选框 chip 配色（浅/暗自适应，保证深色下可读）
private val ChipBg get() = if (IsDark) Color(0xFF3A3A42) else Color(0xFFEFF0F3)
private val ChipSelBg get() = if (IsDark) Color(0xFF2E5AAC) else Color(0xFFD8E2FF)
private val ChipText get() = if (IsDark) Color(0xFFE6E6ED) else Color(0xFF3C3C43)
private val ChipSelText get() = if (IsDark) Color(0xFFFFFFFF) else Color(0xFF0B2666)

/** 周次栏右侧的统一动作按钮：34dp 圆形浅绿底，图标由调用方给出 */
@Composable
private fun BarAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(BrandGreen.copy(alpha = if (enabled) 0.12f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private fun periodRangeText(pts: List<PeriodTime>, s: Int, e: Int): String {
    val st = pts.getOrNull(s - 1)?.startText() ?: "--:--"
    val en = pts.getOrNull(e - 1)?.endText() ?: "--:--"
    return "$st – $en"
}

/** 单节写「第3节」，连堂写「3-5节」：手动加的课常常只有一节，写 3-3 节读起来很怪。 */
private fun periodSpanText(start: Int, end: Int): String =
    if (end <= start) "第${start}节" else "${start}-${end}节"

/** 卡片仅顶部两角圆角，左右与底边铺满屏幕 */
private val ScheduleCardShape = RoundedCornerShape(24.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleScreen(
    viewModel: MainViewModel,
    campus: CampusPresentation,
    weather: CampusWeather?,
    onImport: () -> Unit,
    importGuide: GuideMessage?,
    requestManualCourse: Boolean,
    onManualRequestHandled: () -> Unit,
    onOverlayChange: (Boolean) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showWeekSheet by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    // 添加/编辑课程表单：仅顶部「+」或空态按钮打开；点空白格不做任何操作
    var addRequest by remember { mutableStateOf<AddCourseRequest?>(null) }
    var detailCourse by remember { mutableStateOf<CourseBlock?>(null) }
    var detailExamId by remember { mutableStateOf<String?>(null) }
    var editingExam by remember { mutableStateOf<CampusTodo?>(null) }
    // 备考详情/编辑为全屏二级页面：通知外层收起底部导航栏，避免保存按钮被底栏遮挡
    LaunchedEffect(detailExamId, editingExam) {
        onOverlayChange(detailExamId != null || editingExam != null)
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onOverlayChange(false) }
    }
    // 手动刷新课表：只有本次在本页发起过同步，结束后才提示，避免进页就弹旧消息
    var syncStartedHere by remember { mutableStateOf(false) }
    // 教务登录过期：结果里带「重新登录」时改为页面内提示条，给一个直达教务的按钮
    var syncNeedLogin by remember { mutableStateOf(false) }
    LaunchedEffect(state.syncingSchedule) {
        if (state.syncingSchedule) {
            syncStartedHere = true
        } else if (syncStartedHere) {
            syncStartedHere = false
            val msg = state.syncMessage
            if (msg != null && msg.contains("重新登录")) {
                syncNeedLogin = true
            } else if (msg != null) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val settings = state.settings
    val term = state.term ?: TermCalculator.autoTerm()
    val termStart = viewModel.termStartOf(settings, term)
    // 教务课表 + 用户手动添加课程（本地）合并展示
    val courses = (state.schedule?.courses.orEmpty()) + state.settings.customCourses.map { it.toCourseBlock() }
    val activePage = LocalPageActive.current
    LaunchedEffect(requestManualCourse, activePage) {
        if (requestManualCourse && activePage) {
            addRequest = AddCourseRequest()
            onManualRequestHandled()
        }
    }
    val paletteMap = remember(courses) { paletteMapForCourses(courses) }
    val today = campus.now.toLocalDate()

    // 周次完整性检测：老版本导入的课表如果 JS 没抓到周次文本会 fallback 成 1-16 周（weeksText 留空）。
    // 统计有多少门课满足「weeksText 空 + 全是 1-16 周」——数量 >= 3 时提示用户重新导入。
    val weekRecoverCandidates = remember(courses) {
        courses.count { c ->
            c.weeksText.isBlank() && c.weeks.size >= 14 && c.weeks.first() == 1 && c.weeks.last() == 16
        }
    }

    // 桌面 Widget 深链：点击 Widget 课程 → 打开对应课程详情
    LaunchedEffect(state.widgetCourseKey) {
        val key = state.widgetCourseKey ?: return@LaunchedEffect
        viewModel.consumeWidgetCourseKey()
        courses.firstOrNull { it.stableKey == key }?.let { detailCourse = it }
    }

    val scheduleBackdrop = rememberLayerBackdrop()
    // 首页励志短句：一轮内不重复，重启后继续使用洗牌牌堆
    val dailyQuote = rememberSaveable { com.fengkao.timetable.data.local.MotivationalQuotes.next(context) }
    val todayLabel = today.format(DateTimeFormatter.ofPattern("M月d日 · EEEE", Locale.CHINA))

    // 待办倒计时也要跟着走：「还剩 3 小时」不能停在打开页面的那一刻
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().layerBackdrop(scheduleBackdrop).background(appBackground()))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(bottom = com.fengkao.timetable.ui.FloatingTabBarClearance)) {
            // 顶部第一行：每日一句 + 日期/天气（整行给足宽度，最多两行不截断）；右侧仅保留主操作「添加」
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 9.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val quoteFontSize = when {
                        dailyQuote.length <= 10 -> 19.sp
                        dailyQuote.length <= 16 -> 17.sp
                        else -> 15.sp
                    }
                    Text(
                        dailyQuote,
                        fontSize = quoteFontSize,
                        lineHeight = (quoteFontSize.value * 1.32f).sp,
                        fontWeight = FontWeight.Bold,
                        color = InkDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(weather?.label ?: todayLabel, color = InkGray, fontSize = 12.sp)
                }
                IconButton(
                    onClick = { addRequest = AddCourseRequest() },
                    modifier = Modifier.size(34.dp).clip(CircleShape).background(BrandGreen.copy(alpha = 0.13f)),
                ) {
                    Icon(Icons.Filled.Add, "添加课程", tint = BrandGreen, modifier = Modifier.size(18.dp))
                }
            }
            // 登录失效提示：同步失败且是登录过期时，给出「重新登录」直达按钮
            if (syncNeedLogin) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFFFF5F5))
                        .border(1.dp, Color(0xFFFED7D7), RoundedCornerShape(14.dp))
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = Color(0xFFC53030), modifier = Modifier.size(16.dp))
                    Text(
                        "教务登录已过期，重新登录一次即可恢复同步",
                        color = Color(0xFF9B2C2C),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        syncNeedLogin = false
                        onImport()
                    }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Text("重新登录", color = Color(0xFFC53030), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { syncNeedLogin = false }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Outlined.Close, "关闭提示", tint = Color(0xFF9B2C2C), modifier = Modifier.size(15.dp))
                    }
                }
            }
            // 迁移提示：检测到老版本 JS fallback 的 1-16 周数据
            if (weekRecoverCandidates >= 3) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFFFF7E6))
                        .border(1.dp, Color(0xFFFFD591), RoundedCornerShape(14.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null, tint = Color(0xFFD48806), modifier = Modifier.size(16.dp))
                    Text(
                        "检测到 $weekRecoverCandidates 门课程的周次可能未正确识别（当前按 1-16 周显示），建议重新导入课表",
                        color = Color(0xFF874D00),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onImport, modifier = Modifier.height(28.dp)) {
                        Text("重新导入", fontSize = 12.sp, color = Color(0xFFD48806))
                    }
                }
            }
            ClassPreview(campus, Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                .liquidGlassSurface(backdrop = scheduleBackdrop, elevation = GlassElevation.Elevated, corner = 25.dp)
                .padding(horizontal = 13.dp, vertical = 9.dp))
            // 第二行：周次 + 学期 + 本周，右侧放导入 / 刷新 / 搜索
            Row(
                Modifier.fillMaxWidth().height(42.dp).padding(start = 17.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("第 ${state.week} 周", color = BrandGreen, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(9.dp)).clickable { showWeekSheet = true }
                        .padding(horizontal = 7.dp, vertical = 6.dp))
                Spacer(Modifier.width(4.dp))
                Text(term.label, color = InkGray, fontSize = 11.sp, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val guide = importGuide.takeIf {
                    activePage && !showSearch && !showWeekSheet && detailCourse == null && addRequest == null
                }
                // 四个动作统一：34dp 圆形浅绿底 + 18dp 线性图标，视觉重量一致
                BarAction(onClick = { viewModel.jumpToday() }) {
                    Icon(Icons.Outlined.Today, "回到本周", tint = InkMid, modifier = Modifier.size(18.dp))
                }
                GuideAnchor(guide) { target ->
                    BarAction(onClick = onImport, modifier = target) {
                        Icon(Icons.Outlined.FileDownload, "导入课表", tint = InkMid, modifier = Modifier.size(18.dp))
                    }
                }
                // 手动刷新：直接同步一次教务课表（结果由 syncMessage 提示）
                BarAction(
                    onClick = { viewModel.syncScheduleNow() },
                    enabled = !state.syncingSchedule,
                ) {
                    if (state.syncingSchedule) {
                        CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 1.8.dp, color = BrandGreen)
                    } else {
                        Icon(Icons.Outlined.Refresh, "刷新课表", tint = InkMid, modifier = Modifier.size(18.dp))
                    }
                }
                BarAction(onClick = { showSearch = true }) {
                    Icon(Icons.Outlined.Search, "搜索课程", tint = InkMid, modifier = Modifier.size(18.dp))
                }
            }

            // 左右滑动切周
            Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(GlassSurfaceColor, ScheduleCardShape)
                        .border(1.dp, GlassEdge, ScheduleCardShape)
                        .clip(ScheduleCardShape)
                        .pointerDragWeekSwitch { delta -> viewModel.changeWeek(delta) }
                ) {
                    WeekAnimatedGrid(
                        state = state,
                        courses = courses,
                        paletteMap = paletteMap,
                        termStart = termStart,
                        today = today,
                        onCourseClick = { detailCourse = it },
                        onExamClick = { detailExamId = it.id },
                    )
                    if (courses.isEmpty()) {
                        // 空态：唯一醒目的导入 / 添加入口
                        Column(
                            Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.MenuBook, null, tint = InkGray, modifier = Modifier.size(30.dp))
                            Text("还没有课表", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                            Text("导入教务课表，或手动添加一门课", fontSize = 12.sp, color = InkGray)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(shape = RoundedCornerShape(50), color = BrandGreen, modifier = Modifier.clickable(onClick = onImport)) {
                                    Text("导入课表", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                }
                                Surface(shape = RoundedCornerShape(50), color = BrandGreen.copy(alpha = 0.12f),
                                    modifier = Modifier.clickable { addRequest = AddCourseRequest() }) {
                                    Text("添加课程", color = InkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- 添加 / 编辑课程表单（点空白格预填时间） ----
    addRequest?.let { request ->
        AddCourseSheet(
            request = request,
            courses = courses,
            termWeeks = state.termWeeks,
            currentWeek = state.week,
            periodTimes = settings.periodTimes(),
            onDismiss = { addRequest = null },
            onSave = { built ->
                val label = request.editing.firstOrNull()?.name ?: built.firstOrNull()?.name.orEmpty()
                if (request.editing.isNotEmpty()) {
                    viewModel.replaceCustomCourses(request.editing, built)
                    Toast.makeText(context, "已保存修改：$label", Toast.LENGTH_SHORT).show()
                } else {
                    built.forEach { viewModel.addCustomCourse(it) }
                    Toast.makeText(context, "已排入课表：$label", Toast.LENGTH_SHORT).show()
                }
                addRequest = null
            },
        )
    }

    // ---- 学期 / 周次选择 ----
    if (showWeekSheet) {
        ModalBottomSheet(
            onDismissRequest = { showWeekSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
        ) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text("学期", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (TermCalculator.selectableTerms(term) + state.availableTerms)
                        .distinct().sortedBy { it.rank }.forEach { t ->
                        FilterChip(
                            selected = t == term,
                            onClick = {
                                viewModel.selectTerm(t)
                                showWeekSheet = false
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ChipBg,
                                selectedContainerColor = ChipSelBg,
                                labelColor = ChipText,
                                selectedLabelColor = ChipSelText,
                            ),
                            label = { Text("${t.xnm}-${(t.xnm + 1) % 100} 第${t.term}学期") },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("教学周历", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        viewModel.jumpToday()
                        showWeekSheet = false
                    }) { Text("回到本周", color = BrandGreen) }
                }
                val realWeek = TermCalculator.weekOf(termStart, today)
                if (today.isBefore(termStart) || realWeek > state.termWeeks) {
                    Text(
                        if (today.isBefore(termStart)) "本学期尚未开始" else "本学期已结束（共 ${state.termWeeks} 周）",
                        fontSize = 12.sp,
                        color = InkGray,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                // 按周列出起止日期、假期（休）与调休补班（班），点击即跳转到该周
                Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    for (w in 1..state.termWeeks) {
                        val ws = TermCalculator.weekStart(termStart, w)
                        val we = ws.plusDays(6)
                        val days = (0..6).map { ws.plusDays(it.toLong()) }
                        // 与课表表头同口径（HolidayData.badgeFor）：以教务课表为准、国务院安排为辅
                        val weekAdjusted = adjustedCoursesForWeek(courses, settings, w)
                        val badges = days.associateWith { d ->
                            HolidayData.badgeFor(d, weekAdjusted.any { it.dayOfWeek == d.dayOfWeek.value })
                        }
                        val holidayNames = days.filter { badges[it] == "休" }
                            .mapNotNull { d -> HolidayData.holidayOn(d)?.name }.distinct()
                        val makeupDays = days.filter { badges[it] == "班" }
                        val selected = w == state.week
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) ChipSelBg else Color.Transparent)
                                .clickable {
                                    viewModel.selectWeek(w)
                                    showWeekSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "第 ${w} 周",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) ChipSelText else InkDark,
                                    )
                                    if (w == realWeek && !today.isBefore(termStart)) {
                                        Text(
                                            "本周",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(BrandGreen)
                                                .padding(horizontal = 6.dp, vertical = 1.5.dp),
                                        )
                                    }
                                }
                                Text(
                                    "${ws.monthValue}月${ws.dayOfMonth}日 – ${we.monthValue}月${we.dayOfMonth}日",
                                    fontSize = 11.5.sp,
                                    color = if (selected) ChipSelText.copy(alpha = 0.85f) else InkGray,
                                )
                            }
                            if (holidayNames.isNotEmpty()) {
                                Text(
                                    "休 ${holidayNames.joinToString("·")}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = BrandGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(BrandGreen.copy(alpha = 0.12f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            if (makeupDays.isNotEmpty()) {
                                Text(
                                    "班 " + makeupDays.joinToString("、") { "${it.monthValue}/${it.dayOfMonth}" },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFEA8C1B),
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0x1AEA8C1B))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    "日期与课程以教务系统为准；假期、调休参考国务院安排，补班日是否上课以教务课表为准。",
                    fontSize = 11.sp,
                    color = InkGray,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    // ---- 搜索 ----
    if (showSearch) {
        SearchSheet(
            courses = courses,
            paletteMap = paletteMap,
            periodTimes = settings.periodTimes(),
            nameOverrides = settings.nameOverrides,
            onDismiss = { showSearch = false },
            onPick = {
                showSearch = false
                detailCourse = it
            },
        )
    }

    // ---- 添加课程（可带「课表异动」预填） ----

    // ---- 课程详情 ----
    detailCourse?.let { course ->
        // 自排课程判定：stableKey + 地点 + 周次全部对得上才算自排课，避免误认同名教务课
        val customGroup = remember(course, settings.customCourses) {
            val matched = settings.customCourses.firstOrNull {
                val block = it.toCourseBlock()
                block.stableKey == course.stableKey && it.place == course.place && block.weeks == course.weeks
            }
            if (matched == null) emptyList() else settings.customCourses.filter { c ->
                c.name == matched.name && c.place == matched.place && c.teacher == matched.teacher &&
                    c.startWeek == matched.startWeek && c.endWeek == matched.endWeek &&
                    c.oddOnly == matched.oddOnly && c.evenOnly == matched.evenOnly
            }
        }
        var confirmDeleteCustom by remember(course.stableKey) { mutableStateOf(false) }
        var adjOpen by remember(course.stableKey) { mutableStateOf(false) }
        var iconPickerOpen by remember(course.stableKey) { mutableStateOf(false) }
        var renameOpen by remember(course.stableKey) { mutableStateOf(false) }
        val displayName = settings.nameOverrides[course.name] ?: course.name
        // 当前生效的课卡图标：手动固定 > 自动推断
        val iconMeta = settings.courseMeta[course.name]
        val currentIconKey = iconMeta?.icon ?: CourseIcons.inferKey(course.name)
        // 本课在当前查看周已有的调课记录：
        // - 原始课卡按 stableKey 对上 Cancel/Move
        // - Move 后的临时课卡（weeksText 带「临时调课」）节次变了，按新位置对上 Move
        // - AddExtra 生成的临时课（className 带 tmp_adj_ 前缀）按名称+时间对上
        val courseAdjustments = settings.scheduleAdjustments.filter { adj ->
            adj.week == state.week && when (adj) {
                is ScheduleAdjustment.Cancel -> adj.stableKey == course.stableKey
                is ScheduleAdjustment.Move ->
                    adj.stableKey == course.stableKey ||
                        (course.weeksText.startsWith("临时调课") &&
                            adj.newDay == course.dayOfWeek &&
                            adj.newStartPeriod == course.startPeriod &&
                            adj.newEndPeriod == course.endPeriod)
                is ScheduleAdjustment.AddExtra -> course.className.startsWith("tmp_adj_") &&
                    adj.name == course.name && adj.dayOfWeek == course.dayOfWeek &&
                    adj.startPeriod == course.startPeriod && adj.endPeriod == course.endPeriod
            }
        }
        // 详情页在「查看/编辑」开着时收起：两层 BottomSheet 叠在一起，下层卡片会透上来，
        // 看起来像渲染错位；关掉上层（保存/返回）详情页会原样回来
        if (!adjOpen && !iconPickerOpen && !renameOpen && !confirmDeleteCustom) {
            CourseDetailSheet(
                course = course,
                displayName = displayName,
                periodTimes = settings.periodTimes(),
                currentWeek = state.week,
                adjustments = courseAdjustments,
                currentIconKey = currentIconKey,
                onDismiss = { detailCourse = null },
                onOpenAdjust = { adjOpen = true },
                onRemoveAdjustment = {
                    viewModel.removeScheduleAdjustment { old -> old == it }
                    Toast.makeText(context, "已撤销该调整", Toast.LENGTH_SHORT).show()
                },
                onOpenIconPicker = { iconPickerOpen = true },
                onOpenRename = { renameOpen = true },
                isCustomCourse = customGroup.isNotEmpty(),
                onEditCustom = {
                    if (customGroup.isNotEmpty()) {
                        detailCourse = null
                        addRequest = AddCourseRequest(editing = customGroup)
                    }
                },
                onDeleteCustom = { confirmDeleteCustom = true },
            )
        }
        if (confirmDeleteCustom && customGroup.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { confirmDeleteCustom = false },
                title = { Text("删除自排课程？", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "将删除《${customGroup.first().name}》的全部 ${customGroup.size} 个上课时段，删除后无法恢复。",
                        color = InkMid,
                        fontSize = 14.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.replaceCustomCourses(customGroup, emptyList())
                        confirmDeleteCustom = false
                        detailCourse = null
                        Toast.makeText(context, "已删除自排课程：${customGroup.first().name}", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("删除", color = Color(0xFFE11D48), fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteCustom = false }) {
                        Text("取消", color = InkMid)
                    }
                },
            )
        }
        if (iconPickerOpen) {
            IconPickerSheet(
                selectedKey = currentIconKey,
                autoSelected = iconMeta?.icon == null,
                onDismiss = { iconPickerOpen = false },
                onPick = { key ->
                    val old = settings.courseMeta[course.name] ?: CourseMeta()
                    viewModel.setCourseMeta(course.name, old.copy(icon = key))
                    iconPickerOpen = false
                    if (key == null) Toast.makeText(context, "已恢复自动匹配", Toast.LENGTH_SHORT).show()
                    else Toast.makeText(context, "图标已固定", Toast.LENGTH_SHORT).show()
                },
            )
        }
        if (renameOpen) {
            RenameCourseDialog(
                original = course.name,
                current = displayName,
                onDismiss = { renameOpen = false },
                onSave = { value ->
                    viewModel.setCourseDisplayName(course.name, value)
                    renameOpen = false
                    Toast.makeText(
                        context,
                        if (value.isBlank()) "已恢复官方课程名" else "课程简称已保存",
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }
        if (adjOpen) {
            AdjustmentSheet(
                course = course,
                week = state.week,
                periodTimes = settings.periodTimes(),
                onDismiss = { adjOpen = false },
                onAdd = { adj ->
                    viewModel.addScheduleAdjustment(adj)
                    adjOpen = false
                    Toast.makeText(context, "第${state.week}周课表已调整", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    detailExamId?.let { id ->
        val exam = state.campusTodos.firstOrNull { it.id == id }
        if (exam == null) {
            detailExamId = null
        } else if (editingExam == null) {
            CampusTodoDetailSheet(
                todo = exam,
                nowMillis = System.currentTimeMillis(),
                onDismiss = { detailExamId = null },
                onEdit = { editingExam = exam },
                onToggleDone = {
                    viewModel.setCampusTodoDone(exam.id, !exam.done)
                    detailExamId = null
                },
                onDelete = {
                    viewModel.deleteCampusTodo(exam.id)
                    detailExamId = null
                },
            )
        }
    }

    editingExam?.let { exam ->
        CampusTodoEditorSheet(
            existing = exam,
            initialCategory = TodoCategory.EXAM,
            termStart = termStart,
            currentWeek = state.week,
            termWeeks = state.termWeeks,
            knownCourses = remember(courses) { courses.map { it.name }.distinct() },
            knownCourseOptions = remember(courses) {
                courses.distinctBy { it.name }
                    .map { com.fengkao.timetable.ui.todo.ExamCourseOption(it.name, it.dayOfWeek, it.startPeriod, it.endPeriod) }
            },
            periodTimes = settings.periodTimes(),
            onDismiss = { editingExam = null },
            onSave = { updated ->
                viewModel.saveCampusTodo(updated)
                editingExam = null
            },
        )
    }

}

// ---------------------------------------------------------------- 周视图网格

/**
 * 计算某周实际展示的课程：按周次筛选并排除隐藏课程，再合并临时调课
 * （Cancel 删除 / Move 替换 / AddExtra 追加）。
 * 课表网格与教学周历的「补班日是否有课」判断共用此函数，保证口径一致。
 */
private fun adjustedCoursesForWeek(
    courses: List<CourseBlock>,
    settings: com.fengkao.timetable.data.local.AppSettings,
    week: Int,
): List<CourseBlock> {
    val wc = courses.filter { it.coversWeek(week) && it.stableKey !in settings.hiddenCourses }
    val adj = settings.scheduleAdjustments.filter { it.week == week }
    val result = wc.toMutableList()
    adj.filterIsInstance<ScheduleAdjustment.Cancel>().forEach { c ->
        result.retainAll { it.stableKey != c.stableKey }
    }
    adj.filterIsInstance<ScheduleAdjustment.Move>().forEach { m ->
        val idx = result.indexOfFirst { it.stableKey == m.stableKey }
        if (idx >= 0) result[idx] = m.toCourseBlock(result[idx])
    }
    adj.filterIsInstance<ScheduleAdjustment.AddExtra>().forEach { e ->
        result += CourseBlock(
            name = e.name, place = e.place, teacher = e.teacher, campus = "",
            dayOfWeek = e.dayOfWeek, startPeriod = e.startPeriod, endPeriod = e.endPeriod,
            weeks = listOf(week), weeksText = "临时课（第${week}周）",
            className = "tmp_adj_${week}_${e.dayOfWeek}",
        )
    }
    return result
}

@Composable
private fun WeekAnimatedGrid(
    state: com.fengkao.timetable.ui.MainUiState,
    courses: List<CourseBlock>,
    paletteMap: Map<String, CoursePalette>,
    termStart: LocalDate,
    today: LocalDate,
    onCourseClick: (CourseBlock) -> Unit,
    onExamClick: (CampusTodo) -> Unit = {},
) {
    val settings = state.settings
    AnimatedContent(
        targetState = state.week,
        transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            val move = tween<IntOffset>(300, easing = FastOutSlowInEasing)
            (slideInHorizontally(move) { it * dir } + fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(move) { -it * dir } + fadeOut(tween(180)))
        },
        label = "weekSlide",
    ) { week ->
        val ws = TermCalculator.weekStart(termStart, week)
        val adjustedCourses = adjustedCoursesForWeek(courses, settings, week)
        val we = ws.plusDays(6)
        // 课卡图标映射：用户手动固定的优先，否则按课名自动推断
        val iconMap = remember(courses, settings.courseMeta) {
            courses.associate { c ->
                c.name to (settings.courseMeta[c.name]?.icon ?: CourseIcons.inferKey(c.name))
            }
        }
        val weekExams = state.campusTodos.filter { todo ->
            !todo.done &&
                todo.category == TodoCategory.EXAM &&
                todo.deadlineDate?.let { d -> !d.isBefore(ws) && !d.isAfter(we) } == true
        }
        val dow = today.takeIf { !it.isBefore(ws) && !it.isAfter(we) }
        val listScroll = rememberScrollState()
        SyncBarScrim(listScroll)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val rowCount = maxOf(10, adjustedCourses.maxOfOrNull { it.endPeriod } ?: 0)
            val rowHeight = ((maxHeight - ScheduleHeaderHeight) / rowCount).coerceIn(34.dp, ScheduleRowHeight)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(listScroll)
            ) {
                ScheduleGrid(
                    weekCourses = adjustedCourses,
                    weekExams = weekExams,
                    weekStart = ws,
                    today = dow,
                    periodTimes = settings.periodTimes(),
                    paletteMap = paletteMap,
                    iconMap = iconMap,
                    nameOverrides = settings.nameOverrides,
                    showWeekend = settings.showWeekend,
                    onCourseClick = onCourseClick,
                    onExamClick = onExamClick,
                    rowHeight = rowHeight,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 通用组件


/** 课表滚动 → 底栏遮罩联动（滚动时加深，静止回透） */
@Composable
private fun SyncBarScrim(scrollState: androidx.compose.foundation.ScrollState) {
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }
            .collectLatest { scrolling ->
                animate(
                    initialValue = GlassBarState.scrimBoost,
                    targetValue = if (scrolling) 1f else 0f,
                    animationSpec = tween(400),
                ) { v, _ -> GlassBarState.scrimBoost = v }
            }
    }
}

/** 左右拖拽切换上一周/下一周 */
private fun Modifier.pointerDragWeekSwitch(onSwitch: (Int) -> Unit): Modifier =
    pointerInput(Unit) {
        var acc = 0f
        detectHorizontalDragGestures(
            onDragStart = { acc = 0f },
            onDragEnd = {
                if (acc < -90f) onSwitch(1) else if (acc > 90f) onSwitch(-1)
            },
        ) { change, dragAmount ->
            acc += dragAmount
            change.consume()
        }
    }

// ---------------------------------------------------------------- 课程详情

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseDetailSheet(
    course: CourseBlock,
    displayName: String,
    periodTimes: List<PeriodTime>,
    currentWeek: Int,
    adjustments: List<ScheduleAdjustment>,
    currentIconKey: String?,
    onDismiss: () -> Unit,
    onOpenAdjust: () -> Unit,
    onRemoveAdjustment: (ScheduleAdjustment) -> Unit,
    onOpenIconPicker: () -> Unit,
    onOpenRename: () -> Unit,
    isCustomCourse: Boolean = false,
    onEditCustom: () -> Unit = {},
    onDeleteCustom: () -> Unit = {},
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 用课程自己的配色和首字做图标：与课表网格里的色块对得上，
                // 比所有课共用一个蓝色书本更能让人确认「点对了哪门课」
                CourseMonogram(displayName, size = 58.dp, corner = 17.dp, fontSize = 23.sp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        displayName,
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${course.teacher.ifBlank { "教师待定" }} · ${course.place.ifBlank { "教室待定" }}",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = InkMid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            // 本周调整：主操作前置到详情顶部（停课 / 调课 / 补课，仅当前周生效）
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandGreen)
                    .clickable(onClick = onOpenAdjust)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp), tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (adjustments.isEmpty()) "调整本周" else "继续调整本周",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        "停课 / 调课 / 补课 · 仅第${currentWeek}周生效",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
                Text("›", fontSize = 18.sp, color = Color.White)
            }
            adjustments.forEach { adj ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "• ${adjustmentDesc(adj)}",
                        fontSize = 12.sp,
                        color = InkMid,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onRemoveAdjustment(adj) }) {
                        Text("撤销", fontSize = 12.sp, color = Color(0xFFE11D48))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            DetailInfoRow(
                Icons.Outlined.Schedule, "时间",
                "${DAY_NAMES[course.dayOfWeek - 1]} ${periodRangeText(periodTimes, course.startPeriod, course.endPeriod)}（${periodSpanText(course.startPeriod, course.endPeriod)}）",
            )
            DetailInfoRow(Icons.Outlined.Notes, "周次", course.weeksText.ifBlank { course.weeks.joinToString("、") })
            DetailInfoRow(Icons.Outlined.LocationOn, "地点", course.place.ifBlank { "—" })
            DetailInfoRow(Icons.Outlined.Person, "教师", course.teacher.ifBlank { "—" })
            DetailInfoRow(Icons.Outlined.LocationCity, "校区", course.campus.ifBlank { "—" })
            DetailInfoRow(Icons.Outlined.School, "教学班", course.className.ifBlank { "—" })

            Spacer(Modifier.height(14.dp))
            // 课程图标：默认按课名自动匹配，点开可选固定某个图标
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ChipBg)
                    .clickable(onClick = onOpenIconPicker)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    CourseIcons.byKey(currentIconKey) ?: Icons.Outlined.AutoAwesome,
                    null,
                    Modifier.size(18.dp),
                    tint = BrandGreen,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "课程图标 · 点击更换",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkDark,
                    modifier = Modifier.weight(1f),
                )
                Text("›", fontSize = 16.sp, color = InkGray)
            }

            Spacer(Modifier.height(10.dp))
            // 课程简称：教务官方课名过长时，可改成自己习惯的短名；随时可再次修改或恢复
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ChipBg)
                    .clickable(onClick = onOpenRename)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.MenuBook, null, Modifier.size(18.dp), tint = BrandGreen)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("课程简称", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = InkDark)
                    Text(
                        if (displayName == course.name) "当前使用官方课名，点击自定义"
                        else "当前简称：$displayName",
                        fontSize = 11.sp,
                        color = InkGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("›", fontSize = 16.sp, color = InkGray)
            }

            if (isCustomCourse) {
                Spacer(Modifier.height(10.dp))
                // 自排课程：可二次编辑（名称/地点/教师/时段/周次整体带出）
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ChipBg)
                        .clickable(onClick = onEditCustom)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp), tint = BrandGreen)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("编辑自排课程", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = InkDark)
                        Text(
                            "修改名称、地点、教师、时段或周次",
                            fontSize = 11.sp,
                            color = InkGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("›", fontSize = 16.sp, color = InkGray)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ChipBg)
                        .clickable(onClick = onDeleteCustom)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp), tint = Color(0xFFE11D48))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "删除自排课程",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE11D48),
                        modifier = Modifier.weight(1f),
                    )
                    Text("›", fontSize = 16.sp, color = InkGray)
                }
            }

        }
    }
}

/** 课程首字色块：用课程自身配色，和课表网格里的色块一一对应。 */
@Composable
private fun CourseMonogram(
    name: String,
    size: androidx.compose.ui.unit.Dp,
    corner: androidx.compose.ui.unit.Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
) {
    val pal = paletteFor(name)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner)).background(pal.container),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).ifBlank { "课" },
            color = pal.title,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun RenameCourseDialog(
    original: String,
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember(current, original) { mutableStateOf(if (current == original) "" else current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义课程简称", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("官方课名：$original", color = InkGray, fontSize = 12.sp)
                OutlinedTextField(
                    value = value,
                    onValueChange = { if (it.length <= 40 && it.none(Char::isISOControl)) value = it },
                    singleLine = true,
                    placeholder = { Text("例如：电力系统", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("留空即恢复官方课名；简称只影响本机显示，不改动教务原始数据。", color = InkGray, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(value.trim()) }) { Text("保存", color = BrandGreen) }
        },
        dismissButton = {
            TextButton(onClick = { onSave("") }) { Text("恢复官方课名") }
        },
    )
}

@Composable
private fun DetailInfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(17.dp), tint = InkGray)
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 13.sp, color = InkGray, modifier = Modifier.width(44.dp))
        Text(
            value,
            fontSize = 13.sp,
            color = InkDark,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 调课记录的一句话描述（详情页列表 / 撤销用） */
private fun adjustmentDesc(adj: ScheduleAdjustment): String = when (adj) {
    is ScheduleAdjustment.Cancel -> "第${adj.week}周停课"
    is ScheduleAdjustment.Move ->
        "第${adj.week}周调至 ${DAY_NAMES[adj.newDay - 1]} ${periodSpanText(adj.newStartPeriod, adj.newEndPeriod)}" +
            adj.newPlace.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    is ScheduleAdjustment.AddExtra ->
        "第${adj.week}周加临时课「${adj.name}」 ${DAY_NAMES[adj.dayOfWeek - 1]} ${periodSpanText(adj.startPeriod, adj.endPeriod)}" +
            adj.place.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
}

// ---------------------------------------------------------------- 课程图标

/** 图标选择器：第一项「自动」恢复按课名推断，其余为固定图标 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun IconPickerSheet(
    selectedKey: String?,
    autoSelected: Boolean,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("课程图标", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = InkDark)
            Spacer(Modifier.height(2.dp))
            Text(
                "默认按课程类型自动匹配；固定后课表卡片将一直使用所选图标",
                fontSize = 12.sp,
                color = InkGray,
            )
            Spacer(Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconPickCell(
                    icon = Icons.Outlined.AutoAwesome,
                    label = "自动",
                    selected = autoSelected,
                    onClick = { onPick(null) },
                )
                CourseIcons.POOL.forEach { (key, icon) ->
                    IconPickCell(
                        icon = icon,
                        label = key,
                        selected = !autoSelected && key == selectedKey,
                        onClick = { onPick(key) },
                    )
                }
            }
        }
    }
}

@Composable
private fun IconPickCell(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ChipSelBg else ChipBg)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (selected) ChipSelText else ChipText)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 10.sp, color = if (selected) ChipSelText else ChipText)
    }
}

// ---------------------------------------------------------------- 临时调课

/** 调课类型：停课 / 调时间地点 / 加临时课 */
private enum class AdjMode { CANCEL, MOVE, EXTRA }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdjustmentSheet(
    course: CourseBlock,
    week: Int,
    periodTimes: List<PeriodTime>,
    onDismiss: () -> Unit,
    onAdd: (ScheduleAdjustment) -> Unit,
) {
    val maxPeriod = periodTimes.size
    var mode by remember { mutableStateOf<AdjMode?>(null) }
    // Move 表单：默认预填原时间，改哪儿点哪儿
    var mvDay by remember { mutableStateOf(course.dayOfWeek) }
    var mvStart by remember { mutableStateOf(course.startPeriod) }
    var mvEnd by remember { mutableStateOf(course.endPeriod) }
    var mvPlace by remember { mutableStateOf("") }
    // AddExtra 表单：默认排在这门课后面，少点两下
    var exName by remember { mutableStateOf("") }
    var exDay by remember { mutableStateOf(course.dayOfWeek) }
    var exStart by remember { mutableStateOf((course.endPeriod + 1).coerceAtMost(maxPeriod)) }
    var exEnd by remember { mutableStateOf((course.endPeriod + 2).coerceAtMost(maxPeriod)) }
    var exPlace by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("临时调课 · 第 $week 周", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = InkDark)
            Spacer(Modifier.height(2.dp))
            Text(
                "${course.name} · 原时间 ${DAY_NAMES[course.dayOfWeek - 1]} ${periodSpanText(course.startPeriod, course.endPeriod)}",
                fontSize = 12.sp,
                color = InkGray,
            )
            Spacer(Modifier.height(14.dp))

            when (mode) {
                null -> {
                    AdjOption(Icons.Outlined.Schedule, "停课", "这周这门课不上了") { mode = AdjMode.CANCEL }
                    AdjOption(Icons.Outlined.CalendarMonth, "调整时间 / 地点", "换到别的星期、节次或教室") { mode = AdjMode.MOVE }
                    AdjOption(Icons.Outlined.AddTask, "加一节临时课", "讲座、班会等额外安排") { mode = AdjMode.EXTRA }
                }

                AdjMode.CANCEL -> {
                    Text(
                        "确定《${course.name}》第 $week 周停课？\n该周课表将不再显示这节课，原始课表不受影响。",
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        color = InkDark,
                    )
                    Spacer(Modifier.height(16.dp))
                    ConfirmButton("确定停课", BrandGreen) {
                        onAdd(ScheduleAdjustment.Cancel(course.stableKey, week))
                    }
                    Spacer(Modifier.height(8.dp))
                    BackLink { mode = null }
                }

                AdjMode.MOVE -> {
                    DayChips("新星期", mvDay) { mvDay = it }
                    PeriodChips("起始节", 1..maxPeriod, mvStart) {
                        mvStart = it
                        if (mvEnd < it) mvEnd = it
                    }
                    PeriodChips("结束节", 1..maxPeriod, mvEnd) {
                        mvEnd = it
                        if (it < mvStart) mvStart = it
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = mvPlace,
                        onValueChange = { mvPlace = it },
                        placeholder = { Text("新教室（留空保持不变）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    ConfirmButton("确认调整", BrandGreen) {
                        onAdd(
                            ScheduleAdjustment.Move(
                                course.stableKey, week, mvDay, mvStart, mvEnd, mvPlace.trim(),
                            )
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    BackLink { mode = null }
                }

                AdjMode.EXTRA -> {
                    OutlinedTextField(
                        value = exName,
                        onValueChange = { exName = it },
                        placeholder = { Text("课程 / 活动名称（如：班会）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    DayChips("星期", exDay) { exDay = it }
                    PeriodChips("起始节", 1..maxPeriod, exStart) {
                        exStart = it
                        if (exEnd < it) exEnd = it
                    }
                    PeriodChips("结束节", 1..maxPeriod, exEnd) {
                        exEnd = it
                        if (it < exStart) exStart = it
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = exPlace,
                        onValueChange = { exPlace = it },
                        placeholder = { Text("地点（可选）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    ConfirmButton("添加临时课", BrandGreen, enabled = exName.isNotBlank()) {
                        onAdd(
                            ScheduleAdjustment.AddExtra(
                                week, exName.trim(), exPlace.trim(), "", exDay, exStart, exEnd,
                            )
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    BackLink { mode = null }
                }
            }
        }
    }
}

/** 调课类型选择项 */
@Composable
private fun AdjOption(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChipBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = BrandGreen)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
            Text(subtitle, fontSize = 11.5.sp, color = InkGray)
        }
        Text("›", fontSize = 16.sp, color = InkGray)
    }
    Spacer(Modifier.height(8.dp))
}

/** 星期选择 chips（周一..周日，单行铺满） */
@Composable
private fun DayChips(label: String, selected: Int, onSelect: (Int) -> Unit) {
    Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkMid)
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DAY_NAMES.forEachIndexed { i, name ->
            FilterChip(
                selected = selected == i + 1,
                onClick = { onSelect(i + 1) },
                label = { Text(name.takeLast(1), fontSize = 12.sp) },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = ChipBg,
                    selectedContainerColor = ChipSelBg,
                    labelColor = ChipText,
                    selectedLabelColor = ChipSelText,
                ),
            )
        }
    }
    Spacer(Modifier.height(10.dp))
}

/** 节次选择 chips（横向滚动，选中即生效） */
@Composable
private fun PeriodChips(label: String, range: IntRange, selected: Int, onSelect: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkMid)
        Spacer(Modifier.width(8.dp))
        Text("第$selected 节", fontSize = 12.sp, color = BrandGreen, fontWeight = FontWeight.Medium)
    }
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        range.forEach { p ->
            FilterChip(
                selected = selected == p,
                onClick = { onSelect(p) },
                label = { Text("$p", fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = ChipBg,
                    selectedContainerColor = ChipSelBg,
                    labelColor = ChipText,
                    selectedLabelColor = ChipSelText,
                ),
            )
        }
    }
    Spacer(Modifier.height(10.dp))
}

/** 主操作按钮（停课确认 / 表单提交） */
@Composable
private fun ConfirmButton(text: String, color: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) color else color.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun BackLink(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text("← 返回选择", fontSize = 13.sp, color = InkGray)
    }
}

// ---------------------------------------------------------------- 搜索

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSheet(
    courses: List<CourseBlock>,
    paletteMap: Map<String, CoursePalette>,
    periodTimes: List<PeriodTime>,
    nameOverrides: Map<String, String> = emptyMap(),
    onDismiss: () -> Unit,
    onPick: (CourseBlock) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索课程 / 教师 / 教室") },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = InkGray) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            val trimmed = query.trim()
            val results = if (trimmed.isEmpty()) emptyList() else courses.filter {
                it.name.contains(trimmed, true) ||
                    (nameOverrides[it.name]?.contains(trimmed, true) == true) ||
                    it.teacher.contains(trimmed, true) ||
                    it.place.contains(trimmed, true)
            }
            if (results.isEmpty()) {
                Text(
                    if (trimmed.isEmpty()) "输入关键词查找本学期课程" else "没有匹配的课程",
                    fontSize = 13.sp,
                    color = InkGray,
                    modifier = Modifier.padding(vertical = 18.dp).fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    results.forEach { c ->
                        SearchResultRow(c, periodTimes, paletteMap, nameOverrides, onClick = { onPick(c) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    course: CourseBlock,
    periodTimes: List<PeriodTime>,
    paletteMap: Map<String, CoursePalette>,
    nameOverrides: Map<String, String> = emptyMap(),
    onClick: () -> Unit,
) {
    val pal = paletteMap[course.name] ?: paletteFor(course.name)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(pal.container))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(nameOverrides[course.name] ?: course.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
            Text(
                "${periodRangeText(periodTimes, course.startPeriod, course.endPeriod)} · ${course.place}",
                fontSize = 12.sp,
                color = InkMid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(DAY_NAMES[course.dayOfWeek - 1], fontSize = 12.sp, color = InkGray)
        Spacer(Modifier.width(8.dp))
        Text("第${course.startPeriod}-${course.endPeriod}节", fontSize = 12.sp, color = InkGray)
    }
}



