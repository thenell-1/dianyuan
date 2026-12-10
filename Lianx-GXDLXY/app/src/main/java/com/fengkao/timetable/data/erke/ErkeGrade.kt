package com.fengkao.timetable.data.erke

/**
 * 第二课堂七类学分（《广西电力职业技术学院“第二课堂成绩单”制度实施办法》桂电职院〔2025〕213 号）。
 * 毕业要求采取“4+2”模式：思想成长、工作实践、志愿公益、文艺体育各 ≥1 学分，
 * 创新创业、职业技能、其他合计 ≥2 学分，总计 ≥6 学分。
 */
data class ErkeCredits(
    val thought: Double = 0.0,
    val work: Double = 0.0,
    val volunteer: Double = 0.0,
    val sports: Double = 0.0,
    val innovation: Double = 0.0,
    val skill: Double = 0.0,
    val other: Double = 0.0,
) {
    val first4: List<Double> get() = listOf(thought, work, volunteer, sports)
    val last3: List<Double> get() = listOf(innovation, skill, other)
    val last3Sum: Double get() = last3.sum()
    val total: Double get() = first4.sum() + last3Sum
}

/** 雷达图与模块列表用：单个模块及其学分。 */
data class ErkeModule(val name: String, val credits: Double)

data class ErkeResult(
    val total: Double,
    val last3Sum: Double,
    val grade: String,
    val gradeHint: String,
    /** 教务系统换算分；未达 6 学分时为 null。 */
    val converted: Double?,
    val missing: List<String>,
    val fourTwoOk: Boolean,
    val modules: List<ErkeModule>,
)

/** 学分换算公式：60 +（学分 - 6）÷ 0.4；22 学分及以上按 100 分计。 */
fun erkeConvertedScore(total: Double): Double = (60.0 + (total - 6.0) / 0.4).coerceAtMost(100.0)

/** 学分保留一位小数，整数不显示“.0”。 */
fun fmtCredit(value: Double): String {
    val rounded = Math.round(value * 10.0) / 10.0
    return if (rounded == Math.floor(rounded)) rounded.toInt().toString() else rounded.toString()
}

fun calcErke(credits: ErkeCredits): ErkeResult {
    val first4Names = listOf("思想成长", "工作实践", "志愿公益", "文艺体育")
    val missing = buildList {
        first4Names.forEachIndexed { index, name ->
            val gap = 1.0 - credits.first4[index]
            if (gap > 0.0001) add("$name 还差 ${fmtCredit(gap)} 学分")
        }
        if (credits.last3Sum < 2.0) add("创新创业/职业技能/其他 合计还差 ${fmtCredit(2.0 - credits.last3Sum)} 学分")
        if (credits.total < 6.0) add("总学分还差 ${fmtCredit(6.0 - credits.total)} 学分")
    }
    val grade: String
    val hint: String
    when {
        credits.total >= 22.0 -> { grade = "满分"; hint = "22 学分及以上" }
        credits.total >= 16.0 -> { grade = "优秀"; hint = "16 学分及以上" }
        credits.total >= 12.0 -> { grade = "良好"; hint = "12 学分及以上" }
        credits.total >= 6.0 -> { grade = "合格"; hint = "6 学分及以上" }
        else -> { grade = "不合格"; hint = "低于 6 学分" }
    }
    return ErkeResult(
        total = credits.total,
        last3Sum = credits.last3Sum,
        grade = grade,
        gradeHint = hint,
        converted = if (credits.total >= 6.0) erkeConvertedScore(credits.total) else null,
        missing = missing,
        fourTwoOk = missing.isEmpty(),
        modules = listOf(
            ErkeModule("思想成长", credits.thought),
            ErkeModule("工作实践", credits.work),
            ErkeModule("志愿公益", credits.volunteer),
            ErkeModule("文艺体育", credits.sports),
            ErkeModule("创新创业", credits.innovation),
            ErkeModule("职业技能", credits.skill),
            ErkeModule("其他", credits.other),
        ),
    )
}
