package com.fengkao.timetable.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.ui.theme.*
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

internal fun targetGrade(regular: String, weight: String, target: String): String {
    fun parse(value: String) = value.trim().takeIf { it.length <= 10 && it.all { ch -> ch in '0'..'9' || ch == '.' } }
        ?.toBigDecimalOrNull()
    val score = parse(regular) ?: return "输入平时分、平时占比和目标总评"
    val pct = parse(weight) ?: return "输入平时分、平时占比和目标总评"
    val goal = parse(target) ?: return "输入平时分、平时占比和目标总评"
    val full = BigDecimal(100)
    if (listOf(score, pct, goal).any { it < BigDecimal.ZERO || it > full }) return "请输入 0–100 之间的数值"
    val gap = goal.multiply(full).subtract(score.multiply(pct))
    if (gap <= BigDecimal.ZERO) return "目标已达成，期末最低 0 分"
    val remaining = full.subtract(pct)
    if (remaining.signum() == 0 || gap > remaining.multiply(full)) return "按当前权重，期末满分也无法达到目标"
    return "期末至少 ${gap.divide(remaining, 0, RoundingMode.CEILING)} 分"
}

@Composable
internal fun TargetGradeScreen() {
    val haptics = LocalHapticFeedback.current
    var regular by rememberSaveable { mutableIntStateOf(86) }
    var weight by rememberSaveable { mutableIntStateOf(40) }
    var target by rememberSaveable { mutableIntStateOf(85) }

    val finalWeight = (100 - weight).coerceAtLeast(1)
    val neededRaw = (target * 100.0 - regular * weight.toDouble()) / finalWeight
    val needed = neededRaw.coerceAtLeast(0.0)
    val accent = when {
        needed <= 60.0 -> Color(0xFF10B981)
        needed <= 85.0 -> BrandGreen
        needed <= 100.0 -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }
    val verdict = when {
        needed <= 0.0 -> "目标已稳稳达成，期末 0 分也过！"
        needed <= 60.0 -> "稳稳拿捏，正常发挥就过关"
        needed <= 85.0 -> "认真复习完全可以拿下"
        needed <= 100.0 -> "冲刺区间，重点刷往年真题！"
        else -> "超过 100 分了，适当调低一点目标吧"
    }

    val heroShape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), heroShape)
            .padding(vertical = 24.dp, horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("期末卷面最低需考", color = InkGray, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (needed > 100.0) ">100" else String.format(java.util.Locale.ROOT, "%.1f", needed),
                color = accent,
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Text(" 分", color = accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
        }
        Text(
            verdict,
            color = accent,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.13f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }

    val panelShape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(panelShape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), panelShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("当前平时分", color = InkDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("$regular 分", color = BrandGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Slider(
                value = regular.toFloat(),
                onValueChange = { regular = it.roundToInt() },
                valueRange = 40f..100f,
            )
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("平时成绩占比", color = InkDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("$weight%（期末 ${100 - weight}%）", color = BrandGreen, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Slider(
                value = weight.toFloat(),
                onValueChange = { weight = (it / 5f).roundToInt() * 5 },
                valueRange = 10f..60f,
                steps = 9,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("目标总评成绩", color = InkDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("$target 分", color = BrandGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(60, 75, 85, 90).forEach { goal ->
                    val selected = target == goal
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) BrandGreen else Color.Gray.copy(alpha = 0.12f))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                target = goal
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "$goal",
                            color = if (selected) Color.White else InkDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}
