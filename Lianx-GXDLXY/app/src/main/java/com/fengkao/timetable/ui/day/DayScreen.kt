package com.fengkao.timetable.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.local.OnboardingTip
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.data.todo.IcsCalendar
import com.fengkao.timetable.data.todo.TodoCategory
import com.fengkao.timetable.ui.FloatingTabBarClearance
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.campus.CampusPresentation
import com.fengkao.timetable.ui.glass.GlassCard
import com.fengkao.timetable.ui.navigation.DongdianTab
import com.fengkao.timetable.ui.navigation.LocalPageActive
import com.fengkao.timetable.ui.onboarding.GuideCard
import com.fengkao.timetable.ui.onboarding.GuideMessage
import com.fengkao.timetable.ui.theme.*
import com.fengkao.timetable.ui.todo.CampusTodoDetailSheet
import com.fengkao.timetable.ui.todo.CampusTodoEditorSheet
import com.fengkao.timetable.ui.todo.IcsImportSheet
import com.fengkao.timetable.ui.todo.TodoLibrarySheet
import com.fengkao.timetable.ui.todo.todoAccentColor
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DaySheetRoute { NewTask, NewExam, TaskList, ExamList, Detail, Edit }

/** 等宽数字：让时间、数量等数值纵向对齐 */
private val DAY_NUM_STYLE = TextStyle(fontFeatureSettings = "tnum")
private val HH_MM = DateTimeFormatter.ofPattern("HH:mm")

private data class TodayTimelineItem(
    val start: LocalTime,
    val end: LocalTime,
    val title: String,
    val subtitle: String,
    val isExam: Boolean,
    val active: Boolean,
    val examTodo: CampusTodo? = null,
)

@Composable
internal fun DayScreen(
    campus: CampusPresentation,
    model: MainViewModel,
    onFocus: (String) -> Unit = {},
    onListOverlayChange: (Boolean) -> Unit = {},
) {
    val state by model.state.collectAsStateWithLifecycle()
    val term = state.term ?: TermCalculator.autoTerm()
    val termStart = model.termStartOf(state.settings, term)
    val knownCourses = remember(state.schedule, state.settings.customCourses) {
        (state.schedule?.courses.orEmpty().map { it.name } + state.settings.customCourses.map { it.name }).distinct()
    }

    val today = campus.now.toLocalDate()
    val classes = remember(campus.calendar, today) { campus.calendar.classesOn(today) }
    val now = campus.now.atZone(CampusZone).toInstant().toEpochMilli()

    val remaining = remember(state.campusTodos, now) {
        state.campusTodos.filter { !it.done }.sortedWith(CampusTodo.sortComparator(now))
    }
    val tasks = remember(remaining) {
        remaining.filter { it.category != TodoCategory.EXAM }
    }
    val exams = remember(remaining, today) {
        remaining.filter { it.category == TodoCategory.EXAM && it.deadlineDate?.isBefore(today) != true }
    }
    val allTasksCount = remember(state.campusTodos) { state.campusTodos.count { it.category != TodoCategory.EXAM } }
    val allExamsCount = remember(state.campusTodos) { state.campusTodos.count { it.category == TodoCategory.EXAM } }

    // 今日时间轴：合并今日课程 + 今日考试（按时间先后排列）
    val todayTimeline = remember(classes, exams, today, campus.now, campus.active, state.settings.nameOverrides) {
        val classItems = classes.map { slot ->
            TodayTimelineItem(
                start = slot.start.toLocalTime(),
                end = slot.end.toLocalTime(),
                title = state.settings.nameOverrides[slot.course.name] ?: slot.course.name,
                subtitle = listOf(slot.course.place, slot.course.teacher).filter(String::isNotBlank).joinToString(" · "),
                isExam = false,
                active = campus.active == slot,
            )
        }
        val examItems = exams.filter { it.deadlineDate == today && it.deadlineMillis != null }.map { ex ->
            val st = Instant.ofEpochMilli(ex.deadlineMillis!!).atZone(CampusZone).toLocalTime()
            val en = Instant.ofEpochMilli(ex.effectiveEndMillis ?: (ex.deadlineMillis + 120L * 60_000L))
                .atZone(CampusZone).toLocalTime()
            val nowTime = campus.now.toLocalTime()
            TodayTimelineItem(
                start = st,
                end = en,
                title = ex.title,
                subtitle = listOf(ex.location, ex.detail).filter(String::isNotBlank).joinToString(" · "),
                isExam = true,
                active = nowTime >= st && nowTime <= en,
                examTodo = ex,
            )
        }
        (classItems + examItems).sortedBy { it.start }
    }

    var sheet by rememberSaveable { mutableStateOf<DaySheetRoute?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<DaySheetRoute?>(null) }
    var selectedTodoId by rememberSaveable { mutableStateOf<String?>(null) }

    // 待办/备考的列表、详情、编辑均为全屏二级页面，通知外层收起底部导航栏（否则保存按钮会被底栏遮挡）
    androidx.compose.runtime.LaunchedEffect(sheet) {
        onListOverlayChange(sheet != null)
    }

    // 关闭当前二级页面并回到来源页；清空 returnTo，避免返回列表后再次返回仍停留在列表
    fun leaveSheet() {
        val target = returnTo
        returnTo = null
        sheet = target
    }

    // 二级页面拦截系统返回键，避免直接退出应用
    androidx.activity.compose.BackHandler(enabled = sheet != null) { leaveSheet() }





    // —— ICS 日历导入：SAF 选文件 → 解析 → 预览 sheet 批量导入 ——
    val context = LocalContext.current
    var icsEvents by remember { mutableStateOf<List<IcsCalendar.IcsEvent>?>(null) }
    val scope = rememberCoroutineScope()
    val icsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().toString(Charsets.UTF_8).removePrefix("\uFEFF")
                    }
                }.getOrNull()
            }
            val parsed = text?.let { t -> runCatching { IcsCalendar.parse(t) }.getOrNull() }.orEmpty()
            if (parsed.isEmpty()) {
                Toast.makeText(context, "未能从该文件解析出日程，请确认是 .ics 日历文件", Toast.LENGTH_LONG).show()
            } else {
                icsEvents = parsed
            }
        }
    }

    LaunchedEffect(state.openTodoManagerRequested) {
        if (state.openTodoManagerRequested) {
            sheet = DaySheetRoute.TaskList
            model.consumeOpenTodoManager()
        }
    }

    val activePage = LocalPageActive.current

    // 待办/备考快捷入口（新旧两套布局共用）
    val openNewTask: () -> Unit = { selectedTodoId = null; returnTo = null; sheet = DaySheetRoute.NewTask }
    val openNewExam: () -> Unit = { selectedTodoId = null; returnTo = null; sheet = DaySheetRoute.NewExam }
    val openTaskList: () -> Unit = { returnTo = null; sheet = DaySheetRoute.TaskList }
    val openExamList: () -> Unit = { returnTo = null; sheet = DaySheetRoute.ExamList }
    val openDetail: (CampusTodo) -> Unit = { todo ->
        selectedTodoId = todo.id
        returnTo = null
        sheet = DaySheetRoute.Detail
    }
    val showGuide = activePage && state.bootstrapped && !state.settings.toolsTipSeen && sheet == null

    if (state.settings.dayNewLayout) {
        DayDashboard(
            today = today,
            now = now,
            nowTime = campus.now.toLocalTime(),
            todayTimeline = todayTimeline,
            tasks = tasks,
            exams = exams,
            allTasksCount = allTasksCount,
            allExamsCount = allExamsCount,
            showGuide = showGuide,
            onHideTip = { model.hideOnboardingTip(OnboardingTip.Tools) },
            onImportIcs = { icsLauncher.launch(arrayOf("*/*")) },
            onViewAllCourses = { model.setTab(DongdianTab.Courses.ordinal) },
            onToggleTodo = { todo -> model.setCampusTodoDone(todo.id, !todo.done) },
            onOpenDetail = openDetail,
            onAddTask = openNewTask,
            onAddExam = openNewExam,
            onOpenTaskList = openTaskList,
            onOpenExamList = openExamList,
        )
    } else {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 13.dp, bottom = FloatingTabBarClearance),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("日程", color = InkDark, fontSize = 33.sp, fontWeight = FontWeight.Bold)
                    Text(
                        today.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)),
                        color = InkGray,
                        fontSize = 14.sp,
                    )
                }
                TextButton(
                    onClick = { icsLauncher.launch(arrayOf("*/*")) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(15.dp), tint = BrandGreen)
                    Spacer(Modifier.width(4.dp))
                    Text("导入 .ics", color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (activePage && state.bootstrapped && !state.settings.toolsTipSeen && sheet == null) {
            item {
                GuideCard(
                    GuideMessage(
                        "在这里管理待办与备考",
                        "可粘贴群通知自动提炼截止时间；添加备考提醒后，考试日期和时间段会自动显示在课表里。",
                        "知道了",
                    ) { model.hideOnboardingTip(OnboardingTip.Tools) },
                    Modifier.fillMaxWidth(),
                )
            }
        }

        // 今日课程（含当日考试时段）
        item {
            SectionHeader(title = "今日课程")
            GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column {
                    if (todayTimeline.isEmpty()) {
                        Text("今天没有课程或考试安排", color = InkGray, fontSize = 14.sp)
                    } else {
                        val nowTime = campus.now.toLocalTime()
                        val marker = todayTimeline.indexOfFirst { it.end > nowTime }.let {
                            if (it < 0) todayTimeline.size else it
                        }
                        // 优先展示当前及之后的课程；不足 2 条时回填前面的课程
                        val maxRows = 2
                        val startIndex = when {
                            todayTimeline.size <= maxRows -> 0
                            todayTimeline.size - marker < maxRows -> todayTimeline.size - maxRows
                            else -> marker
                        }
                        val endIndex = minOf(startIndex + maxRows, todayTimeline.size)
                        for (index in startIndex until endIndex) {
                            if (index == marker) NowLine(nowTime.withSecond(0).withNano(0).toString())
                            if (index > startIndex && index != marker) HorizontalDivider(color = GlassEdge)
                            val rowItem = todayTimeline[index]
                            TimelineRow(
                                item = rowItem,
                                onClick = rowItem.examTodo?.let { ex ->
                                    {
                                        selectedTodoId = ex.id
                                        returnTo = null
                                        sheet = DaySheetRoute.Detail
                                    }
                                },
                            )
                        }
                        if (todayTimeline.size > maxRows) {
                            HorizontalDivider(color = GlassEdge)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { model.setTab(DongdianTab.Courses.ordinal) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Text("查看全部 ›", color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // 待办区块（可直接点 + 添加，也可点击任意一条查看详情/编辑/专注）
        item {
            SectionHeader(
                title = if (tasks.isEmpty()) "待办" else "待办 (${tasks.size})",
                onAdd = {
                    selectedTodoId = null
                    returnTo = null
                    sheet = DaySheetRoute.NewTask
                },
                onAll = if (allTasksCount > 0) ({
                    returnTo = null
                    sheet = DaySheetRoute.TaskList
                }) else null,
            )
            GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column {
                    if (tasks.isEmpty()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedTodoId = null
                                    returnTo = null
                                    sheet = DaySheetRoute.NewTask
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("还没有未完成的待办，点此直接添加", color = InkGray, fontSize = 14.sp)
                            Text("+ 添加 ›", color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        tasks.take(2).forEachIndexed { index, todo ->
                            if (index > 0) HorizontalDivider(color = GlassEdge)
                            InteractiveTodoRow(
                                todo = todo,
                                now = now,
                                onToggleDone = { model.setCampusTodoDone(todo.id, !todo.done) },
                                onClick = {
                                    selectedTodoId = todo.id
                                    returnTo = null
                                    sheet = DaySheetRoute.Detail
                                },
                            )
                        }
                    }
                }
            }
        }

        // 备考提醒区块（可点击查看考试时间地点详情、一键跳课表查看对应周）
        item {
            SectionHeader(
                title = if (exams.isEmpty()) "备考提醒" else "备考提醒 (${exams.size})",
                onAdd = {
                    selectedTodoId = null
                    returnTo = null
                    sheet = DaySheetRoute.NewExam
                },
                onAll = if (allExamsCount > 0) ({
                    returnTo = null
                    sheet = DaySheetRoute.ExamList
                }) else null,
            )
            GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column {
                    if (exams.isEmpty()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedTodoId = null
                                    returnTo = null
                                    sheet = DaySheetRoute.NewExam
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("还没有即将到来的考试，点此添加并同步到课表", color = InkGray, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text("+ 添加 ›", color = Color(0xFFE11D48), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        exams.take(2).forEachIndexed { index, exam ->
                            if (index > 0) HorizontalDivider(color = GlassEdge)
                            InteractiveExamRow(
                                exam = exam,
                                now = now,
                                onClick = {
                                    selectedTodoId = exam.id
                                    returnTo = null
                                    sheet = DaySheetRoute.Detail
                                },
                            )
                        }
                    }
                }
            }
        }
        }
    }

    when (val route = sheet) {
        DaySheetRoute.Detail -> {
            val target = selectedTodoId?.let { id -> state.campusTodos.firstOrNull { it.id == id } }
            if (target == null) {
                leaveSheet()
            } else {
                CampusTodoDetailSheet(
                    todo = target,
                    nowMillis = System.currentTimeMillis(),
                    onDismiss = { leaveSheet() },
                    onEdit = { sheet = DaySheetRoute.Edit },
                    onToggleDone = {
                        model.setCampusTodoDone(target.id, !target.done)
                        leaveSheet()
                    },
                    onDelete = {
                        model.deleteCampusTodo(target.id)
                        leaveSheet()
                    },
                    onViewInTimetable = if (target.category == TodoCategory.EXAM && target.deadlineDate != null) ({
                        val targetWeek = TermCalculator.weekOf(termStart, target.deadlineDate!!)
                        model.selectWeek(targetWeek)
                        model.setTab(DongdianTab.Courses.ordinal)
                        returnTo = null
                        sheet = null
                    }) else null,
                    onFocus = if (target.category != TodoCategory.EXAM && !target.done) ({
                        returnTo = null
                        sheet = null
                        onFocus(target.title)
                    }) else null,
                )
            }
        }

        DaySheetRoute.NewTask, DaySheetRoute.NewExam, DaySheetRoute.Edit -> {
            val existing = selectedTodoId?.takeIf { route == DaySheetRoute.Edit }
                ?.let { id -> state.campusTodos.firstOrNull { it.id == id } }
            CampusTodoEditorSheet(
                existing = existing,
                initialCategory = if (route == DaySheetRoute.NewExam) TodoCategory.EXAM else TodoCategory.TODO,
                prefillDraft = null,
                termStart = termStart,
                currentWeek = state.week,
                termWeeks = state.termWeeks,
                knownCourses = knownCourses,
                knownCourseOptions = remember(state.schedule, state.settings.customCourses) {
                    (state.schedule?.courses.orEmpty().distinctBy { it.name }
                        .map { com.fengkao.timetable.ui.todo.ExamCourseOption(it.name, it.dayOfWeek, it.startPeriod, it.endPeriod) } +
                        state.settings.customCourses.map {
                            com.fengkao.timetable.ui.todo.ExamCourseOption(it.name, it.dayOfWeek, it.startPeriod, it.endPeriod)
                        }).distinctBy { it.name }
                },
                periodTimes = state.settings.periodTimes(),
                onDismiss = { leaveSheet() },
                onSave = { todo ->
                    model.saveCampusTodo(todo)
                    val target = returnTo.takeIf { it == DaySheetRoute.TaskList || it == DaySheetRoute.ExamList }
                    returnTo = null
                    sheet = target
                },
            )
        }

        DaySheetRoute.TaskList, DaySheetRoute.ExamList -> TodoLibrarySheet(
            examsOnly = route == DaySheetRoute.ExamList,
            todos = state.campusTodos,
            onDismiss = { returnTo = null; sheet = null },
            onAdd = {
                selectedTodoId = null
                returnTo = route
                sheet = if (route == DaySheetRoute.ExamList) DaySheetRoute.NewExam else DaySheetRoute.NewTask
            },
            onSelect = {
                selectedTodoId = it.id
                returnTo = route
                sheet = DaySheetRoute.Detail
            },
            onEdit = {
                selectedTodoId = it.id
                returnTo = route
                sheet = DaySheetRoute.Edit
            },
            onToggle = { model.setCampusTodoDone(it.id, !it.done) },
            onDelete = { model.deleteCampusTodo(it.id) },
            onFocus = { title ->
                returnTo = null
                sheet = null
                onFocus(title)
            },
        )

        null -> Unit
    }

    // ICS 导入预览（独立于 sheet 路由，文件解析完成即弹出）
    icsEvents?.let { events ->
        IcsImportSheet(
            events = events,
            onDismiss = { icsEvents = null },
            onConfirm = { todos ->
                icsEvents = null
                model.importIcsTodos(todos) { imported, skipped ->
                    Toast.makeText(
                        context,
                        if (skipped > 0) "已导入 $imported 条日程，跳过 $skipped 条重复" else "已导入 $imported 条日程",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }
}

/**
 * 新版日程 dashboard：KPI 概览 + 下一节倒计时 hero + 紧凑时间轴 + 待办/备考卡片。
 * 所有数据与交互复用 DayScreen 现有状态，保证与经典布局功能一致。
 */
@Composable
private fun DayDashboard(
    today: LocalDate,
    now: Long,
    nowTime: LocalTime,
    todayTimeline: List<TodayTimelineItem>,
    tasks: List<CampusTodo>,
    exams: List<CampusTodo>,
    allTasksCount: Int,
    allExamsCount: Int,
    showGuide: Boolean,
    onHideTip: () -> Unit,
    onImportIcs: () -> Unit,
    onViewAllCourses: () -> Unit,
    onToggleTodo: (CampusTodo) -> Unit,
    onOpenDetail: (CampusTodo) -> Unit,
    onAddTask: () -> Unit,
    onAddExam: () -> Unit,
    onOpenTaskList: () -> Unit,
    onOpenExamList: () -> Unit,
) {
    val examAccent = Color(0xFFE11D48)
    val todayCourseCount = remember(todayTimeline) { todayTimeline.count { !it.isExam } }
    val nextItem = todayTimeline.firstOrNull { it.end > nowTime }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 13.dp, bottom = FloatingTabBarClearance),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("日程", color = InkDark, fontSize = 33.sp, fontWeight = FontWeight.Bold)
                    Text(
                        today.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)),
                        color = InkGray,
                        fontSize = 14.sp,
                    )
                }
                TextButton(
                    onClick = onImportIcs,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(15.dp), tint = BrandGreen)
                    Spacer(Modifier.width(4.dp))
                    Text("导入 .ics", color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (showGuide) {
            item {
                GuideCard(
                    GuideMessage(
                        "在这里管理待办与备考",
                        "可粘贴群通知自动提炼截止时间；添加备考提醒后，考试日期和时间段会自动显示在课表里。",
                        "知道了",
                    ) { onHideTip() },
                    Modifier.fillMaxWidth(),
                )
            }
        }

        // 概览：三项指标 + 下一节课程/考试
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        KpiTile(todayCourseCount, "今日课程", BrandGreen, Modifier.weight(1f))
                        Box(Modifier.width(1.dp).height(34.dp).background(GlassEdge))
                        KpiTile(tasks.size, "待办", InkDark, Modifier.weight(1f))
                        Box(Modifier.width(1.dp).height(34.dp).background(GlassEdge))
                        KpiTile(exams.size, "备考", examAccent, Modifier.weight(1f))
                    }
                    HorizontalDivider(color = GlassEdge)
                    NextUpPanel(nextItem, nowTime)
                }
            }
        }

        // 今日课程时间轴（含当日考试时段）
        item {
            SectionHeader(title = "今日课程")
            GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column {
                    if (todayTimeline.isEmpty()) {
                        Text("今天没有课程或考试安排", color = InkGray, fontSize = 14.sp)
                    } else {
                        val marker = todayTimeline.indexOfFirst { it.end > nowTime }.let {
                            if (it < 0) todayTimeline.size else it
                        }
                        todayTimeline.forEachIndexed { index, rowItem ->
                            if (index == marker) NowLine(nowTime.withSecond(0).withNano(0).toString())
                            if (index > 0) HorizontalDivider(color = GlassEdge)
                            TimelineRow(
                                item = rowItem,
                                onClick = rowItem.examTodo?.let { ex -> { onOpenDetail(ex) } },
                            )
                        }
                        HorizontalDivider(color = GlassEdge)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onViewAllCourses)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Text("在课表中查看全部 ›", color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 待办区块
        item {
            SectionHeader(
                title = if (tasks.isEmpty()) "待办" else "待办 (${tasks.size})",
                onAdd = onAddTask,
                onAll = if (allTasksCount > 0) onOpenTaskList else null,
            )
            GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column {
                    if (tasks.isEmpty()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onAddTask)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("还没有未完成的待办，点此直接添加", color = InkGray, fontSize = 14.sp)
                            Text("+ 添加 ›", color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        tasks.take(3).forEachIndexed { index, todo ->
                            if (index > 0) HorizontalDivider(color = GlassEdge)
                            InteractiveTodoRow(
                                todo = todo,
                                now = now,
                                onToggleDone = { onToggleTodo(todo) },
                                onClick = { onOpenDetail(todo) },
                            )
                        }
                    }
                }
            }
        }

        // 备考提醒区块
        item {
            SectionHeader(
                title = if (exams.isEmpty()) "备考提醒" else "备考提醒 (${exams.size})",
                onAdd = onAddExam,
                onAll = if (allExamsCount > 0) onOpenExamList else null,
            )
            GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column {
                    if (exams.isEmpty()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onAddExam)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("还没有即将到来的考试，点此添加并同步到课表", color = InkGray, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text("+ 添加 ›", color = examAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        exams.take(3).forEachIndexed { index, exam ->
                            if (index > 0) HorizontalDivider(color = GlassEdge)
                            InteractiveExamRow(
                                exam = exam,
                                now = now,
                                onClick = { onOpenDetail(exam) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiTile(value: Int, label: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            value.toString(),
            style = DAY_NUM_STYLE,
            color = accent,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(label, color = InkGray, fontSize = 12.sp)
    }
}

@Composable
private fun NextUpPanel(item: TodayTimelineItem?, nowTime: LocalTime) {
    val examAccent = Color(0xFFE11D48)
    val accent = if (item?.isExam == true) examAccent else BrandGreen
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (item == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.EventAvailable, null, tint = InkGray, modifier = Modifier.size(18.dp))
                Text("今日课程与考试均已结束", color = InkGray, fontSize = 14.sp)
            }
        } else {
            val active = item.active || nowTime >= item.start
            val minutesUntil = Duration.between(nowTime, item.start).toMinutes()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (active) "正在进行" else if (item.isExam) "下一场考试" else "下一节课",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (active) "至 ${item.end.format(HH_MM)}" else when {
                        minutesUntil <= 0L -> "即将开始"
                        minutesUntil >= 60L -> "${minutesUntil / 60} 小时 ${minutesUntil % 60} 分后"
                        else -> "$minutesUntil 分钟后"
                    },
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    style = DAY_NUM_STYLE,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.isExam) {
                    Text(
                        "考试",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(accent)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Text(
                    item.title,
                    color = InkDark,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${item.start.format(HH_MM)} – ${item.end.format(HH_MM)}",
                    color = InkMid,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = DAY_NUM_STYLE,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(item.subtitle, color = InkGray, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (active) {
                val total = Duration.between(item.start, item.end).toMinutes().coerceAtLeast(1L)
                val elapsed = Duration.between(item.start, nowTime).toMinutes().coerceIn(0L, total)
                LinearProgressIndicator(
                    progress = { (elapsed.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.padding(top = 2.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.15f),
                )
            }
        }
    }
}

@Composable
private fun DayQuickActionCard(
    title: String,
    icon: ImageVector,
    hue: Float,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val haptics = LocalHapticFeedback.current
    val badge = Color.hsl(hue, if (IsDark) .36f else .60f, if (IsDark) .25f else .92f)
    val accent = Color.hsl(hue, .72f, if (IsDark) .78f else .38f)
    Column(
        modifier
            .clip(shape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), shape)
            .clickable(role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .heightIn(min = 82.dp)
            .padding(horizontal = 5.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(32.dp).background(badge, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp), tint = accent)
        }
        Text(title, color = InkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SectionHeader(
    title: String,
    onAdd: (() -> Unit)? = null,
    onAll: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = InkDark,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (onAll != null) {
            TextButton(onClick = onAll, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("全部", fontSize = 13.sp, color = InkMid)
            }
        }
        if (onAdd != null) {
            TextButton(onClick = onAdd, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text("添加", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun InteractiveTodoRow(
    todo: CampusTodo,
    now: Long,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val accent = todoAccentColor(todo.category)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(
            checked = todo.done,
            onCheckedChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleDone()
            },
            modifier = Modifier.size(32.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (todo.category == TodoCategory.ACTIVITY) {
                    Text(
                        "活动截止",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
                Text(
                    todo.title,
                    color = InkDark,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val subtitle = listOfNotNull(
                todo.deadlineMillis?.let { todo.formattedDeadline() },
                todo.location.takeIf(String::isNotBlank),
                todo.reminderSummary().takeIf { it != "不提醒" },
                if (todo.location.isBlank()) todo.detail.takeIf(String::isNotBlank) else null,
            ).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = InkGray, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val countdown = todo.countdownText(now)
        if (countdown.isNotBlank()) {
            Text(
                countdown,
                color = if (todo.isUrgent(now) || todo.isOverdue(now)) Color(0xFFE11D48) else accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = DAY_NUM_STYLE,
            )
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = InkGray, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun InteractiveExamRow(
    exam: CampusTodo,
    now: Long,
    onClick: () -> Unit,
) {
    val accent = Color(0xFFE11D48)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(accent)
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(exam.title, color = InkDark, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
            val timeAndPlace = listOfNotNull(
                exam.deadlineMillis?.let { exam.formattedDeadline() },
                exam.location.takeIf(String::isNotBlank),
            ).joinToString(" · ")
            if (timeAndPlace.isNotBlank()) {
                Text(timeAndPlace, color = InkMid, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val reminderAndDetail = listOfNotNull(
                exam.reminderSummary(),
                exam.detail.takeIf(String::isNotBlank),
            ).joinToString(" · ")
            if (reminderAndDetail.isNotBlank()) {
                Text(reminderAndDetail, color = InkGray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val countdown = exam.countdownText(now)
        if (countdown.isNotBlank()) {
            Text(
                countdown,
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                style = DAY_NUM_STYLE,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.12f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = InkGray, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun NowLine(time: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("现在 · $time", fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = BrandGreen)
        HorizontalDivider(Modifier.weight(1f), color = BrandGreen.copy(alpha = .46f))
    }
}

@Composable
private fun TimelineRow(
    item: TodayTimelineItem,
    onClick: (() -> Unit)? = null,
) {
    val accent = if (item.isExam) Color(0xFFE11D48) else BrandGreen
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick) else Modifier)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Column(Modifier.width(46.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.start.format(HH_MM),
                color = if (item.active || item.isExam) accent else InkDark,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                style = DAY_NUM_STYLE,
            )
            Text(item.end.format(HH_MM), color = InkGray, fontSize = 11.sp, style = DAY_NUM_STYLE)
        }
        Box(Modifier.size(7.dp).background(accent.copy(alpha = if (item.active || item.isExam) 1f else .45f), CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.isExam) {
                    Text(
                        "考试",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(accent)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Text(item.title, color = InkDark, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            if (item.subtitle.isNotEmpty()) Text(item.subtitle, color = InkGray, fontSize = 12.sp)
        }
        if (onClick != null) {
            Icon(Icons.Outlined.ChevronRight, null, tint = InkGray, modifier = Modifier.size(18.dp))
        }
    }
}
