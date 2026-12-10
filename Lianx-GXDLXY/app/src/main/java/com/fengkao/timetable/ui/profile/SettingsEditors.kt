package com.fengkao.timetable.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.saveable.rememberSaveable
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.comprehensive.ComprehensiveParams
import com.fengkao.timetable.data.comprehensive.GradeLines
import com.fengkao.timetable.data.comprehensive.Weights
import com.fengkao.timetable.data.comprehensive.defaultComprehensiveParams
import com.fengkao.timetable.data.comprehensive.fn
import com.fengkao.timetable.ui.MainViewModel
import java.time.LocalDate
import java.time.DayOfWeek
import com.fengkao.timetable.data.model.defaultPeriodTimes
import com.fengkao.timetable.data.model.validPeriodTimes
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.ui.theme.*

private val TIME_REGEX = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ProfileEditors(editor: String?, settings: AppSettings, start: LocalDate, model: MainViewModel, dismiss: () -> Unit) {
    if (editor == "date") {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = start.with(DayOfWeek.MONDAY).toEpochDay() * 86_400_000L,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    LocalDate.ofEpochDay(utcTimeMillis / 86_400_000L).dayOfWeek == DayOfWeek.MONDAY
            },
        )
        DatePickerDialog(onDismissRequest = dismiss, confirmButton = {
            TextButton(onClick = { picker.selectedDateMillis?.let { model.setTermStartEpochDay(it / 86_400_000L) }; dismiss() }) { Text("确定") }
        }, dismissButton = { TextButton(onClick = dismiss) { Text("取消") } }) {
            DatePicker(picker, title = { Text("第一周周一", modifier = Modifier.padding(16.dp), color = InkDark) })
        }
    }
    if (editor == "periods") PeriodEditorDialog(settings.periodTimes(), dismiss) { model.setPeriodTimes(it); dismiss() }
    if (editor == "weeks") {
        var value by rememberSaveable { mutableStateOf(settings.termWeeks.toString()) }
        var error by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = dismiss, title = { Text("学期周数") }, text = {
            OutlinedTextField(value, { value = it; error = false }, singleLine = true, label = { Text("4–30 周") }, isError = error,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), supportingText = { if (error) Text("请输入 4–30 的整数") })
        }, confirmButton = { TextButton(onClick = { val weeks = value.toIntOrNull(); if (weeks != null && weeks in 4..30) { model.setTermWeeks(weeks); dismiss() } else error = true }) { Text("保存") } },
            dismissButton = { TextButton(onClick = dismiss) { Text("取消") } }, containerColor = CardWhite)
    }
    if (editor == "theme") {
        AlertDialog(onDismissRequest = dismiss, title = { Text("外观与皮肤") }, text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                Text("外观", fontSize = 13.sp, color = InkGray, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = ThemeMode.of(settings.themeMode) == mode,
                            onClick = { model.setThemeMode(mode) },
                            label = { Text(mode.label, fontSize = 12.sp) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("柔釉皮肤 · 12 套", fontSize = 13.sp, color = InkGray, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Skins.forEach { skin ->
                        val selected = settings.skinId == skin.id
                        val swatch = Color.hsl(skin.hue, 0.46f * skin.canvasSat, 0.93f)
                        val accent = Color.hsl(skin.accentHue, 0.66f, 0.46f)
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (selected) BrandGreenSoft else CardWhite)
                                .border(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) BrandGreen else Hairline,
                                    RoundedCornerShape(13.dp),
                                )
                                .clickable { model.setSkin(skin.id) }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(2.dp, accent, CircleShape),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(skin.name, fontSize = 12.sp, color = InkDark)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("深色模式下自动套用同色系的深釉配色，无需单独挑选。", fontSize = 11.5.sp, color = InkGray)
            }
        }, confirmButton = { TextButton(onClick = dismiss) { Text("完成") } }, containerColor = CardWhite)
    }
    if (editor == "comprehensive") ComprehensiveParamsEditorDialog(settings.comprehensiveParams, dismiss) {
        model.setComprehensiveParams(it); dismiss()
    }
    if (editor == "syncInterval") {
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("自动更新间隔") },
            text = {
                Column {
                    (1..7).forEach { days ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { model.setSyncIntervalDays(days); dismiss() }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = settings.syncIntervalDays == days,
                                onClick = { model.setSyncIntervalDays(days); dismiss() },
                            )
                            Text("1 次 / $days 天", fontSize = 15.sp, color = InkDark)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = dismiss) { Text("关闭") } },
            containerColor = CardWhite,
        )
    }
}

@Composable
internal fun PeriodEditorDialog(
    initial: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (List<PeriodTime>) -> Unit,
) {
    val periods = remember { initial.sortedBy { it.period } }
    val starts = remember { periods.map { it.startText() }.toMutableStateList() }
    val ends = remember { periods.map { it.endText() }.toMutableStateList() }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("作息时间", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                periods.forEachIndexed { i, p ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("第${p.period}节", fontSize = 13.sp, color = InkMid, modifier = Modifier.width(52.dp))
                        OutlinedTextField(
                            value = starts[i],
                            onValueChange = { starts[i] = it },
                            singleLine = true,
                            modifier = Modifier.width(86.dp),
                            textStyle = MaterialTheme.typography.bodySmall,
                        )
                        Text("  –  ", fontSize = 13.sp, color = InkGray)
                        OutlinedTextField(
                            value = ends[i],
                            onValueChange = { ends[i] = it },
                            singleLine = true,
                            modifier = Modifier.width(86.dp),
                            textStyle = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = mutableListOf<PeriodTime>()
                for ((i, p) in periods.withIndex()) {
                    val sm = TIME_REGEX.matchEntire(starts[i].trim())
                    val em = TIME_REGEX.matchEntire(ends[i].trim())
                    if (sm == null || em == null) {
                        error = "时间格式应为 HH:mm，如 08:00"
                        return@TextButton
                    }
                    parsed += PeriodTime(
                        period = p.period,
                        startHour = sm.groupValues[1].toInt(),
                        startMinute = sm.groupValues[2].toInt(),
                        endHour = em.groupValues[1].toInt(),
                        endMinute = em.groupValues[2].toInt(),
                    )
                }
                if (!validPeriodTimes(parsed)) {
                    error = "每节结束须晚于开始，相邻节次不能重叠"
                    return@TextButton
                }
                onSave(parsed)
            }) { Text("保存", color = BrandGreen) }
        },
        dismissButton = {
            TextButton(onClick = { onSave(defaultPeriodTimes()) }) { Text("恢复默认") }
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        containerColor = CardWhite,
        shape = RoundedCornerShape(20.dp),
    )
}

/* ---------------- 综测规则参数编辑 ---------------- */

@Composable
internal fun ComprehensiveParamsEditorDialog(
    initial: ComprehensiveParams,
    onDismiss: () -> Unit,
    onSave: (ComprehensiveParams) -> Unit,
) {
    var wMoral by remember { mutableStateOf(initial.w.moral.toString()) }
    var wAca by remember { mutableStateOf(initial.w.aca.toString()) }
    var wDev by remember { mutableStateOf(initial.w.dev.toString()) }
    var wA by remember { mutableStateOf(initial.w.a.toString()) }
    var wB by remember { mutableStateOf(initial.w.b.toString()) }
    var wC by remember { mutableStateOf(initial.w.c.toString()) }
    var lExc by remember { mutableStateOf(fn(initial.line.exc)) }
    var lGood by remember { mutableStateOf(fn(initial.line.good)) }
    var lPass by remember { mutableStateOf(fn(initial.line.pass)) }
    var lMoral by remember { mutableStateOf(fn(initial.line.moral)) }
    var lFail by remember { mutableStateOf(fn(initial.line.fail)) }
    var devMult by remember { mutableStateOf(fn(initial.devMult)) }
    var devCap by remember { mutableStateOf(fn(initial.devCap)) }
    var devCapOn by remember { mutableStateOf(initial.devCapOn) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("综测规则参数", fontWeight = FontWeight.SemiBold, color = InkDark) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ParamSectionLabel("三大项权重（合计须 = 100）")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ParamNumField("德育 %", wMoral, { wMoral = it }, Modifier.weight(1f))
                    ParamNumField("智育 %", wAca, { wAca = it }, Modifier.weight(1f))
                    ParamNumField("发展 %", wDev, { wDev = it }, Modifier.weight(1f))
                }
                ParamSectionLabel("发展内部 A/B/C（合计须 = 100）")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ParamNumField("A %", wA, { wA = it }, Modifier.weight(1f))
                    ParamNumField("B %", wB, { wB = it }, Modifier.weight(1f))
                    ParamNumField("C %", wC, { wC = it }, Modifier.weight(1f))
                }
                ParamSectionLabel("等级线（须 优秀 ≥ 良好 ≥ 合格）")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ParamNumField("优秀", lExc, { lExc = it }, Modifier.weight(1f))
                    ParamNumField("良好", lGood, { lGood = it }, Modifier.weight(1f))
                    ParamNumField("合格", lPass, { lPass = it }, Modifier.weight(1f))
                }
                ParamSectionLabel("达标线 / 不及格线")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ParamNumField("德育达标", lMoral, { lMoral = it }, Modifier.weight(1f))
                    ParamNumField("不及格", lFail, { lFail = it }, Modifier.weight(1f))
                }
                ParamSectionLabel("发展换算")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ParamNumField("A 项倍数", devMult, { devMult = it }, Modifier.weight(1f))
                    ParamNumField("封顶值", devCap, { devCap = it }, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("发展得分封顶", color = InkDark, fontSize = 13.sp)
                    Switch(checked = devCapOn, onCheckedChange = { devCapOn = it })
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                Text("修改即时生效，结果仅供参考。", color = InkGray, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                fun i(s: String) = s.trim().toIntOrNull()?.coerceIn(0, 100)
                fun d(s: String) = s.trim().toDoubleOrNull()
                val moral = i(wMoral); val aca = i(wAca); val dev = i(wDev)
                val a = i(wA); val b = i(wB); val c = i(wC)
                val exc = d(lExc); val good = d(lGood); val pass = d(lPass)
                val moralLine = d(lMoral); val fail = d(lFail)
                val mult = d(devMult); val cap = d(devCap)
                if (moral == null || aca == null || dev == null) { error = "权重请输入 0–100 的整数"; return@TextButton }
                if (moral + aca + dev != 100) { error = "三大项权重之和须为 100"; return@TextButton }
                if (a == null || b == null || c == null) { error = "A/B/C 请输入 0–100 的整数"; return@TextButton }
                if (a + b + c != 100) { error = "发展 A/B/C 之和须为 100"; return@TextButton }
                if (exc == null || good == null || pass == null || moralLine == null || fail == null) { error = "等级线请输入数字"; return@TextButton }
                if (!(exc >= good && good >= pass)) { error = "等级线须满足 优秀 ≥ 良好 ≥ 合格"; return@TextButton }
                if (mult == null || cap == null) { error = "发展换算请输入数字"; return@TextButton }
                onSave(
                    ComprehensiveParams(
                        w = Weights(moral, aca, dev, a, b, c),
                        line = GradeLines(exc, good, pass, moralLine, fail),
                        devMult = mult, devCap = cap, devCapOn = devCapOn,
                    ),
                )
            }) { Text("保存", color = BrandGreen) }
        },
        dismissButton = {
            TextButton(onClick = { onSave(defaultComprehensiveParams()) }) { Text("恢复默认") }
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        containerColor = CardWhite,
        shape = RoundedCornerShape(20.dp),
    )
}

@Composable
private fun ParamSectionLabel(text: String) {
    Text(text, color = InkMid, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun ParamNumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = InkGray, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.bodySmall,
        )
    }
}
