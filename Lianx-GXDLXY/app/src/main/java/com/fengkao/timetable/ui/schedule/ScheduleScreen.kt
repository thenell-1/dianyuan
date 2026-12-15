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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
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
import com.fengkao.timetable.ui.onboarding.GuideAnchor
import com.fengkao.timetable.ui.onboarding.GuideMessage
import com.fengkao.timetable.ui.navigation.LocalPageActive
import com.fengkao.timetable.ui.campus.CampusPresentation
import com.fengkao.timetable.ui.campus.ClassPreview
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.CourseNote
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
    var showPlusSheet by remember { mutableStateOf(false) }
    var showRoommateShare by remember { mutableStateOf(false) }
    if (showRoommateShare) com.fengkao.timetable.ui.import.ScheduleShareDialog(viewModel) { showRoommateShare = false }
    // 画布排课模式：复用主课表本身做编辑器（不是再弹一个填表抽屉）
    var arrange by remember { mutableStateOf<ArrangeState?>(null) }
    // 排课模式下让底栏让位，否则液态玻璃底栏会压住底部表单
    val setArrangeMode = LocalArrangeMode.current
    LaunchedEffect(arrange != null) { setArrangeMode(arrange != null) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { setArrangeMode(false) }
    }
    var detailCourse by remember { mutableStateOf<CourseBlock?>(null) }
    // 正在编辑的自排课程（原有时段整体带出，保存后整体替换）
    var editingCustom by remember { mutableStateOf<List<com.fengkao.timetable.data.model.CustomCourse>>(emptyList()) }
    // 排课/编辑模式按系统返回键等同「取消」，不直接退出应用
    androidx.activity.compose.BackHandler(enabled = arrange != null) {
        arrange = null
        editingCustom = emptyList()
    }
    var detailExamId by remember { mutableStateOf<String?>(null) }
    var editingExam by remember { mutableStateOf<CampusTodo?>(null) }
    // 备考详情/编辑为全屏二级页面：通知外层收起底部导航栏，避免保存按钮被底栏遮挡
    LaunchedEffect(detailExamId, editingExam) {
        onOverlayChange(detailExamId != null || editingExam != null)
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onOverlayChange(false) }
    }
    val tutorialPrefs = remember(context) { context.getSharedPreferences("xiaosong_tutorial_hint", Context.MODE_PRIVATE) }
    var showTutorialHint by remember { mutableStateOf(!tutorialPrefs.getBoolean("dismissed", false)) }
    // 手动刷新课表：只有本次在本页发起过同步，结束后才提示，避免进页就弹旧消息
    var syncStartedHere by remember { mutableStateOf(false) }
    LaunchedEffect(state.syncingSchedule) {
        if (state.syncingSchedule) {
            syncStartedHere = true
        } else if (syncStartedHere) {
            syncStartedHere = false
            state.syncMessage?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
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
            arrange = buildArrangeState(courses, state.termWeeks)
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

    // 笔记提醒通知深链：点通知 → 打开对应课程详情，看笔记
    LaunchedEffect(state.noteCourseRequested) {
        val name = state.noteCourseRequested ?: return@LaunchedEffect
        viewModel.consumeNoteCourseRequest()
        courses.firstOrNull { it.name == name }?.let { detailCourse = it }
    }

    // 课程笔记一次载入常驻：几十条的小文件，进详情页再读会有可见的空白闪一下
    LaunchedEffect(Unit) {
        if (!state.courseNotesLoaded) viewModel.loadCourseNotes()
    }

    val scheduleBackdrop = rememberLayerBackdrop()
    // 首页励志短句：一轮内不重复，重启后继续使用洗牌牌堆
    val dailyQuote = rememberSaveable { com.fengkao.timetable.data.local.MotivationalQuotes.next(context) }
    val todayLabel = today.format(DateTimeFormatter.ofPattern("M月d日 · EEEE", Locale.CHINA))

    // 待办倒计时也要跟着走：「还剩 3 小时」不能停在打开页面的那一刻
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().layerBackdrop(scheduleBackdrop).background(appBackground()))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(bottom = if (arrange == null) com.fengkao.timetable.ui.FloatingTabBarClearance else 0.dp)) {
            if (arrange == null) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 9.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // 完整显示不省略：按长度自动缩小字号，避免超出可用宽度
                        val quoteFontSize = when {
                            dailyQuote.length <= 10 -> 20.sp
                            dailyQuote.length <= 16 -> 18.sp
                            else -> 16.sp
                        }
                        Text(dailyQuote, fontSize = quoteFontSize, fontWeight = FontWeight.Bold, color = InkDark)
                        Text(weather?.label ?: todayLabel, color = InkGray, fontSize = 12.sp)
                    }
                    val guide = importGuide.takeIf {
                        activePage && !showPlusSheet && !showSearch && !showWeekSheet &&
                            !showRoommateShare && detailCourse == null
                    }
                    GuideAnchor(guide) { target ->
                        HeaderGlassAction(Icons.Outlined.FileDownload, "导入课表", scheduleBackdrop, target, onImport)
                    }
                    HeaderGlassAction(Icons.Filled.Add, "添加课程", scheduleBackdrop) {
                        arrange = buildArrangeState(courses, state.termWeeks)
                    }
                }
                // 迁移提示：检测到老版本 JS fallback 的 1-16 周数据
                if (weekRecoverCandidates >= 3) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 8.dp)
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
                if (showTutorialHint) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(BrandGreen.copy(alpha = 0.11f))
                            .border(1.dp, BrandGreen.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                            .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.MenuBook, null, tint = BrandGreen, modifier = Modifier.size(16.dp))
                        Text(
                            "导入课表后可在小组件查看当日课程",
                            color = InkDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "×",
                            color = InkGray,
                            fontSize = 16.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    showTutorialHint = false
                                    tutorialPrefs.edit().putBoolean("dismissed", true).apply()
                                }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(47.dp).padding(start = 17.dp, end = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("第 ${state.week} 周", color = BrandGreen, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(9.dp)).clickable { showWeekSheet = true }
                            .padding(horizontal = 7.dp, vertical = 6.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(term.label, color = InkGray, fontSize = 11.sp, modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = BrandGreen.copy(alpha = 0.12f),
                        modifier = Modifier.clickable { viewModel.jumpToday() },
                    ) {
                        Text(
                            "本周",
                            color = InkDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    IconButton(
                        onClick = { viewModel.syncScheduleNow() },
                        enabled = !state.syncingSchedule,
                        modifier = Modifier.size(43.dp),
                    ) {
                        if (state.syncingSchedule) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(17.dp),
                                strokeWidth = 2.dp,
                                color = BrandGreen,
                            )
                        } else {
                            Icon(Icons.Outlined.Refresh, "刷新课表", tint = InkMid)
                        }
                    }
                    IconButton(onClick = { showPlusSheet = true }, modifier = Modifier.size(43.dp)) {
                        Icon(Icons.Outlined.MoreHoriz, "更多课表操作", tint = InkMid)
                    }
                }
            } else {
                // 排课模式下顶替问候与智能卡的窄条：把可视高度全部让给课表
                ArrangeTopBar(
                    onExit = { arrange = null; editingCustom = emptyList() },
                    text = if (editingCustom.isNotEmpty()) "编辑自排课程 · 拖动色块调整时段" else "画布排课模式 · 点空白格或拖色块",
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "第 ${state.week} 周",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkDark,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "点课表空白格开始排课",
                        fontSize = 11.sp,
                        color = InkGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 左右滑动切周，排课时把相同手势交给课程拖拽。
            Box(Modifier.weight(1f).padding(horizontal = if (arrange == null) 10.dp else 0.dp)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(GlassSurfaceColor, ScheduleCardShape)
                        .border(1.dp, GlassEdge, ScheduleCardShape)
                        .clip(ScheduleCardShape)
                        .then(
                            if (arrange == null) Modifier.pointerDragWeekSwitch { delta -> viewModel.changeWeek(delta) }
                            else Modifier
                        )
                ) {
                    WeekAnimatedGrid(
                        state = state,
                        courses = courses,
                        paletteMap = paletteMap,
                        termStart = termStart,
                        today = today,
                        draft = arrange?.let { a ->
                            GridDraft(
                                slots = a.slots,
                                activeIndex = a.activeIndex,
                                conflictIndexes = a.conflictIndexes,
                                label = a.name,
                                place = a.place,
                                onGesture = a::onGesture,
                            )
                        },
                        onCourseClick = { if (arrange == null) detailCourse = it },
                        onExamClick = { if (arrange == null) detailExamId = it.id },
                    )
                }
            }

            // 底部精简表单：只填"课程信息"，时间已经在上面拖好了
            arrange?.let { a ->
                ArrangePanel(
                    state = a,
                    periodTimes = settings.periodTimes(),
                    onCancel = { arrange = null; editingCustom = emptyList() },
                    onSave = {
                        val built = a.build()
                        val label = a.name.trim()
                        if (editingCustom.isNotEmpty()) {
                            viewModel.replaceCustomCourses(editingCustom, built)
                            editingCustom = emptyList()
                            arrange = null
                            Toast.makeText(context, "已保存修改：$label", Toast.LENGTH_SHORT).show()
                        } else {
                            built.forEach { viewModel.addCustomCourse(it) }
                            arrange = null
                            Toast.makeText(context, "已排入课表：$label", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
    }

    // ---- "+" 面板 ----
    if (showPlusSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPlusSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
        ) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text("更多操作", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
                Spacer(Modifier.height(8.dp))
                PlusAction(Icons.Outlined.Checkroom, "添加课程") {
                    showPlusSheet = false
                    arrange = buildArrangeState(courses, state.termWeeks)
                }
                PlusAction(Icons.Filled.Search, "搜索课程") { showPlusSheet = false; showSearch = true }
                PlusAction(Icons.Outlined.CalendarMonth, "切换学期 / 周次") { showPlusSheet = false; showWeekSheet = true }
                PlusAction(Icons.Filled.Today, "回到本周") { showPlusSheet = false; viewModel.jumpToday() }
                PlusAction(Icons.Outlined.FileDownload, "分享课表给室友") { showPlusSheet = false; showRoommateShare = true }
            }
        }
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

                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("周次", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkDark)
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
                    Spacer(Modifier.height(8.dp))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (w in 1..state.termWeeks) {
                        FilterChip(
                            selected = w == state.week,
                            onClick = {
                                viewModel.selectWeek(w)
                                showWeekSheet = false
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ChipBg,
                                selectedContainerColor = ChipSelBg,
                                labelColor = ChipText,
                                selectedLabelColor = ChipSelText,
                            ),
                            label = {
                                Text(if (w == realWeek && !today.isBefore(termStart)) "本周($w)" else "$w")
                            },
                        )
                    }
                }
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
        var noteEditor by remember(course.stableKey) { mutableStateOf<CourseNote?>(null) }
        var noteEditorOpen by remember(course.stableKey) { mutableStateOf(false) }
        // 查看与编辑分两层：点笔记先看（大图/全文），要改再点笔进编辑器
        var noteView by remember(course.stableKey) { mutableStateOf<CourseNote?>(null) }
        var adjOpen by remember(course.stableKey) { mutableStateOf(false) }
        var iconPickerOpen by remember(course.stableKey) { mutableStateOf(false) }
        var renameOpen by remember(course.stableKey) { mutableStateOf(false) }
        val displayName = settings.nameOverrides[course.name] ?: course.name
        // 当前生效的课卡图标：手动固定 > 自动推断
        val iconMeta = settings.courseMeta[course.name]
        val currentIconKey = iconMeta?.icon ?: CourseIcons.inferKey(course.name)
        val courseNotes = state.courseNotes.filter { it.course == course.name }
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
        if (!noteEditorOpen && noteView == null && !adjOpen && !iconPickerOpen && !renameOpen && !confirmDeleteCustom) {
            CourseDetailSheet(
                course = course,
                displayName = displayName,
                periodTimes = settings.periodTimes(),
                notes = courseNotes,
                currentWeek = state.week,
                adjustments = courseAdjustments,
                currentIconKey = currentIconKey,
                onDismiss = { detailCourse = null },
                onAddNote = {
                    noteEditor = null
                    noteEditorOpen = true
                },
                onOpenNote = { noteView = it },
                onToggleNoteDone = { viewModel.setCourseNoteDone(it.id, !it.done) },
                onOpenAdjust = { adjOpen = true },
                onRemoveAdjustment = {
                    viewModel.removeScheduleAdjustment { old -> old == it }
                    Toast.makeText(context, "已撤销该调整", Toast.LENGTH_SHORT).show()
                },
                onOpenIconPicker = { iconPickerOpen = true },
                onOpenRename = { renameOpen = true },
                isCustomCourse = customGroup.isNotEmpty(),
                onEditCustom = {
                    val src = customGroup.firstOrNull()
                    if (src != null) {
                        editingCustom = customGroup
                        detailCourse = null
                        arrange = buildArrangeState(
                            courses = courses,
                            termWeeks = state.termWeeks,
                            prefillName = src.name,
                            prefillPlace = src.place,
                            prefillTeacher = src.teacher,
                            prefillStartWeek = src.startWeek,
                            prefillEndWeek = src.endWeek,
                            prefillOdd = src.oddOnly,
                            prefillEven = src.evenOnly,
                            prefillSlots = customGroup
                                .sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod }))
                                .map { ArrangeSlot(it.dayOfWeek, it.startPeriod, it.endPeriod) },
                        )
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
        noteView?.let { viewed ->
            // 笔记可能刚被删除或改了勾选状态，永远按 id 取最新一份
            val live = state.courseNotes.firstOrNull { it.id == viewed.id } ?: viewed
            NoteViewSheet(
                courseName = course.name,
                note = live,
                onDismiss = { noteView = null },
                onEdit = {
                    noteEditor = live
                    noteView = null
                    noteEditorOpen = true
                },
                onDelete = {
                    viewModel.deleteCourseNote(live.id)
                    noteView = null
                },
            )
        }
        if (noteEditorOpen) {
            NoteEditorSheet(
                courseName = course.name,
                existing = noteEditor,
                onDismiss = { noteEditorOpen = false },
                onSave = {
                    viewModel.saveCourseNote(it)
                    noteEditorOpen = false
                    Toast.makeText(context, "已保存", Toast.LENGTH_SHORT).show()
                },
                onDelete = {
                    viewModel.deleteCourseNote(it)
                    noteEditorOpen = false
                },
                onImportImage = { bytes -> viewModel.importNoteImage(bytes) },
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
            prefillDraft = null,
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

@Composable
private fun WeekAnimatedGrid(
    state: com.fengkao.timetable.ui.MainUiState,
    courses: List<CourseBlock>,
    paletteMap: Map<String, CoursePalette>,
    termStart: LocalDate,
    today: LocalDate,
    draft: GridDraft? = null,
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
        val wc = courses.filter { it.coversWeek(week) && it.stableKey !in settings.hiddenCourses }
        // —— 临时调课 merge：Cancel 删除 / Move 替换 / AddExtra 追加 ——
        val adj = settings.scheduleAdjustments.filter { it.week == week }
        val adjustedCourses = wc.toMutableList()
        adj.filterIsInstance<ScheduleAdjustment.Cancel>().forEach { c ->
            adjustedCourses.retainAll { it.stableKey != c.stableKey }
        }
        adj.filterIsInstance<ScheduleAdjustment.Move>().forEach { m ->
            val idx = adjustedCourses.indexOfFirst { it.stableKey == m.stableKey }
            if (idx >= 0) adjustedCourses[idx] = m.toCourseBlock(adjustedCourses[idx])
        }
        adj.filterIsInstance<ScheduleAdjustment.AddExtra>().forEach { e ->
            adjustedCourses += CourseBlock(
                name = e.name, place = e.place, teacher = e.teacher, campus = "",
                dayOfWeek = e.dayOfWeek, startPeriod = e.startPeriod, endPeriod = e.endPeriod,
                weeks = listOf(week), weeksText = "临时课（第${week}周）",
                className = "tmp_adj_${week}_${e.dayOfWeek}",
            )
        }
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
        // 排课时把草稿时段滚进视野：点「加时段」会挑一段最近的空闲时间（常在 9-11 节），
        // 它可能落在屏幕外，不滚过去用户会以为按钮点了没反应
        val draftTop = draft?.slots?.getOrNull(draft.activeIndex)?.start
        val density = androidx.compose.ui.platform.LocalDensity.current
        LaunchedEffect(draftTop) {
            if (draftTop == null) return@LaunchedEffect
            val rowPx = with(density) { ScheduleRowHeight.toPx() }
            // 往上留一行做上下文，别把草稿卡顶到表头下面
            val target = ((draftTop - 2) * rowPx).toInt().coerceAtLeast(0)
            listScroll.animateScrollTo(target)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val rowCount = maxOf(10, adjustedCourses.maxOfOrNull { it.endPeriod } ?: 0)
            val rowHeight = if (draft != null) ScheduleRowHeight else
                ((maxHeight - ScheduleHeaderHeight) / rowCount).coerceIn(34.dp, ScheduleRowHeight)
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
                    draft = draft,
                    onCourseClick = onCourseClick,
                    onExamClick = onExamClick,
                    rowHeight = rowHeight,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 通用组件

@Composable
private fun HeaderGlassAction(
    icon: ImageVector,
    label: String,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "glassBtnScale",
    )
    Column(
        modifier
            .size(width = 62.dp, height = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlassSurface(backdrop = backdrop, elevation = GlassElevation.Control, corner = 18.dp)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = InkDark)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = InkDark, maxLines = 1)
    }
}

@Composable
private fun PlusAction(
    icon: ImageVector,
    title: String,
    tint: Color = InkDark,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (tint == InkDark) BrandGreen else tint)
        Spacer(Modifier.width(12.dp))
        Text(title, fontSize = 14.sp, color = tint)
    }
}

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
    notes: List<CourseNote>,
    currentWeek: Int,
    adjustments: List<ScheduleAdjustment>,
    currentIconKey: String?,
    onDismiss: () -> Unit,
    onAddNote: () -> Unit,
    onOpenNote: (CourseNote) -> Unit,
    onToggleNoteDone: (CourseNote) -> Unit,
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
            Spacer(Modifier.height(16.dp))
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

            Spacer(Modifier.height(14.dp))
            // 临时调课入口：只影响当前查看周的显示，原始课表数据不动
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ChipBg)
                    .clickable(onClick = onOpenAdjust)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(17.dp), tint = BrandGreen)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (adjustments.isEmpty()) "临时调课 / 停课（仅第${currentWeek}周生效）"
                    else "本周已调整 · 点击继续添加",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkDark,
                    modifier = Modifier.weight(1f),
                )
                Text("›", fontSize = 16.sp, color = InkGray)
            }
            adjustments.forEach { adj ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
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

            Spacer(Modifier.height(18.dp))
            CourseNotesSection(
                notes = notes,
                onAdd = onAddNote,
                onOpen = onOpenNote,
                onToggleDone = onToggleNoteDone,
            )
        }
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



private fun buildArrangeState(
    courses: List<CourseBlock>,
    termWeeks: Int,
    prefillName: String = "",
    prefillPlace: String = "",
    prefillTeacher: String = "",
    prefillStartWeek: Int? = null,
    prefillEndWeek: Int? = null,
    prefillOdd: Boolean = false,
    prefillEven: Boolean = false,
    prefillSlots: List<ArrangeSlot>? = null,
): ArrangeState =
    ArrangeState(
        courses = courses,
        termWeeks = termWeeks,
        prefillName = prefillName,
        prefillPlace = prefillPlace,
        prefillTeacher = prefillTeacher,
        prefillSlots = prefillSlots ?: listOf(firstFreeSlot(courses, TermCalculator.today().dayOfWeek.value)),
        prefillWeek = null,
        prefillStartWeek = prefillStartWeek,
        prefillEndWeek = prefillEndWeek,
        prefillOdd = prefillOdd,
        prefillEven = prefillEven,
        isEditing = prefillSlots != null,
    )

/** 从指定那天开始，找第一段没被占用的两节课 */
private fun firstFreeSlot(courses: List<CourseBlock>, preferredDay: Int): ArrangeSlot {
    val days = listOf(preferredDay, 1, 3, 5, 2, 4, 6, 7).map { ((it - 1) % 7) + 1 }.distinct()
    for (d in days) {
        for (s in 1..11 step 2) {
            val e = s + 1
            val clash = courses.any { c ->
                c.dayOfWeek == d && !(e < c.startPeriod || s > c.endPeriod)
            }
            if (!clash) return ArrangeSlot(d, s, e)
        }
    }
    return ArrangeSlot(preferredDay, 1, 2)
}
