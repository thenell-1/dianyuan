package com.fengkao.timetable.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.data.holiday.HolidayData
import com.fengkao.timetable.data.holiday.HolidayRange
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.CardWhite
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val RangeFormatter = DateTimeFormatter.ofPattern("M月d日")

/**
 * 假期历：按年份展示内置的法定节假日与调休上班日。
 * 数据与国务院办公厅通知逐条核对；调休「班」与课表的交叉判断见课表表头及教学周历。
 */
@Composable
internal fun HolidayCalendarScreen(@Suppress("UNUSED_PARAMETER") viewModel: MainViewModel) {
    val currentYear = LocalDate.now().year
    // 展示当前年及之后已录入的年份；若都已过期则回退展示全部
    val years = HolidayData.years().filter { it >= currentYear }.ifEmpty { HolidayData.years() }

    // 外层 SettingsPage 已提供滚动容器，此处不可再嵌套 verticalScroll（会导致无限高度约束崩溃）
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (years.isEmpty()) {
            Text("节假日数据准备中", color = InkDark, fontSize = 16.sp, fontWeight = FontWeight.Normal)
            Text("将按国务院办公厅发布的放假安排逐条录入，确保日期准确，不做推测。", color = InkGray, fontSize = 13.sp)
            return@Column
        }

        years.forEach { year ->
            Text(
                "${year} 年",
                color = InkDark,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
            )
            HolidayData.ofYear(year).forEach { holiday -> HolidayItem(holiday) }
        }

        Text(
            "数据来源：国务院办公厅节假日安排通知 · 调休以学校实际安排为准",
            color = InkGray,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun HolidayItem(holiday: HolidayRange) {
    val rangeText = if (holiday.start == holiday.end) {
        holiday.start.format(RangeFormatter)
    } else {
        "${holiday.start.format(RangeFormatter)} – ${holiday.end.format(RangeFormatter)}"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(CardWhite, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(holiday.name, color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Normal, modifier = Modifier.weight(1f))
            Text("休 $rangeText", color = BrandGreen, fontSize = 12.sp)
        }
        if (holiday.workdays.isNotEmpty()) {
            Text(
                "调休上班：" + holiday.workdays.joinToString("、") { it.format(RangeFormatter) },
                color = InkGray,
                fontSize = 12.sp,
            )
        }
    }
}
