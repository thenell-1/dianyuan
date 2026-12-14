import Foundation

/// 综合素质测评计算核心（纯 Swift，无 UI 依赖，可单元测试）。
/// 规则依据：桂电职院〔2023〕341 号《学生综合素质测评管理规定（2023 年修订）》
/// 及桂电职院学〔2026〕58 号评优条件。计算逻辑与桌面 demo「综测计算器.html」的 calc() 保持一致。

// MARK: - 输入模型

struct MoralInput: Codable, Equatable {
    var b1: Double = 40.0   // 理想信念
    var b2: Double = 20.0   // 公民道德
    var b3: Double = 20.0   // 法治意识
    var add: Double = 0.0   // 加分合计
    var sub: Double = 0.0   // 扣分合计
}

struct CourseRow: Codable, Equatable {
    var name: String = ""
    var score: String = ""
    var credit: String = ""
}

struct DevInput: Codable, Equatable {
    var a: Double = 0.0   // 本学年二课学分
    var b: Double = 0.0   // 体测成绩
    var c: Double = 0.0   // 宿舍卫生均分
}

/// 三大项权重 + 发展素质内部 A/B/C 权重
struct Weights: Codable, Equatable {
    var moral: Int = 30
    var aca: Int = 40
    var dev: Int = 30
    var a: Int = 60
    var b: Int = 20
    var c: Int = 20
}

/// 等级线与达标线
struct GradeLines: Codable, Equatable {
    var exc: Double = 85.0    // 优秀线
    var good: Double = 70.0   // 良好线
    var pass: Double = 60.0   // 合格线
    var moral: Double = 80.0  // 德育达标线（低于则综测不达标）
    var fail: Double = 60.0   // 不及格线
}

/// 综测规则参数（权重/等级线/达标线/发展换算），与用户录入数据分离。
struct ComprehensiveParams: Codable, Equatable {
    var w: Weights = Weights()
    var line: GradeLines = GradeLines()
    var devMult: Double = 10.0   // 发展 A 项换算倍数：二课学分 × 10
    var devCap: Double = 100.0   // 发展素质封顶值
    var devCapOn: Bool = true
}

func defaultComprehensiveParams() -> ComprehensiveParams { ComprehensiveParams() }

/// 用户录入的综测数据
struct ComprehensiveState: Codable, Equatable {
    var name: String = ""
    var klass: String = ""
    var year: String = ""
    var moral: MoralInput = MoralInput()
    var courses: [CourseRow] = []
    var acaMode: String = "arith"   // arith 算术平均 / weight 加权平均
    var punish: String = "none"     // none / warn / serious / demerit
    var veto: Bool = false          // 一票否决
    var dev: DevInput = DevInput()
    var w: Weights = Weights()
    var line: GradeLines = GradeLines()
    var devMult: Double = 10.0
    var devCap: Double = 100.0
    var devCapOn: Bool = true
    var e42: E42Credits = E42Credits()
}

let DEF_COMPREHENSIVE = ComprehensiveState()

/// 综测计算结果
struct ComprehensiveResult {
    let mb: Double        // 德育基础分合计
    let moral: Double
    let moralOK: Bool
    let vetoed: Bool
    let rows: Int         // 已录入成绩的课程门数
    let arith: Double
    let weight: Double
    let aca: Double
    let minV: Double      // 最低分
    let fail: Int         // 不及格门数
    let A: Double         // 发展 A 项得分（二课学分 × 10）
    let devRaw: Double    // 发展原始合计（封顶前）
    let dev: Double
    let total: Double
    let grade: String
    let gradeNote: String
}

// MARK: - 4+2 毕业学分核对

/// 4+2 毕业学分（到梦空间六类，三年累计）。
/// 规则：前 4 类各 ≥1、后 2 类合计 ≥2、总计 ≥6。创新创业属于「其他类别」子项。
struct E42Credits: Codable, Equatable {
    var thought: String = ""     // 思想成长
    var work: String = ""        // 工作实践
    var volunteer: String = ""   // 志愿公益
    var culture: String = ""     // 文体活动
    var skill: String = ""       // 职业技能
    var other: String = ""       // 其他类别（含创新创业）
}

struct E42Item {
    let name: String
    let value: Double
    let ok: Bool
}

struct E42Result {
    let first4: [E42Item]
    let last2: [E42Item]
    let lastSum: Double
    let total: Double
    let lastOK: Bool
    let totalOK: Bool
    let allOK: Bool
    let miss: [String]
}

let E42_FIRST4_NAMES = ["思想成长", "工作实践", "志愿公益", "文体活动"]
let E42_LAST2_NAMES = ["职业技能", "其他类别"]

private let E42_REQ_SINGLE = 1.0
private let E42_REQ_LAST2 = 2.0
private let E42_REQ_TOTAL = 6.0

/// 4+2 学分核对。各项目不设上限；结果仅供参考，最终以校方审核为准。
func calcE42(_ e: E42Credits) -> E42Result {
    func d(_ s: String) -> Double { Double(s.trimmingCharacters(in: .whitespaces)) ?? 0.0 }
    let vals = [d(e.thought), d(e.work), d(e.volunteer), d(e.culture), d(e.skill), d(e.other)]
    let first4 = zip(E42_FIRST4_NAMES, vals).map { E42Item(name: $0.0, value: $0.1, ok: $0.1 >= E42_REQ_SINGLE) }
    let last2 = zip(E42_LAST2_NAMES, [vals[4], vals[5]]).map { E42Item(name: $0.0, value: $0.1, ok: false) }
    let lastSum = last2.reduce(0.0) { $0 + $1.value }
    let total = first4.reduce(0.0) { $0 + $1.value } + lastSum
    let lastOK = lastSum >= E42_REQ_LAST2
    let totalOK = total >= E42_REQ_TOTAL
    let allOK = first4.allSatisfy { $0.ok } && lastOK && totalOK
    var miss: [String] = []
    for it in first4 where !it.ok {
        miss.append("\(it.name) 还差 \(fn(E42_REQ_SINGLE - it.value)) 学分")
    }
    if !lastOK { miss.append("后两类合计还差 \(fn(E42_REQ_LAST2 - lastSum)) 学分") }
    if !totalOK { miss.append("总学分还差 \(fn(E42_REQ_TOTAL - total)) 学分") }
    return E42Result(first4: first4, last2: last2, lastSum: lastSum, total: total,
                     lastOK: lastOK, totalOK: totalOK, allOK: allOK, miss: miss)
}

// MARK: - 核心计算

/// 与 demo 一致的核心计算。
func calc(_ st: ComprehensiveState) -> ComprehensiveResult {
    // 德育：基础分 ＋ 加分 − 扣分，clamp 0–100
    let mb = st.moral.b1 + st.moral.b2 + st.moral.b3
    let moralRaw = mb + st.moral.add - st.moral.sub
    let moral = min(100.0, max(0.0, moralRaw))
    let moralOK = moral >= st.line.moral
    let vetoed = st.veto

    // 智育：逐门录入，算术 / 加权平均
    let rows = st.courses.filter { !$0.score.trimmingCharacters(in: .whitespaces).isEmpty }
    var sum = 0.0, cr = 0.0, wsum = 0.0
    var minS: Double? = nil
    var fail = 0
    for c in rows {
        let s = Double(c.score) ?? 0.0
        let k = Double(c.credit) ?? 0.0
        sum += s
        cr += k
        wsum += s * k
        if minS == nil || s < minS! { minS = s }
        if s < st.line.fail { fail += 1 }
    }
    let arith = !rows.isEmpty ? sum / Double(rows.count) : 0.0
    let weight = cr > 0 ? wsum / cr : 0.0
    let aca = st.acaMode == "weight" ? weight : arith
    let minV = minS ?? 0.0

    // 发展：A×60% ＋ B×20% ＋ C×20%，封顶 100
    let A = st.dev.a * st.devMult
    let B = st.dev.b
    let C = st.dev.c
    let devRaw = A * (Double(st.w.a) / 100.0) + B * (Double(st.w.b) / 100.0) + C * (Double(st.w.c) / 100.0)
    let dev = st.devCapOn ? min(st.devCap, devRaw) : devRaw

    // 总分加权
    let total = moral * (Double(st.w.moral) / 100.0) + aca * (Double(st.w.aca) / 100.0) + dev * (Double(st.w.dev) / 100.0)

    // 等级（含处分 / 一票否决 / 德育达标限制）
    var grade: String
    var gradeNote = ""
    if vetoed {
        grade = "不达标"; gradeNote = "一票否决"
    } else if !moralOK {
        grade = "不达标"; gradeNote = "德育<\(fn(st.line.moral))"
    } else {
        switch total {
        case let t where t >= st.line.exc: grade = "优秀"
        case let t where t >= st.line.good: grade = "良好"
        case let t where t >= st.line.pass: grade = "合格"
        default: grade = "不合格"
        }
        // 警告 / 严重警告 → 不得评定优秀、良好（封顶合格）；记过及以上 → 不合格
        switch st.punish {
        case "demerit":
            grade = "不合格"; gradeNote = "记过及以上"
        case "warn", "serious":
            let nm = st.punish == "warn" ? "警告" : "严重警告"
            if grade == "优秀" || grade == "良好" {
                grade = "合格"; gradeNote = "\(nm)·封顶合格"
            } else {
                gradeNote = nm
            }
        default: break
        }
    }

    return ComprehensiveResult(
        mb: mb, moral: moral, moralOK: moralOK, vetoed: vetoed,
        rows: rows.count, arith: arith, weight: weight,
        aca: aca, minV: minV, fail: fail,
        A: A, devRaw: devRaw, dev: dev,
        total: total, grade: grade, gradeNote: gradeNote
    )
}

/// 保留两位小数字符串（用于面板读数）。
func f2(_ v: Double) -> String {
    String(format: "%.2f", locale: Locale(identifier: "en_US_POSIX"), v)
}

/// 整数不显示小数，非整数保留两位（用于等级线 / 学分等提示）。
func fn(_ v: Double) -> String {
    let rounded = (v * 100.0).rounded(.toNearestOrAwayFromZero) / 100.0
    return rounded == rounded.rounded(.towardZero) ? String(Int(rounded)) : String(rounded)
}
