package com.fengkao.timetable.ui.todo

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipboardManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.data.todo.ExtractedNoticeDraft
import com.fengkao.timetable.data.todo.GroupNoticeExtractor
import com.fengkao.timetable.data.todo.TodoCategory
import com.fengkao.timetable.notify.NoteReminders
import com.fengkao.timetable.ui.theme.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

private enum class Reminder { Off, AtTime, AdvanceHours, AdvanceDays, Daily, Existing }
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

internal fun todoAccentColor(category: TodoCategory): Color = when (category) {
    TodoCategory.EXAM -> Color(0xFFE11D48)
    TodoCategory.ACTIVITY -> Color(0xFFD97706)
    TodoCategory.TODO -> BrandGreen
}

@OptIn(ExperimentalLayoutApi::class)
/** 备考提醒可选的课表课程：带上星期与节次，选中后即可把考试时间对齐到该课的上课时段。 */
data class ExamCourseOption(
    val name: String,
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CampusTodoEditorSheet(
    existing: CampusTodo?,
    initialCategory: TodoCategory,
    prefillDraft: ExtractedNoticeDraft?,
    termStart: LocalDate? = null,
    currentWeek: Int = 1,
    termWeeks: Int = 18,
    knownCourses: List<String> = emptyList(),
    knownCourseOptions: List<ExamCourseOption> = emptyList(),
    periodTimes: List<com.fengkao.timetable.data.model.PeriodTime> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (CampusTodo) -> Unit,
) {
    val context = LocalContext.current
    val originalCategory = existing?.category ?: prefillDraft?.category ?: initialCategory
    val isExam = originalCategory == TodoCategory.EXAM
    val parsedStart = (existing?.deadlineMillis ?: prefillDraft?.deadlineMillis)
        ?.let { Instant.ofEpochMilli(it).atZone(CampusZone) }
    val parsedEnd = existing?.effectiveEndMillis
        ?.let { Instant.ofEpochMilli(it).atZone(CampusZone) }

    var title by rememberSaveable {
        mutableStateOf(
            existing?.title
                ?: prefillDraft?.courseName?.takeIf { isExam && it.isNotBlank() }
                ?: prefillDraft?.title.orEmpty()
        )
    }
    var location by rememberSaveable { mutableStateOf(existing?.location ?: prefillDraft?.location.orEmpty()) }
    var detail by rememberSaveable { mutableStateOf(existing?.detail ?: prefillDraft?.detail.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(originalCategory) }

    var useWeekPicker by rememberSaveable {
        mutableStateOf(isExam && termStart != null && (existing?.examWeek != null || prefillDraft?.examWeek != null))
    }
    var pickedWeek by rememberSaveable {
        mutableIntStateOf(
            existing?.examWeek
                ?: prefillDraft?.examWeek
                ?: currentWeek.coerceIn(1, termWeeks.coerceAtLeast(1))
        )
    }
    var pickedDow by rememberSaveable {
        mutableIntStateOf(existing?.examDayOfWeek ?: prefillDraft?.examDayOfWeek ?: 6)
    }

    var dateEpoch by rememberSaveable {
        mutableStateOf(parsedStart?.toLocalDate()?.toEpochDay()?.takeUnless { prefillDraft?.needsDateConfirmation == true })
    }
    val date = if (isExam && useWeekPicker && termStart != null) {
        CampusTodo.dateForTeachingWeek(termStart, pickedWeek, pickedDow)
    } else {
        dateEpoch?.let(LocalDate::ofEpochDay)
    }

    var startClockMinute by rememberSaveable {
        mutableStateOf(
            parsedStart?.let { it.hour * 60 + it.minute }?.takeUnless { prefillDraft?.needsTimeConfirmation == true }
                ?: if (isExam && existing == null && prefillDraft == null) 9 * 60 else null
        )
    }
    var endClockMinute by rememberSaveable {
        mutableStateOf(
            parsedEnd?.let { it.hour * 60 + it.minute }
                ?: if (isExam) ((startClockMinute ?: (9 * 60)) + 120).coerceAtMost(23 * 60 + 59) else null
        )
    }

    val previousLead = existing?.remindLeadMinutes
        ?: prefillDraft?.suggestedLeadMinutes?.takeIf { prefillDraft.deadlineMillis != null }
        ?: if (isExam) 3 * 1440 else -1

    var mode by rememberSaveable {
        mutableStateOf(
            when {
                existing?.dailyReminderMinute != null -> Reminder.Daily
                previousLead < 0 -> Reminder.Off
                previousLead == 0 -> Reminder.AtTime
                previousLead % 1440 == 0 -> Reminder.AdvanceDays
                previousLead % 60 == 0 -> Reminder.AdvanceHours
                previousLead > 0 -> Reminder.Existing
                else -> Reminder.Off
            }
        )
    }
    var days by rememberSaveable {
        mutableStateOf(if (previousLead >= 1440 && previousLead % 1440 == 0) (previousLead / 1440).toString() else "3")
    }
    var hours by rememberSaveable {
        mutableStateOf(if (previousLead in 60..1439 && previousLead % 60 == 0) (previousLead / 60).toString() else "2")
    }
    var dailyMinute by rememberSaveable { mutableIntStateOf(existing?.dailyReminderMinute ?: (20 * 60)) }
    var issue by rememberSaveable { mutableStateOf("") }
    var dateCleared by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val deadline = date?.let { day -> startClockMinute?.let { CampusTodo.millisOf(day, it / 60, it % 60) } }
    val endMillis = if (isExam && date != null && endClockMinute != null) {
        CampusTodo.millisOf(date, endClockMinute!! / 60, endClockMinute!! % 60)
    } else null

    fun save() {
        val dayCount = days.toIntOrNull()?.takeIf { it in 1..365 }
        val hourCount = hours.toIntOrNull()?.takeIf { it in 1..168 }
        val now = System.currentTimeMillis()
        val draftRequiresDate = prefillDraft?.deadlineMillis != null && !dateCleared
        issue = when {
            title.isBlank() -> if (isExam) "请输入考试科目" else "请输入待办名称"
            date == null && (isExam || draftRequiresDate || mode != Reminder.Off) -> "请选择日期"
            date != null && deadline == null -> if (isExam) "请选择考试开始时间" else "请选择时间"
            isExam && (endClockMinute == null || startClockMinute == null || endClockMinute!! <= startClockMinute!!) ->
                "考试结束时间需要晚于开始时间"
            mode == Reminder.AdvanceDays && dayCount == null -> "请输入 1 到 365 天"
            mode == Reminder.AdvanceHours && hourCount == null -> "请输入 1 到 168 小时"
            else -> ""
        }
        if (issue.isNotEmpty()) return
        val lead = when (mode) {
            Reminder.AdvanceDays -> checkNotNull(dayCount) * 1440
            Reminder.AdvanceHours -> checkNotNull(hourCount) * 60
            Reminder.AtTime -> 0
            Reminder.Existing -> previousLead
            else -> -1
        }
        val oneShot = CampusTodo.computeRemindAt(deadline, lead)
        val recurrence = dailyMinute.takeIf { mode == Reminder.Daily }
        val sameReminder = existing != null && existing.deadlineMillis == deadline &&
            existing.remindAtMillis == oneShot && existing.dailyReminderMinute == recurrence

        val resolvedWeek = if (isExam && date != null && termStart != null) {
            TermCalculator.weekOf(termStart, date).takeIf { it in 1..maxOf(30, termWeeks) }
        } else null
        val resolvedDow = if (isExam && date != null && resolvedWeek != null) {
            date.dayOfWeek.value
        } else null

        val saved = (existing ?: CampusTodo(id = UUID.randomUUID().toString(), title = "", createdAt = now)).copy(
            title = title.trim(),
            detail = detail.trim(),
            category = category,
            courseName = if (isExam) title.trim() else existing?.courseName ?: prefillDraft?.courseName.orEmpty(),
            location = location.trim(),
            deadlineMillis = deadline,
            endTimeMillis = if (isExam) endMillis else null,
            remindLeadMinutes = lead,
            remindAtMillis = oneShot,
            dailyReminderMinute = recurrence,
            remindedAt = if (sameReminder) existing?.remindedAt ?: 0L else 0L,
            examWeek = resolvedWeek,
            examDayOfWeek = resolvedDow,
            updatedAt = now,
        )
        if (!sameReminder && mode != Reminder.Off && !saved.done && saved.nextReminderAfter(now) == null) {
            issue = "这个提醒时间已过，请调整提醒设置（或选「不提醒」仅放入课表/日程）"
            return
        }
        if (mode != Reminder.Off && !NoteReminders.canNotify(context) && Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onSave(saved)
    }

    val editorTitle = if (isExam) {
        if (existing == null) "添加备考提醒" else "编辑备考提醒"
    } else {
        if (existing == null) "添加待办" else "编辑待办"
    }
    TodoSheet(editorTitle, onDismiss) {
        if (isExam) {
            Text(
                "保存后会自动按日期和时间段显示在「课程」课表对应周，以及「日程」中。",
                color = BrandGreen,
                fontSize = 12.5.sp,
            )
        }
        if (prefillDraft != null) {
            if (prefillDraft.matchedTimePhrase.isNotBlank()) {
                Text("通知里的时间：" + prefillDraft.matchedTimePhrase, color = InkGray, fontSize = 13.sp)
            }
            if (prefillDraft.needsDateConfirmation || prefillDraft.needsTimeConfirmation) {
                Text("时间未写清楚，请核对日期和时间。", color = InkGray, fontSize = 13.sp)
            }
        }
        if (!isExam) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TodoCategory.TODO, TodoCategory.ACTIVITY).forEach { option ->
                    FilterChip(category == option, { category = option }, label = { Text(option.label) })
                }
            }
        }

        OutlinedTextField(
            title,
            { title = it.take(100); issue = "" },
            Modifier.fillMaxWidth(),
            label = { Text(if (isExam) "考试科目" else "待办名称") },
            singleLine = true,
        )

        if (isExam && knownCourses.isNotEmpty()) {
            val courseNames = remember(knownCourses) { knownCourses.distinct().sorted() }
            var courseMenuExpanded by remember { mutableStateOf(false) }
            Text("从课表选科目（选中后自动关联该课程）", color = InkGray, fontSize = 11.5.sp)
            ExposedDropdownMenuBox(
                expanded = courseMenuExpanded,
                onExpandedChange = { courseMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = title.takeIf { it in courseNames }.orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    label = { Text("课表科目") },
                    placeholder = { Text("点此展开选择") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = courseMenuExpanded) },
                    singleLine = true,
                )
                ExposedDropdownMenu(
                    expanded = courseMenuExpanded,
                    onDismissRequest = { courseMenuExpanded = false },
                    modifier = Modifier.heightIn(max = 320.dp),
                ) {
                    courseNames.forEach { course ->
                        DropdownMenuItem(
                            text = { Text(course, fontSize = 13.sp) },
                            onClick = {
                                courseMenuExpanded = false
                                title = course
                                issue = ""
                                val option = knownCourseOptions.firstOrNull { it.name == course }
                                if (option != null) {
                                    if (termStart != null) {
                                        useWeekPicker = true
                                        pickedDow = option.dayOfWeek.coerceIn(1, 7)
                                    }
                                    periodTimes.getOrNull(option.startPeriod - 1)?.let {
                                        startClockMinute = it.startHour * 60 + it.startMinute
                                    }
                                    periodTimes.getOrNull(option.endPeriod - 1)?.let {
                                        endClockMinute = it.endHour * 60 + it.endMinute
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            location,
            { location = it.take(120) },
            Modifier.fillMaxWidth(),
            label = { Text(if (isExam) "考试地点（如：电教 201）" else "地点 / 提交方式（选填）") },
            singleLine = true,
        )
        OutlinedTextField(
            detail,
            { detail = it.take(1_500) },
            Modifier.fillMaxWidth(),
            label = { Text(if (isExam) "考试范围 / 座位号等备注（选填）" else "详细内容 / 备注（选填）") },
            maxLines = 3,
        )

        Text(if (isExam) "考试日期与起止时间（几点到几点）" else "截止时间（选填）", color = InkDark, fontWeight = FontWeight.SemiBold)

        if (isExam && termStart != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !useWeekPicker,
                    onClick = {
                        if (date != null) dateEpoch = date.toEpochDay()
                        useWeekPicker = false
                    },
                    label = { Text("按日历选日期") },
                )
                FilterChip(
                    selected = useWeekPicker,
                    onClick = { useWeekPicker = true; issue = "" },
                    label = { Text("按教学周选日") },
                )
            }
            if (useWeekPicker) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("第 $pickedWeek 周", color = InkDark, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { pickedWeek = (pickedWeek - 1).coerceAtLeast(1) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        ) { Text("-1周") }
                        OutlinedButton(
                            onClick = { pickedWeek = (pickedWeek + 1).coerceAtMost(maxOf(22, termWeeks)) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        ) { Text("+1周") }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..7).forEach { dow ->
                        FilterChip(
                            selected = pickedDow == dow,
                            onClick = { pickedDow = dow; issue = "" },
                            label = { Text(CampusTodo.weekdayShort(dow), fontSize = 12.sp) },
                        )
                    }
                }
                if (date != null) {
                    Text(
                        "对应日期：${date.format(DateTimeFormatter.ofPattern("yyyy年M月d日"))}（第${pickedWeek}周${CampusTodo.weekdayShort(pickedDow)}）",
                        color = BrandGreen,
                        fontSize = 12.5.sp,
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (!(isExam && useWeekPicker && termStart != null)) {
                OutlinedButton(onClick = {
                    val initial = date ?: parsedStart?.toLocalDate() ?: LocalDate.now(CampusZone)
                    DatePickerDialog(context, { _, y, m, d ->
                        dateEpoch = LocalDate.of(y, m + 1, d).toEpochDay()
                        if (startClockMinute == null) {
                            startClockMinute = if (isExam) 9 * 60 else 18 * 60
                            if (isExam && endClockMinute == null) endClockMinute = 11 * 60
                        }
                        dateCleared = false
                        issue = ""
                    }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                }) { Text(date?.format(DateTimeFormatter.ofPattern("yyyy年M月d日")) ?: "选日期") }
            }

            OutlinedButton(onClick = {
                val initial = startClockMinute ?: if (isExam) 9 * 60 else 18 * 60
                TimePickerDialog(context, { _, h, m ->
                    val newStart = h * 60 + m
                    val oldStart = startClockMinute
                    startClockMinute = newStart
                    if (isExam) {
                        val curEnd = endClockMinute
                        if (curEnd == null || curEnd <= newStart || (oldStart != null && curEnd - oldStart == 120)) {
                            endClockMinute = (newStart + 120).coerceAtMost(23 * 60 + 59)
                        }
                    }
                    if (dateEpoch == null && !useWeekPicker) {
                        dateEpoch = LocalDate.now(CampusZone).toEpochDay()
                    }
                    issue = ""
                }, initial / 60, initial % 60, true).show()
            }) {
                Text(
                    startClockMinute?.let { (if (isExam) "开始 " else "") + clockText(it) }
                        ?: if (isExam) "开始时间" else "选时间"
                )
            }

            if (isExam) {
                OutlinedButton(onClick = {
                    val initial = endClockMinute ?: ((startClockMinute ?: (9 * 60)) + 120).coerceAtMost(23 * 60 + 59)
                    TimePickerDialog(context, { _, h, m ->
                        endClockMinute = h * 60 + m
                        issue = ""
                    }, initial / 60, initial % 60, true).show()
                }) {
                    Text(endClockMinute?.let { "结束 " + clockText(it) } ?: "结束时间")
                }
            } else if (date != null || (prefillDraft?.deadlineMillis != null && !dateCleared)) {
                TextButton(onClick = {
                    dateEpoch = null
                    startClockMinute = null
                    mode = Reminder.Off
                    issue = ""
                    dateCleared = true
                }) { Text("清除时间") }
            }
        }

        // 起止时间一眼可见，并给出常用时长一键定结束时间（比反复开两个时间对话框快）
        val startMin = startClockMinute
        val endMin = endClockMinute
        if (isExam && startMin != null && endMin != null) {
            val span = endMin - startMin
            Text(
                "开始 ${clockText(startMin)} – 结束 ${clockText(endMin)}" +
                    if (span > 0) "（${span / 60} 小时${if (span % 60 != 0) " ${span % 60} 分" else ""}）" else "",
                color = BrandGreen,
                fontSize = 12.5.sp,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(60, 90, 120, 150).forEach { minutes ->
                    FilterChip(
                        selected = span == minutes,
                        onClick = {
                            endClockMinute = (startMin + minutes).coerceAtMost(23 * 60 + 59)
                            issue = ""
                        },
                        label = { Text("$minutes 分钟", fontSize = 12.sp) },
                    )
                }
            }
        }

        if (date != null || isExam) {
            Text("提醒方式", color = InkDark, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val choices = buildList {
                    add(Reminder.Off to "不提醒")
                    add(Reminder.AdvanceHours to "提前几小时")
                    add(Reminder.AdvanceDays to "提前几天")
                    add(Reminder.Daily to "每天提醒")
                    add(Reminder.AtTime to if (isExam) "开考时" else "到点提醒")
                }
                choices.forEach { (value, label) ->
                    FilterChip(mode == value, { mode = value; issue = "" }, label = { Text(label) })
                }
            }
            when (mode) {
                Reminder.AdvanceHours -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("1", "2", "4", "6", "12").forEach { preset ->
                            FilterChip(
                                selected = hours == preset,
                                onClick = { hours = preset; issue = "" },
                                label = { Text("提前${preset}小时", fontSize = 12.sp) },
                            )
                        }
                    }
                    OutlinedTextField(
                        hours,
                        { hours = it.filter(Char::isDigit).take(3); issue = "" },
                        Modifier.fillMaxWidth(),
                        label = { Text("距离开始/截止前几小时提醒") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    val validHours = hours.toIntOrNull()?.takeIf { it in 1..168 }
                    if (deadline != null && validHours != null) {
                        val at = Instant.ofEpochMilli(deadline - validHours * 3_600_000L).atZone(CampusZone)
                        Text("提醒时间：" + at.format(DateTimeFormatter.ofPattern("M月d日 HH:mm")), color = InkGray, fontSize = 13.sp)
                    }
                }
                Reminder.AdvanceDays -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("1", "3", "7", "14").forEach { preset ->
                            FilterChip(
                                selected = days == preset,
                                onClick = { days = preset; issue = "" },
                                label = { Text("提前${preset}天", fontSize = 12.sp) },
                            )
                        }
                    }
                    OutlinedTextField(
                        days,
                        { days = it.filter(Char::isDigit).take(3); issue = "" },
                        Modifier.fillMaxWidth(),
                        label = { Text("提前天数") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    val validDays = days.toIntOrNull()?.takeIf { it in 1..365 }
                    if (deadline != null && validDays != null) {
                        val at = Instant.ofEpochMilli(deadline - validDays * 86_400_000L).atZone(CampusZone)
                        Text("提醒时间：" + at.format(DateTimeFormatter.ofPattern("M月d日 HH:mm")), color = InkGray, fontSize = 13.sp)
                    }
                }
                Reminder.Daily -> OutlinedButton(onClick = {
                    TimePickerDialog(context, { _, h, m -> dailyMinute = h * 60 + m; issue = "" },
                        dailyMinute / 60, dailyMinute % 60, true).show()
                }) {
                    Text("每天 " + clockText(dailyMinute) + if (isExam) " 提醒，直到开考" else " 提醒，直到截止")
                }
                Reminder.Existing -> Text(CampusTodo.leadLabel(previousLead) + "提醒", color = InkGray)
                Reminder.AtTime -> Text(if (isExam) "将在考试开始时刻提醒" else "将在截止时刻准时提醒", color = InkGray, fontSize = 13.sp)
                Reminder.Off -> Unit
            }
        }
        if (issue.isNotBlank()) Text(issue, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        Button(onClick = ::save, modifier = Modifier.fillMaxWidth()) { Text("保存") }
    }
}

/**
 * 点击日程或课表中的「待办 / 备考提醒」弹出的详情抽屉：可查看完整时间地点、提醒策略与备注，并支持一键操作。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CampusTodoDetailSheet(
    todo: CampusTodo,
    nowMillis: Long,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit,
    onViewInTimetable: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
) {
    val isExam = todo.category == TodoCategory.EXAM
    val accent = todoAccentColor(todo.category)
    var confirmDelete by remember { mutableStateOf(false) }

    TodoSheet(if (isExam) "考试详情" else "待办详情", onDismiss) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                todo.category.label,
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            val countdown = todo.countdownText(nowMillis)
            if (countdown.isNotBlank()) {
                Text(
                    countdown,
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Text(todo.title, color = InkDark, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(GlassSurfaceColor)
                .border(1.dp, GlassEdge, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DetailInfoRow(
                icon = Icons.Outlined.Schedule,
                label = if (isExam) "考试时间" else "截止时间",
                value = if (todo.deadlineMillis != null) todo.formattedDeadline() else "未设置截止时间",
            )
            if (todo.location.isNotBlank()) {
                DetailInfoRow(
                    icon = Icons.Outlined.Place,
                    label = if (isExam) "考试地点" else "地点 / 方式",
                    value = todo.location,
                )
            }
            DetailInfoRow(
                icon = Icons.Outlined.NotificationsActive,
                label = "提醒设置",
                value = todo.reminderSummary(),
            )
            if (todo.detail.isNotBlank()) {
                HorizontalDivider(color = GlassEdge)
                Text("具体内容与备注", color = InkGray, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(todo.detail, color = InkDark, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }

        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isExam && onViewInTimetable != null && todo.deadlineMillis != null) {
                FilledTonalButton(onClick = onViewInTimetable) {
                    Icon(Icons.Outlined.CalendarMonth, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("在课表中查看")
                }
            }
            if (!isExam && !todo.done && onFocus != null) {
                FilledTonalButton(onClick = onFocus) {
                    Icon(Icons.Outlined.Timer, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("开始专注")
                }
            }
            OutlinedButton(onClick = onToggleDone) {
                Text(
                    if (todo.done) "标为未完成"
                    else if (isExam) "标记已考完"
                    else "标记已完成"
                )
            }
            OutlinedButton(onClick = onEdit) {
                Text("编辑")
            }
            TextButton(onClick = { confirmDelete = true }) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (isExam) "删除这场考试？" else "删除这条待办？") },
            text = { Text(todo.title) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun DetailInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = BrandGreen, modifier = Modifier.size(18.dp))
        Text("$label：", color = InkGray, fontSize = 13.sp)
        Text(value, color = InkDark, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    }
}

private fun clockText(minutes: Int): String = LocalTime.of(minutes / 60, minutes % 60).format(clockFormat)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodoLibrarySheet(
    examsOnly: Boolean,
    todos: List<CampusTodo>,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onSelect: (CampusTodo) -> Unit,
    onEdit: (CampusTodo) -> Unit,
    onToggle: (CampusTodo) -> Unit,
    onDelete: (CampusTodo) -> Unit,
    onFocus: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val now = System.currentTimeMillis()
    val items = todos.filter { (it.category == TodoCategory.EXAM) == examsOnly }
        .sortedWith(CampusTodo.sortComparator(now))
    TodoSheet(
        title = if (examsOnly) "全部备考提醒" else "全部待办",
        dismiss = onDismiss,
        bottomBar = {
            Button(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            ) { Text(if (examsOnly) "添加备考提醒" else "添加待办") }
        },
    ) {
        if (items.isEmpty()) Text(if (examsOnly) "还没有添加考试" else "还没有添加待办", color = InkGray)
        items.forEach { todo ->
            key(todo.id) {
                val maxOffsetPx = with(LocalDensity.current) { 90.dp.toPx() }
                var offsetX by remember { mutableFloatStateOf(0f) }
                Box(Modifier.fillMaxWidth()) {
                    // 左滑露出的操作区（约 1/4 行宽），点击才真正删除
                    // 仅在左滑时绘制删除层，避免未滑动时透出红色影响观感
                    if (offsetX < 0f) {
                        Row(
                            Modifier.matchParentSize(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .width(90.dp)
                                    .background(Color(0xFFE5484D))
                                    .clickable {
                                        offsetX = 0f
                                        onDelete(todo)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("删除", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .offset { IntOffset(offsetX.roundToInt(), 0) }
                            .draggable(
                                orientation = Orientation.Horizontal,
                                state = rememberDraggableState { delta ->
                                    offsetX = (offsetX + delta).coerceIn(-maxOffsetPx, 0f)
                                },
                                onDragStopped = {
                                    offsetX = if (offsetX < -maxOffsetPx * 0.4f) -maxOffsetPx else 0f
                                },
                            )
                            .background(SheetColor)
                            .clickable {
                                if (offsetX < 0f) offsetX = 0f else onEdit(todo)
                            },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(todo.done, onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggle(todo)
                            })
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(todo.title, color = InkDark, fontWeight = FontWeight.Normal, fontSize = 15.sp)
                                val detail = listOf(
                                    todo.deadlineMillis?.let { todo.formattedDeadline() }.orEmpty(),
                                    todo.location,
                                    todo.reminderSummary().takeIf { it != "不提醒" }.orEmpty(),
                                    if (todo.done) "已完成" else "",
                                ).filter(String::isNotBlank).joinToString(" · ")
                                if (detail.isNotBlank()) Text(detail, color = InkGray, fontSize = 12.5.sp)
                            }
                            if (!examsOnly && !todo.done) {
                                TextButton(onClick = { onFocus(todo.title) }) { Text("专注", fontSize = 12.sp) }
                            }
                        }
                        HorizontalDivider(color = GlassEdge)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodoSheet(
    title: String,
    dismiss: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    // 系统返回键关闭当前二级页面（详情 / 列表 / 编辑）
    BackHandler(onBack = dismiss)
    // 独立二级页面：全屏覆盖，自然遮住底部导航栏
    Surface(Modifier.fillMaxSize(), color = CardWhite) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = dismiss) { Icon(Icons.Outlined.ArrowBack, contentDescription = "返回") }
                Text(title, color = InkDark, fontSize = 20.sp, fontWeight = FontWeight.Normal)
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { content() }
            bottomBar()
        }
    }
}
