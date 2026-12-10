package com.fengkao.timetable.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.data.holiday.HolidayData
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.BrandGreenSoft
import com.fengkao.timetable.ui.theme.CoursePalette
import com.fengkao.timetable.ui.theme.IsDark
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.InkMid
import com.fengkao.timetable.ui.theme.paletteFor
import java.time.LocalDate

private val DAY_CHARS = listOf("一", "二", "三", "四", "五", "六", "日")
private val MONTH_EN = listOf(
    "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"
)

private val RowHeight = 48.dp

/** 供排课面板把课表滚到当前草稿时段用（网格行高 + 表头高度） */
internal val ScheduleRowHeight = RowHeight
private val LeftColumnWidth = 58.dp
/** 横轴（表头）行高：配合表头文字的显式 lineHeight 收紧，由原 60dp 降到 46dp */
private val HeaderHeight = 46.dp
internal val ScheduleHeaderHeight = HeaderHeight

/** 网格与高亮沿用冰蓝和钛黑主题。 */
private val GridBg: Color
    get() = if (IsDark) Color(0xD51D242F) else Color(0xCFF9FCFF)
private val GridLine: Color
    get() = if (IsDark) Color(0x14D9E8FF) else Color(0x70CBD9EB)

/**
 * 二维网格（对照参考图）：
 * - 交叉角：月份（数字 + 英文缩写），强调色
 * - 横轴：星期、日期，以及今日列的蓝色高亮
 * - 纵轴：无底色，大节次号 + 紧凑起止时间
 * - 白色网格底 + 浅灰网格线；课程为马卡龙色块，教师/教室沉底浅色遮罩内居中
 */
@Composable
fun ScheduleGrid(
    weekCourses: List<CourseBlock>,
    weekExams: List<CampusTodo> = emptyList(),
    weekStart: LocalDate,
    today: LocalDate?,
    periodTimes: List<PeriodTime>,
    paletteMap: Map<String, CoursePalette> = emptyMap(),
    iconMap: Map<String, String> = emptyMap(),
    nameOverrides: Map<String, String> = emptyMap(),
    showWeekend: Boolean = true,
    draft: GridDraft? = null,
    onCourseClick: (CourseBlock) -> Unit,
    onExamClick: (CampusTodo) -> Unit = {},
    modifier: Modifier = Modifier,
    rowHeight: androidx.compose.ui.unit.Dp = RowHeight,
) {
    // 若当周存在周六/周日考试，自动展开显示周末列，防止周末考试在课表里隐身。
    val hasWeekendExam = weekExams.any { (it.deadlineDate?.dayOfWeek?.value ?: 1) >= 6 }
    val shownDays = if (showWeekend || hasWeekendExam) 1..7 else 1..5
    val maxExamEnd = weekExams.maxOfOrNull { it.overlappingPeriods(periodTimes).last } ?: 0
    val maxPeriod = maxOf(
        10,
        weekCourses.maxOfOrNull { it.endPeriod } ?: 0,
        maxExamEnd,
        draft?.slots?.maxOfOrNull { it.end } ?: 0,
    )
    val narrow = shownDays.last > 5
    val headerBg = if (IsDark) Color(0xFF202733) else Color(0xEFF6FAFF)
    val cellBg = GridBg
    val todayCellBg = BrandGreenSoft.copy(alpha = 0.64f)
    val railBg = Color.Transparent
    val gridLineColor = GridLine
    val weekendColor = BrandGreen

    Column(modifier) {
        // ---- 横轴：月份、星期和日期 ----
        Row(
            Modifier
                .fillMaxWidth()
                .height(HeaderHeight)
                .background(headerBg)
        ) {
            Box(
                Modifier
                    .width(LeftColumnWidth)
                    .fillMaxHeight(),
                // 月份始终居中于两轴交点
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${weekStart.monthValue}",
                        fontSize = 20.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandGreen,
                    )
                    Text(
                        MONTH_EN[weekStart.monthValue - 1],
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        letterSpacing = 1.sp,
                        color = BrandGreen.copy(alpha = 0.65f),
                    )
                }
            }
            shownDays.forEach { day ->
                val date = weekStart.plusDays((day - 1).toLong())
                val isToday = today != null && today == date
                val hasExamOnDay = weekExams.any { it.deadlineDate == date }
                val isWeekend = day >= 6
                // 休/班：法定假日本身一律为「休」；「班」仅用于国务院补班日且当天确有课的情况
                val holiday = HolidayData.holidayOn(date)
                val hasClass = weekCourses.any { it.dayOfWeek == day }
                val holidayBadge: String? = when {
                    holiday != null -> "休"
                    HolidayData.isMakeupWorkday(date) && hasClass -> "班"
                    else -> null
                }
                val dayColor = when {
                    hasExamOnDay -> Color(0xFFE11D48)
                    isToday -> BrandGreen
                    isWeekend -> weekendColor
                    else -> InkMid
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            when {
                                isToday -> BrandGreenSoft
                                holidayBadge == "休" -> BrandGreenSoft.copy(alpha = 0.45f)
                                holidayBadge == "班" -> Color(0x1AEA8C1B)
                                else -> Color.Transparent
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (narrow) DAY_CHARS[day - 1] else "周" + DAY_CHARS[day - 1],
                            // 横轴字号：14.3sp 调小 20% → 11.44sp
                            fontSize = 11.44.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isToday || isWeekend) FontWeight.SemiBold else FontWeight.Medium,
                            color = dayColor,
                        )
                        Text(
                            "${date.dayOfMonth}",
                            // 横轴字号：10.4sp 调小 20% → 8.32sp
                            fontSize = 8.32.sp,
                            lineHeight = 10.sp,
                            color = when {
                                isToday -> BrandGreen
                                isWeekend -> weekendColor.copy(alpha = 0.75f)
                                else -> InkGray
                            },
                        )
                        Spacer(Modifier.height(2.dp))
                        when {
                            // 考试日优先显示红点
                            hasExamOnDay -> Box(
                                Modifier
                                    .size(3.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE11D48))
                            )
                            holidayBadge != null -> Text(
                                holidayBadge,
                                fontSize = 7.5.sp,
                                lineHeight = 8.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (holidayBadge == "休") BrandGreen else Color(0xFFEA8C1B),
                            )
                            else -> Box(
                                Modifier
                                    .size(3.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isToday) BrandGreen else InkGray.copy(alpha = 0.35f)
                                    )
                            )
                        }
                    }
                }
            }
        }

        // ---- 主体：时间轴（无底色）+ 白色网格 ----
        Box(
            Modifier
                .fillMaxWidth()
                .height(rowHeight * maxPeriod)
        ) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .width(LeftColumnWidth)
                        .fillMaxHeight()
                        .background(railBg)
                ) {
                    for (p in 1..maxPeriod) {
                        val pt = periodTimes.getOrNull(p - 1)
                        Box(
                            Modifier.fillMaxWidth().height(rowHeight),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                // 节次号：主信息
                                Text("$p", fontSize = 14.sp, lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold, color = InkDark)
                                Spacer(Modifier.height(1.dp))
                                if (pt != null) Text(
                                    "${pt.startText()}–${pt.endText()}",
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    color = InkMid,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                shownDays.forEach { day ->
                    // 竖向网格线
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(gridLineColor)
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (weekStart.plusDays((day - 1).toLong()) == today)
                                todayCellBg else cellBg)
                    ) {
                        // 横向网格线（底层）
                        Column(Modifier.fillMaxSize()) {
                            repeat(maxPeriod) {
                                Box(Modifier.fillMaxWidth().height(rowHeight)) {
                                    HorizontalDivider(thickness = 1.dp, color = gridLineColor)
                                }
                            }
                        }
                        // 课程卡：位置与高度严格由节次决定
                        val colDate = weekStart.plusDays((day - 1).toLong())
                        val dayExams = weekExams.filter { it.deadlineDate == colDate }
                        val dayCourses = weekCourses.filter { it.dayOfWeek == day }
                        // 备考提醒按课程名与该天的课程卡配对：命中就把「考」嵌进卡片标题行，
                        // 让课程名与角标各占其位，任何情况下都不会互相遮挡。
                        val matchedExamIds = mutableSetOf<String>()
                        dayCourses.forEach { course ->
                            val matched = dayExams.firstOrNull {
                                it.courseName.isNotBlank() && it.courseName == course.name
                            }
                            matched?.let { matchedExamIds += it.id }
                            val top = ((course.startPeriod - 1) * rowHeight.value).dp + 3.dp
                            val cardHeight =
                                ((course.endPeriod - course.startPeriod + 1) * rowHeight.value).dp - 6.dp
                            CourseCard(
                                course = course,
                                narrow = narrow,
                                paletteMap = paletteMap,
                                nameOverrides = nameOverrides,
                                iconKey = iconMap[course.name],
                                exam = matched,
                                onExamClick = onExamClick,
                                modifier = Modifier
                                    .offset(y = top)
                                    .height(cardHeight)
                                    .padding(horizontal = 2.dp),
                                onClick = { onCourseClick(course) },
                            )
                        }
                        // 当天空堂的考试：仍用轻量角标落在那节课的位置，不铺大卡片
                        dayExams
                            .filter { it.id !in matchedExamIds }
                            .forEach { exam ->
                                val span = exam.overlappingPeriods(periodTimes)
                                val top = ((span.first - 1) * rowHeight.value).dp + 4.dp
                                ExamBadge(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(y = top)
                                        .padding(end = 3.dp),
                                    onClick = { onExamClick(exam) },
                                )
                            }
                        // 排课草稿：半透明幽灵卡，压在真课程上面才看得见冲突
                        draft?.slots?.forEachIndexed { index, slot ->
                            if (slot.day != day) return@forEachIndexed
                            val top = ((slot.start - 1) * rowHeight.value).dp + 3.dp
                            val cardHeight =
                                ((slot.end - slot.start + 1) * rowHeight.value).dp - 6.dp
                            GhostCard(
                                title = draft.label.ifBlank { "新建课程" },
                                place = draft.place,
                                day = slot.day,
                                start = slot.start,
                                end = slot.end,
                                conflict = index in draft.conflictIndexes,
                                active = index == draft.activeIndex,
                                narrow = narrow,
                                modifier = Modifier
                                    .offset(y = top)
                                    .height(cardHeight)
                                    .padding(horizontal = 2.dp),
                            )
                        }
                    }
                }
            }

            // 手势层：整个网格一块画布，按坐标换算成「周几 + 第几节」
            if (draft != null) {
                val density = LocalDensity.current
                val leftPx = with(density) { LeftColumnWidth.toPx() }
                val rowPx = with(density) { rowHeight.toPx() }
                // 课程槽位会随着每次拖动更新，不能用这个草稿对象重启手势协程。
                val latestSlots by rememberUpdatedState(draft.slots)
                val latestGestureHandler by rememberUpdatedState(draft.onGesture)
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(shownDays, rowPx, leftPx, maxPeriod) {
                            fun hit(pos: Offset): Pair<Int, Int>? {
                                val x = pos.x - leftPx
                                if (x < 0f) return null
                                val colW = size.width - leftPx
                                if (colW <= 0f) return null
                                val day = (x / (colW / shownDays.count())).toInt() + 1
                                val period = (pos.y / rowPx).toInt() + 1
                                return day.coerceIn(shownDays.first, shownDays.last) to
                                    period.coerceIn(1, maxPeriod)
                            }

                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val at = hit(down.position) ?: return@awaitEachGesture
                                val slots = latestSlots
                                val onGesture = latestGestureHandler
                                // 命中的是不是已有草稿块？靠几何判断，不额外铺热区
                                val y = down.position.y
                                val draftHit = slots.indexOfFirst { s ->
                                    s.day == at.first &&
                                        y >= ((s.start - 1) * rowPx) && y < (s.end * rowPx)
                                }
                                val mode = when {
                                    draftHit < 0 -> ArrangeDragMode.NEW
                                    y - (slots[draftHit].start - 1) * rowPx < rowPx * 0.45f ->
                                        ArrangeDragMode.TOP
                                    (slots[draftHit].end * rowPx) - y < rowPx * 0.45f ->
                                        ArrangeDragMode.BOTTOM
                                    else -> ArrangeDragMode.MOVE
                                }
                                onGesture(
                                    GridGesture.Down(
                                        at.first,
                                        at.second,
                                        draftHit.takeIf { it >= 0 },
                                        mode,
                                    )
                                )
                                var moved = false
                                drag(down.id) { change ->
                                    change.consume()
                                    hit(change.position)?.let {
                                        moved = true
                                        onGesture(GridGesture.Drag(it.first, it.second))
                                    }
                                }
                                if (!moved) {
                                    // 只是点了一下空白格：按一下的范围当两节连堂
                                    onGesture(
                                        GridGesture.Drag(at.first, (at.second + 1).coerceAtMost(maxPeriod))
                                    )
                                }
                                onGesture(GridGesture.Up)
                            }
                        }
                )
            }
        }
    }
}

/** 排课草稿卡：半透明底 + 虚线感描边，与真课程明显区分；撞课转红 */
@Composable
private fun GhostCard(
    title: String,
    place: String,
    day: Int,
    start: Int,
    end: Int,
    conflict: Boolean,
    active: Boolean,
    narrow: Boolean,
    modifier: Modifier = Modifier,
    rowHeight: androidx.compose.ui.unit.Dp = RowHeight,
) {
    val base = if (conflict) Color(0xFFFFE4E6) else BrandGreen
    val ink = if (conflict) Color(0xFFBE123C) else BrandGreen
    Column(
        modifier
            .fillMaxWidth()
            .alpha(if (active) 0.96f else 0.80f)
            .clip(RoundedCornerShape(5.dp))
            .background(base.copy(alpha = if (conflict) 0.92f else 0.14f))
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = ink.copy(alpha = if (active) 0.95f else 0.45f),
                shape = RoundedCornerShape(5.dp),
            )
            .padding(horizontal = 2.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (conflict) "⚠ 撞课" else title,
            fontSize = if (narrow) 9.sp else 10.5.sp,
            lineHeight = if (narrow) 11.sp else 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            "周${DAY_CHARS[(day - 1).coerceIn(0, 6)]} $start-${end}节",
            fontSize = 8.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink.copy(alpha = 0.85f),
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        if (place.isNotBlank()) {
            Text(
                place,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                color = ink.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.55f))
                    .padding(horizontal = 2.dp, vertical = 1.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 被临时调课/临时课标记色：蓝色系，与原始课的马卡龙色明显区分 */
private val AdjustedEdge
    get() = if (IsDark) Color(0xFF8FB8FF) else Color(0xFF2E6FD8)

/** 课程名称和教室保留在色块上，教师等信息从详情进入。 */
@Composable
private fun CourseCard(
    course: CourseBlock,
    narrow: Boolean,
    paletteMap: Map<String, CoursePalette>,
    nameOverrides: Map<String, String> = emptyMap(),
    iconKey: String? = null,
    exam: CampusTodo? = null,
    onExamClick: (CampusTodo) -> Unit = {},
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val pal = paletteMap[course.name] ?: paletteFor(course.name)
    val shape = RoundedCornerShape(8.dp)
    // 临时调课生成的卡：Move 写「临时调课（第X周）」，AddExtra 写「临时课（第X周）」
    val adjusted = course.weeksText.startsWith("临时")
    // 图标只在 2 节以上的卡显示：单节卡太矮，塞不下课名+教室
    val showIcon = iconKey != null && (course.endPeriod - course.startPeriod + 1) >= 2
    Column(
        modifier
            .shadow(elevation = 1.dp, shape = shape, clip = false)
            .fillMaxWidth()
            .clip(shape)
            .background(pal.container)
            .then(
                if (adjusted) Modifier.border(1.dp, AdjustedEdge.copy(alpha = 0.7f), shape)
                else Modifier
            )
            .drawBehind {
                drawRect(
                    if (adjusted) AdjustedEdge else pal.dot,
                    size = size.copy(width = 3.dp.toPx()),
                )
            }
            .clickable(onClick = onClick)
            .padding(start = 7.dp, end = 4.dp, top = 5.dp, bottom = 3.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                nameOverrides[course.name] ?: course.name,
                modifier = Modifier.weight(1f),
                fontSize = if (narrow) 10.sp else 11.sp,
                lineHeight = if (narrow) 11.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                color = pal.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // 考试角标占据标题行右侧独立位置，不叠在课程名上
            if (exam != null) {
                Spacer(Modifier.width(2.dp))
                ExamBadge(compact = true, onClick = { onExamClick(exam) })
            }
        }
        if (course.place.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(course.place, color = pal.body, fontSize = 8.sp, lineHeight = 10.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // 课程专属图标：沉底展示，与文字同色系，突出课程身份
        if (showIcon) {
            Spacer(Modifier.weight(1f))
            Icon(
                CourseIcons.byKey(iconKey) ?: Icons.Outlined.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = pal.title.copy(alpha = 0.55f),
            )
        }
    }
}

/** 课表中的考试角标：只在课程卡标题行尾标一个「考」，保证课程信息始终完整可见。 */
@Composable
private fun ExamBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = Color(0xFFE11D48)
    Box(
        modifier
            .shadow(elevation = if (compact) 0.dp else 1.5.dp, shape = RoundedCornerShape(6.dp), clip = false)
            .clip(RoundedCornerShape(6.dp))
            .background(accent)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 3.dp else 5.dp,
                vertical = if (compact) 0.dp else 1.5.dp,
            ),
    ) {
        Text(
            "考",
            color = Color.White,
            fontSize = if (compact) 8.sp else 9.sp,
            lineHeight = if (compact) 9.sp else 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
