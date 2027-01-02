package com.fengkao.timetable.data.tizhi

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.round

/**
 * 体测成绩评级：依据《国家学生体质健康标准（2014 年修订）》与学校 2025 年秋季体测方案。
 * 单项得分查表（100/95/…/10 档），总分 = Σ 单项得分 × 权重，等级按总分划分。
 */
@Serializable
data class TizhiInput(
    val gender: String = "male",      // male / female
    val stage: String = "lower",      // lower = 大一/大二，upper = 大三/大四
    /** 用户是否手动改过标准年级；未改过时按班级年级自动跟随 */
    val stageManual: Boolean = false,
    val heightCm: Double = 0.0,
    val weightKg: Double = 0.0,
    val vitalCapacity: Double = 0.0,  // 肺活量 ml
    val sprint50: Double = 0.0,       // 50 米 秒
    /** 坐位体前屈 cm；null 表示未填写（0 cm 与负值都是合法成绩） */
    val sitReach: Double? = null,
    /** 持久化内部标记：新版保存时为 true，用于区分旧版用 0.0 表示「未填」的缓存 */
    val sitReachRecorded: Boolean = false,
    val jump: Double = 0.0,           // 立定跳远 cm
    val pullUp: Double = 0.0,         // 男引体向上 / 女一分钟仰卧起坐 次
    val enduranceSec: Double = 0.0,   // 耐力跑秒（男 1000 米 / 女 800 米）
    /** 教务体育课成绩，大于 0 时作为体测总分（优先级最高） */
    val overrideScore: Double = 0.0,
    /** 教务来源描述，如「2025-2026-1 体育I」 */
    val overrideSource: String = "",
    /** 手动录入的体测总分，大于 0 时参与总分（大二体育为选修课，一般只公布总分） */
    val manualTotal: Double = 0.0,
)

data class TizhiItem(
    val key: String,
    val name: String,
    val display: String,
    val score: Int,
    val weight: Double,
) {
    val weighted: Double get() = score * weight
}

data class TizhiResult(
    val bmi: Double,
    val bmiScore: Int,
    val items: List<TizhiItem>,
    val total: Double,
    val computedTotal: Double,
    val fromEdu: Boolean,
    val fromManual: Boolean,
    val grade: String,
    val filledCount: Int,
) {
    val belowGraduation: Boolean get() = total < 50.0
    val isComplete: Boolean get() = filledCount == items.size
    /** 总分是否来自成绩记录（教务或手动），此时七项单项得分不参与总分 */
    val fromRecord: Boolean get() = fromEdu || fromManual
}

// —— 评分表：分值 → 达标阈值（从高到低） ——

private val SCORE_STEPS = listOf(100, 95, 90, 85, 80, 78, 76, 74, 72, 70, 68, 66, 64, 62, 60, 50, 40, 30, 20, 10)

private fun table(vararg values: Number): List<Pair<Int, Double>> =
    SCORE_STEPS.zip(values.map { it.toDouble() })

// 分值 78/74/70/66/62 档在引体向上表中为空，仅保留有值档位
private fun partialTable(scoreToValue: Map<Int, Number>): List<Pair<Int, Double>> =
    scoreToValue.entries.sortedByDescending { it.key }.map { it.key to it.value.toDouble() }

private val VITAL_CAPACITY = mapOf(
    "male_lower" to table(5040, 4920, 4800, 4550, 4300, 4180, 4060, 3940, 3820, 3700, 3580, 3460, 3340, 3220, 3100, 2940, 2780, 2620, 2460, 2300),
    "male_upper" to table(5140, 5020, 4900, 4650, 4400, 4280, 4160, 4040, 3920, 3800, 3680, 3560, 3440, 3320, 3200, 3030, 2860, 2690, 2520, 2350),
    "female_lower" to table(3400, 3350, 3300, 3150, 3000, 2900, 2800, 2700, 2600, 2500, 2400, 2300, 2200, 2100, 2000, 1960, 1920, 1880, 1840, 1800),
    "female_upper" to table(3450, 3400, 3350, 3200, 3050, 2950, 2850, 2750, 2650, 2550, 2450, 2350, 2250, 2150, 2050, 2010, 1970, 1930, 1890, 1850),
)

private val SPRINT_50 = mapOf(
    "male_lower" to table(6.7, 6.8, 6.9, 7.0, 7.1, 7.3, 7.5, 7.7, 7.9, 8.1, 8.3, 8.5, 8.7, 8.9, 9.1, 9.3, 9.5, 9.7, 9.9, 10.1),
    "male_upper" to table(6.6, 6.7, 6.8, 6.9, 7.0, 7.2, 7.4, 7.6, 7.8, 8.0, 8.2, 8.4, 8.6, 8.8, 9.0, 9.2, 9.4, 9.6, 9.8, 10.0),
    "female_lower" to table(7.5, 7.6, 7.7, 8.0, 8.3, 8.5, 8.7, 8.9, 9.1, 9.3, 9.5, 9.7, 9.9, 10.1, 10.3, 10.5, 10.7, 10.9, 11.1, 11.3),
    "female_upper" to table(7.4, 7.5, 7.6, 7.9, 8.2, 8.4, 8.6, 8.8, 9.0, 9.2, 9.4, 9.6, 9.8, 10.0, 10.2, 10.4, 10.6, 10.8, 11.0, 11.2),
)

private val SIT_REACH = mapOf(
    "male_lower" to table(24.9, 23.1, 21.3, 19.5, 17.7, 16.3, 14.9, 13.5, 12.1, 10.7, 9.3, 7.9, 6.5, 5.1, 3.7, 2.7, 1.7, 0.7, -0.3, -1.3),
    "male_upper" to table(25.1, 23.3, 21.5, 19.9, 18.2, 16.8, 15.4, 14.0, 12.6, 11.2, 9.8, 8.4, 7.0, 5.6, 4.2, 3.2, 2.2, 1.2, 0.2, -0.8),
    "female_lower" to table(25.8, 24.0, 22.2, 20.6, 19.0, 17.7, 16.4, 15.1, 13.8, 12.5, 11.2, 9.9, 8.6, 7.3, 6.0, 5.2, 4.4, 3.6, 2.8, 2.0),
    "female_upper" to table(26.3, 24.4, 22.4, 21.0, 19.5, 18.2, 16.9, 15.6, 14.3, 13.0, 11.7, 10.4, 9.1, 7.8, 6.5, 5.7, 4.9, 4.1, 3.3, 2.5),
)

private val JUMP = mapOf(
    "male_lower" to table(273, 268, 263, 256, 248, 244, 240, 236, 232, 228, 224, 220, 216, 212, 208, 203, 198, 193, 188, 183),
    "male_upper" to table(275, 270, 265, 258, 250, 246, 242, 238, 234, 230, 226, 222, 218, 214, 210, 205, 200, 195, 190, 185),
    "female_lower" to table(207, 201, 195, 188, 181, 178, 175, 172, 169, 166, 163, 160, 157, 154, 151, 146, 141, 136, 131, 126),
    "female_upper" to table(208, 202, 196, 189, 182, 179, 176, 173, 170, 167, 164, 161, 158, 155, 152, 147, 142, 137, 132, 127),
)

// 男生引体向上仅在 100/95/90/85/80/76/72/68/64/60/50/40/30/20/10 档有标准
private val PULL_UP = mapOf(
    "male_lower" to partialTable(mapOf(100 to 19, 95 to 18, 90 to 17, 85 to 16, 80 to 15, 76 to 14, 72 to 13, 68 to 12, 64 to 11, 60 to 10, 50 to 9, 40 to 8, 30 to 7, 20 to 6, 10 to 5)),
    "male_upper" to partialTable(mapOf(100 to 20, 95 to 19, 90 to 18, 85 to 17, 80 to 16, 76 to 15, 72 to 14, 68 to 13, 64 to 12, 60 to 11, 50 to 10, 40 to 9, 30 to 8, 20 to 7, 10 to 6)),
    "female_lower" to table(56, 54, 52, 49, 46, 44, 42, 40, 38, 36, 34, 32, 30, 28, 26, 24, 22, 20, 18, 16),
    "female_upper" to table(57, 55, 53, 50, 47, 45, 43, 41, 39, 37, 35, 33, 31, 29, 27, 25, 23, 21, 19, 17),
)

// 耐力跑以秒记录
private val ENDURANCE = mapOf(
    "male_lower" to table(197, 202, 207, 214, 222, 227, 232, 237, 242, 247, 252, 257, 262, 267, 272, 292, 312, 332, 352, 372),
    "male_upper" to table(195, 200, 205, 212, 220, 225, 230, 235, 240, 245, 250, 255, 260, 265, 270, 290, 310, 330, 350, 370),
    "female_lower" to table(198, 204, 210, 217, 224, 229, 234, 239, 244, 249, 254, 259, 264, 269, 274, 284, 294, 304, 314, 324),
    "female_upper" to table(196, 202, 208, 215, 222, 227, 232, 237, 242, 247, 252, 257, 262, 267, 272, 282, 292, 302, 312, 322),
)

/** 越大越好：达到第一个阈值即得该档分（阈值可为负，不能把 ≤0 当「未填」早退） */
private fun scoreHigher(value: Double, table: List<Pair<Int, Double>>): Int {
    for ((score, threshold) in table) if (value >= threshold) return score
    return 0
}

/** 解析坐位体前屈输入：空串 / 单独负号 → null（未填）；"0" → 0.0；"-3.5" → -3.5。 */
fun parseSitReach(raw: String): Double? {
    val text = raw.trim()
    if (text.isEmpty() || text == "-" || text == "." || text == "-.") return null
    return text.toDoubleOrNull()
}

/** 越小越好：不大于第一个阈值即得该档分 */
private fun scoreLower(value: Double, table: List<Pair<Int, Double>>): Int {
    if (value <= 0.0) return 0
    for ((score, threshold) in table) if (value <= threshold) return score
    return 0
}

fun bmiOf(heightCm: Double, weightKg: Double): Double {
    if (heightCm <= 0.0 || weightKg <= 0.0) return 0.0
    val m = heightCm / 100.0
    return weightKg / (m * m)
}

/** BMI 单项：正常 100；低体重 / 超重 80；肥胖 60 */
fun bmiScore(bmi: Double, male: Boolean): Int {
    if (bmi <= 0.0) return 0
    val low = if (male) 17.9 else 17.2
    return when {
        bmi < low -> 80
        bmi < 24.0 -> 100
        bmi < 28.0 -> 80
        else -> 60
    }
}

private fun fmt(value: Double, digits: Int = 1): String =
    if (value == value.toLong().toDouble()) value.toLong().toString()
    else String.format(Locale.US, "%.${digits}f", value)

private fun fmtEndurance(sec: Double): String {
    if (sec <= 0.0) return "未填"
    val total = sec.toInt()
    return "${total / 60}′${String.format(Locale.US, "%02d", total % 60)}″"
}

fun evaluateTizhi(input: TizhiInput): TizhiResult {
    val male = input.gender != "female"
    val stageKey = if (input.stage == "upper") "upper" else "lower"
    val key = "${if (male) "male" else "female"}_$stageKey"

    val bmi = bmiOf(input.heightCm, input.weightKg)
    val bmiScoreValue = bmiScore(bmi, male)

    val vitalScore = scoreHigher(input.vitalCapacity, VITAL_CAPACITY.getValue(key))
    val sprintScore = scoreLower(input.sprint50, SPRINT_50.getValue(key))
    val sitScore = input.sitReach?.let { scoreHigher(it, SIT_REACH.getValue(key)) } ?: 0
    val jumpScore = scoreHigher(input.jump, JUMP.getValue(key))
    val pullScore = scoreHigher(input.pullUp, PULL_UP.getValue(key))
    val enduranceScore = scoreLower(input.enduranceSec, ENDURANCE.getValue(key))

    val items = listOf(
        TizhiItem("bmi", "体重指数", if (bmi > 0) fmt(bmi) else "未填", bmiScoreValue, 0.15),
        TizhiItem("vital", "肺活量", if (input.vitalCapacity > 0) "${fmt(input.vitalCapacity, 0)} ml" else "未填", vitalScore, 0.15),
        TizhiItem("sprint", "50 米跑", if (input.sprint50 > 0) "${fmt(input.sprint50)} 秒" else "未填", sprintScore, 0.20),
        TizhiItem("sit", "坐位体前屈", if (input.sitReach != null) "${fmt(input.sitReach)} cm" else "未填", sitScore, 0.10),
        TizhiItem("jump", "立定跳远", if (input.jump > 0) "${fmt(input.jump, 0)} cm" else "未填", jumpScore, 0.10),
        TizhiItem(
            "pull",
            if (male) "引体向上" else "一分钟仰卧起坐",
            if (input.pullUp > 0) "${fmt(input.pullUp, 0)} 次" else "未填",
            pullScore, 0.10,
        ),
        TizhiItem(
            "endurance",
            if (male) "1000 米跑" else "800 米跑",
            fmtEndurance(input.enduranceSec),
            enduranceScore, 0.20,
        ),
    )

    val computedTotal = round(items.sumOf { it.weighted }.coerceIn(0.0, 100.0) * 10.0) / 10.0
    // 总分来源优先级：教务体育课成绩 > 手动录入总分 > 七项加权
    val fromEdu = input.overrideScore > 0.0
    val fromManual = !fromEdu && input.manualTotal > 0.0
    val effective = when {
        fromEdu -> round(input.overrideScore * 10.0) / 10.0
        fromManual -> round(input.manualTotal * 10.0) / 10.0
        else -> computedTotal
    }
    val grade = when {
        effective >= 90.0 -> "优秀"
        effective >= 80.0 -> "良好"
        effective >= 60.0 -> "及格"
        else -> "不及格"
    }
    val filled = items.count { it.display != "未填" }
    return TizhiResult(
        bmi = bmi,
        bmiScore = bmiScoreValue,
        items = items,
        total = effective,
        computedTotal = computedTotal,
        fromEdu = fromEdu,
        fromManual = fromManual,
        grade = grade,
        filledCount = filled,
    )
}
