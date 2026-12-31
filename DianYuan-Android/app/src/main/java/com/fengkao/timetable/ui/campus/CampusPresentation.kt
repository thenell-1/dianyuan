package com.fengkao.timetable.ui.campus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.CampusSchedule
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.ClassSlot
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.ui.MainUiState
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.BrandGreenSoft
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime

internal class CampusPresentation(
    val calendar: CampusSchedule,
    val now: LocalDateTime,
    val active: ClassSlot?,
    val next: ClassSlot?,
)

@Composable
internal fun rememberCampusPresentation(state: MainUiState): CampusPresentation {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val now by produceState(LocalDateTime.now(CampusZone), resumed) {
        if (!resumed) return@produceState
        while (true) {
            value = LocalDateTime.now(CampusZone)
            delay(1_000)
        }
    }
    val term = state.term ?: TermCalculator.autoTerm(now.toLocalDate())
    val calendar = remember(term, state.schedule, state.settings) { CampusSchedule(term, state.settings, state.schedule) }
    val active = calendar.currentClass(now)
    val next = calendar.nextClass(now)
    return CampusPresentation(
        calendar = calendar,
        now = now,
        active = active,
        next = next,
    )
}

@Composable
internal fun ClassPreview(campus: CampusPresentation, modifier: Modifier = Modifier) {
    val active = campus.active
    // 方案 A 页面瘦身：无进行中/下一节课程时不渲染「暂无课程安排」占位卡
    val slot = active ?: campus.next ?: return
    val isToday = slot.start.toLocalDate() == campus.now.toLocalDate()
    val remaining = slot?.let { Duration.between(campus.now, if (active == null) it.start else it.end).seconds.coerceAtLeast(0) }
    val minutes = remaining?.let { (it + 59) / 60 }
    val title = when {
        slot == null -> "暂无课程安排"
        active != null -> "正在上课 · ${minutes} 分钟后下课"
        !isToday -> "${slot.start.toLocalDate().monthValue}月${slot.start.toLocalDate().dayOfMonth}日 ${slot.start.toLocalTime()} 上课"
        minutes != null && minutes <= 60 -> "${minutes} 分钟后上课"
        else -> "下一节课 · ${slot.start.toLocalTime()}"
    }
    val detail = slot?.course?.let {
        val shown = campus.calendar.settings.nameOverrides[it.name] ?: it.name
        listOf(shown, it.place).filter(String::isNotBlank).joinToString(" · ")
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, color = InkGray, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (remaining != null && isToday && minutes != null) {
            val fraction = if (active != null) {
                remaining.toFloat() / Duration.between(active.start, active.end).seconds.coerceAtLeast(1)
            } else remaining / 1800f
            // 分钟满 60 时显示「1h20m」，补零并带上 m，避免只显示 1h20 被环内区域裁掉
            val timeLabel = if (minutes >= 60) {
                val h = minutes / 60
                val m = minutes % 60
                if (m == 0L) "${h}h" else "${h}h${m.toString().padStart(2, '0')}m"
            } else "${minutes}m"
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize(),
                    color = BrandGreen,
                    trackColor = BrandGreenSoft,
                    strokeWidth = 4.dp,
                    strokeCap = StrokeCap.Round,
                )
                Text(
                    timeLabel,
                    color = InkDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
