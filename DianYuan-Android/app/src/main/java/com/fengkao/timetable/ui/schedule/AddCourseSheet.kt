package com.fengkao.timetable.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.CustomCourse
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.InkMid
import com.fengkao.timetable.ui.theme.IsDark
import com.fengkao.timetable.ui.theme.SheetColor

private val DayLabels = listOf("一", "二", "三", "四", "五", "六", "日")

private val ChipBg get() = if (IsDark) Color(0xFF3A3A42) else Color(0xFFEFF0F3)
private val ChipText get() = if (IsDark) Color(0xFFE6E6ED) else Color(0xFF3C3C43)

/** 打开「添加课程」表单的请求；编辑自排课程时带出原时段。 */
internal data class AddCourseRequest(
    val day: Int? = null,
    val period: Int? = null,
    val editing: List<CustomCourse> = emptyList(),
)

private data class CourseSlot(val day: Int, val start: Int, val end: Int)

private enum class WeekMode(val label: String) {
    ALL("全部周"), ODD("单周"), EVEN("双周"), CUSTOM("自定义"), ONCE("单次")
}

/**
 * 添加/编辑课程表单：顶部信息区可滚动，「取消 / 保存」固定在底部始终可见。
 * 课程名称用下拉选择已有课程（教务 + 自排），也支持直接输入新名称；
 * 节次用两个紧凑下拉选择；周次支持「单次」用于补课等只上一次的安排。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddCourseSheet(
    request: AddCourseRequest,
    courses: List<CourseBlock>,
    termWeeks: Int,
    currentWeek: Int = 1,
    periodTimes: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (List<CustomCourse>) -> Unit,
) {
    val maxPeriod = maxOf(periodTimes.size, 12)
    val editing = request.editing
    val first = editing.firstOrNull()
    val initialSlots = remember(request) {
        if (editing.isNotEmpty()) {
            editing.sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod }))
                .map { CourseSlot(it.dayOfWeek, it.startPeriod, it.endPeriod) }
        } else {
            val day = request.day ?: java.time.LocalDate.now().dayOfWeek.value
            val p = request.period ?: 1
            val end = if (request.period != null) (p + 1).coerceAtMost(maxPeriod) else 2.coerceAtMost(maxPeriod)
            listOf(CourseSlot(day, p, end))
        }
    }
    var name by remember(request) { mutableStateOf(first?.name.orEmpty()) }
    var place by remember(request) { mutableStateOf(first?.place.orEmpty()) }
    var teacher by remember(request) { mutableStateOf(first?.teacher.orEmpty()) }
    var slots by remember(request) { mutableStateOf(initialSlots) }
    var activeIndex by remember(request) { mutableStateOf(0) }
    var nameMenuOpen by remember(request) { mutableStateOf(false) }
    var startMenuOpen by remember(request) { mutableStateOf(false) }
    var endMenuOpen by remember(request) { mutableStateOf(false) }
    var weekMode by remember(request) {
        mutableStateOf(
            when {
                first == null -> WeekMode.ALL
                first.oddOnly -> WeekMode.ODD
                first.evenOnly -> WeekMode.EVEN
                first.startWeek == first.endWeek -> WeekMode.ONCE
                first.startWeek == 1 && first.endWeek == termWeeks -> WeekMode.ALL
                else -> WeekMode.CUSTOM
            }
        )
    }
    var startWeek by remember(request) { mutableStateOf(first?.startWeek ?: 1) }
    var endWeek by remember(request) { mutableStateOf((first?.endWeek ?: termWeeks).coerceAtLeast(1)) }
    var weekAnchor by remember(request) { mutableStateOf<Int?>(null) }

    val active = slots.getOrElse(activeIndex) { CourseSlot(1, 1, 2) }
    fun updateActive(transform: (CourseSlot) -> CourseSlot) {
        slots = slots.toMutableList().also { list ->
            val i = activeIndex.coerceIn(0, list.lastIndex)
            list[i] = transform(list[i])
        }
    }

    // 课程名称下拉：已有课程（教务 + 自排）去重，输入时按包含过滤
    val allNames = remember(courses) { courses.map { it.name }.filter { it.isNotBlank() }.distinct() }
    val nameOptions = remember(allNames, name) {
        val q = name.trim()
        if (q.isEmpty()) allNames.take(12)
        else allNames.filter { it != q && it.contains(q, true) }.take(12)
    }
    fun applyCourse(nameValue: String) {
        name = nameValue
        val hit = courses.firstOrNull { it.name == nameValue }
        if (hit != null) {
            place = hit.place
            teacher = hit.teacher
        }
    }

    val weekSet: Set<Int> = remember(weekMode, startWeek, endWeek, termWeeks, currentWeek) {
        when (weekMode) {
            WeekMode.ALL -> (1..termWeeks).toSet()
            WeekMode.ODD -> (1..termWeeks).filter { it % 2 == 1 }.toSet()
            WeekMode.EVEN -> (1..termWeeks).filter { it % 2 == 0 }.toSet()
            WeekMode.CUSTOM -> (minOf(startWeek, endWeek)..maxOf(startWeek, endWeek)).toSet()
            WeekMode.ONCE -> setOf(currentWeek)
        }
    }
    // 冲突检测：同周次、同星期、节次重叠（编辑时排除被编辑课程自身）
    val conflicts = remember(slots, weekSet, courses, editing, name) {
        val editedKeys = editing.map { Triple(it.name, it.dayOfWeek, it.startPeriod) }.toSet()
        slots.map { s ->
            courses.filter { c ->
                c.name != name.trim() && c.dayOfWeek == s.day &&
                    (c.weeks.isEmpty() || c.weeks.any { it in weekSet }) &&
                    !(s.end < c.startPeriod || s.start > c.endPeriod) &&
                    Triple(c.name, c.dayOfWeek, c.startPeriod) !in editedKeys
            }.map { it.name }.distinct()
        }
    }
    val conflictNames = conflicts.flatten().distinct()
    val valid = name.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            // ---- 可滚动内容区（内容过长时只滚动这里，底部按钮始终可见）----
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(if (editing.isNotEmpty()) "编辑课程" else "添加课程", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Text(
                    if (editing.isNotEmpty()) "修改后保存，将更新该课程的全部时段" else "填写课程信息，保存后立即排入课表",
                    fontSize = 12.sp, color = InkGray,
                )

                // ---- 课程名称：可编辑下拉，列出已有课程 ----
                ExposedDropdownMenuBox(
                    expanded = nameMenuOpen && nameOptions.isNotEmpty(),
                    onExpandedChange = { if (nameOptions.isNotEmpty()) nameMenuOpen = it },
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { value ->
                            name = value.take(30)
                            nameMenuOpen = true
                            val hit = courses.firstOrNull { it.name == value.trim() }
                            if (hit != null) {
                                if (place.isBlank()) place = hit.place
                                if (teacher.isBlank()) teacher = hit.teacher
                            }
                        },
                        label = { Text("课程名称 *") },
                        placeholder = { Text("选择已有课程或输入新名称", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = nameMenuOpen && nameOptions.isNotEmpty())
                        },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = nameMenuOpen && nameOptions.isNotEmpty(),
                        onDismissRequest = { nameMenuOpen = false },
                    ) {
                        nameOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option, fontSize = 14.sp, color = InkDark) },
                                onClick = {
                                    applyCourse(option)
                                    nameMenuOpen = false
                                },
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = place,
                        onValueChange = { place = it.take(24) },
                        label = { Text("教室") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = teacher,
                        onValueChange = { teacher = it.take(16) },
                        label = { Text("教师") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                }

                // ---- 时间：支持多时段 ----
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("上课时间", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkMid, modifier = Modifier.weight(1f))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(BrandGreen.copy(alpha = 0.10f))
                            .clickable {
                                if (slots.size < 4) {
                                    val cur = active
                                    val free = findFreeSlot(cur, slots, courses, weekSet, maxPeriod)
                                    slots = slots + free
                                    activeIndex = slots.lastIndex
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Icon(Icons.Filled.Add, null, tint = BrandGreen, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("添加时段", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BrandGreen)
                    }
                }
                if (slots.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        slots.forEachIndexed { index, slot ->
                            val on = index == activeIndex
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (on) BrandGreen else ChipBg)
                                    .clickable { activeIndex = index }
                                    .padding(start = 9.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                            ) {
                                Text(
                                    "周${DayLabels[(slot.day - 1).coerceIn(0, 6)]} ${slot.start}-${slot.end}节",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (on) Color.White else ChipText,
                                )
                                Box(
                                    Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (slots.size > 1) {
                                                slots = slots.filterIndexed { i, _ -> i != index }
                                                activeIndex = 0
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "删除该时段",
                                        tint = if (on) Color.White.copy(alpha = 0.85f) else InkGray,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                // 星期
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayLabels.forEachIndexed { i, label ->
                        val on = active.day == i + 1
                        Box(
                            Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) BrandGreen else ChipBg)
                                .clickable { updateActive { it.copy(day = i + 1) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else ChipText)
                        }
                    }
                }
                // 节次：两个紧凑下拉（起始节 / 结束节），省去两行横向滚动的 chip
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("节次", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkMid)
                    PeriodDropdown(
                        label = "起始",
                        selected = active.start,
                        range = 1..maxPeriod,
                        periodTimes = periodTimes,
                        expanded = startMenuOpen,
                        onExpandedChange = { startMenuOpen = it; if (it) endMenuOpen = false },
                        onSelect = { p ->
                            updateActive { it.copy(start = p, end = maxOf(p, it.end)) }
                            startMenuOpen = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PeriodDropdown(
                        label = "结束",
                        selected = active.end,
                        range = 1..maxPeriod,
                        periodTimes = periodTimes,
                        expanded = endMenuOpen,
                        onExpandedChange = { endMenuOpen = it; if (it) startMenuOpen = false },
                        onSelect = { p ->
                            updateActive { it.copy(end = p, start = minOf(p, it.start)) }
                            endMenuOpen = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                // ---- 周次：紧凑 chip，含「单次」用于补课 ----
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("上课周次", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkMid)
                    Spacer(Modifier.weight(1f))
                    Text(
                        when (weekMode) {
                            WeekMode.ALL -> "第 1-${termWeeks} 周"
                            WeekMode.ODD -> "1-${termWeeks} 周 · 单周"
                            WeekMode.EVEN -> "1-${termWeeks} 周 · 双周"
                            WeekMode.CUSTOM -> "第 ${minOf(startWeek, endWeek)}-${maxOf(startWeek, endWeek)} 周"
                            WeekMode.ONCE -> "仅第 $currentWeek 周一次"
                        },
                        fontSize = 11.5.sp, color = InkGray,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeekMode.entries.forEach { mode ->
                        val on = weekMode == mode
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) BrandGreen else ChipBg)
                                .clickable {
                                    weekMode = mode
                                    weekAnchor = null
                                    if (mode == WeekMode.ALL) { startWeek = 1; endWeek = termWeeks }
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(mode.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else ChipText)
                        }
                    }
                }
                if (weekMode == WeekMode.CUSTOM) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (w in 1..termWeeks) {
                            val on = w in minOf(startWeek, endWeek)..maxOf(startWeek, endWeek)
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (on) BrandGreen else ChipBg)
                                    .clickable {
                                        val anchor = weekAnchor
                                        if (anchor == null) {
                                            weekAnchor = w
                                            startWeek = w
                                            endWeek = w
                                        } else {
                                            startWeek = minOf(anchor, w)
                                            endWeek = maxOf(anchor, w)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("$w", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else ChipText)
                            }
                        }
                    }
                    Text("点一下选单周，再点一下选范围", fontSize = 11.sp, color = InkGray)
                }

                if (conflictNames.isNotEmpty()) {
                    Text(
                        "⚠ 与《${conflictNames.take(2).joinToString("、")}》时间重叠，仍可保存",
                        fontSize = 12.sp,
                        color = Color(0xFFC53030),
                        lineHeight = 17.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFFF5F5))
                            .border(1.dp, Color(0xFFFED7D7), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            // ---- 固定底部操作栏 ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(onClick = onDismiss) { Text("取消", color = InkMid) }
                Box(
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (valid) BrandGreen else BrandGreen.copy(alpha = 0.4f))
                        .clickable(enabled = valid) {
                            val built = slots.map { s ->
                                CustomCourse(
                                    name = name.trim(),
                                    place = place.trim(),
                                    teacher = teacher.trim(),
                                    dayOfWeek = s.day,
                                    startPeriod = s.start,
                                    endPeriod = s.end,
                                    startWeek = when (weekMode) {
                                        WeekMode.ALL, WeekMode.ODD, WeekMode.EVEN -> 1
                                        WeekMode.CUSTOM -> minOf(startWeek, endWeek)
                                        WeekMode.ONCE -> currentWeek
                                    },
                                    endWeek = when (weekMode) {
                                        WeekMode.ALL, WeekMode.ODD, WeekMode.EVEN -> termWeeks
                                        WeekMode.CUSTOM -> maxOf(startWeek, endWeek)
                                        WeekMode.ONCE -> currentWeek
                                    },
                                    oddOnly = weekMode == WeekMode.ODD,
                                    evenOnly = weekMode == WeekMode.EVEN,
                                )
                            }
                            onSave(built)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (valid) (if (editing.isNotEmpty()) "保存修改" else "保存并排入课表") else "请先填写课程名称",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

/** 节次下拉：显示「第 X 节」与对应时间，点开列出全部节次，只占一行高度。 */
@Composable
private fun PeriodDropdown(
    label: String,
    selected: Int,
    range: IntRange,
    periodTimes: List<PeriodTime>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = periodTimes.getOrNull(selected - 1)?.startText().orEmpty()
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ChipBg)
                .clickable { onExpandedChange(!expanded) }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 10.sp, color = InkGray)
                Text(
                    "第 $selected 节" + if (time.isNotBlank()) " · $time" else "",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkDark,
                    maxLines = 1,
                )
            }
            Text("▾", fontSize = 11.sp, color = InkGray)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
        ) {
            range.forEach { p ->
                val st = periodTimes.getOrNull(p - 1)?.startText().orEmpty()
                val en = periodTimes.getOrNull(p - 1)?.endText().orEmpty()
                DropdownMenuItem(
                    text = {
                        Text(
                            "第 $p 节" + if (st.isNotBlank() && en.isNotBlank()) "  $st–$en" else "",
                            fontSize = 13.sp,
                            color = if (p == selected) BrandGreen else InkDark,
                            fontWeight = if (p == selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    onClick = { onSelect(p) },
                )
            }
        }
    }
}

/** 从当前时段出发找一段最近的空闲时间（避开已有课程与其它草稿时段）。 */
private fun findFreeSlot(
    cur: CourseSlot,
    slots: List<CourseSlot>,
    courses: List<CourseBlock>,
    weeks: Set<Int>,
    maxPeriod: Int,
): CourseSlot {
    val length = (cur.end - cur.start + 1).coerceAtLeast(1)
    val days = listOf(cur.day, 1, 3, 5, 2, 4, 6, 7).map { ((it - 1) % 7) + 1 }.distinct()
    for (d in days) {
        for (s in 1..(maxPeriod - length + 1)) {
            val e = s + length - 1
            val clashCourse = courses.any { c ->
                c.dayOfWeek == d && (c.weeks.isEmpty() || c.weeks.any { it in weeks }) &&
                    !(e < c.startPeriod || s > c.endPeriod)
            }
            val clashDraft = slots.any { it.day == d && !(e < it.start || s > it.end) }
            if (!clashCourse && !clashDraft) return CourseSlot(d, s, e)
        }
    }
    return cur
}
