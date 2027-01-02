package com.fengkao.timetable.ui.tools

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.local.TizhiGradeStore
import com.fengkao.timetable.data.comprehensive.GradeVerifier
import com.fengkao.timetable.data.tizhi.TizhiInput
import com.fengkao.timetable.data.tizhi.bmiOf
import com.fengkao.timetable.data.tizhi.evaluateTizhi
import com.fengkao.timetable.data.tizhi.parseSitReach
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.import.GradeVerifyActivity
import com.fengkao.timetable.ui.profile.SettingsHint
import com.fengkao.timetable.ui.profile.SettingsSection
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import java.io.File

/**
 * 体测成绩评级：按《国家学生体质健康标准（2014 年修订）》录入身高体重与六项成绩，
 * 计算单项得分、加权总分、等级与毕业风险，并可同步到综测发展素质的「体测成绩」。
 */
@Composable
internal fun TizhiGradeScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val store = remember(context) { TizhiGradeStore(context) }
    val saved by store.input.collectAsState(initial = null)
    val ui by viewModel.state.collectAsStateWithLifecycle()

    var gender by remember { mutableStateOf("male") }
    var stage by remember { mutableStateOf("lower") }
    var stageManual by remember { mutableStateOf(false) }
    var heightText by remember { mutableStateOf("") }
    var weightText by remember { mutableStateOf("") }
    var vitalText by remember { mutableStateOf("") }
    var sprintText by remember { mutableStateOf("") }
    var sitText by remember { mutableStateOf("") }
    var jumpText by remember { mutableStateOf("") }
    var pullText by remember { mutableStateOf("") }
    var enduranceMinText by remember { mutableStateOf("") }
    var enduranceSecText by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var overrideScore by remember { mutableStateOf(0.0) }
    var overrideSource by remember { mutableStateOf("") }
    var manualTotalText by remember { mutableStateOf("") }
    var eduChoices by remember { mutableStateOf<List<EduChoice>>(emptyList()) }
    var eduDialog by remember { mutableStateOf(false) }
    var eduError by remember { mutableStateOf<String?>(null) }

    val autoStage = remember(ui.schedule?.student?.className) {
        inferStage(ui.schedule?.student?.className.orEmpty())
    }

    LaunchedEffect(saved, autoStage) {
        val s = saved ?: return@LaunchedEffect
        if (loaded) return@LaunchedEffect
        gender = s.gender
        stageManual = s.stageManual
        stage = if (s.stageManual) s.stage else autoStage
        heightText = numText(s.heightCm)
        weightText = numText(s.weightKg)
        vitalText = numText(s.vitalCapacity)
        sprintText = numText(s.sprint50)
        // 0 cm 是有效成绩，要显示 "0"；numText(0.0) 返回空串只适用于其他「0 即未填」的项目
        sitText = s.sitReach?.let { if (it == 0.0) "0" else numText(it) } ?: ""
        jumpText = numText(s.jump)
        pullText = numText(s.pullUp)
        enduranceMinText = if (s.enduranceSec > 0) (s.enduranceSec.toInt() / 60).toString() else ""
        enduranceSecText = if (s.enduranceSec > 0) (s.enduranceSec.toInt() % 60).toString() else ""
        overrideScore = s.overrideScore
        overrideSource = s.overrideSource
        manualTotalText = if (s.manualTotal > 0.0) numText(s.manualTotal) else ""
        loaded = true
    }

    val eduLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val raw = res.data?.getStringExtra(GradeVerifyActivity.EXTRA_TRANSCRIPT_JSON).orEmpty()
            val transcript = GradeVerifier.decodeTranscript(raw)
            if (transcript == null) {
                eduError = "成绩解析失败，请重试"
                eduChoices = emptyList()
            } else {
                eduChoices = transcript.semesters
                    .flatMap { sem ->
                        val label = String.format(Locale.US, "%d-%d-%d", sem.xnm, sem.xnm + 1, sem.term)
                        sem.courses.filter { isPeCourse(it.course) }
                            .map { EduChoice(label, it.course, it.score) }
                    }
                    .sortedByDescending { it.term }
                eduError = if (eduChoices.isEmpty()) "教务成绩中未找到体育课成绩" else null
            }
            eduDialog = true
        }
    }

    val scope = rememberCoroutineScope()
    var saveJob by remember { mutableStateOf<Job?>(null) }

    fun currentInput() = TizhiInput(
        gender = gender,
        stage = stage,
        stageManual = stageManual,
        heightCm = heightText.toDoubleOrNull() ?: 0.0,
        weightKg = weightText.toDoubleOrNull() ?: 0.0,
        vitalCapacity = vitalText.toDoubleOrNull() ?: 0.0,
        sprint50 = sprintText.toDoubleOrNull() ?: 0.0,
        sitReach = parseSitReach(sitText),
        jump = jumpText.toDoubleOrNull() ?: 0.0,
        pullUp = pullText.toDoubleOrNull() ?: 0.0,
        enduranceSec = (enduranceMinText.toDoubleOrNull() ?: 0.0) * 60 +
            (enduranceSecText.toDoubleOrNull() ?: 0.0),
        overrideScore = overrideScore,
        overrideSource = overrideSource,
        manualTotal = manualTotalText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0,
    )

    fun persist() {
        val snapshot = currentInput()
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(400)
            store.save(snapshot)
        }
    }

    val input = currentInput()
    val result = remember(input) { evaluateTizhi(input) }
    val accent = when (result.grade) {
        "优秀" -> Color(0xFFF59E0B)
        "良好" -> Color(0xFF10B981)
        "及格" -> Color(0xFF3B82F6)
        else -> Color(0xFFEF4444)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // —— 总览 ——
        SettingsSection {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("体测总分", color = InkGray, fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                String.format(Locale.US, "%.1f", result.total),
                                color = accent, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                " 分", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                result.grade, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accent)
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                            Text(
                                if (result.belowGraduation) "低于 50 分，毕业受限" else "已达毕业最低要求",
                                color = if (result.belowGraduation) Color(0xFFEF4444) else InkGray,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("BMI", color = InkGray, fontSize = 11.sp)
                        Text(
                            if (result.bmi > 0) String.format(Locale.US, "%.1f", result.bmi) else "—",
                            color = InkDark, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        )
                        Text("单项 ${result.bmiScore} 分", color = InkGray, fontSize = 10.sp)
                    }
                }
                Text(
                    when {
                        result.fromEdu -> "总分来源：$overrideSource（教务体育课成绩）"
                        result.fromManual -> "总分来源：手动录入总分"
                        else -> "总分来源：七项加权计算 ${String.format(Locale.US, "%.1f", result.computedTotal)} 分"
                    },
                    color = InkGray, fontSize = 10.5.sp,
                )
                LinearProgressIndicator(
                    progress = { (result.total / 100.0).coerceIn(0.0, 1.0).toFloat() },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.15f),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("60 及格", "80 良好", "90 优秀").forEach {
                        Text(it, color = InkGray, fontSize = 9.5.sp)
                    }
                }
            }
        }

        // —— 成绩来源：教务优先，手动总分兜底 ——
        SettingsSection("成绩来源") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        eduError = null
                        eduLauncher.launch(Intent(context, GradeVerifyActivity::class.java))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF3B82F6)),
                ) { Text("从教务读取体育课成绩", fontSize = 13.sp) }
                if (result.fromEdu) {
                    Text(
                        "当前总分使用：$overrideSource（${fmtScore(overrideScore)} 分）",
                        color = Color(0xFF3B82F6), fontSize = 10.5.sp,
                    )
                    TextButton(onClick = {
                        overrideScore = 0.0
                        overrideSource = ""
                        persist()
                    }) { Text("改回七项加权计算", color = InkGray, fontSize = 12.sp) }
                } else {
                    Text("读取教务「课程成绩查询」中的体育课成绩，按学期选择后作为体测总分。", color = InkGray, fontSize = 10.5.sp)
                }
                HorizontalDivider(color = Color.Gray.copy(alpha = 0.12f))
                FieldCell(
                    "体测总分（手动）",
                    manualTotalText,
                    { manualTotalText = it; persist() },
                    "分", Modifier.fillMaxWidth(),
                )
                Text(
                    if (result.fromEdu) "已读取教务成绩，手动总分暂不生效；如需使用手动值，请先点「改回七项加权计算」。"
                    else if (result.fromManual) "当前使用手动录入总分；清空此格即回到七项加权计算。"
                    else "大二体育为选修课，一般只公布总分：教务读不到时，直接在此录入总分。",
                    color = if (result.fromEdu) Color(0xFFB45309) else InkGray,
                    fontSize = 10.sp,
                )
            }
        }

        // —— 测试设置 ——
        SettingsSection("测试设置") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("性别", color = InkGray, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("男", gender == "male", accent, Modifier.weight(1f)) {
                        gender = "male"; persist()
                    }
                    ChoiceChip("女", gender == "female", accent, Modifier.weight(1f)) {
                        gender = "female"; persist()
                    }
                }
                Text("评分标准", color = InkGray, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("大一 / 大二", stage == "lower", accent, Modifier.weight(1f)) {
                        stage = "lower"; stageManual = true; persist()
                    }
                    ChoiceChip("大三 / 大四", stage == "upper", accent, Modifier.weight(1f)) {
                        stage = "upper"; stageManual = true; persist()
                    }
                }
                Text(
                    if (stageManual) "已手动选择标准年级" else "已按班级年级自动匹配（${if (stage == "upper") "大三/大四" else "大一/大二"}）",
                    color = InkGray, fontSize = 10.sp,
                )
            }
        }

        // —— 身体形态 ——
        SettingsSection("身体形态") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FieldCell("身高", heightText, { heightText = it; persist() }, "cm", Modifier.weight(1f))
                    FieldCell("体重", weightText, { weightText = it; persist() }, "kg", Modifier.weight(1f))
                }
                val bmi = bmiOf(heightText.toDoubleOrNull() ?: 0.0, weightText.toDoubleOrNull() ?: 0.0)
                Text(
                    if (bmi > 0) "BMI ${String.format(Locale.US, "%.1f", bmi)} · 单项 ${result.bmiScore} 分" else "填写身高体重后自动计算 BMI",
                    color = InkGray, fontSize = 10.5.sp,
                )
            }
        }

        // —— 成绩录入 ——
        SettingsSection("七项成绩（大一测算）") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FieldCell("肺活量", vitalText, { vitalText = it; persist() }, "ml", Modifier.weight(1f))
                    FieldCell("50 米跑", sprintText, { sprintText = it; persist() }, "秒", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FieldCell("坐位体前屈", sitText, { sitText = it; persist() }, "cm", Modifier.weight(1f), allowNegative = true)
                    FieldCell("立定跳远", jumpText, { jumpText = it; persist() }, "cm", Modifier.weight(1f))
                }
                FieldCell(
                    if (gender == "male") "引体向上" else "一分钟仰卧起坐",
                    pullText, { pullText = it; persist() }, "次", Modifier.fillMaxWidth(),
                )
                Text(
                    if (gender == "male") "1000 米跑" else "800 米跑",
                    color = InkDark, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FieldCell("", enduranceMinText, { enduranceMinText = it; persist() }, "分", Modifier.weight(1f))
                    FieldCell("", enduranceSecText, { enduranceSecText = it; persist() }, "秒", Modifier.weight(1f))
                }
            }
        }

        // —— 单项得分 ——
        SettingsSection("单项得分") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                result.items.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(item.name, color = InkDark, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "${item.display} · 权重 ${(item.weight * 100).toInt()}%",
                                color = InkGray, fontSize = 10.sp,
                            )
                        }
                        Text(
                            "${item.score} 分", color = if (item.score >= 60) accent else Color(0xFFEF4444),
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    HorizontalDivider(color = Color.Gray.copy(alpha = 0.12f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (result.fromRecord) "体测总分（来自成绩记录）" else "加权总分",
                        color = InkDark, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                    )
                    Text(
                        String.format(Locale.US, "%.1f 分", result.total),
                        color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    )
                }
                if (!result.isComplete && !result.fromRecord) {
                    Text("还有 ${result.items.size - result.filledCount} 项未填写，未填项按 0 分计算。", color = Color(0xFFB45309), fontSize = 10.5.sp)
                }
                if (result.fromRecord) {
                    Text("当前总分来自成绩记录，七项单项得分仅供参考。", color = InkGray, fontSize = 10.5.sp)
                }
            }
        }

        SettingsHint(
            "依据《国家学生体质健康标准（2014 年修订）》与学校 2025 年秋季体测方案。\n" +
                "七项单项目测算适用于大一；大二体育为选修课，一般只公布总分，用「成绩来源」录入即可。\n" +
                "总分低于 50 分者按结业处理；数据仅保存在本机。\n" +
                "在综测「发展素质」中可一键同步二课学分与体测成绩。",
        )

        if (eduDialog) {
            AlertDialog(
                onDismissRequest = { eduDialog = false },
                title = { Text("选择体育课成绩", fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        eduError?.let { Text(it, color = Color(0xFFEF4444), fontSize = 12.sp) }
                        eduChoices.forEach { choice ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        overrideScore = choice.score
                                        overrideSource = "${choice.term} ${choice.name}"
                                        persist()
                                        eduDialog = false
                                    }
                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(choice.name, color = InkDark, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text(choice.term, color = InkGray, fontSize = 10.5.sp)
                                }
                                Text(
                                    "${fmtScore(choice.score)} 分",
                                    color = Color(0xFF3B82F6), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                )
                            }
                            HorizontalDivider(color = Color.Gray.copy(alpha = 0.12f))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { eduDialog = false }) { Text("取消") } },
            )
        }
    }
}

private data class EduChoice(val term: String, val name: String, val score: Double)

private fun isPeCourse(name: String): Boolean = Regex("体育|体测|体质").containsMatchIn(name)

private fun fmtScore(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v)

/** 把内置的细则 PDF 复制到缓存目录，交给系统 PDF 查看器打开。 */
internal fun openTizhiRules(context: Context) =
    openToolRules(context, "tizhi_rules.pdf", "学生体质健康测试细则.pdf")

/** 第二课堂学分与评级规则。 */
internal fun openErkeRules(context: Context) =
    openToolRules(context, "erke_rules.pdf", "第二课堂成绩单学分与评级规则.pdf")

/** 综合素质测评规则。 */
internal fun openComprehensiveRules(context: Context) =
    openToolRules(context, "comprehensive_rules.pdf", "学生综合素质测评规则.pdf")

private fun openToolRules(context: Context, assetName: String, fileName: String) {
    runCatching {
        val dir = File(context.cacheDir, "tool-docs").apply { mkdirs() }
        val file = File(dir, fileName)
        // 每次打开都用内置版本覆盖，确保规则更新后立即生效
        context.assets.open(assetName).use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.campus-tool-files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "未找到可打开 PDF 的应用", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun ChoiceChip(
    text: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(38.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.55f))
            .border(1.dp, if (selected) accent else InkGray.copy(alpha = 0.25f), shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) accent else InkGray,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun FieldCell(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    suffix: String,
    modifier: Modifier = Modifier,
    allowNegative: Boolean = false,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) {
            Text(label, color = InkGray, fontSize = 11.sp)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.6f))
                .border(1.dp, InkGray.copy(alpha = 0.25f), shape)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = { raw -> onChange(filterDecimal(raw, allowNegative)) },
                singleLine = true,
                textStyle = TextStyle(color = InkDark, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            Text(suffix, color = InkGray, fontSize = 10.5.sp)
        }
    }
}

private fun filterDecimal(raw: String, allowNegative: Boolean): String {
    var s = raw.filter { it.isDigit() || it == '.' || (allowNegative && it == '-') }
    if (s.count { it == '.' } > 1) s = s.substring(0, s.lastIndexOf('.'))
    if (s.contains('-')) {
        s = if (allowNegative) "-" + s.replace("-", "") else s.replace("-", "")
        if (s == "-") return s
    }
    return s.take(7)
}

private fun numText(v: Double): String =
    if (v == 0.0) "" else if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

/** 根据班级名中的入学年份推断标准年级：大三及以上用 upper。 */
private fun inferStage(className: String): String {
    val year = Regex("(20\\d{2})").find(className)?.groupValues?.get(1)?.toIntOrNull() ?: return "lower"
    val now = LocalDate.now()
    val academicYear = if (now.monthValue >= 9) now.year else now.year - 1
    return if (academicYear - year + 1 >= 3) "upper" else "lower"
}
