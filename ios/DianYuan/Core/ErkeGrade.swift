import Foundation

/// 第二课堂六类学分，类别与「到梦空间」统计口径一致
/// （《广西电力职业技术学院"第二课堂成绩单"制度实施办法》桂电职院〔2025〕213 号）。
/// 其中「创新创业」属于「其他类别」的子项，不单独成类。
/// 毕业要求「4+2」模式：思想成长、工作实践、志愿公益、文体活动各 ≥1 学分，
/// 职业技能、其他类别合计 ≥2 学分，总计 ≥6 学分。

struct ErkeCredits: Codable, Equatable {
    var thought: Double = 0.0
    var work: Double = 0.0
    var volunteer: Double = 0.0
    var sports: Double = 0.0
    var skill: Double = 0.0
    var other: Double = 0.0

    var first4: [Double] { [thought, work, volunteer, sports] }
    var last2: [Double] { [skill, other] }
    var lastSum: Double { last2.reduce(0, +) }
    var total: Double { first4.reduce(0, +) + lastSum }
}

/// 雷达图与模块列表用：单个模块及其学分
struct ErkeModule {
    let name: String
    let credits: Double
}

struct ErkeResult {
    let total: Double
    let lastSum: Double
    let grade: String
    let gradeHint: String
    /// 教务系统换算分；未达 6 学分时为 nil
    let converted: Double?
    let missing: [String]
    let fourTwoOk: Bool
    let modules: [ErkeModule]
}

/// 学分换算公式：60 +（学分 - 6）÷ 0.4；22 学分及以上按 100 分计。
func erkeConvertedScore(_ total: Double) -> Double {
    min(100.0, 60.0 + (total - 6.0) / 0.4)
}

/// 学分保留一位小数，整数不显示「.0」。
func fmtCredit(_ value: Double) -> String {
    let rounded = (value * 10.0).rounded(.toNearestOrAwayFromZero) / 10.0
    return rounded == rounded.rounded(.towardZero) ? String(Int(rounded)) : String(rounded)
}

func calcErke(_ credits: ErkeCredits) -> ErkeResult {
    let first4Names = ["思想成长", "工作实践", "志愿公益", "文体活动"]
    var missing: [String] = []
    for (index, name) in first4Names.enumerated() {
        let gap = 1.0 - credits.first4[index]
        if gap > 0.0001 {
            missing.append("\(name) 还差 \(fmtCredit(gap)) 学分")
        }
    }
    if credits.lastSum < 2.0 {
        missing.append("职业技能/其他类别 合计还差 \(fmtCredit(2.0 - credits.lastSum)) 学分")
    }
    if credits.total < 6.0 {
        missing.append("总学分还差 \(fmtCredit(6.0 - credits.total)) 学分")
    }

    let grade: String
    let hint: String
    switch credits.total {
    case let t where t >= 22.0: grade = "满分"; hint = "22 学分及以上"
    case let t where t >= 16.0: grade = "优秀"; hint = "16 学分及以上"
    case let t where t >= 12.0: grade = "良好"; hint = "12 学分及以上"
    case let t where t >= 6.0: grade = "合格"; hint = "6 学分及以上"
    default: grade = "不合格"; hint = "低于 6 学分"
    }

    return ErkeResult(
        total: credits.total,
        lastSum: credits.lastSum,
        grade: grade,
        gradeHint: hint,
        converted: credits.total >= 6.0 ? erkeConvertedScore(credits.total) : nil,
        missing: missing,
        fourTwoOk: missing.isEmpty,
        modules: [
            ErkeModule(name: "思想成长", credits: credits.thought),
            ErkeModule(name: "工作实践", credits: credits.work),
            ErkeModule(name: "志愿公益", credits: credits.volunteer),
            ErkeModule(name: "文体活动", credits: credits.sports),
            ErkeModule(name: "职业技能", credits: credits.skill),
            ErkeModule(name: "其他类别", credits: credits.other),
        ]
    )
}
