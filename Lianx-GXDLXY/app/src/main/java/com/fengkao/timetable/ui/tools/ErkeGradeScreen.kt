package com.fengkao.timetable.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.data.erke.ErkeCredits
import com.fengkao.timetable.data.erke.ErkeModule
import com.fengkao.timetable.data.erke.calcErke
import com.fengkao.timetable.data.erke.fmtCredit
import com.fengkao.timetable.data.local.ErkeGradeStore
import com.fengkao.timetable.ui.profile.SettingsHint
import com.fengkao.timetable.ui.profile.SettingsSection
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/** 七类学分录入顺序，与 [ErkeCredits] 字段一一对应。 */
private val ERKE_MODULES = listOf("思想成长", "工作实践", "志愿公益", "文艺体育", "创新创业", "职业技能", "其他")

/**
 * 二课成绩评级：按“第二课堂成绩单”制度（桂电职院〔2025〕213 号）手动录入七类学分，
 * 计算 4+2 达标、等级与教务换算分。信息按“总览 → 达标 → 录入”紧凑排布。
 */
@Composable
internal fun ErkeGradeScreen() {
    val context = LocalContext.current
    val store = remember(context) { ErkeGradeStore(context) }
    val saved by store.credits.collectAsState(initial = null)
    var texts by remember { mutableStateOf(List(ERKE_MODULES.size) { "" }) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(saved) {
        val s = saved ?: return@LaunchedEffect
        if (!loaded) {
            texts = listOf(s.thought, s.work, s.volunteer, s.sports, s.innovation, s.skill, s.other)
                .map { if (it <= 0.0) "" else fmtCredit(it) }
            loaded = true
        }
    }

    val credits = remember(texts) { parseCredits(texts) }

    // 仅在用户修改输入时防抖落盘；读取回填不触发保存，避免把已存数据覆盖成 0
    val scope = rememberCoroutineScope()
    var saveJob by remember { mutableStateOf<Job?>(null) }
    fun persist(newTexts: List<String>) {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(400)
            store.save(parseCredits(newTexts))
        }
    }

    val result = calcErke(credits)
    val accent = when (result.grade) {
        "满分", "优秀" -> Color(0xFFF59E0B)
        "良好" -> Color(0xFF10B981)
        "合格" -> Color(0xFF3B82F6)
        else -> Color(0xFFEF4444)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // —— 总览 + 雷达 ——
        SettingsSection {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("二课总学分", color = InkGray, fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                fmtCredit(result.total),
                                color = accent, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(" 学分", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                result.grade, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accent)
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                            Text(
                                result.converted?.let { "教务 ${fmtCredit(it)} 分" } ?: "未达 6 学分",
                                color = InkGray, fontSize = 11.sp,
                            )
                        }
                    }
                    ModuleRadar(
                        result.modules, accent,
                        Modifier.size(148.dp),
                        labelSize = 8.sp,
                        labelGap = 12.dp,
                    )
                }
                LinearProgressIndicator(
                    progress = { (result.total / 22.0).coerceIn(0.0, 1.0).toFloat() },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.15f),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("6 合格", "12 良好", "16 优秀", "22 满分").forEach {
                        Text(it, color = InkGray, fontSize = 9.5.sp)
                    }
                }
            }
        }

        // —— 4+2 达标（紧凑标签） ——
        SettingsSection("4+2 毕业要求") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RequirementChip("思想 ≥1", credits.thought >= 1.0)
                        RequirementChip("工作 ≥1", credits.work >= 1.0)
                        RequirementChip("志愿 ≥1", credits.volunteer >= 1.0)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RequirementChip("文体 ≥1", credits.sports >= 1.0)
                        RequirementChip("后三类 ≥2", credits.last3Sum >= 2.0)
                        RequirementChip("总计 ≥6", credits.total >= 6.0)
                    }
                }
                Text(
                    if (result.missing.isEmpty()) "✓ 已满足毕业学分要求"
                    else "未达标 ${result.missing.size} 项（对照上方红色标签逐项补齐）",
                    color = if (result.missing.isEmpty()) Color(0xFF10B981) else Color(0xFFB45309),
                    fontSize = 10.5.sp,
                )
            }
        }

        // —— 单列录入：每类学分占一行，便于逐项核对 ——
        SettingsSection("学分录入") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ERKE_MODULES.forEachIndexed { index, name ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            name, color = InkDark, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        CreditField(
                            value = texts[index],
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() || it == '.' }.take(5)
                                if (filtered.count { it == '.' } <= 1) {
                                    val updated = texts.toMutableList().also { it[index] = filtered }
                                    texts = updated
                                    persist(updated)
                                }
                            },
                            modifier = Modifier.width(108.dp),
                        )
                        Text("学分", color = InkGray, fontSize = 10.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                }
                Text("后三类指创新创业、职业技能、其他。", color = InkGray, fontSize = 9.5.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }

        SettingsHint(
            "等级：6 合格 · 12 良好 · 16 优秀 · 22 满分（对应教务 100 分）。\n" +
                "换算：60 +（学分 − 6）÷ 0.4；仅供参考。",
        )
    }
}

/** 文本 → 七类学分（空串按 0 计，范围 0–99）。 */
private fun parseCredits(texts: List<String>): ErkeCredits {
    fun at(index: Int) = texts.getOrNull(index)?.toDoubleOrNull()?.coerceIn(0.0, 99.0) ?: 0.0
    return ErkeCredits(
        thought = at(0), work = at(1), volunteer = at(2), sports = at(3),
        innovation = at(4), skill = at(5), other = at(6),
    )
}

/** 4+2 要求小标签：达标绿色、未达标橙色。 */@Composable
private fun RequirementChip(label: String, ok: Boolean) {
    val color = if (ok) Color(0xFF10B981) else Color(0xFFB45309)
    Row(
        Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.11f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(if (ok) "✓" else "✗", color = color, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

/** 紧凑学分输入框：36dp 高，白底描边，居中显示。 */
@Composable
private fun CreditField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    val shape = RoundedCornerShape(10.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .border(1.dp, InkGray.copy(alpha = 0.28f), shape),
        textStyle = TextStyle(
            fontSize = 14.sp,
            color = InkDark,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Medium,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.Center) {
                if (value.isEmpty()) Text("0", color = InkGray, fontSize = 14.sp)
                innerTextField()
            }
        },
    )
}

/** 七轴雷达图：外圈为当前最高学分参照，填充区域为学分结构。 */
@Composable
private fun ModuleRadar(
    modules: List<ErkeModule>,
    accent: Color,
    modifier: Modifier,
    labelSize: TextUnit = 10.sp,
    labelGap: Dp = 16.dp,
) {
    val axisMax = maxOf(2.0, modules.maxOfOrNull { it.credits } ?: 0.0)
    val labelColor = InkGray.toArgb()
    Canvas(modifier) {
        val n = modules.size
        if (n < 3) return@Canvas
        val center = Offset(size.width / 2f, size.height / 2f)
        val textPx = labelSize.toPx()
        val radius = minOf(size.width, size.height) / 2f - labelGap.toPx() - textPx
        val step = (Math.PI * 2 / n).toFloat()

        fun point(index: Int, r: Float): Offset {
            val angle = (-Math.PI / 2).toFloat() + step * index
            return Offset(center.x + cos(angle) * r, center.y + sin(angle) * r)
        }

        for (ring in 1..2) {
            val path = Path()
            repeat(n) { i ->
                val o = point(i, radius * ring / 2f)
                if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            path.close()
            drawPath(path, color = accent.copy(alpha = 0.16f), style = Stroke(width = 1.dp.toPx()))
        }
        repeat(n) { i ->
            drawLine(accent.copy(alpha = 0.14f), center, point(i, radius), strokeWidth = 1.dp.toPx())
        }
        val data = Path()
        repeat(n) { i ->
            val fraction = (modules[i].credits / axisMax).toFloat().coerceIn(0f, 1f)
            val o = point(i, radius * fraction)
            if (i == 0) data.moveTo(o.x, o.y) else data.lineTo(o.x, o.y)
        }
        data.close()
        drawPath(data, color = accent.copy(alpha = 0.22f))
        drawPath(data, color = accent, style = Stroke(width = 2.dp.toPx()))

        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = textPx
            color = labelColor
        }
        repeat(n) { i ->
            val o = point(i, radius + labelGap.toPx())
            drawContext.canvas.nativeCanvas.drawText(modules[i].name, o.x, o.y + textPx * 0.35f, paint)
        }
    }
}
