package com.fengkao.timetable.data.comprehensive

import kotlinx.serialization.Serializable

/**
 * 综合素质测评计算核心（纯 Kotlin，无 Android 依赖，可单元测试）。
 *
 * 规则依据：桂电职院〔2023〕341 号《学生综合素质测评管理规定（2023 年修订）》
 * 及桂电职院学〔2026〕58 号评优条件。计算逻辑与桌面 demo「综测计算器.html」
 * 的 calc() 保持一致，参数（权重 / 等级线 / 达标线）可在状态中覆盖。
 */

@Serializable
internal data class MoralInput(
    val b1: Double = 40.0,  // 理想信念
    val b2: Double = 20.0,  // 公民道德
    val b3: Double = 20.0,  // 法治意识
    val add: Double = 0.0,  // 加分合计
    val sub: Double = 0.0,  // 扣分合计
)

@Serializable
internal data class CourseRow(
    val name: String = "",
    val score: String = "",
    val credit: String = "",
)

@Serializable
internal data class DevInput(
    val a: Double = 0.0,  // 本学年二课学分
    val b: Double = 0.0,  // 体测成绩
    val c: Double = 0.0,  // 宿舍卫生均分
)

@Serializable
data class Weights(
    val moral: Int = 30, val aca: Int = 40, val dev: Int = 30,  // 三大项权重
    val a: Int = 60, val b: Int = 20, val c: Int = 20,           // 发展素质内部 A/B/C 权重
)

@Serializable
data class GradeLines(
    val exc: Double = 85.0,   // 优秀线
    val good: Double = 70.0,  // 良好线
    val pass: Double = 60.0,  // 合格线
    val moral: Double = 80.0, // 德育达标线（低于则综测不达标）
    val fail: Double = 60.0,  // 不及格线
)

@Serializable
internal data class ComprehensiveState(
    val name: String = "",
    val klass: String = "",
    val year: String = "",
    val moral: MoralInput = MoralInput(),
    val courses: List<CourseRow> = emptyList(),
    /** 智育平均口径：arith 算术平均（系统口径）/ weight 加权平均（仅参考） */
    val acaMode: String = "arith",
    /** 处分：none / warn 警告 / serious 严重警告 / demerit 记过及以上 */
    val punish: String = "none",
    /** 一票否决情形（细则二） */
    val veto: Boolean = false,
    val dev: DevInput = DevInput(),
    val w: Weights = Weights(),
    val line: GradeLines = GradeLines(),
    /** 发展 A 项换算倍数：二课学分 × 10 */
    val devMult: Double = 10.0,
    /** 发展素质封顶值 */
    val devCap: Double = 100.0,
    val devCapOn: Boolean = true,
    /** 4+2 毕业学分（到梦空间七类，三年累计） */
    val e42: E42Credits = E42Credits(),
)

internal data class ComprehensiveResult(
    val mb: Double,        // 德育基础分合计
    val moral: Double,
    val moralOK: Boolean,
    val vetoed: Boolean,
    val rows: Int,         // 已录入成绩的课程门数
    val arith: Double,
    val weight: Double,
    val aca: Double,
    val minV: Double,      // 最低分
    val fail: Int,         // 不及格门数
    val A: Double,         // 发展 A 项得分（二课学分 × 10）
    val devRaw: Double,    // 发展原始合计（封顶前）
    val dev: Double,
    val total: Double,
    val grade: String,
    val gradeNote: String,
)

/** 制度默认状态。 */
internal val DEF_COMPREHENSIVE = ComprehensiveState()

/**
 * 综测规则参数（权重 / 等级线 / 达标线 / 发展换算）。
 * 与用户录入数据（ComprehensiveState）分离：参数存于全局设置，可在「设置 → 综测规则参数」调整；
 * 用户录入数据存于综测独立 DataStore。计算时将参数注入后再 calc()。
 */
@Serializable
data class ComprehensiveParams(
    val w: Weights = Weights(),
    val line: GradeLines = GradeLines(),
    /** 发展 A 项换算倍数：二课学分 × 10 */
    val devMult: Double = 10.0,
    /** 发展素质封顶值 */
    val devCap: Double = 100.0,
    val devCapOn: Boolean = true,
)

/** 制度默认参数（桂电职院〔2023〕341 号、桂电职院学〔2026〕58 号口径）。 */
fun defaultComprehensiveParams(): ComprehensiveParams = ComprehensiveParams()

/* ==================== 4+2 毕业学分核对 ==================== */

/**
 * 4+2 毕业学分（到梦空间七类，三年累计）。字符串存储与课程成绩一致，避免输入时光标跳变。
 * 规则依据【二课】桂电职院〔2025〕213号 第十四条：前 4 类各 ≥1、后 3 类合计 ≥2、总计 ≥6。
 */
@Serializable
data class E42Credits(
    val thought: String = "",    // 思想成长
    val work: String = "",       // 工作实践
    val volunteer: String = "",  // 志愿公益
    val culture: String = "",    // 文体活动（制度「文艺体育」）
    val innovation: String = "", // 创新创业
    val skill: String = "",      // 职业技能
    val other: String = "",      // 其他类别（制度「其他」）
)

data class E42Item(val name: String, val value: Double, val ok: Boolean)

data class E42Result(
    val first4: List<E42Item>,
    val last3: List<E42Item>,
    val last3Sum: Double,
    val total: Double,
    val lastOK: Boolean,
    val totalOK: Boolean,
    val allOK: Boolean,
    val miss: List<String>,
)

/** 前 4 必选类（到梦空间名称；文体活动 = 制度「文艺体育」） */
val E42_FIRST4_NAMES = listOf("思想成长", "工作实践", "志愿公益", "文体活动")

/** 后 3 类（其他类别 = 制度「其他」） */
val E42_LAST3_NAMES = listOf("创新创业", "职业技能", "其他类别")

// 制度门槛
private const val E42_REQ_SINGLE = 1.0  // 前 4 类各至少
private const val E42_REQ_LAST3 = 2.0   // 后 3 类合计至少
private const val E42_REQ_TOTAL = 6.0   // 总计至少

/**
 * 4+2 学分核对。各项目不设上限；结果仅供参考，最终以校方审核为准。
 */
internal fun calcE42(e: E42Credits): E42Result {
    fun d(s: String) = s.trim().toDoubleOrNull() ?: 0.0
    val vals = listOf(d(e.thought), d(e.work), d(e.volunteer), d(e.culture), d(e.innovation), d(e.skill), d(e.other))
    val first4 = E42_FIRST4_NAMES.mapIndexed { i, name -> E42Item(name, vals[i], vals[i] >= E42_REQ_SINGLE) }
    val last3 = E42_LAST3_NAMES.mapIndexed { i, name -> E42Item(name, vals[4 + i], false) }
    val last3Sum = last3.sumOf { it.value }
    val total = first4.sumOf { it.value } + last3Sum
    val lastOK = last3Sum >= E42_REQ_LAST3
    val totalOK = total >= E42_REQ_TOTAL
    val allOK = first4.all { it.ok } && lastOK && totalOK
    val miss = mutableListOf<String>()
    first4.forEach { if (!it.ok) miss.add("${it.name} 还差 ${fn(E42_REQ_SINGLE - it.value)} 学分") }
    if (!lastOK) miss.add("后三类合计还差 ${fn(E42_REQ_LAST3 - last3Sum)} 学分")
    if (!totalOK) miss.add("总学分还差 ${fn(E42_REQ_TOTAL - total)} 学分")
    return E42Result(first4, last3, last3Sum, total, lastOK, totalOK, allOK, miss)
}

/** 与 demo 一致的核心计算。 */
internal fun calc(st: ComprehensiveState): ComprehensiveResult {
    // 德育：基础分 ＋ 加分 − 扣分，clamp 0–100
    val mb = st.moral.b1 + st.moral.b2 + st.moral.b3
    val moral = (mb + st.moral.add - st.moral.sub).coerceIn(0.0, 100.0)
    val moralOK = moral >= st.line.moral
    val vetoed = st.veto

    // 智育：逐门录入，算术 / 加权平均
    val rows = st.courses.filter { it.score.isNotBlank() }
    var sum = 0.0
    var cr = 0.0
    var wsum = 0.0
    var minS: Double? = null
    var fail = 0
    rows.forEach { c ->
        val s = c.score.toDoubleOrNull() ?: 0.0
        val k = c.credit.toDoubleOrNull() ?: 0.0
        sum += s
        cr += k
        wsum += s * k
        if (minS == null || s < minS) minS = s
        if (s < st.line.fail) fail++
    }
    val arith = if (rows.isNotEmpty()) sum / rows.size else 0.0
    val weight = if (cr > 0) wsum / cr else 0.0
    val aca = if (st.acaMode == "weight") weight else arith
    val minV = minS ?: 0.0

    // 发展：A×60% ＋ B×20% ＋ C×20%，封顶 100
    val A = st.dev.a * st.devMult
    val B = st.dev.b
    val C = st.dev.c
    val devRaw = A * (st.w.a / 100.0) + B * (st.w.b / 100.0) + C * (st.w.c / 100.0)
    val dev = if (st.devCapOn) minOf(st.devCap, devRaw) else devRaw

    // 总分加权
    val total = moral * (st.w.moral / 100.0) + aca * (st.w.aca / 100.0) + dev * (st.w.dev / 100.0)

    // 等级（含处分 / 一票否决 / 德育达标限制）
    var grade: String
    var gradeNote = ""
    when {
        vetoed -> { grade = "不达标"; gradeNote = "一票否决" }
        !moralOK -> { grade = "不达标"; gradeNote = "德育<${fn(st.line.moral)}" }
        else -> {
            grade = when {
                total >= st.line.exc -> "优秀"
                total >= st.line.good -> "良好"
                total >= st.line.pass -> "合格"
                else -> "不合格"
            }
            // 第五条：警告 / 严重警告 → 不得评定优秀、良好（封顶合格）；记过及以上 → 不合格
            when (st.punish) {
                "demerit" -> { grade = "不合格"; gradeNote = "记过及以上" }
                "warn", "serious" -> {
                    val nm = if (st.punish == "warn") "警告" else "严重警告"
                    if (grade == "优秀" || grade == "良好") {
                        grade = "合格"; gradeNote = "$nm·封顶合格"
                    } else {
                        gradeNote = nm
                    }
                }
            }
        }
    }

    return ComprehensiveResult(
        mb = mb, moral = moral, moralOK = moralOK, vetoed = vetoed,
        rows = rows.size, arith = arith, weight = weight,
        aca = aca, minV = minV, fail = fail,
        A = A, devRaw = devRaw, dev = dev,
        total = total, grade = grade, gradeNote = gradeNote,
    )
}

/** 保留两位小数字符串（用于面板读数）。 */
internal fun f2(v: Double): String = String.format(java.util.Locale.ROOT, "%.2f", v)

/** 整数不显示小数，非整数保留两位（用于等级线 / 学分等提示）。 */
internal fun fn(v: Double): String {
    val rounded = Math.round(v * 100.0) / 100.0
    return if (rounded == rounded.toInt().toDouble()) rounded.toInt().toString() else rounded.toString()
}
