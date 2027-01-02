package com.fengkao.timetable.ui.todo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.data.todo.IcsCalendar
import com.fengkao.timetable.data.todo.IcsImportPlanner
import com.fengkao.timetable.data.todo.TodoCategory
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.InkMid
import com.fengkao.timetable.ui.theme.SheetColor
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** 单个事件最多展开条数、导入总量上限，防止超大日历撑爆待办列表。 */
private const val MAX_PER_EVENT = IcsImportPlanner.MAX_PER_EVENT
private const val MAX_TOTAL = IcsImportPlanner.MAX_TOTAL

/**
 * ICS 导入预览：勾选要导入的事件，重复事件按 RRULE 展开为多条日程后一次性写入。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IcsImportSheet(
    events: List<IcsCalendar.IcsEvent>,
    onDismiss: () -> Unit,
    onConfirm: (List<CampusTodo>) -> Unit,
) {
    val today = remember { LocalDate.now(CampusZone) }
    // 每行只展示该事件自身的展开数（单事件上限 60）
    val expandInfo = remember(events, today) { events.map { it.expandOccurrences(today, maxCount = MAX_PER_EVENT) } }
    var selected by remember(events) { mutableStateOf(events.indices.toSet()) }

    // 实际导入计划：达到 200 条上限即停止展开；界面计数与实际写入数量完全一致
    val plan = remember(events, selected, today) { IcsImportPlanner.plan(events, selected, today) }
    val totalToImport = plan.occurrences.size

    ModalBottomSheet(
        onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("导入日历日程", color = InkDark, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        selected = if (selected.size == events.size) emptySet() else events.indices.toSet()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        if (selected.size == events.size) "全不选" else "全选",
                        fontSize = 13.sp,
                        color = InkMid,
                    )
                }
            }
            Text(
                "解析到 ${events.size} 个事件；重复事件会按规则展开成逐条日程（半年内每事件最多 $MAX_PER_EVENT 条，单次最多导入 $MAX_TOTAL 条）",
                color = InkGray,
                fontSize = 12.sp,
            )
            if (plan.truncated) {
                Text(
                    "最多导入 $MAX_TOTAL 条，超出部分不导入",
                    color = Color(0xFFB26A00),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                events.forEachIndexed { i, ev ->
                    EventRow(
                        event = ev,
                        occurrenceCount = expandInfo[i].size,
                        checked = i in selected,
                        onToggle = {
                            selected = if (i in selected) selected - i else selected + i
                        },
                    )
                    if (i < events.lastIndex) HorizontalDivider(color = Color.Gray.copy(alpha = 0.15f))
                }
            }

            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    // 直接按已计算的导入计划生成，数量与按钮显示一致（≤ MAX_TOTAL）
                    val todos = plan.occurrences.map { occ ->
                        CampusTodo(
                            id = "ics_${UUID.randomUUID()}",
                            title = occ.event.title,
                            detail = occ.event.description,
                            category = TodoCategory.TODO,
                            location = occ.event.location,
                            deadlineMillis = occ.startMillis,
                            endTimeMillis = occ.endMillis.takeIf { it > occ.startMillis },
                            // 导入的日程默认不提醒，避免一次导入刷一堆通知；需要可逐条开启
                            remindLeadMinutes = -1,
                            remindAtMillis = null,
                            createdAt = now,
                            updatedAt = now,
                        )
                    }
                    onConfirm(todos)
                },
                enabled = totalToImport > 0,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandGreen),
            ) {
                Text("导入 $totalToImport 条日程", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun EventRow(
    event: IcsCalendar.IcsEvent,
    occurrenceCount: Int,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = BrandGreen),
            modifier = Modifier.size(34.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                event.title,
                color = InkDark,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val line = buildString {
                append(occurrenceText(event, occurrenceCount))
                append(" · ")
                append(timeText(event))
                if (event.location.isNotBlank()) append(" · ${event.location}")
            }
            Text(
                line,
                color = InkGray,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun occurrenceText(event: IcsCalendar.IcsEvent, count: Int): String {
    val label = event.recurrenceLabel() ?: return "单次"
    return "$label · $count 次"
}

private fun timeText(event: IcsCalendar.IcsEvent): String {
    val start = Instant.ofEpochMilli(event.startMillis).atZone(CampusZone)
    return if (event.allDay) {
        start.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)) + " 全天"
    } else {
        val end = Instant.ofEpochMilli(event.endMillis).atZone(CampusZone)
        val startText = start.format(DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA))
        if (start.toLocalDate() == end.toLocalDate()) {
            "$startText–${end.format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))}"
        } else {
            startText
        }
    }
}
