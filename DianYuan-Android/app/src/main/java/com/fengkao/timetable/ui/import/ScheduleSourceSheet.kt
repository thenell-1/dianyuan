package com.fengkao.timetable.ui.import

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.ui.onboarding.GuideCard
import com.fengkao.timetable.ui.onboarding.GuideMessage
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.SheetColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleSourceSheet(
    demo: Boolean,
    guide: GuideMessage?,
    dismiss: () -> Unit,
    openSchool: () -> Unit,
    openRoommate: () -> Unit,
    addCourse: () -> Unit,
    useDemo: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
        ) {
            Text("导入课表", color = InkDark, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            if (guide != null) GuideCard(guide, Modifier.fillMaxWidth().padding(top = 12.dp))
            Button(
                onClick = if (demo) useDemo else openSchool,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Text(if (demo) "查看示例课表" else "从教务系统导入（强智教务）")
            }
            OutlinedButton(onClick = openRoommate, modifier = Modifier.fillMaxWidth()) {
                Text("导入室友的课表 JSON")
            }
            OutlinedButton(onClick = addCourse, modifier = Modifier.fillMaxWidth()) { Text("手动添加课程") }
            if (demo) {
                Text("演示版也可以用标准 JSON 课表文件导入。", color = InkGray, fontSize = 12.sp)
            }
        }
    }
}
