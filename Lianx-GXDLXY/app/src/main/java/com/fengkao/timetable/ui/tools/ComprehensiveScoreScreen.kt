package com.fengkao.timetable.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.fengkao.timetable.data.comprehensive.*
import com.fengkao.timetable.data.dongdian.TranscriptData
import com.fengkao.timetable.data.tizhi.evaluateTizhi
import com.fengkao.timetable.data.local.ComprehensiveScoreStore
import com.fengkao.timetable.data.local.ErkeGradeStore
import com.fengkao.timetable.data.local.TizhiGradeStore
import com.fengkao.timetable.ui.import.GradeVerifyActivity
import com.fengkao.timetable.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 综测计算界面：德育(30%) ＋ 智育(40%) ＋ 发展(30%)，算总分与等级。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComprehensiveScoreScreen(params: ComprehensiveParams = defaultComprehensiveParams()) {
    val context = LocalContext.current
    val store = remember(context) { ComprehensiveScoreStore(context) }
    val saved by store.state.collectAsState(initial = DEF_COMPREHENSIVE)
    var draft by remember { mutableStateOf(DEF_COMPREHENSIVE) }
    // 首次磁盘加载后回填；存盘回灌时因全等不会覆盖正在编辑的草稿
    LaunchedEffect(saved) { if (saved != draft) draft = saved }
    // 防抖落盘（避免每个字符都写 DataStore）
    LaunchedEffect(draft) { delay(400); store.save(draft) }

    // 规则参数来自全局设置（设置 → 综测规则参数），注入草稿后再计算；参数本身不随综测草稿存盘
    val eff = draft.copy(w = params.w, line = params.line, devMult = params.devMult, devCap = params.devCap, devCapOn = params.devCapOn)
    val r = calc(eff)
    val accent = gradeColor(r.grade)
    val line = eff.line
    val e42r = calcE42(draft.e42)

    // —— 教务系统联动校验 ——
    var verifyTranscript by remember { mutableStateOf<TranscriptData?>(null) }
    var verifyReport by remember { mutableStateOf<GradeVerifyReport?>(null) }
    var pendingOverwrite by remember { mutableStateOf<GradeMismatch?>(null) }
    var pendingImportAll by remember { mutableStateOf(false) }
    var pendingCleanCodes by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val gradeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val raw = result.data?.getStringExtra(GradeVerifyActivity.EXTRA_TRANSCRIPT_JSON).orEmpty()
            val transcript = GradeVerifier.decodeTranscript(raw)
            if (transcript != null) {
                verifyTranscript = transcript
                verifyReport = GradeVerifier.compare(draft.courses, transcript)
                scope.launch { sheetState.show() }
            } else {
                Toast.makeText(context, "成绩解析失败，请重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // —— 顶部：总分 + 等级 ——
    val heroShape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), heroShape)
            .padding(vertical = 22.dp, horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("综合素质测评总分", color = InkGray, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                f2(r.total), color = accent, fontSize = 52.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Text(" 分", color = accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                r.grade, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent)
                    .padding(horizontal = 16.dp, vertical = 5.dp),
            )
            if (r.gradeNote.isNotBlank()) {
                Text(
                    r.gradeNote, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.13f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
        Text(deltaText(r, line), color = InkGray, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }

    // —— 顶部操作：教务校验（左） + 导出 PDF 报告（右） ——
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(
            onClick = { gradeLauncher.launch(Intent(context, GradeVerifyActivity::class.java)) },
            modifier = Modifier.weight(1.15f),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF0EA5E9)),
        ) { Text("教务校验 · 成绩比对", fontSize = 12.sp) }
        OutlinedButton(
            onClick = {
                scope.launch {
                    runCatching {
                        val file = withContext(Dispatchers.IO) {
                            val f = LocalImageTools.file(context, "zongce_report_", ".pdf")
                            f.outputStream().use { out -> ComprehensivePdfReport.write(eff, r, e42r, out) }
                            f
                        }
                        val uri = LocalImageTools.uri(context, file)
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(share, "分享综测报告"))
                    }.onFailure {
                        Toast.makeText(context, "导出失败：${it.message ?: "未知错误"}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
        ) { Text("导出 PDF 报告", fontSize = 12.sp) }
    }

    // —— 分数构成（置于德育上方） ——
    CollapsiblePanelCard(
        "分数构成",
        "德育${eff.w.moral}% + 智育${eff.w.aca}% + 发展${eff.w.dev}%",
        accent,
        defaultExpanded = false,
        summary = {
            Text(
                "德育 ${f2(r.moral * eff.w.moral / 100.0)} · 智育 ${f2(r.aca * eff.w.aca / 100.0)} · 发展 ${f2(r.dev * eff.w.dev / 100.0)}",
                color = InkGray, fontSize = 12.sp,
            )
        },
    ) {
        CompositionBar(r, eff.w)
        ReadRow("德育贡献", f2(r.moral * eff.w.moral / 100.0), "分")
        ReadRow("智育贡献", f2(r.aca * eff.w.aca / 100.0), "分")
        ReadRow("发展贡献", f2(r.dev * eff.w.dev / 100.0), "分")
    }

    // —— 德育 ——
    CollapsiblePanelCard(
        "德育素质",
        "占总分 ${eff.w.moral}% · 达标线 ${fn(line.moral)}",
        Color(0xFF3B82F6),
        defaultExpanded = true,
        summary = {
            Text(
                if (r.moralOK) "已达标 · ${f2(r.moral)} 分" else "未达标 · ${f2(r.moral)} 分",
                color = if (r.moralOK) Color(0xFF10B981) else Color(0xFFEF4444),
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumCell("理想信念", draft.moral.b1) { draft = draft.copy(moral = draft.moral.copy(b1 = it)) }
            NumCell("公民道德", draft.moral.b2) { draft = draft.copy(moral = draft.moral.copy(b2 = it)) }
            NumCell("法治意识", draft.moral.b3) { draft = draft.copy(moral = draft.moral.copy(b3 = it)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumCell("加分", draft.moral.add) { draft = draft.copy(moral = draft.moral.copy(add = it)) }
            NumCell("扣分", draft.moral.sub) { draft = draft.copy(moral = draft.moral.copy(sub = it)) }
        }
        ReadRow("基础分合计", fn(r.mb), "分")
        ReadRow("德育得分", f2(r.moral), "分", valueColor = if (r.moralOK) Color(0xFF10B981) else Color(0xFFEF4444))
        ReadRow("是否达标", if (r.moralOK) "达标" else "不达标（综测将不达标）", "", valueColor = if (r.moralOK) Color(0xFF10B981) else Color(0xFFEF4444))
    }

    // —— 智育（课程行紧凑展示，点行展开编辑） ——
    CollapsiblePanelCard(
        "智育（学业）",
        "占总分 ${eff.w.aca}% · 系统按算术平均",
        Color(0xFF10B981),
        defaultExpanded = true,
        summary = {
            Text(
                "${r.rows} 门 · 算术平均 ${f2(r.arith)} 分",
                color = InkGray, fontSize = 12.sp,
            )
        },
    ) {
        var expandedCourses by remember { mutableStateOf(emptySet<Int>()) }
        var showAllCourses by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeChip("算术平均", draft.acaMode == "arith") { draft = draft.copy(acaMode = "arith") }
            ModeChip("加权平均", draft.acaMode == "weight") { draft = draft.copy(acaMode = "weight") }
        }
        Spacer(Modifier.height(2.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val shown = if (showAllCourses) draft.courses else draft.courses.take(6)
            shown.forEachIndexed { idx, c ->
                val editing = idx in expandedCourses
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (editing) Color.Gray.copy(alpha = 0.06f) else Color.Transparent),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedCourses = if (editing) expandedCourses - idx else expandedCourses + idx
                            }
                            .padding(vertical = 7.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("${idx + 1}", color = InkGray, fontSize = 11.sp, modifier = Modifier.width(16.dp))
                        Text(
                            c.name.ifBlank { "未命名课程" },
                            color = InkDark, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (c.score.isBlank()) "—" else "${c.score} 分",
                            color = Color(0xFF10B981), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${c.credit.ifBlank { "0" }} 学分",
                            color = InkGray, fontSize = 11.sp,
                        )
                        Text(if (editing) "▴" else "▾", color = InkGray, fontSize = 12.sp)
                    }
                    if (editing) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 22.dp, end = 4.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TextField(
                                value = c.name,
                                onValueChange = { v -> draft = draft.copy(courses = draft.courses.toMutableList().also { it[idx] = c.copy(name = v) }) },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("课程名", fontSize = 12.sp, color = InkGray) },
                                singleLine = true, colors = tfColors(),
                                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                            )
                            TextField(
                                value = c.score,
                                onValueChange = { v -> draft = draft.copy(courses = draft.courses.toMutableList().also { it[idx] = c.copy(score = v) }) },
                                modifier = Modifier.width(74.dp),
                                placeholder = { Text("成绩", fontSize = 12.sp, color = InkGray) },
                                singleLine = true, colors = tfColors(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
                            )
                            TextField(
                                value = c.credit,
                                onValueChange = { v -> draft = draft.copy(courses = draft.courses.toMutableList().also { it[idx] = c.copy(credit = v) }) },
                                modifier = Modifier.width(58.dp),
                                placeholder = { Text("学分", fontSize = 12.sp, color = InkGray) },
                                singleLine = true, colors = tfColors(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
                            )
                            TextButton(
                                onClick = {
                                    draft = draft.copy(courses = draft.courses.toMutableList().also { it.removeAt(idx) })
                                    expandedCourses = emptySet()
                                },
                                contentPadding = PaddingValues(0.dp),
                            ) { Text("✕", color = Color(0xFFEF4444), fontSize = 16.sp) }
                        }
                    }
                }
                if (idx < shown.lastIndex) HorizontalDivider(color = Color.Gray.copy(alpha = 0.12f))
            }
            if (draft.courses.isEmpty()) {
                Text("尚未录入课程，点下方按钮添加", color = InkGray, fontSize = 12.sp)
            }
            if (draft.courses.size > 6) {
                TextButton(onClick = { showAllCourses = !showAllCourses }, contentPadding = PaddingValues(0.dp)) {
                    Text(
                        if (showAllCourses) "收起（只看前 6 门）" else "展开全部 ${draft.courses.size} 门",
                        color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    val newIndex = draft.courses.size
                    draft = draft.copy(courses = draft.courses + CourseRow())
                    expandedCourses = expandedCourses + newIndex
                },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF10B981)),
            ) { Text("＋ 添加课程") }
        }
        ReadRow("课程门数", "${r.rows}", "门")
        ReadRow("算术平均", f2(r.arith), "分")
        ReadRow("加权平均", f2(r.weight), "分")
        ReadRow("最低分", f2(r.minV), "分", valueColor = if (r.minV < line.fail && r.rows > 0) Color(0xFFEF4444) else InkDark)
        ReadRow("不及格", "${r.fail}", "门", valueColor = if (r.fail > 0) Color(0xFFEF4444) else InkDark)
    }

    // —— 发展 ——
    // 联动：发展素质的「二课学分」「体测成绩」与毕业要求明细共用一份数据，一个按钮同时同步
    val erkeStore = remember(context) { ErkeGradeStore(context) }
    val tizhiStore = remember(context) { TizhiGradeStore(context) }
    var syncingErke by remember { mutableStateOf(false) }
    CollapsiblePanelCard(
        "发展素质",
        "占总分 ${eff.w.dev}% · A×${eff.w.a}% B×${eff.w.b}% C×${eff.w.c}%",
        Color(0xFFF59E0B),
        defaultExpanded = true,
        summary = {
            Text("发展得分 ${f2(r.dev)} 分", color = Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumCell("二课学分", draft.dev.a) { draft = draft.copy(dev = draft.dev.copy(a = it)) }
            NumCell("体测成绩", draft.dev.b) { draft = draft.copy(dev = draft.dev.copy(b = it)) }
            NumCell("宿舍均分", draft.dev.c) { draft = draft.copy(dev = draft.dev.copy(c = it)) }
        }
        OutlinedButton(
            onClick = {
                if (syncingErke) return@OutlinedButton
                syncingErke = true
                scope.launch {
                    val credits = runCatching {
                        withContext(Dispatchers.IO) { erkeStore.credits.first() }
                    }.getOrNull()
                    val tizhi = runCatching {
                        withContext(Dispatchers.IO) { tizhiStore.input.first() }
                    }.getOrNull()?.let { evaluateTizhi(it) }
                    val tizhiReady = tizhi != null && tizhi.filledCount > 0
                    if (credits == null && !tizhiReady) {
                        Toast.makeText(context, "未读取到二课或体测数据，请先在对应工具录入", Toast.LENGTH_SHORT).show()
                    } else {
                        fun text(v: Double) = if (v <= 0.0) "" else fn(v)
                        draft = draft.copy(
                            dev = draft.dev.copy(
                                a = credits?.total ?: draft.dev.a,
                                b = if (tizhiReady) tizhi!!.total else draft.dev.b,
                            ),
                            e42 = if (credits != null) E42Credits(
                                thought = text(credits.thought),
                                work = text(credits.work),
                                volunteer = text(credits.volunteer),
                                culture = text(credits.sports),
                                innovation = text(credits.innovation),
                                skill = text(credits.skill),
                                other = text(credits.other),
                            ) else draft.e42,
                        )
                        val msg = when {
                            credits != null && tizhiReady -> "已同步二课学分与体测成绩"
                            credits != null -> "已同步二课学分（体测暂无数据）"
                            else -> "已同步体测成绩（二课暂无数据）"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                    syncingErke = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF59E0B)),
        ) { Text(if (syncingErke) "同步中…" else "同步二课与体测成绩", fontSize = 12.sp) }
        Text(
            if (e42r.allOK) "毕业要求已达标 · 二课总学分 ${fn(e42r.total)}"
            else "毕业要求未达标 · 二课总学分 ${fn(e42r.total)}",
            color = if (e42r.allOK) Color(0xFF10B981) else Color(0xFFB45309),
            fontSize = 11.sp,
        )
        ReadRow("A 项得分", f2(r.A), "（学分×${fn(eff.devMult)}）")
        ReadRow("发展原始合计", f2(r.devRaw), "分")
        ReadRow("发展得分", f2(r.dev), "分（封顶${fn(eff.devCap)}）", valueColor = Color(0xFFF59E0B))
    }

    Spacer(Modifier.height(8.dp))
    Text(
        "参数可在「我的 → 综测规则参数」调整，结果仅供参考。",
        color = InkGray, fontSize = 11.sp,
    )

    // —— 教务校验结果底部表 ——
    verifyReport?.let { report ->
        ModalBottomSheet(
            onDismissRequest = { verifyReport = null },
            sheetState = sheetState,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("教务系统成绩校验", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkDark)
                val total = report.matched + report.mismatches.size
                Text(
                    "已比对 $total 门 · 一致 ${report.matched} · 不一致 ${report.mismatches.size} · 教务独存 ${report.eduOnly.size} · 未出分/未匹配 ${report.userOnly.size}",
                    color = InkGray, fontSize = 12.sp,
                )

                val importable = report.mismatches.size + report.eduOnly.size
                if (importable > 0) {
                    OutlinedButton(
                        onClick = { pendingImportAll = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF0EA5E9)),
                    ) {
                        Text("一键导入全部教务成绩（$importable 门）")
                    }
                    Text(
                        "覆盖 ${report.mismatches.size} 门不一致成绩，补录 ${report.eduOnly.size} 门教务独有课程；导入后仍可逐门编辑。",
                        color = InkGray, fontSize = 11.sp,
                    )
                }

                if (report.mismatches.isNotEmpty()) {
                    Text("不一致（可覆盖为教务成绩）", color = Color(0xFFB45309), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    report.mismatches.forEach { m ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(m.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = InkDark, maxLines = 1)
                                val u = m.userScore?.let { fn(it) } ?: "未填"
                                Text("你录 $u 分 ｜ 教务 ${fn(m.eduScore)} 分", color = InkGray, fontSize = 11.sp)
                            }
                            TextButton(onClick = { pendingOverwrite = m }) { Text("覆盖", color = Color(0xFF0EA5E9)) }
                        }
                        HorizontalDivider(color = Color.Gray.copy(alpha = 0.15f))
                    }
                } else if (report.matched > 0 && report.eduOnly.isEmpty() && report.userOnly.isEmpty()) {
                    Text("✓ 你录入的课程成绩与教务系统完全一致。", color = Color(0xFF047857), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                if (report.eduOnly.isNotEmpty()) {
                    Text("教务有、你未录入（请自行核对是否需补录）", color = Color(0xFFB45309), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    report.eduOnly.forEach { e ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(e.name, fontSize = 12.sp, color = InkDark)
                            Text("${fn(e.score)} 分 · ${fn(e.credit)} 学分", fontSize = 12.sp, color = InkGray)
                        }
                    }
                }
                if (report.userOnly.isNotEmpty()) {
                    Text("你已录入、教务未查到（可能未出分 / 非本学期 / 名称不一致）", color = InkGray, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    report.userOnly.forEach { Text("· $it", fontSize = 12.sp, color = InkGray) }
                    val codeCount = report.userOnly.count { isCourseCode(it) }
                    if (codeCount > 0) {
                        OutlinedButton(
                            onClick = { pendingCleanCodes = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB45309)),
                        ) { Text("清理 $codeCount 门课程代码条目") }
                        Text("这些条目只有课程代码、没有课程名称，通常是旧版导入残留；清理后保留名称正常的课程。", color = InkGray, fontSize = 11.sp)
                    }
                }
                Text("以上比对仅供参考，最终成绩以校方教务系统为准。", color = InkGray, fontSize = 11.sp)
            }
        }
    }

    // —— 一键导入全部教务成绩 ——
    pendingImportAll.let { open ->
        if (!open) return@let
        val report = verifyReport ?: return@let
        AlertDialog(
            onDismissRequest = { pendingImportAll = false },
            title = { Text("一键导入教务成绩", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "将覆盖 ${report.mismatches.size} 门不一致成绩，并新增 ${report.eduOnly.size} 门教务独有课程。" +
                        "你已录入但教务暂未查到的课程会保留。导入结果可继续手动编辑。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val rows = draft.courses.toMutableList()
                    report.mismatches.forEach { m ->
                        if (m.courseIndex in rows.indices) {
                            rows[m.courseIndex] = rows[m.courseIndex].copy(
                                score = fn(m.eduScore),
                                credit = if (m.eduCredit > 0) fn(m.eduCredit) else rows[m.courseIndex].credit,
                            )
                        }
                    }
                    report.eduOnly.forEach { e ->
                        rows += CourseRow(
                            name = e.name,
                            score = fn(e.score),
                            credit = if (e.credit > 0) fn(e.credit) else "",
                        )
                    }
                    draft = draft.copy(courses = rows)
                    pendingImportAll = false
                    verifyTranscript?.let { verifyReport = GradeVerifier.compare(draft.courses, it) }
                    Toast.makeText(
                        context,
                        "已导入 ${report.mismatches.size + report.eduOnly.size} 门教务成绩，可继续编辑",
                        Toast.LENGTH_SHORT,
                    ).show()
                }) { Text("确认导入", color = Color(0xFF0EA5E9)) }
            },
            dismissButton = { TextButton(onClick = { pendingImportAll = false }) { Text("取消") } },
        )
    }

    // —— 清理旧版课程代码条目 ——
    if (pendingCleanCodes) {
        val codeNames = verifyReport?.userOnly?.filter { isCourseCode(it) }.orEmpty()
        AlertDialog(
            onDismissRequest = { pendingCleanCodes = false },
            title = { Text("清理课程代码条目", fontWeight = FontWeight.Bold) },
            text = { Text("将移除 ${codeNames.size} 门只有课程代码的旧课程，名称正常的课程不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    draft = draft.copy(courses = draft.courses.filterNot { isCourseCode(it.name) })
                    pendingCleanCodes = false
                    verifyTranscript?.let { verifyReport = GradeVerifier.compare(draft.courses, it) }
                    Toast.makeText(context, "已清理 ${codeNames.size} 门课程代码条目", Toast.LENGTH_SHORT).show()
                }) { Text("确认清理", color = Color(0xFFB45309)) }
            },
            dismissButton = { TextButton(onClick = { pendingCleanCodes = false }) { Text("取消") } },
        )
    }

    // —— 单条覆盖确认 ——
    pendingOverwrite?.let { m ->
        AlertDialog(
            onDismissRequest = { pendingOverwrite = null },
            title = { Text("覆盖成绩", fontWeight = FontWeight.Bold) },
            text = { Text("将《${m.name}》成绩由 ${m.userScore?.let { fn(it) } ?: "未填"} 覆盖为教务的 ${fn(m.eduScore)} 分？") },
            confirmButton = {
                TextButton(onClick = {
                    val idx = m.courseIndex
                    draft = draft.copy(courses = draft.courses.toMutableList().also {
                        if (idx in it.indices) it[idx] = it[idx].copy(score = m.eduScore.toString(), credit = m.eduCredit.toString())
                    })
                    pendingOverwrite = null
                    verifyTranscript?.let { verifyReport = GradeVerifier.compare(draft.courses, it) }
                }) { Text("确认覆盖", color = Color(0xFF0EA5E9)) }
            },
            dismissButton = { TextButton(onClick = { pendingOverwrite = null }) { Text("取消") } },
        )
    }
}

/* ---------- 小工具组件 ---------- */

/** 可折叠卡片：点击标题行展开/收起，收起时用 summary 展示关键结果。 */
@Composable
private fun CollapsiblePanelCard(
    title: String,
    subtitle: String,
    accent: Color,
    defaultExpanded: Boolean = true,
    summary: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(defaultExpanded) }
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = InkGray, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            if (!expanded) summary()
            Text(if (expanded) "▴" else "▾", color = InkGray, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp))
        }
        if (expanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun RowScope.NumCell(label: String, value: Double, onChange: (Double) -> Unit) {
    // 文本独立于数值状态：直接回写 Double 会在输入 "85." 的瞬间被解析成 0，导致小数点无法录入
    var text by remember { mutableStateOf(fn(value)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) { if (!focused) text = fn(value) }
    Column(Modifier.weight(1f)) {
        Text(label, color = InkGray, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        TextField(
            value = text,
            onValueChange = { raw ->
                val filtered = sanitizeDecimal(raw)
                text = filtered
                // 末尾是小数点时先不解析，等继续输入或失焦
                if (!filtered.endsWith(".")) filtered.toDoubleOrNull()?.let(onChange)
            },
            singleLine = true, modifier = Modifier.fillMaxWidth()
                .onFocusChanged { st ->
                    if (focused && !st.isFocused) {
                        val d = text.toDoubleOrNull() ?: 0.0
                        onChange(d)
                        text = fn(d)
                    }
                    focused = st.isFocused
                },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors = tfColors(),
            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
        )
    }
}

/** 判断是否为「课程代码」式名称：仅 ASCII 字母数字/短横线，同时含字母与数字，无中文。 */
private fun isCourseCode(name: String): Boolean {
    val s = name.trim()
    if (s.length !in 5..24) return false
    if (!s.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }) return false
    return s.any { it in '0'..'9' } && s.any { it in 'A'..'Z' || it in 'a'..'z' }
}

/** 只保留数字与一个小数点，兼容中文输入法的句号，最多两位小数。 */
private fun sanitizeDecimal(raw: String): String {
    val sb = StringBuilder()
    var dotUsed = false
    var decimals = 0
    for (ch in raw) {
        when {
            ch.isDigit() -> {
                if (!dotUsed) sb.append(ch)
                else if (decimals < 2) { sb.append(ch); decimals++ }
            }
            (ch == '.' || ch == '。') && !dotUsed -> {
                if (sb.isEmpty()) sb.append('0')
                sb.append('.'); dotUsed = true
            }
        }
        if (sb.length > 8) break
    }
    return sb.toString()
}

@Composable
private fun RowScope.ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) Color(0xFF10B981) else Color.Gray.copy(alpha = 0.12f)
    Box(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) Color.White else InkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun ReadRow(label: String, value: String, suffix: String = "", valueColor: Color = InkDark) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = InkGray, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            if (suffix.isNotBlank()) Text(suffix, color = InkGray, fontSize = 11.sp, modifier = Modifier.padding(start = 2.dp, bottom = 1.dp))
        }
    }
}

@Composable
private fun CompositionBar(r: ComprehensiveResult, w: Weights) {
    val parts = listOf(
        Triple("德育", r.moral * w.moral / 100.0, Color(0xFF3B82F6)),
        Triple("智育", r.aca * w.aca / 100.0, Color(0xFF10B981)),
        Triple("发展", r.dev * w.dev / 100.0, Color(0xFFF59E0B)),
    )
    // 只渲染贡献为正的段：未录课程 / 未填发展分时贡献为 0，weight(0f) 会直接抛 IllegalArgumentException
    val positive = parts.filter { it.second > 0 }
    if (positive.isNotEmpty()) {
        val total = positive.sumOf { it.second }
        Row(
            Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color.Gray.copy(alpha = 0.12f)),
        ) {
            positive.forEach { (_, v, color) ->
                Box(Modifier.fillMaxHeight().weight((v / total).toFloat()).background(color))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        parts.forEach { (name, _, color) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                Text(name, color = InkGray, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun tfColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = BrandGreen,
    unfocusedIndicatorColor = Color.Gray.copy(alpha = 0.3f),
    focusedTextColor = InkDark,
    unfocusedTextColor = InkDark,
)

private fun gradeColor(grade: String): Color = when (grade) {
    "优秀" -> Color(0xFF10B981)
    "良好" -> Color(0xFF3B82F6)
    "合格" -> Color(0xFFF59E0B)
    "不合格", "不达标" -> Color(0xFFEF4444)
    else -> Color.Gray
}

private fun deltaText(r: ComprehensiveResult, line: GradeLines): String = when (r.grade) {
    "优秀" -> "已是优秀，保持住就好！"
    "良好" -> "距「优秀」还差 ${f2(line.exc - r.total)} 分"
    "合格" -> "距「良好」还差 ${f2(line.good - r.total)} 分"
    "不合格" -> "距「合格」还差 ${f2(line.pass - r.total)} 分"
    "不达标" -> if (r.moralOK) "存在一票否决情形" else "德育未达标（${f2(line.moral - r.moral)} 分）"
    else -> ""
}
