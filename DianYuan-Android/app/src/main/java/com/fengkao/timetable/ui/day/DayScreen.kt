package com.fengkao.timetable.ui.day

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.holiday.HolidayData
import com.fengkao.timetable.data.local.OnboardingTip
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.data.todo.IcsCalendar
import com.fengkao.timetable.data.todo.TodoCategory
import com.fengkao.timetable.ui.FloatingTabBarClearance
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.campus.CampusPresentation
import com.fengkao.timetable.ui.navigation.DongdianTab
import com.fengkao.timetable.ui.navigation.LocalPageActive
import com.fengkao.timetable.ui.onboarding.GuideCard
import com.fengkao.timetable.ui.onboarding.GuideMessage
import com.fengkao.timetable.ui.theme.*
import com.fengkao.timetable.ui.todo.CampusTodoDetailSheet
import com.fengkao.timetable.ui.todo.CampusTodoEditorSheet
import com.fengkao.timetable.ui.todo.IcsImportSheet
import com.fengkao.timetable.ui.todo.TodoLibrarySheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private enum class DaySheetRoute { NewTask, NewExam, TaskList, ExamList, Detail, Edit }

/** 等宽数字：让时间、数量等数值纵向对齐 */
private val DAY_NUM_STYLE = TextStyle(fontFeatureSettings = "tnum")
private val HH_MM = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_DATE = DateTimeFormatter.ofPattern("M月d日 EEE", Locale.CHINA)
private val DAY_MONTH = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
// 历史日期标题已带日期，副标题只留星期，避免「12月29日 周二 12月29日 周二」重复
private val DAY_WEEK = DateTimeFormatter.ofPattern("EEE", Locale.CHINA)

// —— 树的线条与节点色：参考 dsh-process-tree 的手绘稿风格，暖棕墨线 + 叶绿点缀 ——
private val TREE_INK = Color(0xFF7A6553)
private val TREE_ACTIVE = Color(0xFFC9662E)
private val TREE_ALERT = Color(0xFFB45A5A)
private val TREE_LEAF = Color(0xFF7E9161)
/** 节点圆环的白心：用纸色填，避免白点突兀 */
private val TreePaperColor get() = if (IsDark) Color(0xFF241F1A) else Color(0xFFFCF8F1)

// 三级缩进：主干 → 分类主枝 → 日程小枝；右侧内容从 RAIL_DP 开始
private const val TRUNK_DP = 9f
private const val GROUP_DP = 24f
private const val ITEM_DP = 40f
private const val RAIL_DP = 58f

private enum class LeafKind(val label: String) {
    COURSE("课程"),
    TODO("待办"),
    EXAM("备考"),
}

/** 节点状态：只有 ACTIVE 与 OVERDUE 用强调色 */
private enum class NodeState { UPCOMING, ACTIVE, PAST, DONE, OVERDUE, FUTURE }

/**
 * 树上的一个日程节点。
 * [isLeaf] 为真表示已结束（课程自动结束）或已完成（待办 / 备考手动勾选），
 * 原地收成一片叶子，不另开行、不加删除线。
 */
private data class DayLeaf(
    val key: String,
    val kind: LeafKind,
    val title: String,
    val subtitle: String,
    val timeText: String?,
    val endText: String?,
    val state: NodeState,
    val sortKey: Long,
    val todo: CampusTodo? = null,
) {
    val isLeaf: Boolean get() = state == NodeState.PAST || state == NodeState.DONE
}

/** 树干节点：一天。分类固定三枝，不再增加层级 */
private data class DayBranch(
    val key: String,
    val title: String,
    val dateLabel: String,
    val isToday: Boolean,
    val dayOffset: Int,
    val isHoliday: Boolean = false,
    val courses: List<DayLeaf> = emptyList(),
    val todos: List<DayLeaf> = emptyList(),
    val exams: List<DayLeaf> = emptyList(),
) {
    val all: List<DayLeaf> get() = courses + todos + exams
    val leafCount: Int get() = all.count { it.isLeaf }
    val isEmpty: Boolean get() = all.isEmpty()
}

/** 扁平化的树行：LazyColumn 逐行渲染，离屏行不绘制线条细节 */
private sealed interface TreeRow {
    val key: String
}

private data class DayRow(
    val branch: DayBranch,
    val expanded: Boolean,
    val isLastDay: Boolean,
) : TreeRow {
    override val key: String get() = "day:${branch.key}"
}

private data class GroupRow(
    val dayKey: String,
    val kind: LeafKind,
    val count: Int,
) : TreeRow {
    override val key: String get() = "group:$dayKey:${kind.name}"
}

private data class ItemRow(
    val dayKey: String,
    val leaf: DayLeaf,
    val isLastChild: Boolean,
    val isNew: Boolean = false,
) : TreeRow {
    override val key: String get() = "item:$dayKey:${leaf.kind.name}:${leaf.key}"
}

/** 展开了一天但当天没有任何安排时的占位行，只在主干上留一个轻标记 */
private data class EmptyRow(
    val dayKey: String,
    val text: String = "没有安排",
) : TreeRow {
    override val key: String get() = "empty:$dayKey"
}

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
    val knownCourses = remember(state.schedule, state.settings.customCourses, term) {
        (state.schedule?.courses.orEmpty().map { it.name } + state.settings.customCoursesFor(term).map { it.name }).distinct()
    }

    val today = campus.now.toLocalDate()
    val classes = remember(campus.calendar, today) { campus.calendar.classesOn(today) }
    val now = campus.now.atZone(CampusZone).toInstant().toEpochMilli()
    val nowTime = campus.now.toLocalTime()

    val allTasksCount = remember(state.campusTodos) { state.campusTodos.count { it.category != TodoCategory.EXAM } }
    val allExamsCount = remember(state.campusTodos) { state.campusTodos.count { it.category == TodoCategory.EXAM } }

    // 历史窗口：默认只看今天到后天，向上翻可逐天加载更早的日程
    var historyDays by rememberSaveable { mutableStateOf(0) }

    // —— 日期窗口：今天往前 historyDays 天，到后天；每个分类按时间排序，已完成与已结束原地留位 ——
    val days = remember(
        today, classes, state.campusTodos, state.settings.nameOverrides,
        now, nowTime, campus.calendar, state.holidayVersion, historyDays,
    ) {
        fun todoDate(todo: CampusTodo): LocalDate? =
            todo.deadlineDate ?: todo.deadlineMillis?.let { Instant.ofEpochMilli(it).atZone(CampusZone).toLocalDate() }

        (-historyDays..2).map { offset ->
            val date = today.plusDays(offset.toLong())
            // 法定假期一律不上课：日程以真实假期为准，即使课表里有排课
            val isHoliday = HolidayData.holidayOn(date) != null
            val slots = if (isHoliday) emptyList() else if (offset == 0) classes else campus.calendar.classesOn(date)

            val courseLeaves = slots.sortedBy { it.start }.mapIndexed { index, slot ->
                val st = slot.start.toLocalTime()
                val en = slot.end.toLocalTime()
                val nodeState = when {
                    offset > 0 -> NodeState.FUTURE
                    nowTime > en -> NodeState.PAST
                    nowTime >= st -> NodeState.ACTIVE
                    else -> NodeState.UPCOMING
                }
                DayLeaf(
                    key = "c$index",
                    kind = LeafKind.COURSE,
                    title = state.settings.nameOverrides[slot.course.name] ?: slot.course.name,
                    subtitle = slot.course.place,
                    timeText = st.format(HH_MM),
                    endText = en.format(HH_MM),
                    state = nodeState,
                    sortKey = slot.start.atZone(CampusZone).toInstant().toEpochMilli(),
                )
            }

            val dayTodos = state.campusTodos
                .filter { it.category != TodoCategory.EXAM }
                .filter { todoDate(it) == date || (todoDate(it) == null && offset == 0) }
                .sortedBy { it.deadlineMillis ?: Long.MAX_VALUE }
                .mapIndexed { index, todo ->
                    val nodeState = when {
                        todo.done -> NodeState.DONE
                        todo.isOverdue(now) -> NodeState.OVERDUE
                        offset > 0 -> NodeState.FUTURE
                        todo.deadlineMillis == null -> NodeState.UPCOMING
                        else -> NodeState.UPCOMING
                    }
                    DayLeaf(
                        key = "t$index",
                        kind = LeafKind.TODO,
                        title = todo.title,
                        subtitle = todo.location,
                        timeText = todo.deadlineMillis
                            ?.let { Instant.ofEpochMilli(it).atZone(CampusZone).toLocalTime().format(HH_MM) },
                        endText = null,
                        state = nodeState,
                        sortKey = todo.deadlineMillis ?: Long.MAX_VALUE,
                        todo = todo,
                    )
                }

            val dayExams = state.campusTodos
                .filter { it.category == TodoCategory.EXAM }
                .filter { todoDate(it) == date }
                .sortedBy { it.deadlineMillis ?: Long.MAX_VALUE }
                .mapIndexed { index, exam ->
                    val startMs = exam.deadlineMillis
                    val endMs = exam.effectiveEndMillis
                    val st = startMs?.let { Instant.ofEpochMilli(it).atZone(CampusZone).toLocalTime() }
                    val en = endMs?.let { Instant.ofEpochMilli(it).atZone(CampusZone).toLocalTime() }
                    val nodeState = when {
                        exam.done -> NodeState.DONE
                        offset > 0 -> NodeState.FUTURE
                        endMs != null && now > endMs -> NodeState.PAST
                        startMs != null && now >= startMs -> NodeState.ACTIVE
                        else -> NodeState.UPCOMING
                    }
                    DayLeaf(
                        key = "e$index",
                        kind = LeafKind.EXAM,
                        title = exam.title,
                        subtitle = exam.location,
                        timeText = st?.format(HH_MM),
                        endText = en?.format(HH_MM),
                        state = nodeState,
                        sortKey = startMs ?: Long.MAX_VALUE,
                        todo = exam,
                    )
                }

            DayBranch(
                key = date.toEpochDay().toString(),
                title = when (offset) {
                    0 -> "今天"
                    1 -> "明天"
                    2 -> "后天"
                    -1 -> "昨天"
                    -2 -> "前天"
                    else -> date.format(DAY_MONTH)
                },
                dateLabel = if (offset <= -3) date.format(DAY_WEEK) else date.format(DAY_DATE),
                isToday = offset == 0,
                dayOffset = offset,
                isHoliday = isHoliday,
                courses = courseLeaves,
                todos = dayTodos,
                exams = dayExams,
            )
        }
    }

    // 顶部轻量一行：接下来还有几项、今天已收成几片叶子
    val todayBranch = remember(days) { days.firstOrNull { it.isToday } }
    val remainCount = remember(todayBranch) { todayBranch?.all?.count { !it.isLeaf } ?: 0 }
    val todayLeafCount = remember(todayBranch) { todayBranch?.leafCount ?: 0 }

    var sheet by rememberSaveable { mutableStateOf<DaySheetRoute?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<DaySheetRoute?>(null) }
    var selectedTodoId by rememberSaveable { mutableStateOf<String?>(null) }

    // 待办/备考的列表、详情、编辑均为全屏二级页面，通知外层收起底部导航栏（否则保存按钮会被底栏遮挡）
    LaunchedEffect(sheet) {
        onListOverlayChange(sheet != null)
    }

    fun leaveSheet() {
        val target = returnTo
        returnTo = null
        sheet = target
    }

    androidx.activity.compose.BackHandler(enabled = sheet != null) { leaveSheet() }

    // —— ICS 日历导入：SAF 选文件 → 解析 → 预览 sheet 批量导入 ——
    val context = LocalContext.current
    var icsEvents by remember { mutableStateOf<List<IcsCalendar.IcsEvent>?>(null) }
    val scope = rememberCoroutineScope()
    val icsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching {
                    // 先查 metadata 大小做快速拒绝，读取时仍按实际字节计数（不轻信 metadata）
                    val declaredSize = runCatching {
                        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)
                            ?.use { c ->
                                if (c.moveToFirst()) {
                                    val idx = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                                    if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else null
                                } else null
                            }
                    }.getOrNull()
                    if (declaredSize != null && declaredSize > IcsCalendar.MAX_FILE_BYTES) {
                        throw IllegalArgumentException(IcsCalendar.TOO_LARGE_MESSAGE)
                    }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        IcsCalendar.readBoundedText(stream)
                    } ?: throw java.io.IOException("无法打开文件")
                }
            }
            val text = read.getOrNull()
            if (text == null) {
                val tooLarge = read.exceptionOrNull()?.message == IcsCalendar.TOO_LARGE_MESSAGE
                Toast.makeText(
                    context,
                    if (tooLarge) IcsCalendar.TOO_LARGE_MESSAGE else "未能从该文件解析出日程，请确认是 .ics 日历文件",
                    Toast.LENGTH_LONG,
                ).show()
                return@launch
            }
            val parsed = runCatching { IcsCalendar.parse(text) }.getOrNull().orEmpty()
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

    var leafDetail by remember { mutableStateOf<DayLeaf?>(null) }
    val openCourses: () -> Unit = { model.setTab(DongdianTab.Courses.ordinal) }

    ScheduleTree(
        today = today,
        remainCount = remainCount,
        todayLeafCount = todayLeafCount,
        days = days,
        showGuide = showGuide,
        onHideTip = { model.hideOnboardingTip(OnboardingTip.Tools) },
        onImportIcs = { icsLauncher.launch(arrayOf("*/*")) },
        onAddTask = openNewTask,
        onAddExam = openNewExam,
        onOpenTaskList = if (allTasksCount > 0) openTaskList else null,
        onOpenExamList = if (allExamsCount > 0) openExamList else null,
        onOpenCourses = openCourses,
        onOpenTodo = openDetail,
        onToggleTodo = { todo -> model.setCampusTodoDone(todo.id, !todo.done) },
        onOpenLeaf = { leaf -> leafDetail = leaf },
        historyDays = historyDays,
        onLoadOlder = { historyDays = (historyDays + 1).coerceAtMost(14) },
        onBackToToday = { historyDays = (historyDays - 1).coerceAtLeast(0) },
    )

    // 叶子详情：查看已结束内容，并提供恢复（待办/备考勾回来，课程回到课表）
    leafDetail?.let { leaf ->
        TreeLeafSheet(
            leaf = leaf,
            onDismiss = { leafDetail = null },
            onRestore = leaf.todo?.takeIf { leaf.kind != LeafKind.COURSE }?.let { todo ->
                {
                    model.setCampusTodoDone(todo.id, false)
                    leafDetail = null
                }
            },
            onViewInTimetable = if (leaf.kind == LeafKind.COURSE) ({
                leafDetail = null
                openCourses()
            }) else null,
        )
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
                termStart = termStart,
                currentWeek = state.week,
                termWeeks = state.termWeeks,
                knownCourses = knownCourses,
                knownCourseOptions = remember(state.schedule, state.settings.customCourses, term) {
                    (state.schedule?.courses.orEmpty().distinctBy { it.name }
                        .map { com.fengkao.timetable.ui.todo.ExamCourseOption(it.name, it.dayOfWeek, it.startPeriod, it.endPeriod) } +
                        state.settings.customCoursesFor(term).map {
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
 * 一棵竖向小树：树干是日期（今天 / 明天 / 后天），主枝是分类（课程 / 待办 / 备考），
 * 小枝末端是具体日程，已结束或已完成的在原地收成叶子。
 * 点击日期主干展开或收起当天，点击分类主枝只突出该分类。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScheduleTree(
    today: LocalDate,
    remainCount: Int,
    todayLeafCount: Int,
    days: List<DayBranch>,
    showGuide: Boolean,
    onHideTip: () -> Unit,
    onImportIcs: () -> Unit,
    onAddTask: () -> Unit,
    onAddExam: () -> Unit,
    onOpenTaskList: (() -> Unit)?,
    onOpenExamList: (() -> Unit)?,
    onOpenCourses: () -> Unit,
    onOpenTodo: (CampusTodo) -> Unit,
    onToggleTodo: (CampusTodo) -> Unit,
    onOpenLeaf: (DayLeaf) -> Unit,
    historyDays: Int,
    onLoadOlder: () -> Unit,
    onBackToToday: () -> Unit,
) {
    val todayKey = days.firstOrNull { it.isToday }?.key.orEmpty()
    // 默认只展开今天；null 表示还没手动操作过（用默认），空串表示全部收起
    var expandedRaw by rememberSaveable { mutableStateOf<String?>(null) }
    val expandedDates = remember(expandedRaw, todayKey) {
        expandedRaw?.split(',')?.filter { it.isNotEmpty() }?.toSet()
            ?: if (todayKey.isEmpty()) emptySet() else setOf(todayKey)
    }
    fun toggleDay(key: String) {
        val cur = expandedDates.toMutableSet()
        if (!cur.add(key)) cur.remove(key)
        expandedRaw = cur.joinToString(",")
    }

    // 点击分类主枝只突出该分类，再点一次恢复
    var focusKind by remember { mutableStateOf<LeafKind?>(null) }

    // 记录已渲染过的条目：只有第一次出现的新日程才播放枝条延伸，滚动回来不重播
    val seenKeys = remember { mutableSetOf<String>() }
    val rows = remember(days, expandedDates, focusKind) {
        val firstPass = seenKeys.isEmpty()
        buildList {
            days.forEachIndexed { dayIndex, day ->
                val expanded = day.key in expandedDates
                add(DayRow(day, expanded, dayIndex == days.lastIndex))
                if (!expanded) return@forEachIndexed
                if (day.isEmpty) {
                    add(EmptyRow(day.key, if (day.isHoliday) "假期，今天没有课" else "没有安排"))
                    return@forEachIndexed
                }
                listOf(
                    LeafKind.COURSE to day.courses,
                    LeafKind.TODO to day.todos,
                    LeafKind.EXAM to day.exams,
                ).forEach { (kind, leaves) ->
                    if (leaves.isEmpty()) return@forEach
                    add(GroupRow(day.key, kind, leaves.size))
                    leaves.forEachIndexed { index, leaf ->
                        val itemKey = "item:${day.key}:${kind.name}:${leaf.key}"
                        val isNew = !firstPass && !seenKeys.contains(itemKey)
                        seenKeys.add(itemKey)
                        add(ItemRow(day.key, leaf, index == leaves.lastIndex, isNew))
                    }
                }
            }
        }
    }

    var addMenu by remember { mutableStateOf(false) }
    val dimOthers = focusKind != null

    // 手势代替按钮：列表在顶部继续下拉 → 加载更早；到底继续上滑 → 回到今天
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val triggerPx = with(density) { 72.dp.toPx() }
    val maxPullPx = with(density) { 132.dp.toPx() }
    var topPull by remember { mutableFloatStateOf(0f) }
    var bottomPull by remember { mutableFloatStateOf(0f) }
    // 快速双次手势：两次触发间隔在 800ms 内视为一组
    var lastLoadAt by remember { mutableLongStateOf(0L) }
    val gestureConnection = remember(listState, historyDays, triggerPx) {
        object : NestedScrollConnection {
            // 不消费滚动：让 LazyColumn 自己的拉伸回弹照常生效，只记录越界距离
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                val atBottom = !listState.canScrollForward
                if (available.y > 0f && atTop) {
                    topPull = (topPull + available.y).coerceAtMost(maxPullPx)
                } else if (available.y < 0f && atBottom && historyDays > 0) {
                    bottomPull = (bottomPull + (-available.y)).coerceAtMost(maxPullPx)
                } else {
                    topPull = 0f
                    bottomPull = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val loadOlder = topPull >= triggerPx
                val backToday = bottomPull >= triggerPx && historyDays > 0
                topPull = 0f
                bottomPull = 0f
                val now = System.currentTimeMillis()
                when {
                    loadOlder -> {
                        // 快速双次下拉：一次再补一天，省得反复拉
                        val double = now - lastLoadAt < 800L
                        lastLoadAt = now
                        onLoadOlder()
                        if (double) onLoadOlder()
                    }
                    backToday -> onBackToToday()
                }
                // 不消费惯性，交给系统完成回弹收尾
                return Velocity.Zero
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .nestedScroll(gestureConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = FloatingTabBarClearance),
    ) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("日程", color = InkDark, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(
                            today.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)),
                            color = InkGray,
                            fontSize = 11.5.sp,
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { addMenu = true },
                            modifier = Modifier.size(34.dp).clip(CircleShape).background(BrandGreen.copy(alpha = 0.13f)),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "新建日程", tint = BrandGreen, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("新建待办") },
                                leadingIcon = { Icon(Icons.Outlined.AddTask, null) },
                                onClick = { addMenu = false; onAddTask() },
                            )
                            DropdownMenuItem(
                                text = { Text("新建备考") },
                                leadingIcon = { Icon(Icons.Outlined.Event, null) },
                                onClick = { addMenu = false; onAddExam() },
                            )
                            DropdownMenuItem(
                                text = { Text("导入 .ics 日历") },
                                leadingIcon = { Icon(Icons.Outlined.FileUpload, null) },
                                onClick = { addMenu = false; onImportIcs() },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                val todayIsHoliday = days.firstOrNull { it.isToday }?.isHoliday == true
                Text(
                    when {
                        days.all { it.isEmpty } && todayIsHoliday -> "今天休息 · 没有安排"
                        days.all { it.isEmpty } -> "没有安排"
                        todayIsHoliday -> if (remainCount == 0) "今天休息 · 没有待办" else "今天休息 · 接下来 $remainCount 项"
                        remainCount == 0 -> "今天已全部结束 · 今日叶子 $todayLeafCount"
                        else -> "接下来 $remainCount 项 · 今日叶子 $todayLeafCount"
                    },
                    color = InkGray,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = DAY_NUM_STYLE,
                )
            }
        }

        if (showGuide) {
            item(key = "guide") {
                GuideCard(
                    GuideMessage(
                        "日程现在是一棵树",
                        "日期是树干，课程、待办、备考是三根主枝。结束的日程会在原地收成叶子，点叶子可以看详情并恢复。",
                        "知道了",
                    ) { onHideTip() },
                    Modifier.fillMaxWidth().padding(bottom = 6.dp),
                )
            }
        }

        // 树冠：标题下方伸出的一小段枝与叶，主干从这里接住「今天」
        item(key = "crown") { CrownBranch() }

        items(rows, key = { it.key }) { row ->
            when (row) {
                is DayRow -> DayTrunkRow(
                    branch = row.branch,
                    expanded = row.expanded,
                    hasChildren = !row.branch.isEmpty,
                    continueTrunk = (row.expanded && !row.branch.isEmpty) || !row.isLastDay,
                    onToggle = { toggleDay(row.branch.key) },
                )

                is EmptyRow -> EmptyBranchRow(row.text)

                is GroupRow -> GroupBranchRow(
                    kind = row.kind,
                    count = row.count,
                    focused = focusKind == row.kind,
                    dimmed = dimOthers && focusKind != row.kind,
                    onToggleFocus = { focusKind = if (focusKind == row.kind) null else row.kind },
                )

                is ItemRow -> ItemTwigRow(
                    leaf = row.leaf,
                    isLastChild = row.isLastChild,
                    animateIn = row.isNew,
                    dimmed = dimOthers && focusKind != row.leaf.kind,
                    onClick = {
                        when {
                            row.leaf.isLeaf -> onOpenLeaf(row.leaf)
                            row.leaf.kind == LeafKind.COURSE -> onOpenCourses()
                            row.leaf.todo != null -> onOpenTodo(row.leaf.todo)
                        }
                    },
                    onLongClick = {
                        when {
                            row.leaf.todo == null -> onOpenCourses()
                            else -> onToggleTodo(row.leaf.todo)
                        }
                    },
                )
            }
        }

        // 折叠时给整个分类一个轻入口，不额外增加折叠层级
        if (onOpenTaskList != null || onOpenExamList != null) {
            item(key = "footer") {
                Row(
                    Modifier.fillMaxWidth().padding(start = (RAIL_DP + 4).dp, top = 10.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (onOpenTaskList != null) {
                        Text(
                            "全部待办 ›",
                            color = TREE_INK.copy(alpha = 0.7f),
                            fontSize = 11.5.sp,
                            modifier = Modifier.clickable(onClick = onOpenTaskList).padding(vertical = 8.dp),
                        )
                    }
                    if (onOpenExamList != null) {
                        Text(
                            "全部备考 ›",
                            color = TREE_INK.copy(alpha = 0.7f),
                            fontSize = 11.5.sp,
                            modifier = Modifier.clickable(onClick = onOpenExamList).padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }

        // 顶部下拉：提示随手指一起下移，松手回弹后消失
        PullHint(
            pull = topPull,
            trigger = triggerPx,
            label = "下拉查看更早",
            releaseLabel = "松开查看更早",
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 6.dp)
                .graphicsLayer { translationY = (topPull * 0.62f).coerceAtMost(56f) },
        )
        // 底部上滑：有历史时回到今天
        if (historyDays > 0) {
            PullHint(
                pull = bottomPull,
                trigger = triggerPx,
                label = "上滑收起一天",
                releaseLabel = "松开收起一天",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 92.dp)
                    .graphicsLayer { translationY = -(bottomPull * 0.62f).coerceAtMost(56f) },
            )
        }
    }
}

/** 手势提示：跟手出现，达到阈值后变成「松开…」 */
@Composable
private fun PullHint(
    pull: Float,
    trigger: Float,
    label: String,
    releaseLabel: String,
    modifier: Modifier = Modifier,
) {
    if (pull <= 0f) return
    val progress = (pull / trigger).coerceIn(0f, 1f)
    // QQ 下拉提示的观感：小尺寸、浅底、细描边，随手指淡入而不是突兀出现
    Row(
        modifier
            .graphicsLayer { alpha = (0.25f + 0.75f * progress) }
            .clip(RoundedCornerShape(18.dp))
            .background(if (IsDark) Color(0xFF2C2621).copy(alpha = 0.94f) else Color(0xFFFFFFFF).copy(alpha = 0.96f))
            .border(0.8.dp, TREE_INK.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // 环形进度代替箭头：随拉动比例填充，到阈值整圈闭合
        Canvas(Modifier.size(15.dp)) {
            val stroke = 1.7.dp.toPx()
            val radius = (size.minDimension - stroke) / 2f
            drawCircle(
                color = TREE_INK.copy(alpha = 0.14f),
                radius = radius,
                style = Stroke(stroke),
            )
            if (progress > 0f) {
                drawArc(
                    color = TREE_INK.copy(alpha = 0.45f + 0.45f * progress),
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                )
            }
        }
        Text(
            if (progress >= 1f) releaseLabel else label,
            color = TREE_INK.copy(alpha = 0.55f + 0.4f * progress),
            fontSize = 11.sp,
            fontWeight = if (progress >= 1f) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** 树干行：一天。高度 52dp 保证点击热区足够 */
@Composable
private fun DayTrunkRow(
    branch: DayBranch,
    expanded: Boolean,
    hasChildren: Boolean,
    continueTrunk: Boolean,
    onToggle: () -> Unit,
) {
    val height = 66.dp
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TreeRail(
            height = height,
            draw = { h, cy, alpha ->
                val trunkX = TRUNK_DP.dp.toPx()
                val endY = if (hasChildren && expanded) h else cy
                drawTreeLine(trunkX, 0f, if (continueTrunk) h else endY, alpha)
                if (branch.isToday) {
                    drawCircle(TreePaperColor.copy(alpha = alpha), 5.6.dp.toPx(), Offset(trunkX, cy))
                    drawCircle(TREE_INK.copy(alpha = 0.88f * alpha), 5.6.dp.toPx(), Offset(trunkX, cy), style = Stroke(1.9.dp.toPx()))
                    drawCircle(TREE_INK.copy(alpha = 0.9f * alpha), 2.1.dp.toPx(), Offset(trunkX, cy))
                } else {
                    drawCircle(TreePaperColor.copy(alpha = alpha), 4.6.dp.toPx(), Offset(trunkX, cy))
                    drawCircle(TREE_INK.copy(alpha = 0.5f * alpha), 4.6.dp.toPx(), Offset(trunkX, cy), style = Stroke(1.6.dp.toPx()))
                }
            },
        )
        Text(
            branch.title,
            color = InkDark,
            fontSize = 16.sp,
            fontWeight = if (branch.isToday) FontWeight.Bold else FontWeight.SemiBold,
        )
        Spacer(Modifier.width(8.dp))
        Text(branch.dateLabel, color = InkGray, fontSize = 12.sp, style = DAY_NUM_STYLE)
        // 法定假期标「休」，并已在数据层过滤掉当天的课程
        if (branch.isHoliday) {
            Spacer(Modifier.width(6.dp))
            Text(
                "休",
                color = TREE_ALERT,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(TREE_ALERT.copy(alpha = 0.13f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        if (branch.leafCount > 0) {
            Text(
                "叶 ${branch.leafCount}",
                color = TREE_LEAF.copy(alpha = 0.95f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = DAY_NUM_STYLE,
            )
            Spacer(Modifier.width(6.dp))
        }
        val rotation by animateFloatAsState(if (expanded) 90f else 0f, label = "dayChevron")
        Icon(
            Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = InkGray,
            modifier = Modifier.size(18.dp).rotate(rotation),
        )
        Spacer(Modifier.width(6.dp))
    }
}

/** 分类主枝的线性小图标 */
private fun kindIcon(kind: LeafKind): ImageVector = when (kind) {
    LeafKind.COURSE -> Icons.Outlined.MenuBook
    LeafKind.TODO -> Icons.Outlined.TaskAlt
    LeafKind.EXAM -> Icons.Outlined.Event
}

/**
 * 树冠：标题下方一段短短的主干，向右伸出两条弯枝和几片叶子。
 * 它和下面的「今天」共用同一条主干，形成一棵从上往下生长的树。
 */
@Composable
private fun CrownBranch() {
    Canvas(Modifier.fillMaxWidth().height(76.dp)) {
        val h = size.height
        val trunkX = TRUNK_DP.dp.toPx()
        drawLine(
            color = TREE_INK.copy(alpha = 0.55f),
            start = Offset(trunkX, 0f),
            end = Offset(trunkX, h),
            strokeWidth = 2.3.dp.toPx(),
            cap = StrokeCap.Round,
        )
        // 主枝：根部粗、末梢细，笔触随路径收尖
        val main = Path().apply {
            moveTo(trunkX, h * 0.72f)
            cubicTo(
                trunkX, h * 0.55f,
                trunkX + 40.dp.toPx(), h * 0.48f,
                trunkX + 78.dp.toPx(), h * 0.14f,
            )
        }
        drawTaperedPath(main, TREE_INK.copy(alpha = 0.52f), 2.0.dp.toPx(), 0.7.dp.toPx(), 26)

        // 叶片一律从枝条上的着生点长出：沿枝两侧互生，越靠枝端越小
        val measure = PathMeasure().apply { setPath(main, false) }
        val total = measure.length
        fun onStem(fraction: Float) = measure.getPosition(total * fraction)
        // 叶子方向跟随枝条切线：枝条弯到哪里，叶子就跟着倾到哪里
        fun stemAngle(fraction: Float): Float {
            val tangent = measure.getTangent(total * fraction)
            return Math.toDegrees(atan2(tangent.y.toDouble(), tangent.x.toDouble())).toFloat()
        }

        val spots = listOf(0.16f, 0.27f, 0.38f, 0.49f, 0.60f, 0.71f, 0.81f, 0.90f)
        spots.forEachIndexed { index, fraction ->
            val angle = stemAngle(fraction)
            val shrink = 1f - index * 0.035f
            val len = 10.6.dp.toPx() * shrink
            val halfW = 4.1.dp.toPx() * shrink
            // 上侧叶：与枝条成较锐的角，朝上偏外
            branchLeaf(onStem(fraction), angle - 42f, len, halfW, 0.62f)
            // 下侧叶：翻向上方，与上侧叶交错，避免整排叶子同向
            branchLeaf(onStem(fraction), angle - 100f, len * 0.92f, halfW * 0.94f, 0.54f)
        }
        // 枝端：几片新叶朝生长方向簇生
        val tip = onStem(1f)
        val tipAngle = stemAngle(1f)
        branchLeaf(tip, tipAngle - 18f, 9.6.dp.toPx(), 3.8.dp.toPx(), 0.7f)
        branchLeaf(tip, tipAngle - 58f, 9.0.dp.toPx(), 3.6.dp.toPx(), 0.66f)
        branchLeaf(tip, tipAngle - 98f, 8.6.dp.toPx(), 3.4.dp.toPx(), 0.6f)
        branchLeaf(onStem(0.94f), tipAngle - 132f, 8.0.dp.toPx(), 3.2.dp.toPx(), 0.52f)
        branchLeaf(onStem(0.94f), tipAngle + 8f, 8.0.dp.toPx(), 3.2.dp.toPx(), 0.52f)
        // 主干顶端一片，收住线条
        branchLeaf(Offset(trunkX, 0f), -76f, 8.4.dp.toPx(), 3.4.dp.toPx(), 0.6f)
        branchLeaf(Offset(trunkX, 1.dp.toPx()), -112f, 7.8.dp.toPx(), 3.2.dp.toPx(), 0.5f)
    }
}

/** 展开后当天没有安排：只延续主干，留一句轻文字 */
@Composable
private fun EmptyBranchRow(text: String = "没有安排") {
    val height = 40.dp
    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        TreeRail(height = height) { h, _, alpha ->
            drawTreeLine(TRUNK_DP.dp.toPx(), 0f, h, alpha)
        }
        Text(text, color = InkGray.copy(alpha = 0.75f), fontSize = 11.5.sp)
    }
}

/** 主枝行：课程 / 待办 / 备考。点击只突出该分类，不折叠 */@Composable
private fun GroupBranchRow(
    kind: LeafKind,
    count: Int,
    focused: Boolean,
    dimmed: Boolean,
    onToggleFocus: () -> Unit,
) {
    val height = 54.dp
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clickable(onClick = onToggleFocus),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TreeRail(
            height = height,
            draw = { h, cy, alpha ->
                val trunkX = TRUNK_DP.dp.toPx()
                val groupX = GROUP_DP.dp.toPx()
                drawTreeLine(trunkX, 0f, h, alpha)
                drawTreeBranch(trunkX, groupX, cy, alpha)
                // 分叉处冒两片小芽，手稿感的点睛
                drawSprout(trunkX + 7.dp.toPx(), cy - 9.dp.toPx(), alpha)
                // 分类节点往下继续延伸，接住它自己的日程小枝；二级枝比主干细
                drawTreeLine(groupX, cy, h, alpha, 1.8.dp)
                // 分类节点用与日程一致的圆环，聚焦时环内点实心
                val ringR = 3.6.dp.toPx()
                drawCircle(TreePaperColor.copy(alpha = alpha), ringR, Offset(groupX, cy))
                drawCircle(
                    TREE_INK.copy(alpha = (if (focused) 0.9f else 0.6f) * alpha),
                    ringR,
                    Offset(groupX, cy),
                    style = Stroke(1.5.dp.toPx()),
                )
                if (focused) {
                    drawCircle(TREE_INK.copy(alpha = alpha), 1.3.dp.toPx(), Offset(groupX, cy))
                }
            },
        )
        Icon(
            kindIcon(kind),
            contentDescription = null,
            tint = TREE_INK.copy(alpha = if (dimmed) 0.35f else 0.85f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            kind.label,
            color = if (focused) TREE_INK else TREE_INK.copy(alpha = if (dimmed) 0.4f else 0.82f),
            fontSize = 14.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            count.toString(),
            color = TREE_INK.copy(alpha = if (dimmed) 0.35f else 0.6f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            style = DAY_NUM_STYLE,
        )
    }
}

/** 小枝行：具体日程；isLeaf 时收成叶子，高度压到 34dp */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemTwigRow(
    leaf: DayLeaf,
    isLastChild: Boolean,
    animateIn: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    val breath = if (leaf.state == NodeState.ACTIVE) ActiveBreath(reduceMotion) else 1f
    // 新日程：枝条从主干轻轻长出来，节点随之淡入
    val grow = rememberGrow(animateIn && !reduceMotion)
    // 完成或结束时，圆点在 220ms 内收成叶子；关闭动态效果时直接落到终态
    val morphTarget = if (leaf.isLeaf) 1f else 0f
    val morphAnim by animateFloatAsState(morphTarget, tween(220), label = "leafMorph")
    val morph = if (reduceMotion) morphTarget else morphAnim
    val height = if (leaf.isLeaf) 50.dp else 66.dp
    val alpha = if (dimmed) 0.4f else 1f

    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .alpha(if (dimmed) 0.5f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TreeRail(
            height = height,
            draw = { h, cy, railAlpha ->
                val groupX = GROUP_DP.dp.toPx()
                val itemX = ITEM_DP.dp.toPx()
                // 主干贯穿每一行，任何一天、任何分类下都不会断开
                drawTreeLine(TRUNK_DP.dp.toPx(), 0f, h, railAlpha)
                // 分类竖线：最后一个子项在节点处收尾，不再继续向下
                drawTreeLine(groupX, 0f, if (isLastChild) cy else h, railAlpha, 1.8.dp)
                drawTreeBranch(groupX, itemX, cy, railAlpha, grow)
                drawTreeNode(itemX, cy, leaf.state, breath, railAlpha * grow, morph)
            },
        )
        if (leaf.isLeaf) {
            Text(
                "${leaf.title} · ${if (leaf.kind == LeafKind.COURSE) "结束" else "已完成"}",
                color = TREE_LEAF.copy(alpha = 0.95f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                leaf.timeText.orEmpty(),
                color = TREE_INK.copy(alpha = 0.55f),
                fontSize = 11.5.sp,
                style = DAY_NUM_STYLE,
            )
            Spacer(Modifier.width(4.dp))
        } else {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    leaf.title,
                    color = when (leaf.state) {
                        NodeState.ACTIVE -> TREE_ACTIVE
                        NodeState.OVERDUE -> TREE_ALERT
                        else -> InkDark
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (leaf.subtitle.isNotBlank()) {
                    Text(
                        leaf.subtitle,
                        color = InkGray.copy(alpha = alpha),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                leaf.timeText?.let {
                    Text(it, color = InkMid.copy(alpha = alpha), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, style = DAY_NUM_STYLE)
                }
                leaf.endText?.let {
                    Text(it, color = InkGray.copy(alpha = alpha), fontSize = 11.sp, style = DAY_NUM_STYLE)
                }
            }
            Spacer(Modifier.width(2.dp))
        }
    }
}

/** 树线绘制区：固定宽度 [RAIL_DP]，由调用方给出具体画法 */
@Composable
private fun TreeRail(
    height: Dp,
    draw: DrawScope.(h: Float, cy: Float, alpha: Float) -> Unit,
) {
    Canvas(Modifier.width(RAIL_DP.dp).height(height)) {
        draw(size.height, size.height / 2f, 1f)
    }
}

/** 分枝：像树干分叉一样先向下、再饱满地弯向节点，末端可随生长进度延伸 */
private fun DrawScope.drawTreeBranch(
    fromX: Float,
    toX: Float,
    y: Float,
    alpha: Float,
    progress: Float = 1f,
) {
    val endX = fromX + (toX - fromX) * progress.coerceIn(0f, 1f)
    val span = endX - fromX
    if (span < 0.5f) return
    // 圆角占满缩进距离，弧走得饱满，避免出现直角或折点
    val corner = 12.dp.toPx().coerceAtMost(span * 0.92f)
    val path = Path().apply {
        moveTo(fromX, y - corner)
        cubicTo(
            fromX, y - corner * 0.16f,
            fromX + corner * 0.16f, y,
            fromX + corner, y,
        )
        if (endX > fromX + corner + 0.5f) lineTo(endX, y)
    }
    // 从主干处略粗、到节点处略细，像笔尖轻轻收住的墨线
    drawTaperedPath(
        path = path,
        color = TREE_INK.copy(alpha = 0.58f * alpha),
        startWidth = 1.9.dp.toPx(),
        endWidth = 1.2.dp.toPx(),
    )
}

/**
 * 沿路径分段取样，用逐段变宽的线段模拟毛笔笔触，
 * 这样一条枝从根部到末梢会有轻微粗细变化，而不是等宽的机械线条。
 */
private fun DrawScope.drawTaperedPath(
    path: Path,
    color: Color,
    startWidth: Float,
    endWidth: Float,
    segments: Int = 16,
) {
    val measure = PathMeasure()
    measure.setPath(path, false)
    val total = measure.length
    if (total <= 0f) return
    var prev = measure.getPosition(0f)
    for (i in 1..segments) {
        val distance = total * i / segments
        val current = measure.getPosition(distance)
        val w = startWidth + (endWidth - startWidth) * (i.toFloat() / segments)
        drawLine(color, prev, current, strokeWidth = w, cap = StrokeCap.Round)
        prev = current
    }
}

private fun DrawScope.drawTreeLine(x: Float, fromY: Float, toY: Float, alpha: Float, width: Dp = 2.3.dp) {
    if (toY <= fromY) return
    drawLine(
        color = TREE_INK.copy(alpha = 0.55f * alpha),
        start = Offset(x, fromY),
        end = Offset(x, toY),
        strokeWidth = width.toPx(),
        cap = StrokeCap.Round,
    )
}

/** 主枝根部的小芽：两片叶子，点到为止，不做多余装饰 */
private fun DrawScope.drawSprout(x: Float, y: Float, alpha: Float) {
    val len = 4.6.dp.toPx()
    val halfW = 1.7.dp.toPx()
    rotate(degrees = -42f, pivot = Offset(x, y)) {
        drawOval(
            color = TREE_LEAF.copy(alpha = 0.5f * alpha),
            topLeft = Offset(x - halfW, y - len),
            size = Size(halfW * 2, len * 1.5f),
        )
    }
    rotate(degrees = 32f, pivot = Offset(x, y)) {
        drawOval(
            color = TREE_LEAF.copy(alpha = 0.38f * alpha),
            topLeft = Offset(x - halfW * 0.85f, y - len * 0.85f),
            size = Size(halfW * 1.7f, len * 1.3f),
        )
    }
}

/** 节点：空心=未开始，浅灰=未来，实心暖橙=进行中，低饱和红=逾期，叶子=已结束/已完成 */
private fun DrawScope.drawTreeNode(
    x: Float,
    y: Float,
    state: NodeState,
    breath: Float,
    alpha: Float,
    morph: Float = 0f,
) {
    when (state) {
        NodeState.ACTIVE -> {
            drawCircle(TREE_ACTIVE.copy(alpha = 0.16f * breath * alpha), 9.dp.toPx(), Offset(x, y))
            drawCircle(TREE_ACTIVE.copy(alpha = 0.40f * breath * alpha), 6.6.dp.toPx(), Offset(x, y))
            drawCircle(TREE_ACTIVE.copy(alpha = alpha), 4.4.dp.toPx(), Offset(x, y))
        }
        NodeState.OVERDUE -> {
            drawCircle(TREE_ALERT.copy(alpha = 0.18f * alpha), 8.dp.toPx(), Offset(x, y))
            drawCircle(TREE_ALERT.copy(alpha = 0.9f * alpha), 4.2.dp.toPx(), Offset(x, y))
        }
        NodeState.FUTURE -> {
            drawCircle(TreePaperColor.copy(alpha = 0.9f * alpha), 3.6.dp.toPx(), Offset(x, y))
            drawCircle(
                TREE_INK.copy(alpha = 0.34f * alpha),
                3.6.dp.toPx(),
                Offset(x, y),
                style = Stroke(1.2.dp.toPx()),
            )
        }
        NodeState.PAST, NodeState.DONE -> {
            // 圆点淡出、叶片放大，形成「原地长成叶子」的过渡
            if (morph < 1f) {
                drawCircle(
                    TREE_INK.copy(alpha = 0.5f * (1f - morph) * alpha),
                    3.4.dp.toPx(),
                    Offset(x, y),
                    style = Stroke(1.4.dp.toPx()),
                )
            }
            drawLeaf(x, y, alpha * morph.coerceAtLeast(0.02f), 0.6f + 0.4f * morph)
        }
        NodeState.UPCOMING -> {
            // 白心圆环：和 dsh 手稿一致的节点形状
            drawCircle(TreePaperColor.copy(alpha = alpha), 4.4.dp.toPx(), Offset(x, y))
            drawCircle(
                TREE_INK.copy(alpha = 0.72f * alpha),
                4.4.dp.toPx(),
                Offset(x, y),
                style = Stroke(1.6.dp.toPx()),
            )
        }
    }
}

/** 叶片宽度轮廓：叶基窄、中部最宽、叶尖收拢 */
private fun widthProfile(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return (sin(Math.PI * Math.pow(x.toDouble(), 0.82)).toFloat() * 0.95f) + 0.05f
}

/** 带叶缘锯齿的叶片：沿两侧各做若干凹凸，叶尖收成一点 */
private fun leafPath(base: Offset, len: Float, halfW: Float, teeth: Int = 6): Path {
    val path = Path()
    path.moveTo(base.x, base.y)
    // 右侧由叶基到叶尖
    for (i in 1..teeth) {
        val t = i.toFloat() / teeth
        val w = halfW * widthProfile(t) * if (i % 2 == 0) 0.84f else 1f
        path.lineTo(base.x + w, base.y - len * t)
        if (i < teeth) {
            val tm = t + 0.5f / teeth
            val wm = halfW * widthProfile(tm) * 0.70f
            path.lineTo(base.x + wm, base.y - len * tm)
        }
    }
    // 左侧由叶尖回到叶基
    for (i in teeth - 1 downTo 1) {
        val t = i.toFloat() / teeth
        val w = halfW * widthProfile(t) * if (i % 2 == 0) 0.84f else 1f
        path.lineTo(base.x - w, base.y - len * t)
        val tm = t - 0.5f / teeth
        if (tm > 0f) {
            val wm = halfW * widthProfile(tm) * 0.70f
            path.lineTo(base.x - wm, base.y - len * tm)
        }
    }
    path.close()
    return path
}

/** 叶子：从枝条上长出叶柄，再斜着展开，叶尖朝外，而不是凭空浮在节点上 */
private fun DrawScope.drawLeaf(x: Float, y: Float, alpha: Float, scale: Float) {
    val stem = 3.2.dp.toPx() * scale
    // 叶柄朝右上伸出，模拟从左侧枝条着生
    val rad = Math.toRadians(-42.0)
    val dx = cos(rad).toFloat()
    val dy = sin(rad).toFloat()
    val base = Offset(x + dx * stem, y + dy * stem)
    drawLine(
        color = TREE_LEAF.copy(alpha = 0.55f * alpha),
        start = Offset(x, y),
        end = base,
        strokeWidth = 1.2.dp.toPx() * scale,
        cap = StrokeCap.Round,
    )
    rotate(degrees = 48f, pivot = base) {
        val len = 8.6.dp.toPx() * scale
        val w = 3.9.dp.toPx() * scale
        drawPath(leafPath(base, len, w), color = TREE_LEAF.copy(alpha = 0.75f * alpha))
        drawLine(
            color = TREE_LEAF.copy(alpha = 0.9f * alpha),
            start = Offset(base.x, base.y),
            end = Offset(base.x, base.y - len * 0.86f),
            strokeWidth = 0.7.dp.toPx() * scale,
            cap = StrokeCap.Round,
        )
    }
}

/** 树冠叶片：必须长在枝条的着生点上，先出叶柄，再朝上外展 */
private fun DrawScope.branchLeaf(
    onStem: Offset,
    angleDeg: Float,
    lenPx: Float,
    halfWPx: Float,
    alpha: Float,
) {
    val rad = Math.toRadians(angleDeg.toDouble())
    val dx = cos(rad).toFloat()
    val dy = sin(rad).toFloat()
    val stem = 3.4.dp.toPx()
    val leafBase = Offset(onStem.x + dx * stem, onStem.y + dy * stem)
    drawLine(
        color = TREE_LEAF.copy(alpha = 0.55f * alpha),
        start = onStem,
        end = leafBase,
        strokeWidth = 1.1.dp.toPx(),
        cap = StrokeCap.Round,
    )
    rotate(degrees = angleDeg + 90f, pivot = leafBase) {
        drawPath(leafPath(leafBase, lenPx, halfWPx), color = TREE_LEAF.copy(alpha = 0.85f * alpha))
        drawLine(
            color = TREE_LEAF.copy(alpha = 0.95f * alpha),
            start = Offset(leafBase.x, leafBase.y),
            end = Offset(leafBase.x, leafBase.y - lenPx * 0.86f),
            strokeWidth = 0.65.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** 新日程出现时枝条从主干轻轻延伸出来，320ms；关闭动态效果时直接到终态 */
@Composable
private fun rememberGrow(animate: Boolean): Float {
    if (!animate) return 1f
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        anim.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
    }
    return anim.value
}

/** 当前节点缓慢呼吸，不持续跳动；开启系统「减少动态效果」后直接静态 */
@Composable
private fun ActiveBreath(reduceMotion: Boolean): Float {    if (reduceMotion) return 1f
    val transition = rememberInfiniteTransition(label = "nodeBreath")
    val value by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "nodeBreathValue",
    )
    return value
}

/** 读取系统动画缩放：0 表示用户已关闭动画（无障碍 / 省电） */
@Composable
private fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}

/** 叶子详情：查看已结束内容，并给出恢复入口 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TreeLeafSheet(
    leaf: DayLeaf,
    onDismiss: () -> Unit,
    onRestore: (() -> Unit)?,
    onViewInTimetable: (() -> Unit)?,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                leaf.title,
                color = InkDark,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                buildString {
                    append(leaf.kind.label)
                    append(" · ")
                    append(if (leaf.kind == LeafKind.COURSE) "已结束" else "已完成")
                    if (leaf.timeText != null) {
                        append(" · ")
                        append(leaf.timeText)
                        if (leaf.endText != null) append("–").append(leaf.endText)
                    }
                },
                color = InkGray,
                fontSize = 12.sp,
            )
            if (leaf.subtitle.isNotBlank()) {
                Text(leaf.subtitle, color = InkMid, fontSize = 12.5.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onRestore != null) {
                    Button(onClick = onRestore, shape = RoundedCornerShape(12.dp)) { Text("恢复为未完成") }
                }
                if (onViewInTimetable != null) {
                    OutlinedButton(onClick = onViewInTimetable, shape = RoundedCornerShape(12.dp)) { Text("在课表中查看") }
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        }
    }
}
