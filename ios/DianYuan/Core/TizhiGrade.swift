import Foundation

/// 体测成绩评级：依据《国家学生体质健康标准（2014 年修订）》与学校 2025 年秋季体测方案。
/// 单项得分查表（100/95/…/10 档），总分 = Σ 单项得分 × 权重，等级按总分划分。

struct TizhiInput: Codable, Equatable {
    var gender: String = "male"        // male / female
    var stage: String = "lower"        // lower = 大一/大二，upper = 大三/大四
    var stageManual: Bool = false      // 用户是否手动改过标准年级
    var heightCm: Double = 0.0
    var weightKg: Double = 0.0
    var vitalCapacity: Double = 0.0    // 肺活量 ml
    var sprint50: Double = 0.0         // 50 米 秒
    var sitReach: Double = 0.0         // 坐位体前屈 cm
    var jump: Double = 0.0             // 立定跳远 cm
    var pullUp: Double = 0.0           // 男引体向上 / 女一分钟仰卧起坐 次
    var enduranceSec: Double = 0.0     // 耐力跑秒（男 1000 米 / 女 800 米）
    var overrideScore: Double = 0.0    // 教务体育课成绩，大于 0 时作为体测总分（优先级最高）
    var overrideSource: String = ""
    var manualTotal: Double = 0.0      // 手动录入的体测总分
}

struct TizhiItem: Equatable {
    let key: String
    let name: String
    let display: String
    let score: Int
    let weight: Double
    var weighted: Double { Double(score) * weight }
}

struct TizhiResult {
    let bmi: Double
    let bmiScore: Int
    let items: [TizhiItem]
    let total: Double
    let computedTotal: Double
    let fromEdu: Bool
    let fromManual: Bool
    let grade: String
    let filledCount: Int

    var belowGraduation: Bool { total < 50.0 }
    var isComplete: Bool { filledCount == items.count }
    /// 总分是否来自成绩记录（教务或手动），此时七项单项得分不参与总分
    var fromRecord: Bool { fromEdu || fromManual }
}

// MARK: - 评分表

private let SCORE_STEPS = [100, 95, 90, 85, 80, 78, 76, 74, 72, 70, 68, 66, 64, 62, 60, 50, 40, 30, 20, 10]

private func table(_ values: [Double]) -> [(Int, Double)] {
    Array(zip(SCORE_STEPS, values))
}

/// 仅保留有值档位（引体向上部分档位为空）
private func partialTable(_ scoreToValue: [Int: Double]) -> [(Int, Double)] {
    scoreToValue.sorted { $0.key > $1.key }.map { ($0.key, $0.value) }
}

private let VITAL_CAPACITY: [String: [(Int, Double)]] = [
    "male_lower": table([5040, 4920, 4800, 4550, 4300, 4180, 4060, 3940, 3820, 3700, 3580, 3460, 3340, 3220, 3100, 2940, 2780, 2620, 2460, 2300]),
    "male_upper": table([5140, 5020, 4900, 4650, 4400, 4280, 4160, 4040, 3920, 3800, 3680, 3560, 3440, 3320, 3200, 3030, 2860, 2690, 2520, 2350]),
    "female_lower": table([3400, 3350, 3300, 3150, 3000, 2900, 2800, 2700, 2600, 2500, 2400, 2300, 2200, 2100, 2000, 1960, 1920, 1880, 1840, 1800]),
    "female_upper": table([3450, 3400, 3350, 3200, 3050, 2950, 2850, 2750, 2650, 2550, 2450, 2350, 2250, 2150, 2050, 2010, 1970, 1930, 1890, 1850]),
]

private let SPRINT_50: [String: [(Int, Double)]] = [
    "male_lower": table([6.7, 6.8, 6.9, 7.0, 7.1, 7.3, 7.5, 7.7, 7.9, 8.1, 8.3, 8.5, 8.7, 8.9, 9.1, 9.3, 9.5, 9.7, 9.9, 10.1]),
    "male_upper": table([6.6, 6.7, 6.8, 6.9, 7.0, 7.2, 7.4, 7.6, 7.8, 8.0, 8.2, 8.4, 8.6, 8.8, 9.0, 9.2, 9.4, 9.6, 9.8, 10.0]),
    "female_lower": table([7.5, 7.6, 7.7, 8.0, 8.3, 8.5, 8.7, 8.9, 9.1, 9.3, 9.5, 9.7, 9.9, 10.1, 10.3, 10.5, 10.7, 10.9, 11.1, 11.3]),
    "female_upper": table([7.4, 7.5, 7.6, 7.9, 8.2, 8.4, 8.6, 8.8, 9.0, 9.2, 9.4, 9.6, 9.8, 10.0, 10.2, 10.4, 10.6, 10.8, 11.0, 11.2]),
]

private let SIT_REACH: [String: [(Int, Double)]] = [
    "male_lower": table([24.9, 23.1, 21.3, 19.5, 17.7, 16.3, 14.9, 13.5, 12.1, 10.7, 9.3, 7.9, 6.5, 5.1, 3.7, 2.7, 1.7, 0.7, -0.3, -1.3]),
    "male_upper": table([25.1, 23.3, 21.5, 19.9, 18.2, 16.8, 15.4, 14.0, 12.6, 11.2, 9.8, 8.4, 7.0, 5.6, 4.2, 3.2, 2.2, 1.2, 0.2, -0.8]),
    "female_lower": table([25.8, 24.0, 22.2, 20.6, 19.0, 17.7, 16.4, 15.1, 13.8, 12.5, 11.2, 9.9, 8.6, 7.3, 6.0, 5.2, 4.4, 3.6, 2.8, 2.0]),
    "female_upper": table([26.3, 24.4, 22.4, 21.0, 19.5, 18.2, 16.9, 15.6, 14.3, 13.0, 11.7, 10.4, 9.1, 7.8, 6.5, 5.7, 4.9, 4.1, 3.3, 2.5]),
]

private let JUMP: [String: [(Int, Double)]] = [
    "male_lower": table([273, 268, 263, 256, 248, 244, 240, 236, 232, 228, 224, 220, 216, 212, 208, 203, 198, 193, 188, 183]),
    "male_upper": table([275, 270, 265, 258, 250, 246, 242, 238, 234, 230, 226, 222, 218, 214, 210, 205, 200, 195, 190, 185]),
    "female_lower": table([207, 201, 195, 188, 181, 178, 175, 172, 169, 166, 163, 160, 157, 154, 151, 146, 141, 136, 131, 126]),
    "female_upper": table([208, 202, 196, 189, 182, 179, 176, 173, 170, 167, 164, 161, 158, 155, 152, 147, 142, 137, 132, 127]),
]

/// 男生引体向上仅在部分档位有标准
private let PULL_UP: [String: [(Int, Double)]] = [
    "male_lower": partialTable([100: 19, 95: 18, 90: 17, 85: 16, 80: 15, 76: 14, 72: 13, 68: 12, 64: 11, 60: 10, 50: 9, 40: 8, 30: 7, 20: 6, 10: 5]),
    "male_upper": partialTable([100: 20, 95: 19, 90: 18, 85: 17, 80: 16, 76: 15, 72: 14, 68: 13, 64: 12, 60: 11, 50: 10, 40: 9, 30: 8, 20: 7, 10: 6]),
    "female_lower": table([56, 54, 52, 49, 46, 44, 42, 40, 38, 36, 34, 32, 30, 28, 26, 24, 22, 20, 18, 16]),
    "female_upper": table([57, 55, 53, 50, 47, 45, 43, 41, 39, 37, 35, 33, 31, 29, 27, 25, 23, 21, 19, 17]),
]

/// 耐力跑以秒记录
private let ENDURANCE: [String: [(Int, Double)]] = [
    "male_lower": table([197, 202, 207, 214, 222, 227, 232, 237, 242, 247, 252, 257, 262, 267, 272, 292, 312, 332, 352, 372]),
    "male_upper": table([195, 200, 205, 212, 220, 225, 230, 235, 240, 245, 250, 255, 260, 265, 270, 290, 310, 330, 350, 370]),
    "female_lower": table([198, 204, 210, 217, 224, 229, 234, 239, 244, 249, 254, 259, 264, 269, 274, 284, 294, 304, 314, 324]),
    "female_upper": table([196, 202, 208, 215, 222, 227, 232, 237, 242, 247, 252, 257, 262, 267, 272, 282, 292, 302, 312, 322]),
]

/// 越大越好：达到第一个阈值即得该档分
private func scoreHigher(_ value: Double, _ table: [(Int, Double)]) -> Int {
    if value <= 0.0 { return 0 }
    for (score, threshold) in table where value >= threshold { return score }
    return 0
}

/// 越小越好：不大于第一个阈值即得该档分
private func scoreLower(_ value: Double, _ table: [(Int, Double)]) -> Int {
    if value <= 0.0 { return 0 }
    for (score, threshold) in table where value <= threshold { return score }
    return 0
}

func bmiOf(heightCm: Double, weightKg: Double) -> Double {
    if heightCm <= 0.0 || weightKg <= 0.0 { return 0.0 }
    let m = heightCm / 100.0
    return weightKg / (m * m)
}

/// BMI 单项：正常 100；低体重 / 超重 80；肥胖 60
func bmiScore(_ bmi: Double, male: Bool) -> Int {
    if bmi <= 0.0 { return 0 }
    let low = male ? 17.9 : 17.2
    switch bmi {
    case ..<low: return 80
    case ..<24.0: return 100
    case ..<28.0: return 80
    default: return 60
    }
}

private func fmt(_ value: Double, _ digits: Int = 1) -> String {
    if value == value.rounded(.towardZero) {
        return String(Int(value))
    }
    return String(format: "%.\(digits)f", locale: Locale(identifier: "en_US_POSIX"), value)
}

private func fmtEndurance(_ sec: Double) -> String {
    if sec <= 0.0 { return "未填" }
    let total = Int(sec)
    return String(format: "%d′%02d″", locale: Locale(identifier: "en_US_POSIX"), total / 60, total % 60)
}

func evaluateTizhi(_ input: TizhiInput) -> TizhiResult {
    let male = input.gender != "female"
    let stageKey = input.stage == "upper" ? "upper" : "lower"
    let key = "\(male ? "male" : "female")_\(stageKey)"

    let bmi = bmiOf(heightCm: input.heightCm, weightKg: input.weightKg)
    let bmiScoreValue = bmiScore(bmi, male: male)

    let vitalScore = scoreHigher(input.vitalCapacity, VITAL_CAPACITY[key]!)
    let sprintScore = scoreLower(input.sprint50, SPRINT_50[key]!)
    let sitScore = scoreHigher(input.sitReach, SIT_REACH[key]!)
    let jumpScore = scoreHigher(input.jump, JUMP[key]!)
    let pullScore = scoreHigher(input.pullUp, PULL_UP[key]!)
    let enduranceScore = scoreLower(input.enduranceSec, ENDURANCE[key]!)

    let items: [TizhiItem] = [
        TizhiItem(key: "bmi", name: "体重指数",
                  display: bmi > 0 ? fmt(bmi) : "未填", score: bmiScoreValue, weight: 0.15),
        TizhiItem(key: "vital", name: "肺活量",
                  display: input.vitalCapacity > 0 ? "\(fmt(input.vitalCapacity, 0)) ml" : "未填",
                  score: vitalScore, weight: 0.15),
        TizhiItem(key: "sprint", name: "50 米跑",
                  display: input.sprint50 > 0 ? "\(fmt(input.sprint50)) 秒" : "未填",
                  score: sprintScore, weight: 0.20),
        TizhiItem(key: "sit", name: "坐位体前屈",
                  display: input.sitReach != 0.0 ? "\(fmt(input.sitReach)) cm" : "未填",
                  score: sitScore, weight: 0.10),
        TizhiItem(key: "jump", name: "立定跳远",
                  display: input.jump > 0 ? "\(fmt(input.jump, 0)) cm" : "未填",
                  score: jumpScore, weight: 0.10),
        TizhiItem(key: "pull", name: male ? "引体向上" : "一分钟仰卧起坐",
                  display: input.pullUp > 0 ? "\(fmt(input.pullUp, 0)) 次" : "未填",
                  score: pullScore, weight: 0.10),
        TizhiItem(key: "endurance", name: male ? "1000 米跑" : "800 米跑",
                  display: fmtEndurance(input.enduranceSec),
                  score: enduranceScore, weight: 0.20),
    ]

    let rawTotal = min(100.0, max(0.0, items.reduce(0.0) { $0 + $1.weighted }))
    let computedTotal = (rawTotal * 10.0).rounded(.toNearestOrAwayFromZero) / 10.0

    // 总分来源优先级：教务体育课成绩 > 手动录入总分 > 七项加权
    let fromEdu = input.overrideScore > 0.0
    let fromManual = !fromEdu && input.manualTotal > 0.0
    let effective: Double
    if fromEdu {
        effective = (input.overrideScore * 10.0).rounded(.toNearestOrAwayFromZero) / 10.0
    } else if fromManual {
        effective = (input.manualTotal * 10.0).rounded(.toNearestOrAwayFromZero) / 10.0
    } else {
        effective = computedTotal
    }

    let grade: String
    switch effective {
    case let e where e >= 90.0: grade = "优秀"
    case let e where e >= 80.0: grade = "良好"
    case let e where e >= 60.0: grade = "及格"
    default: grade = "不及格"
    }

    let filled = items.filter { $0.display != "未填" }.count
    return TizhiResult(
        bmi: bmi, bmiScore: bmiScoreValue, items: items,
        total: effective, computedTotal: computedTotal,
        fromEdu: fromEdu, fromManual: fromManual, grade: grade, filledCount: filled
    )
}
