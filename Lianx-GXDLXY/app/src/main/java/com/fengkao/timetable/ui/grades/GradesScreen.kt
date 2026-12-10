package com.fengkao.timetable.ui.grades

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.model.AcademicSamples
import com.fengkao.timetable.data.model.ExamNote
import com.fengkao.timetable.data.model.GradeEntry
import com.fengkao.timetable.data.model.averageGpa
import com.fengkao.timetable.data.model.weightedScore
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.theme.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

private fun Double.decimals(digits: Int) = String.format(Locale.ROOT, "%.${digits}f", this)

@Composable
internal fun GradesScreen(
    model: MainViewModel,
    today: LocalDate,
    onImportGrades: () -> Unit,
    onTargetGrade: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val imported by model.grades.collectAsStateWithLifecycle()
    val base = state.term ?: TermCalculator.autoTerm(today)
    val realSemesters = imported?.semesters?.takeIf { it.isNotEmpty() }
    val hasRealGrades = realSemesters != null
    val semesters = remember(base, realSemesters) {
        realSemesters?.map { it.spec to it.courses } ?: AcademicSamples.transcript(base)
    }
    val chartLabels = remember(hasRealGrades, semesters) {
        if (hasRealGrades) {
            semesters.map { "${it.first.xnm % 100}${if (it.first.term == 1) "秋" else if (it.first.term == 2) "春" else "夏"}" }
        } else {
            AcademicSamples.termNames
        }
    }

    var index by rememberSaveable(base.rank, semesters.size) { mutableIntStateOf(semesters.lastIndex.coerceAtLeast(0)) }
    val safeIndex = index.coerceIn(0, semesters.lastIndex)
    val term = semesters[safeIndex].first
    val rows = semesters[safeIndex].second
    val notes = state.settings.exams.filter { it.belongsTo(term) }.sortedBy { it.examEpochDay }
    val nextExam = notes.firstOrNull { it.date >= today }
    val sampleExam = notes.isEmpty() && !hasRealGrades
    var picker by remember { mutableStateOf(false) }
    var showAll by rememberSaveable(term.rank) { mutableStateOf(false) }
    var showExams by rememberSaveable(term.rank) { mutableStateOf(false) }
    var editExam by remember(term) { mutableStateOf(false) }
    var selectedExam by remember(term) { mutableStateOf<ExamNote?>(null) }
    var selectedGrade by remember(term) { mutableStateOf<GradeEntry?>(null) }

    val background = if (IsDark) Brush.verticalGradient(listOf(Color(0xFF191C25), Color(0xFF111319)))
        else Brush.verticalGradient(listOf(Color(0xFFF0F1F9), Color(0xFFE8ECF9), Color(0xFFF3F5FC)))

    LazyColumn(
        Modifier.fillMaxSize().background(background).statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 17.dp, end = 17.dp, top = 13.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("学业", color = InkDark, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Box {
                    val shape = RoundedCornerShape(28.dp)
                    Row(
                        Modifier.clip(shape).background(CardWhite.copy(alpha = .80f)).border(1.dp, GlassEdge, shape)
                            .clickable { picker = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${term.xnm}-${term.xnm + 1} 第${term.term}学期",
                            color = InkDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(Icons.Outlined.ExpandMore, null, tint = InkMid, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(picker, { picker = false }) {
                        semesters.indices.reversed().forEach { position ->
                            DropdownMenuItem(
                                text = { Text(semesters[position].first.label) },
                                onClick = { index = position; picker = false },
                            )
                        }
                    }
                }
            }
        }

        if (!hasRealGrades) {
            item {
                GradeCard(onClick = onImportGrades) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("同步你的教务真实成绩", color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("导入课表时自动抓取成绩，或打开成绩查询页点「仅导成绩」", color = InkGray, fontSize = 12.sp)
                        }
                        Text("去导入 ›", color = BrandGreen, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            GradeCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Metric("平均绩点 GPA", rows.averageGpa().decimals(2), true, Modifier.weight(1.24f))
                    VerticalDivider(Modifier.height(35.dp), color = GlassEdge)
                    Metric("加权均分", rows.weightedScore().decimals(1), false, Modifier.weight(1f))
                    VerticalDivider(Modifier.height(35.dp), color = GlassEdge)
                    Metric("总学分", rows.sumOf { it.credits }.decimals(1), false, Modifier.weight(.85f))
                }
                Spacer(Modifier.height(8.dp))
                GradeChart(semesters.map { it.second.averageGpa() }, safeIndex, chartLabels)
            }
        }

        item {
            GradeCard(Modifier.fillMaxWidth(), onClick = onTargetGrade) {
                Text("期末目标分计算  ›", color = BrandGreen, fontWeight = FontWeight.SemiBold)
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradeCard(Modifier.weight(1f).height(94.dp), onClick = { showExams = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.CalendarToday, null, tint = BrandGreen, modifier = Modifier.size(15.dp))
                        Text("考试倒计时", color = InkDark, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp)
                    }
                    val days = nextExam?.let { ChronoUnit.DAYS.between(today, it.date) } ?: if (sampleExam) 28 else null
                    Text(days?.let { "$it 天" } ?: "—", fontSize = 25.sp, lineHeight = 30.sp, color = BrandGreen, fontWeight = FontWeight.Bold)
                    Text(
                        nextExam?.course ?: if (sampleExam) "高电压技术 · 样例" else "添加考试便签",
                        color = InkGray,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GradeCard(Modifier.weight(1f).height(94.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Check, null, tint = Color(0xFF27AA64), modifier = Modifier.size(18.dp))
                        Text("已修通过", color = InkDark, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp)
                    }
                    Text("${rows.count { it.score >= 60 }}/${rows.size}", fontSize = 25.sp, lineHeight = 30.sp, color = InkDark, fontWeight = FontWeight.Bold)
                    Text("本学期课程", color = InkGray, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("课程成绩", fontSize = 22.sp, color = InkDark, fontWeight = FontWeight.Bold)
                    Text(if (hasRealGrades) "已同步教务成绩" else "样例成绩预览（未导入）", color = InkGray, fontSize = 10.sp)
                }
                TextButton(onClick = { showAll = !showAll }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                    Text(if (showAll) "收起" else "查看全部 (${rows.size})", color = InkMid, fontSize = 12.sp)
                }
            }
            GradeCard {
                (if (showAll) rows else rows.take(5)).forEachIndexed { i, grade ->
                    if (i > 0) HorizontalDivider(color = GlassEdge)
                    GradeRow(grade, i) { selectedGrade = grade }
                }
            }
        }

        item {
            Button(
                onClick = onImportGrades,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Outlined.FileDownload, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (hasRealGrades) "从教务系统更新成绩" else "从教务系统导入成绩", fontWeight = FontWeight.Bold)
            }
        }
    }

    selectedGrade?.let { grade ->
        AlertDialog(
            onDismissRequest = { selectedGrade = null },
            title = { Text(grade.course) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("综合成绩  ${grade.score.decimals(0)}")
                    Text("平时分  ${grade.courseworkScore?.decimals(0) ?: "—"}")
                    Text("期末分  ${grade.finalScore?.decimals(0) ?: "—"}")
                    Text("GPA ${grade.gpa.decimals(1)} · ${grade.credits.decimals(1)} 学分")
                }
            },
            confirmButton = { TextButton(onClick = { selectedGrade = null }) { Text("关闭") } },
        )
    }

    if (showExams && !editExam) ExamList(
        notes = notes,
        close = { showExams = false },
        add = { selectedExam = null; editExam = true },
        edit = { selectedExam = it; editExam = true },
    )
    if (editExam) ExamEditor(
        term = term,
        today = today,
        note = selectedExam,
        dismiss = { editExam = false },
        save = { model.saveExam(it); editExam = false },
        delete = { model.deleteExam(it); editExam = false },
    )
}

@Composable
private fun GradeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    var styled = modifier.fillMaxWidth().clip(shape).background(CardWhite.copy(alpha = .90f)).border(1.dp, GlassEdge, shape)
    if (onClick != null) styled = styled.clickable(onClick = onClick)
    Column(styled.padding(horizontal = 15.dp, vertical = 10.dp), content = content)
}

@Composable
private fun Metric(label: String, value: String, primary: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = if (primary) BrandGreen else InkDark, fontSize = if (primary) 35.sp else 24.sp,
            fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = InkGray, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun GradeRow(grade: GradeEntry, index: Int, open: () -> Unit) {
    val accent = listOf(Color(0xFF3E9DFF), Color(0xFF5BC78D), Color(0xFF9B77EB), Color(0xFFEFA865))[index % 4]
    Row(
        Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.width(4.dp).height(27.dp).background(accent, RoundedCornerShape(5.dp)))
        Column(Modifier.weight(1f)) {
            Text(grade.course, color = InkDark, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("${grade.type} · ${grade.credits.decimals(1)} 学分", color = InkGray, fontSize = 12.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(grade.score.decimals(0), color = InkDark, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("GPA ${grade.gpa.decimals(1)}", color = InkGray, fontSize = 12.sp)
        }
    }
}

@Composable
private fun GradeChart(values: List<Double>, selected: Int, labels: List<String>) {
    if (values.isEmpty()) return
    val blue = BrandGreen
    val surface = CardWhite
    val grid = InkGray.copy(alpha = .20f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().height(83.dp)) {
            Column(Modifier.width(28.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                listOf("4.0", "3.5", "3.0", "2.5").forEach { Text(it, fontSize = 9.sp, lineHeight = 11.sp, color = InkGray) }
            }
            Canvas(Modifier.weight(1f).fillMaxHeight().padding(vertical = 5.dp)) {
                val spacing = size.width / values.size
                val points = values.mapIndexed { i, value ->
                    Offset(spacing * (i + .5f), (1 - ((value - 2.5) / 1.5).coerceIn(0.0, 1.0).toFloat()) * size.height)
                }
                for (line in 0..3) {
                    val y = line * size.height / 3
                    drawLine(
                        grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)),
                    )
                }
                if (points.size >= 2) {
                    val curve = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        points.zipWithNext().forEach { (left, right) ->
                            val middle = (left.x + right.x) / 2
                            cubicTo(middle, left.y, middle, right.y, right.x, right.y)
                        }
                    }
                    val area = Path().apply {
                        addPath(curve)
                        lineTo(points.last().x, size.height)
                        lineTo(points.first().x, size.height)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(blue.copy(alpha = .28f), blue.copy(alpha = .02f)), 0f, size.height))
                    drawPath(curve, blue, style = Stroke(2.dp.toPx()))
                }
                points.forEachIndexed { i, point ->
                    val radius = if (i == selected) 4.3.dp.toPx() else 3.dp.toPx()
                    drawCircle(surface, radius, point)
                    drawCircle(blue, radius, point, style = Stroke(1.5.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 28.dp)) {
            labels.take(values.size).forEachIndexed { i, name ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(name, fontSize = 9.sp, color = if (i == selected) BrandGreen else InkGray, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ExamList(notes: List<ExamNote>, close: () -> Unit, add: () -> Unit, edit: (ExamNote) -> Unit) {
    Dialog(onDismissRequest = close) {
        GradeCard {
            Text("考试便签", color = InkDark, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                if (notes.isEmpty()) Text("添加考试日期、科目和地点", color = InkGray, modifier = Modifier.padding(vertical = 12.dp))
                notes.forEach { note ->
                    HorizontalDivider(color = GlassEdge)
                    Column(Modifier.fillMaxWidth().clickable { edit(note) }.padding(vertical = 9.dp)) {
                        Text(note.course, color = InkDark, fontWeight = FontWeight.SemiBold)
                        Text(listOf(note.date.toString(), note.place).filter(String::isNotBlank).joinToString(" · "),
                            color = InkGray, fontSize = 13.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = close) { Text("关闭") }
                TextButton(onClick = add) { Text("添加考试") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExamEditor(
    term: TermSpec, today: LocalDate, note: ExamNote?, dismiss: () -> Unit,
    save: (ExamNote) -> Unit, delete: (String) -> Unit,
) {
    var course by rememberSaveable(note?.id) { mutableStateOf(note?.course.orEmpty()) }
    var place by rememberSaveable(note?.id) { mutableStateOf(note?.place.orEmpty()) }
    var memo by rememberSaveable(note?.id) { mutableStateOf(note?.memo.orEmpty()) }
    var date by rememberSaveable(note?.id) { mutableLongStateOf(note?.examEpochDay ?: today.plusDays(7).toEpochDay()) }
    var selecting by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (note == null) "添加考试" else "编辑考试") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(course, { course = it.take(120) }, label = { Text("考试科目") }, singleLine = true)
                TextButton(onClick = { selecting = true }) { Text("考试日期  ${LocalDate.ofEpochDay(date)}") }
                OutlinedTextField(place, { place = it.take(120) }, label = { Text("地点") }, singleLine = true)
                OutlinedTextField(memo, { memo = it.take(500) }, label = { Text("备注") }, maxLines = 4)
                if (note != null) TextButton(onClick = { confirmDelete = true }) { Text("删除便签", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = course.isNotBlank(), onClick = {
            save(ExamNote(note?.id ?: UUID.randomUUID().toString(), term.xnm, term.term, course.trim(), date, place.trim(), memo.trim()))
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
    )
    if (selecting) {
        val millisPerDay = 86_400_000L
        val picker = rememberDatePickerState(initialSelectedDateMillis = date * millisPerDay)
        DatePickerDialog(
            onDismissRequest = { selecting = false },
            confirmButton = { TextButton(onClick = {
                picker.selectedDateMillis?.let { date = it / millisPerDay }
                selecting = false
            }) { Text("确定") } },
            dismissButton = { TextButton(onClick = { selecting = false }) { Text("取消") } },
        ) { DatePicker(picker) }
    }
    if (confirmDelete && note != null) AlertDialog(
        onDismissRequest = { confirmDelete = false }, title = { Text("删除考试便签？") },
        confirmButton = { TextButton(onClick = { delete(note.id) }) { Text("删除") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
    )
}
